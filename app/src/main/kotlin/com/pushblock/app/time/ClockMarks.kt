package com.pushblock.app.time

import java.time.LocalDate

/**
 * Repères DEV de l'horloge (PLAN_horloge_serie.md §18.1), écrits dans le journal sous l'étiquette `PushBlockHorloge` : chaque
 * changement de jour, chaque redémarrage reconnu, la confirmation de l'heure (et par quoi), le passage cohérente ↔ incohérente, la
 * première heure réseau lue. Sans eux, un redémarrage le même jour (S6) ne laisserait aucune trace. Pur : renvoie des lignes de texte.
 */
internal class ClockMarks {
    /** Une heure réseau a déjà été lue dans ce démarrage (ou, au premier avancement, dans ce processus). */
    private var networkSeen = false

    /** Lignes à écrire pour le passage de [prev] (null : premier avancement du processus) à [next]. */
    fun after(prev: ClockStatus?, next: ClockStatus, change: DayChange?, apiLevel: Int): List<String> {
        val out = mutableListOf<String>()
        if (prev == null) out += "premier avancement du processus : jour ${day(next.anchor.trustedDay)}, ${flags(next)}"
        if (next.rebooted) {
            networkSeen = false
            out += "redémarrage reconnu : unconfirmed=${next.unconfirmed}, networkMs=${next.networkMs ?: "aucune"}, ${flags(next)}"
        }
        if ((prev?.unconfirmed == true || next.rebooted) && !next.unconfirmed) {
            val byNetwork = next.networkConfirmed && (next.rebooted || prev?.networkConfirmed != true)
            val by = when {
                byNetwork -> "l'heure réseau"
                apiLevel < TrustedClock.NETWORK_TIME_MIN_API -> "« Heure automatique »"
                change?.cause == DayCause.REANCHOR -> "R4 (écart stable)"
                else -> "l'heure du téléphone (dans la tolérance de la borne basse)"
            }
            out += "heure confirmée par $by" + if (next.rebooted) " (dès l'avancement du redémarrage)" else ""
        }
        if (prev != null && prev.coherent != next.coherent) {
            out += if (next.coherent) "horloge de nouveau cohérente" else "horloge incohérente : heure du téléphone ignorée"
        }
        if (!networkSeen && next.networkMs != null) {
            networkSeen = true
            out += "première heure réseau lue : ${next.networkMs} (heure de confiance ${next.nowMs}, écart ${next.networkMs - next.nowMs} ms)"
        }
        if (change != null) {
            out += "changement de jour ${day(change.from)} → ${day(change.to)}, cause ${change.cause}, " +
                "jours enjambés ${crossedCount(change)}, sautés ${if (change.crossedSkipped) "oui" else "non"}" +
                if (change.cause == DayCause.CORRECTION) ", correction ${change.correctionMs} ms" else ""
        }
        return out
    }

    private fun day(epochDay: Long) = LocalDate.ofEpochDay(epochDay).toString()

    companion object {
        /** Nombre de jours enjambés (sans parcourir la plage). */
        fun crossedCount(c: DayChange): Long = c.crossed.let { if (it.isEmpty()) 0L else it.last - it.first + 1 }
    }

    private fun flags(s: ClockStatus) =
        "coherent=${s.coherent}, provisional=${s.provisional}, networkConfirmed=${s.networkConfirmed}, démarrage n° ${s.anchor.bootCount ?: "?"}"
}
