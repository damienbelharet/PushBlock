package com.pushblock.app.progress

import com.pushblock.app.home.DayFailure
import com.pushblock.app.home.DayVerdict
import com.pushblock.app.home.HomeLogic
import com.pushblock.app.home.VerdictKind
import com.pushblock.app.settings.AppLabels
import com.pushblock.app.stats.DayStats
import com.pushblock.app.text.pompes
import com.pushblock.app.stats.StatsData
import java.time.Instant
import java.time.ZoneId

/** Nombre avec espace insécable entre les milliers (« 11 552 »). */
internal fun fmt(n: Long): String = "%,d".format(java.util.Locale.FRANCE, n).replace('\u202f', '\u00a0').replace(' ', '\u00a0')

private fun jours(n: Int) = if (n > 1) "$n jours" else "$n jour"


/** Détail d'une appli surveillée : temps de l'appli, limite de l'appli (figée à la clôture du jour). Blocage possible : « sous la limite » = jamais bloquée ce jour-là. */
class AppSource(
    private val stats: StatsData, private val pkg: String, private val label: String, private val today: Long, private val currentLimitMs: Long,
) : DaySource {
    override val kind = MetricKind.DURATION
    override val firstDay: Long? = stats.days.filter { it.value.perApp.isNotEmpty() }.keys.minOrNull()
    override fun value(day: Long) = stats.days[day]?.perApp?.get(pkg) ?: 0L
    /** Limite du jour : figée (jour clos) ou actuelle, plus le supplément du défi libre de ce jour (§17.3, même chiffre que la Série). */
    override fun goal(day: Long): Long {
        val frozen = stats.days[day]?.frozen?.appLimits?.get(pkg)
        val base = if (day < today && frozen != null) frozen else currentLimitMs
        return base + (stats.days[day]?.freeBonus?.get(pkg) ?: 0L)
    }
    /** Détail horaire de l'appli ; une appli non utilisée un jour où les compteurs horaires existent vaut 24 zéros. */
    override fun hours(day: Long): LongArray? {
        val d = stats.days[day] ?: return null
        val h = d.appHours[pkg]?.takeIf { it.isNotEmpty() }
        return when {
            h != null -> LongArray(24) { h[it] ?: 0L }
            d.screenHours.isNotEmpty() -> LongArray(24)
            else -> null
        }
    }
    override fun met(value: Long, goal: Long) = value < goal

    override fun parts(v: Long) = DurationText.parts(v)
    override fun axisMax(dataMax: Long) = DurationText.axisMax(dataMax)
    override fun axisLabel(v: Long, axisMax: Long) = DurationText.axisLabel(v, axisMax)
    override fun goalLabel(v: Long) = DurationText.goal(v)
    override fun goalPlain(v: Long) = DurationText.plain(v)
    override fun metLabel(days: Int) = "Sous la limite ${jours(days)}"
    override val perDaySuffix = "par jour (moy.)"

    override fun dayPhrase(value: Long, goal: Long, isToday: Boolean, hasData: Boolean, hourly: Boolean): String = when {
        !hasData -> "Pas de données pour ce jour."
        goal <= 0 -> "Aucune limite n'est définie pour $label."
        isToday && value < goal -> "Il te reste ${DurationText.plain(goal - value)} sur $label avant sa limite."
        value < goal -> "Tu es resté sous la limite de $label, avec ${DurationText.plain(goal - value)} de marge."
        else -> "${DurationText.overLimit(value - goal)}."
    }

    override fun periodPhrase(span: Span, metDays: Int, doneDays: Int, total: Long, perDay: Long, days: Int): String {
        val t = DurationText.plain(total)
        if (doneDays == 0) return "Pour l'instant, $t sur $label au total."
        val n = if (metDays == 0) "aucun jour" else jours(metDays)
        return "Tu es resté sous la limite de $label $n sur $doneDays, pour un total de $t."
    }
}

/** Pompes : total du jour, objectif du jour (figé à la clôture). Sceau dès que l'objectif est atteint, y compris aujourd'hui. Pompes par heure d'après l'horodatage des défis. */
class PushUpsSource(
    private val stats: StatsData, private val today: Long, private val currentGoal: Int, private val zone: ZoneId,
) : DaySource {
    override val kind = MetricKind.COUNT
    override val firstDay: Long? = stats.days.keys.minOrNull()
    override fun value(day: Long) = (stats.days[day]?.pushUps ?: 0).toLong()
    override fun goal(day: Long): Long {
        val frozen = stats.days[day]?.frozen
        return (if (day < today && frozen != null) frozen.pushGoal else currentGoal).toLong()
    }
    /** Disponible quand les compteurs horaires existent ce jour-là (ou qu'un défi y est horodaté) ; sinon : pas de détail horaire. */
    override fun hours(day: Long): LongArray? {
        val d = stats.days[day]?.takeIf { it.screenHours.isNotEmpty() || it.challengeLog.isNotEmpty() } ?: return null
        val out = LongArray(24)
        d.challengeLog.forEach { out[Instant.ofEpochMilli(it.atMs).atZone(zone).hour] += it.reps.toLong() }
        return out
    }
    override fun met(value: Long, goal: Long) = value >= goal
    override val sealsToday get() = true

    override fun parts(v: Long) = listOf(TextPart(fmt(v), true))
    override fun axisMax(dataMax: Long) = NiceAxis.countMax(dataMax)
    override fun axisLabel(v: Long, axisMax: Long) = fmt(v)
    override fun goalLabel(v: Long) = fmt(v)
    override fun metLabel(days: Int) = "Objectif atteint ${jours(days)}"
    override fun rowUnit(v: Long) = pompes(v)
    override val perDaySuffix = "pompes par jour (moy.)"
    /** « pompe par jour (moy.) » au singulier (0 et 1). */
    override fun periodHeadline(vals: List<Long>): Pair<List<TextPart>, String> = parts(aggregate(vals)) to " ${pompes(aggregate(vals))} par jour (moy.)"

    override fun dayPhrase(value: Long, goal: Long, isToday: Boolean, hasData: Boolean, hourly: Boolean): String = when {
        !hasData -> "Pas de données pour ce jour."
        goal <= 0 -> "Aucun objectif de pompes n'est défini."
        value >= goal -> "Objectif atteint, avec ${value - goal} ${pompes(value - goal)} de plus."
        isToday -> "Il te reste ${goal - value} ${pompes(goal - value)} pour atteindre ton objectif du jour."
        else -> "Il t'a manqué ${goal - value} ${pompes(goal - value)} pour atteindre ton objectif."
    }

    override fun periodPhrase(span: Span, metDays: Int, doneDays: Int, total: Long, perDay: Long, days: Int): String {
        if (doneDays == 0) return "Pour l'instant, ${fmt(total)} ${pompes(total)} au total."
        val n = if (metDays == 0) "aucun jour" else jours(metDays)
        return "Tu as atteint ton objectif $n sur $doneDays, pour un total de ${fmt(total)} ${pompes(total)}."
    }
}

/**
 * Série : verdict de chaque jour ([DayVerdict], §16.3, le même que l'Accueil). Validé (ou aujourd'hui pas encore raté) = 1 ; raté = 0
 * (« Pas validé », dont PushBlock désactivé) ; sauté ou hors série = « Pas de données » ([hasData] faux).
 */
class StreakSource(
    private val stats: StatsData, private val today: Long, private val thresholdsMs: Map<String, Long>, private val blockedNow: Boolean,
    private val current: Int, private val record: Int,
) : DaySource {
    override val kind = MetricKind.YES_NO
    override val firstDay: Long? = stats.days.keys.minOrNull()
    private fun verdict(day: Long) = DayVerdict.of(stats, day, today, thresholdsMs, blockedNow)
    override fun value(day: Long): Long = if (verdict(day).counts) 1L else 0L
    override fun hasData(day: Long): Boolean = verdict(day).kind.let { it != VerdictKind.SAUTE && it != VerdictKind.HORS_SERIE }
    override fun goal(day: Long) = 1L
    override fun hours(day: Long): LongArray? = null
    override fun met(value: Long, goal: Long) = value >= goal
    override val sealsToday get() = true
    override val rowSubtitles get() = false
    override val listHeader get() = "Jours validés"

    override fun parts(v: Long) = listOf(TextPart(if (v >= 1) "Validé" else "Pas validé", true))
    override fun axisMax(dataMax: Long) = NiceAxis.countMax(dataMax)
    override fun axisLabel(v: Long, axisMax: Long) = "$v"
    override fun goalLabel(v: Long) = "$v"
    override fun metLabel(days: Int) = ""
    override val perDaySuffix = ""

    override fun aggregate(vals: List<Long>) = vals.sum()
    override fun aggParts(vals: List<Long>) = listOf(TextPart("${vals.sum()}", true), TextPart(" sur ${vals.size} j", false))
    override fun metAgg(vals: List<Long>, goal: Long) = vals.isNotEmpty() && vals.all { it >= 1 }
    override fun periodHeadline(vals: List<Long>) = listOf(TextPart("${vals.sum()}", true)) to " sur ${jours(vals.size)}"

    /** Série en cours ce jour-là : jours validés consécutifs jusqu'à [day] inclus, jours sautés passés (0 si [day] n'est pas validé). */
    fun streakAt(day: Long): Int {
        val first = firstDay ?: return 0
        var n = 0
        var d = day
        while (d >= first) {
            val v = verdict(d)
            when {
                v.counts -> n++
                v.kind == VerdictKind.SAUTE -> Unit
                else -> return n
            }
            d--
        }
        return n
    }

    override fun dayHeadline(day: Long) = dayBigParts(day, streakAt(day).toLong()) to " de série"
    override fun dayBig(day: Long) = streakAt(day).toLong()
    override fun dayBigParts(day: Long, n: Long) = listOf(TextPart("$n", true), TextPart(if (n > 1) " jours" else " jour", false))
    override fun periodBig(vals: List<Long>) = vals.sum()
    override fun periodBigParts(n: Long) = listOf(TextPart("$n", true))

    /** « Record : 6 jours. », nombre et mot insécables (jamais « 6 » en fin de ligne et « jours » sur la suivante). */
    private val rec get() = "Record : $record${HomeLogic.NBSP}${if (record > 1) "jours" else "jour"}."

    override fun dayPhrase(value: Long, goal: Long, isToday: Boolean, hasData: Boolean, hourly: Boolean): String {
        return when {
            !hasData -> "Pas de données pour ce jour."
            isToday && value >= 1 -> "Tu es sous tes limites aujourd'hui : ta série continue. $rec"
            isToday -> "Une limite est atteinte aujourd'hui : ta série est interrompue. $rec"
            value >= 1 -> "Jour validé : tu es resté sous tes limites. $rec"
            else -> "Jour non validé : une limite a été atteinte. $rec"
        }
    }

    /**
     * Jour raté parce que PushBlock était désactivé ([DayFailure.NotMonitored]) : la phrase donne la vraie cause, et les autres causes du
     * verdict à la suite (« a », « a et b », « a, b et c », comme l'objectif de la semaine). Autres jours : [dayPhrase].
     */
    override fun dayPhraseAt(day: Long, value: Long, goal: Long, isToday: Boolean, hasData: Boolean, hourly: Boolean): String {
        val f = if (hasData) verdict(day).failures else emptyList()
        if (DayFailure.NotMonitored !in f) return dayPhrase(value, goal, isToday, hasData, hourly)
        val others = f.filter { it != DayFailure.NotMonitored }.map { WeekObjective.sentence(it) }
        return if (isToday) "${WeekObjective.joinAnd(listOf("PushBlock a été désactivé aujourd'hui") + others)} : ta série est interrompue. $rec"
        else "Jour non validé : ${WeekObjective.joinAnd(listOf(WeekObjective.sentence(DayFailure.NotMonitored)) + others)}. $rec"
    }

    /**
     * Conditions réellement utilisées par [HomeLogic.dayValid] : chaque appli surveillée sous sa limite (limite figée du jour clos, actuelle
     * pour aujourd'hui) et aucun défi de blocage ni joker. L'écran total n'en fait pas partie (limite indicative, jamais bloquante).
     * Appli : OK sous 80 % de la limite, WARN au-delà sans dépasser, FAIL à la limite (bloquée).
     * « PushBlock activé » : en tête, rouge, seulement un jour raté par [DayFailure.NotMonitored] (absente les autres jours).
     */
    override fun conditions(day: Long): List<ConditionModel> {
        val off = if (DayFailure.NotMonitored in verdict(day).failures) {
            listOf(ConditionModel("PushBlock activé", "Désactivé", ConditionState.FAIL, ProgressMetricKey.STREAK))
        } else emptyList()
        val d = stats.days[day] ?: DayStats()
        val limits = if (day < today && d.frozen != null) d.frozen.appLimits else thresholdsMs
        val apps = limits.map { (pkg, base) ->
            val limit = base + (d.freeBonus[pkg] ?: 0L) // limite du jour (supplément du défi libre, §17.3)
            val used = d.perApp[pkg] ?: 0L
            val state = when {
                limit > 0 && used >= limit -> ConditionState.FAIL
                limit > 0 && used > limit * 8 / 10 -> ConditionState.WARN
                else -> ConditionState.OK
            }
            ConditionModel(AppLabels.of(pkg), "${DurationText.plain(used)} sur ${DurationText.plain(limit)}", state, ProgressMetricKey.app(pkg))
        }
        val parts = buildList {
            // Espace insécable entre le nombre et le mot (« 1 joker » jamais coupé en fin de ligne).
            if (d.challenges > 0) add("${d.challenges}${HomeLogic.NBSP}défi${if (d.challenges > 1) "s" else ""} de blocage")
            if (d.emergencies > 0) add("${d.emergencies}${HomeLogic.NBSP}joker${if (d.emergencies > 1) "s" else ""} utilisé${if (d.emergencies > 1) "s" else ""}")
        }
        val challenge = ConditionModel(
            "Défis de blocage", if (parts.isEmpty()) "Aucun" else parts.joinToString(" · "),
            if (parts.isEmpty()) ConditionState.OK else ConditionState.FAIL, ProgressMetricKey.PUSHUPS,
        )
        return off + apps + challenge
    }

    override fun periodPhrase(span: Span, metDays: Int, doneDays: Int, total: Long, perDay: Long, days: Int): String =
        "Tu as validé ${jours(total.toInt())} sur $days. Série actuelle : ${if (current > 1) "$current jours" else "$current jour"}, record : ${if (record > 1) "$record jours" else "$record jour"}."
}
