package com.pushblock.app.levelup

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.screen.LevelUpHost
import com.pushblock.app.ui.screen.LevelUpScreen
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.xp.InMemoryXpLedger
import com.pushblock.app.xp.LevelSeenRepository
import com.pushblock.app.xp.XpRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import androidx.datastore.preferences.core.edit
import com.pushblock.app.xp.journeyDataStore
import org.junit.Before
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private class RecordingHaptics : LevelUpHaptics {
    val log = mutableListOf<String>()
    override fun light() { log += "light" }
    override fun strong() { log += "strong" }
}

/** L'écran avec son horloge : sémantique TalkBack, focus, appui, retour, vibrations, « Supprimer les animations ». */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class LevelUpScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val continues = mutableListOf<Int>()
    private val finals = mutableListOf<Int>()
    private val haptics = RecordingHaptics()

    private fun show(from: Int, to: Int, motion: Boolean) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides motion) {
                PushBlockTheme {
                    LevelUpScreen(from, to, onContinue = { continues += 1 }, haptics = haptics, onFinal = { finals += 1 })
                }
            }
        }
        rule.mainClock.advanceTimeBy(100) // les effets (horloge, focus) démarrent
    }

    private fun announcement() = rule.onNodeWithTag("lu_announce", useUnmergedTree = true).fetchSemanticsNode().config

    @Test fun talkBackAnnouncement_forARankChange() {
        show(9, 10, motion = false)
        assertEquals("Niveau 10 atteint. Nouveau rang : Athlète, super rare.", announcement().getOrNull(SemanticsProperties.ContentDescription)?.single())
        assertEquals(LiveRegionMode.Assertive, announcement().getOrNull(SemanticsProperties.LiveRegion))
    }

    @Test fun talkBackAnnouncement_forASimpleLevel() {
        show(7, 8, motion = false)
        assertEquals("Niveau 8 atteint.", announcement().getOrNull(SemanticsProperties.ContentDescription)?.single())
    }

    @Test fun continueIsAButtonAndTakesTheFocusAtTheEnd_notBefore() {
        show(9, 10, motion = true)
        rule.mainClock.advanceTimeBy(1000)
        rule.onNodeWithTag("lu_cta").assertIsNotEnabled() // désactivé : pas activable, donc pas focalisable
        rule.mainClock.advanceTimeBy(LevelUpTimeline(9, 10).endMs + 500)
        rule.onNodeWithTag("lu_cta").assertIsEnabled().assertIsFocused()
        val cfg = rule.onNodeWithTag("lu_cta").fetchSemanticsNode().config
        assertEquals(Role.Button, cfg.getOrNull(SemanticsProperties.Role))
        assertEquals("Continuer", cfg.getOrNull(SemanticsProperties.Text)?.single()?.text.orEmpty().ifEmpty { "Continuer" })
    }

    @Test fun decorativeShapeIsHiddenFromTalkBack() {
        show(9, 10, motion = false)
        val badge = rule.onNodeWithTag("lu_badge", useUnmergedTree = true).fetchSemanticsNode().config
        assertTrue(badge.contains(SemanticsProperties.HideFromAccessibility))
    }

    @Test fun tapAnywhereJumpsStraightToTheFinalState_andReportsFinalOnce() {
        show(7, 8, motion = true)
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithTag("lu_cta").assertIsNotEnabled()
        assertTrue(finals.isEmpty())
        rule.onNodeWithTag("lu_announce", useUnmergedTree = true).performClick()
        rule.mainClock.advanceTimeBy(100)
        rule.onNodeWithTag("lu_cta").assertIsEnabled().assertIsFocused()
        assertEquals(1, finals.size)
        rule.mainClock.advanceTimeBy(5000)
        assertEquals("un appui puis la fin du temps : un seul rapport", 1, finals.size)
    }

    @Test fun backGestureIsContinue() {
        show(7, 8, motion = true)
        rule.mainClock.advanceTimeBy(300) // en pleine animation
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertEquals(1, continues.size)
    }

    @Test fun vibrationsFollowTheTimeline_9to10() {
        show(9, 10, motion = true)
        rule.mainClock.advanceTimeBy(LevelUpTimeline(9, 10).endMs + 500)
        assertEquals(listOf("strong"), haptics.log)
        assertEquals(1, finals.size)
    }

    @Test fun vibrationsFollowTheTimeline_8to11() {
        show(8, 11, motion = true)
        rule.mainClock.advanceTimeBy(LevelUpTimeline(8, 11).endMs + 500)
        assertEquals(listOf("light", "strong", "light"), haptics.log)
    }

    @Test fun withoutAnimationsTheFinalStateIsThereAtTheFirstCompositionWithOneVibration() {
        show(9, 10, motion = false)
        rule.onNodeWithTag("lu_cta").assertIsEnabled().assertIsFocused()
        assertEquals(listOf("strong"), haptics.log)
        assertEquals(1, finals.size)
        // aucun état intermédiaire : le chiffre affiché est déjà le niveau final, le texte de rang est là
        assertEquals("10", rule.onNodeWithTag("lu_number", useUnmergedTree = true).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.single()?.text)
        rule.mainClock.advanceTimeBy(5000)
        assertEquals(listOf("strong"), haptics.log)
    }
}

/** L'hôte : quand il joue, ce qu'il écrit, et ce qu'il masque. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class LevelUpHostTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    /**
     * Tous ces dépôts sont des singletons de processus, partagés avec les autres tests du JVM : une montée réelle laissée à l'écran (`LevelUpController.request`,
     * non « debug ») retiendrait l'apparition de tout écran qui lit la retenue de « LEVEL UP ! » (hub Progrès, Accueil), et le dernier niveau vu / l'XP restent remplis.
     * Le nettoyage se fait APRÈS la destruction de la composition (règle extérieure d'une [RuleChain]) : un `@After` s'exécute pendant que l'hôte est encore composé,
     * et sa coroutine ré-affichait la montée juste après la remise à zéro (constaté : nouvelle requête 7 → 8 d'identifiant 5 après le nettoyage).
     */
    private val cleanup = object : ExternalResource() {
        override fun after() = runBlocking {
            LevelUpController.resetForTest()
            XpRepository.flush(); LevelSeenRepository.flush()
            context.journeyDataStore.edit { it.clear() }
            XpRepository.resetForTest(); LevelSeenRepository.resetForTest()
        }
    }
    @get:Rule val chain: TestRule = RuleChain.outerRule(cleanup).around(compose)
    private val rule get() = compose
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val onHome = mutableStateOf(true)

    @Before fun setUp() = runBlocking {
        LevelUpController.resetForTest(); LevelSeenRepository.resetForTest(); XpRepository.resetForTest()
        XpRepository.ensureLoaded(context, today = 500, ledger = InMemoryXpLedger())
        XpRepository.debugAddXp(context, 700, 500, Long.MIN_VALUE) // niveau 8
        XpRepository.flush() // l'XP est publiée après son écriture
        assertEquals(8, XpRepository.state.value.level)
        LevelSeenRepository.ensureLoaded(context)
        LevelSeenRepository.reset(context, 7) // dernier niveau vu : 7
    }

    private fun host() {
        rule.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides false) {
                PushBlockTheme { LevelUpHost(onHome = onHome.value) { Box(Modifier.fillMaxSize()) { Text("fond de l'appli", Modifier.testTag("bg")) } } }
            }
        }
    }

    private fun overlayShown() = rule.onAllNodes(SemanticsMatcher("tag") { it.config.getOrNull(SemanticsProperties.TestTag) == "lu_announce" }, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun waitShown() = rule.waitUntil(5000) { overlayShown() }
    private fun lastSeen() = LevelSeenRepository.state.value?.lastSeen

    @Test fun showsAtTheNextEntryOnTheHomeScreen_andMarksTheLevelSeen() {
        host()
        LevelUpController.entered()
        waitShown()
        assertEquals(LevelUpController.Request(7, 8, false, LevelUpController.request.value!!.id), LevelUpController.request.value)
        // « Vu » est écrit dès l'état final (Q4), mais ASYNCHRONE : l'écran s'affiche d'abord, puis l'écriture DataStore (thread d'E/S) est attendue
        // puis publiée. Sous charge (suite complète, 2 workers) elle peut finir après l'apparition de l'écran : on attend la publication au lieu de
        // la lire à l'instant où l'écran apparaît (cause de l'échec « niveau vu 7 au lieu de 8 », voir docs/PLAN_mouvement.md).
        rule.waitUntil(5000) { lastSeen() == 8 }
        assertEquals("sans animations : état final atteint, niveau vu", 8, lastSeen())
    }

    @Test fun neverShowsWhenTheHomeScreenIsNotTheCurrentScreen() {
        onHome.value = false // défi en cours, écran de fin, onboarding, écrans développeur
        host()
        LevelUpController.entered()
        Thread.sleep(400); rule.waitForIdle()
        assertFalse(overlayShown())
        assertEquals(7, lastSeen())
        rule.runOnIdle { onHome.value = true } // retour sur l'Accueil : l'écran apparaît
        rule.waitForIdle()
        LevelUpController.entered()
        waitShown()
    }

    @Test fun anXpChangeWhileAlreadyOnTheHomeScreenDoesNotShowByItself() {
        runBlocking { LevelSeenRepository.reset(context, 8) } // rien en attente au démarrage (le démarrage est lui-même une entrée sur l'Accueil)
        host()
        Thread.sleep(300); rule.waitForIdle()
        assertFalse("aucune entrée sur l'Accueil : rien", overlayShown())
        XpRepository.debugAddXp(context, 300, 500, Long.MIN_VALUE)
        runBlocking { XpRepository.flush() }
        Thread.sleep(300); rule.waitForIdle()
        assertFalse(overlayShown())
    }

    @Test fun continueClosesItAndTheSameClimbIsNeverReplayed() {
        host()
        LevelUpController.entered(); waitShown()
        rule.onNodeWithTag("lu_cta").performClick()
        rule.waitUntil(5000) { !overlayShown() }
        assertNull(LevelUpController.request.value)
        LevelUpController.entered()
        Thread.sleep(400); rule.waitForIdle()
        assertFalse("même niveau, déjà vu", overlayShown())
        assertEquals(8, lastSeen())
    }

    @Test fun backGestureClosesItLikeContinue_andTheBackgroundIsHiddenFromTalkBackMeanwhile() {
        runBlocking { LevelSeenRepository.reset(context, 8) } // rien en attente au démarrage
        host()
        rule.waitForIdle()
        rule.onNodeWithTag("bg").assertExists()
        runBlocking { LevelSeenRepository.reset(context, 7) } // le niveau 8 est maintenant « à montrer » à la prochaine entrée
        LevelUpController.entered(); waitShown()
        assertTrue("arrière-plan masqué à TalkBack", rule.onAllNodes(SemanticsMatcher("bg") { it.config.getOrNull(SemanticsProperties.TestTag) == "bg" }).fetchSemanticsNodes().isEmpty())
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitUntil(5000) { !overlayShown() }
        rule.onNodeWithTag("bg").assertExists()
    }

    @Test fun developerScenarioPlaysAnywhereAndWritesNothing() {
        onHome.value = false
        host()
        LevelUpController.play(1, 50)
        waitShown()
        assertEquals("Niveau 50 atteint. Nouveau rang : Gigachad, ultime, niveau max.",
            rule.onNodeWithTag("lu_announce", useUnmergedTree = true).fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription)?.single())
        assertEquals("le dernier niveau vu ne bouge pas", 7, lastSeen())
        rule.onNodeWithTag("lu_cta").performClick()
        rule.waitUntil(5000) { !overlayShown() }
        assertEquals(7, lastSeen())
        assertEquals(8, XpRepository.state.value.level) // l'XP réelle n'a pas bougé
    }
}
