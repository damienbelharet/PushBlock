package com.pushblock.app.time

import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** État de l'horloge de confiance, pour le panneau développeur (phase 6). */
data class ClockStatus(val coherent: Boolean, val unconfirmed: Boolean, val provisional: Boolean, val anchor: TrustedAnchor)

/**
 * Ce que les écrans lisent de l'horloge de confiance, sans jamais l'avancer (§15.1). Seul `UsageTracker` avance l'horloge et publie ici.
 * Pur côté JVM : la source est installée au démarrage de l'appli ([com.pushblock.app.PushBlockApp]) ou par les tests.
 */
object ClockState {
    /** Source des horloges : [AndroidClockSource] dans l'appli, `FakeClockSource` dans les tests. */
    @Volatile var source: ClockSource? = null

    private val _today = MutableStateFlow<Long?>(null)

    /** Jour de confiance ; null avant le premier avancement. */
    val today: StateFlow<Long?> = _today.asStateFlow()

    private val _status = MutableStateFlow<ClockStatus?>(null)
    val status: StateFlow<ClockStatus?> = _status.asStateFlow()

    @Volatile private var last: Pair<Long, Long>? = null // (heure de confiance, elapsed) du dernier avancement
    @Volatile private var lastZone: ZoneId? = null

    /** Appelé par `UsageTracker` après chaque avancement (le jour se recalcule à l'identique : publiable avant l'écriture de l'ancre). */
    internal fun publish(t: TrustedTime, m: Moment) {
        last = t.nowMs to m.elapsedMs
        lastZone = m.zone
        _status.value = ClockStatus(t.coherent, t.unconfirmed, t.provisional, t.anchor)
        _today.value = t.day
    }

    private fun src(): ClockSource = source ?: error("ClockState.source non installée")

    /** elapsedRealtime : base de la grâce, du joker et de l'anti-rebond du blocage. */
    fun elapsedNow(): Long = src().elapsedMs()

    /** Heure de confiance estimée (affichage seulement) : dernière heure de confiance + temps écoulé ; null avant le premier avancement. */
    fun estimateNowMs(): Long? {
        val (now, elapsed) = last ?: return null
        return now + (elapsedNow() - elapsed).coerceAtLeast(0L)
    }

    /** Fuseau du dernier avancement ; null avant le premier. */
    fun zone(): ZoneId? = lastZone

    /** Tests : repart d'un état sans avancement (singleton de processus). */
    internal fun resetForTest() {
        last = null
        lastZone = null
        _status.value = null
        _today.value = null
    }
}
