package com.pushblock.app.progress

import com.pushblock.app.home.HomeLogic
import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.FrozenDay
import com.pushblock.app.stats.StatsData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ProgressModelTest {
    private val today = LocalDate.of(2026, 10, 30).toEpochDay() // vendredi
    private val h = 3_600_000L
    private val pkg = "com.instagram.android"
    private val limit = 3 * h

    private fun day(ms: Long, hours: Map<Int, Long> = emptyMap(), frozenLimit: Long? = null) = DayStats(
        screenPerApp = mapOf(pkg to ms), screenHours = hours,
        frozen = frozenLimit?.let { FrozenDay(it, emptyMap(), 150, true) },
    )

    private fun source(vararg d: Pair<Long, DayStats>, currentLimit: Long = limit) =
        ScreenTotalSource(StatsData(mapOf(*d)), today, currentLimit)

    @Test fun week_range_and_labels() {
        val r = ProgressModel.range(Span.WEEK, 0, today)
        assertEquals(today - 6..today, r)
        assertEquals("24–30 oct.", ProgressModel.periodLabel(Span.WEEK, 0, today))
        assertEquals("17–23 oct.", ProgressModel.periodLabel(Span.WEEK, 1, today))
        assertEquals("1–30 oct.", ProgressModel.periodLabel(Span.MONTH, 0, today)) // jusqu'à aujourd'hui (Health : « Oct 1–30 » le 30)
        assertEquals("1–30 sept.", ProgressModel.periodLabel(Span.MONTH, 1, today))
        assertEquals("août–nov.", ProgressModel.periodLabel(Span.QUARTER, 0, today))
        assertEquals("nov. 2025–oct. 2026", ProgressModel.periodLabel(Span.YEAR, 0, today))
        assertEquals("Aujourd'hui", ProgressModel.periodLabel(Span.DAY, 0, today))
        assertEquals("Hier", ProgressModel.periodLabel(Span.DAY, 1, today))
    }

    @Test fun no_data_gives_empty_chart() {
        val m = ProgressModel.build(source(), Span.WEEK, 0, today)
        assertFalse(m.hasData)
        assertTrue(m.bigParts.isEmpty())
        assertTrue(m.bars.none { it.present })
        assertFalse(m.canPrev)
    }

    @Test fun week_seals_only_closed_days_under_limit() {
        val s = source(
            today - 3 to day(2 * h, frozenLimit = limit), // clos, sous la limite : sceau
            today - 2 to day(4 * h, frozenLimit = limit), // clos, au-dessus
            today - 1 to day(1 * h, frozenLimit = 30 * 60_000L), // limite figée à 30 min : pas de sceau même si l'actuelle est 3 h
            today to day(1 * h),                          // aujourd'hui : jamais de sceau
        )
        val m = ProgressModel.build(s, Span.WEEK, 0, today)
        val reached = m.bars.map { it.reached }
        assertEquals(listOf(false, false, false, true, false, false, false), reached)
        assertEquals("Tu es resté sous ta limite 1 jour sur 3, pour un total de 8 h.", m.coaching)
        // moyenne comme Health (jour en cours compris) : (2 h + 4 h + 1 h + 1 h) / 4 = 2 h
        assertEquals(listOf("2", " h"), m.bigParts.map { it.text })
    }

    @Test fun day_view_uses_hours_and_gauge() {
        val s = source(today to day(75 * 60_000L, hours = mapOf(9 to 30 * 60_000L, 10 to 45 * 60_000L)))
        val m = ProgressModel.build(s, Span.DAY, 0, today)
        assertEquals(24, m.bars.size)
        assertEquals(45 * 60_000L, m.bars[10].value)
        assertEquals(listOf("1", " h ", "15", " min"), m.bigParts.map { it.text })
        assertEquals(" sur 3 h", m.unitText)
        assertEquals(0.4167f, m.gauge!!, 0.001f)
        assertEquals("Il te reste 1 h 45 min avant ta limite du jour.", m.coaching)
        assertFalse(m.hourlyMissing)
    }

    @Test fun day_without_hours_is_flagged() {
        val m = ProgressModel.build(source(today to day(10 * 60_000L)), Span.DAY, 0, today)
        assertTrue(m.hourlyMissing)
        assertTrue(m.bars.isEmpty())
        assertEquals(listOf("10", " min"), m.bigParts.map { it.text })
    }

    @Test fun duration_axis_rounds_max_up_to_the_hour_and_keeps_exact_thirds() {
        val s = source(today - 1 to day(100 * 60_000L, frozenLimit = limit), today to day(10 * 60_000L))
        val m = ProgressModel.build(s, Span.WEEK, 0, today)
        // max(100 min, objectif 3 h) = 3 h : graduations 2h, 1h, 0h ; « 3h » est l'objectif, collé au sommet (la graduation du haut est masquée)
        assertEquals(3 * h, m.axisMax)
        assertEquals(listOf("2 h", "1 h", "0 h"), m.axisLabels.filter { !it.goal }.map { it.text })
        assertEquals("3 h", m.axisLabels.first { it.goal }.text)
        assertEquals(1f, m.axisLabels.first { it.goal }.fraction, 0f)
    }

    @Test fun sleep_like_axis_truncates_to_the_hour() {
        // Health Sleep M : max 16 h → « 16h », « 10h », « 5h », « 0h »
        val m = ProgressModel.build(source(today - 1 to day(16 * h, frozenLimit = limit), today to day(h)), Span.WEEK, 0, today)
        assertEquals(18 * h, m.axisMax) // pas rond de 6 h (et non 5 h 20)
        assertEquals(listOf("18 h", "12 h", "6 h", "0 h"), m.axisLabels.filter { !it.goal }.map { it.text })
    }

    @Test fun axis_below_one_hour_is_in_minutes() {
        val m = ProgressModel.build(source(today to day(47 * 60_000L), currentLimit = 0L), Span.WEEK, 0, today)
        assertEquals(60 * 60_000L, m.axisMax) // pas rond de 20 min (et non 47 / 31 / 15)
        assertEquals(listOf("60 min", "40 min", "20 min", "0 min"), m.axisLabels.map { it.text })

    }

    @Test fun goal_label_hides_a_close_graduation() {
        // objectif 3 h, max 16 h : 0,1875 du bas, graduations à 0 et 1/3 (écarts 0,19 et 0,15) restent ; max 20 h : 1/3 (0,333) vs 0,15 → reste
        val near = ProgressModel.build(source(today - 1 to day(7 * h, frozenLimit = 2 * h), today to day(h), currentLimit = 2 * h), Span.WEEK, 0, today)
        // axe 7 h, objectif 2 h = 0,286 ; graduation 1/3 = 0,333 (écart 0,048 < 0,139) masquée
        assertEquals(listOf("9 h", "6 h", "0 h"), near.axisLabels.filter { !it.goal }.map { it.text })
    }

    @Test fun month_week_rows_have_a_second_line() {
        val s = source(today - 5 to day(h, frozenLimit = limit), today - 4 to day(5 * h, frozenLimit = limit), today to day(h))
        val m = ProgressModel.build(s, Span.MONTH, 0, today)
        assertEquals("Sous la limite 3 jours", m.rows.first().subtitle) // 27, 28, 29 sans enregistrement = 0 min ; le 26 (5 h) et aujourd'hui non comptés
    }

    @Test fun month_has_one_bar_per_elapsed_day() {
        val s = source(today - 1 to day(h, frozenLimit = limit), today to day(h))
        val m = ProgressModel.build(s, Span.MONTH, 0, today)
        assertEquals(30, m.bars.size) // 1er → 30 octobre (aujourd'hui)
        assertEquals(2, m.bars.count { it.present })
        assertEquals(listOf("1", "5", "10", "15", "20", "25", "30"), m.xLabels.map { it.text })
        assertEquals(30, ProgressModel.build(s, Span.MONTH, 1, today).bars.size) // septembre en entier
        assertEquals("Moy. par jour", m.listHeader)
        assertEquals("Cette semaine", m.rows.first().label)
    }

    @Test fun quarter_has_13_weekly_bars_and_month_labels() {
        val m = ProgressModel.build(source(today to day(h)), Span.QUARTER, 0, today)
        assertEquals(13, m.bars.size)
        assertEquals(13, m.rows.size)
        assertTrue(m.xLabels.map { it.text }.containsAll(listOf("septembre", "octobre")))
        assertEquals("Cette semaine", m.rows.first().label)
    }

    @Test fun year_has_12_months_with_initials() {
        val m = ProgressModel.build(source(today to day(h)), Span.YEAR, 0, today)
        assertEquals(12, m.bars.size)
        assertEquals("NDJFMAMJJASO", m.xLabels.joinToString("") { it.text })
        assertEquals("Ce mois-ci", m.rows.first().label)
    }

    @Test fun navigation_flags() {
        val s = source(today - 20 to day(h, frozenLimit = limit), today to day(h))
        assertTrue(ProgressModel.build(s, Span.WEEK, 0, today).canPrev)
        assertFalse(ProgressModel.build(s, Span.WEEK, 0, today).canNext)
        assertTrue(ProgressModel.build(s, Span.WEEK, 1, today).canNext)
        assertFalse(ProgressModel.build(s, Span.WEEK, 3, today).canPrev) // aucune donnée avant la semaine du 20e jour
    }

    @Test fun one_minute_of_use_gives_a_bar_and_a_short_axis_in_seconds() {
        val m = ProgressModel.build(source(today to day(60_000L, hours = mapOf(9 to 60_000L))), Span.DAY, 0, today)
        assertEquals(60_000L, m.bars[9].value)
        assertTrue(m.bars[9].present)
        assertEquals(listOf("60 s", "40 s", "20 s", "0"), m.axisLabels.map { it.text })
    }

    @Test fun durations_use_one_format_everywhere() {
        assertEquals("1 h 58 min", DurationText.plain(118 * 60_000L))
        assertEquals("26 min", DurationText.plain(26 * 60_000L))
        assertEquals("3 h", DurationText.plain(3 * h))
        assertEquals("0 min", DurationText.plain(0L))
        // Le même texte que l'Accueil, les parties (chiffres en grand / unités en petit) en sont un découpage exact, jamais d'espace ordinaire.
        for (m in 0..300) {
            val ms = m * 60_000L
            assertEquals(HomeLogic.durationLabel(ms), DurationText.parts(ms).joinToString("") { it.text })
            assertEquals(HomeLogic.durationLabel(ms), DurationText.plain(ms))
            assertFalse(DurationText.plain(ms).contains(' '))
        }
        // Étiquettes de graphique : espace fine insécable, « 2 h 30 » sans unité de minutes.
        assertEquals("2 h 30", DurationText.goal(150 * 60_000L))
        assertEquals("3 h", DurationText.goal(3 * h))
        assertEquals("45 min", DurationText.goal(45 * 60_000L))
        assertEquals(" sur 2 h 30 min", ProgressModel.build(source(today to day(h, hours = mapOf(9 to h)), currentLimit = 150 * 60_000L), Span.DAY, 0, today).unitText)
    }
}
