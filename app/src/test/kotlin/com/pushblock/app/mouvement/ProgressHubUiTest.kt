package com.pushblock.app.mouvement

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.pushblock.app.progress.HubStyle
import com.pushblock.app.progress.HubValue
import com.pushblock.app.progress.MetricInputs
import com.pushblock.app.ui.components.Appearance
import com.pushblock.app.ui.components.LocalAppearance
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.ProvideAppearance
import com.pushblock.app.ui.components.ShownText
import com.pushblock.app.ui.components.StableText
import com.pushblock.app.ui.screen.HomeSessionViewModel
import com.pushblock.app.ui.screen.ProgressHubBody
import com.pushblock.app.ui.theme.HealthBig
import com.pushblock.app.ui.theme.PbMotion
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.ui.theme.TNUM
import com.pushblock.app.xp.StreakSeenRepository
import com.pushblock.app.xp.journeyDataStore
import java.io.File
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

private val Final = "1 h 58 min"

/** Texte du hub pour [n] minutes, avec les styles de la carte (chiffres en grand, unités en petit, `tnum`). */
private fun hubDuration(n: Int, finalMinutes: Int = 118) = buildAnnotatedString {
    HubValue.Duration(finalMinutes).parts(n).forEach {
        val style = if (it.style == HubStyle.DIGIT) SpanStyle(fontFamily = HealthBig, fontSize = 36.sp, fontFeatureSettings = TNUM)
        else SpanStyle(fontFamily = HealthBig, fontSize = 25.4.sp, fontFeatureSettings = TNUM)
        withStyle(style) { append(it.text) }
    }
}

/**
 * Hub Progrès (docs/PLAN_mouvement.md §23, phase 4a) : mise en page stable pendant le défilement des durées, valeur finale pour TalkBack, une cascade par
 * session (pas de rejeu à l'aller-retour d'onglet), nouvelle activité = cascade rejouée, retenue de « LEVEL UP ! », valeur qui change = glissement.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class ProgressHubUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** Jour de confiance publié (source simulée), sans charger UsageTracker : le jour des fixtures. */
    @get:Rule val trustedDay = com.pushblock.app.time.TrustedDayRule(HubFixtures.today)
    private val app: Application get() = ApplicationProvider.getApplicationContext()

    @Before fun clean() {
        runBlocking {
            StreakSeenRepository.resetForTest()
            app.journeyDataStore.edit { it.clear() }
            StreakSeenRepository.ensureLoaded(app)
        }
    }

    /** Le DataStore « journey » est partagé par tous les tests du JVM : on le vide pour ne rien laisser derrière. */
    @After fun leaveNoTrace() {
        com.pushblock.app.stats.StatsRepository.resetForTest()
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

    // ——— Mise en page : aucune largeur ne bouge, y compris 59 min → 1 h ———

    @Test fun layoutWidthNeverMovesWhileTheDurationScrolls() {
        var n by mutableIntStateOf(0)
        rule.setContent { PushBlockTheme { Box(Modifier.testTag("v")) { StableText(hubDuration(n), hubDuration(118)) } } }
        val widths = mutableMapOf<Int, Int>()
        for (m in 0..118) {
            rule.runOnIdle { n = m }
            rule.waitForIdle()
            widths[m] = rule.onNodeWithTag("v").fetchSemanticsNode().size.width
            // Le texte RÉELLEMENT dessiné à chaque image est exactement durationLabel(n) (« 1 h » à 60, « 1 h 01 min » à 61).
            assertEquals("texte dessiné à $m min", com.pushblock.app.home.HomeLogic.durationLabel(m * 60_000L), shown(values().single()))
        }
        rule.runOnIdle { n = 60 }; rule.waitForIdle()
        assertEquals("1 h", shown(values().single()))
        rule.runOnIdle { n = 61 }; rule.waitForIdle()
        assertEquals("1 h 01 min", shown(values().single()))
        val final = widths.getValue(118)
        assertEquals("une seule largeur de 0 min à 1 h 58 min : ${widths.filterValues { it != final }.keys}", setOf(final), widths.values.toSet())
        // Le passage 59 min → 1 h → 1 h 01 min : même largeur, texte différent.
        assertEquals(final, widths.getValue(59)); assertEquals(final, widths.getValue(60)); assertEquals(final, widths.getValue(61))
    }

    @Test fun layoutWidthIsTheFinalTextWidthEvenForAShortFinalValue() {
        var n by mutableIntStateOf(0)
        rule.setContent { PushBlockTheme { Box(Modifier.testTag("v")) { StableText(hubDuration(n, 45), hubDuration(45, 45)) } } }
        val w = (0..45).map { m -> rule.runOnIdle { n = m }; rule.waitForIdle(); rule.onNodeWithTag("v").fetchSemanticsNode().size.width }
        assertEquals(setOf(w.last()), w.toSet())
    }

    /** Relevé des textes aux images intermédiaires (pour le rapport) : `app/build/docs-ref/mouvement/phase4a/textes_intermediaires.txt`. */
    @Test fun writesTheIntermediateTextsOfTheCountUp() {
        val sb = StringBuilder("Texte affiché par la valeur du hub à chaque instant du défilement (CountUp 700 ms, Decelerate), espaces insécables rendues « _ ».\n")
        for (finalMinutes in listOf(118, 62, 59, 45)) {
            sb.append("\nvaleur finale ${HubValue.Duration(finalMinutes).text().replace(' ', '_')}\n")
            for (t in 0..700 step 100) {
                val m = Math.round(PbMotion.lerp(0f, finalMinutes.toFloat(), PbMotion.progress(t.toLong(), 0, PbMotion.CountUp, PbMotion.Decelerate)))
                sb.append("  t = %3d ms : %3d min → %s\n".format(t, m, HubValue.Duration(finalMinutes).text(m).replace(' ', '_')))
            }
            sb.append("  passage de l'heure : ${listOf(58, 59, 60, 61, 62).filter { it <= finalMinutes }.joinToString(" | ") { HubValue.Duration(finalMinutes).text(it).replace(' ', '_') }}\n")
        }
        File("build/docs-ref/mouvement/phase4a").also { it.mkdirs() }.resolve("textes_intermediaires.txt").writeText(sb.toString())
    }

    // ——— TalkBack : toujours la valeur finale ———

    private fun nodes(): List<SemanticsNode> = rule.onAllNodes(SemanticsMatcher("tous") { true }, useUnmergedTree = true).fetchSemanticsNodes()
    private fun values() = nodes().filter { it.config.contains(ShownText) }
    private fun shown(n: SemanticsNode) = n.config[ShownText]
    private fun announced(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }

    @Test fun everyCardAnnouncesItsFinalValueWhateverTheFrame() {
        val inputs = HubFixtures.inputs()
        rule.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides true, LocalAppearance provides Appearance.frozen(200L)) {
                PushBlockTheme { ProgressHubBody(inputs, LocalAppearance.current, { _, _ -> }, {}) }
            }
        }
        val v = values()
        assertEquals("quatre cartes : écran total, appli, pompes, série", 4, v.size)
        assertEquals(Final, announced(v[0]))
        assertNotEquals("à 200 ms le défilement est en cours : ${shown(v[0])}", Final, shown(v[0]))
        assertEquals("45 min", announced(v[1]))
        assertEquals("37 pompes", announced(v[2]))
        assertNotEquals("37 pompes", shown(v[2])) // t = 200 ms, la carte des pompes est partie à 120 ms : en cours
    }

    // ——— Session : une cascade par session ———

    private class Harness(session: HomeSessionViewModel) {
        var session by mutableStateOf(session)
        var screen by mutableIntStateOf(0) // 0 = hub, 1 = autre onglet / détail
        var hold by mutableStateOf(false)
        var inputs by mutableStateOf<MetricInputs>(HubFixtures.inputs())
    }

    @Composable private fun Hub(h: Harness) {
        val s = h.session
        ProvideAppearance(s.progressAppearance, s, h.hold) { a -> ProgressHubBody(h.inputs, a, { _, _ -> }, {}) }
    }

    private fun newSession(): HomeSessionViewModel {
        val vm = ViewModelProvider(ViewModelStore(), ViewModelProvider.AndroidViewModelFactory(app))[HomeSessionViewModel::class.java]
        rule.waitUntil(5_000) { vm.streakLoaded }
        return vm
    }

    private fun start(h: Harness) {
        rule.mainClock.autoAdvance = false
        rule.setContent { PushBlockTheme { key(h.session) { if (h.screen == 0) Hub(h) else Box { Text("autre écran") } } } }
    }

    private fun step(ms: Long) {
        Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeBy(ms)
    }

    private fun first(): String = shown(values().first())

    @Test fun theCascadePlaysOnceThenTabRoundTripAndReturnDoNotReplayIt() {
        val h = Harness(newSession())
        start(h)
        step(16)
        assertEquals("0 min", first()) // départ de 0
        step(2_500)
        assertEquals(Final, first())
        h.screen = 1; step(50)
        h.screen = 0; step(16)
        assertEquals("aller-retour d'onglet : posé, aucun rejeu", Final, first())
        assertEquals("la valeur est mémorisée sous la clé préfixée de la session", 118f, h.session.last("progres/screen/value")!!.number, 0f)
        h.screen = 1; step(3_000)
        h.screen = 0; step(16)
        assertEquals("retour d'un détail : posé", Final, first())
    }

    @Test fun aNewActivityReplaysTheCascade() {
        val h = Harness(newSession())
        start(h)
        step(2_500)
        assertEquals(Final, first())
        h.session = newSession()
        step(16)
        assertEquals("ViewModelStore neuf (tâche fermée) : la cascade rejoue", "0 min", first())
        step(2_500)
        assertEquals(Final, first())
    }

    @Test fun levelUpHoldsTheCascadeAtItsStartThenItPlaysOnRelease() {
        val h = Harness(newSession())
        h.hold = true
        start(h)
        step(2_000)
        assertEquals("« LEVEL UP ! » par-dessus le hub : rien ne part", "0 min", first())
        h.hold = false
        step(2_500)
        assertEquals(Final, first())
    }

    // ——— Le VRAI écran (ProgressHubScreen) avec le VRAI HomeSessionViewModel ———

    private fun seedRealRepositories() {
        // Singletons de processus partagés avec les autres tests du JVM : on repart d'un état connu (rien d'enregistré, aucune montée à l'écran : pas de retenue).
        runBlocking { com.pushblock.app.xp.LevelSeenRepository.ensureLoaded(app) }
        com.pushblock.app.stats.StatsRepository.addScreenTime(HubFixtures.today, HubFixtures.PKG, 118 * 60_000L)
    }

    private fun startScreen(h: Harness) {
        seedRealRepositories()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PushBlockTheme {
                key(h.session) {
                    if (h.screen == 0) com.pushblock.app.ui.screen.ProgressHubScreen({ _, _ -> }, {}, h.session) else Box { Text("autre écran") }
                }
            }
        }
    }

    @Test fun realScreenAndRealSessionTheCascadePlaysOnceTabRoundTripReplaysNothingNewSessionReplays() {
        val h = Harness(newSession())
        startScreen(h)
        step(16)
        assertEquals("cascade de la session : part de 0", "0 min", first())
        step(2_500)
        assertEquals(Final, first())
        // aller-retour d'onglet (le hub quitte la composition puis revient) : rien ne rejoue
        h.screen = 1; step(50)
        h.screen = 0; step(16)
        assertEquals("aller-retour d'onglet : posé", Final, first())
        step(16)
        assertEquals(Final, first())
        // nouvelle session (ViewModelStore neuf = activité détruite) : la cascade rejoue
        h.session = newSession()
        step(16)
        assertEquals("nouvelle session : la cascade rejoue depuis 0", "0 min", first())
        step(2_500)
        assertEquals(Final, first())
    }

    @Test fun aValueThatChangesWhileVisibleGlidesFromTheOldToTheNewWithoutRestartingAtZero() {
        val h = Harness(newSession())
        start(h)
        step(2_500)
        assertEquals(Final, first())
        h.inputs = HubFixtures.inputs(todayMinutes = 130)
        step(300)
        val mid = Regex("(\\d+) h (\\d+) min").matchEntire(first())!!.groupValues.let { it[1].toInt() * 60 + it[2].toInt() }
        assertTrue("en cours de glissement entre 118 et 130 min : $mid", mid in 119..129)
        step(1_500)
        assertEquals("2 h 10 min", first())
    }
}
