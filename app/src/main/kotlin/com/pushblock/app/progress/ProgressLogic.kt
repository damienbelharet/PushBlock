package com.pushblock.app.progress

import com.pushblock.app.home.HomeLogic
import com.pushblock.app.home.UsageLevel
import com.pushblock.app.home.WeeklyGoals
import com.pushblock.app.settings.AppLabels
import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.StatsData
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

enum class Period { DAY, WEEK, MONTH }

/**
 * Une barre du graphique. [valueMs] et [limitMs] donnent la couleur ([level]) ; [hasData] faux = jour à venir ou d'avant
 * la première statistique (rien dessiné) ; [detail] = texte de la bulle d'appui long (vide : pas de bulle).
 */
data class ProgressBar(
    val label: String,
    val valueMs: Long,
    val limitMs: Long,
    val level: UsageLevel,
    val hasData: Boolean = true,
    val current: Boolean = false,
    val detail: String = "",
)

data class ProgressSummary(val title: String, val subtitle: String)

/** Carte principale : applis surveillées (moyenne par jour, ou total du jour en vue Jour) et son graphique. */
data class MainCard(val caption: String, val valueMs: Long, val limitMs: Long, val held: Boolean?, val bars: List<ProgressBar>)

/** Carte « Écran total » : [valueMs] = total du jour (vue Jour) ou moyenne par jour ([perDay]), coloré selon la limite indicative. */
data class ScreenCard(val valueMs: Long, val perDay: Boolean, val limitMs: Long, val level: UsageLevel, val badge: String)

/** Carte « Pompes » : total de la période ; [delta]/[deltaLabel] = évolution vs la période précédente (null si elle n'a pas de données). */
data class PushUpCard(val total: Int, val delta: Int?, val deltaLabel: String?)

/** Carte d'une appli surveillée : [bars] vide en vue Jour (la carte affiche alors une barre de progression). */
data class AppCard(val pkg: String, val label: String, val valueMs: Long, val limitMs: Long, val level: UsageLevel, val bars: List<ProgressBar>)

data class ProgressData(
    val period: Period,
    val summary: ProgressSummary,
    val main: MainCard,
    val screen: ScreenCard,
    val pushUps: PushUpCard,
    val apps: List<AppCard>,
)

/**
 * Logique pure de l'onglet Progrès (jours en epoch day, aucun Android).
 *
 * - Jour : aujourd'hui, une barre par appli surveillée. Semaine : la semaine des objectifs (lundi -> dimanche, 7 barres).
 *   Mois : les 30 derniers jours, aujourd'hui compris.
 * - Les moyennes ne comptent que les jours écoulés d'après la première statistique (jours vides compris).
 * - Limite des applis surveillées = somme des seuils actuels ; couleur de barre et « sous la limite » = même règle
 *   ([underLimit]). La limite d'écran indicative ne sert qu'à colorer.
 */
object ProgressLogic {
    const val MONTH_DAYS = 30

    /** Sous la limite : strictement en dessous (la limite atteinte = rouge) ; sans limite, jamais. */
    fun underLimit(valueMs: Long, limitMs: Long): Boolean = limitMs > 0L && valueMs < limitMs

    /** Vert / jaune / orange / rouge selon la part de la limite ; sans limite : vert. */
    fun level(valueMs: Long, limitMs: Long): UsageLevel = if (limitMs <= 0L) UsageLevel.GREEN else HomeLogic.usageLevel(valueMs, limitMs)

    /** Semaine affichée : celle des objectifs, ou le lundi d'aujourd'hui si elle n'est pas cohérente avec aujourd'hui (horloge). */
    fun weekStartFor(weekStart: Long, today: Long): Long = if (weekStart != Long.MIN_VALUE && today in weekStart..weekStart + 6) weekStart else WeeklyGoals.mondayOf(today)

    /** Jours écoulés (jusqu'à aujourd'hui) de la période affichée. */
    fun elapsedRange(period: Period, today: Long, weekStart: Long): LongRange = when (period) {
        Period.DAY -> today..today
        Period.WEEK -> weekStart..minOf(today, weekStart + 6)
        Period.MONTH -> today - (MONTH_DAYS - 1)..today
    }

    /** Période précédente, de même longueur que la période ÉCOULÉE pour la semaine (lundi à aujourd'hui <-> mêmes jours la semaine d'avant). */
    fun previousRange(period: Period, today: Long, weekStart: Long): LongRange = when (period) {
        Period.DAY -> today - 1..today - 1
        Period.WEEK -> {
            val n = elapsedRange(period, today, weekStart).count()
            weekStart - 7 until weekStart - 7 + n
        }
        Period.MONTH -> today - 2 * MONTH_DAYS + 1..today - MONTH_DAYS
    }

    /** Temps sur les applis surveillées [packages] pour un jour (les anciennes lignes sans détail comptent pour leur total). */
    fun monitoredMs(day: DayStats, packages: Set<String>): Long =
        if (day.perApp.isEmpty()) day.usageMs else day.perApp.filterKeys { it in packages }.values.sum()

    fun compute(
        stats: StatsData, period: Period, today: Long, weekStartRaw: Long, thresholdsMs: Map<String, Long>, screenLimitMs: Long,
    ): ProgressData {
        val ws = weekStartFor(weekStartRaw, today)
        val packages = thresholdsMs.keys
        val limit = thresholdsMs.values.sum()
        val first = stats.days.keys.minOrNull() ?: today
        val firstScreen = stats.days.filterValues { it.screenMs > 0L }.keys.minOrNull() ?: today
        val elapsed = elapsedRange(period, today, ws)
        val prev = previousRange(period, today, ws)

        fun dataDays(range: LongRange, from: Long) = range.filter { it in from..today }
        fun avg(days: List<Long>, f: (DayStats) -> Long) = if (days.isEmpty()) 0L else days.sumOf { f(stats.today(it)) } / days.size
        // Évolution : sans le jour en cours s'il y a des jours complets (lundi matin ne doit pas afficher « -90 % »).
        fun evoDays(range: LongRange, from: Long) = dataDays(range, from).let { if (it.size > 1 && it.last() == today) it.dropLast(1) else it }

        val monitoredDays = dataDays(elapsed, first)
        val screenDays = dataDays(elapsed, firstScreen)

        val sortedApps = packages.sortedWith(compareByDescending<String> { pkg -> avgOrToday(period, stats, today, monitoredDays, pkg) }.thenBy { AppLabels.of(it).lowercase() })

        val mainValue = when (period) {
            Period.DAY -> monitoredMs(stats.today(today), packages)
            else -> avg(monitoredDays) { monitoredMs(it, packages) }
        }
        val bars = when (period) {
            Period.DAY -> sortedApps.map { pkg ->
                val v = stats.today(today).perApp[pkg] ?: 0L
                val l = thresholdsMs.getValue(pkg)
                ProgressBar(AppLabels.of(pkg), v, l, level(v, l), detail = "${AppLabels.of(pkg)} · ${exactLabel(v)}")
            }
            else -> dayBars(stats, period, today, ws, first, limit) { monitoredMs(it, packages) }
        }
        val main = MainCard(
            caption = if (period == Period.DAY) "Applis surveillées · aujourd'hui" else "Applis surveillées · moyenne",
            valueMs = mainValue, limitMs = limit,
            held = if (limit > 0L) underLimit(mainValue, limit) else null,
            bars = bars,
        )

        val screenValue = if (period == Period.DAY) stats.today(today).screenMs else avg(screenDays) { it.screenMs }
        val screenLevel = level(screenValue, screenLimitMs)
        val limitLabel = HomeLogic.durationLabel(screenLimitMs)
        val screen = ScreenCard(
            screenValue, perDay = period != Period.DAY, limitMs = screenLimitMs, level = screenLevel,
            badge = when (screenLevel) {
                UsageLevel.GREEN -> "Sous $limitLabel"
                UsageLevel.YELLOW, UsageLevel.ORANGE -> "Proche de $limitLabel"
                UsageLevel.RED -> "Au-dessus de $limitLabel"
            },
        )

        val pushTotal = elapsed.sumOf { stats.today(it).pushUps }
        val prevHasData = prev.any { it in first..today }
        val delta = if (prevHasData) pushTotal - prev.sumOf { stats.today(it).pushUps } else null
        val against = when (period) { Period.DAY -> "hier"; Period.WEEK -> "sem. passée"; Period.MONTH -> "mois préc." }
        val pushUps = PushUpCard(
            pushTotal, delta,
            delta?.let { if (it == 0) "= $against" else "${if (it > 0) "+" else "−"}${abs(it)} vs $against" },
        )

        val appCards = sortedApps.map { pkg ->
            val l = thresholdsMs.getValue(pkg)
            val v = avgOrToday(period, stats, today, monitoredDays, pkg)
            AppCard(
                pkg, AppLabels.of(pkg), v, l, level(v, l),
                if (period == Period.DAY) emptyList() else dayBars(stats, period, today, ws, first, l) { it.perApp[pkg] ?: 0L },
            )
        }

        // Phrase-résumé : évolution du temps d'écran total vs la période précédente, sinon jours sous la limite.
        val curEvo = evoDays(elapsed, firstScreen)
        val prevEvo = dataDays(prev, firstScreen)
        val curAvg = if (curEvo.isEmpty()) 0L else curEvo.sumOf { stats.today(it).screenMs } / curEvo.size
        val prevAvg = if (prevEvo.isEmpty()) 0L else prevEvo.sumOf { stats.today(it).screenMs } / prevEvo.size
        val change = if (period != Period.DAY && curEvo.isNotEmpty() && prevEvo.isNotEmpty() && prevAvg > 0L) (curAvg - prevAvg).toDouble() / prevAvg else null
        val summary = summary(
            period, noStats = stats.days.isEmpty(), change = change, limit = limit, mainValue = mainValue,
            daysUnder = monitoredDays.count { underLimit(monitoredMs(stats.today(it), packages), limit) }, daysTotal = monitoredDays.size,
            screenToday = stats.today(today).screenMs,
        )
        return ProgressData(period, summary, main, screen, pushUps, appCards)
    }

    private fun avgOrToday(period: Period, stats: StatsData, today: Long, monitoredDays: List<Long>, pkg: String): Long =
        if (period == Period.DAY) stats.today(today).perApp[pkg] ?: 0L
        else if (monitoredDays.isEmpty()) 0L else monitoredDays.sumOf { stats.today(it).perApp[pkg] ?: 0L } / monitoredDays.size

    /** Barres par jour (Semaine : 7, Mois : 30) ; [value] lit le temps du jour, [limitMs] colore. */
    private fun dayBars(
        stats: StatsData, period: Period, today: Long, ws: Long, first: Long, limitMs: Long, value: (DayStats) -> Long,
    ): List<ProgressBar> {
        val days = if (period == Period.WEEK) (0L..6L).map { ws + it } else (today - (MONTH_DAYS - 1)..today).toList()
        return days.mapIndexed { i, day ->
            val label = when (period) {
                Period.WEEK -> "LMMJVSD"[i].toString()
                // Mois : un repère toutes les semaines en remontant depuis aujourd'hui (aujourd'hui = rond clair, sans texte).
                else -> if (day != today && (today - day) % 7 == 0L) "${LocalDate.ofEpochDay(day).dayOfMonth}" else ""
            }
            val hasData = day in first..today
            val v = if (hasData) value(stats.today(day)) else 0L
            val detail = when {
                day > today -> ""
                !hasData -> "${dateLabel(day)} · pas de données"
                else -> "${dateLabel(day)} · ${exactLabel(v)}"
            }
            ProgressBar(label, v, limitMs, level(v, limitMs), hasData, current = day == today, detail = detail)
        }
    }

    private fun summary(
        period: Period, noStats: Boolean, change: Double?, limit: Long, mainValue: Long, daysUnder: Int, daysTotal: Int, screenToday: Long,
    ): ProgressSummary {
        if (noStats) return ProgressSummary("Pas encore de données", "Reviens après quelques jours d'utilisation.")
        val daysLine = if (limit > 0L && daysTotal > 0) "$daysUnder ${if (daysUnder > 1) "jours" else "jour"} sur $daysTotal sous ta limite." else ""
        if (change != null) {
            val pct = (abs(change) * 100).roundToInt()
            val span = if (period == Period.WEEK) "cette semaine" else "ce mois-ci"
            val title = when {
                pct < STABLE_PERCENT -> "Ton temps d'écran est stable $span"
                change < 0 -> "Ton temps d'écran baisse de $pct % $span"
                else -> "Ton temps d'écran augmente de $pct % $span"
            }
            return ProgressSummary(title, daysLine)
        }
        if (limit <= 0L) return ProgressSummary("Aucune appli surveillée", "Choisis des applis dans les Réglages.")
        return if (period == Period.DAY) {
            ProgressSummary(
                if (underLimit(mainValue, limit)) "Tu es sous ta limite aujourd'hui" else "Tu as dépassé ta limite aujourd'hui",
                if (screenToday > 0L) "Écran total : ${HomeLogic.durationLabel(screenToday)}." else "",
            )
        } else {
            ProgressSummary(daysLine.removeSuffix("."), "L'évolution apparaîtra avec la période précédente.")
        }
    }

    /** Variation sous laquelle le temps d'écran est dit « stable » (en %). */
    const val STABLE_PERCENT = 5

    /** « 1 h 12 min 30 s », « 36 min 5 s », « 45 s » : la valeur exacte de la bulle. */
    fun exactLabel(ms: Long): String {
        val s = ms.coerceAtLeast(0L) / 1000L
        val h = s / 3600
        val m = s % 3600 / 60
        val sec = s % 60
        return buildList {
            if (h > 0) add("$h h")
            if (m > 0 || (h > 0 && sec > 0)) add("$m min")
            if (sec > 0 || isEmpty()) add("$sec s")
        }.joinToString(" ")
    }

    private val DAYS_FR = listOf("lun.", "mar.", "mer.", "jeu.", "ven.", "sam.", "dim.")
    private val MONTHS_FR = listOf("janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc.")

    /** « lun. 28 oct. » (sans Locale : identique sur tous les téléphones). */
    fun dateLabel(day: Long): String {
        val d = LocalDate.ofEpochDay(day)
        return "${DAYS_FR[d.dayOfWeek.value - 1]} ${d.dayOfMonth} ${MONTHS_FR[d.monthValue - 1]}"
    }
}
