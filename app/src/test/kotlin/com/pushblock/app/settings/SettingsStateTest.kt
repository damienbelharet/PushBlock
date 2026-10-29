package com.pushblock.app.settings

import com.pushblock.app.pushup.ViewMode
import com.pushblock.app.usage.UsageTimer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** Règle durcir / assouplir : durcissement immédiat, assouplissement au prochain VRAI minuit. */
class SettingsStateTest {
    private val base = SettingsState(AppSettings())

    @Test fun hardening_applies_immediately() {
        val s = base.request(
            base.requested.copy(
                thresholdMin = 10, pushUps = 20, emergencyPerDay = 1, emergencyMin = 2,
                packages = base.requested.packages + "com.tiktok", progressive = true,
            ),
        )
        assertEquals(10, s.active.thresholdMin)
        assertEquals(20, s.active.pushUps)
        assertEquals(1, s.active.emergencyPerDay)
        assertEquals(2, s.active.emergencyMin)
        assertTrue("com.tiktok" in s.active.packages)
        assertTrue(s.active.progressive)
        assertTrue(s.pending().isEmpty())
    }

    @Test fun loosening_is_pending_until_midnight() {
        val hard = base.request(base.requested.copy(progressive = true))
        val s = hard.request(
            hard.requested.copy(
                thresholdMin = 30, pushUps = 5, emergencyPerDay = 4, emergencyMin = 10,
                packages = emptySet(), progressive = false,
            ),
        )
        assertEquals(base.active.thresholdMin, s.active.thresholdMin)
        assertEquals(base.active.pushUps, s.active.pushUps)
        assertEquals(base.active.emergencyPerDay, s.active.emergencyPerDay)
        assertEquals(base.active.emergencyMin, s.active.emergencyMin)
        assertEquals(base.active.packages, s.active.packages)
        assertTrue(s.active.progressive)
        assertEquals("15 → 30 min demain", s.pendingFor("Seuil quotidien")!!.text())
        assertEquals(6, s.pending().size)
        assertEquals(base.active.packages, s.packagesPendingRemoval())

        val next = s.applyMidnight()
        assertEquals(30, next.active.thresholdMin)
        assertEquals(5, next.active.pushUps)
        assertTrue(next.active.packages.isEmpty())
        assertFalse(next.active.progressive)
        assertTrue(next.pending().isEmpty())
    }

    @Test fun hardening_after_pending_loosening_wins_and_returning_to_active_cancels_pending() {
        val loose = base.request(base.requested.copy(thresholdMin = 40))
        assertEquals(15, loose.active.thresholdMin)
        assertEquals(40, loose.requested.thresholdMin)
        // Revenir à la valeur active annule l'attente.
        assertTrue(loose.request(loose.requested.copy(thresholdMin = 15)).pending().isEmpty())
        // Durcir ensuite : actif tout de suite, plus d'attente.
        val hard = loose.request(loose.requested.copy(thresholdMin = 10))
        assertEquals(10, hard.active.thresholdMin)
        assertTrue(hard.pending().isEmpty())
        // Un assouplissement partiel reste en attente par rapport à l'actif.
        val partial = hard.request(hard.requested.copy(thresholdMin = 12))
        assertEquals(10, partial.active.thresholdMin)
        assertEquals("10 → 12 min demain", partial.pendingFor("Seuil quotidien")!!.text())
    }

    @Test fun removed_app_stays_monitored_and_readded_app_cancels_removal() {
        val removed = base.request(base.requested.copy(packages = emptySet()))
        assertEquals(base.active.packages, removed.active.packages)
        val back = removed.request(removed.requested.copy(packages = base.active.packages))
        assertTrue(back.pending().isEmpty())
    }

    @Test fun neutral_settings_apply_immediately_and_values_are_clamped() {
        val s = base.request(base.requested.copy(defaultMode = ViewMode.PROFILE, beep = true, thresholdMin = 1, pushUps = 999))
        assertEquals(ViewMode.PROFILE, s.active.defaultMode)
        assertTrue(s.active.beep)
        assertEquals(5, s.active.thresholdMin) // 1 -> 5 (borne)
        assertEquals(50, s.active.pushUps)
    }

    @Test fun nothing_can_lift_an_ongoing_block() {
        // Blocage en cours (cumul >= seuil) : assouplir le seuil ne change pas le seuil du minuteur.
        var state = base
        val t = UsageTimer(ZoneId.of("UTC"))
        t.applySettings(state.active.timerSettings(), 0L)
        t.onForegroundChanged("com.instagram.android", 0L)
        t.onTick(16 * 60_000L)
        assertTrue(t.state().blockRequired)
        state = state.request(state.requested.copy(thresholdMin = 120, packages = emptySet()))
        t.applySettings(state.active.timerSettings(), 16 * 60_000L)
        assertTrue(t.state().blockRequired)
        assertEquals(15 * 60_000L, t.state().thresholdMs)
        assertTrue("com.instagram.android" in t.state().packages)
    }

    @Test fun pending_applies_at_real_midnight_but_not_on_modified_clock() {
        val zone = ZoneId.of("Europe/Paris")
        fun at(d: Int, h: Int, m: Int) = LocalDateTime.of(2026, 10, d, h, m).atZone(zone).toInstant().toEpochMilli()
        var elapsed = 5_000_000L
        var state = base.request(base.requested.copy(thresholdMin = 40, emergencyPerDay = 4))
        val t = UsageTimer(zone, elapsedNow = { elapsed }, onRealMidnight = { state = state.applyMidnight(); state.active.timerSettings() })
        t.applySettings(state.active.timerSettings(), at(29, 23, 0))
        t.onTick(at(29, 23, 0))

        // Horloge avancée à la main au-delà de minuit (1 s réelle) : rien ne s'applique.
        elapsed += 1_000
        t.onTick(at(30, 5, 0))
        assertEquals(15, state.active.thresholdMin)
        assertEquals(15 * 60_000L, t.state().thresholdMs)
        assertEquals(2, t.state().emergencyPerDay)

        // Vrai minuit suivant (19 h réelles plus tard) : appliqué, urgences rechargées au nouveau total.
        elapsed += 19 * 60 * 60_000L
        t.onTick(at(31, 0, 1))
        assertEquals(40, state.active.thresholdMin)
        assertEquals(40 * 60_000L, t.state().thresholdMs)
        assertEquals(4, t.state().emergencyPerDay)
        assertEquals(4, t.state().emergencyLeft)
    }

    @Test fun usage_before_midnight_goes_to_previous_day() {
        val zone = ZoneId.of("Europe/Paris")
        fun at(d: Int, h: Int, m: Int, s: Int) = LocalDateTime.of(2026, 10, d, h, m, s).atZone(zone).toInstant().toEpochMilli()
        var elapsed = 1_000_000L
        val usage = mutableMapOf<Long, Long>()
        val t = UsageTimer(zone, elapsedNow = { elapsed }, onUsage = { d, ms -> usage[d] = (usage[d] ?: 0L) + ms })
        t.onForegroundChanged("com.instagram.android", at(29, 23, 59, 0))
        elapsed += 120_000
        t.onTick(at(30, 0, 1, 0))
        val d29 = at(29, 12, 0, 0).let { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toEpochDay() }
        assertEquals(60_000L, usage[d29])
        assertEquals(60_000L, usage[d29 + 1])
    }
}
