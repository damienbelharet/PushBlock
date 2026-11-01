package com.pushblock.app.mouvement

import com.pushblock.app.ui.theme.PbMotion
import com.pushblock.app.xp.FrNumber
import com.pushblock.app.xp.Rank
import com.pushblock.app.xp.XpCurve
import com.pushblock.app.xp.XpReduction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chronologie pure de l'écran de fin du défi libre (docs/PLAN_mouvement.md §16) : tout à horloge figée. */
class ResultTimelineTest {
    private fun tl(from: XpPos, to: XpPos, minutes: Int? = 5, pushUps: Int = 10, note: Boolean = false) = ResultTimeline(ResultParams(from, to, minutes, pushUps, note))
    private val simple = tl(XpPos(11, 20), XpPos(11, 40))
    private val rank = tl(XpPos(9, 200), XpPos(10, 20), 12, 20)
    private val levels4 = tl(XpPos(5, 100), XpPos(9, 30), 20, 30)

    @Test fun simpleGain_instants() {
        assertEquals(PbMotion.ResultStart + PbMotion.XpFill, simple.barEnd)
        assertEquals(1300, simple.barEnd)
        val a = simple.frameAt(0)
        assertEquals(0, a.minutes); assertEquals(0, a.pushUps); assertEquals(0, a.xpGained)
        assertEquals(20, a.fill.into); assertEquals(11, a.fill.level)
        // « +5 min » part à 200, les pompes / la barre / les XP à 400.
        assertEquals(0, simple.frameAt(200).minutes); assertTrue(simple.frameAt(216).minutes in 1..4); assertEquals(5, simple.frameAt(900).minutes)
        assertEquals(0, simple.frameAt(400).pushUps); assertEquals(0, simple.frameAt(400).xpGained)
        val mid = simple.frameAt(850)
        assertTrue("XP en cours : ${mid.xpGained}", mid.xpGained in 1..19)
        assertEquals("« +N XP » et la barre avancent ensemble", 20 + mid.xpGained, mid.fill.into)
        val end = simple.frameAt(1300)
        assertEquals(5, end.minutes); assertEquals(10, end.pushUps); assertEquals(20, end.xpGained); assertEquals(40, end.fill.into)
        assertEquals(275, end.fill.span)
    }

    @Test fun rankChange_noJumpBeforeTheFlip_thenEverythingSwitchesTogether() {
        // 9 → 10 : bascule à 400 + 300 + 450 = 1 150, fin de barre à 1 450.
        assertEquals(listOf(1150), rank.flips)
        assertEquals(1450, rank.barEnd)
        listOf(0L, 400, 900, 1149).forEach { t ->
            val f = rank.frameAt(t)
            assertEquals("t=$t", 9, f.fill.level); assertEquals(Rank.CIVIL, f.fill.shownRank); assertEquals(Rank.CIVIL, f.fill.rank); assertEquals(1f, f.fill.mix, 0f)
            assertEquals(225, f.fill.span)
        }
        val full = rank.frameAt(1000)
        assertEquals(225, full.fill.into); assertEquals(1f, full.fill.fraction, 0f) // barre pleine, pause
        val flip = rank.frameAt(1150)
        assertEquals(10, flip.fill.level); assertEquals(Rank.ATHLETE, flip.fill.shownRank); assertEquals(0, flip.fill.into); assertEquals(250, flip.fill.span)
        assertEquals(Rank.CIVIL, flip.fill.fromRank); assertEquals(0f, flip.fill.mix, 0f)
        assertEquals(25, flip.xpGained) // 25 XP restants du niveau 9 déjà comptés, rien de plus à la bascule
        val fade = rank.frameAt(1150 + PbMotion.Color / 2L)
        assertTrue(fade.fill.mix in 0.05f..0.95f)
        val end = rank.frameAt(1451)
        assertEquals(10, end.fill.level); assertEquals(20, end.fill.into); assertEquals(45, end.xpGained); assertEquals(1f, end.fill.mix, 0f)
    }

    @Test fun bounceStartsAtEachFlipAndSettles() {
        assertEquals(1f, rank.frameAt(1149).bounceT, 0f)
        assertEquals(0f, rank.frameAt(1150).bounceT, 0f)
        assertEquals(1f, rank.frameAt(1150 + PbMotion.Bounce.toLong()).bounceT, 0f)
        val peak = rank.frameAt(1150 + PbMotion.Bounce / 2L)
        assertEquals(1.28f, peak.levelScale, 0.01f)
        assertEquals(1f, rank.frameAt(0).levelScale, 0.0001f)
    }

    @Test fun xpGainedIsMonotonicAndExactAtBothEnds_forEveryCase() {
        listOf(simple, rank, levels4, tl(XpPos(7, 140), XpPos(8, 25)), tl(XpPos(1, 0), XpPos(30, 400)), tl(XpPos(11, 20), XpPos(11, 20), null)).forEach { tl ->
            var previous = -1
            for (t in 0L..tl.totalMs + 50L step 8L) {
                val g = tl.frameAt(t).xpGained
                assertTrue("t=$t : $g < $previous", g >= previous)
                previous = g
            }
            val from = XpCurve.xpForLevel(tl.frameAt(0).fill.level) + tl.frameAt(0).fill.into
            val f = tl.finalFrame()
            assertEquals(XpCurve.xpForLevel(f.fill.level) + f.fill.into - from, f.xpGained)
            assertEquals(0, tl.frameAt(0).xpGained)
        }
    }

    @Test fun everyFrameDescribesOneLevel_forEveryCase() {
        listOf(simple, rank, levels4, tl(XpPos(7, 140), XpPos(8, 25)), tl(XpPos(1, 0), XpPos(30, 400)), tl(XpPos(49, 1000), XpPos(50, 0))).forEach { tl ->
            var level = tl.frameAt(0).fill.level
            for (t in 0L..tl.totalMs + 50L step 8L) {
                val f = tl.frameAt(t).fill
                assertTrue("t=$t : niveau ne recule pas", f.level >= level)
                level = f.level
                assertEquals("t=$t portée", XpPos(f.level, 0).span, f.span)
                assertEquals("t=$t forme = rang du niveau", Rank.of(f.level), f.shownRank)
                assertTrue("t=$t into dans la portée", f.into in 0..f.span)
                assertEquals("t=$t fraction ~ chiffres", f.into.toFloat() / f.span, f.fraction, 0.02f)
                if (f.mix == 1f) assertEquals("t=$t couleur = rang du niveau", f.shownRank, f.rank)
            }
            assertEquals(tl.finalFrame().fill.level, tl.frameAt(tl.totalMs + 500L).fill.level)
        }
    }

    @Test fun severalLevels_flipsAreOnePerLevel_andBarEndMatchesTheBudgetTable() {
        assertEquals(4, levels4.levelsCrossed)
        assertEquals(4, levels4.flips.size)
        assertEquals(flipsSorted(levels4), levels4.flips)
        // 5 → 9 : first fill = max(900 × (1 − 100/125), 300) = 300 ; dernière course = max(900 × 30/225, 300) = 300.
        assertEquals(PbMotion.ResultStart + XpTurns.barMs(4, 300, 300), levels4.barEnd)
        assertEquals(3700, levels4.barEnd)
        // Seule la DERNIÈRE bascule fond la couleur ; entre-temps chaque image est « posée » (mix = 1).
        levels4.flips.dropLast(1).forEach { assertEquals(1f, levels4.frameAt(it.toLong()).fill.mix, 0f) }
        assertEquals(0f, levels4.frameAt(levels4.flips.last().toLong()).fill.mix, 0f)
    }

    private fun flipsSorted(t: ResultTimeline) = t.flips.sorted()

    @Test fun noteFadesInAfterTheXpAndNeverBefore() {
        val noted = tl(XpPos(11, 20), XpPos(11, 20), null, 10, note = true)
        assertEquals(0, noted.barEnd - PbMotion.ResultStart) // rien à remplir : plafond atteint
        val start = noted.barEnd + PbMotion.ResultNoteGap
        assertEquals(0f, noted.frameAt(start - 1L).noteAlpha, 0f)
        assertTrue(noted.frameAt(start + 100L).noteAlpha in 0.1f..0.99f)
        assertEquals(1f, noted.frameAt(start + PbMotion.Fade.toLong()).noteAlpha, 0f)
        val withBar = tl(XpPos(11, 20), XpPos(11, 40), 5, 10, note = true)
        assertEquals(0f, withBar.frameAt(withBar.barEnd.toLong()).noteAlpha, 0f)
        assertEquals(1f, withBar.finalFrame().noteAlpha, 0f)
        assertFalse(simple.frameAt(5000).noteAlpha > 0f)
    }

    @Test fun capReachedHasNoMovementAndEndsQuickly() {
        val cap = tl(XpPos(11, 20), XpPos(11, 20), null, 10, note = true)
        listOf(0L, 600, 1200).forEach { assertEquals(0, cap.frameAt(it).xpGained); assertEquals(20, cap.frameAt(it).fill.into) }
        assertEquals(PbMotion.ResultStart + PbMotion.CountUp, maxOf(cap.totalMs - (PbMotion.ResultNoteGap + PbMotion.Fade), PbMotion.ResultStart + PbMotion.CountUp))
    }

    @Test fun totalDurationMatchesTheBudgetTableAndNeverDecreasesWithMoreLevels() {
        // Départ proche de la fin du niveau (première course = plancher), arrivée proche du début (dernière course = plancher).
        val totals = (1..12).map { n ->
            val from = XpPos(5, XpPos(5, 0).span - 5)
            val to = XpPos(5 + n, 5)
            ResultTimeline(ResultParams(from, to, 5, 10, false)).totalMs
        }
        listOf(1 to 1450, 2 to 2220, 3 to 2990, 4 to 3700, 6 to 3700, 10 to 3700).forEach { (n, expected) -> assertEquals("$n niveaux", expected, totals[n - 1]) }
        for (i in 1 until totals.size) assertTrue("${i + 1} niveaux : ${totals[i]} < ${totals[i - 1]}", totals[i] >= totals[i - 1])
    }

    @Test fun frenchFormatAtEveryFrame() {
        val big = tl(XpPos(1, 0), XpPos(40, 100)) // plus de 1 000 XP gagnés
        var sawGrouped = false
        for (t in 0L..big.totalMs step 40L) {
            val f = big.frameAt(t)
            val text = ResultText.summary(f.pushUps, f.xpGained)
            assertTrue(text.endsWith(" XP"))
            if (f.xpGained >= 1000) {
                sawGrouped = true
                assertTrue("espace insécable : $text", text.contains(FrNumber.format(f.xpGained)) && FrNumber.format(f.xpGained).contains(' '))
            }
        }
        assertTrue(sawGrouped)
    }

    @Test fun reducedOptionCoversTheNoteTexts() {
        assertEquals("Plafond du jour atteint", ResultText.note(XpReduction.CAP))
        assertEquals("XP réduite après 50 pompes", ResultText.note(XpReduction.TIER))
    }
}
