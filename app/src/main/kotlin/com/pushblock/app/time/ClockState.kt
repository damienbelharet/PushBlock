package com.pushblock.app.time

import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** État de l'horloge de confiance, pour le panneau développeur (phase 6, §18.1). Le panneau lit l'horloge ici et nulle part ailleurs. */
data class ClockStatus(
    val coherent: Boolean,
    val unconfirmed: Boolean,
    val provisional: Boolean,
    val anchor: TrustedAnchor,
    /** Heure de confiance du dernier avancement (ms epoch). */
    val nowMs: Long = anchor.lastNowMs,
    /** Heure réseau lue au dernier avancement (ms epoch) ; null si aucune. */
    val networkMs: Long? = null,
    /** Le dernier avancement a reconnu un redémarrage du téléphone. */
    val rebooted: Boolean = false,
    /** L'heure réseau a déjà confirmé l'ancre dans ce démarrage. */
    val networkConfirmed: Boolean = anchor.networkConfirmed,
    /** Dernier changement de jour vu par ce processus ; null s'il n'y en a pas eu. */
    val lastChange: DayChange? = null,
)

/**
 * Ce que les écrans lisent de l'horloge de confiance, sans jamais l'avancer (§15.1). Seul `UsageTracker` avance l'horloge et publie ici.
 * Pur côté JVM : la source est installée au démarrage de l'appli ([com.pushblock.app.PushBlockApp]) ou par les tests.
 */
object ClockState {
    /** Source des horloges : [AndroidClockSource] dans l'appli, `FakeClockSource` dans les tests. */
    @Volatile var source: ClockSource? = null

    /** Repères DEV (§18.1) : reçoit chaque ligne de [ClockMarks] ; null = aucun repère (release, tests). */
    @Volatile var marker: ((String) -> Unit)? = null

    private val _today = MutableStateFlow<Long?>(null)

    /** Jour de confiance ; null avant le premier avancement. */
    val today: StateFlow<Long?> = _today.asStateFlow()

    private val _status = MutableStateFlow<ClockStatus?>(null)
    val status: StateFlow<ClockStatus?> = _status.asStateFlow()

    @Volatile private var last: Pair<Long, Long>? = null // (heure de confiance, elapsed) du dernier avancement
    @Volatile private var lastZone: ZoneId? = null
    private var marks = ClockMarks()

    /**
     * Appelé par `UsageTracker` après chaque avancement, sous son verrou (le jour se recalcule à l'identique : publiable avant
     * l'écriture de l'ancre). [r] : la lecture de cet avancement (heure réseau lue, API).
     */
    internal fun publish(t: TrustedTime, m: Moment, r: ClockReading) {
        last = t.nowMs to m.elapsedMs
        lastZone = m.zone
        val prev = _status.value
        val next = ClockStatus(
            t.coherent, t.unconfirmed, t.provisional, t.anchor,
            nowMs = t.nowMs, networkMs = r.networkMs, rebooted = t.rebooted, networkConfirmed = t.anchor.networkConfirmed,
            lastChange = t.dayChange ?: prev?.lastChange,
        )
        marker?.let { out -> marks.after(prev, next, t.dayChange, r.apiLevel).forEach(out) }
        _status.value = next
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
        marks = ClockMarks()
        _status.value = null
        _today.value = null
    }
}
