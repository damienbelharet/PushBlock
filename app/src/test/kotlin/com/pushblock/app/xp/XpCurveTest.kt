package com.pushblock.app.xp

import org.junit.Assert.assertEquals
import org.junit.Test

class XpCurveTest {
    @Test fun controlValues() {
        // 12,5 × n × (n − 1) : valeurs de docs/PLAN_parcours.md §1.3
        val expected = mapOf(1 to 0, 2 to 25, 3 to 75, 4 to 150, 5 to 250, 10 to 1_125, 20 to 4_750, 30 to 10_875, 40 to 19_500, 50 to 30_625)
        expected.forEach { (level, xp) -> assertEquals("niveau $level", xp, XpCurve.xpForLevel(level)) }
    }

    @Test fun passingFromNToNextCosts25TimesN() {
        for (n in 1..200) assertEquals(25 * n, XpCurve.xpForLevel(n + 1) - XpCurve.xpForLevel(n))
    }

    @Test fun levelBoundaries() {
        assertEquals(1, XpCurve.levelOf(0))
        assertEquals(1, XpCurve.levelOf(24))
        assertEquals(2, XpCurve.levelOf(25))
        assertEquals(2, XpCurve.levelOf(74))
        assertEquals(3, XpCurve.levelOf(75))
        assertEquals(49, XpCurve.levelOf(XpCurve.xpForLevel(50) - 1))
        assertEquals(50, XpCurve.levelOf(30_625))
        assertEquals(51, XpCurve.levelOf(XpCurve.xpForLevel(51)))
    }

    @Test fun negativeXpIsLevelOne() {
        assertEquals(1, XpCurve.levelOf(-10))
    }

    @Test fun inverseIsExactAtEveryBoundaryUpTo300() {
        for (n in 1..300) {
            val at = XpCurve.xpForLevel(n)
            assertEquals("à l'XP exacte du niveau $n", n, XpCurve.levelOf(at))
            if (n > 1) assertEquals("une XP sous le niveau $n", n - 1, XpCurve.levelOf(at - 1))
        }
    }

    @Test fun progressInsideALevel() {
        val p = XpCurve.progress(100) // niveau 3 (75), niveau 4 à 150
        assertEquals(3, p.level)
        assertEquals(75, p.from)
        assertEquals(150, p.to)
        assertEquals(25, p.xpInto)
        assertEquals(75, p.xpSpan)
        assertEquals(50, p.remaining)
        assertEquals(1f / 3f, p.fraction, 0.001f)
    }

    @Test fun startIsLevelOneWithZeroXp() {
        val p = XpCurve.progress(0)
        assertEquals(1, p.level)
        assertEquals(0, p.xpInto)
        assertEquals(25, p.xpSpan)
        assertEquals(0f, p.fraction, 0f)
    }
}
