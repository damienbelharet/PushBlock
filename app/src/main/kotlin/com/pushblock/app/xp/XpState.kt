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
    /** Jour d'obtention de chaque badge (jour du crédit). */
    val badgeDays: Map<XpBadge, Long> = emptyMap(),
    /** Jour (epoch day local) où chaque niveau a été atteint ; le niveau 1 (départ) n'a pas de date. */
    val levelDays: Map<Int, Long> = emptyMap(),
) {
    val progress: LevelProgress get() = XpCurve.progress(totalXp)
    val level: Int get() = progress.level

    fun isUnlocked(b: XpBadge): Boolean = b in badgeDays

    companion object {
        fun from(entries: List<XpEntry>, zone: ZoneId = ZoneId.systemDefault()): XpState {
            var total = 0
            var pushUps = 0
            var level = 1
            val badges = LinkedHashMap<XpBadge, Long>()
            val levels = LinkedHashMap<Int, Long>()
            entries.sortedBy { it.atMs }.forEach { e ->
                total += e.amount
                if (e.source == XpSource.PUSHUPS_BLOCK || e.source == XpSource.PUSHUPS_FREE) pushUps += e.reps
                if (e.source == XpSource.BADGE) XpBadge.fromKey(e.key)?.let { badges.putIfAbsent(it, e.day) }
                val reached = XpCurve.levelOf(total)
                if (reached > level) {
                    val day = Instant.ofEpochMilli(e.atMs).atZone(zone).toLocalDate().toEpochDay()
                    for (l in level + 1..reached) levels[l] = day
                    level = reached
                }
            }
            return XpState(true, total, pushUps, badges, levels)
        }
    }
}
