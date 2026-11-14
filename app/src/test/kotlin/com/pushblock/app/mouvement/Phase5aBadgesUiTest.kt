package com.pushblock.app.mouvement

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.unit.Density
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.journey.BadgeText
import com.pushblock.app.parcours.badgeEntries
import com.pushblock.app.parcours.badgeFixture
import com.pushblock.app.ui.components.Appearance
import com.pushblock.app.ui.components.LocalGaugeMemory
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.ProvideAppearance
import com.pushblock.app.ui.components.ShownText
import com.pushblock.app.ui.screen.BadgeFamilySheetBody
import com.pushblock.app.ui.screen.BadgeFamilySheetContent
import com.pushblock.app.ui.screen.BadgesScreenContent
import com.pushblock.app.ui.screen.HomeSessionViewModel
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.xp.BadgeFamilies
import com.pushblock.app.xp.StreakSeenRepository
import com.pushblock.app.xp.XpEntry
import com.pushblock.app.xp.XpSource
import com.pushblock.app.xp.XpState
import com.pushblock.app.xp.journeyDataStore
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Phase 5a, écran Badges (docs/PLAN_mouvement.md §25) : chiffres qui défilent de 0 (en-tête, « N / seuil »), barre du palier en cours, valeur FINALE pour TalkBack,
 * « Supprimer les animations » identique au pixel à l'état final, une cascade par session, retour de la feuille posé, palier gagné pendant la session = glissement.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class Phase5aBadgesUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val nb = ' '

    @Before fun clean() {
        runBlocking {
            StreakSeenRepository.resetForTest()
            app.journeyDataStore.edit { it.clear() }
            StreakSeenRepository.ensureLoaded(app)
        }
    }

    /** Le DataStore « journey » est partagé par tous les tests du JVM : on le vide à la fin (même procédure que `ProgressHubUiTest`). */
    @After fun leaveNoTrace() {
        var failure: Throwable? = null
        val worker = Thread {
            try {
                runBlocking {
                    StreakSeenRepository.flush()
                    app.journeyDataStore.edit { it.clear() }
                    StreakSeenRepository.resetForTest()
                }
            } catch (t: Throwable) { failure = t }
        }
        worker.start()
        while (worker.isAlive) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        failure?.let { throw it }
    }

    private fun nodes(): List<SemanticsNode> = rule.onAllNodes(SemanticsMatcher("tous") { true }, useUnmergedTree = true).fetchSemanticsNodes()
    private fun tagged(tag: String) = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
        ?: error("aucun nœud « $tag » ; présents : ${nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }.distinct()}")
    private fun shown(tag: String) = tagged(tag).config[ShownText]
    private fun announced(tag: String) = tagged(tag).config[SemanticsProperties.Text].joinToString("") { it.text }
    private val xp = badgeFixture()

    // Un seul setContent par test (la règle d'activité n'en accepte qu'un) : le reste passe par des états.
    private var frozenSet = false
    private var frozenAppearance by mutableStateOf(Appearance.Settled)
    private var frozenScale by mutableStateOf(1.3f)
    private var frozenMotion by mutableStateOf(true)
    private var frozenSheet by mutableStateOf(false)

    private fun setFrozen(t: Long, scale: Float = 1.3f, motion: Boolean = true, sheet: Boolean = false) {
        // Animations coupées : comme en vrai (`ProvideAppearance`), l'apparition est posée d'emblée.
        frozenAppearance = if (motion) Appearance.frozen(t, cards = 0..9) else Appearance.Settled
        frozenScale = scale; frozenMotion = motion; frozenSheet = sheet
        if (!frozenSet) {
            frozenSet = true
            rule.setContent {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, frozenScale), LocalMotionEnabled provides frozenMotion) {
                    PushBlockTheme {
                        if (frozenSheet) BadgeFamilySheetContent(xp.progressOf(BadgeFamilies.byId("pompes")!!), {}, frozenAppearance.reveal(0))
                        else BadgesScreenContent(xp, emptySet(), {}, {}, Modifier.fillMaxSize(), appearance = frozenAppearance)
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    // ——— Aux instants : début, milieu, fin ———

    @Test fun headerAndTileCountersGoFromZeroToTheFinalValue() {
        setFrozen(0L)
        assertEquals("0 palier sur 23", shown("badges_summary"))
        assertEquals("+0 XP gagnés avec les badges", shown("badges_xp"))
        assertEquals("0 / 1${nb}000", shown("badge_progress:pompes"))
        // TalkBack et le texte annoncé : toujours la valeur FINALE.
        assertEquals("7 paliers sur 23", announced("badges_summary"))
        assertEquals("+825 XP gagnés avec les badges", announced("badges_xp"))
        assertEquals("750 / 1${nb}000", announced("badge_progress:pompes"))
        setFrozen(100L) // Decelerate est raide : à 100 ms le chiffre est déjà bien parti mais pas arrivé
        assertNotEquals("7 paliers sur 23", shown("badges_summary"))
        assertNotEquals("0 palier sur 23", shown("badges_summary")) // le défilement est parti
        assertTrue(shown("badges_xp"), shown("badges_xp") != "+0 XP gagnés avec les badges" && shown("badges_xp") != announced("badges_xp"))
        assertEquals("750 / 1${nb}000", announced("badge_progress:pompes"))
        setFrozen(3_000L)
        assertEquals("7 paliers sur 23", shown("badges_summary"))
        assertEquals("+825 XP gagnés avec les badges", shown("badges_xp"))
        assertEquals("750 / 1${nb}000", shown("badge_progress:pompes"))
        assertEquals("Complet", shown("badge_progress:journees"))
    }

    @Test fun sheetBarAndCountersGoFromZeroToTheFinalValue() {
        setFrozen(0L, sheet = true)
        assertEquals("0 / 1${nb}000", shown("badge_tier_progress:pompes:3"))
        assertEquals("750 / 1${nb}000", announced("badge_tier_progress:pompes:3"))
        setFrozen(3_000L, sheet = true)
        assertEquals("750 / 1${nb}000", shown("badge_tier_progress:pompes:3"))
        assertTrue(nodes().any { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "2 sur 5 paliers" } == true })
    }

    // ——— « Supprimer les animations » = l'état final, identique au pixel (4 échelles) ———

    private fun identical(scale: Float, sheet: Boolean) {
        val name = if (sheet) "feuille" else "ecran"
        val dir = File("build/tmp/phase5a_identite").also { it.mkdirs() }
        val a = File(dir, "pose_${name}_$scale.png"); val b = File(dir, "fin_${name}_$scale.png")
        setFrozen(0L, scale, motion = false, sheet = sheet) // animations coupées : l'écran n'est jamais animé (apparition posée)
        rule.onRoot().captureRoboImage(a.path)
        // Même contenu : l'apparition gelée bien après la fin de toutes les cascades, animations permises.
        setFrozen(4_000L, scale, motion = true, sheet = sheet)
        rule.onRoot().captureRoboImage(b.path)
        val posed = ImageIO.read(a); val end = ImageIO.read(b)
        assertEquals("$name ×$scale : taille", posed.width to posed.height, end.width to end.height)
        var diff = 0
        for (y in 0 until posed.height) for (x in 0 until posed.width) if (posed.getRGB(x, y) != end.getRGB(x, y)) diff++
        assertEquals("$name ×$scale : pixels différents", 0, diff)
    }

    @Test fun reducedMotionIsPixelIdenticalToTheEndStateX1_0() = identical(1.0f, sheet = false)
    @Test fun reducedMotionIsPixelIdenticalToTheEndStateX1_3() = identical(1.3f, sheet = false)
    @Test fun reducedMotionIsPixelIdenticalToTheEndStateX1_5() = identical(1.5f, sheet = false)
    @Test fun reducedMotionIsPixelIdenticalToTheEndStateX2_0() = identical(2.0f, sheet = false)
    @Test fun sheetReducedMotionIsPixelIdenticalToTheEndStateX1_3() = identical(1.3f, sheet = true)
    @Test fun sheetReducedMotionIsPixelIdenticalToTheEndStateX2_0() = identical(2.0f, sheet = true)

    // ——— Session : une cascade, retour de la feuille posé, palier gagné = glissement ———

    private class Harness(session: HomeSessionViewModel) {
        val session = session
        var shownScreen by mutableStateOf(true)
        var xp by mutableStateOf<XpState>(badgeFixture())
        var sheetOpen by mutableStateOf(true)
    }

    private fun newSession(): HomeSessionViewModel {
        val vm = ViewModelProvider(ViewModelStore(), ViewModelProvider.AndroidViewModelFactory(app))[HomeSessionViewModel::class.java]
        rule.waitUntil(5_000) { vm.streakLoaded }
        return vm
    }

    private fun start(h: Harness) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides true) {
                PushBlockTheme {
                    if (h.shownScreen) {
                        ProvideAppearance(h.session.badgesAppearance, h.session, hold = false) { a ->
                            BadgesScreenContent(h.xp, emptySet(), {}, {}, Modifier.fillMaxSize(), appearance = a)
                        }
                    }
                }
            }
        }
    }

    @Test fun cascadePlaysOncePerSessionAndAPlayedScreenComesBackSettled() {
        val h = Harness(newSession())
        start(h)
        rule.mainClock.advanceTimeBy(100)
        assertNotEquals("7 paliers sur 23", shown("badges_summary"))
        rule.mainClock.advanceTimeBy(3_000)
        assertEquals("7 paliers sur 23", shown("badges_summary"))
        assertEquals("750 / 1${nb}000", shown("badge_progress:pompes"))
        // Onglet quitté puis retrouvé : posé d'emblée, aucun rejeu.
        rule.runOnIdle { h.shownScreen = false }
        rule.mainClock.advanceTimeBy(50)
        rule.runOnIdle { h.shownScreen = true }
        rule.mainClock.advanceTimeBy(16)
        assertEquals("7 paliers sur 23", shown("badges_summary"))
        assertEquals("+825 XP gagnés avec les badges", shown("badges_xp"))
        assertEquals("750 / 1${nb}000", shown("badge_progress:pompes"))
    }

    @Test fun aNewSessionPlaysTheCascadeAgainFromZero() {
        val h = Harness(newSession())
        val fresh = newSession()
        var current by mutableStateOf(h.session)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides true) {
                PushBlockTheme {
                    androidx.compose.runtime.key(current) {
                        ProvideAppearance(current.badgesAppearance, current, hold = false) { a -> BadgesScreenContent(h.xp, emptySet(), {}, {}, Modifier.fillMaxSize(), appearance = a) }
                    }
                }
            }
        }
        rule.mainClock.advanceTimeBy(3_000)
        assertEquals("7 paliers sur 23", shown("badges_summary"))
        // Nouvelle activité = nouvelle session : la cascade repart de 0.
        rule.runOnIdle { current = fresh }
        val trace = (1..8).map { rule.mainClock.advanceTimeBy(16); shown("badges_summary") }
        // Le premier pas finit la recomposition (ancienne valeur encore dessinée), les suivants repartent de 0 puis montent : pas de valeur finale, pas de saut.
        assertTrue("trace $trace", "0 palier sur 23" in trace && trace.last() != "7 paliers sur 23")
    }

    @Test fun aTierWonDuringTheSessionGlidesFromTheOldValueNeverFromZero() {
        val h = Harness(newSession())
        start(h)
        rule.mainClock.advanceTimeBy(3_000)
        val t = 1_730_000_000_000L
        val won = XpState.from(badgeEntries() + XpEntry("badge:semaines:1", 20_000, t + 900, XpSource.BADGE, 50)).withStreak(10)
        rule.runOnIdle { h.xp = won }
        val seen = mutableSetOf<String>()
        repeat(60) { rule.mainClock.advanceTimeBy(16); seen += shown("badges_summary") }
        assertEquals("8 paliers sur 23", announced("badges_summary"))
        assertEquals("8 paliers sur 23", shown("badges_summary"))
        assertTrue("jamais sous l'ancienne valeur : $seen", seen.none { it.startsWith("0 ") || it.startsWith("1 ") || it.startsWith("2 ") || it.startsWith("3 ") || it.startsWith("4 ") || it.startsWith("5 ") || it.startsWith("6 ") })
    }

    @Test fun theSheetPlaysOnFirstOpeningAndComesBackSettled() {
        val h = Harness(newSession())
        val p = xp.progressOf(BadgeFamilies.byId("pompes")!!)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides true, LocalGaugeMemory provides h.session) {
                PushBlockTheme { if (h.sheetOpen) BadgeFamilySheetBody(p, {}, h.session.badgeSheetAppearance("pompes")) }
            }
        }
        rule.mainClock.advanceTimeBy(100)
        assertNotEquals("750 / 1${nb}000", shown("badge_tier_progress:pompes:3"))
        rule.mainClock.advanceTimeBy(3_000)
        assertEquals("750 / 1${nb}000", shown("badge_tier_progress:pompes:3"))
        // Fermée puis rouverte : posée, sans rejeu.
        rule.runOnIdle { h.sheetOpen = false }
        rule.mainClock.advanceTimeBy(50)
        rule.runOnIdle { h.sheetOpen = true }
        rule.mainClock.advanceTimeBy(16)
        assertEquals("750 / 1${nb}000", shown("badge_tier_progress:pompes:3"))
        assertEquals(h.session.badgeSheetAppearance("pompes"), h.session.badgeSheetAppearance("pompes"))
        assertNotEquals(h.session.badgeSheetAppearance("pompes"), h.session.badgeSheetAppearance("serie"))
    }

    @Test fun summaryTextsKeepTheirTestedWording() {
        assertEquals("7 paliers sur 23", BadgeText.summary(xp))
    }
}
