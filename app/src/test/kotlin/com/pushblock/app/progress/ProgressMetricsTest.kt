package com.pushblock.app.progress

import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.StatsData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressMetricsTest {
    private val today = 20_000L
    private val inputs = MetricInputs(
        StatsData(mapOf(today to DayStats(pushUps = 10))), today, 3 * 3_600_000L, 150,
        linkedMapOf("com.instagram.android" to 120 * 60_000L, "com.instagram.lite" to 15 * 60_000L), anyBlocked = false, storedRecord = 7,
        zone = java.time.ZoneId.systemDefault(),
    )

    @Test fun hub_lists_screen_then_one_card_per_monitored_app_then_activity() {
        assertEquals(listOf("screen", "app:com.instagram.android", "app:com.instagram.lite"), ProgressMetrics.screenKeys(inputs))
        assertEquals(listOf("pushups", "streak"), ProgressMetrics.activityKeys)
    }

    @Test fun resolve_picks_the_right_source_and_palette() {
        assertTrue(ProgressMetrics.resolve("screen", inputs).source is ScreenTotalSource)
        assertTrue(ProgressMetrics.resolve("pushups", inputs).source is PushUpsSource)
        val app = ProgressMetrics.resolve(ProgressMetricKey.app("com.instagram.lite"), inputs)
        assertTrue(app.source is AppSource)
        assertEquals(15 * 60_000L, app.source.goal(today)) // limite actuelle de l'appli
        assertEquals(MetricPalette.STREAK, ProgressMetrics.resolve("streak", inputs).palette)
        assertEquals("Temps d'écran total", ProgressMetrics.resolve("inconnu", inputs).title) // clé inconnue : écran total
    }

    @Test fun streak_record_never_drops_below_the_stored_record() {
        assertEquals(7, inputs.record)
    }
}
