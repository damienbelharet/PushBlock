package com.pushblock.app.horloge

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.pushblock.app.home.StreakRecordRepository
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.time.ClockSource
import com.pushblock.app.time.ClockState
import com.pushblock.app.time.FakeClockSource
import com.pushblock.app.ui.screen.HomeScreen
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.xp.LevelSeenRepository
import com.pushblock.app.xp.StreakSeenRepository
import com.pushblock.app.xp.XpRepository
import com.pushblock.app.xp.XpShownRepository
import com.pushblock.app.xp.journeyDataStore
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Phase 3b (PLAN_horloge_serie.md §15.3, fin du repli d'affichage) : l'Accueil RÉEL n'écrit rien de persisté avant le premier avancement
 * de l'horloge : ni le record de série (`StreakRecordRepository.raise`), ni la dernière série vue de la flamme
 * (`StreakSeenRepository.acknowledge`, appelé par `HomeSessionViewModel` avec la série affichée).
 * Téléphone avancé de 5 jours : sur son jour, la série vaudrait 8 ; sur le jour de confiance, 3.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AccueilAvantLePremierAvancementTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val compose = createAndroidComposeRule<ComponentActivity>()
    private var saved: ClockSource? = null
    private val streakSeen = intPreferencesKey("streak_seen")

    /** Nettoyage APRÈS la destruction de la composition (singletons de processus, voir LevelUpHostTest). */
    private val cleanup = object : ExternalResource() {
        override fun before() {
            saved = ClockState.source
            ClockState.resetForTest()
        }

        override fun after() = runBlocking {
            StreakSeenRepository.flush(); XpRepository.flush(); LevelSeenRepository.flush(); XpShownRepository.flush()
            context.journeyDataStore.edit { it.clear() }
            StreakSeenRepository.resetForTest(); XpRepository.resetForTest(); LevelSeenRepository.resetForTest(); XpShownRepository.resetForTest()
            StatsRepository.resetForTest()
            StreakRecordRepository.resetForTest(context)
            ClockState.resetForTest()
            ClockState.source = saved
        }
    }
    @get:Rule val chain: TestRule = RuleChain.outerRule(cleanup).around(compose)

    private suspend fun storedFlame(): Int? {
        StreakSeenRepository.flush()
        return context.journeyDataStore.data.first()[streakSeen]
    }

    @Test fun ni_record_ni_flamme_ecrits_avant_le_premier_avancement() = runBlocking {
        val zone = ZoneId.systemDefault()
        val phoneDay = LocalDate.now(zone).toEpochDay()
        val trusted = phoneDay - 5
        val noon = LocalDate.ofEpochDay(trusted).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        // Heure de confiance (réseau) 5 jours avant la date du téléphone ; aucune publication encore.
        val fake = FakeClockSource(wallMs = noon, elapsedMs = 5_000_000L, networkMs = noon, zone = zone)
        ClockState.source = fake
        StatsRepository.resetForTest()
        StreakRecordRepository.resetForTest(context)
        StreakSeenRepository.resetForTest()
        context.journeyDataStore.edit { it.remove(streakSeen) }
        // Première statistique 2 jours avant le jour de confiance (jour sous les limites).
        StatsRepository.addUsage(trusted - 2, "com.instagram.android", 60_000L)

        val onHome = mutableStateOf(true)
        compose.setContent {
            PushBlockTheme { if (onHome.value) HomeScreen(onPermissions = {}, onDevTools = {}, onFreeChallenge = {}, onBlockedChallenge = {}) }
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(10_000) // apparition et flamme jouées jusqu'au bout
        compose.waitForIdle()
        onHome.value = false // on quitte l'Accueil : la flamme vue est mémorisée à la sortie
        compose.waitForIdle()

        assertNull("flamme : aucune série vue écrite avant le premier avancement", storedFlame())
        assertEquals("record inchangé avant le premier avancement", 0, StreakRecordRepository.record.value)

        // Premier avancement : jour de confiance publié, l'Accueil s'affiche et écrit sur CE jour.
        fake.installAndPublish()
        assertEquals(trusted, ClockState.today.value)
        onHome.value = true
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(10_000)
        compose.waitForIdle()
        onHome.value = false
        compose.waitForIdle()
        // Phase 4b (§16.3, Q35) : la veille du jour de confiance, sans ligne, est sautée : série 2 (avant : 3).
        assertEquals("flamme vue = série du jour de confiance", 2, storedFlame())
        assertEquals("record = série du jour de confiance", 2, StreakRecordRepository.record.value)
    }
}
