package com.pushblock.app.time

import java.time.LocalDate
import java.time.ZoneId
import org.junit.rules.ExternalResource

/**
 * Tests d'écran (décision du 15/11, option C, point 4) : publie le jour de confiance [day] dans [ClockState] par une
 * [FakeClockSource] (midi de ce jour dans le fuseau du test), sans charger `UsageTracker`. Remet tout en place à la fin
 * (`ClockState` est un singleton de processus).
 */
class TrustedDayRule(
    private val day: Long = LocalDate.now().toEpochDay(),
    private val zone: ZoneId = ZoneId.systemDefault(),
) : ExternalResource() {
    private var saved: ClockSource? = null
    val clock = FakeClockSource(zone = zone, elapsedMs = 5_000_000L)

    override fun before() {
        saved = ClockState.source
        clock.wallMs = LocalDate.ofEpochDay(day).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        clock.installAndPublish()
    }

    override fun after() {
        ClockState.resetForTest()
        ClockState.source = saved
    }
}
