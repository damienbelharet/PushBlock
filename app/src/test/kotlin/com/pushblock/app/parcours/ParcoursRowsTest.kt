package com.pushblock.app.parcours

import com.pushblock.app.journey.JourneyDates
import com.pushblock.app.journey.ParcoursRow
import com.pushblock.app.journey.ParcoursRows
import com.pushblock.app.journey.ParcoursText
import com.pushblock.app.journey.RowState
import com.pushblock.app.ui.components.RankShapes
import com.pushblock.app.xp.Rank
import com.pushblock.app.xp.XpCurve
import com.pushblock.app.xp.XpState
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

internal fun xpAt(level: Int, into: Int = 0, levelDays: Map<Int, Long> = emptyMap()) =
    XpState(true, XpCurve.xpForLevel(level) + into, 0, emptyMap(), levelDays)

class RanksTest {
    @Test fun rankOfEveryLevel() {
        val expected = mapOf(
            1 to Rank.DOOMSCROLLER, 2 to Rank.DOOMSCROLLER, 3 to Rank.PNJ, 5 to Rank.PNJ, 6 to Rank.CIVIL, 9 to Rank.CIVIL, 10 to Rank.ATHLETE, 19 to Rank.ATHLETE,
            20 to Rank.MACHINE, 29 to Rank.MACHINE, 30 to Rank.MASTER, 39 to Rank.MASTER, 40 to Rank.LEGENDE, 49 to Rank.LEGENDE, 50 to Rank.GIGACHAD, 80 to Rank.GIGACHAD,
        )
        expected.forEach { (level, rank) -> assertEquals("niveau $level", rank, Rank.of(level)) }
        assertEquals(Rank.DOOMSCROLLER, Rank.of(0))
    }

    @Test fun eightRanksWithTheirTitles() {
        assertEquals(listOf("Doomscroller", "PNJ", "Civil", "Athlète", "Machine", "Master", "Légende", "Gigachad"), Rank.entries.map { it.title })
        assertEquals(listOf(1, 3, 6, 10, 20, 30, 40, 50), Rank.entries.map { it.fromLevel })
    }

    @Test fun nextRankAndStartingLevels() {
        assertEquals(Rank.PNJ, Rank.next(2))
        assertEquals(Rank.ATHLETE, Rank.next(7))
        assertNull(Rank.next(50))
        assertEquals(Rank.PNJ, Rank.startingAt(3))
        assertNull(Rank.startingAt(4))
        assertEquals(2, Rank.DOOMSCROLLER.toLevel)
        assertEquals(49, Rank.LEGENDE.toLevel)
        assertNull(Rank.GIGACHAD.toLevel)
    }

    @Test fun theNumberOfTheCrownSitsInItsBodyNeverOnTheSpikes() {
        // les creux de la couronne sont à 50 % de sa hauteur : le numéro est centré dans la bande rectangulaire en dessous (50 % à 100 %)
        val c = RankShapes.numberCenter(Rank.GIGACHAD)
        assertTrue(c > 0.5f && c < 1f)
        assertEquals(0.75f, c, 0.02f)
        Rank.entries.filter { it != Rank.GIGACHAD }.forEach { assertEquals(0.5f, RankShapes.numberCenter(it), 0f) }
    }
}

class ParcoursRowsTest {
    private fun keys(level: Int) = ParcoursRows.build(xpAt(level)).map { it.key }

    @Test fun sixtyRowsWithEightBannersTenRewardsOneProgressCard() {
        val rows = ParcoursRows.build(xpAt(7, into = 65))
        assertEquals(60, rows.size)
        assertEquals(8, rows.count { it is ParcoursRow.RankBanner })
        assertEquals((5..50 step 5).toList(), rows.filterIsInstance<ParcoursRow.Reward>().map { it.level })
        assertEquals(listOf(ParcoursRow.Progress(7)), rows.filterIsInstance<ParcoursRow.Progress>())
        assertEquals(rows.size, rows.map { it.key }.toSet().size)
    }

    @Test fun theBannerReplacesTheLevelRowOfTheFirstLevelOfEachRank() {
        val rows = ParcoursRows.build(xpAt(7))
        val levelRows = rows.filterIsInstance<ParcoursRow.Level>().map { it.level }
        listOf(1, 3, 6, 10, 20, 30, 40, 50).forEach { assertTrue("pas de ligne « Niveau $it »", it !in levelRows) }
        assertTrue(2 in levelRows && 4 in levelRows && 9 in levelRows)
    }

    @Test fun theCurrentLevelHasNoRowOfItsOwnOnlyTheProgressCard() {
        val keys = keys(7)
        assertTrue("level:7" !in keys)
        // niveau 6 = bannière Civil (en dessous) ; niveau 8 juste au-dessus de la carte
        assertEquals("rank:civil", keys[keys.indexOf("progress:7") - 1])
        assertEquals("level:8", keys[keys.indexOf("progress:7") + 1])
    }

    @Test fun aRewardComesRightAfterItsLevelAndBeforeTheProgressCard() {
        // niveau 4 : ... level:4, level:5, reward:5, level:6 (bannière Civil)... — niveau 5 actuel : le niveau 5 est remplacé par la carte
        val at5 = keys(5)
        assertEquals(listOf("level:4", "reward:5", "progress:5", "rank:civil"), at5.subList(at5.indexOf("level:4"), at5.indexOf("rank:civil") + 1))
        // niveau 4 actuel : level 5 à venir, puis sa récompense
        val at4 = keys(4)
        assertEquals(listOf("progress:4", "level:5", "reward:5", "rank:civil"), at4.subList(at4.indexOf("progress:4"), at4.indexOf("rank:civil") + 1))
    }

    @Test fun atARankStartTheRewardIsAboveTheBannerAndBelowTheProgressCard() {
        val at10 = keys(10)
        assertEquals(listOf("level:9", "rank:athlete", "reward:10", "progress:10", "level:11"), at10.subList(at10.indexOf("level:9"), at10.indexOf("level:11") + 1))
        val at9 = keys(9)
        assertEquals(listOf("progress:9", "rank:athlete", "reward:10", "level:11"), at9.subList(at9.indexOf("progress:9"), at9.indexOf("level:11") + 1))
        // la récompense est toujours juste après son niveau : jamais avant la bannière du rang qui commence à ce niveau
        for (level in listOf(10, 20, 30, 40, 50)) {
            val k = keys(1)
            assertEquals("reward:$level", k[k.indexOf("rank:${Rank.of(level).name.lowercase()}") + 1])
        }
    }

    @Test fun startOfTheJourney() {
        val k = keys(1)
        assertEquals(listOf("rank:doomscroller", "progress:1", "level:2", "rank:pnj"), k.take(4))
        assertEquals(1, ParcoursRows.playerIndex(ParcoursRows.build(xpAt(1)), xpAt(1)))
    }

    @Test fun fromLevelFiftyThereIsNoProgressCardAndThePlayerSitsOnTheLastBanner() {
        for (level in listOf(50, 55)) {
            val xp = xpAt(level, into = 10)
            val rows = ParcoursRows.build(xp)
            assertTrue(rows.none { it is ParcoursRow.Progress })
            assertEquals(ParcoursRow.RankBanner(Rank.GIGACHAD), rows[ParcoursRows.playerIndex(rows, xp)])
            assertEquals(ParcoursRow.Reward(50), rows.last())
        }
    }

    @Test fun statesFollowTheLevelReached() {
        val xp = xpAt(7)
        assertEquals(RowState.REACHED, ParcoursRows.state(ParcoursRow.Level(6 - 1), xp))
        assertEquals(RowState.UPCOMING, ParcoursRows.state(ParcoursRow.Level(9), xp))
        assertEquals(RowState.REACHED, ParcoursRows.state(ParcoursRow.RankBanner(Rank.CIVIL), xp))
        assertEquals(RowState.UPCOMING, ParcoursRows.state(ParcoursRow.RankBanner(Rank.ATHLETE), xp))
        assertEquals(RowState.REACHED, ParcoursRows.state(ParcoursRow.Reward(5), xp))
        assertEquals(RowState.UPCOMING, ParcoursRows.state(ParcoursRow.Reward(10), xp))
        assertEquals(RowState.REACHED, ParcoursRows.state(ParcoursRow.Progress(7), xp))
    }

    @Test fun theNextLevelAndTheNextRankAndTheNextRewardAreIdentified() {
        val xp = xpAt(7)
        val rows = ParcoursRows.build(xp)
        assertTrue(ParcoursRows.isNextLevel(ParcoursRow.Level(8), xp))
        assertTrue(!ParcoursRows.isNextLevel(ParcoursRow.Level(9), xp))
        assertEquals(Rank.ATHLETE, ParcoursRows.nextRank(xp))
        assertEquals(ParcoursRow.Reward(10), rows[ParcoursRows.nextRewardIndex(rows, xp)!!])
        assertNull(ParcoursRows.nextRewardIndex(ParcoursRows.build(xpAt(50)), xpAt(50)))
    }

    @Test fun theRailFillsUpToTheMiddleOfThePlayerRow() {
        val xp = xpAt(7, into = 65)
        val rows = ParcoursRows.build(xp)
        val p = ParcoursRows.playerIndex(rows, xp)
        assertEquals(p + 0.5f, ParcoursRows.railPosition(rows, xp), 0f)
        assertEquals(ParcoursRow.Progress(7), rows[p])
    }

    @Test fun noMoreBadgesOnThePath() {
        assertTrue(keys(30).none { it.startsWith("badge:") })
    }
}

class ParcoursTextTest {
    private val oct30 = LocalDate.of(2026, 10, 30).toEpochDay()
    private val oct29 = LocalDate.of(2026, 10, 29).toEpochDay()
    private val xp = xpAt(7, into = 65, levelDays = mapOf(6 to oct30, 5 to oct29, 3 to oct29))

    private fun sentence(row: ParcoursRow) = ParcoursText.sentence(row, ParcoursRows.state(row, xp), xp)

    @Test fun talkBackSentencesOfEveryKindOfRow() {
        assertEquals("Niveau 4, atteint", sentence(ParcoursRow.Level(4))) // date inconnue : pas de date
        assertEquals("Niveau 9, verrouillé", sentence(ParcoursRow.Level(9)))
        assertEquals("Vers le niveau 8, 37 %, encore 110 XP", sentence(ParcoursRow.Progress(7)))
        assertEquals("Rang suivant Athlète, niveau 10, verrouillé", sentence(ParcoursRow.RankBanner(Rank.ATHLETE)))
        assertEquals("Rang à venir Machine, niveau 20, verrouillé", sentence(ParcoursRow.RankBanner(Rank.MACHINE)))
        assertEquals("Rang Civil, atteint le 30 octobre", sentence(ParcoursRow.RankBanner(Rank.CIVIL)))
        assertEquals("Récompense mystère, niveau 10, verrouillé, dans 3 niveaux", sentence(ParcoursRow.Reward(10)))
        assertEquals("Récompense du niveau 5, obtenue le 29 octobre", sentence(ParcoursRow.Reward(5)))
    }

    @Test fun levelReachedWithADate() {
        assertEquals("Niveau 6, atteint le 30 octobre", ParcoursText.sentence(ParcoursRow.Level(6), RowState.REACHED, xp))
    }

    @Test fun headerAndChip() {
        assertEquals("Civil, niveau 7, 65 sur 175 XP", ParcoursText.headerSentence(xp))
        assertEquals("Récompense · niveau 10", ParcoursText.rewardChip(xp))
        assertEquals("Prochaine récompense, niveau 10. Aller à la récompense", ParcoursText.rewardChipDescription(xp))
        assertNull(ParcoursText.rewardChip(xpAt(50)))
        assertNull(ParcoursText.rewardChipDescription(xpAt(50)))
    }

    @Test fun visibleLines() {
        assertEquals("Vers le niveau 8", ParcoursText.progressTitle(7))
        assertEquals(37, ParcoursText.percent(xp))
        assertEquals("Encore 110 XP", ParcoursText.progressRemaining(xp))
        assertEquals("Niveau 10 · dans 3 niveaux", ParcoursText.rewardLine(10, RowState.UPCOMING, xp))
        assertEquals("Niveau 8 · dans 1 niveau", ParcoursText.rewardLine(8, RowState.UPCOMING, xp))
        assertEquals("Obtenue le ${JourneyDates.short(oct29)}", ParcoursText.rewardLine(5, RowState.REACHED, xp))
        assertEquals("Obtenue", ParcoursText.rewardLine(15, RowState.REACHED, xpAt(16)))
        assertEquals("Récompense mystère", ParcoursText.rewardTitle(10, RowState.UPCOMING))
        assertEquals("Récompense du niveau 5", ParcoursText.rewardTitle(5, RowState.REACHED))
        assertEquals("Rang suivant · niveau 10", ParcoursText.bannerLine(Rank.ATHLETE, RowState.UPCOMING, xp))
        assertEquals("Rang à venir · niveau 20", ParcoursText.bannerLine(Rank.MACHINE, RowState.UPCOMING, xp))
        assertEquals("Rang atteint le ${JourneyDates.short(oct30)}", ParcoursText.bannerLine(Rank.CIVIL, RowState.REACHED, xp))
        assertEquals("Rang atteint", ParcoursText.bannerLine(Rank.DOOMSCROLLER, RowState.REACHED, xp)) // niveau 1 : pas de date
    }

    @Test fun thousandsUseANarrowNoBreakSpace() {
        assertEquals("999", ParcoursText.xpText(999))
        assertEquals("1 125", ParcoursText.xpText(1_125))
        assertEquals("30 625", ParcoursText.xpText(30_625))
    }

    @Test fun shortDatesAddTheYearOnlyWhenItIsNotThisYear() {
        assertEquals("30 oct.", JourneyDates.short(LocalDate.of(2026, 10, 30).toEpochDay(), thisYear = 2026))
        assertEquals("30 oct. 2025", JourneyDates.short(LocalDate.of(2025, 10, 30).toEpochDay(), thisYear = 2026))
        assertNull(JourneyDates.short(JourneyDates.UNKNOWN_DAY))
        assertNull(JourneyDates.short(null))
        assertEquals("12 octobre", JourneyDates.spoken(LocalDate.of(2026, 10, 12).toEpochDay()))
        assertNull(JourneyDates.spoken(JourneyDates.UNKNOWN_DAY))
    }

    @Test fun progressPercentIsFloored() {
        assertEquals(0, ParcoursText.percent(xpAt(3, into = 0)))
        assertEquals(98, ParcoursText.percent(xpAt(3, into = 74)))
    }
}
