package com.pushblock.app.progress

import com.pushblock.app.home.UsageLevel
import com.pushblock.app.home.WeeklyGoals
import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.StatsData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Onglet Progrès : agrégations Jour / Semaine / Mois, couleurs, phrase-résumé, cartes. */
class ProgressLogicTest {
    private val min = 60_000L
    private val ig = "com.instagram.android"
    private val lite = "com.instagram.lite"
    private val thresholds = mapOf(ig to 15 * min, lite to 15 * min) // limite des applis surveillées = 30 min
    private val screenLimit = 150 * min

    private val monday = WeeklyGoals.mondayOf(20_000L)
    private val today = monday + 3 // jeudi

    private fun d(igMin: Long = 0, liteMin: Long = 0, screenMin: Long = 0, push: Int = 0) = DayStats(
        usageMs = (igMin + liteMin) * min, pushUps = push,
        perApp = buildMap { if (igMin > 0) put(ig, igMin * min); if (liteMin > 0) put(lite, liteMin * min) },
        screenPerApp = if (screenMin > 0) mapOf("com.google.android.youtube" to screenMin * min) else emptyMap(),
    )

    private fun stats(vararg days: Pair<Long, DayStats>) = StatsData(mapOf(*days))

    private fun compute(s: StatsData, p: Period, t: Long = today, th: Map<String, Long> = thresholds) =
        ProgressLogic.compute(s, p, t, monday, th, screenLimit)

    // --- Couleurs et limite ---

    @Test fun level_thresholds_follow_the_sum_of_limits() {
        assertEquals(UsageLevel.GREEN, ProgressLogic.level(20 * min, 30 * min)) // 67 %
        assertEquals(UsageLevel.YELLOW, ProgressLogic.level(21 * min, 30 * min)) // 70 %
        assertEquals(UsageLevel.ORANGE, ProgressLogic.level(27 * min, 30 * min)) // 90 %
        assertEquals(UsageLevel.RED, ProgressLogic.level(30 * min, 30 * min)) // atteinte = rouge
        assertEquals(UsageLevel.GREEN, ProgressLogic.level(99 * min, 0)) // sans limite : vert
        assertTrue(ProgressLogic.underLimit(29 * min, 30 * min))
        assertFalse(ProgressLogic.underLimit(30 * min, 30 * min))
        assertFalse(ProgressLogic.underLimit(0, 0))
    }

    // --- Semaine ---

    @Test fun week_has_seven_bars_monday_to_sunday_with_today_marked_and_future_empty() {
        val s = stats(monday to d(igMin = 10), monday + 1 to d(igMin = 22), monday + 2 to d(igMin = 14, liteMin = 14), monday + 3 to d(igMin = 35))
        val bars = compute(s, Period.WEEK).main.bars
        assertEquals(7, bars.size)
        assertEquals("LMMJVSD", bars.joinToString("") { it.label })
        assertEquals(listOf(10 * min, 22 * min, 28 * min, 35 * min, 0L, 0L, 0L), bars.map { it.valueMs })
        assertEquals(listOf(UsageLevel.GREEN, UsageLevel.YELLOW, UsageLevel.ORANGE, UsageLevel.RED), bars.take(4).map { it.level })
        assertTrue(bars.all { it.limitMs == 30 * min })
        assertEquals(listOf(false, false, false, true, false, false, false), bars.map { it.current })
        assertEquals(listOf(true, true, true, true, false, false, false), bars.map { it.hasData })
        assertEquals("", bars[6].detail) // jour à venir : pas de bulle
        assertEquals("${ProgressLogic.dateLabel(today)} · 35 min", bars[3].detail)
    }

    @Test fun week_average_counts_elapsed_days_from_the_first_statistic() {
        // Première statistique mardi : le lundi (avant) ne compte pas dans la moyenne.
        val s = stats(monday + 1 to d(igMin = 20), monday + 3 to d(igMin = 10))
        val main = compute(s, Period.WEEK).main
        assertEquals(10 * min, main.valueMs) // (20 + 0 + 10) / 3 jours : mardi, mercredi (vide), jeudi
        assertEquals(30 * min, main.limitMs)
        assertEquals(true, main.held)
        assertFalse(compute(s, Period.WEEK).main.bars[0].hasData)
    }

    @Test fun held_badge_follows_the_average_against_the_limit_and_is_null_without_apps() {
        val over = stats(monday to d(igMin = 40), monday + 1 to d(igMin = 40), monday + 2 to d(igMin = 40), monday + 3 to d(igMin = 40))
        assertEquals(false, compute(over, Period.WEEK).main.held)
        assertNull(compute(over, Period.WEEK, th = emptyMap()).main.held)
    }

    @Test fun legacy_days_without_per_app_detail_count_their_total() {
        val s = stats(today to DayStats(usageMs = 12 * min))
        assertEquals(12 * min, compute(s, Period.DAY).main.valueMs)
    }

    // --- Jour ---

    @Test fun day_has_one_bar_per_monitored_app_colored_by_its_own_limit() {
        val s = stats(today to d(igMin = 14, liteMin = 3))
        val data = compute(s, Period.DAY)
        assertEquals(2, data.main.bars.size)
        assertEquals(17 * min, data.main.valueMs)
        val byValue = data.main.bars.map { it.valueMs }
        assertEquals(listOf(14 * min, 3 * min), byValue) // plus utilisée d'abord
        assertEquals(listOf(UsageLevel.ORANGE, UsageLevel.GREEN), data.main.bars.map { it.level }) // 93 % et 20 % de 15 min
        assertTrue(data.main.bars.all { it.limitMs == 15 * min })
        assertEquals(true, data.main.held)
        assertTrue(data.apps.all { it.bars.isEmpty() })
    }

    @Test fun day_view_ignores_unmonitored_apps_in_the_chart() {
        val s = stats(today to DayStats(usageMs = 20 * min, perApp = mapOf(ig to 10 * min, "com.old.app" to 10 * min)))
        val data = compute(s, Period.DAY)
        assertEquals(10 * min, data.main.valueMs)
        assertEquals(2, data.main.bars.size)
    }

    // --- Mois ---

    @Test fun month_has_thirty_thin_bars_ending_today() {
        var s = StatsData()
        for (i in 0 until 40) s = StatsData(s.days + (today - i to d(igMin = (i % 10).toLong() + 1)))
        val bars = compute(s, Period.MONTH).main.bars
        assertEquals(30, bars.size)
        assertTrue(bars.last().current)
        assertEquals(1, bars.count { it.current })
        assertTrue(bars.all { it.hasData })
        assertEquals("", bars.last().label)
        // Un repère toutes les semaines en remontant depuis aujourd'hui.
        assertEquals(listOf(1, 8, 15, 22), bars.withIndex().filter { it.value.label.isNotEmpty() }.map { it.index })
    }

    @Test fun month_marks_days_before_the_first_statistic_as_empty() {
        val s = stats(today - 10 to d(igMin = 5), today to d(igMin = 5))
        val bars = compute(s, Period.MONTH).main.bars
        assertEquals(19, bars.count { !it.hasData })
        assertTrue(bars.drop(19).all { it.hasData })
        // Moyenne sur 11 jours de données, pas 30.
        assertEquals(10 * min / 11, compute(s, Period.MONTH).main.valueMs)
    }

    // --- Écran total ---

    @Test fun screen_card_color_and_badge_follow_the_indicative_limit() {
        val s = stats(today to d(screenMin = 134))
        val day = compute(s, Period.DAY).screen
        assertEquals(134 * min, day.valueMs)
        assertEquals(UsageLevel.YELLOW, day.level) // 134 / 150 = 89 %
        assertEquals("Proche de 2 h 30", day.badge)
        assertFalse(day.perDay)
        assertEquals(UsageLevel.GREEN, compute(stats(today to d(screenMin = 60)), Period.DAY).screen.level)
        assertEquals("Sous 2 h 30", compute(stats(today to d(screenMin = 60)), Period.DAY).screen.badge)
        val red = compute(stats(today to d(screenMin = 151)), Period.DAY).screen
        assertEquals(UsageLevel.RED, red.level)
        assertEquals("Au-dessus de 2 h 30", red.badge)
    }

    @Test fun screen_card_is_a_daily_average_in_week_and_month() {
        val s = stats(monday to d(screenMin = 100), monday + 1 to d(screenMin = 200), monday + 2 to d(screenMin = 60), monday + 3 to d(screenMin = 40))
        val c = compute(s, Period.WEEK).screen
        assertTrue(c.perDay)
        assertEquals(100 * min, c.valueMs)
    }

    @Test fun screen_average_starts_at_the_first_day_with_screen_data() {
        // Avant l'existence du suivi, les jours n'ont pas de temps d'écran : ils ne tirent pas la moyenne vers le bas.
        val s = stats(monday to d(igMin = 5), monday + 1 to d(igMin = 5), monday + 2 to d(screenMin = 120), monday + 3 to d(screenMin = 180))
        assertEquals(150 * min, compute(s, Period.WEEK).screen.valueMs)
    }

    // --- Pompes ---

    @Test fun pushups_week_compares_the_same_elapsed_days_of_the_previous_week() {
        val s = stats(
            monday - 7 to d(push = 10), monday - 6 to d(push = 10), monday - 5 to d(push = 10), monday - 4 to d(push = 10),
            monday - 3 to d(push = 500), // vendredi précédent : hors comparaison (pas encore écoulé cette semaine)
            monday to d(push = 20), monday + 1 to d(push = 20), monday + 2 to d(push = 20), monday + 3 to d(push = 20),
        )
        val p = compute(s, Period.WEEK).pushUps
        assertEquals(80, p.total)
        assertEquals(40, p.delta)
        assertEquals("+40 vs sem. passée", p.deltaLabel)
    }

    @Test fun pushups_badge_variants_and_missing_previous_period() {
        val worse = stats(monday - 5 to d(push = 100), monday to d(push = 30), today to d(push = 0))
        assertEquals("−70 vs sem. passée", compute(worse, Period.WEEK).pushUps.deltaLabel)
        val same = stats(monday - 7 to d(push = 10), monday to d(push = 10))
        assertEquals("= sem. passée", compute(same, Period.WEEK).pushUps.deltaLabel)
        // Première semaine de statistiques : pas de période précédente, pas de badge.
        val first = stats(monday + 1 to d(push = 10))
        assertNull(compute(first, Period.WEEK).pushUps.deltaLabel)
        assertEquals("+5 vs hier", compute(stats(today - 1 to d(push = 5), today to d(push = 10)), Period.DAY).pushUps.deltaLabel)
        assertEquals("+5 vs mois préc.", compute(stats(today - 40 to d(push = 5), today to d(push = 10)), Period.MONTH).pushUps.deltaLabel)
    }

    // --- Cartes par appli ---

    @Test fun app_cards_show_average_per_day_with_a_mini_chart_in_week() {
        val s = stats(monday to d(igMin = 10, liteMin = 2), monday + 1 to d(igMin = 20))
        // Jours de données : lundi à jeudi (4) -> moyenne Instagram (10 + 20 + 0 + 0) / 4.
        val cards = compute(s, Period.WEEK).apps
        assertEquals(2, cards.size)
        val igCard = cards.first { it.pkg == ig }
        assertEquals(30 * min / 4, igCard.valueMs)
        assertEquals(15 * min, igCard.limitMs)
        assertEquals(7, igCard.bars.size)
        assertEquals(listOf(10 * min, 20 * min), igCard.bars.take(2).map { it.valueMs })
        assertEquals(UsageLevel.GREEN, igCard.bars[0].level)
        assertEquals(UsageLevel.RED, igCard.bars[1].level)
        assertEquals(ig, cards.first().pkg) // la plus utilisée d'abord
    }

    // --- Phrase-résumé ---

    private fun summaryStats(curScreen: Long, prevScreen: Long = 100, todayScreen: Long = 300): StatsData {
        var s = StatsData()
        for (i in 1..7) s = StatsData(s.days + (monday - i to d(igMin = 10, screenMin = prevScreen)))
        for (i in 0..2) s = StatsData(s.days + (monday + i to d(igMin = 10, screenMin = curScreen)))
        return StatsData(s.days + (today to d(igMin = 10, screenMin = todayScreen)))
    }

    @Test fun summary_reports_the_screen_time_drop_without_counting_the_unfinished_day() {
        val s = compute(summaryStats(curScreen = 82), Period.WEEK).summary
        assertEquals("Ton temps d'écran baisse de 18 % cette semaine", s.title)
        assertEquals("4 jours sur 4 sous ta limite.", s.subtitle) // une appli à 10 min sous 30 min chaque jour
    }

    @Test fun summary_rise_and_stable() {
        assertEquals("Ton temps d'écran augmente de 30 % cette semaine", compute(summaryStats(curScreen = 130), Period.WEEK).summary.title)
        assertEquals("Ton temps d'écran est stable cette semaine", compute(summaryStats(curScreen = 103), Period.WEEK).summary.title)
        var month = StatsData()
        for (i in 30..59) month = StatsData(month.days + (today - i to d(igMin = 10, screenMin = 100)))
        for (i in 1..29) month = StatsData(month.days + (today - i to d(igMin = 10, screenMin = 82)))
        month = StatsData(month.days + (today to d(igMin = 10, screenMin = 300)))
        assertEquals("Ton temps d'écran baisse de 18 % ce mois-ci", compute(month, Period.MONTH).summary.title)
    }

    @Test fun summary_counts_days_under_the_limit_when_no_previous_period() {
        val s = stats(monday to d(igMin = 10), monday + 1 to d(igMin = 20, liteMin = 20), monday + 2 to d(igMin = 5), monday + 3 to d(igMin = 5))
        val sum = compute(s, Period.WEEK).summary
        assertEquals("3 jours sur 4 sous ta limite", sum.title)
        assertEquals("L'évolution apparaîtra avec la période précédente.", sum.subtitle)
    }

    @Test fun summary_for_the_day_view_and_edge_cases() {
        val under = compute(stats(today to d(igMin = 10, screenMin = 134)), Period.DAY).summary
        assertEquals("Tu es sous ta limite aujourd'hui", under.title)
        assertEquals("Écran total : 2 h 14.", under.subtitle)
        assertEquals("Tu as dépassé ta limite aujourd'hui", compute(stats(today to d(igMin = 40)), Period.DAY).summary.title)
        assertEquals("Pas encore de données", compute(StatsData(), Period.WEEK).summary.title)
        assertEquals("Aucune appli surveillée", compute(stats(today to d(screenMin = 10)), Period.WEEK, th = emptyMap()).summary.title)
    }

    // --- Divers ---

    @Test fun week_start_falls_back_to_today_monday_when_inconsistent() {
        assertEquals(monday, ProgressLogic.weekStartFor(monday, today))
        assertEquals(monday, ProgressLogic.weekStartFor(monday - 14, today)) // semaine périmée
        assertEquals(monday, ProgressLogic.weekStartFor(Long.MIN_VALUE, today))
        assertEquals(monday, ProgressLogic.weekStartFor(monday + 7, today)) // horloge reculée
    }

    @Test fun exact_and_date_labels() {
        assertEquals("1 h 12 min 30 s", ProgressLogic.exactLabel(72 * min + 30_000))
        assertEquals("1 h", ProgressLogic.exactLabel(60 * min))
        assertEquals("1 h 0 min 5 s", ProgressLogic.exactLabel(60 * min + 5_000))
        assertEquals("36 min 5 s", ProgressLogic.exactLabel(36 * min + 5_000))
        assertEquals("45 s", ProgressLogic.exactLabel(45_000))
        assertEquals("0 s", ProgressLogic.exactLabel(0))
        assertEquals("jeu. 1 janv.", ProgressLogic.dateLabel(0)) // 1er janvier 1970
    }
}
