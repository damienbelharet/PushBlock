package com.pushblock.app.xp

import com.pushblock.app.home.HomeLogic
import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.StatsData

/**
 * Reconstruction de l'XP depuis l'historique des statistiques (pour plus tard : rien ne l'appelle aujourd'hui, départ propre).
 * Produit **les mêmes clés** que le direct (`pushups:<atMs>`, `day_goal:<jour>`, `day_valid:<jour>`, `week_under_limits:<lundi>`),
 * donc l'insérer dans un journal vivant est sans effet sur ce qui s'y trouve déjà.
 *
 * Limites : l'historique ne garde que [StatsData.KEEP_DAYS] jours ; le journal des défis ne dit pas s'ils étaient libres ou de blocage
 * (voir [classify]) ; les badges ne sont pas reconstruits (leur date serait celle d'aujourd'hui : [XpEngine.evaluate] les recrédite
 * normalement avec le contexte actuel).
 */
object XpRebuild {
    fun fromHistory(stats: StatsData, fromDay: Long, ctx: XpContext, nowMs: Long = Long.MAX_VALUE / 2, atMs: (Long) -> Long = { it }): List<XpEntry> {
        var view = XpLedgerView(emptyList())
        val out = mutableListOf<XpEntry>()
        fun add(es: List<XpEntry>) { out += es; view += es }
        // Les données datées dans le futur sont ignorées (jour après aujourd'hui, défi daté au-delà de la tolérance d'horloge).
        stats.days.keys.filter { it in fromDay..ctx.today }.sorted().forEach { day ->
            val d = stats.days.getValue(day)
            val free = classify(d)
            d.challengeLog.sortedBy { it.atMs }.forEachIndexed { i, c ->
                if (XpClock.isFuture(c.atMs, nowMs)) return@forEachIndexed
                XpEngine.repetitions(view, free[i], c.reps, c.atMs, day)?.first?.let { add(listOf(it)) }
            }
            val goal = d.frozen?.pushGoal
            if (goal != null && day < ctx.today && goal >= XpRules.MIN_GOAL_FOR_BONUS && HomeLogic.goalReached(view.pushUpsOfDay(day), goal)) {
                add(listOf(XpEntry(XpEngine.dayGoalKey(day), day, atMs(day), XpSource.DAY_GOAL, XpRules.DAY_GOAL_XP)))
            }
        }
        add(XpEngine.catchUp(view, ctx.copy(startDay = fromDay), atMs(ctx.today)))
        return out
    }

    /**
     * Pour chaque défi du journal du jour (trié par heure) : libre (true) ou de blocage (false). Le journal n'a pas ce marquage :
     * on cherche, parmi les défis du jour, le sous-ensemble de la taille [DayStats.freeChallenges] dont la somme fait
     * [DayStats.freePushUps]. Ambigu ou introuvable : tout est considéré comme défi de blocage (jamais dégressif).
     */
    fun classify(d: DayStats): List<Boolean> {
        val log = d.challengeLog.sortedBy { it.atMs }
        val n = log.size
        val k = d.freeChallenges
        if (k == 0 || n == 0) return List(n) { false }
        if (k >= n) return List(n) { true }
        if (n > 16) return List(n) { false }
        for (mask in 0 until (1 shl n)) {
            if (Integer.bitCount(mask) != k) continue
            val sum = log.indices.sumOf { if (mask shr it and 1 == 1) log[it].reps else 0 }
            if (sum == d.freePushUps) return List(n) { mask shr it and 1 == 1 }
        }
        return List(n) { false }
    }
}
