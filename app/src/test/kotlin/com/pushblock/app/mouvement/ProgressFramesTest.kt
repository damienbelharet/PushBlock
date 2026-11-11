package com.pushblock.app.mouvement

import com.pushblock.app.home.HomeLogic
import com.pushblock.app.progress.DurationText
import com.pushblock.app.progress.HubStyle
import com.pushblock.app.progress.HubValue
import com.pushblock.app.ui.theme.PbMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Règles et cadres PURS du mouvement de Progrès (docs/PLAN_mouvement.md §23) : décalage des barres, montée, sceau, valeur du hub. Aucune horloge : `t` est donné. */
class ProgressFramesTest {
    // ——— Décalage des barres : pas = min(Stagger, plafond / (n − 1)) ———

    @Test fun sevenBarsStartEveryThirtyMsAndTheLastOneAt180() {
        assertEquals((0..6).map { it * 30 }, (0..6).map { BarStagger.delay(it, 7) })
        assertEquals(180, BarStagger.delay(6, 7))
        assertEquals(180 + PbMotion.BarRise, BarStagger.endMs(7)) // 680 ms par carte
    }

    @Test fun thirtyBarsNeverExceedTheCapAndStayRegular() {
        val d = (0 until 30).map { BarStagger.delay(it, 30) }
        assertEquals(0, d.first())
        assertEquals(PbMotion.StaggerMax, d.last()) // le plafond est atteint par la dernière, jamais dépassé
        val steps = d.zipWithNext { a, b -> b - a }
        assertTrue(steps.toString(), steps.all { it == 10 || it == 11 }) // 300 / 29 = 10,3 : écart régulier (arrondi à la ms)
        assertFalse("aucun bloc de barres qui part ensemble", steps.any { it == 0 })
    }

    @Test fun totalDelayNeverExceedsTheCapForAnyBarCountAndIsMonotone() {
        for (n in 1..80) {
            val d = (0 until n).map { BarStagger.delay(it, n) }
            assertTrue("n=$n", d.all { it in 0..PbMotion.StaggerMax })
            assertEquals("n=$n monotone", d.sorted(), d)
            if (n in 2..11) assertEquals("n=$n : 30 ms tant que le plafond n'est pas en jeu", (0 until n).map { it * PbMotion.Stagger }, d)
            if (n > 11) assertEquals("n=$n : la dernière tombe pile sur le plafond", PbMotion.StaggerMax, d.last())
            if (n > 11) assertFalse("n=$n", d.zipWithNext { a, b -> b - a }.any { it == 0 })
        }
        assertEquals(0, BarStagger.delay(0, 1)); assertEquals(0, BarStagger.delay(5, 1)) // une seule barre
    }

    // ——— Cadres ———

    @Test fun barsRiseFromZeroToTheirHeightWithTheirOwnDelay() {
        val targets = listOf(0.5f, 1f, 0f, 0.25f, 0.7f, 0.1f, 0.9f)
        val start = 1_000L
        for (i in targets.indices) {
            val s = start + BarStagger.delay(i, 7)
            assertEquals("bar $i avant son départ", 0f, BarsFrame.rise(s - 1, start, i, targets), 0f)
            assertEquals("bar $i à la fin", targets[i], BarsFrame.rise(s + PbMotion.BarRise, start, i, targets), 1e-6f)
            assertEquals("bar $i après la fin", targets[i], BarsFrame.rise(s + 10_000, start, i, targets), 1e-6f)
            val mid = BarsFrame.rise(s + PbMotion.BarRise / 2, start, i, targets)
            assertTrue("bar $i au milieu : entre 0 et la cible", mid in 0f..targets[i])
        }
        // La 7e barre n'a pas encore bougé quand la 1re est à mi-course (départ à 180 ms).
        assertEquals(0f, BarsFrame.rise(start + 100, start, 6, targets), 0f)
        assertTrue(BarsFrame.rise(start + 100, start, 0, targets) > 0f)
    }

    @Test fun sealPopsOnlyAfterItsBarIsFullyRisenThenSettlesAtOne() {
        val start = 0L
        for (i in 0 until 7) {
            val riseEnd = start + BarStagger.delay(i, 7) + PbMotion.BarRise
            assertEquals("sceau $i avant la fin de sa barre", 0f, BarsFrame.seal(riseEnd - 1, start, i, 7), 0f)
            assertEquals("sceau $i à la fin du pop", 1f, BarsFrame.seal(riseEnd + PbMotion.PopBadge, start, i, 7), 1e-6f)
            assertTrue("sceau $i dépasse 1 en cours de pop (ressort)", (1..20).any { BarsFrame.seal(riseEnd + it * PbMotion.PopBadge / 20L, start, i, 7) > 1f })
        }
    }

    // ——— Valeur du hub : durées « 1 h 58 min », texte à chaque image, mise en page sur le texte final ———

    @Test fun durationValueIsAlwaysTheSingleFormatAtEveryFrame() {
        val v = HubValue.Duration(118)
        for (m in 0..118) {
            assertEquals(HomeLogic.durationLabel(m * 60_000L), v.text(m))
            assertEquals(DurationText.plain(m * 60_000L), v.text(m))
            assertFalse("jamais d'espace ordinaire dans une durée : $m", v.text(m).contains(' '))
        }
        assertEquals("1 h 58 min", v.text())
    }

    @Test fun intermediateTextsAcrossTheHourBoundary() {
        val v = HubValue.Duration(118)
        assertEquals("59 min", v.text(59))
        assertEquals("1 h", v.text(60))
        assertEquals("1 h 01 min", v.text(61))
        // Les morceaux : chiffres en grand, unités (avec leurs espaces insécables) en petit, comme avant.
        assertEquals(listOf("1" to HubStyle.DIGIT, " h " to HubStyle.SMALL, "01" to HubStyle.DIGIT, " min" to HubStyle.SMALL), v.parts(61).map { it.text to it.style })
    }

    @Test fun durationCountsAreWholeMinutesAndMonotoneFromZeroToTheValue() {
        val v = HubValue.Duration(118)
        val shown = (0..20).map { i -> Math.round(PbMotion.lerp(0f, 118f, PbMotion.progress(i * 35L, 0, PbMotion.CountUp, PbMotion.Decelerate))) }
        assertEquals(0, shown.first()); assertEquals(118, shown.last())
        assertEquals(shown.sorted(), shown)
        assertEquals("0 min", v.text(shown.first()))
        assertEquals(v.text(), v.text(shown.last()))
    }

    @Test fun countsUseFrenchSpacingAtEveryFrameAndKeepTheirUnit() {
        val v = HubValue.Count(1234, " pompes")
        assertEquals("1 234 pompes", v.text())
        assertEquals("999 pompes", v.text(999))
        assertEquals("1 000 pompes", v.text(1000))
        assertEquals(listOf(HubStyle.DIGIT, HubStyle.UNIT), v.parts().map { it.style })
        assertEquals("3 j", HubValue.Count(3, " j").text())
    }

    @Test fun zeroAndNoDataAreSetDownWithNothingToScroll() {
        assertEquals(0, HubValue.Duration(0).number)
        assertEquals("0 min", HubValue.Duration(0).text())
        assertEquals(0, HubValue.Fixed("Pas de données").number)
        assertEquals("Pas de données", HubValue.Fixed("Pas de données").text(57))
    }
}
