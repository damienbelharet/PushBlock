package com.pushblock.app.mouvement

import androidx.compose.ui.graphics.Color
import com.pushblock.app.journey.ParcoursRow
import com.pushblock.app.journey.ParcoursRows
import com.pushblock.app.parcours.xpAt
import com.pushblock.app.ui.components.RankBarStyle
import com.pushblock.app.ui.theme.PbMotion
import com.pushblock.app.xp.Rank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chronologie pure du remplissage d'XP (docs/PLAN_mouvement.md §3.3) : tout est évalué à horloge figée, sans Compose. */
class XpFillTest {
    @Test fun sameLevelFillsFromTheSeenValueToTheNewOneWithDecelerate() {
        val tl = XpFillTimeline(XpPos(10, 50), XpPos(10, 175))
        assertEquals(PbMotion.XpFill, tl.totalMs)
        val start = tl.frameAt(0)
        val mid = tl.frameAt(PbMotion.XpFill / 2L)
        val end = tl.frameAt(PbMotion.XpFill.toLong())
        assertEquals(50, start.into)
        assertEquals(175, end.into)
        assertEquals(XpPos(10, 175).fraction, end.fraction, 0f)
        assertTrue("milieu entre les deux : ${mid.into}", mid.into in 51..174)
        // Décélération : plus de la moitié du chemin à mi-temps.
        assertTrue(mid.into > (50 + 175) / 2)
        assertEquals(10, mid.level)
    }

    @Test fun nothingToAnimateWhenNothingIsRememberedOrTheRememberedValueIsAbove() {
        assertEquals(0, XpFillTimeline(null, XpPos(3, 40)).totalMs)
        assertEquals(0, XpFillTimeline(XpPos(12, 100), XpPos(1, 0)).totalMs)
        assertEquals(0, XpFillTimeline(XpPos(10, 175), XpPos(10, 175)).totalMs)
        assertEquals(40, XpFillTimeline(null, XpPos(3, 40)).frameAt(0).into)
    }

    @Test fun aNewLevelFillsToTheEndPausesThenRestartsFromZero() {
        // Niveau 9 → 10 : span 9 = 225, span 10 = 250.
        val tl = XpFillTimeline(XpPos(9, 200), XpPos(10, 20))
        val firstMs = (PbMotion.XpFill * (1f - 200f / 225f)).toInt().coerceAtLeast(PbMotion.XpFillMin)
        val a = tl.frameAt(0)
        assertEquals(9, a.level); assertEquals(200, a.into); assertEquals(225, a.span)
        val full = tl.frameAt(firstMs.toLong())
        assertEquals(9, full.level); assertEquals(1f, full.fraction, 0f); assertEquals(225, full.into)
        // Pendant la pause : barre pleine, niveau d'origine.
        val pause = tl.frameAt(firstMs + PbMotion.XpWrap / 2L)
        assertEquals(1f, pause.fraction, 0f); assertEquals(9, pause.level)
        // Après la pause : niveau 10 et 250 XP de portée, la barre repart de 0.
        val restart = tl.frameAt(firstMs + PbMotion.XpWrap + 1L)
        assertEquals(10, restart.level); assertEquals(250, restart.span); assertTrue(restart.fraction < 0.05f)
        val end = tl.frameAt(tl.totalMs.toLong())
        assertEquals(10, end.level); assertEquals(20, end.into); assertEquals(XpPos(10, 20).fraction, end.fraction, 0f)
    }

    @Test fun theRankColourStaysOldWhileTheBarFinishesThenFadesOver300msWhenItRestartsFromZero() {
        val tl = XpFillTimeline(XpPos(2, 40), XpPos(3, 5)) // Doomscroller → PNJ
        val firstMs = (PbMotion.XpFill * (1f - XpPos(2, 40).fraction)).toInt().coerceAtLeast(PbMotion.XpFillMin).toLong()
        val flip = firstMs + PbMotion.XpWrap
        // Barre pleine, pause comprise : tout reste « Doomscroller · niveau 2 », couleur blanche.
        listOf(firstMs - 1, firstMs, firstMs + PbMotion.XpWrap / 2, flip - 1).forEach { t ->
            val f = tl.frameAt(t)
            assertEquals("t=$t", Rank.DOOMSCROLLER, f.rank); assertEquals(Rank.DOOMSCROLLER, f.shownRank); assertEquals(2, f.level); assertEquals(1f, f.mix, 0f)
        }
        // À l'instant où la barre repart de 0 : niveau, forme et chiffres basculent ensemble, la couleur commence son fondu.
        val at = tl.frameAt(flip)
        assertEquals(3, at.level); assertEquals(Rank.PNJ, at.shownRank); assertEquals(0, at.into); assertEquals(0f, at.mix, 0f)
        val fading = tl.frameAt(flip + PbMotion.Color / 2L)
        assertEquals(Rank.PNJ, fading.rank); assertEquals(Rank.DOOMSCROLLER, fading.fromRank)
        assertTrue(fading.mix in 0.05f..0.95f)
        assertEquals(1f, tl.frameAt(flip + PbMotion.Color + 1L).mix, 0f)
    }

    /** Règle de cohérence : à CHAQUE image, niveau, portée, rang de la forme et chiffres décrivent le même niveau ; un seul basculement, jamais de retour. */
    @Test fun everyFrameDescribesOneAndTheSameLevel() {
        listOf(
            XpPos(9, 200) to XpPos(10, 20), XpPos(2, 40) to XpPos(3, 5), XpPos(5, 100) to XpPos(6, 20), XpPos(7, 10) to XpPos(8, 5),
            XpPos(49, 1000) to XpPos(50, 0), XpPos(10, 50) to XpPos(10, 175), XpPos(5, 120) to XpPos(7, 30),
        ).forEach { (a, b) ->
            val tl = XpFillTimeline(a, b, 10.5f, 14.5f)
            var flipped = false
            var previousFraction = -1f
            for (t in 0L..tl.totalMs + 100L step 16L) {
                val f = tl.frameAt(t)
                val ctx = "$a → $b t=$t"
                assertTrue("$ctx : niveau affiché ∈ {départ, arrivée}", f.level == tl.from.level || f.level == b.level)
                assertEquals("$ctx : portée = celle du niveau affiché", XpPos(f.level, 0).span, f.span)
                assertEquals("$ctx : forme = rang du niveau affiché", Rank.of(f.level), f.shownRank)
                assertTrue("$ctx : into ∈ [0, portée]", f.into in 0..f.span)
                assertEquals("$ctx : fraction cohérente avec les chiffres", f.into.toFloat() / f.span, f.fraction, 0.012f)
                val nowOnNew = f.level == b.level && tl.from.level != b.level
                if (nowOnNew) {
                    if (!flipped) assertTrue("$ctx : la barre repart de 0 à la bascule (${f.fraction})", f.fraction < 0.05f)
                    flipped = true
                    assertEquals("$ctx : couleur cible = rang du niveau affiché", Rank.of(f.level), f.rank)
                    assertEquals("$ctx : couleur d'origine = ancien rang", Rank.of(tl.from.level), f.fromRank)
                } else {
                    assertTrue("$ctx : jamais de retour au niveau précédent", !flipped)
                    // Avant la bascule : couleur = rang du niveau affiché, sans aucun fondu en cours.
                    assertEquals("$ctx", f.shownRank, f.rank); assertEquals("$ctx", f.shownRank, f.fromRank); assertEquals("$ctx", 1f, f.mix, 0f)
                }
                if (!flipped || f.fraction < 0.05f) Unit else assertTrue("$ctx : la barre ne recule pas", f.fraction >= previousFraction - 0.0001f)
                previousFraction = f.fraction
            }
            assertEquals("$a → $b : image finale", b.level, tl.frameAt(tl.totalMs + 1000L).level)
        }
    }

    @Test fun theRankDoesNotChangeInsideARank() {
        val tl = XpFillTimeline(XpPos(7, 10), XpPos(8, 5)) // Civil → Civil
        assertEquals(Rank.CIVIL, tl.frameAt(0).rank)
        assertEquals(Rank.CIVIL, tl.frameAt(tl.totalMs.toLong()).rank)
    }

    @Test fun theRailMovesWithTheBarOnALevelChangeOnly() {
        val moving = XpFillTimeline(XpPos(9, 200), XpPos(10, 20), railFrom = 20.5f, railTo = 24.5f)
        assertEquals(20.5f, moving.frameAt(0).rail, 0f)
        assertEquals(24.5f, moving.frameAt(moving.totalMs.toLong()).rail, 0f)
        assertTrue(moving.frameAt(moving.totalMs.toLong()).rail >= moving.frameAt(moving.totalMs / 2L).rail)
        val still = XpFillTimeline(XpPos(10, 50), XpPos(10, 175), railFrom = 24.5f, railTo = 24.5f)
        assertEquals(24.5f, still.frameAt(0).rail, 0f)
        assertEquals(24.5f, still.frameAt(500).rail, 0f)
    }

    @Test fun theRailDurationIsBoundedByTheTokens() {
        val far = XpFillTimeline(XpPos(1, 0), XpPos(40, 0), railFrom = 0.5f, railTo = 60.5f)
        assertTrue(far.totalMs >= PbMotion.XpFill) // 60 lignes × 40 ms = 2 400 ms, borné à 1 400 ms
        val near = XpFillTimeline(XpPos(9, 200), XpPos(10, 20), railFrom = 20.5f, railTo = 21.5f)
        assertTrue(near.totalMs > 0)
    }

    @Test fun countIsExactAtBothEnds() {
        assertEquals(0, Count.value(0, 175, 0f)); assertEquals(175, Count.value(0, 175, 1f)); assertEquals(88, Count.value(0, 175, 0.5f))
        assertEquals(175, Count.value(50, 175, 1.2f))
    }

    @Test fun finalFrameOfAnyTimelineIsThePosedFrame() {
        listOf(XpPos(9, 200) to XpPos(10, 20), XpPos(10, 50) to XpPos(10, 175), XpPos(1, 0) to XpPos(5, 99)).forEach { (a, b) ->
            val tl = XpFillTimeline(a, b, 1f, 9f)
            val end = tl.frameAt(tl.totalMs + 1000L)
            assertEquals(XpFillFrame.posed(b, 9f).copy(fromRank = Rank.of(a.level)), end.copy(mix = 1f))
        }
    }

    // --- Couleurs de rang ---

    @Test fun barColoursFollowTheRankTable() {
        val expected = mapOf(
            Rank.DOOMSCROLLER to 0xFFFFFFFF, Rank.PNJ to 0xFF8FD8A0, Rank.CIVIL to 0xFFA8C7FA, Rank.ATHLETE to 0xFF6FD8E8,
            Rank.MACHINE to 0xFFCDB4FF, Rank.MASTER to 0xFFFFB2BC, Rank.LEGENDE to 0xFFF6C944,
        )
        expected.forEach { (rank, argb) -> assertEquals(rank.title, listOf(Color(argb)), RankBarStyle.colors(rank)) }
        assertEquals(listOf(0xFFA8C7FA, 0xFFCDB4FF, 0xFFFFB2BC, 0xFFF6C944).map { Color(it) }, RankBarStyle.colors(Rank.GIGACHAD))
    }

    @Test fun doomscrollerBarIsWhiteWhileItsShapeStaysGrey() {
        assertEquals(Color.White, RankBarStyle.solid(Rank.DOOMSCROLLER))
        assertEquals(0xFFC4C7C5, Rank.DOOMSCROLLER.colorArgb)
        assertNotEquals(Color(Rank.DOOMSCROLLER.colorArgb), RankBarStyle.solid(Rank.DOOMSCROLLER))
    }

    @Test fun colourFadeBlendsSolidsAndSwitchesAtHalfWithAPrism() {
        assertEquals(RankBarStyle.colors(Rank.PNJ), RankBarStyle.colorsAt(Rank.DOOMSCROLLER, Rank.PNJ, 1f))
        assertEquals(RankBarStyle.colors(Rank.DOOMSCROLLER), RankBarStyle.colorsAt(Rank.DOOMSCROLLER, Rank.PNJ, 0f))
        assertEquals(1, RankBarStyle.colorsAt(Rank.DOOMSCROLLER, Rank.PNJ, 0.5f).size)
        assertEquals(RankBarStyle.colors(Rank.LEGENDE), RankBarStyle.colorsAt(Rank.LEGENDE, Rank.GIGACHAD, 0.4f))
        assertEquals(RankBarStyle.colors(Rank.GIGACHAD), RankBarStyle.colorsAt(Rank.LEGENDE, Rank.GIGACHAD, 0.6f))
    }

    // --- Rail ---

    @Test fun everyRailSegmentTakesTheRankOfItsOwnLevel() {
        val rows = ParcoursRows.build(xpAt(12, 0))
        rows.forEach { row ->
            val expected = if (row == ParcoursRow.Finale) Rank.GIGACHAD else Rank.of(ParcoursRows.levelOf(row))
            assertEquals(row.key, expected, ParcoursRows.rankOf(row))
        }
        assertEquals(Rank.DOOMSCROLLER, ParcoursRows.rankOf(ParcoursRow.Level(2)))
        assertEquals(Rank.PNJ, ParcoursRows.rankOf(ParcoursRow.Level(4)))
        assertEquals(Rank.PNJ, ParcoursRows.rankOf(ParcoursRow.Reward(5)))
        assertEquals(Rank.CIVIL, ParcoursRows.rankOf(ParcoursRow.Level(8)))
        assertEquals(Rank.ATHLETE, ParcoursRows.rankOf(ParcoursRow.Arena(Rank.ATHLETE)))
        assertEquals(Rank.ATHLETE, ParcoursRows.rankOf(ParcoursRow.Reward(10)))
    }

    @Test fun railPositionAtTheCurrentLevelEqualsThePlayerPosition() {
        listOf(1, 2, 5, 9, 10, 12, 20, 49).forEach { level ->
            val xp = xpAt(level, 3)
            val rows = ParcoursRows.build(xp)
            assertEquals("niveau $level", ParcoursRows.railPosition(rows, xp), ParcoursRows.railPositionAt(rows, level), 0f)
        }
        val xp50 = xpAt(50, 0); val rows50 = ParcoursRows.build(xp50)
        assertEquals(ParcoursRows.railPosition(rows50, xp50), ParcoursRows.railPositionAt(rows50, 50), 0f)
        assertEquals(ParcoursRows.railPositionAt(rows50, 50), ParcoursRows.railPositionAt(rows50, 80), 0f)
    }

    @Test fun railPositionsIncreaseWithTheLevel() {
        val rows = ParcoursRows.build(xpAt(30, 0))
        val pos = (1..50).map { ParcoursRows.railPositionAt(rows, it) }
        assertEquals(pos, pos.sorted())
        assertEquals(pos.size, pos.toSet().size)
    }
}
