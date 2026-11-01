package com.pushblock.app.levelup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.pushblock.app.stats.ChallengeEntry
import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.FrozenDay
import com.pushblock.app.stats.StatsData
import com.pushblock.app.xp.InMemoryXpLedger
import com.pushblock.app.xp.LevelSeen
import com.pushblock.app.xp.LevelSeenRepository
import com.pushblock.app.xp.LevelUpDecision
import com.pushblock.app.xp.LevelUpPlan
import com.pushblock.app.xp.LevelUpTrigger
import com.pushblock.app.xp.XpInputs
import com.pushblock.app.xp.XpRepository
import com.pushblock.app.xp.Rank
import com.pushblock.app.xp.journeyDataStore
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Règle « niveau actuel > dernier niveau vu » et moment d'évaluation (pur). */
class LevelSeenTest {
    @Test fun pendingOnlyWhenTheLevelIsAboveTheLastSeen() {
        assertEquals(LevelUpPlan(7, 8), LevelSeen(7).pending(8))
        assertEquals(LevelUpPlan(6, 9), LevelSeen(6).pending(9))
        assertNull(LevelSeen(8).pending(8))
        assertNull(LevelSeen(9).pending(8))
        assertNull(LevelSeen(null).pending(8)) // rien d'enregistré : aucun écran
    }

    @Test fun firstLaunchOfThisVersionIsSilent() {
        assertEquals(LevelSeen(12), LevelSeen(null).reconciled(12))
        assertNull(LevelSeen(null).reconciled(12).pending(12))
    }

    @Test fun xpResetLowersTheLastSeenSoTheNextClimbIsShown() {
        val r = LevelSeen(8).reconciled(1)
        assertEquals(LevelSeen(1), r)
        assertEquals(LevelUpPlan(1, 2), r.pending(2))
    }

    @Test fun anAcknowledgedClimbIsNeverReplayed() {
        val seen = LevelSeen(7)
        val plan = seen.pending(10)!!
        val after = seen.acknowledged(plan.to)
        assertNull(after.pending(10))
        assertEquals(LevelUpPlan(10, 11), after.pending(11)) // et la suivante est montrée
        assertEquals(LevelSeen(10), after.acknowledged(8)) // jamais plus bas
    }

    private fun decide(onHome: Boolean = true, resumed: Boolean = true, ready: Boolean = true, seen: LevelSeen? = LevelSeen(7), level: Int = 8, active: Boolean = false) =
        LevelUpTrigger.decide(onHome, resumed, ready, seen, level, active)

    @Test fun triggerShowsOnlyOnTheHomeScreen_resumed_loaded_andNotAlreadyShowing() {
        assertEquals(LevelUpDecision.Show(LevelUpPlan(7, 8)), decide())
        assertEquals(LevelUpDecision.Nothing, decide(onHome = false)) // défi, écran de fin, onboarding, écrans développeur…
        assertEquals(LevelUpDecision.Nothing, decide(resumed = false))
        assertEquals(LevelUpDecision.Nothing, decide(ready = false))
        assertEquals(LevelUpDecision.Nothing, decide(seen = null))
        assertEquals(LevelUpDecision.Nothing, decide(active = true))
        assertEquals(LevelUpDecision.Nothing, decide(seen = LevelSeen(8)))
    }

    @Test fun triggerReconcilesBeforeShowing() {
        assertEquals(LevelUpDecision.Reconcile, decide(seen = LevelSeen(null), level = 5))
        assertEquals(LevelUpDecision.Reconcile, decide(seen = LevelSeen(9), level = 3))
    }

    @Test fun announcementIsExactAndOnlyMentionsARankWhenItChanges() {
        assertEquals("Niveau 10 atteint. Nouveau rang : Athlète, super rare.", LevelUpText.announcement(9, 10))
        assertEquals("Niveau 8 atteint.", LevelUpText.announcement(7, 8))
        assertEquals("Niveau 11 atteint. Nouveau rang : Athlète, super rare.", LevelUpText.announcement(8, 11))
        assertEquals("Niveau 9 atteint.", LevelUpText.announcement(6, 9))
        assertEquals("Niveau 50 atteint. Nouveau rang : Gigachad, ultime, niveau max.", LevelUpText.announcement(1, 50))
        assertEquals("ULTIME · NIVEAU MAX", LevelUpText.rarityLabel(Rank.GIGACHAD))
        assertEquals("SUPER RARE", LevelUpText.rarityLabel(Rank.ATHLETE))
    }
}

/** Vibrations (pures) : légère par niveau, forte au déverrouillage, rien d'intermédiaire en mode rapide, une seule sans animations. */
class LevelUpHapticsTest {
    private class Recorder : LevelUpHaptics {
        val log = mutableListOf<String>()
        override fun light() { log += "light" }
        override fun strong() { log += "strong" }
    }

    private fun playUntil(tl: LevelUpTimeline, steps: List<Long>): List<String> {
        val r = Recorder()
        var last = -1L
        steps.forEach { ms -> LevelUpHapticPlan.due(tl, last, ms).forEach { LevelUpHapticPlan.play(r, it) }; last = ms }
        return r.log
    }

    private fun frames(tl: LevelUpTimeline) = (0..tl.endMs step 16).toList()

    @Test fun oneLightPerLevel_9to12() { // 9 → 12 : pas de rang (Athlète dès 10 : 10 est le rang)
        val tl = LevelUpTimeline(10, 13)
        assertEquals(listOf("light", "light", "light"), playUntil(tl, frames(tl)))
    }

    @Test fun strongAtTheUnlockOfARank_andLightForTheOtherLevels_8to11() {
        val tl = LevelUpTimeline(8, 11)
        assertEquals(listOf("light", "strong", "light"), playUntil(tl, frames(tl)))
    }

    @Test fun fastModeHasNoIntermediateVibration_1to50() {
        val tl = LevelUpTimeline(1, 50)
        assertEquals(listOf("strong"), playUntil(tl, frames(tl)))
    }

    @Test fun fastModeEndingOnAPlainLevelVibratesOnceForThatLevel() {
        val tl = LevelUpTimeline(10, 15) // 5 niveaux, aucun rang : seul le dernier
        assertEquals(listOf("light"), playUntil(tl, frames(tl)))
    }

    @Test fun skippingStopsTheRemainingVibrations() {
        val tl = LevelUpTimeline(8, 11)
        assertEquals(listOf("light"), playUntil(tl, (0..2000L step 16).toList())) // appui à 2 s : le déverrouillage (3 220) ne vibre pas
    }

    @Test fun withoutAnimationsOneVibration_strongOnlyIfTheRankChanges() {
        assertEquals(true, LevelUpHapticPlan.withoutAnimation(LevelUpTimeline(9, 10)).strong)
        assertEquals(false, LevelUpHapticPlan.withoutAnimation(LevelUpTimeline(7, 8)).strong)
    }
}

/** Après une reconstruction de l'XP depuis l'historique : aucun écran, même si le niveau monte. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LevelUpRebuildTest {
    /** Le DataStore « journey » est partagé par tous les tests du JVM : on le vide pour ne rien laisser derrière (jour de départ, dernier niveau vu). */
    @After fun leaveNoTrace() = runBlocking {
        XpRepository.flush(); LevelSeenRepository.flush()
        ApplicationProvider.getApplicationContext<Context>().journeyDataStore.edit { it.clear() }
        XpRepository.resetForTest(); LevelSeenRepository.resetForTest()
    }

    /** L'XP ne baisse jamais : une reconstruction n'enlève rien, et la rejouer ne crédite rien de plus. */
    @Test fun rebuildFromHistoryNeverLowersTheXpAndIsIdempotent() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        XpRepository.resetForTest(); LevelSeenRepository.resetForTest()
        XpRepository.ensureLoaded(context, today = 103, ledger = InMemoryXpLedger())
        LevelSeenRepository.ensureLoaded(context)
        val frozen = FrozenDay(0, emptyMap(), 50, true, setOf("ig"))
        val stats = StatsData(mapOf(100L to DayStats(challenges = 1, freeChallenges = 1, freePushUps = 60, pushUps = 60, challengeLog = listOf(ChallengeEntry(1_000_000L, 60)), frozen = frozen)))
        val inputs = XpInputs(stats, today = 103, thresholdsMs = emptyMap(), blockedNow = false, dailyGoal = 50)
        XpRepository.rebuildFromHistory(context, inputs, fromDay = 100)
        val first = XpRepository.state.value.totalXp
        assertTrue(first > 0)
        XpRepository.rebuildFromHistory(context, inputs, fromDay = 100)
        assertEquals(first, XpRepository.state.value.totalXp)
        XpRepository.rebuildFromHistory(context, XpInputs(StatsData(), 103, emptyMap(), false, 50), fromDay = 100)
        assertTrue(XpRepository.state.value.totalXp >= first)
        XpRepository.flush()
    }

    @Test fun rebuildFromHistoryMarksTheResultingLevelAsSeenBeforeAnyScreen() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        XpRepository.resetForTest(); LevelSeenRepository.resetForTest()
        XpRepository.ensureLoaded(context, today = 103, ledger = InMemoryXpLedger())
        LevelSeenRepository.ensureLoaded(context)
        LevelSeenRepository.reconcile(context, XpRepository.state.value.level) // premier lancement : niveau 1 vu
        assertEquals(1, LevelSeenRepository.state.value?.lastSeen)

        val frozen = FrozenDay(0, emptyMap(), 50, true, setOf("ig"))
        val stats = StatsData(mapOf(100L to DayStats(challenges = 1, freeChallenges = 1, freePushUps = 60, pushUps = 60, challengeLog = listOf(ChallengeEntry(1_000_000L, 60)), frozen = frozen)))
        XpRepository.rebuildFromHistory(context, XpInputs(stats, today = 103, thresholdsMs = emptyMap(), blockedNow = false, dailyGoal = 50), fromDay = 100)

        val level = XpRepository.state.value.level
        assertTrue("la reconstruction doit faire monter le niveau (niveau $level)", level > 1)
        assertEquals(level, LevelSeenRepository.state.value?.lastSeen)
        assertNull(LevelSeenRepository.state.value?.pending(level)) // aucun écran
        // Garantie de durabilité : AU RETOUR de rebuildFromHistory (sans aucun flush), la valeur est déjà dans le stockage. Un kill du
        // processus juste après ne peut donc pas faire rejouer la montée.
        assertEquals(level, context.journeyDataStore.data.first()[intPreferencesKey("level_seen")])
        XpRepository.flush()
    }
}
