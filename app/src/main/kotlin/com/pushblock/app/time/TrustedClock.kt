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
    /** Heure de confiance au point d'ancrage. */
    val wallMs: Long,
    /** elapsedRealtime au point d'ancrage. */
    val elapsedMs: Long,
    val bootCount: Int?,
    val zoneId: String,
    /** Jour de confiance (epoch day) : ne recule jamais (R5), sauf correction d'un jour provisoire ([provisional]). */
    val trustedDay: Long,
    /** Dernier elapsedRealtime vu (l'ancre ne bouge pas quand l'heure du téléphone n'est pas acceptée). */
    val lastElapsedMs: Long,
    /** Écart net déjà accepté (signé), en ms × [TrustedClock.DRIFT_SCALE] : 1 ms de temps réel en reconstitue exactement 1 unité. */
    val driftScaled: Long = 0L,
    /** R4 : écart en avant observé et heure de confiance à laquelle il a commencé ; null = aucun écart en avant suivi. */
    val aheadOffsetMs: Long? = null,
    val aheadSinceMs: Long? = null,
    /** Vrai depuis un redémarrage tant que l'heure n'est pas confirmée : l'heure du téléphone est ignorée (R8). */
    val unconfirmed: Boolean = false,
    /** Vrai depuis une première ancre non confirmée, tant qu'aucun changement de jour n'a été émis : le jour peut encore être corrigé, en arrière aussi. */
    val provisional: Boolean = false,
) {
    fun encode(): String = listOf(
        VERSION, wallMs, elapsedMs, bootCount ?: "", zoneId, trustedDay, lastElapsedMs, driftScaled,
        aheadOffsetMs ?: "", aheadSinceMs ?: "", if (unconfirmed) 1 else 0, if (provisional) 1 else 0,
    ).joinToString("|")

    companion object {
        private const val VERSION = "1"

        private fun flag(s: String): Boolean = when (s) {
            "1" -> true
            "0" -> false
            else -> throw IllegalArgumentException(s)
        }

        /** Null si le texte est absent ou illisible : l'appelant repart alors d'une première ancre ([TrustedClock.advance] avec null). */
        fun decode(text: String?): TrustedAnchor? {
            val f = text?.split('|') ?: return null
            if (f.size != 12 || f[0] != VERSION) return null
            return try {
                ZoneId.of(f[4])
                TrustedAnchor(
                    wallMs = f[1].toLong(),
                    elapsedMs = f[2].toLong(),
                    bootCount = if (f[3].isEmpty()) null else f[3].toInt(),
                    zoneId = f[4],
                    trustedDay = f[5].toLong(),
                    lastElapsedMs = f[6].toLong(),
                    driftScaled = f[7].toLong(),
                    aheadOffsetMs = if (f[8].isEmpty()) null else f[8].toLong(),
                    aheadSinceMs = if (f[9].isEmpty()) null else f[9].toLong(),
                    unconfirmed = flag(f[10]),
                    provisional = flag(f[11]),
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

    /** Réancrage (écart en avant stable pendant H, heure réseau, correction d'un jour provisoire) : les jours enjambés sont « sautés ». */
    REANCHOR,
}

/** Changement du jour de confiance, signalé une seule fois. [to] < [from] seulement pour la correction d'un jour provisoire. */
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
    /** L'heure du téléphone est acceptée (dans la tolérance et le budget d'écart), ou égale à l'heure réseau à la tolérance près. */
    val coherent: Boolean,
    /** Redémarrage non confirmé : l'heure de confiance est une borne basse. */
    val unconfirmed: Boolean,
    /** Le jour vient d'une première ancre non confirmée : il peut encore être corrigé. */
    val provisional: Boolean,
    /** Non nul seulement à l'avancement où le jour de confiance change. */
    val dayChange: DayChange?,
)

object TrustedClock {
    /** Écart toléré entre l'heure du téléphone et l'heure attendue (Q3). */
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
            val first = TrustedAnchor(now, r.elapsedMs, r.bootCount, r.zone.id, dayOf(now, r.zone), r.elapsedMs, provisional = provisional)
            return TrustedTime(first, now, first.trustedDay, abs(r.wallMs - now) <= TOLERANCE_MS, false, provisional, null)
        }

        var a: TrustedAnchor = anchor
        var now: Long
        var cause = DayCause.MIDNIGHT
        var accepted = false // l'heure du téléphone a été acceptée telle quelle à cet avancement
        var confirmed = false // l'heure vient d'être confirmée (heure réseau, « Heure automatique » avant l'API 33, R4)
        // R8 : numéro de démarrage différent, OU elapsedRealtime qui baisse (même quand le numéro est lisible).
        val reboot = (a.bootCount != null && r.bootCount != null && a.bootCount != r.bootCount) || r.elapsedMs < a.lastElapsedMs
        if (reboot) {
            // Borne basse : depuis la dernière heure de confiance, il s'est écoulé au moins le temps de ce démarrage.
            // L'heure du téléphone est ignorée jusqu'à confirmation ; un écart en avant est suivi tout de suite (R4).
            now = a.wallMs + (a.lastElapsedMs - a.elapsedMs) + r.elapsedMs
            val ahead = r.wallMs > now
            a = a.copy(
                wallMs = now, elapsedMs = r.elapsedMs, driftScaled = 0L, unconfirmed = true,
                aheadOffsetMs = if (ahead) r.wallMs - now else null, aheadSinceMs = if (ahead) now else null,
            )
        } else {
            val delta = r.elapsedMs - a.elapsedMs
            val expected = a.wallMs + delta // R1
            val dev = r.wallMs - expected
            val drift = leak(a.driftScaled, delta) + dev * DRIFT_SCALE
            val since = a.aheadSinceMs
            val offset = a.aheadOffsetMs
            if (!a.unconfirmed && abs(dev) <= TOLERANCE_MS && abs(drift) <= DRIFT_BUDGET_MS * DRIFT_SCALE) {
                // R1 / R3 : cohérente, l'ancre avance.
                now = r.wallMs
                accepted = true
                a = a.copy(wallMs = now, elapsedMs = r.elapsedMs, driftScaled = drift, aheadOffsetMs = null, aheadSinceMs = null)
            } else if (dev <= 0) {
                // R2 + R4 en arrière : l'ancre ne bouge pas, jamais de réancrage sur l'heure du téléphone.
                now = expected
                a = a.copy(aheadOffsetMs = null, aheadSinceMs = null)
            } else if (since == null || offset == null || abs(dev - offset) > TOLERANCE_MS) {
                // R2 en avant : l'ancre ne bouge pas ; début (ou reprise) du suivi de l'écart.
                now = expected
                a = a.copy(aheadOffsetMs = dev, aheadSinceMs = expected)
            } else if (expected - since >= STABLE_AHEAD_MS) {
                // R4 en avant : écart resté stable pendant H de temps réel, on réancre sur l'heure du téléphone (vaut confirmation).
                now = r.wallMs
                accepted = true
                confirmed = true
                cause = DayCause.REANCHOR
                a = a.copy(wallMs = now, elapsedMs = r.elapsedMs, driftScaled = 0L, aheadOffsetMs = null, aheadSinceMs = null)
            } else {
                now = expected
            }
        }

        if (network != null) {
            // L'heure réseau fait autorité à chaque lecture, en avant comme en arrière.
            if (abs(network - now) > TOLERANCE_MS) cause = DayCause.REANCHOR
            now = network
            confirmed = true
            a = a.copy(wallMs = now, elapsedMs = r.elapsedMs, driftScaled = 0L, aheadOffsetMs = null, aheadSinceMs = null)
        } else if ((a.unconfirmed || a.provisional) && autoConfirms) {
            // Avant l'API 33 : on repart de l'heure que le téléphone vient de corriger, jamais de l'heure de confiance.
            if (abs(r.wallMs - now) > TOLERANCE_MS) cause = DayCause.REANCHOR
            now = r.wallMs
            accepted = true
            confirmed = true
            a = a.copy(wallMs = now, elapsedMs = r.elapsedMs, driftScaled = 0L, aheadOffsetMs = null, aheadSinceMs = null)
        }
        if (confirmed && a.unconfirmed) {
            // Les jours entre la borne basse et l'heure confirmée sont sautés.
            cause = DayCause.REBOOT
            a = a.copy(unconfirmed = false)
        }

        // R5 / R6 : le jour de confiance ne recule jamais ; la date du fuseau courant n'est adoptée que si elle est en avant.
        // Seule exception : un jour provisoire (première ancre non confirmée) est corrigé par la première confirmation.
        val candidate = dayOf(now, r.zone)
        val day = if (confirmed && a.provisional) candidate else maxOf(a.trustedDay, candidate)
        val change = when {
            day > a.trustedDay -> DayChange(a.trustedDay, day, cause)
            day < a.trustedDay -> DayChange(a.trustedDay, day, DayCause.REANCHOR)
            else -> null
        }
        a = a.copy(
            // Numéro illisible : on garde l'ancien tant qu'aucun redémarrage n'est vu.
            bootCount = r.bootCount ?: if (reboot) null else a.bootCount,
            zoneId = r.zone.id,
            trustedDay = day,
            lastElapsedMs = r.elapsedMs,
            provisional = a.provisional && !confirmed && change == null,
        )
        val coherent = if (network != null) abs(r.wallMs - now) <= TOLERANCE_MS else accepted
        return TrustedTime(a, now, day, coherent, a.unconfirmed, a.provisional, change)
    }

    /** Le budget d'écart se reconstitue d'une unité par ms de temps réel : exact, donc indépendant de la fréquence des avancements. */
    private fun leak(driftScaled: Long, realMs: Long): Long {
        val back = realMs.coerceAtLeast(0L)
        return if (driftScaled >= 0) (driftScaled - back).coerceAtLeast(0L) else (driftScaled + back).coerceAtMost(0L)
    }
}
