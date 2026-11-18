package com.pushblock.app.home

import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.StatsData

/** Nature du verdict d'un jour (PLAN_horloge_serie.md §16.3). */
enum class VerdictKind {
    /** Après aujourd'hui. */
    A_VENIR,
    /** Aujourd'hui : jamais figé ; en cours si [DayVerdict.failures] est vide, sinon déjà raté. */
    AUJOURDHUI,
    VALIDE,
    /** Raté, avec ses causes ([DayVerdict.failures], dont [DayFailure.NotMonitored]). */
    RATE,
    /** Téléphone éteint ou heure corrigée, ou trou d'historique d'avant la phase 4 : ni compté, ni cassant (Q1, Q35). */
    SAUTE,
    /** Avant le départ de la série (premier jour de stats, ou jours provisoires d'avant le premier jour confirmé). */
    HORS_SERIE,
}

/**
 * UN seul verdict par jour, celui de l'horloge de confiance (§16.3) : série de l'Accueil, record, Progrès, objectif de la semaine et XP
 * le lisent tous. Pur. Le calendrier ([StatsData.calendar]) dit quels jours sans ligne sont sautés ou ratés.
 */
data class DayVerdict(val kind: VerdictKind, val failures: List<DayFailure> = emptyList()) {
    /** Le jour compte dans la série : validé, ou aujourd'hui pas (encore) raté. */
    val counts: Boolean get() = kind == VerdictKind.VALIDE || (kind == VerdictKind.AUJOURDHUI && failures.isEmpty())

    companion object {
        /** Q41 : au-delà de cette durée sans surveillance, le jour est raté ([DayFailure.NotMonitored]). */
        const val MAX_UNMONITORED_MS = 15 * 60_000L

        /** Départ de la série : premier jour de stats, ou premier jour confirmé s'il est plus tard (jours provisoires hors série, §14). */
        fun startOf(stats: StatsData, today: Long): Long =
            maxOf(stats.days.keys.minOrNull() ?: today, stats.calendar.confirmedFrom ?: Long.MIN_VALUE)

        /**
         * Règle, dans l'ordre (§16.3) :
         * 1. après [today] : à venir ; [today] : règle du jour en cours (un `frozen` sur aujourd'hui est ignoré, P3 A) ;
         * 2. avant le départ ([startOf]) : hors série ;
         * 3. ligne présente : coupure > 15 min → raté ; sinon verdict figé, ou règle actuelle si le jour n'est pas encore clos ;
         * 4. sans ligne, dans une plage enjambée sautée : sauté ;
         * 5. sans ligne, dans une plage non sautée (téléphone allumé, rien mesuré) : raté ([DayFailure.NotMonitored]) ;
         * 6. sans ligne, hors plage : raté à partir de `gaps_known_from` (Q34), sauté avant (Q35).
         */
        fun of(stats: StatsData, day: Long, today: Long, thresholdsMs: Map<String, Long>, blockedNow: Boolean): DayVerdict {
            if (day > today) return DayVerdict(VerdictKind.A_VENIR)
            val d = stats.days[day]
            if (day == today) {
                val f = HomeLogic.failures(d ?: DayStats(), thresholdsMs).ifEmpty { if (blockedNow) listOf(DayFailure.AppBlockedNow) else emptyList() }
                return DayVerdict(VerdictKind.AUJOURDHUI, f)
            }
            if (day < startOf(stats, today)) return DayVerdict(VerdictKind.HORS_SERIE)
            if (d != null) {
                val limits = d.frozen?.appLimits ?: thresholdsMs
                if (d.unmonitoredMs > MAX_UNMONITORED_MS) return DayVerdict(VerdictKind.RATE, HomeLogic.failures(d, limits))
                val ok = d.frozen?.validated ?: HomeLogic.dayValid(d, thresholdsMs)
                return if (ok) DayVerdict(VerdictKind.VALIDE) else DayVerdict(VerdictKind.RATE, HomeLogic.failures(d, limits))
            }
            val cal = stats.calendar
            val ranges = cal.crossed.filter { day in it.first..it.last }
            if (ranges.any { it.skipped }) return DayVerdict(VerdictKind.SAUTE)
            if (ranges.isNotEmpty()) return NOT_MONITORED
            val g = cal.gapsKnownFrom
            return if (g != null && day >= g) NOT_MONITORED else DayVerdict(VerdictKind.SAUTE)
        }

        private val NOT_MONITORED = DayVerdict(VerdictKind.RATE, listOf(DayFailure.NotMonitored))
    }
}
