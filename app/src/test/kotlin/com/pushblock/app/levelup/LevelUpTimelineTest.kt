package com.pushblock.app.levelup

import com.pushblock.app.xp.Rank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les six scénarios de la maquette : instants exacts (port littéral de `play()`). */
class LevelUpTimelineTest {
    private fun tl(from: Int, to: Int) = LevelUpTimeline(from, to)

    @Test fun normalLevel_7to8() {
        val t = tl(7, 8)
        assertEquals(listOf(1450L), t.plainSteps)
        assertNull(t.rankStart)
        assertFalse(t.rankChanged)
        assertEquals(1450 + 620 + 150L, t.ctaAtMs)
        assertEquals(t.ctaAtMs + 300, t.endMs)
        assertEquals(8, t.levelAt(1450)); assertEquals(7, t.levelAt(1449))
    }

    @Test fun severalLevels_6to9_oneStepPerLevel() {
        val t = tl(6, 9)
        assertEquals(listOf(1450L, 2070L, 2690L), t.plainSteps)
        assertFalse(t.fast)
        assertEquals(3310 + 150L, t.ctaAtMs)
        assertEquals(listOf(7, 8, 9), listOf(2000L, 2600L, 3300L).map { t.levelAt(it) })
    }

    @Test fun rankChange_9to10() {
        val t = tl(9, 10)
        assertEquals(Rank.CIVIL, t.fromRank); assertEquals(Rank.ATHLETE, t.finalRank)
        assertTrue(t.rankChanged)
        assertEquals(1450L, t.rankStart); assertEquals(10, t.rankLevel)
        assertEquals(1450 + 380L to 10, t.levelEvents.last())
        assertEquals(Rank.ATHLETE, t.shapeRankAt(1450 + 380)); assertEquals(Rank.CIVIL, t.shapeRankAt(1450 + 379))
        assertEquals(Rank.CIVIL, t.colorRankAt(1450 + 1149)); assertEquals(Rank.ATHLETE, t.colorRankAt(1450 + 1150))
        assertEquals(1450 + 1650L, t.rankTextOnAt())
        assertEquals(3450 + 150L, t.ctaAtMs)
        assertEquals(listOf(1450L + 1150), t.bumpTimes) // le chiffre réapparaît avec un rebond
    }

    @Test fun severalLevelsWithRank_8to11_rankInsertedAtTheStepThatChangesRank() {
        val t = tl(8, 11)
        assertEquals(listOf(1450L, 4070L), t.plainSteps) // 9 (1450), 10 = rang (2070 → 4070), 11 (4070)
        assertEquals(2070L, t.rankStart)
        assertEquals(4070 + 620 + 150L, t.ctaAtMs)
        assertEquals(Rank.ATHLETE, t.finalRank)
        // 1 vibration légère par niveau simple, une forte au déverrouillage.
        assertEquals(listOf(LevelUpHaptic(1450, false), LevelUpHaptic(2070 + 1150, true), LevelUpHaptic(4070, false)), t.haptics)
    }

    @Test fun bigJump_1to50_isFastAndOnlyTheFinalRankIsAnimated() {
        val t = tl(1, 50)
        assertTrue(t.fast)
        assertEquals(Rank.GIGACHAD, t.finalRank)
        // 48 niveaux simples (2..49) à 70 ms ; le niveau 3 change de rang (PNJ) mais instantanément.
        assertEquals(48, t.plainSteps.size)
        assertEquals(List(48) { 1450L + 70L * it }, t.plainSteps)
        assertEquals(Rank.PNJ, t.shapeRankAt(1450 + 70)) // niveau 3 : forme changée d'un coup
        assertEquals(1450L + 48 * 70, t.rankStart)
        assertEquals(50, t.rankLevel)
        assertEquals(1450L + 48 * 70 + 2000 + 150, t.ctaAtMs)
        // mode rapide : seule la vibration forte du déverrouillage
        assertEquals(listOf(LevelUpHaptic(1450L + 48 * 70 + 1150, true)), t.haptics)
    }

    @Test fun gigachad_49to50() {
        val t = tl(49, 50)
        assertEquals(Rank.LEGENDE, t.fromRank); assertEquals(Rank.GIGACHAD, t.finalRank)
        assertEquals(1450L, t.rankStart)
        assertTrue(t.colorRankAt(3000).isPrism)
        assertEquals(3600L, t.ctaAtMs)
    }

    @Test fun fastModeLastStepKeepsTheFullDelay_andRankReachedMidJump() {
        val t = tl(5, 9) // 4 niveaux : rapide ; le rang Civil (niveau 6) est le rang final : animé
        assertEquals(1450L, t.rankStart)
        assertEquals(listOf(3450L, 3520L, 3590L), t.plainSteps)
        assertEquals(3590 + 620 + 150L, t.ctaAtMs)
        assertEquals(listOf(LevelUpHaptic(1450 + 1150, true), LevelUpHaptic(3590, false)), t.haptics)
    }

    @Test fun threeLevelsAreNeverFast_fourAre() {
        assertFalse(tl(1, 4).fast)
        assertTrue(tl(1, 5).fast)
    }

    @Test fun rejectsInvalidRanges() {
        listOf(5 to 5, 5 to 4, 0 to 3).forEach { (f, t) ->
            val failed = runCatching { LevelUpTimeline(f, t) }.isFailure
            assertTrue("$f → $t", failed)
        }
    }
}
