package com.pushblock.app.xp

import com.pushblock.app.home.HomeLogic
import com.pushblock.app.home.WeeklyGoals
import com.pushblock.app.journey.Exercise
import com.pushblock.app.stats.StatsData
import java.time.LocalDate

/**
 * Ce dont le moteur a besoin pour décider des crédits. [startDay] : jour de la migration (départ propre : les séries et
 * la « semaine sans joker » ne comptent que les jours >= [startDay], aucun jour d'avant ne rapporte d'XP).
 */
data class XpContext(
    val stats: StatsData,
    val today: Long,
    val thresholdsMs: Map<String, Long>,
    val blockedNow: Boolean,
    val dailyGoal: Int,
    /** Objectif de pompes en début de journée (null = inconnu) ; le seuil retenu est le plus haut des deux. */
    val goalAtDayStart: Int?,
    val startDay: Long,
)

/** Pourquoi l'XP d'un défi libre est inférieure à 2 XP la pompe. */
enum class XpReduction { TIER, CAP }

/** XP d'un défi et raison d'une éventuelle réduction (écran de fin). */
data class XpGain(val xp: Int, val reduced: XpReduction? = null)

/** Entrées à écrire et XP du défi (null pour une simple évaluation). */
data class XpResult(val entries: List<XpEntry>, val gain: XpGain? = null)

/** Lecture du journal (liste en mémoire) : tout ce que les règles demandent à savoir de ce qui est déjà crédité. */
class XpLedgerView(val entries: List<XpEntry>) {
    private val keys: Set<String> = entries.mapTo(HashSet()) { it.key }

    fun has(key: String): Boolean = key in keys

    fun xpOfDay(day: Long, source: String): Int = entries.sumOf { if (it.day == day && it.source == source) it.amount else 0 }

    fun repsOfDay(day: Long, source: String): Int = entries.sumOf { if (it.day == day && it.source == source) it.reps else 0 }

    /** Pompes à vie (blocage + libres) depuis le départ du journal. */
    val pushUps: Int get() = entries.sumOf { if (it.source == XpSource.PUSHUPS_BLOCK || it.source == XpSource.PUSHUPS_FREE) it.reps else 0 }

    val hasFreeChallenge: Boolean get() = entries.any { it.source == XpSource.PUSHUPS_FREE }

    operator fun plus(more: List<XpEntry>): XpLedgerView = if (more.isEmpty()) this else XpLedgerView(entries + more)
}

/**
 * Règles d'XP, pures (aucun Android, aucun stockage) : prennent le journal et le contexte, renvoient les entrées à créditer.
 * Rejouer un calcul est sans effet : une clé déjà présente dans la vue n'est jamais proposée deux fois (et le stockage
 * ignore de toute façon une clé existante).
 */
object XpEngine {
    fun iso(day: Long): String = LocalDate.ofEpochDay(day).toString()

    fun pushUpsKey(atMs: Long) = "pushups:$atMs"
    fun dayGoalKey(day: Long) = "day_goal:${iso(day)}"
    fun dayValidKey(day: Long) = "day_valid:${iso(day)}"
    fun weekKey(monday: Long) = "week_under_limits:${iso(monday)}"

    /** Demi-XP cumulés des [n] premières pompes libres d'une journée : 4 par pompe de 1 à 50, 2 de 51 à 100, 1 au-delà. */
    fun freeHalfXp(n: Int): Int {
        val a = minOf(n, XpRules.FREE_TIER1_REPS)
        val b = (minOf(n, XpRules.FREE_TIER2_REPS) - XpRules.FREE_TIER1_REPS).coerceAtLeast(0)
        val c = (n - XpRules.FREE_TIER2_REPS).coerceAtLeast(0)
        return a * 4 + b * 2 + c
    }

    /** XP cumulée du jour pour [n] pompes libres : arrondi inférieur sur le cumul, plafonné. */
    fun freeCumulativeXp(n: Int): Int = minOf(freeHalfXp(n) / 2, XpRules.FREE_DAILY_CAP_XP)

    /**
     * Pompes d'un défi réussi à l'instant [atMs] : [reps] pompes, 2 XP chacune (blocage) ou dégressif et plafonné sur la journée (libre).
     * Renvoie l'entrée et le gain ; null si ce défi est déjà dans le journal (rejeu).
     */
    fun pushUps(view: XpLedgerView, free: Boolean, reps: Int, atMs: Long, day: Long): Pair<XpEntry, XpGain>? {
        val key = pushUpsKey(atMs)
        if (reps <= 0 || view.has(key)) return null
        val source = if (free) XpSource.PUSHUPS_FREE else XpSource.PUSHUPS_BLOCK
        if (!free) {
            val xp = reps * XpRules.PUSHUP_XP
            return XpEntry(key, day, atMs, source, xp, Exercise.POMPE.name, reps) to XpGain(xp)
        }
        val before = view.repsOfDay(day, XpSource.PUSHUPS_FREE)
        val credited = view.xpOfDay(day, XpSource.PUSHUPS_FREE)
        val amount = (freeCumulativeXp(before + reps) - credited).coerceAtLeast(0)
        val reduced = when {
            amount >= reps * XpRules.PUSHUP_XP -> null
            freeHalfXp(before + reps) / 2 >= XpRules.FREE_DAILY_CAP_XP -> XpReduction.CAP
            else -> XpReduction.TIER
        }
        return XpEntry(key, day, atMs, source, amount, Exercise.POMPE.name, reps) to XpGain(amount, reduced)
    }

    /** +20 une fois par jour dès que les pompes du jour (blocage et libres) atteignent le plus haut de l'objectif de début de journée et de l'objectif actuel. */
    fun dayGoal(view: XpLedgerView, ctx: XpContext, atMs: Long): XpEntry? {
        val key = dayGoalKey(ctx.today)
        if (view.has(key)) return null
        val pushUps = view.repsOfDay(ctx.today, XpSource.PUSHUPS_BLOCK) + view.repsOfDay(ctx.today, XpSource.PUSHUPS_FREE)
        val threshold = maxOf(ctx.goalAtDayStart ?: ctx.dailyGoal, ctx.dailyGoal)
        if (!HomeLogic.goalReached(pushUps, threshold)) return null
        return XpEntry(key, ctx.today, atMs, XpSource.DAY_GOAL, XpRules.DAY_GOAL_XP)
    }

    /**
     * Rattrapage : jours clos validés (+15) et semaines closes à 7 jours validés (+75), y compris pour des jours passés
     * pendant que l'appli ne tournait pas. Seuls comptent les jours >= [XpContext.startDay], avec une ligne de statistiques
     * figée (un jour sans ligne ne rapporte rien). Le jour courant n'est jamais crédité avant minuit.
     */
    fun catchUp(view: XpLedgerView, ctx: XpContext, atMs: Long): List<XpEntry> {
        val out = mutableListOf<XpEntry>()
        ctx.stats.days.keys.sorted().forEach { day ->
            if (day < ctx.startDay || day >= ctx.today) return@forEach
            val key = dayValidKey(day)
            if (ctx.stats.days.getValue(day).frozen?.validated == true && !view.has(key)) {
                out += XpEntry(key, day, atMs, XpSource.DAY_VALID, XpRules.DAY_VALID_XP)
            }
        }
        val firstDay = ctx.stats.days.keys.minOrNull() ?: return out
        var monday = WeeklyGoals.mondayOf(maxOf(ctx.startDay, firstDay))
        if (monday < ctx.startDay) monday += 7
        while (monday + 6 < ctx.today) {
            val key = weekKey(monday)
            // Sept jours validés, chacun avec sa ligne de statistiques figée (comme le +15 du jour validé : un jour sans ligne ne compte pas).
            if (!view.has(key) && (monday..monday + 6).all { ctx.stats.days[it]?.frozen?.validated == true }) {
                out += XpEntry(key, monday + 6, atMs, XpSource.WEEK_UNDER_LIMITS, XpRules.WEEK_UNDER_LIMITS_XP)
            }
            monday += 7
        }
        return out
    }

    /** Jours d'affilée sans joker jusqu'à [today], sans remonter avant la première statistique. */
    fun daysWithoutJoker(stats: StatsData, today: Long): Int {
        val first = stats.days.keys.minOrNull() ?: today
        var n = 0
        var day = today
        while (day >= first && (stats.days[day]?.emergencies ?: 0) == 0) {
            n++
            day--
        }
        return n
    }

    /** Badges mérités et pas encore crédités, chacun une seule fois (clé `badge:<id>`). */
    fun badges(view: XpLedgerView, ctx: XpContext, atMs: Long): List<XpEntry> {
        val fresh = ctx.stats.copy(days = ctx.stats.days.filterKeys { it >= ctx.startDay })
        val streak = HomeLogic.streak(fresh, ctx.today, ctx.thresholdsMs, ctx.blockedNow)
        val noJoker = daysWithoutJoker(fresh, ctx.today)
        val pushUps = view.pushUps
        return XpBadge.entries.filter { !view.has(it.key) && earned(it, view.hasFreeChallenge, pushUps, streak, noJoker) }
            .map { XpEntry(it.key, ctx.today, atMs, XpSource.BADGE, it.xp) }
    }

    fun earned(b: XpBadge, hasFree: Boolean, pushUps: Int, streak: Int, daysWithoutJoker: Int): Boolean = when (b) {
        XpBadge.FIRST_FREE -> hasFree
        XpBadge.PUSHUPS_100 -> pushUps >= 100
        XpBadge.PUSHUPS_500 -> pushUps >= 500
        XpBadge.PUSHUPS_1000 -> pushUps >= 1_000
        XpBadge.STREAK_7 -> streak >= 7
        XpBadge.STREAK_30 -> streak >= 30
        XpBadge.STREAK_100 -> streak >= 100
        XpBadge.WEEK_NO_JOKER -> daysWithoutJoker >= 7
    }

    /** Rattrapage, objectif du jour et badges, dans cet ordre, chacun voyant ce que les précédents viennent d'ajouter. */
    fun evaluate(view: XpLedgerView, ctx: XpContext, atMs: Long): List<XpEntry> {
        var v = view
        val out = mutableListOf<XpEntry>()
        fun add(es: List<XpEntry>) { out += es; v += es }
        add(catchUp(v, ctx, atMs))
        add(listOfNotNull(dayGoal(v, ctx, atMs)))
        add(badges(v, ctx, atMs))
        return out
    }

    /** Un défi de pompes réussi : ses pompes, puis tout ce que cela déclenche (objectif du jour, badges). */
    fun afterChallenge(view: XpLedgerView, free: Boolean, reps: Int, atMs: Long, ctx: XpContext): XpResult {
        val first = pushUps(view, free, reps, atMs, ctx.today)
        val entries = listOfNotNull(first?.first)
        return XpResult(entries + evaluate(view + entries, ctx, atMs), first?.second)
    }
}
