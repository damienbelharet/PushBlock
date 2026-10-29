package com.pushblock.app.usage

import com.pushblock.app.service.MonitorNotificationModel
import com.pushblock.app.service.MonitorNotificationModel.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonitorNotificationModelTest {
    private val now = 1_000_000L
    private val base = UsageState(
        foregroundPackage = "com.instagram.android", usedMs = 60_000L, thresholdMs = 300_000L,
        packages = setOf("com.instagram.android"),
    )

    @Test fun countingGivesCountdownToBlock() {
        val m = MonitorNotificationModel.from(base.copy(counting = true), now)
        assertEquals(Kind.COUNTDOWN_BLOCK, m.kind)
        assertEquals(now + 240_000L, m.endMs)
        assertEquals("Instagram — temps restant avant blocage", m.text)
        assertTrue(m.usesChronometer)
    }

    @Test fun notCountingGivesFixedRemaining() {
        val m = MonitorNotificationModel.from(base.copy(foregroundPackage = "com.other"), now)
        assertEquals(Kind.FIXED, m.kind)
        assertEquals("04:00 restantes aujourd'hui", m.text)
        assertFalse(m.usesChronometer)
    }

    @Test fun graceCountsDownToGraceEnd() {
        val m = MonitorNotificationModel.from(base.copy(counting = true, graceUntilMs = now + 30_000L), now)
        assertEquals(Kind.COUNTDOWN_GRACE, m.kind)
        assertEquals(now + 30_000L, m.endMs)
    }

    @Test fun blockRequiredIsFixed() {
        val m = MonitorNotificationModel.from(base.copy(usedMs = 300_000L, blockRequired = true), now)
        assertEquals(Kind.FIXED, m.kind)
        assertEquals("Instagram bloqué — défi requis", m.text)
    }

    @Test fun stateKeyIgnoresEndDrift() {
        val a = MonitorNotificationModel.from(base.copy(counting = true), now)
        val b = MonitorNotificationModel.from(base.copy(counting = true, usedMs = 61_000L), now + 1_000L)
        assertEquals(a.stateKey, b.stateKey)
    }
}
