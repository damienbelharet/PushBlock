package com.pushblock.app.time

import java.time.ZoneId

/**
 * Horloges du téléphone simulées (PLAN_horloge_serie.md §15.1) : champs modifiables. Par défaut : API 34, pas d'heure réseau, numéro
 * de démarrage illisible (repli R8 sur la baisse d'elapsedRealtime).
 */
class FakeClockSource(
    var wallMs: Long = 0L,
    var elapsedMs: Long = 0L,
    var bootCount: Int? = null,
    var zone: ZoneId = ZoneId.of("Europe/Paris"),
    var networkMs: Long? = null,
    var autoTimeEnabled: Boolean = false,
    var apiLevel: Int = 34,
) : ClockSource {
    override fun read() = ClockReading(wallMs, elapsedMs, bootCount, zone, networkMs, autoTimeEnabled, apiLevel)

    override fun elapsedMs(): Long = elapsedMs

    /** Mort du processus précédent (`ApplicationExitInfo` simulé, en elapsedRealtime) ; null = inconnue (Q41). */
    var deathElapsedMs: Long? = null

    override fun lastDeathElapsedMs(): Long? = deathElapsedMs

    /**
     * Tests d'écran : installe cette source dans [ClockState] et publie un premier avancement (jour de confiance = jour de
     * [wallMs] dans [zone]), sans charger `UsageTracker`. À défaire par [ClockState.resetForTest] et `ClockState.source = null`.
     */
    fun installAndPublish() {
        ClockState.source = this
        val r = read()
        val t = TrustedClock.advance(null, r)
        ClockState.publish(t, Moment.of(t, r), r)
    }
}
