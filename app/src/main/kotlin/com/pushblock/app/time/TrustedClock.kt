package com.pushblock.app.time

import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

/**
 * Horloge de confiance (docs/PLAN_horloge_serie.md §5, décisions du §12).
 * Module PUR : aucun appel Android, aucune horloge système. Tout ce qui vient du téléphone est une entrée ([ClockReading]).
 */

/** Ce que le téléphone dit à un instant donné. */
data class ClockReading(
    /** Heure murale du téléphone (ms epoch). */
    val wallMs: Long,
    /** elapsedRealtime (ms depuis le démarrage, sommeil compris). */
    val elapsedMs: Long,
    /** Numéro de démarrage (BOOT_COUNT) ; null si illisible : repli sur la baisse d'elapsedRealtime. */
    val bootCount: Int?,
    /** Fuseau du téléphone, lu à chaque avancement (R6). */
    val zone: ZoneId,
    /** Heure réseau (ms epoch) ; null si indisponible. Prise en compte à partir de l'API 33 seulement. */
    val networkMs: Long?,
    /** Réglage « Heure automatique » activé : confirme un jour avant l'API 33. */
    val autoTimeEnabled: Boolean,
    val apiLevel: Int,
)

/** Ancre sauvegardée entre deux avancements (et entre deux processus) : voir [encode] / [decode]. */
data class TrustedAnchor(
    /** Heure de confiance au point d'ancrage. */
    val wallMs: Long,
    /** elapsedRealtime au point d'ancrage. */
    val elapsedMs: Long,
    val bootCount: Int?,
    val zoneId: String,
    /** Jour de confiance (epoch day) : ne recule jamais (R5). */
    val trustedDay: Long,
    /** Dernier elapsedRealtime vu (l'ancre ne bouge pas quand l'horloge est incohérente) : repli pour reconnaître un redémarrage. */
    val lastElapsedMs: Long,
    /** Écart net déjà accepté (budget de 5 min par 24 h), signé. */
    val driftMs: Long = 0L,
    /** R4 : écart en avant observé et heure de confiance à laquelle il a commencé ; null = aucun écart en avant suivi. */
    val aheadOffsetMs: Long? = null,
    val aheadSinceMs: Long? = null,
    /** Vrai depuis un redémarrage tant que l'heure n'est pas confirmée : le jour de confiance ne change pas (R8, Q2). */
    val unconfirmed: Boolean = false,
) {
    fun encode(): String = listOf(
        VERSION, wallMs, elapsedMs, bootCount ?: "", zoneId, trustedDay, lastElapsedMs, driftMs,
        aheadOffsetMs ?: "", aheadSinceMs ?: "", if (unconfirmed) 1 else 0,
    ).joinToString("|")

    companion object {
        private const val VERSION = "1"

        /** Null si le texte est absent ou illisible : l'appelant repart alors d'une première ancre ([TrustedClock.advance] avec null). */
        fun decode(text: String?): TrustedAnchor? {
            val f = text?.split('|') ?: return null
            if (f.size != 11 || f[0] != VERSION) return null
            return try {
                ZoneId.of(f[4])
                TrustedAnchor(
                    wallMs = f[1].toLong(),
                    elapsedMs = f[2].toLong(),
                    bootCount = if (f[3].isEmpty()) null else f[3].toInt(),
                    zoneId = f[4],
                    trustedDay = f[5].toLong(),
                    lastElapsedMs = f[6].toLong(),
                    driftMs = f[7].toLong(),
                    aheadOffsetMs = if (f[8].isEmpty()) null else f[8].toLong(),
                    aheadSinceMs = if (f[9].isEmpty()) null else f[9].toLong(),
                    unconfirmed = when (f[10]) {
                        "1" -> true
                        "0" -> false
                        else -> return null
                    },
                )
            } catch (e: Exception) {
                null
            }
        }
    }
}

/** Pourquoi le jour de confiance vient de changer. */
enum class DayCause {
    /** Minuit passé, même démarrage (temps prouvé par elapsedRealtime) : pendant les jours enjambés le téléphone était allumé. */
    MIDNIGHT,

    /** Jour changé à travers un redémarrage (téléphone éteint) : les jours enjambés sont « sautés ». */
    REBOOT,

    /** Réancrage en avant (écart stable pendant H, ou heure réseau) : les jours enjambés sont « sautés ». */
    REANCHOR,
}

/** Changement du jour de confiance, signalé une seule fois. */
data class DayChange(val from: Long, val to: Long, val cause: DayCause) {
    /** Jours strictement entre l'ancien et le nouveau jour (vide pour un minuit ordinaire). */
    val crossed: LongRange get() = (from + 1) until to

    /** Vrai : les jours de [crossed] sont « sautés ». Faux : téléphone allumé sans mesure (la série en décide en phase 4). */
    val crossedSkipped: Boolean get() = cause != DayCause.MIDNIGHT
}

/** Résultat d'un avancement. */
data class TrustedTime(
    /** Ancre à sauvegarder et à repasser au prochain avancement. */
    val anchor: TrustedAnchor,
    /** Heure de confiance (ms epoch). */
    val nowMs: Long,
    /** Jour de confiance (epoch day). */
    val day: Long,
    /** L'heure du téléphone est acceptée (dans la tolérance et le budget d'écart). */
    val coherent: Boolean,
    /** Jour « à confirmer » : date en avant après un redémarrage, pas encore confirmée ; null sinon. */
    val pendingDay: Long?,
    /** Non nul seulement à l'avancement où le jour de confiance change. */
    val dayChange: DayChange?,
)

object TrustedClock {
    /** Écart toléré entre l'heure du téléphone et l'heure attendue (Q3). */
    const val TOLERANCE_MS = 2 * 60_000L

    /** Écart net accepté au plus par 24 h de temps réel (Q3). */
    const val DRIFT_BUDGET_MS = 5 * 60_000L
    private const val DAY_MS = 24 * 3_600_000L

    /** H : durée de temps réel pendant laquelle un écart en avant doit rester stable avant réancrage (R4). */
    const val STABLE_AHEAD_MS = DAY_MS

    /** L'heure réseau n'est prise en compte qu'à partir de cette API (Q2). */
    const val NETWORK_TIME_MIN_API = 33

    fun dayOf(ms: Long, zone: ZoneId): Long = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toEpochDay()

    /**
     * Avance l'horloge de confiance. [anchor] null (première fois, ou sauvegarde illisible) : première ancre sur la lecture.
     * Fonction pure : même entrée, même sortie.
     */
    fun advance(anchor: TrustedAnchor?, r: ClockReading): TrustedTime {
        val network = r.networkMs?.takeIf { r.apiLevel >= NETWORK_TIME_MIN_API }
        if (anchor == null) {
            val now = network ?: r.wallMs
            val first = TrustedAnchor(now, r.elapsedMs, r.bootCount, r.zone.id, dayOf(now, r.zone), r.elapsedMs)
            return TrustedTime(first, now, first.trustedDay, abs(r.wallMs - now) <= TOLERANCE_MS, null, null)
        }

        var a: TrustedAnchor = anchor
        val now0: Long
        var cause = DayCause.MIDNIGHT
        var accepted = false // l'heure du téléphone a été acceptée telle quelle à cet avancement
        // R8 : numéro de démarrage différent, ou (repli) elapsedRealtime qui baisse.
        val reboot = (a.bootCount != null && r.bootCount != null && a.bootCount != r.bootCount) || r.elapsedMs < a.lastElapsedMs
        if (reboot) {
            cause = DayCause.REBOOT
            if (r.wallMs >= a.wallMs) {
                // Heure après l'ancre : on repart de l'heure du téléphone, mais le jour reste « à confirmer ».
                now0 = r.wallMs
                accepted = true
                a = a.copy(wallMs = now0, elapsedMs = r.elapsedMs, driftMs = 0L, aheadOffsetMs = null, aheadSinceMs = null, unconfirmed = true)
            } else {
                // Heure avant l'ancre : incohérente. Depuis la dernière heure de confiance, il s'est écoulé au moins le temps de ce démarrage.
                now0 = a.wallMs + (a.lastElapsedMs - a.elapsedMs) + r.elapsedMs
                a = a.copy(wallMs = now0, elapsedMs = r.elapsedMs, driftMs = 0L, aheadOffsetMs = null, aheadSinceMs = null)
            }
        } else {
            val delta = r.elapsedMs - a.elapsedMs
            val expected = a.wallMs + delta // R1
            val dev = r.wallMs - expected
            val drift = leak(a.driftMs, delta) + dev
            val since = a.aheadSinceMs
            val offset = a.aheadOffsetMs
            if (abs(dev) <= TOLERANCE_MS && abs(drift) <= DRIFT_BUDGET_MS) {
                // R1 / R3 : cohérente, l'ancre avance.
                now0 = r.wallMs
                accepted = true
                a = a.copy(wallMs = now0, elapsedMs = r.elapsedMs, driftMs = drift, aheadOffsetMs = null, aheadSinceMs = null)
            } else if (dev <= 0) {
                // R2 + R4 en arrière : l'ancre ne bouge pas, jamais de réancrage sur l'heure du téléphone.
                now0 = expected
                a = a.copy(aheadOffsetMs = null, aheadSinceMs = null)
            } else if (since == null || offset == null || abs(dev - offset) > TOLERANCE_MS) {
                // R2 en avant : l'ancre ne bouge pas ; début (ou reprise) du suivi de l'écart.
                now0 = expected
                a = a.copy(aheadOffsetMs = dev, aheadSinceMs = expected)
            } else if (expected - since >= STABLE_AHEAD_MS) {
                // R4 en avant : écart resté stable pendant H de temps réel, on réancre sur l'heure du téléphone.
                now0 = r.wallMs
                accepted = true
                cause = DayCause.REANCHOR
                a = a.copy(wallMs = now0, elapsedMs = r.elapsedMs, driftMs = 0L, aheadOffsetMs = null, aheadSinceMs = null)
            } else {
                now0 = expected
            }
        }

        // Confirmation après un redémarrage (Q2) : heure réseau à partir de l'API 33, « Heure automatique » avant.
        val wasUnconfirmed = a.unconfirmed
        var now = now0
        if (network != null) {
            // L'heure réseau fait autorité, en avant comme en arrière (seul réancrage en arrière possible).
            if (cause == DayCause.MIDNIGHT && abs(network - now) > TOLERANCE_MS) cause = DayCause.REANCHOR
            now = network
            a = a.copy(wallMs = now, elapsedMs = r.elapsedMs, driftMs = 0L, aheadOffsetMs = null, aheadSinceMs = null, unconfirmed = false)
        } else if (a.unconfirmed && r.apiLevel < NETWORK_TIME_MIN_API && r.autoTimeEnabled) {
            a = a.copy(unconfirmed = false)
        }
        if (wasUnconfirmed && !a.unconfirmed) cause = DayCause.REBOOT

        // R5 / R6 : le jour de confiance ne recule jamais ; la date du fuseau courant n'est adoptée que si elle est en avant.
        val candidate = dayOf(now, r.zone)
        val day = if (a.unconfirmed) a.trustedDay else maxOf(a.trustedDay, candidate)
        val change = if (day > a.trustedDay) DayChange(a.trustedDay, day, cause) else null
        val pending = candidate.takeIf { a.unconfirmed && it > a.trustedDay }
        a = a.copy(
            // Numéro illisible : on garde l'ancien tant qu'aucun redémarrage n'est vu.
            bootCount = r.bootCount ?: if (reboot) null else a.bootCount,
            zoneId = r.zone.id,
            trustedDay = day,
            lastElapsedMs = r.elapsedMs,
        )
        val coherent = if (network != null) abs(r.wallMs - now) <= TOLERANCE_MS else accepted
        return TrustedTime(a, now, day, coherent, pending, change)
    }

    /** Le budget d'écart se reconstitue linéairement : [DRIFT_BUDGET_MS] par 24 h de temps réel. */
    private fun leak(driftMs: Long, realMs: Long): Long {
        val back = realMs.coerceAtLeast(0L) / (DAY_MS / DRIFT_BUDGET_MS)
        return if (driftMs >= 0) (driftMs - back).coerceAtLeast(0L) else (driftMs + back).coerceAtMost(0L)
    }
}
