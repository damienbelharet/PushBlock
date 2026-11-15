package com.pushblock.app.horloge

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.time.ClockSource
import com.pushblock.app.time.ClockState
import com.pushblock.app.time.FakeClockSource
import com.pushblock.app.time.TrustedAnchor
import com.pushblock.app.usage.UsageSnapshot
import com.pushblock.app.usage.UsageStore
import com.pushblock.app.usage.UsageTracker
import com.pushblock.app.xp.XpRepository
import com.pushblock.app.xp.journeyDataStore
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/*
 * Phase 3a (PLAN_horloge_serie.md §15.7, décision du 15/11 option C) : UsageTracker réel sous Robolectric, horloges simulées.
 * Une seule méthode par classe : DataStore et dépôts sont des singletons de processus.
 */

/**
 * Défi terminé PENDANT le chargement : il attend la fin du chargement, puis il est crédité une seule fois (stats et XP).
 * Puis `onClockEvent` avance l'horloge de confiance (P21).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DefiPendantLeChargementTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private var saved: ClockSource? = null

    @After fun clean() = runBlocking {
        UsageTracker.resetForTest()
        StatsRepository.resetForTest()
        XpRepository.flush()
        ctx.journeyDataStore.edit { it.clear() }
        XpRepository.resetForTest()
        ClockState.resetForTest()
        ClockState.source = saved
    }

    @Test fun defi_termine_pendant_le_chargement_credite_apres_une_seule_fois() = runBlocking {
        saved = ClockState.source
        val now = System.currentTimeMillis() // l'XP garde son horloge murale jusqu'à la phase 4 : même instant
        val fake = FakeClockSource(wallMs = now, elapsedMs = 5_000_000L, networkMs = now, zone = ZoneId.systemDefault())
        ClockState.source = fake
        UsageTracker.resetForTest()
        StatsRepository.resetForTest()

        val done = launch(Dispatchers.Default) { UsageTracker.completeChallenge("com.instagram.android", 0L, 20) }
        delay(200)
        assertTrue("le défi attend la fin du chargement", done.isActive)
        assertTrue("rien compté avant", StatsRepository.data.value.days.values.all { it.challenges == 0 })

        UsageTracker.ensureLoaded(ctx)
        done.join()
        XpRepository.flush()
        val today = ClockState.today.value
        assertNotNull(today)
        assertEquals("défi compté une fois", 1, StatsRepository.data.value.days[today]?.challenges)
        assertEquals("XP des pompes créditée une fois", 1, XpRepository.entriesOfDay(today!!).count { it.key.startsWith("pushups:") })

        // P21 : un événement d'horloge avance l'horloge (11 h réelles, réseau compris) : le jour de confiance change.
        fake.wallMs += 11 * 3_600_000L
        fake.elapsedMs += 11 * 3_600_000L
        fake.networkMs = fake.wallMs
        val before = ClockState.status.value!!.anchor.lastElapsedMs
        UsageTracker.onClockEvent("ACTION_TIME_CHANGED (test)")
        assertEquals("onClockEvent a avancé l'horloge", fake.elapsedMs, ClockState.status.value!!.anchor.lastElapsedMs)
        assertTrue(before < fake.elapsedMs)
    }
}

/** Ancre et grâce en elapsed relues (§15.2) ; les anciennes clés murales ne sont plus écrites (Q27). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UsageStoreAnchorTest {
    @Test fun ancre_et_grace_elapsed_relues() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val anchor = TrustedAnchor(1_793_000_000_000L, 5_000_000L, 12, "Europe/Paris", 20_390L, 5_100_000L, 1_793_000_100_000L, provisional = true)
        val s = UsageSnapshot(
            used = mapOf("a" to 1_000L), dayEpoch = 20_390L, thresholds = mapOf("a" to 60_000L),
            graceUntil = mapOf("a" to 1_793_000_200_000L), lastWallMs = 1L, lastElapsedMs = 2L,
            graceUntilElapsed = mapOf("a" to 5_400_000L), anchor = anchor.encode(),
        )
        UsageStore.save(ctx, s)
        val back = UsageStore.load(ctx)!!
        assertEquals(anchor, TrustedAnchor.decode(back.anchor))
        assertEquals(mapOf("a" to 5_400_000L), back.graceUntilElapsed)
        assertTrue("ancienne grâce murale effacée", back.graceUntil.isEmpty())
        assertEquals("anciennes clés murales effacées", Long.MIN_VALUE, back.lastWallMs)
        assertEquals(Long.MIN_VALUE, back.lastElapsedMs)
    }
}
