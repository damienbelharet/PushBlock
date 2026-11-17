package com.pushblock.app.progress

import com.pushblock.app.home.HomeLogic
import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.FrozenDay
import com.pushblock.app.stats.StatsData
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mouvement phase 4b, défauts de CONTENU de Progrès : limite atteinte / dépassée, axes ronds, heures de la vue J, singulier « pompe », grand chiffre. */
class ProgressContent4bTest {
    private val today = LocalDate.of(2026, 10, 30).toEpochDay()
    private val min = 60_000L
    private val h = 3_600_000L
    private val nb = ' '
    private val thin = ' '
    private val pkg = "com.instagram.android"

    // ——— 1 et 2 : limite atteinte, limite dépassée ———

    @Test fun exactLimitIsReachedNotExceededByZeroMinutes() {
        assertEquals("Limite atteinte", DurationText.overLimit(0L))
        assertEquals("moins d'une minute de plus : « 0 min » n'a pas de sens", "Limite atteinte", DurationText.overLimit(30_000L))
        assertEquals("Limite dépassée de 1${nb}min", DurationText.overLimit(min))
        assertEquals("Limite dépassée de 30${nb}min", DurationText.overLimit(30 * min))
        assertEquals("Limite dépassée de 1${nb}h${nb}30${nb}min", DurationText.overLimit(90 * min))
    }

    @Test fun detailPhrasesUseTheHubFormulaAtTheLimitAndAboveIt() {
        val screen = ScreenTotalSource(StatsData(emptyMap()), today, 3 * h)
        assertEquals("Limite atteinte.", screen.dayPhrase(3 * h, 3 * h, false, true, true))
        assertEquals("Limite dépassée de 30${nb}min.", screen.dayPhrase(3 * h + 30 * min, 3 * h, false, true, true))
        assertEquals("sous la limite : inchangé", "Tu es resté sous ta limite, avec 30${nb}min de marge.", screen.dayPhrase(150 * min, 3 * h, false, true, true))
        val app = AppSource(StatsData(emptyMap()), pkg, "Instagram", today, h)
        assertEquals("Limite atteinte.", app.dayPhrase(h, h, true, true, true))
        assertEquals("Limite dépassée de 30${nb}min.", app.dayPhrase(h + 30 * min, h, true, true, true))
    }

    @Test fun overrunThresholdIsStrict() {
        // `met` (sous la limite) est strict : à la limite exacte le jour n'est PAS sous la limite, et il n'est pas non plus « dépassé ».
        val s = ScreenTotalSource(StatsData(emptyMap()), today, h)
        assertFalse(s.met(h, h))
        assertTrue(s.met(h - 1, h))
        assertEquals("Limite atteinte", DurationText.overLimit(h - h))
    }

    // ——— 3 : axe Y à pas ronds ———

    private val roundDurationSteps = listOf(5, 10, 15, 20, 30).map { it * 1_000L } +
        listOf(1, 2, 5, 10, 15, 20, 30).map { it * min } + listOf(60, 90, 120, 180, 240, 360, 480, 720, 1440).map { it * min }

    @Test fun durationAxisHasThreeEqualRoundStepsCoveringTheData() {
        for (data in listOf(1L, 999L, 12_000L, 47 * min, 56 * min, 60 * min, 61 * min, 118 * min, 3 * h, 3 * h + 1, 5 * h, 7 * h, 16 * h, 23 * h)) {
            val max = DurationText.axisMax(data)
            val step = max / 3
            assertEquals("3 intervalles égaux pour $data", 0L, max % 3)
            assertTrue("pas rond ($step ms) pour $data", step in roundDurationSteps)
            assertTrue("l'axe couvre la donnée $data", max >= data)
            // Le plus petit pas rond qui couvre : le pas précédent ne couvrirait plus.
            val smaller = roundDurationSteps.filter { it < step }.maxOrNull()
            if (smaller != null) assertTrue("pas minimal pour $data", 3 * smaller < data)
        }
    }

    @Test fun dayViewAxisIsZeroTwentyFortySixtyMinutes() {
        val hours = mapOf(9 to 56 * min, 14 to 30 * min)
        val d = DayStats(screenPerApp = mapOf(pkg to 86 * min), screenHours = hours, frozen = FrozenDay(3 * h, emptyMap(), 150, true))
        val m = ProgressModel.build(ScreenTotalSource(StatsData(mapOf(today - 1 to d)), today, 3 * h), Span.DAY, 1, today)
        assertEquals(listOf("60${thin}min", "40${thin}min", "20${thin}min", "0${thin}min"), m.axisLabels.map { it.text })
    }

    @Test fun hourStepsBelowAndAboveTwoHoursUseExactLabels() {
        // 1 h 30 de pas : « 1 h 30 » (et non « 1 h » tronqué).
        assertEquals("1${thin}h${thin}30", DurationText.axisLabel(90 * min, 270 * min))
        assertEquals("3${thin}h", DurationText.axisLabel(3 * h, 9 * h))
        assertEquals("0${thin}h", DurationText.axisLabel(0L, 9 * h))
    }

    private val roundCountSteps = setOf(1L, 2L, 3L, 4L, 5L) + (1..8).flatMap { k ->
        val p = Math.pow(10.0, k.toDouble()).toLong()
        listOf(p, 2 * p, 5 * p / 2, 3 * p, 4 * p, 5 * p)
    }

    @Test fun countAxisHasThreeEqualRoundSteps() {
        for (data in listOf(1L, 2L, 7L, 13L, 37L, 99L, 100L, 137L, 150L, 151L, 160L, 299L, 301L, 1234L, 9999L)) {
            val max = NiceAxis.countMax(data)
            val step = max / 3
            assertEquals(0L, max % 3)
            assertTrue("pas rond ($step) pour $data", step in roundCountSteps)
            assertTrue(max >= data)
            val smaller = roundCountSteps.filter { it < step }.maxOrNull()
            if (smaller != null) assertTrue("pas minimal pour $data", 3 * smaller < data)
        }
        assertEquals(150L, NiceAxis.countMax(137L)) // 0 / 50 / 100 / 150 (et non 0 / 46 / 91 / 137)
    }

    @Test fun everySpanOfEveryMetricHasRoundGraduations() {
        val days = (today - 420..today).associateWith { d ->
            val ms = (47 + (d % 9) * 13) * min
            DayStats(
                pushUps = (60 + (d % 7) * 17).toInt(), screenPerApp = mapOf(pkg to ms), perApp = mapOf(pkg to ms / 3),
                screenHours = (0..23).associateWith { ms / 24 }, appHours = mapOf(pkg to (0..23).associateWith { ms / 72 }),
                frozen = if (d < today) FrozenDay(3 * h, mapOf(pkg to h), 150, d % 4L != 0L) else null,
            )
        }
        val stats = StatsData(days)
        val sources = listOf(
            ScreenTotalSource(stats, today, 3 * h), AppSource(stats, pkg, "Instagram", today, h), PushUpsSource(stats, today, 150, java.time.ZoneId.systemDefault()),
            StreakSource(stats, today, mapOf(pkg to h), false, 3, 9),
        )
        for (src in sources) for (span in Span.entries) for (offset in 0..2) {
            val m = ProgressModel.build(src, span, offset, today)
            if (m.axisLabels.isEmpty() || m.binary) continue
            val values = (0..3).map { k -> m.axisMax * k / 3 }
            val step = m.axisMax / 3
            assertEquals("${src::class.simpleName} $span : 3 intervalles égaux", 0L, m.axisMax % 3)
            val ok = if (src.kind == MetricKind.DURATION) step in roundDurationSteps || step % h == 0L else step in roundCountSteps
            assertTrue("${src::class.simpleName} $span +$offset : pas $step ms/unités non rond ($values)", ok)
            val plain = m.axisLabels.filter { !it.goal }.map { it.fraction }.toSet()
            assertTrue("graduations aux tiers exacts : $plain", plain.all { f -> listOf(0f, 1f / 3, 2f / 3, 1f).any { kotlin.math.abs(it - f) < 1e-6f } })
        }
    }

    // ——— 4 : libellés d'heures de la vue J ———

    @Test fun dayViewHourLabelsAreZeroSixTwelveEighteen() {
        val d = DayStats(screenPerApp = mapOf(pkg to h), screenHours = mapOf(9 to h))
        val m = ProgressModel.build(ScreenTotalSource(StatsData(mapOf(today to d)), today, 3 * h), Span.DAY, 0, today)
        assertEquals(listOf("0", "6", "12", "18"), m.xLabels.map { it.text })
        assertEquals(listOf(0, 6, 12, 18), m.xLabels.map { it.index })
    }

    // ——— 5 : « 0 pompe » ———

    @Test fun zeroAndOnePushUpAreSingular() {
        assertEquals("0 pompe", HubValue.of(pushUps(), 0L, true, 0).text().replace(nb, ' '))
        assertEquals("1 pompe", HubValue.of(pushUps(), 1L, true, 0).text().replace(nb, ' '))
        assertEquals("2 pompes", HubValue.of(pushUps(), 2L, true, 0).text().replace(nb, ' '))
        assertEquals("1 234 pompes", HubValue.of(pushUps(), 1234L, true, 0).text().replace(nb, ' '))
        // Le défilement 0 → 37 passe par « 0 pompe », « 1 pompe », « 2 pompes » à chaque image.
        val v = HubValue.of(pushUps(), 37L, true, 0)
        assertEquals("0${nb}pompe", v.text(0).replace(' ', nb)); assertEquals("1${nb}pompe", v.text(1).replace(' ', nb)); assertEquals("2${nb}pompes", v.text(2).replace(' ', nb))
    }

    private fun pushUps(vararg d: Pair<Long, DayStats>) = PushUpsSource(StatsData(mapOf(*d)), today, 150, java.time.ZoneId.systemDefault())

    @Test fun detailListsAndSentencesUseTheSingularForZeroAndOne() {
        val src = pushUps(today - 1 to DayStats(pushUps = 1, frozen = FrozenDay(h, emptyMap(), 150, true)), today to DayStats(pushUps = 0))
        assertEquals("pompe", src.rowUnit(0L)); assertEquals("pompe", src.rowUnit(1L)); assertEquals("pompes", src.rowUnit(2L))
        val week = ProgressModel.build(src, Span.WEEK, 0, today)
        val rowTexts = week.rows.filter { it.hasData }.map { r -> r.parts.joinToString("") { it.text } }
        assertEquals("0 pompe", rowTexts.first().replace(nb, ' ')) // aujourd'hui
        assertEquals("1 pompe", rowTexts[1].replace(nb, ' ')) // hier
        assertEquals(" pompe par jour (moy.)", ProgressModel.build(pushUps(today to DayStats(pushUps = 1)), Span.WEEK, 0, today).unitText)
        assertEquals(" pompes par jour (moy.)", ProgressModel.build(pushUps(today to DayStats(pushUps = 50)), Span.WEEK, 0, today).unitText)
        assertEquals("Pour l'instant, 0 pompe au total.", src.periodPhrase(Span.WEEK, 0, 0, 0L, 0L, 1).replace(nb, ' '))
        assertEquals("Pour l'instant, 1 pompe au total.", src.periodPhrase(Span.WEEK, 0, 0, 1L, 1L, 1).replace(nb, ' '))
        assertTrue(src.periodPhrase(Span.WEEK, 1, 2, 270L, 135L, 2).replace(nb, ' ').endsWith("pour un total de 270 pompes."))
    }

    // ——— Grand chiffre qui glisse : le texte du nombre final est celui du modèle ———

    @Test fun theBigNumberFormatAtTheFinalNumberIsTheModelsBigParts() {
        val days = (today - 40..today).associateWith { d ->
            DayStats(
                pushUps = (10 + (d % 5) * 20).toInt(), screenPerApp = mapOf(pkg to (30 + (d % 7) * 20) * min), perApp = mapOf(pkg to (10 + (d % 3) * 15) * min),
                screenHours = mapOf(9 to 30 * min, 15 to 20 * min), frozen = if (d < today) FrozenDay(3 * h, mapOf(pkg to h), 150, d % 3L != 0L) else null,
            )
        }
        val stats = StatsData(days)
        val sources = listOf(
            ScreenTotalSource(stats, today, 3 * h), AppSource(stats, pkg, "Instagram", today, h), PushUpsSource(stats, today, 150, java.time.ZoneId.systemDefault()),
            StreakSource(stats, today, mapOf(pkg to h), false, 3, 9),
        )
        for (src in sources) for (span in Span.entries) {
            val m = ProgressModel.build(src, span, 0, today)
            if (!m.hasData) continue
            assertEquals("${src::class.simpleName} $span", m.bigParts, m.bigPartsAt(m.bigNumber))
        }
        // Une durée glisse à la minute : « 58 min » → « 1 h » → « 1 h 01 min ».
        val s = ScreenTotalSource(stats, today, 3 * h)
        val m = ProgressModel.build(s, Span.DAY, 0, today)
        assertEquals(HomeLogic.durationLabel(59 * min), m.bigPartsAt(59 * min).joinToString("") { it.text })
        assertEquals(HomeLogic.durationLabel(60 * min), m.bigPartsAt(60 * min).joinToString("") { it.text })
        assertEquals(HomeLogic.durationLabel(61 * min), m.bigPartsAt(61 * min).joinToString("") { it.text })
    }
}
