package com.pushblock.app.mouvement

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.pushblock.app.ui.components.ProvideAppearance
import com.pushblock.app.ui.components.rememberGauge
import com.pushblock.app.ui.screen.HomeSessionViewModel
import com.pushblock.app.ui.theme.PbMotion
import com.pushblock.app.xp.StreakSeenRepository
import com.pushblock.app.xp.journeyDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Session de l'Accueil (docs/PLAN_mouvement.md §21) : la cascade ne joue qu'UNE fois par session (onglet, sous-écran et retour du fond ne la rejouent pas), une
 * valeur changée glisse seule, une nouvelle activité (ViewModelStore neuf = tâche fermée) rejoue la cascade, la retenue de « LEVEL UP ! » vaut au début de
 * toute entrée, la flamme part de la dernière série vue persistée. Le ViewModel est fourni à la main (`ViewModelStore`).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class HomeSessionUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app: Application get() = ApplicationProvider.getApplicationContext()

    @Before fun clean() {
        runBlocking {
            StreakSeenRepository.resetForTest()
            app.journeyDataStore.edit { it.clear() }
            StreakSeenRepository.ensureLoaded(app) // lecture du DataStore hors du fil principal (le ViewModel de test n'a pas de vraie boucle principale)
        }
    }

    /** Le DataStore « journey » est partagé par tous les tests du JVM : on le vide pour ne rien laisser derrière. */
    @After fun leaveNoTrace() {
        // Hors du fil principal : une écriture du ViewModel peut tenir le verrou du dépôt et ne reprendre que sur le fil principal (qu'on laisse donc tourner).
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

    private fun newSession(): HomeSessionViewModel {
        val vm = ViewModelProvider(ViewModelStore(), ViewModelProvider.AndroidViewModelFactory(app))[HomeSessionViewModel::class.java]
        rule.waitUntil(5_000) { vm.streakLoaded }
        return vm
    }

    private class Probes {
        var ring = -1f; var other = -1f; var late = -1f; var flame = -1f
        val flameLog = mutableListOf<Float>()
    }

    private class Harness(session: HomeSessionViewModel) {
        var session by mutableStateOf(session)
        var screen by mutableStateOf(0) // 0 = Accueil, 1 = autre onglet / sous-écran
        var hold by mutableStateOf(false)
        var ring by mutableStateOf(40f)
        var other by mutableStateOf(20f)
        var streak by mutableStateOf(5)
        var late by mutableStateOf(true)
        val out = Probes()
    }

    /** Deux éléments de la carte 0 (anneau, autre), un élément d'une carte 5 visible ou non, et la flamme. */
    @Composable private fun Probe(h: Harness) {
        val s = h.session
        ProvideAppearance(s.appearance, s, h.hold) { a ->
            LaunchedEffect(a) { a.tracker.reportCard(0, 0, true, a.now) }
            LaunchedEffect(h.late) { a.tracker.reportCard(5, 5, h.late, a.now) }
            h.out.ring = rememberGauge("ring", h.ring / 100f, h.ring, a.reveal(0).p(PbMotion.GaugeFill)).number
            h.out.other = rememberGauge("other", h.other / 100f, h.other, a.reveal(0, 30).p(PbMotion.GaugeFill)).number
            h.out.late = rememberGauge("late", 0.8f, 80f, a.reveal(5).p(PbMotion.GaugeFill)).number
            val f = rememberGauge(HomeSessionViewModel.FLAME, 0f, h.streak.toFloat(), a.reveal(0).p(PbMotion.CountUp), PbMotion.CountUp, cascadeFromMemory = true).number
            h.out.flame = f
            val shown = kotlin.math.round(f) // le nombre affiché est arrondi
            if (h.out.flameLog.lastOrNull() != shown) h.out.flameLog += shown
        }
    }

    private fun start(h: Harness) {
        rule.mainClock.autoAdvance = false
        rule.setContent { key(h.session) { if (h.screen == 0) Probe(h) else Box { Text("autre écran") } } }
    }

    private fun step(ms: Long) {
        Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeBy(ms)
    }

    private fun leaveAndReturn(h: Harness, whileAway: () -> Unit = {}) {
        h.screen = 1
        step(50)
        whileAway()
        h.screen = 0
        step(16)
    }

    // ——— Pas de rejeu ———

    @Test fun tabRoundTripDoesNotReplayTheCascade() {
        val h = Harness(newSession())
        start(h)
        step(3_000)
        assertEquals(40f, h.out.ring, 0f)
        val now = h.session.appearance.now
        leaveAndReturn(h)
        assertEquals(40f, h.out.ring, 0f) // posé tout de suite, pas de retour à 0
        assertEquals(20f, h.out.other, 0f)
        assertTrue(h.session.appearance.now >= now)
    }

    @Test fun subScreenAndBackDoesNotReplayEither() {
        val h = Harness(newSession())
        start(h)
        step(3_000)
        leaveAndReturn(h)
        leaveAndReturn(h) // deux allers-retours
        assertEquals(40f, h.out.ring, 0f)
        step(500)
        assertEquals(40f, h.out.ring, 0f)
        assertEquals(20f, h.out.other, 0f)
    }

    @Test fun returningFromTheBackgroundDoesNotReplayEither() {
        val h = Harness(newSession())
        start(h)
        step(3_000)
        background()
        step(100)
        assertEquals(40f, h.out.ring, 0f)
    }

    // ——— Valeur changée entre deux apparitions ———

    @Test fun aChangedValueGlidesAloneAndTheOthersStayPlaced() {
        val h = Harness(newSession())
        start(h)
        step(3_000)
        leaveAndReturn(h) { h.ring = 70f }
        assertEquals(40f, h.out.ring, 0f) // part de l'ancienne valeur
        assertEquals(20f, h.out.other, 0f) // inchangée : posée
        step(200)
        assertTrue("en glissement : ${h.out.ring}", h.out.ring > 40f && h.out.ring < 70f)
        assertEquals(20f, h.out.other, 0f)
        step(2_000)
        assertEquals(70f, h.out.ring, 0f)
        assertEquals(20f, h.out.other, 0f)
    }

    @Test fun aNewActivityReplaysTheCascade() {
        val h = Harness(newSession())
        start(h)
        step(3_000)
        h.session = newSession() // tâche fermée puis relancée : ViewModelStore neuf
        step(100)
        assertTrue("cascade rejouée depuis 0 : ${h.out.ring}", h.out.ring < 40f)
        step(3_000)
        assertEquals(40f, h.out.ring, 0f)
    }

    // ——— Cascade interrompue ———

    @Test fun leavingMidCascadePlacesWhatStartedAndWhatNeverStartedPlaysAtItsFirstAppearance() {
        val h = Harness(newSession())
        h.late = false // carte hors écran : jamais visible
        start(h)
        step(100)
        assertTrue(h.out.ring > 0f && h.out.ring < 40f)
        leaveAndReturn(h)
        assertEquals(40f, h.out.ring, 0f) // déjà parti : posé à sa valeur finale
        assertEquals(0f, h.out.late, 0f) // jamais visible : pas encore parti
        h.late = true // elle devient visible
        step(100)
        assertTrue("joue à sa première apparition : ${h.out.late}", h.out.late > 0f && h.out.late < 80f)
        step(2_000)
        assertEquals(80f, h.out.late, 0f)
        assertEquals(40f, h.out.ring, 0f)
    }

    // ——— Retenue « LEVEL UP ! » ———

    @Test fun holdRetainsTheCascadeOfTheFirstEntry() {
        val h = Harness(newSession())
        h.hold = true
        start(h)
        step(1_000)
        assertEquals(-1L, h.session.appearance.now)
        assertEquals(0f, h.out.ring, 0f)
        h.hold = false
        step(3_000)
        assertEquals(40f, h.out.ring, 0f)
    }

    @Test fun holdAlsoRetainsTheGlidesOfALaterEntryUntilTheVeilCloses() {
        // Cas type : défi libre → pompes + montée → retour sur l'Accueil : l'anneau glisse après « Continuer », pas derrière le voile.
        val h = Harness(newSession())
        start(h)
        step(3_000)
        h.screen = 1
        step(50)
        h.ring = 70f
        h.hold = true
        h.screen = 0
        step(500)
        assertEquals(40f, h.out.ring, 0f) // ancienne valeur, figée derrière le voile
        assertEquals(20f, h.out.other, 0f)
        h.hold = false // « Continuer »
        step(200)
        assertTrue("glisse après le voile : ${h.out.ring}", h.out.ring > 40f && h.out.ring < 70f)
        step(2_000)
        assertEquals(70f, h.out.ring, 0f)
    }

    @Test fun holdNeverFreezesAValueThatChangesWhileTheHomeIsAlreadyVisible() {
        val h = Harness(newSession())
        start(h)
        step(3_000)
        h.hold = true // une montée devient en attente écran visible
        h.ring = 70f
        step(200)
        assertTrue("suit sa valeur : ${h.out.ring}", h.out.ring > 40f && h.out.ring < 70f)
        step(2_000)
        assertEquals(70f, h.out.ring, 0f)
    }

    // ——— Flamme ———

    private fun persistedStreak(): Int? = runBlocking { app.journeyDataStore.data.first()[intPreferencesKey("streak_seen")] }
    /** Attente en temps réel (l'écriture du DataStore se fait hors de l'horloge de test) : l'horloge automatique est rendue le temps de l'attente. */
    private fun waitPersisted(v: Int) {
        repeat(500) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() // l'écriture reprend sur le fil principal
            if (StreakSeenRepository.state.value?.value == v) return
            Thread.sleep(10)
        }
        throw AssertionError("série vue ${StreakSeenRepository.state.value?.value}, attendue $v")
    }

    /** Retour du fond : activité arrêtée puis reprise (ON_STOP, ON_START). L'horloge automatique est rendue le temps du changement d'état. */
    private fun background() {
        rule.mainClock.autoAdvance = true
        val scenario = rule.activityRule.scenario
        scenario.moveToState(Lifecycle.State.CREATED)
        scenario.moveToState(Lifecycle.State.RESUMED)
        rule.mainClock.autoAdvance = false
    }

    @Test fun streakFromFourToFivePlaysOnceThenNeverAgain() {
        runBlocking { StreakSeenRepository.acknowledge(app, 4) }
        val h = Harness(newSession())
        start(h)
        step(3_000)
        assertEquals(4f, h.out.flameLog.first(), 0f) // jamais depuis 0
        assertEquals(5f, h.out.flame, 0f)
        assertTrue(h.out.flameLog.toString(), h.out.flameLog.all { it == 4f || it == 5f })
        waitPersisted(5)
        assertEquals(5, persistedStreak())
        // onglet aller-retour
        h.out.flameLog.clear()
        leaveAndReturn(h)
        step(1_000)
        assertTrue(h.out.flameLog.toString(), h.out.flameLog.all { it == 5f })
        // retour du fond
        background()
        step(1_000)
        assertTrue(h.out.flameLog.toString(), h.out.flameLog.all { it == 5f })
        // nouvelle activité (tâche fermée puis relancée) : la série vue est déjà 5, rien ne se rejoue
        h.out.flameLog.clear()
        h.session = newSession()
        step(3_000)
        assertTrue(h.out.flameLog.toString(), h.out.flameLog.isNotEmpty() && h.out.flameLog.all { it == 5f })
    }

    private fun placedStreak(seen: Int?) {
        if (seen != null) runBlocking { StreakSeenRepository.acknowledge(app, seen) }
        val h = Harness(newSession())
        h.streak = 5
        start(h)
        step(3_000)
        assertTrue("vu=$seen : ${h.out.flameLog}", h.out.flameLog.all { it == 5f })
        waitPersisted(5) // la valeur courante est mémorisée (une série retombée puis remontée animera depuis elle)
        assertEquals(5, persistedStreak())
    }

    @Test fun unchangedStreakIsPlaced() = placedStreak(5)
    @Test fun fallenStreakIsPlaced() = placedStreak(9)
    @Test fun unrecordedStreakIsPlaced() = placedStreak(null)

    @Test fun streakIsHeldUnderLevelUpThenPlayedWhenTheVeilCloses() {
        runBlocking { StreakSeenRepository.acknowledge(app, 4) }
        val h = Harness(newSession())
        h.hold = true
        start(h)
        step(1_000)
        assertEquals(4f, h.out.flame, 0f) // figée à la dernière série vue
        assertEquals(4, persistedStreak()) // rien n'est mémorisé tant que rien n'a été montré
        h.hold = false
        step(3_000)
        assertEquals(5f, h.out.flame, 0f)
        waitPersisted(5)
        assertEquals(5, persistedStreak())
    }
}
