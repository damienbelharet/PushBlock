package com.pushblock.app.parcours

import androidx.compose.ui.geometry.Offset
import com.pushblock.app.journey.JourneyDates
import com.pushblock.app.journey.NodeState
import com.pushblock.app.journey.ParcoursItem
import com.pushblock.app.journey.ParcoursItems
import com.pushblock.app.journey.ParcoursPath
import com.pushblock.app.journey.ParcoursText
import com.pushblock.app.xp.XpBadge
import com.pushblock.app.xp.XpCurve
import com.pushblock.app.xp.XpState
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun xpAt(level: Int, into: Int = 0, badges: Map<XpBadge, Long> = emptyMap(), levelDays: Map<Int, Long> = emptyMap()) =
    XpState(true, XpCurve.xpForLevel(level) + into, 0, badges, levelDays)

class ParcoursItemsTest {
    private val items = ParcoursItems.all

    @Test fun fiftyLevelsTenMysteryNodesEightBadges() {
        assertEquals(50, items.count { it is ParcoursItem.Level })
        assertEquals((5..50 step 5).toList(), items.filterIsInstance<ParcoursItem.Reward>().map { it.level })
        assertEquals(XpBadge.entries.toSet(), items.filterIsInstance<ParcoursItem.Badge>().map { it.badge }.toSet())
        assertEquals(68, items.size)
        assertEquals(items.size, items.map { it.key }.toSet().size)
    }

    @Test fun levelOneIsAtTheBottomAndTheLastRewardAtTheTop() {
        assertEquals(ParcoursItem.Level(1), items.first())
        assertEquals(ParcoursItem.Reward(50), items.last()) // le chemin s'arrête au niveau 50 et à sa récompense
        assertEquals(ParcoursItem.Level(50), items[items.lastIndex - 1])
    }

    @Test fun orderIsLevelThenItsRewardThenItsBadges() {
        val keys = items.map { it.key }
        // niveau 5 : récompense puis badge « 100 pompes », avant le niveau 6
        assertEquals(listOf("level:5", "reward:5", XpBadge.PUSHUPS_100.key, "level:6"), keys.subList(keys.indexOf("level:5"), keys.indexOf("level:6") + 1))
        // niveau 2 : badge « Premier défi libre » entre les niveaux 2 et 3 (pas de récompense)
        assertEquals(listOf("level:2", XpBadge.FIRST_FREE.key, "level:3"), keys.subList(keys.indexOf("level:2"), keys.indexOf("level:3") + 1))
    }

    @Test fun badgesSitAfterTheValidatedLevels() {
        val after = ParcoursItems.BADGES_AFTER_LEVEL
        assertEquals(setOf(2, 5, 8, 10, 13, 18, 22, 40), after.keys)
        assertEquals(listOf(XpBadge.STREAK_7), after[10])
        assertEquals(XpBadge.entries.size, after.values.sumOf { it.size })
    }

    @Test fun levelStatesFollowTheLevelReached() {
        val xp = xpAt(3, into = 40)
        assertEquals(NodeState.OBTAINED, ParcoursItems.state(ParcoursItem.Level(1), xp))
        assertEquals(NodeState.OBTAINED, ParcoursItems.state(ParcoursItem.Level(2), xp))
        assertEquals(NodeState.CURRENT, ParcoursItems.state(ParcoursItem.Level(3), xp))
        assertEquals(NodeState.LOCKED, ParcoursItems.state(ParcoursItem.Level(4), xp))
        assertEquals(items.indexOf(ParcoursItem.Level(3)), ParcoursItems.pathIndex(items, xp))
    }

    @Test fun startIsLevelOneCurrentWithNoXp() {
        val xp = XpState.from(emptyList())
        assertEquals(NodeState.CURRENT, ParcoursItems.state(ParcoursItem.Level(1), xp))
        assertEquals(0, ParcoursItems.pathIndex(items, xp))
    }

    @Test fun aBadgeObtainedAboveTheCurrentLevelStaysObtained() {
        // niveau 1, mais « Série de 7 jours » (placé après le niveau 10) déjà obtenu : il reste coloré, sur la partie pointillée du chemin
        val xp = xpAt(1, badges = mapOf(XpBadge.STREAK_7 to 100L))
        val badge = ParcoursItem.Badge(XpBadge.STREAK_7)
        assertEquals(NodeState.OBTAINED, ParcoursItems.state(badge, xp))
        assertTrue(items.indexOf(badge) > ParcoursItems.pathIndex(items, xp))
        assertEquals(NodeState.LOCKED, ParcoursItems.state(ParcoursItem.Badge(XpBadge.STREAK_30), xp))
    }

    @Test fun aRewardIsObtainedOnceItsLevelIsReached() {
        assertEquals(NodeState.LOCKED, ParcoursItems.state(ParcoursItem.Reward(5), xpAt(4)))
        assertEquals(NodeState.OBTAINED, ParcoursItems.state(ParcoursItem.Reward(5), xpAt(5)))
        assertEquals(NodeState.OBTAINED, ParcoursItems.state(ParcoursItem.Reward(5), xpAt(9)))
    }

    @Test fun beyondLevelFiftyEverythingIsObtainedAndThePathIsSolidToTheTop() {
        val xp = xpAt(55)
        assertTrue(items.filterIsInstance<ParcoursItem.Level>().all { ParcoursItems.state(it, xp) == NodeState.OBTAINED })
        assertEquals(NodeState.OBTAINED, ParcoursItems.state(ParcoursItem.Level(50), xp))
        assertEquals(items.lastIndex, ParcoursItems.pathIndex(items, xp))
        assertEquals(items.indexOf(ParcoursItem.Level(50)), ParcoursItems.pathIndex(items, xpAt(50)))
    }

    @Test fun nextRewardSkipsTheOneJustReached() {
        assertEquals(5, ParcoursItems.nextRewardLevel(xpAt(1)))
        assertEquals(10, ParcoursItems.nextRewardLevel(xpAt(5)))
        assertNull(ParcoursItems.nextRewardLevel(xpAt(50)))
    }
}

class ParcoursPathTest {
    private val w = 1344f

    @Test fun nodesAlternateLeftAndRight() {
        assertTrue(ParcoursPath.centerFraction(0) < 0.5f && ParcoursPath.centerFraction(1) > 0.5f && ParcoursPath.centerFraction(2) < 0.5f)
        assertTrue(ParcoursPath.isLeft(0) && !ParcoursPath.isLeft(1))
    }

    @Test fun firstRowHasNoLowerHalfAndLastRowNoUpperHalf() {
        assertNull(ParcoursPath.lowerHalf(0, w, 300f, 150f, 360f))
        assertNull(ParcoursPath.upperHalf(9, 10, w, 150f, 360f))
        assertTrue(ParcoursPath.upperHalf(0, 10, w, 150f, 360f) != null)
        assertTrue(ParcoursPath.lowerHalf(9, w, 300f, 150f, 360f) != null)
    }

    private fun unit(a: Offset, b: Offset): Offset {
        val d = b - a
        val n = sqrt(d.x * d.x + d.y * d.y)
        return Offset(d.x / n, d.y / n)
    }

    @Test fun adjacentRowsMeetAtTheSamePointWithTheSameTangentWhateverTheirHeights() {
        val rise = 360f
        for (i in 0 until 12) {
            for ((hA, hB) in listOf(300f to 300f, 300f to 600f, 480f to 260f, 700f to 520f)) {
                val upper = ParcoursPath.upperHalf(i, 20, w, hA / 2f, rise)!!
                val lower = ParcoursPath.lowerHalf(i + 1, w, hB, hB / 2f, rise)!!
                // même abscisse à la jonction
                assertEquals(upper.p3.x, lower.p3.x, 0.01f)
                // même bord : le haut de la ligne i (y = 0) rejoint le bas de la ligne i + 1 (y = sa hauteur)
                assertEquals(0f, upper.p3.y, 0f)
                assertEquals(hB, lower.p3.y, 0f)
                // même tangente (à un signe près : l'un arrive au bord, l'autre en part)
                val tu = unit(upper.c2, upper.p3)
                val tl = unit(lower.p3, lower.c2)
                assertEquals(tu.x, tl.x, 1e-4f)
                assertEquals(tu.y, tl.y, 1e-4f)
            }
        }
    }

    @Test fun halvesStartAtTheNodeCenterWithAVerticalTangent() {
        val cy = 150f
        val x = ParcoursPath.centerFraction(3) * w
        val lower = ParcoursPath.lowerHalf(3, w, 300f, cy, 360f)!!
        val upper = ParcoursPath.upperHalf(3, 10, w, cy, 360f)!!
        assertEquals(Offset(x, cy), lower.p0)
        assertEquals(x, lower.c1.x, 0f)
        assertEquals(Offset(x, cy), upper.p0)
        assertEquals(x, upper.c1.x, 0f)
        assertTrue(lower.c1.y > cy && upper.c1.y < cy)
    }

    @Test fun theCurveStaysInsideItsRow() {
        for (i in 1 until 10) {
            val h = 320f
            val lower = ParcoursPath.lowerHalf(i, w, h, h / 2f, 360f)!!
            val upper = ParcoursPath.upperHalf(i, 20, w, h / 2f, 360f)!!
            (ParcoursPath.sample(lower) + ParcoursPath.sample(upper)).forEach { p ->
                assertTrue("y=${p.y}", p.y in -0.5f..h + 0.5f)
                assertTrue("x=${p.x}", p.x in 0f..w)
            }
        }
    }

    @Test fun theTangentIsSlantedTowardsTheNextNode() {
        val toRight = ParcoursPath.junctionTangent(0.27f * w, 0.73f * w, 360f)
        val toLeft = ParcoursPath.junctionTangent(0.73f * w, 0.27f * w, 360f)
        assertTrue(toRight.x > 0f && toLeft.x < 0f)
        assertTrue(toRight.y < 0f && toLeft.y < 0f)
        assertEquals(abs(toRight.x), abs(toLeft.x), 1e-5f)
    }

    @Test fun solidUpToTheCurrentLevelDottedAfter() {
        // niveau courant = ligne 5 : le tracé entre 4 et 5 est plein (moitié basse de 5), celui entre 5 et 6 est pointillé (moitié haute de 5)
        assertTrue(ParcoursPath.lowerSolid(5, 5))
        assertFalse(ParcoursPath.upperSolid(5, 5))
        assertTrue(ParcoursPath.upperSolid(4, 5) && ParcoursPath.lowerSolid(4, 5))
        assertFalse(ParcoursPath.lowerSolid(6, 5) || ParcoursPath.upperSolid(6, 5))
    }
}

class ParcoursTextTest {
    private val levelDay = LocalDate.of(2026, 10, 12).toEpochDay()

    @Test fun visibleLabels() {
        val xp = xpAt(3, into = 40)
        assertEquals("Niveau 3", ParcoursText.title(ParcoursItem.Level(3)))
        assertEquals("40 / 75 XP", ParcoursText.line(ParcoursItem.Level(3), NodeState.CURRENT, xp))
        assertEquals("150 XP", ParcoursText.line(ParcoursItem.Level(4), NodeState.LOCKED, xp))
        assertEquals("25 XP", ParcoursText.line(ParcoursItem.Level(2), NodeState.OBTAINED, xp))
        assertEquals("Série de 7 jours", ParcoursText.title(ParcoursItem.Badge(XpBadge.STREAK_7)))
        assertEquals("+50 XP", ParcoursText.line(ParcoursItem.Badge(XpBadge.STREAK_7), NodeState.LOCKED, xp))
        // la récompense reste un mystère : jamais le moindre texte de récompense
        assertEquals("Récompense", ParcoursText.title(ParcoursItem.Reward(10)))
        assertEquals("Niveau 10", ParcoursText.line(ParcoursItem.Reward(10), NodeState.LOCKED, xp))
    }

    @Test fun thousandsUseANarrowNoBreakSpace() {
        assertEquals("999", ParcoursText.xp(999))
        assertEquals("1 125", ParcoursText.xp(1_125))
        assertEquals("30 625", ParcoursText.xp(30_625))
    }

    @Test fun talkBackSentencesOfEveryKindOfNode() {
        val xp = xpAt(3, into = 40, badges = mapOf(XpBadge.STREAK_7 to levelDay), levelDays = mapOf(2 to levelDay))
        fun s(i: ParcoursItem) = ParcoursText.sentence(i, ParcoursItems.state(i, xp), xp)
        assertEquals("Niveau 3, en cours, 40 sur 75 XP", s(ParcoursItem.Level(3)))
        assertEquals("Niveau 2, atteint le 12 octobre", s(ParcoursItem.Level(2)))
        assertEquals("Niveau 1, atteint", s(ParcoursItem.Level(1))) // date inconnue
        assertEquals("Niveau 4, verrouillé", s(ParcoursItem.Level(4)))
        assertEquals("Badge Série de 7 jours, obtenu le 12 octobre", s(ParcoursItem.Badge(XpBadge.STREAK_7)))
        assertEquals("Badge 500 pompes, verrouillé", s(ParcoursItem.Badge(XpBadge.PUSHUPS_500)))
        assertEquals("Récompense mystère, niveau 10, verrouillé", s(ParcoursItem.Reward(10)))
        assertEquals("Récompense mystère, niveau 5, verrouillé", s(ParcoursItem.Reward(5)))
    }

    @Test fun anObtainedMysteryRewardIsUnlockedButStillMystery() {
        val xp = xpAt(6)
        assertEquals("Récompense mystère, niveau 5, débloquée", ParcoursText.sentence(ParcoursItem.Reward(5), NodeState.OBTAINED, xp))
    }

    @Test fun headerTexts() {
        val xp = xpAt(3, into = 40)
        assertEquals("Niveau 3, 40 sur 75 XP, prochaine récompense mystère au niveau 5", ParcoursText.headerSentence(xp))
        assertEquals("Prochaine récompense : ? · niveau 5", ParcoursText.nextReward(xp))
        assertNull(ParcoursText.nextReward(xpAt(50)))
        assertEquals("Niveau 50, 0 sur 1250 XP", ParcoursText.headerSentence(xpAt(50)))
    }

    @Test fun spokenDates() {
        assertEquals("12 octobre", JourneyDates.spoken(levelDay))
        assertNull(JourneyDates.spoken(JourneyDates.UNKNOWN_DAY))
        assertNull(JourneyDates.spoken(null))
        assertEquals("1 janvier", JourneyDates.spoken(LocalDate.of(2027, 1, 1).toEpochDay()))
    }
}
