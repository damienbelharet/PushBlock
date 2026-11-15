package com.pushblock.app.usage

import com.pushblock.app.service.MonitorNotificationModel
import com.pushblock.app.service.MonitorNotificationModel.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonitorNotificationModelTest {
    private val now = 1_000_000L
    private val ig = "com.instagram.android"
    private val tt = "com.zhiliaoapp.musically"
    private val base = UsageState(
        foregroundPackage = ig,
        usage = mapOf(ig to AppUsage(60_000L, 300_000L)),
    )

    /** Phase 3 : grâce en elapsedRealtime, chronomètre en heure murale ; ici les deux horloges valent [now] (mêmes attendus). */
    private fun fromSameClock(s: UsageState, now: Long) = MonitorNotificationModel.from(s, now, now)

    @Test fun graceEndIsConvertedToWallClockForTheChronometer() {
        val m = MonitorNotificationModel.from(base.copy(counting = true, graceUntilElapsed = mapOf(ig to 5_030_000L)), 5_000_000L, now)
        assertEquals(Kind.COUNTDOWN_GRACE, m.kind)
        assertEquals("fin murale = heure murale + reste en elapsed", now + 30_000L, m.endMs)
    }

    @Test fun countingGivesCountdownToBlock() {
        val m = fromSameClock(base.copy(counting = true), now)
        assertEquals(Kind.COUNTDOWN_BLOCK, m.kind)
        assertEquals(now + 240_000L, m.endMs)
        assertEquals("Instagram — temps restant avant blocage", m.text)
        assertTrue(m.usesChronometer)
    }

    @Test fun notCountingGivesFixedRemaining() {
        val m = fromSameClock(base.copy(foregroundPackage = "com.other"), now)
        assertEquals(Kind.FIXED, m.kind)
        assertEquals("Instagram 04:00", m.text)
        assertFalse(m.usesChronometer)
    }

    @Test fun graceCountsDownToGraceEnd() {
        val m = fromSameClock(base.copy(counting = true, graceUntilElapsed = mapOf(ig to now + 30_000L)), now)
        assertEquals(Kind.COUNTDOWN_GRACE, m.kind)
        assertEquals(now + 30_000L, m.endMs)
    }

    @Test fun blockRequiredIsFixed() {
        val m = fromSameClock(base.copy(usage = mapOf(ig to AppUsage(300_000L, 300_000L)), blocked = setOf(ig)), now)
        assertEquals(Kind.FIXED, m.kind)
        assertEquals("Instagram bloquée — défi requis", m.text)
    }

    @Test fun stateKeyIgnoresEndDrift() {
        val a = fromSameClock(base.copy(counting = true), now)
        val b = fromSameClock(base.copy(counting = true, usage = mapOf(ig to AppUsage(61_000L, 300_000L))), now + 1_000L)
        assertEquals(a.stateKey, b.stateKey)
    }

    private val two = UsageState(
        foregroundPackage = "com.other",
        usage = mapOf(ig to AppUsage(180_000L, 300_000L), tt to AppUsage(300_000L, 1_500_000L)),
    )

    @Test fun countdownIsForTheForegroundAppOnly() {
        val m = fromSameClock(two.copy(foregroundPackage = tt, counting = true), now)
        assertEquals(Kind.COUNTDOWN_BLOCK, m.kind)
        assertEquals("TikTok — temps restant avant blocage", m.text)
        assertEquals(now + 1_200_000L, m.endMs)
    }

    @Test fun outsideCountingEveryAppShowsItsRemainingTime() {
        val m = fromSameClock(two, now)
        assertEquals(Kind.FIXED, m.kind)
        assertEquals("Instagram 02:00 · TikTok 20:00", m.text)
    }

    @Test fun blockedAppIsNamedAndOthersAreNot() {
        val s = two.copy(blocked = setOf(tt))
        assertEquals("TikTok bloquée — défi requis", fromSameClock(s, now).text)
        // Instagram au premier plan et en comptage : son propre compte à rebours, TikTok bloquée n'y change rien.
        val ig = fromSameClock(s.copy(foregroundPackage = this.ig, counting = true), now)
        assertEquals(Kind.COUNTDOWN_BLOCK, ig.kind)
        assertEquals("Instagram — temps restant avant blocage", ig.text)
    }
}
