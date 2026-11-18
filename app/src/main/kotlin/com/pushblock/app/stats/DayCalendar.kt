package com.pushblock.app.stats

/**
 * Ce que le verdict d'un jour ([com.pushblock.app.home.DayVerdict]) sait de l'horloge de confiance, en plus des lignes de stats
 * (PLAN_horloge_serie.md §16.3). Pur. Attaché à [StatsData] par `StatsRepository` à chaque publication (jamais encodé dans les lignes).
 * - [crossed] : plages de jours enjambés (sautées : téléphone éteint ou heure corrigée ; non sautées : téléphone allumé sans mesure) ;
 * - [confirmedFrom] : premier jour confirmé après un jour provisoire (null : pas de jour provisoire) ;
 * - [gapsKnownFrom] : premier jour où « pas de ligne » veut dire « pas surveillé » (Q42 ; null : jamais, historique d'avant la phase 4).
 */
data class DayCalendar(
    val crossed: List<CrossedRange> = emptyList(),
    val confirmedFrom: Long? = null,
    val gapsKnownFrom: Long? = null,
)
