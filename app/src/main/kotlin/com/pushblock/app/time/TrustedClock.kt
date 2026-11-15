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
    /** Réglage « Heure automatique » activé : confirme l'heure du téléphone avant l'API 33. */
    val autoTimeEnabled: Boolean,
    val apiLevel: Int,
)

/** Ancre sauvegardée entre deux avancements (et entre deux processus) : voir [encode] / [decode]. */
data class TrustedAnchor(
    /** Heure estimée au point d'ancrage (l'heure de confiance rendue est le maximum de cette estimation et de [lastNowMs]). */
    val wallMs: Long,
    /** elapsedRealtime au point d'ancrage. */
    val elapsedMs: Long,
    val bootCount: Int?,
    val zoneId: String,
    /** Jour de confiance (epoch day) : ne recule jamais (R5), sauf correction d'un jour provisoire ([provisional]). */
    val trustedDay: Long,
    /** Dernier elapsedRealtime vu : sert à reconnaître un redémarrage. */
    val lastElapsedMs: Long,
    /** Dernière heure de confiance rendue : l'heure de confiance ne recule jamais (sauf correction d'un jour provisoire). */
    val lastNowMs: Long,
    /** Écart net déjà accepté (signé), en ms × [TrustedClock.DRIFT_SCALE] : 1 ms de temps réel en reconstitue exactement 1 unité. */
    val driftScaled: Long = 0L,
    /** R4 : écart en avant observé et heure estimée à laquelle il a commencé ; null = aucun écart en avant suivi. */
    val aheadOffsetMs: Long? = null,
    val aheadSinceMs: Long? = null,
    /** Vrai depuis un redémarrage tant que l'heure n'est pas confirmée : l'heure de confiance est une borne basse (R8). */
    val unconfirmed: Boolean = false,
    /** Vrai depuis une première ancre non confirmée, jusqu'à la première confirmation : le jour peut encore être corrigé, en arrière aussi. */
    val provisional: Boolean = false,
    /** L'heure réseau a déjà confirmé l'ancre dans ce démarrage : elle n'est plus adoptée instantanément. */
    val networkConfirmed: Boolean = false,
) {
    fun encode(): String = listOf(
        VERSION, wallMs, elapsedMs, bootCount ?: "", zoneId, trustedDay, lastElapsedMs, lastNowMs, driftScaled,
        aheadOffsetMs ?: "", aheadSinceMs ?: "", flag(unconfirmed), flag(provisional), flag(networkConfirmed),
    ).joinToString("|")

    companion object {
        private const val VERSION = "1"

        private fun flag(b: Boolean) = if (b) 1 else 0

        private fun flag(s: String): Boolean = when (s) {
            "1" -> true
            "0" -> false
            else -> throw IllegalArgumentException(s)
        }

        /** Null si le texte est absent ou illisible : l'appelant repart alors d'une première ancre ([TrustedClock.advance] avec null). */
        fun decode(text: String?): TrustedAnchor? {
            val f = text?.split('|') ?: return null
            if (f.size != 14 || f[0] != VERSION) return null
            return try {
                ZoneId.of(f[4])
                TrustedAnchor(
                    wallMs = f[1].toLong(),
                    elapsedMs = f[2].toLong(),
                    bootCount = if (f[3].isEmpty()) null else f[3].toInt(),
                    zoneId = f[4],
                    trustedDay = f[5].toLong(),
                    lastElapsedMs = f[6].toLong(),
                    lastNowMs = f[7].toLong(),
                    driftScaled = f[8].toLong(),
                    aheadOffsetMs = if (f[9].isEmpty()) null else f[9].toLong(),
                    aheadSinceMs = if (f[10].isEmpty()) null else f[10].toLong(),
                    unconfirmed = flag(f[11]),
                    provisional = flag(f[12]),
                    networkConfirmed = flag(f[13]),
                )
            } catch (e: Exception) {
                null
            }
        }
    }
}

/** Pourquoi le jour de confiance vient de changer. */
enum class DayCause {
    /** Minuit passé sur du temps prouvé par elapsedRealtime (même démarrage, ou borne basse après un redémarrage) : jours enjambés non sautés. */
    MIDNIGHT,

    /** Heure confirmée après un redémarrage : les jours entre la borne basse et l'heure confirmée sont « sautés ». */
    REBOOT,

    /** Réancrage en avant (écart stable pendant H, heure réseau) : les jours enjambés sont « sautés ». */
    REANCHOR,

    /**
     * Le jour provisoire d'une première ancre est remplacé par le vrai jour (en avant ou en arrière). Ce n'est pas un minuit : aucun jour
     * enjambé. Exception (Q22 révisée) : après un redémarrage, un jour confirmé en avant du jour provisoire est un [REBOOT].
     */
    CORRECTION,
}

/** Changement du jour de confiance, signalé une seule fois. [to] < [from] seulement pour une [DayCause.CORRECTION]. */
data class DayChange(
    val from: Long,
    val to: Long,
    val cause: DayCause,
    /** [DayCause.CORRECTION] seulement : heure confirmée − heure de confiance d'avant (ms, signé) ; 0 sinon. */
    val correctionMs: Long = 0L,
) {
    /** Jours strictement entre l'ancien et le nouveau jour (vide pour un minuit ordinaire et pour une correction). */
    val crossed: LongRange get() = if (cause == DayCause.CORRECTION) LongRange.EMPTY else (from + 1) until to

    /** Vrai : les jours de [crossed] sont « sautés ». Faux : téléphone allumé sans mesure (la série en décide en phase 4). */
    val crossedSkipped: Boolean get() = cause == DayCause.REBOOT || cause == DayCause.REANCHOR
}

/** Résultat d'un avancement. */
data class TrustedTime(
    /** Ancre à sauvegarder et à repasser au prochain avancement. */
    val anchor: TrustedAnchor,
    /** Heure de confiance (ms epoch). Ne recule jamais d'un avancement à l'autre, sauf à la correction d'un jour provisoire. */
    val nowMs: Long,
    /** Jour de confiance (epoch day). */
    val day: Long,
    /** L'heure du téléphone est acceptée (tolérance et budget d'écart), ou égale à l'heure réseau à la tolérance près. */
    val coherent: Boolean,
    /** Redémarrage non confirmé : l'heure de confiance est une borne basse. */
    val unconfirmed: Boolean,
    /** Le jour vient d'une première ancre non confirmée : il peut encore être corrigé. */
    val provisional: Boolean,
    /** Non nul seulement à l'avancement où le jour de confiance change. */
    val dayChange: DayChange?,
    /**
     * Non nul seulement à l'avancement où un jour provisoire est confirmé avec un écart de plus de [TrustedClock.TOLERANCE_MS],
     * même sans changement de jour : heure confirmée − heure de confiance d'avant (ms, signé).
     */
    val correctionMs: Long? = null,
    /** Vrai seulement à l'avancement où un redémarrage du téléphone est reconnu (R8) : sert à reporter la grâce (Q32). */
    val rebooted: Boolean = false,
)

object TrustedClock {
    /** Écart toléré entre l'heure observée et l'heure attendue (Q3). */
    const val TOLERANCE_MS = 2 * 60_000L

    /** Écart net accepté au plus par 24 h de temps réel (Q3). */
    const val DRIFT_BUDGET_MS = 5 * 60_000L
    private const val DAY_MS = 24 * 3_600_000L

    /** Unités de budget par ms d'écart : 1 ms de temps réel reconstitue 1 unité (5 min par 24 h, sans arrondi). */
    const val DRIFT_SCALE = DAY_MS / DRIFT_BUDGET_MS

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
        val autoConfirms = r.apiLevel < NETWORK_TIME_MIN_API && r.autoTimeEnabled
        if (anchor == null) {
            val now = network ?: r.wallMs
            val provisional = network == null && !autoConfirms
            val first = TrustedAnchor(
                now, r.elapsedMs, r.bootCount, r.zone.id, dayOf(now, r.zone), r.elapsedMs, now,
                provisional = provisional, networkConfirmed = network != null,
            )
            return TrustedTime(first, now, first.trustedDay, abs(r.wallMs - now) <= TOLERANCE_MS, false, provisional, null)
        }

        var a: TrustedAnchor = anchor
        // R8 : numéro de démarrage différent, OU elapsedRealtime qui baisse (même quand le numéro est lisible).
        val reboot = (a.bootCount != null && r.bootCount != null && a.bootCount != r.bootCount) || r.elapsedMs < a.lastElapsedMs
        if (reboot) {
            // Borne basse (Q25 révisée) : heure réelle estimée au dernier avancement (ancre + temps écoulé depuis l'ancre), plus le temps
            // de ce démarrage. Jamais lastNowMs : pendant une stagnation il est en avance sur l'heure réelle, et un redémarrage ferait
            // alors passer minuit en quelques minutes. L'heure de confiance, elle, ne recule pas (max avec lastNowMs plus bas) : elle stagne.
            a = a.copy(
                wallMs = a.wallMs + (a.lastElapsedMs - a.elapsedMs) + r.elapsedMs, elapsedMs = r.elapsedMs, driftScaled = 0L,
                aheadOffsetMs = null, aheadSinceMs = null, unconfirmed = true, networkConfirmed = false,
            )
        }
        val delta = r.elapsedMs - a.elapsedMs
        val expected = a.wallMs + delta // R1 : estimation avant toute observation
        val before = maxOf(a.lastNowMs, expected) // heure de confiance avant toute confirmation
        val wasUnconfirmed = a.unconfirmed
        val wasProvisional = a.provisional

        var est = expected
        var cause = DayCause.MIDNIGHT
        var accepted = false // l'heure du téléphone a été acceptée telle quelle à cet avancement
        var confirmed = false // l'heure estimée vient d'être confirmée
        var strong = false // … par l'heure réseau, « Heure automatique » avant l'API 33, ou R4 : met fin au jour provisoire
        val reanchored = a.copy(elapsedMs = r.elapsedMs, driftScaled = 0L, aheadOffsetMs = null, aheadSinceMs = null)

        if (network != null && (a.unconfirmed || a.provisional || !a.networkConfirmed)) {
            // Heure réseau adoptée instantanément : première confirmation de ce démarrage, ou ancre pas encore sûre.
            est = network
            confirmed = true
            strong = true
            if (abs(est - before) > TOLERANCE_MS) cause = DayCause.REANCHOR
            a = reanchored.copy(wallMs = est, networkConfirmed = true)
        } else if ((a.unconfirmed || a.provisional) && autoConfirms) {
            // Avant l'API 33 : on repart de l'heure que le téléphone vient de corriger, jamais de l'heure de confiance.
            est = r.wallMs
            accepted = true
            confirmed = true
            strong = true
            if (abs(est - before) > TOLERANCE_MS) cause = DayCause.REANCHOR
            a = reanchored.copy(wallMs = est)
        } else {
            // Heure observée : l'heure réseau quand elle existe (déjà confirmée dans ce démarrage), sinon celle du téléphone.
            // Les mêmes règles s'appliquent aux deux : tolérance et budget, R4 en avant, ignorée en arrière.
            val obs = network ?: r.wallMs
            val dev = obs - expected
            val drift = leak(a.driftScaled, delta) + dev * DRIFT_SCALE
            val since = a.aheadSinceMs
            val offset = a.aheadOffsetMs
            if (abs(dev) <= TOLERANCE_MS && (a.unconfirmed || abs(drift) <= DRIFT_BUDGET_MS * DRIFT_SCALE)) {
                // R1 / R3 : cohérente, l'ancre avance. Après un redémarrage : à ±2 min de la borne basse, confirmation immédiate.
                est = obs
                accepted = network == null
                confirmed = a.unconfirmed
                a = reanchored.copy(wallMs = est, driftScaled = if (a.unconfirmed) 0L else drift)
            } else if (dev <= 0) {
                // R2 + R4 en arrière : l'ancre ne bouge pas, jamais de réancrage.
                a = a.copy(aheadOffsetMs = null, aheadSinceMs = null)
            } else if (since == null || offset == null || abs(dev - offset) > TOLERANCE_MS) {
                // R2 en avant : l'ancre ne bouge pas ; début (ou reprise) du suivi de l'écart.
                a = a.copy(aheadOffsetMs = dev, aheadSinceMs = expected)
            } else if (expected - since >= STABLE_AHEAD_MS) {
                // R4 en avant : écart resté stable pendant H de temps réel, on réancre (vaut confirmation).
                est = obs
                accepted = network == null
                confirmed = true
                strong = true
                cause = DayCause.REANCHOR
                a = reanchored.copy(wallMs = est)
            }
        }
        // Les jours entre la borne basse et l'heure confirmée sont sautés.
        if (confirmed && wasUnconfirmed) cause = DayCause.REBOOT

        val now: Long
        val day: Long
        val change: DayChange?
        var correctionMs: Long? = null
        // Q22 révisée : redémarrage sur un jour provisoire, puis confirmation d'un jour EN AVANT : c'est un vrai nouveau jour (REBOOT,
        // remise à zéro), pas une correction. Sinon cumuls, blocages et jokers de la veille seraient gardés toute la journée.
        val forwardAfterReboot = wasUnconfirmed && confirmed && dayOf(est, r.zone) > a.trustedDay
        if (strong && wasProvisional && !forwardAfterReboot) {
            // Première confirmation d'un jour provisoire (même jour, ou jour en arrière) : seul cas où l'heure et le jour de confiance
            // peuvent reculer.
            now = est
            day = dayOf(now, r.zone)
            if (abs(est - before) > TOLERANCE_MS) correctionMs = est - before
            change = if (day != a.trustedDay) DayChange(a.trustedDay, day, DayCause.CORRECTION, est - before) else null
        } else {
            // L'heure de confiance ne recule jamais : une heure confirmée en retard pose l'ancre, l'heure de confiance stagne
            // jusqu'à ce que l'estimation la rattrape. R5 / R6 : le jour ne recule jamais ; la date du fuseau courant n'est
            // adoptée que si elle est en avant.
            now = maxOf(before, est)
            day = maxOf(a.trustedDay, dayOf(now, r.zone))
            change = if (day > a.trustedDay) DayChange(a.trustedDay, day, cause) else null
        }
        a = a.copy(
            // Numéro illisible : on garde l'ancien tant qu'aucun redémarrage n'est vu.
            bootCount = r.bootCount ?: if (reboot) null else a.bootCount,
            zoneId = r.zone.id,
            trustedDay = day,
            lastElapsedMs = r.elapsedMs,
            lastNowMs = now,
            unconfirmed = a.unconfirmed && !confirmed,
            provisional = a.provisional && !strong,
        )
        val coherent = if (network != null) abs(r.wallMs - est) <= TOLERANCE_MS else accepted
        return TrustedTime(a, now, day, coherent, a.unconfirmed, a.provisional, change, correctionMs, rebooted = reboot)
    }

    /** Le budget d'écart se reconstitue d'une unité par ms de temps réel : exact, donc indépendant de la fréquence des avancements. */
    private fun leak(driftScaled: Long, realMs: Long): Long {
        val back = realMs.coerceAtLeast(0L)
        return if (driftScaled >= 0) (driftScaled - back).coerceAtLeast(0L) else (driftScaled + back).coerceAtMost(0L)
    }
}
