package com.pushblock.app.mouvement

import com.pushblock.app.ui.theme.PbMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Budget des tours (plusieurs niveaux) : la durée totale croît avec le nombre de niveaux puis se plafonne ; le dernier tour n'est jamais raccourci. */
class XpTurnsTest {
    private val first = PbMotion.XpFillMin // fin d'ancien niveau presque pleine : le plancher de 300 ms
    private val last = PbMotion.XpFillMin // nouvelle valeur proche du début du niveau : le plancher de 300 ms

    /** Tableau du plan (§16.3) : durée de la barre et durée depuis l'affichage, pour 1, 2, 3, 4, 6 et 10 niveaux. */
    @Test fun tableOfTotalDurations() {
        val expectedBar = mapOf(1 to 1050, 2 to 1820, 3 to 2590, 4 to 3300, 6 to 3300, 10 to 3300)
        expectedBar.forEach { (n, bar) ->
            assertEquals("barre, $n niveau(x)", bar, XpTurns.barMs(n, first, last))
            assertEquals("total, $n niveau(x)", PbMotion.ResultStart + bar, XpTurns.totalMs(n, first, last))
        }
    }

    @Test fun totalDurationNeverDecreasesAsLevelsIncrease_thenIsCapped() {
        // Toutes les combinaisons de première et dernière course possibles (de 300 ms à 900 ms), jusqu'à 60 niveaux.
        for (firstFill in listOf(300, 450, 600, 900)) for (lastFill in listOf(300, 600, 900)) {
            var previous = 0
            val totals = (1..60).map { n -> XpTurns.totalMs(n, firstFill, lastFill).also { assertTrue("n=$n ($firstFill, $lastFill) : $it < $previous", it >= previous); previous = it } }
            val cap = PbMotion.ResultStart + PbMotion.XpTurnsBudget + lastFill
            assertEquals("plafond", cap, totals.last())
            val firstCapped = totals.indexOfFirst { it == cap } + 1
            assertTrue("le plafond est atteint (n=$firstCapped) avant 10 niveaux", firstCapped in 1..10)
            // Strictement croissant avant le plafond, constant ensuite.
            for (n in 2 until firstCapped) assertTrue("strictement croissant, n=$n", totals[n - 1] > totals[n - 2])
            for (n in firstCapped..60) assertEquals("constant après le plafond, n=$n", cap, totals[n - 1])
        }
    }

    @Test fun theLastTourKeepsItsNormalDuration() {
        for (n in listOf(1, 2, 3, 4, 6, 10, 49)) for (lastFill in listOf(300, 450, 900)) {
            val tours = XpTurns.tourDurations(XpTurns.normalTours(n, 300))
            assertEquals("n=$n", lastFill, XpTurns.barMs(n, 300, lastFill) - tours.sum())
        }
    }

    @Test fun eachTourIsAtMostItsNormalDurationAndAtMostBudgetOverTours() {
        for (n in 1..60) {
            val normal = XpTurns.normalTours(n, 600)
            val applied = XpTurns.tourDurations(normal)
            assertEquals(n, applied.size)
            applied.forEachIndexed { i, d ->
                assertTrue("n=$n tour $i : $d > normal ${normal[i]}", d <= normal[i])
                assertTrue("n=$n tour $i : $d > budget/n (+1 ms de reste)", d <= PbMotion.XpTurnsBudget / n + 1)
            }
            assertTrue("n=$n : tous les tours tiennent dans le budget (${applied.sum()})", applied.sum() <= PbMotion.XpTurnsBudget)
        }
    }

    @Test fun oneLevelUsesTheNormalFirstTourUntouched() {
        assertEquals(listOf(300 + PbMotion.XpWrap), XpTurns.tourDurations(XpTurns.normalTours(1, 300)))
        assertEquals(listOf(620 + 150, 620 + 150), XpTurns.normalTours(3, 300).drop(1))
    }
}
