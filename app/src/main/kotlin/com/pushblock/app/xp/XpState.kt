package com.pushblock.app.xp

import com.pushblock.app.home.LevelProgress
import java.time.Instant
import java.time.ZoneId

/**
 * État dérivé du journal (jamais stocké) : XP totale, niveau, pompes à vie, date d'obtention des niveaux et des badges.
 * [ready] : faux tant que le journal n'est pas chargé.
 */
data class XpState(
    val ready: Boolean = false,
    val totalXp: Int = 0,
    /** Pompes à vie (blocage + libres) depuis le départ du journal. */
    val pushUps: Int = 0,
    /** Jour d'obtention de chaque palier de badge (jour du crédit). */
    val tierDays: Map<TierId, Long> = emptyMap(),
    /** Jour (epoch day local) où chaque niveau a été atteint ; le niveau 1 (départ) n'a pas de date. */
    val levelDays: Map<Int, Long> = emptyMap(),
    /** Compteurs des familles tirés du journal (id de famille → valeur) ; la série vient des statistiques, voir [streak]. */
    val counters: Map<String, Int> = emptyMap(),
    /** Série en cours (jours sous les limites, appli éligible requise) : calculée par le dépôt, pas par le journal. */
    val streak: Int = 0,
) {
    val progress: LevelProgress get() = XpCurve.progress(totalXp)
    val level: Int get() = progress.level

    /** Paliers obtenus (sur [BadgeFamilies.totalTiers]). */
    val tiersObtained: Int get() = tierDays.size

    /** XP gagnée avec les badges. */
    val badgeXp: Int get() = tierDays.keys.sumOf { BadgeFamilies.tier(it).xp }

    /** Avancement d'une famille (compteur : journal, ou série en cours). */
    fun progressOf(f: BadgeFamily): BadgeProgress = BadgeProgress(
        f, tierDays.filterKeys { it.family == f.id }.mapKeys { it.key.n }, if (f.id == "serie") streak else counters[f.id] ?: 0,
    )

    fun badgeProgress(): List<BadgeProgress> = BadgeFamilies.all.map(::progressOf)

    fun withStreak(value: Int): XpState = if (value == streak) this else copy(streak = value)

    companion object {
        fun from(entries: List<XpEntry>, zone: ZoneId = ZoneId.systemDefault()): XpState {
            var total = 0
            var pushUps = 0
            var level = 1
            val tiers = LinkedHashMap<TierId, Long>()
            val levels = LinkedHashMap<Int, Long>()
            entries.sortedBy { it.atMs }.forEach { e ->
                total += e.amount
                if (e.source == XpSource.PUSHUPS_BLOCK || e.source == XpSource.PUSHUPS_FREE) pushUps += e.reps
                if (e.source == XpSource.BADGE) BadgeFamilies.parse(e.key)?.let { tiers.putIfAbsent(it, e.day) }
                val reached = XpCurve.levelOf(total)
                if (reached > level) {
                    val day = Instant.ofEpochMilli(e.atMs).atZone(zone).toLocalDate().toEpochDay()
                    for (l in level + 1..reached) levels[l] = day
                    level = reached
                }
            }
            val view = XpLedgerView(entries)
            val counters = BadgeFamilies.all.associate { it.id to it.counter(BadgeInputs(view, 0)) }
            return XpState(true, total, pushUps, tiers, levels, counters)
        }
    }
}
