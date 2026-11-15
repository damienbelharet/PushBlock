package com.pushblock.app.settings

import com.pushblock.app.pushup.ViewMode
import com.pushblock.app.usage.TimerHarness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** Règle durcir / assouplir : durcissement immédiat, assouplissement au prochain VRAI minuit. */
class SettingsStateTest {
    private val ig = "com.instagram.android"
    private val lite = "com.instagram.lite"
    private val tiktok = "com.zhiliaoapp.musically"
    private val base = SettingsState(AppSettings())

    /** Même seuil (minutes) pour toutes les applis du réglage. */
    private fun AppSettings.allThresholds(min: Int) = copy(apps = apps.mapValues { min })
    private fun SettingsState.threshold(pkg: String = ig) = active.apps.getValue(pkg)

    @Test fun hardening_applies_immediately() {
        val s = base.request(
            base.requested.allThresholds(10).copy(
                pushUps = 20, emergencyPerDay = 1, emergencyMin = 2,
                apps = base.requested.apps.mapValues { 10 } + (tiktok to 20), progressive = true,
            ),
        )
        assertEquals(10, s.threshold())
        assertEquals(10, s.threshold(lite))
        assertEquals(20, s.threshold(tiktok))
        assertEquals(20, s.active.pushUps)
        assertEquals(1, s.active.emergencyPerDay)
        assertEquals(2, s.active.emergencyMin)
        assertTrue(tiktok in s.active.packages)
        assertTrue(s.active.progressive)
        assertTrue(s.pending().isEmpty())
    }

    @Test fun loosening_is_pending_until_midnight() {
        val hard = base.request(base.requested.copy(progressive = true))
        val s = hard.request(
            hard.requested.copy(
                pushUps = 5, emergencyPerDay = 4, emergencyMin = 10,
                apps = emptyMap(), progressive = false,
            ),
        )
        assertEquals(base.active.apps, s.active.apps)
        assertEquals(base.active.pushUps, s.active.pushUps)
        assertEquals(base.active.emergencyPerDay, s.active.emergencyPerDay)
        assertEquals(base.active.emergencyMin, s.active.emergencyMin)
        assertEquals(base.active.packages, s.active.packages)
        assertTrue(s.active.progressive)
        assertEquals(5, s.pending().size) // pompes, 2 urgences, difficulté, applis retirées
        assertEquals(base.active.packages, s.packagesPendingRemoval())

        val next = s.applyMidnight()
        assertEquals(5, next.active.pushUps)
        assertTrue(next.active.packages.isEmpty())
        assertFalse(next.active.progressive)
        assertTrue(next.pending().isEmpty())
    }

    @Test fun hardening_after_pending_loosening_wins_and_returning_to_active_cancels_pending() {
        val loose = base.request(base.requested.allThresholds(40))
        assertEquals(15, loose.threshold())
        assertEquals(40, loose.requested.apps.getValue(ig))
        // Revenir à la valeur active annule l'attente.
        assertTrue(loose.request(loose.requested.allThresholds(15)).pending().isEmpty())
        // Durcir ensuite : actif tout de suite, plus d'attente.
        val hard = loose.request(loose.requested.allThresholds(10))
        assertEquals(10, hard.threshold())
        assertTrue(hard.pending().isEmpty())
        // Un assouplissement partiel reste en attente par rapport à l'actif.
        val partial = hard.request(hard.requested.allThresholds(12))
        assertEquals(10, partial.threshold())
        assertEquals("10 min → 12 min demain", partial.pendingFor("Seuil Instagram")!!.text())
    }

    @Test fun removed_app_stays_monitored_and_readded_app_cancels_removal() {
        val removed = base.request(base.requested.copy(apps = emptyMap()))
        assertEquals(base.active.packages, removed.active.packages)
        val back = removed.request(removed.requested.copy(apps = base.active.apps))
        assertTrue(back.pending().isEmpty())
    }

    @Test fun neutral_settings_apply_immediately_and_values_are_clamped() {
        val s = base.request(base.requested.allThresholds(1).copy(defaultMode = ViewMode.PROFILE, beep = true, pushUps = 999))
        assertEquals(ViewMode.PROFILE, s.active.defaultMode)
        assertTrue(s.active.beep)
        assertEquals(5, s.threshold()) // 1 -> 5 (borne)
        assertEquals(50, s.active.pushUps)
    }

    @Test fun nothing_can_lift_an_ongoing_block() {
        // Blocage en cours (cumul >= seuil) : assouplir le seuil ne change pas le seuil du minuteur.
        var state = base
        val t = TimerHarness(ZoneId.of("UTC"))
        t.applySettings(state.active.timerSettings(), 0L)
        t.onForegroundChanged(ig, 0L)
        t.onTick(16 * 60_000L)
        assertTrue(t.state().isBlocked(ig))
        state = state.request(state.requested.copy(apps = emptyMap()))
        t.applySettings(state.active.timerSettings(), 16 * 60_000L)
        assertTrue(t.state().isBlocked(ig))
        assertEquals(15 * 60_000L, t.state().thresholdMs(ig))
        assertTrue(ig in t.state().packages)
        // Monter le seuil ne lève pas non plus le blocage.
        state = state.request(state.requested.copy(apps = AppSettings().allThresholds(120).apps))
        t.applySettings(state.active.timerSettings(), 16 * 60_000L)
        assertTrue(t.state().isBlocked(ig))
        assertEquals(15 * 60_000L, t.state().thresholdMs(ig))
    }

    @Test fun pending_applies_at_real_midnight_but_not_on_modified_clock() {
        val zone = ZoneId.of("Europe/Paris")
        fun at(d: Int, h: Int, m: Int) = LocalDateTime.of(2026, 10, d, h, m).atZone(zone).toInstant().toEpochMilli()
        var elapsed = 5_000_000L
        var state = base.request(base.requested.allThresholds(40).copy(emergencyPerDay = 4))
        val t = TimerHarness(zone, elapsedNow = { elapsed }, onRealMidnight ={ state = state.applyMidnight(); state.active.timerSettings() })
        t.applySettings(state.active.timerSettings(), at(29, 23, 0))
        t.onTick(at(29, 23, 0))

        // Horloge avancée à la main au-delà de minuit (1 s réelle) : rien ne s'applique.
        elapsed += 1_000
        t.onTick(at(30, 5, 0))
        assertEquals(15, state.threshold())
        assertEquals(15 * 60_000L, t.state().thresholdMs(ig))
        assertEquals(2, t.state().emergencyPerDay)

        // Vrai minuit suivant (19 h réelles plus tard) : appliqué, urgences rechargées au nouveau total.
        elapsed += 19 * 60 * 60_000L
        t.onTick(at(31, 0, 1))
        assertEquals(40, state.threshold())
        assertEquals(40 * 60_000L, t.state().thresholdMs(ig))
        assertEquals(4, t.state().emergencyPerDay)
        assertEquals(4, t.state().emergencyLeft)
    }

    @Test fun usage_before_midnight_goes_to_previous_day() {
        val zone = ZoneId.of("Europe/Paris")
        fun at(d: Int, h: Int, m: Int, s: Int) = LocalDateTime.of(2026, 10, d, h, m, s).atZone(zone).toInstant().toEpochMilli()
        var elapsed = 1_000_000L
        val usage = mutableMapOf<Long, Long>()
        val t = TimerHarness(zone, elapsedNow = { elapsed }, onUsage ={ d, _, ms -> usage[d] = (usage[d] ?: 0L) + ms })
        t.onForegroundChanged(ig, at(29, 23, 59, 0))
        elapsed += 120_000
        t.onTick(at(30, 0, 1, 0))
        val d29 = at(29, 12, 0, 0).let { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toEpochDay() }
        assertEquals(60_000L, usage[d29])
        assertEquals(60_000L, usage[d29 + 1])
    }

    // --- Règle durcir / assouplir appliquée appli par appli ---

    @Test fun lowering_one_app_threshold_is_immediate_raising_another_waits() {
        val s = base.request(base.requested.copy(apps = mapOf(ig to 10, lite to 30)))
        assertEquals(10, s.threshold(ig)) // baissé : immédiat
        assertEquals(15, s.threshold(lite)) // monté : demain
        assertEquals("15 min → 30 min demain", s.pendingFor("Seuil Instagram Lite")!!.text())
        assertEquals(30, s.applyMidnight().threshold(lite))
        assertEquals(30, s.pendingThresholdFor(lite))
        assertEquals(null, s.pendingThresholdFor(ig))
    }

    @Test fun adding_an_app_is_immediate_removing_waits_until_midnight() {
        val s = base.request(base.requested.copy(apps = base.requested.apps - lite + (tiktok to 25)))
        assertEquals(25, s.threshold(tiktok)) // ajoutée : surveillée tout de suite
        assertTrue(lite in s.active.apps) // retirée : encore surveillée
        assertEquals(setOf(lite), s.packagesPendingRemoval())
        val next = s.applyMidnight()
        assertFalse(lite in next.active.apps)
        assertTrue(tiktok in next.active.apps)
    }

    @Test fun indicative_screen_limit_applies_immediately_both_ways_and_never_waits() {
        assertEquals(180, AppSettings().screenLimitMin)
        val up = base.request(base.requested.copy(screenLimitMin = 300))
        assertEquals(300, up.active.screenLimitMin)
        val down = up.request(up.requested.copy(screenLimitMin = 60)) // assouplir : pas d'attente pour un réglage sans effet sur le blocage
        assertEquals(60, down.active.screenLimitMin)
        assertEquals(60, down.requested.screenLimitMin)
        assertTrue(down.pending().isEmpty())
        val change = base.changes(base.requested.copy(screenLimitMin = 60)).single()
        assertTrue(change.immediate)
        assertEquals("Limite d'écran indicative : 3 h → 1 h", change.text())
    }

    @Test fun indicative_screen_limit_is_clamped_to_30_min_to_8_h() {
        assertEquals(30, AppSettings(screenLimitMin = 0).clamped().screenLimitMin)
        assertEquals(480, AppSettings(screenLimitMin = 900).clamped().screenLimitMin)
        assertEquals(450, (AppSettings(screenLimitMin = 450).clamped().screenLimitMin))
    }
}
