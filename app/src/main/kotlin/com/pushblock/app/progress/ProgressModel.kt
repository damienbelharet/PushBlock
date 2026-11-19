package com.pushblock.app.progress

import com.pushblock.app.home.HomeLogic
import com.pushblock.app.stats.StatsData
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** Étendue d'un écran détail : J / S / M / 3M / A. */
enum class Span { DAY, WEEK, MONTH, QUARTER, YEAR }

enum class MetricKind { DURATION, COUNT, YES_NO }

/** Morceau de texte d'une valeur : [big] = chiffres en grand, sinon unité en petit (« 1 », « h », « 15 »). */
data class TextPart(val text: String, val big: Boolean)

/**
 * Ce qui distingue une métrique pour l'écran détail : valeurs par jour, limite/objectif (figé pour un jour clos), détail horaire et
 * textes. Tout le reste (périodes, barres, axe, liste) est commun et vit dans [ProgressModel].
 */
interface DaySource {
    val kind: MetricKind
    /** Premier jour avec des données (null = aucune). Avant : « Pas de données ». */
    val firstDay: Long?
    /** Valeur du jour (ms, nombre, ou 0/1) ; 0 sans enregistrement. */
    fun value(day: Long): Long
    /** Jour à partir de [firstDay] qui a pourtant « Pas de données » (Série : jour sauté ou hors série, §16.3). */
    fun hasData(day: Long): Boolean = true
    /** Limite (durée) ou objectif (nombre) du jour : figé à la clôture, actuel pour aujourd'hui ; 0 = aucun. */
    fun goal(day: Long): Long
    /** 24 valeurs horaires, ou null s'il n'y a pas de détail horaire pour ce jour. */
    fun hours(day: Long): LongArray?
    /** [value] atteint-il [goal] ? (durée : sous la limite ; nombre : au moins l'objectif). */
    fun met(value: Long, goal: Long): Boolean

    // Textes
    fun parts(v: Long): List<TextPart>
    /** Maximum de l'axe pour une plus grande valeur [dataMax] : durée = heure supérieure (minute si < 1 h), nombre = valeur exacte. */
    fun axisMax(dataMax: Long): Long
    /** Étiquette d'une graduation ([v] sur un axe de maximum [axisMax]) : durée tronquée à l'heure (« 5h »), nombre arrondi. */
    fun axisLabel(v: Long, axisMax: Long): String
    /** Étiquette de l'objectif sur l'axe (exacte : « 3h », « 2h30 », « 150 »). */
    fun goalLabel(v: Long): String
    /** L'objectif dans le texte (« sur 3h », « sur 2h 30min ») : même format que les valeurs. */
    fun goalPlain(v: Long): String = goalLabel(v)
    /** Graduation précise quand les étiquettes tronquées se répètent (axe de 2 h : « 2h », « 1h », « 0h », « 0h » devient « 2h », « 1h20 », « 40min », « 0 »). */
    fun axisLabelPrecise(v: Long): String = if (v <= 0L) "0" else goalLabel(v)
    /** Seconde ligne d'une rangée de période : « Sous la limite 4 jours ». */
    fun metLabel(days: Int): String
    /** Phrase de coaching du jour affiché ([value] sur [goal]) ; [isToday] : le jour est en cours. */
    fun dayPhrase(value: Long, goal: Long, isToday: Boolean, hasData: Boolean, hourly: Boolean): String
    /** Phrase de la vue J du jour [day] ; par défaut [dayPhrase] (la série la remplace pour donner la vraie cause d'un jour raté). */
    fun dayPhraseAt(day: Long, value: Long, goal: Long, isToday: Boolean, hasData: Boolean, hourly: Boolean): String =
        dayPhrase(value, goal, isToday, hasData, hourly)
    /**
     * Phrase d'une période : [metDays] jours atteints sur [doneDays] jours comptés, [total] cumulé (même unité que [value]),
     * [days] jours avec données.
     */
    fun periodPhrase(span: Span, metDays: Int, doneDays: Int, total: Long, perDay: Long, days: Int): String
    /** Unité après le chiffre en vue période (« par jour (moy.) »). */
    val perDaySuffix: String

    /** Les sceaux s'appliquent-ils aussi au jour en cours ? Durées : jamais (le jour n'est pas fini) ; pompes : dès que c'est fait. */
    val sealsToday: Boolean get() = false
    /** Unité ajoutée en petit après la valeur [v] d'une rangée (« pompe » pour 0 et 1, « pompes » au-delà) ; vide = aucune. */
    fun rowUnit(v: Long): String = ""
    /** Titre de la colonne des listes de période. */
    val listHeader: String get() = "Moy. par jour"
    /** Les rangées de semaine / mois portent-elles une seconde ligne (« Sous la limite 4 jours ») ? */
    val rowSubtitles: Boolean get() = true
    /** Valeur d'une période à partir des valeurs de ses jours : moyenne par jour (jours oui/non : nombre de jours validés). */
    fun aggregate(vals: List<Long>): Long = if (vals.isEmpty()) 0L else vals.sum() / vals.size
    fun aggParts(vals: List<Long>): List<TextPart> = parts(aggregate(vals))
    /** Période atteinte (sceau) : moyenne des jours contre l'objectif ; jours oui/non : tous validés. */
    fun metAgg(vals: List<Long>, goal: Long): Boolean = vals.isNotEmpty() && goal > 0 && met(aggregate(vals), goal)
    /** Conditions de la validation du jour [day] (jours oui/non) ; vide pour les autres métriques. */
    fun conditions(day: Long): List<ConditionModel> = emptyList()
    /** Grand chiffre du jour et le texte qui le suit, si la métrique en a un propre (série : « 29 jours » « de série »). */
    fun dayHeadline(day: Long): Pair<List<TextPart>, String>? = null
    /** Grand chiffre d'une vue période et son texte qui suit. */
    fun periodHeadline(vals: List<Long>): Pair<List<TextPart>, String> = parts(aggregate(vals)) to " $perDaySuffix"

    // --- Grand chiffre qui glisse (Mouvement 4b) : le NOMBRE qui défile et le texte affiché pour un nombre donné. Pour le nombre final, le texte est celui de dayHeadline / periodHeadline.
    /** Nombre du grand chiffre d'un jour (durées : ms ; nombres : valeur ; série : jours de série). */
    fun dayBig(day: Long): Long = value(day)
    /** Morceaux du grand chiffre d'un jour pour le nombre [n] (même texte que [dayHeadline] pour [dayBig]). */
    fun dayBigParts(day: Long, n: Long): List<TextPart> = parts(n)
    /** Nombre du grand chiffre d'une vue période. */
    fun periodBig(vals: List<Long>): Long = aggregate(vals)
    /** Morceaux du grand chiffre d'une vue période pour le nombre [n] (même texte que [periodHeadline] pour [periodBig]). */
    fun periodBigParts(n: Long): List<TextPart> = parts(n)
}

data class AxisLabel(val text: String, /** 0 = bas, 1 = haut. */ val fraction: Float, val goal: Boolean)
data class XLabel(val text: String, val index: Int, val tick: Boolean)
data class BarModel(val value: Long, val present: Boolean, val reached: Boolean)
enum class ConditionState { OK, WARN, FAIL, /** En cours, sans alerte (aujourd'hui, objectif de la semaine) : horloge grise. */ PENDING }

/** Une condition de la validation d'un jour (« Ce qui compte aujourd'hui ») : nom, statut, état, et la métrique ouverte au tap (vue J ce jour-là). */
data class ConditionModel(val name: String, val status: String, val state: ConditionState, val metricKey: String)

data class RowModel(val label: String, val parts: List<TextPart>, val reached: Boolean, val hasData: Boolean, val subtitle: String? = null)

data class DetailModel(
    val span: Span, val offset: Int,
    val periodLabel: String, val canPrev: Boolean, val canNext: Boolean,
    val hasData: Boolean,
    val bigParts: List<TextPart>, /** Après le chiffre : « sur 3 h » (jour) ou « par jour (moy.) ». */ val unitText: String,
    val coaching: String,
    /** Vue J : part de la limite/objectif consommée (0..1+), sinon null. */
    val gauge: Float?,
    val bars: List<BarModel>, val goal: Long?, val axisMax: Long,
    val axisLabels: List<AxisLabel>, val xLabels: List<XLabel>,
    /** Vue J : pas de détail horaire pour ce jour. */
    val hourlyMissing: Boolean,
    val listTitle: String?, val listHeader: String?, val rows: List<RowModel>,
    /** Jours oui/non (J, S, M) : barres pleine hauteur, claires si validé, sombres sinon ; pas d'axe ni d'objectif. */
    val binary: Boolean = false,
    /** Jours oui/non, vue J : titre « Ce qui compte aujourd'hui » / « Ce qui a compté » et une carte par condition de la validation. */
    val conditionsTitle: String? = null, val conditions: List<ConditionModel> = emptyList(),
    /**
     * Grand chiffre qui glisse (Mouvement 4b) : [bigNumber] est le nombre final et [bigFormat] le texte affiché pour un nombre donné (`bigFormat(bigNumber)` = [bigParts]).
     * Le nombre glisse de l'ancien au nouveau (changement de période, donnée qui change) ; le texte, lui, est toujours celui du nombre FINAL pour TalkBack.
     */
    val bigNumber: Long = 0L, val bigFormat: ((Long) -> List<TextPart>)? = null,
) {
    /** Morceaux du grand chiffre pour le nombre [n] (le nombre final : [bigParts]). */
    fun bigPartsAt(n: Long): List<TextPart> = bigFormat?.invoke(n) ?: bigParts
}

object ProgressModel {
    const val QUARTER_WEEKS = 13

    private val FR = Locale.FRENCH
    private fun date(day: Long) = LocalDate.ofEpochDay(day)
    private fun monthShort(m: Int) = java.time.Month.of(m).getDisplayName(TextStyle.SHORT, FR)
    private fun monthFull(m: Int) = java.time.Month.of(m).getDisplayName(TextStyle.FULL, FR)
    private fun mondayOf(day: Long) = day - Math.floorMod(day + 3, 7L)

    /** Plage de jours (epoch days) couverte par [span] décalé de [offset] périodes ; pour A et 3M, les jours de la 1re à la dernière période. */
    fun range(span: Span, offset: Int, today: Long): LongRange = when (span) {
        Span.DAY -> (today - offset).let { it..it }
        Span.WEEK -> (today - 7L * offset).let { it - 6..it }
        // Mois en cours : du 1er à aujourd'hui (Health affiche « Oct 1–30 » le 30 octobre : une barre par jour écoulé) ; mois passés : en entier.
        Span.MONTH -> YearMonth.from(date(today)).minusMonths(offset.toLong()).let { it.atDay(1).toEpochDay()..(if (offset == 0) today else it.atEndOfMonth().toEpochDay()) }
        Span.QUARTER -> (mondayOf(today) + 6 - 91L * offset).let { it - 13 * 7 + 1..it }
        Span.YEAR -> YearMonth.from(date(today)).minusMonths(12L * offset).let { it.minusMonths(11).atDay(1).toEpochDay()..it.atEndOfMonth().toEpochDay() }
    }

    fun periodLabel(span: Span, offset: Int, today: Long): String {
        val r = range(span, offset, today)
        val a = date(r.first); val b = date(r.last)
        return when (span) {
            Span.DAY -> when (offset) {
                0 -> "Aujourd'hui"
                1 -> "Hier"
                else -> "${a.dayOfWeek.getDisplayName(TextStyle.SHORT, FR)} ${a.dayOfMonth} ${monthShort(a.monthValue)}"
            }
            Span.WEEK, Span.MONTH -> dayRange(a, b)
            Span.QUARTER -> if (a.year == b.year) "${monthShort(a.monthValue)}–${monthShort(b.monthValue)}"
            else "${monthShort(a.monthValue)} ${a.year}–${monthShort(b.monthValue)} ${b.year}"
            Span.YEAR -> "${monthShort(a.monthValue)} ${a.year}–${monthShort(b.monthValue)} ${b.year}"
        }
    }

    /** « 24–30 oct. », « 28 sept.–4 oct. ». */
    private fun dayRange(a: LocalDate, b: LocalDate): String =
        if (a.month == b.month && a.year == b.year) "${a.dayOfMonth}–${b.dayOfMonth} ${monthShort(b.monthValue)}"
        else "${a.dayOfMonth} ${monthShort(a.monthValue)}–${b.dayOfMonth} ${monthShort(b.monthValue)}"

    /** Une graduation de l'étiquette d'objectif est masquée si elle est plus proche que ça (part de la hauteur) : mesuré sur energy_m (0,096) et energy_a (0,117) masquées, energy_s (0,161) affichée. */
    const val GOAL_CLEARANCE = 0.139f

    fun build(src: DaySource, span: Span, offset: Int, today: Long): DetailModel {
        val r = range(span, offset, today)
        val first = src.firstDay
        fun has(day: Long) = first != null && day >= first && day <= today && src.hasData(day)
        val canPrev = first != null && first < r.first
        val label = periodLabel(span, offset, today)
        val daysWithData = r.filter(::has)
        val hasData = daysWithData.isNotEmpty()

        // --- barres
        var bars: List<BarModel> = emptyList()
        var xLabels: List<XLabel> = emptyList()
        var hourlyMissing = false
        var goalLine: Long? = null
        val lastDay = minOf(r.last, today)
        val goalAtEnd = src.goal(lastDay)
        val yesNo = src.kind == MetricKind.YES_NO
        // Comme Health (energy_s : 17 529 / 7 = 2 504 ; energy_a : « This month » scellé) : les moyennes, les sceaux d'agrégat et la
        // période en cours incluent le jour en cours. Les jours pris individuellement gardent leurs règles ([dayMet]).
        fun avg(days: List<Long>) = src.aggregate(days.map(src::value))
        /** Période atteinte (sceau) : moyenne par jour de ses jours avec données comparée à la limite / l'objectif du dernier jour de la période. */
        fun reachedAvg(days: List<Long>, end: Long): Boolean = days.isNotEmpty() && src.metAgg(days.map(src::value), src.goal(end))
        /** Jour atteint (sceau) : jour clos (ou jour en cours si la métrique le permet), avec données, objectif défini et atteint. */
        fun dayMet(d: Long) = has(d) && (d < today || src.sealsToday) && src.goal(d) > 0 && src.met(src.value(d), src.goal(d))
        when (span) {
            Span.DAY -> {
                // Valeur > 0 sans aucune heure enregistrée (temps compté avant les compteurs horaires) : pas de détail horaire.
                val h = if (yesNo) null else src.hours(r.first)?.takeIf { it.sum() > 0L || src.value(r.first) <= 0L }
                hourlyMissing = h == null && !yesNo
                bars = if (h == null) emptyList() else h.map { BarModel(it, true, false) }
                xLabels = if (yesNo) emptyList() else listOf(0, 6, 12, 18).map { XLabel("$it", it, true) }
            }
            Span.WEEK -> {
                bars = r.map { d -> if (has(d)) BarModel(src.value(d), true, dayMet(d)) else BarModel(0, false, false) }
                xLabels = r.mapIndexed { i, d -> XLabel(weekdayLetter(d), i, false) }
                goalLine = goalAtEnd
            }
            Span.MONTH -> {
                bars = r.map { d -> if (has(d)) BarModel(src.value(d), true, dayMet(d)) else BarModel(0, false, false) }
                val n = r.count()
                xLabels = (listOf(1, 5, 10, 15, 20, 25) + n).map { XLabel("$it", it - 1, true) }
                goalLine = goalAtEnd
            }
            Span.QUARTER -> {
                val weeks = (0 until QUARTER_WEEKS).map { w -> (r.first + 7L * w)..(r.first + 7L * w + 6) }
                bars = weeks.map { wk ->
                    val ds = wk.filter(::has)
                    BarModel(avg(ds), ds.isNotEmpty(), reachedAvg(ds, wk.last))
                }
                xLabels = monthLabels(weeks)
                goalLine = goalAtEnd
            }
            Span.YEAR -> {
                val months = (0 until 12).map { m -> YearMonth.from(date(r.first)).plusMonths(m.toLong()) }
                bars = months.map { ym ->
                    val ds = (ym.atDay(1).toEpochDay()..ym.atEndOfMonth().toEpochDay()).filter(::has)
                    BarModel(avg(ds), ds.isNotEmpty(), reachedAvg(ds, ym.atEndOfMonth().toEpochDay()))
                }
                xLabels = months.mapIndexed { i, ym -> XLabel(monthFull(ym.monthValue).take(1).uppercase(), i, false) }
                goalLine = goalAtEnd
            }
        }
        // Jours oui/non : pas d'objectif en barres ; en 3M et A, les barres comptent les jours validés (axe en nombres).
        if (yesNo) goalLine = null
        if (goalLine != null && goalLine <= 0) goalLine = null
        val binary = yesNo && (span == Span.WEEK || span == Span.MONTH)

        // --- axe
        val dataMax = bars.filter { it.present }.maxOfOrNull { it.value } ?: 0L
        val axisMax = if (binary || (yesNo && span == Span.DAY)) 1L else maxOf(src.axisMax(maxOf(dataMax, goalLine ?: 0L, 1L)), 3L)
        // Graduations aux tiers exacts du maximum (3 → 2/3 → 1/3 → 0).
        var ticks = if (axisMax == 1L || (span == Span.DAY && dataMax <= 0L)) emptyList()
        else listOf(3, 2, 1, 0).map { k -> AxisLabel(src.axisLabel(Math.round(axisMax * k / 3.0), axisMax), k / 3f, false) }
        // Étiquettes tronquées identiques (axe court) : on passe aux étiquettes précises plutôt que d'afficher « 0h » deux fois.
        if (ticks.map { it.text }.distinct().size < ticks.size) {
            ticks = listOf(3, 2, 1, 0).map { k -> AxisLabel(src.axisLabelPrecise(Math.round(axisMax * k / 3.0)), k / 3f, false) }
        }
        val goalFraction = goalLine?.let { (it.toFloat() / axisMax).coerceIn(0f, 1f) }
        // L'étiquette d'objectif masque une graduation trop proche (Health : 2 012 absent à côté de 2 591).
        val axisLabels = ticks.filter { t -> goalFraction == null || kotlin.math.abs(t.fraction - goalFraction) >= GOAL_CLEARANCE } +
            listOfNotNull(goalFraction?.let { AxisLabel(src.goalLabel(goalLine!!), it, true) })

        // --- chiffre, phrase, jauge
        val used = daysWithData
        val total = used.sumOf { src.value(it) }
        val perDay = avg(daysWithData)
        // Jours comptés dans « N jours sur M » : les jours clos, plus aujourd'hui si la métrique se scelle dès que c'est fait.
        val doneDays = daysWithData.filter { it < today || src.sealsToday }
        val metDays = doneDays.count { dayMet(it) }
        val big: List<TextPart>
        val unit: String
        val coaching: String
        var gauge: Float? = null
        var bigNumber = 0L
        var bigFormat: ((Long) -> List<TextPart>)? = null
        if (span == Span.DAY) {
            val d = r.first
            val v = src.value(d); val g = src.goal(d)
            bigNumber = src.dayBig(d); bigFormat = { n -> src.dayBigParts(d, n) }
            val dh = if (hasData) src.dayHeadline(d) else null
            big = dh?.first ?: if (hasData) src.parts(v) else emptyList()
            unit = dh?.second ?: if (hasData && g > 0) " sur " + src.goalPlain(g) else ""
            coaching = src.dayPhraseAt(d, v, g, d == today, hasData, !hourlyMissing)
            gauge = if (yesNo) null else if (hasData && g > 0) v.toFloat() / g else if (hasData) 0f else null
        } else {
            val head = src.periodHeadline(used.map(src::value))
            bigNumber = src.periodBig(used.map(src::value)); bigFormat = { n -> src.periodBigParts(n) }
            big = if (hasData) head.first else emptyList()
            unit = if (hasData) head.second else ""
            coaching = if (hasData) src.periodPhrase(span, metDays, doneDays.size, total, perDay, daysWithData.size) else "Pas de données sur cette période."
        }

        // --- liste
        val (title, header, rows) = rowsFor(src, span, r, today, ::has, ::reachedAvg, ::dayMet, label)
        val conds = if (span == Span.DAY && hasData) src.conditions(r.first) else emptyList()
        val condTitle = if (conds.isEmpty()) null else if (r.first == today) "Ce qui compte aujourd'hui" else "Ce qui a compté"
        return DetailModel(
            span, offset, label, canPrev, offset > 0, hasData, big, unit, coaching, gauge,
            bars, goalLine, axisMax, axisLabels, xLabels, hourlyMissing, title, header, rows, binary, condTitle, conds,
            bigNumber, bigFormat,
        )
    }

    private fun weekdayLetter(day: Long) = when (date(day).dayOfWeek.value) { 1 -> "L"; 2 -> "M"; 3 -> "M"; 4 -> "J"; 5 -> "V"; 6 -> "S"; else -> "D" }

    /** Un libellé de mois (nom complet) sous la première semaine de chaque mois, la 1re barre incluse ; deux libellés trop proches : le second saute. */
    private fun monthLabels(weeks: List<LongRange>): List<XLabel> {
        val out = mutableListOf<XLabel>()
        var lastMonth = -1
        weeks.forEachIndexed { i, wk ->
            // Le mois d'une semaine = celui de son jeudi (convention ISO).
            val m = date(wk.first + 3).monthValue
            if (m != lastMonth) {
                if (out.isEmpty() || i - out.last().index >= 3) out += XLabel(monthFull(m), i, true)
                lastMonth = m
            }
        }
        return out
    }

    private data class Rows(val title: String?, val header: String?, val rows: List<RowModel>)

    private fun rowsFor(
        src: DaySource, span: Span, r: LongRange, today: Long, has: (Long) -> Boolean,
        reachedAvg: (List<Long>, Long) -> Boolean, dayMet: (Long) -> Boolean, label: String,
    ): Rows {
        fun unit(v: Long) = src.rowUnit(v).let { if (it.isEmpty()) emptyList() else listOf(TextPart(" $it", false)) }
        fun row(rowLabel: String, days: List<Long>, end: Long, subtitle: Boolean = false) = RowModel(
            rowLabel, if (days.isEmpty()) emptyList() else src.aggParts(days.map(src::value)) + unit(src.aggregate(days.map(src::value))), reachedAvg(days, end), days.isNotEmpty(),
            if (subtitle && src.rowSubtitles && days.isNotEmpty()) src.metLabel(days.count { dayMet(it) }) else null,
        )
        return when (span) {
            Span.DAY -> Rows(null, null, emptyList())
            Span.WEEK -> Rows(label, null, r.reversed().map { d ->
                val ds = if (has(d)) listOf(d) else emptyList()
                val l = when (today - d) {
                    0L -> "Aujourd'hui"
                    1L -> "Hier"
                    else -> date(d).let { "${it.dayOfWeek.getDisplayName(TextStyle.SHORT, FR)} ${it.dayOfMonth} ${monthShort(it.monthValue)}" }
                }
                RowModel(l, if (ds.isEmpty()) emptyList() else src.parts(src.value(d)) + unit(src.value(d)), dayMet(d), ds.isNotEmpty())
            })
            Span.MONTH -> {
                val weeks = generateSequence(mondayOf(r.first)) { it + 7 }.takeWhile { it <= r.last }.toList().reversed()
                Rows(label, src.listHeader, weeks.map { m ->
                    val wk = maxOf(m, r.first)..minOf(m + 6, r.last)
                    val l = if (today in m..m + 6) "Cette semaine" else dayRange(date(wk.first), date(wk.last))
                    row(l, wk.filter(has), wk.last, subtitle = true)
                })
            }
            Span.QUARTER -> Rows(label, src.listHeader, (0 until QUARTER_WEEKS).map { r.first + 7L * it }.reversed().map { m ->
                val wk = m..m + 6
                row(if (today in wk) "Cette semaine" else dayRange(date(m), date(m + 6)), wk.filter(has), wk.last, subtitle = true)
            })
            Span.YEAR -> Rows(label, src.listHeader, (0 until 12).map { YearMonth.from(date(r.first)).plusMonths(it.toLong()) }.reversed().map { ym ->
                val ms = ym.atDay(1).toEpochDay()..ym.atEndOfMonth().toEpochDay()
                val l = if (today in ms) "Ce mois-ci" else monthFull(ym.monthValue).replaceFirstChar { it.uppercase() }
                row(l, ms.filter(has), ms.last)
            })
        }
    }
}

/** Écran total : toutes les applis, limite indicative d'écran (jamais bloquante). */
class ScreenTotalSource(private val stats: StatsData, private val today: Long, private val currentLimitMs: Long) : DaySource {
    override val kind = MetricKind.DURATION
    override val firstDay: Long? = stats.days.filter { it.value.screenPerApp.isNotEmpty() }.keys.minOrNull()
    override fun value(day: Long) = stats.days[day]?.screenMs ?: 0L
    override fun goal(day: Long): Long {
        val frozen = stats.days[day]?.frozen
        return if (day < today && frozen != null) frozen.screenLimitMs else currentLimitMs
    }
    override fun hours(day: Long): LongArray? {
        val h = stats.days[day]?.screenHours?.takeIf { it.isNotEmpty() } ?: return null
        return LongArray(24) { h[it] ?: 0L }
    }
    override fun met(value: Long, goal: Long) = value < goal

    override fun parts(v: Long) = DurationText.parts(v)
    override fun axisMax(dataMax: Long) = DurationText.axisMax(dataMax)
    override fun axisLabel(v: Long, axisMax: Long) = DurationText.axisLabel(v, axisMax)
    override fun goalLabel(v: Long) = DurationText.goal(v)
    override fun goalPlain(v: Long) = DurationText.plain(v)
    override fun metLabel(days: Int) = "Sous la limite $days ${if (days > 1) "jours" else "jour"}"
    override val perDaySuffix = "par jour (moy.)"

    override fun dayPhrase(value: Long, goal: Long, isToday: Boolean, hasData: Boolean, hourly: Boolean): String = when {
        !hasData -> "Pas de données pour ce jour."
        goal <= 0 -> "Aucune limite d'écran n'est définie."
        isToday && value < goal -> "Il te reste ${DurationText.plain(goal - value)} avant ta limite du jour."
        value < goal -> "Tu es resté sous ta limite, avec ${DurationText.plain(goal - value)} de marge."
        else -> "${DurationText.overLimit(value - goal)}."
    }

    override fun periodPhrase(span: Span, metDays: Int, doneDays: Int, total: Long, perDay: Long, days: Int): String {
        val t = DurationText.plain(total)
        if (doneDays == 0) return "Pour l'instant, $t d'écran au total."
        val n = when (metDays) { 0 -> "aucun jour"; 1 -> "1 jour"; else -> "$metDays jours" }
        return "Tu es resté sous ta limite $n sur $doneDays, pour un total de $t."
    }
}

/**
 * Durées de Progrès : un seul format, celui de [HomeLogic.durationLabel] (« 1 h 58 min », « 26 min », « 3 h », espaces insécables). Chiffres en grand,
 * unités en petit ([parts]) ; [plain] = le même texte pour les phrases, la liste et les descriptions TalkBack. Étiquettes d'axe et d'objectif : formes
 * compactes avec une espace fine insécable (« 5 h », « 2 h 30 »).
 */
object DurationText {
    private const val H = 3_600_000L
    private const val MIN = 60_000L
    private const val NB = HomeLogic.NBSP

    /** Espace fine insécable des étiquettes de graphique. */
    const val THIN = ' '
    private fun minutes(ms: Long) = ms.coerceAtLeast(0L) / MIN

    /** Les morceaux du texte de [HomeLogic.durationLabel] : leur concaténation lui est identique ([plain]). Les espaces insécables sont dans les unités. */
    fun parts(ms: Long): List<TextPart> {
        val m = minutes(ms)
        return when {
            m < 60 -> listOf(TextPart("$m", true), TextPart("${NB}min", false))
            m % 60 == 0L -> listOf(TextPart("${m / 60}", true), TextPart("${NB}h", false))
            else -> listOf(TextPart("${m / 60}", true), TextPart("${NB}h$NB", false), TextPart("%02d".format(m % 60), true), TextPart("${NB}min", false))
        }
    }

    /** Format unique des durées : [HomeLogic.durationLabel], y compris dans les phrases et le hub. */
    fun plain(ms: Long): String = HomeLogic.durationLabel(ms)

    /**
     * Formule unique du hub et du détail pour une limite atteinte ou dépassée de [excessMs] (≥ 0) : « Limite atteinte » à la limite exacte, sinon « Limite dépassée de 30 min ».
     * Le dépassement est STRICT : à la limite exacte, il n'y a rien à dépasser. Un dépassement de moins d'une minute s'affiche « 0 min » : il compte comme atteint.
     */
    fun overLimit(excessMs: Long): String =
        if (!isOver(excessMs)) "Limite atteinte" else "Limite dépassée de ${plain(excessMs)}"

    /** Vrai quand l'excès, arrondi à la minute inférieure, est d'au moins 1 min : la règle unique de « dépassé » / « atteint » ([overLimit], [overLimitShort], objectif). */
    fun isOver(excessMs: Long): Boolean = minutes(excessMs) > 0L

    /** Variante courte de [overLimit] (liste de causes) : « +12 min » (même arrondi), « limite atteinte » sous 1 min d'excès. */
    fun overLimitShort(excessMs: Long): String = if (!isOver(excessMs)) "limite atteinte" else "+${plain(excessMs)}"

    /** Maximum de l'axe : 3 pas ronds ([NiceAxis.durationMax]) ; vue J : 20 / 40 / 60 min. */
    fun axisMax(dataMax: Long): Long = NiceAxis.durationMax(dataMax)

    /** « 2 h » (« 1 h 30 » pour un pas de 1 h 30) quand l'axe dépasse une heure, « 20 min » sinon (« 30 s » pour un axe de moins de 3 min). */
    fun axisLabel(v: Long, axisMax: Long): String = when {
        axisMax > H -> if (v % H == 0L) "${v / H}${THIN}h" else goal(v)
        axisMax < 3 * MIN -> if (v <= 0L) "0" else "${v / 1000}${THIN}s" // axe de moins de 3 min : secondes, sinon « 0 min » partout
        else -> "${v / MIN}${THIN}min"
    }

    /** Objectif exact : « 3 h », « 2 h 30 », « 45 min ». */
    fun goal(v: Long): String {
        val m = minutes(v)
        return when {
            m < 60 -> "$m${THIN}min"
            m % 60 == 0L -> "${m / 60}${THIN}h"
            else -> "${m / 60}${THIN}h$THIN${"%02d".format(m % 60)}"
        }
    }
}
