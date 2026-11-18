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

/**
 * Règles de validation (sceau, barre foncée, « sous la limite X jours », série), une par métrique, avec les cas limites :
 * pile à la limite, 1 min au-dessus, jour sans donnée, changement de limite en cours de semaine, aujourd'hui.
 * Un jour de durée est validé si temps **<** limite figée du jour (à la limite, l'appli est bloquée : non validé).
 */
class ProgressValidationTest {
    private val today = LocalDate.of(2026, 10, 30).toEpochDay() // vendredi
    private val min = 60_000L
    private val h = 60 * min
    private val ig = "com.instagram.android"
    private fun d(ago: Int) = today - ago

    private fun screenDay(ms: Long, limit: Long?) = DayStats(
        screenPerApp = mapOf(ig to ms), perApp = mapOf(ig to ms),
        frozen = limit?.let { FrozenDay(it, mapOf(ig to it), 150, true) },
    )

    private fun screen(vararg days: Pair<Long, DayStats>, current: Long = 2 * h) = ScreenTotalSource(StatsData(mapOf(*days)), today, current)
    private fun app(vararg days: Pair<Long, DayStats>, current: Long = 2 * h) = AppSource(StatsData(mapOf(*days)), ig, "Instagram", today, current)
    private fun week(src: DaySource) = ProgressModel.build(src, Span.WEEK, 0, today)

    // ---- Écran total et applis : jour clos validé si temps < limite figée
    @Test fun duration_day_pile_a_la_limite_is_not_validated() {
        for (mk in listOf<(Long) -> DaySource>({ ms -> screen(d(1) to screenDay(ms, 2 * h)) }, { ms -> app(d(1) to screenDay(ms, 2 * h)) })) {
            assertTrue(week(mk(2 * h - min)).bars[5].reached) // 1 min sous la limite : validé
            assertFalse(week(mk(2 * h)).bars[5].reached) // pile à la limite : non validé (l'appli est bloquée à la limite)
            assertFalse(week(mk(2 * h + min)).bars[5].reached) // 1 min au-dessus : non validé
        }
    }

    @Test fun duration_today_is_never_validated() {
        val m = week(screen(d(1) to screenDay(h, 2 * h), today to screenDay(0, null)))
        assertFalse(m.bars[6].reached) // 0 min aujourd'hui : jamais validé
        assertEquals("Aujourd'hui", m.rows.first().label)
        assertFalse(m.rows.first().reached)
        assertNull(m.rows.first().subtitle)
    }

    @Test fun day_without_data_is_neither_drawn_nor_validated() {
        val m = week(screen(d(2) to screenDay(h, 2 * h)))
        assertFalse(m.bars[3].present) // d(3) : avant le 1er jour avec données (d(2)) : ni barre ni validation
        assertFalse(m.bars[3].reached)
        assertTrue(m.bars[4].present)
    }

    @Test fun limit_changed_mid_week_each_day_uses_its_own_frozen_limit() {
        // 90 min chaque jour ; limite figée 2 h du 26 au 28 (validés), 1 h le 29 (non validé) ; limite actuelle (aujourd'hui) 2 h
        val days = arrayOf(d(4) to screenDay(90 * min, 2 * h), d(3) to screenDay(90 * min, 2 * h), d(2) to screenDay(90 * min, 2 * h), d(1) to screenDay(90 * min, h), today to screenDay(90 * min, null))
        val m = week(screen(*days))
        assertEquals(listOf(false, false, true, true, true, false, false), m.bars.map { it.reached })
        // le graphique, les rangées, la seconde ligne et la phrase comptent les mêmes jours
        assertEquals(m.bars.count { it.reached }, 3)
        assertEquals("Tu es resté sous ta limite 3 jours sur 4, pour un total de 7 h 30 min.", m.coaching)
        assertEquals(listOf(false, false, false, true, true, true, false).reversed().drop(0).size, m.rows.size)
        // la ligne d'objectif affiche la limite actuelle
        assertEquals(2 * h, m.goal)
    }

    @Test fun app_validation_uses_the_app_limit_not_the_screen_limit() {
        val day = DayStats(screenPerApp = mapOf(ig to 3 * h), perApp = mapOf(ig to 40 * min), frozen = FrozenDay(2 * h, mapOf(ig to 30 * min), 150, false))
        assertTrue(week(screen(d(1) to day)).bars[5].reached == false) // 3 h > limite d'écran 2 h
        assertFalse(week(app(d(1) to day)).bars[5].reached) // 40 min > limite figée de l'appli 30 min
        val ok = day.copy(perApp = mapOf(ig to 29 * min))
        assertTrue(week(app(d(1) to ok)).bars[5].reached)
    }

    // ---- Pompes : validé dès que pompes ≥ objectif, aujourd'hui compris
    @Test fun pushups_are_validated_at_the_goal_including_today() {
        fun day(n: Int, goal: Int? = null) = DayStats(pushUps = n, frozen = goal?.let { FrozenDay(h, emptyMap(), it, true) })
        val src = PushUpsSource(StatsData(mapOf(d(2) to day(149, 150), d(1) to day(150, 150), today to day(150))), today, 150, java.time.ZoneId.systemDefault())
        val m = week(src)
        assertFalse(m.bars[4].reached) // 149 < 150
        assertTrue(m.bars[5].reached) // pile à l'objectif : validé (≥)
        assertTrue(m.bars[6].reached) // aujourd'hui, dès que c'est fait
        assertFalse(week(PushUpsSource(StatsData(mapOf(today to day(149))), today, 150, java.time.ZoneId.systemDefault())).bars[6].reached)
        // objectif figé : le 25 la limite était 100 → 120 pompes validées même si l'objectif actuel est 150
        assertTrue(week(PushUpsSource(StatsData(mapOf(d(1) to day(120, 100), today to day(0))), today, 150, java.time.ZoneId.systemDefault())).bars[5].reached)
    }

    // ---- Série : jour validé figé à la clôture
    @Test fun streak_uses_the_frozen_validation_for_closed_days_and_the_current_rule_for_today() {
        val ok = FrozenDay(h, emptyMap(), 150, true)
        val ko = FrozenDay(h, emptyMap(), 150, false)
        // un jour clos « non validé » le reste même si, avec les limites actuelles, il serait validé (aucun usage)
        val stats = StatsData(mapOf(d(2) to DayStats(frozen = ko), d(1) to DayStats(frozen = ok), today to DayStats()))
        val src = StreakSource(stats, today, mapOf(ig to h), blockedNow = false, current = 2, record = 2)
        assertEquals(0L, src.value(d(2)))
        assertEquals(1L, src.value(d(1)))
        assertEquals(1L, src.value(today)) // aujourd'hui : règle actuelle, rien ne bloque
        assertEquals(0L, StreakSource(stats, today, mapOf(ig to h), blockedNow = true, current = 0, record = 2).value(today))
        // aujourd'hui avec l'appli à sa limite (pas encore bloquée) : non validé par la règle actuelle
        val atLimit = StatsData(mapOf(today to DayStats(perApp = mapOf(ig to h))))
        assertEquals(0L, StreakSource(atLimit, today, mapOf(ig to h), false, 0, 0).value(today))
        // jour sans enregistrement après le premier jour de stats : phase 4b (§16.3, Q35), SAUTÉ (« Pas de données »), plus validé
        // (avant : 1)
        assertEquals(0L, StreakSource(StatsData(mapOf(d(3) to DayStats(frozen = ok), today to DayStats())), today, emptyMap(), false, 4, 4).value(d(1)))
    }

    // ---- Agrégats : moyenne par jour des jours comptés comparée à la limite
    @Test fun week_row_is_sealed_when_the_average_is_under_the_limit() {
        // semaine du lundi 19 au dimanche 25 : 7 jours à 2 h = pile à la limite → non scellée ; la limite actuelle n'intervient pas
        fun weekDays(ms: Long) = (19..25).map { LocalDate.of(2026, 10, it).toEpochDay() to screenDay(ms, 2 * h) }.toTypedArray()
        val rowOf = { ms: Long -> ProgressModel.build(screen(*weekDays(ms), today to screenDay(0, null)), Span.MONTH, 0, today).rows.first { it.label == "19–25 oct." } }
        assertTrue(rowOf(2 * h - min).reached)
        assertFalse(rowOf(2 * h).reached) // moyenne pile à la limite : non scellée
        assertFalse(rowOf(2 * h + min).reached)
        assertEquals("Sous la limite 7 jours", rowOf(2 * h - min).subtitle)
        assertEquals("Sous la limite 0 jour", rowOf(2 * h).subtitle)
    }

    @Test fun average_includes_today_and_current_week_is_sealed_like_health() {
        // lun 26 → jeu 29 : 1 h (clos) ; aujourd'hui (vendredi) 5 h : moyenne (4 × 1 h + 5 h) / 5 = 1 h 48 < 2 h
        val days = (0..3).map { LocalDate.of(2026, 10, 26).toEpochDay() + it to screenDay(h, 2 * h) }.toTypedArray()
        val m = ProgressModel.build(screen(*days, today to screenDay(5 * h, null)), Span.MONTH, 0, today)
        val current = m.rows.first()
        assertEquals("Cette semaine", current.label)
        assertTrue(current.reached) // période en cours scellée, comme « This month » de energy_a
        assertEquals(listOf("1", " h ", "48", " min"), current.parts.map { it.text })
        assertEquals("Sous la limite 4 jours", current.subtitle) // les jours pris individuellement : aujourd'hui jamais validé
        assertEquals(listOf("1", " h ", "48", " min"), ProgressModel.build(screen(*days, today to screenDay(5 * h, null)), Span.WEEK, 0, today).bigParts.map { it.text })
        // aujourd'hui fait basculer l'agrégat : (4 × 1 h + 8 h) / 5 = 2 h 24 ≥ 2 h → période non scellée, bien que 4 jours clos soient validés
        val over = ProgressModel.build(screen(*days, today to screenDay(8 * h, null)), Span.MONTH, 0, today).rows.first()
        assertFalse(over.reached)
        assertEquals("Sous la limite 4 jours", over.subtitle)
        assertFalse(ProgressModel.build(screen(*days, today to screenDay(8 * h, null)), Span.WEEK, 0, today).bars[6].reached) // et aujourd'hui seul n'est jamais validé
    }

    @Test fun quarter_and_year_bars_follow_the_same_average_rule() {
        val closed = (1..28).map { LocalDate.of(2026, 9, it).toEpochDay() to screenDay(90 * min, 2 * h) } // septembre : 1 h 30 chaque jour
        val src = screen(*closed.toTypedArray(), today to screenDay(0, null))
        val y = ProgressModel.build(src, Span.YEAR, 0, today)
        assertTrue(y.bars[10].reached) // septembre (index 10 : nov. 2025 → oct. 2026)
        // septembre = 28 jours à 1 h 30 + 2 jours sans enregistrement (0 min) : moyenne 1 h 24 < 2 h
        assertEquals(84 * min, y.bars[10].value)
        // octobre : les jours sans enregistrement depuis le 1er jour de stats comptent 0 min : moyenne 0 < limite, scellé (jours clos seulement)
        assertTrue(y.bars[11].reached)
        // moyenne pile à la limite sur un mois entier : non scellé
        val over = screen(*(1..30).map { LocalDate.of(2026, 9, it).toEpochDay() to screenDay(2 * h, 2 * h) }.toTypedArray(), today to screenDay(0, null))
        assertFalse(ProgressModel.build(over, Span.YEAR, 0, today).bars[10].reached)
    }

    @Test fun pushups_average_includes_today_and_is_compared_with_greater_or_equal() {
        val goal = FrozenDay(h, emptyMap(), 100, true)
        val days = (0..3).map { LocalDate.of(2026, 10, 26).toEpochDay() + it to DayStats(pushUps = 100, frozen = goal) }.toTypedArray()
        val src = PushUpsSource(StatsData(mapOf(*days, today to DayStats(pushUps = 100))), today, 100, java.time.ZoneId.systemDefault())
        val row = ProgressModel.build(src, Span.MONTH, 0, today).rows.first()
        assertTrue(row.reached) // moyenne 100 ≥ 100 : scellée
        assertEquals("Objectif atteint 5 jours", row.subtitle) // aujourd'hui compris
    }

    // ---- Cohérence graphique / liste / phrase / hub : un seul calcul
    @Test fun bars_rows_subtitle_and_phrase_agree() {
        val days = (1..6).map { d(it) to screenDay((60 + 25 * it) * min, 2 * h) }.toTypedArray() // 85, 110, 135... min : 1er sous 2 h, etc.
        val m = week(screen(*days, today to screenDay(h, null)))
        val reachedBars = m.bars.count { it.reached }
        assertEquals(reachedBars, m.rows.count { it.reached })
        val closed = m.bars.count { it.present } - 1
        assertTrue(m.coaching.contains("$reachedBars jour") || (reachedBars == 0 && m.coaching.contains("aucun jour")))
        assertTrue(m.coaching.contains("sur $closed"))
    }

    // ---- Les données factices passent par le même code de clôture que les vraies
    @Test fun fake_days_are_frozen_with_the_current_limits_and_the_real_validation_rule() {
        val limits = FakeLimits(3 * h, mapOf(ig to 2 * h, "com.instagram.lite" to 15 * min), 150)
        val stats = ProgressDebug.fake(today, limits)
        for ((day, s) in stats.days) {
            if (day == today) { assertNull(s.frozen); continue }
            val f = s.frozen!!
            assertEquals(FrozenDay(3 * h, limits.appLimitsMs, 150, HomeLogic.dayValid(s.copy(frozen = null), limits.appLimitsMs)), f)
        }
        // la validation d'Instagram dans le détail = temps < limite (même limite figée pour tous les jours)
        val m = ProgressModel.build(AppSource(stats, ig, "Instagram", today, 2 * h), Span.WEEK, 0, today)
        m.bars.forEachIndexed { i, b -> if (b.present && i < 6) assertEquals(b.value < 2 * h, b.reached) }
    }
}
