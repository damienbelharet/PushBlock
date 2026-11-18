package com.pushblock.app.xp

import com.pushblock.app.home.DayFailure
import com.pushblock.app.home.DayVerdict
import com.pushblock.app.home.HomeLogic
import com.pushblock.app.home.VerdictKind
import com.pushblock.app.home.WeeklyGoals
import com.pushblock.app.journey.Exercise
import com.pushblock.app.progress.ObjectiveDayState
import com.pushblock.app.progress.ObjectiveStatus
import com.pushblock.app.progress.WeekObjectives
import com.pushblock.app.stats.StatsData
import java.time.LocalDate

/**
 * Ce dont le moteur a besoin pour décider des crédits. [startDay] : jour de la migration (départ propre : les séries et
 * la « semaine sans joker » ne comptent que les jours >= [startDay], aucun jour d'avant ne rapporte d'XP).
 * [thresholdsMs] : limites **retenues** du jour courant ([com.pushblock.app.usage.DayLimits]) ; [eligibleNow] : au moins une appli
 * surveillée éligible maintenant (voir [AppEligibility]).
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
    val eligibleNow: Boolean = true,
)

/** Pourquoi l'XP d'un défi est inférieure à la valeur brute (dégressif ou plafond du jour). */
enum class XpReduction { TIER, CAP }

/** XP du défi et raison d'une éventuelle réduction (écran de fin). */
data class XpGain(val xp: Int, val reduced: XpReduction? = null)

/** Entrées à écrire et XP du défi (null pour une simple évaluation). */
data class XpResult(val entries: List<XpEntry>, val gain: XpGain? = null)

/** Lecture du journal (liste en mémoire) : tout ce que les règles demandent à savoir de ce qui est déjà crédité. */
class XpLedgerView(val entries: List<XpEntry>) {
    private val keys: Set<String> = entries.mapTo(HashSet()) { it.key }
    private val dayGoalDays: Set<Long> = entries.mapNotNullTo(HashSet()) { if (it.source == XpSource.DAY_GOAL) it.day else null }

    fun has(key: String): Boolean = key in keys

    /**
     * Objectif de pompes déjà crédité ce jour ? Lit le champ [XpEntry.day] des entrées `DAY_GOAL`, **jamais** la date contenue dans la
     * clé : après la correction d'un jour provisoire, une entrée garde sa clé mais change de jour (PLAN_horloge_serie.md §16.2).
     */
    fun hasDayGoal(day: Long): Boolean = day in dayGoalDays

    /** Plus grand instant du journal (0 s'il est vide) : une nouvelle entrée prend au moins cet instant + 1 (§16.1). */
    val lastAtMs: Long = entries.maxOfOrNull { it.atMs } ?: 0L

    /** Instant d'une nouvelle entrée décidée à l'heure de confiance [nowMs] : strictement après tout le journal. */
    fun nextAtMs(nowMs: Long): Long = maxOf(nowMs, lastAtMs + 1)

    /** Correction d'un jour provisoire déjà appliquée (marqueur `correction:` présent) : une seule par installation. */
    val hasCorrection: Boolean get() = entries.any { it.source == XpSource.CORRECTION }

    /** XP brute du jour : répétitions de tous les exercices et de tous les défis × XP de l'exercice. */
    fun rawXpOfDay(day: Long): Int =
        entries.sumOf { if (it.day == day && XpSource.isReps(it.source)) it.reps * XpRules.repXp(it.exercise) else 0 }

    /** XP nette déjà créditée ce jour pour des répétitions (blocage et libres). */
    fun repXpCreditedOfDay(day: Long): Int = entries.sumOf { if (it.day == day && XpSource.isReps(it.source)) it.amount else 0 }

    /** Pompes du jour (blocage et libres) : ce que compare l'objectif de pompes. */
    fun pushUpsOfDay(day: Long): Int =
        entries.sumOf { if (it.day == day && XpSource.isReps(it.source) && it.exercise == Exercise.POMPE.name) it.reps else 0 }

    /** Pompes à vie (blocage + libres) depuis le départ du journal. */
    val pushUps: Int get() = entries.sumOf { if (XpSource.isReps(it.source) && it.exercise == Exercise.POMPE.name) it.reps else 0 }

    val hasFreeChallenge: Boolean get() = entries.any { it.source == XpSource.PUSHUPS_FREE }

    /** Défis libres réussis (une entrée de pompes libres par défi). */
    val freeChallenges: Int get() = entries.count { it.source == XpSource.PUSHUPS_FREE }

    /** Nombre d'entrées dont la clé commence par [prefix] (marqueurs et bonus : semaines, journées complètes…). */
    fun count(prefix: String): Int = keys.count { it.startsWith(prefix) }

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
    /**
     * Clé d'un objectif de pompes crédité à l'instant [atMs] (§16.2) : `day_goal:<jour>@<instant>`. L'instant est strictement plus grand
     * que tout le journal ([XpLedgerView.nextAtMs]) : la clé n'existe jamais déjà, même après le décalage d'un jour provisoire (les
     * anciennes clés `day_goal:<jour>` n'ont pas de `@`). Le « une fois par jour » est tenu par [XpLedgerView.hasDayGoal].
     */
    fun dayGoalKey(day: Long, atMs: Long) = "day_goal:${iso(day)}@$atMs"
    fun dayValidKey(day: Long) = "day_valid:${iso(day)}"
    fun dayCompleteKey(day: Long) = "day_complete:${iso(day)}"
    fun weekKey(monday: Long) = "week_under_limits:${iso(monday)}"
    fun weekNoJokerKey(monday: Long) = "week_no_joker:${iso(monday)}"

    /**
     * XP nette de la journée pour [raw] XP brute, en quarts d'XP entiers : brute 0–100 à 100 % (4 par XP), 100–200 à 50 % (2),
     * au-delà à 25 % (1). Pour les pompes (2 XP brut) : 2 XP jusqu'à 50 pompes, 1 XP jusqu'à 100, 0,5 XP au-delà.
     */
    fun netQuarterXp(raw: Int): Int {
        val a = minOf(raw, XpRules.TIER1_RAW)
        val b = (minOf(raw, XpRules.TIER2_RAW) - XpRules.TIER1_RAW).coerceAtLeast(0)
        val c = (raw - XpRules.TIER2_RAW).coerceAtLeast(0)
        return a * 4 + b * 2 + c
    }

    /** XP nette cumulée du jour pour [raw] XP brute : arrondi inférieur sur le cumul, plafonné à [XpRules.DAILY_CAP_XP]. */
    fun netCumulativeXp(raw: Int): Int = minOf(netQuarterXp(raw) / 4, XpRules.DAILY_CAP_XP)

    /**
     * Répétitions d'un défi réussi à l'instant [atMs] (blocage ou libre, [exercise]) : XP brute × dégressif et plafond sur TOUTE la journée
     * (toutes répétitions confondues). Renvoie l'entrée et le gain ; null si ce défi est déjà dans le journal (rejeu).
     */
    fun repetitions(
        view: XpLedgerView, free: Boolean, reps: Int, atMs: Long, day: Long, exercise: Exercise = Exercise.POMPE,
    ): Pair<XpEntry, XpGain>? {
        val key = pushUpsKey(atMs)
        if (reps <= 0 || view.has(key)) return null
        val source = if (free) XpSource.PUSHUPS_FREE else XpSource.PUSHUPS_BLOCK
        val raw = reps * XpRules.repXp(exercise.name)
        val before = view.rawXpOfDay(day)
        val amount = (netCumulativeXp(before + raw) - view.repXpCreditedOfDay(day)).coerceAtLeast(0)
        val reduced = when {
            amount >= raw -> null
            netQuarterXp(before + raw) / 4 >= XpRules.DAILY_CAP_XP -> XpReduction.CAP
            else -> XpReduction.TIER
        }
        return XpEntry(key, day, atMs, source, amount, exercise.name, reps) to XpGain(amount, reduced)
    }

    /**
     * +20 une fois par jour dès que les pompes du jour (blocage et libres) atteignent le plus haut de l'objectif de début de journée et de
     * l'objectif actuel, **à condition que ce seuil vaille au moins [XpRules.MIN_GOAL_FOR_BONUS] pompes**.
     */
    fun dayGoal(view: XpLedgerView, ctx: XpContext, atMs: Long): XpEntry? {
        if (view.hasDayGoal(ctx.today)) return null
        val threshold = maxOf(ctx.goalAtDayStart ?: ctx.dailyGoal, ctx.dailyGoal)
        if (threshold < XpRules.MIN_GOAL_FOR_BONUS) return null
        if (!HomeLogic.goalReached(view.pushUpsOfDay(ctx.today), threshold)) return null
        val t = view.nextAtMs(atMs)
        return XpEntry(dayGoalKey(ctx.today, t), ctx.today, t, XpSource.DAY_GOAL, XpRules.DAY_GOAL_XP)
    }

    /**
     * Rattrapage des jours clos (y compris pour des jours passés pendant que l'appli ne tournait pas) :
     * - jour validé (+30) : ligne de stats figée et validée, avec au moins une appli surveillée éligible ce jour-là ;
     * - journée complète (+20) : ce même jour validé ET l'objectif de pompes du jour atteint (`day_goal` crédité ce jour-là) ;
     * - objectif « 7 jours sous tes limites » (+75) : [WeekObjectives] (fonction unique, aussi celle de l'Accueil) atteint, avec au moins
     *   [XpRules.MIN_WEEK_DATA_DAYS] jours validés éligibles.
     * Seuls comptent les jours >= [XpContext.startDay] ; un jour sans ligne ne rapporte rien ; le jour courant n'est jamais crédité avant minuit.
     */
    fun catchUp(view: XpLedgerView, ctx: XpContext, atMs: Long): List<XpEntry> {
        val out = mutableListOf<XpEntry>()
        var v = view
        fun add(e: XpEntry) { out += e; v += listOf(e) }
        ctx.stats.days.keys.sorted().forEach { day ->
            if (day < ctx.startDay || day >= ctx.today) return@forEach
            val f = ctx.stats.days.getValue(day).frozen ?: return@forEach
            // Même verdict que la série (§16.3) : figé validé, coupure de 15 min au plus, jour pas hors série.
            if (!f.hasEligibleApp || DayVerdict.of(ctx.stats, day, ctx.today, ctx.thresholdsMs, false).kind != VerdictKind.VALIDE) return@forEach
            if (!v.has(dayValidKey(day))) add(XpEntry(dayValidKey(day), day, atMs, XpSource.DAY_VALID, XpRules.DAY_VALID_XP))
            if (v.hasDayGoal(day) && !v.has(dayCompleteKey(day))) {
                add(XpEntry(dayCompleteKey(day), day, atMs, XpSource.DAY_COMPLETE, XpRules.DAY_COMPLETE_XP))
            }
        }
        val firstDay = ctx.stats.days.keys.minOrNull() ?: return out
        var monday = WeeklyGoals.mondayOf(maxOf(ctx.startDay, firstDay))
        if (monday < ctx.startDay) monday += 7
        while (monday + 6 < ctx.today) {
            val key = weekKey(monday)
            val noJokerKey = weekNoJokerKey(monday)
            if (!v.has(noJokerKey) && isWeekWithoutJoker(ctx.stats, monday, ctx.today)) {
                add(XpEntry(noJokerKey, monday + 6, atMs, XpSource.WEEK_NO_JOKER, 0))
            }
            if (!v.has(key)) {
                val o = WeekObjectives.build(ctx.stats, monday, ctx.today, ctx.thresholdsMs, false)
                val eligibleValid = o.days.count { it.state == ObjectiveDayState.VALID && ctx.stats.days[it.day]?.frozen?.hasEligibleApp == true }
                if (o.status == ObjectiveStatus.REACHED && eligibleValid >= XpRules.MIN_WEEK_DATA_DAYS) {
                    add(XpEntry(key, monday + 6, atMs, XpSource.WEEK_UNDER_LIMITS, XpRules.WEEK_UNDER_LIMITS_XP))
                }
            }
            monday += 7
        }
        return out
    }

    /**
     * Semaine Lun–Dim [monday] entière sans joker : aucun joker sur les 7 jours, et au moins [XpRules.MIN_WEEK_DATA_DAYS] jours de données
     * figées dont une appli surveillée était éligible (un jour sans ligne ne compte pas comme « sans joker » à lui seul).
     */
    fun isWeekWithoutJoker(stats: StatsData, monday: Long, today: Long = monday + 7): Boolean {
        val days = (monday..monday + 6)
        if (days.any { (stats.days[it]?.emergencies ?: 0) > 0 }) return false
        // Même verdict que la série (§16.3) : un jour hors série, sauté ou non surveillé (PushBlock désactivé) ne compte pas.
        return days.count { d ->
            stats.days[d]?.frozen?.hasEligibleApp == true && DayVerdict.of(stats, d, today, emptyMap(), false).let {
                (it.kind == VerdictKind.VALIDE || it.kind == VerdictKind.RATE) && DayFailure.NotMonitored !in it.failures
            }
        } >= XpRules.MIN_WEEK_DATA_DAYS
    }

    /**
     * Série des badges (Q7, P15, Q36) : jours **clos** consécutifs validés dont la ligne figée a une appli éligible, à partir d'hier
     * (aujourd'hui ne compte jamais : un badge tombe à la clôture). Un jour sauté est passé ; tout autre jour arrête. Jours >= départ,
     * appli éligible requise maintenant ([XpContext.eligibleNow]). La flamme de l'Accueil garde [HomeLogic.streak] (aujourd'hui compris).
     */
    fun streakOf(ctx: XpContext): Int {
        if (!ctx.eligibleNow) return 0
        val fresh = ctx.stats.copy(days = ctx.stats.days.filterKeys { it >= ctx.startDay })
        val start = maxOf(DayVerdict.startOf(fresh, ctx.today), ctx.startDay)
        var n = 0
        var day = ctx.today - 1
        while (day >= start) {
            val v = DayVerdict.of(fresh, day, ctx.today, ctx.thresholdsMs, false)
            when {
                v.kind == VerdictKind.SAUTE -> Unit
                v.kind == VerdictKind.VALIDE && fresh.days[day]?.frozen?.hasEligibleApp == true -> n++
                else -> return n
            }
            day--
        }
        return n
    }

    /**
     * Paliers de badges mérités et pas encore crédités, chacun une seule fois (clé `badge:<famille>:<n>`). Les familles liées aux limites
     * exigent une appli surveillée éligible aujourd'hui ([XpContext.eligibleNow]).
     */
    fun badges(view: XpLedgerView, ctx: XpContext, atMs: Long): List<XpEntry> {
        val inputs = BadgeInputs(view, streakOf(ctx))
        return BadgeFamilies.all.flatMap { f ->
            val value = if (f.limitLinked && !ctx.eligibleNow) 0 else f.counter(inputs)
            f.tiers.withIndex().filter { (i, t) -> value >= t.threshold && !view.has(f.key(i + 1)) }
                .map { (i, t) -> XpEntry(f.key(i + 1), ctx.today, atMs, XpSource.BADGE, t.xp) }
        }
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

    /** Un défi de répétitions réussi : ses répétitions, puis tout ce que cela déclenche (objectif du jour, badges). */
    fun afterChallenge(view: XpLedgerView, free: Boolean, reps: Int, atMs: Long, ctx: XpContext, exercise: Exercise = Exercise.POMPE): XpResult {
        val first = repetitions(view, free, reps, atMs, ctx.today, exercise)
        val entries = listOfNotNull(first?.first)
        return XpResult(entries + evaluate(view + entries, ctx, atMs), first?.second)
    }
}
