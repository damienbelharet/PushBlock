package com.pushblock.app.levelup

import com.pushblock.app.ui.theme.PbMotion
import com.pushblock.app.xp.Rank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Valeurs clés des cadres aux instants de la spec (horloge figée : on appelle directement `LevelUpFrames.at`). */
class LevelUpFrameTest {
    private val h = 997f
    private fun at(tl: LevelUpTimeline, t: Long) = LevelUpFrames.at(tl, t, h)
    private val normal = LevelUpTimeline(7, 8)
    private val rank = LevelUpTimeline(9, 10) // changement de rang à t = 1450

    @Test fun atZeroNothingIsVisibleExceptTheScrimStarting() {
        val f = at(normal, 0)
        assertEquals(0f, f.scrimAlpha, 0f); assertEquals(0f, f.titleAlpha, 0f); assertEquals(0f, f.badgeScale, 0f)
        assertFalse(f.ctaActive)
        assertEquals(1f, at(normal, 220).scrimAlpha, 1e-4f)
    }

    @Test fun at60TheTitleStartsCenteredAtHalfScale() {
        val f = at(normal, 60)
        assertEquals(0.5f, f.titleScale, 1e-4f); assertEquals(0f, f.titleAlpha, 0f)
        assertEquals(0.44f * h, f.titleTopDp, 1e-3f)
        val later = at(normal, 60 + 420)
        assertEquals(1f, later.titleScale, 1e-4f); assertEquals(1f, later.titleAlpha, 1e-4f)
    }

    @Test fun at800TheTitleLeavesTheCenterAndBadgeAndChevronsStart() {
        val f = at(normal, 800)
        assertEquals(1f, f.titleScale, 1e-3f); assertEquals(0.44f * h, f.titleTopDp, 1e-3f)
        assertEquals(0f, f.badgeScale, 0f); assertEquals(0f, f.bandAlpha, 0f)
        assertEquals(LevelUpFrame.RING_ALPHA, f.ringEntryAlpha, 1e-4f)
        assertEquals(LevelUpFrame.RING_FROM, f.ringEntryScale, 1e-4f)
        val up = at(normal, 800 + 420)
        assertEquals(150f, up.titleTopDp, 1e-3f); assertEquals(0.92f, up.titleScale, 1e-3f)
        assertEquals(1f, up.badgeScale, 0.02f) // fin du pop (480 ms) : proche de 1
        assertEquals(LevelUpFrame.BAND_ALPHA, at(normal, 800 + 300).bandAlpha, 1e-4f)
        assertEquals(0f, at(normal, 800 + 900).ringEntryAlpha, 0f)
    }

    @Test fun at1450TheLevelChangesAndTheNumberBounces() {
        assertEquals(7, at(normal, 1449).numberLevel); assertEquals(8, at(normal, 1450).numberLevel)
        assertEquals(1f, at(normal, 1450).numberScale, 1e-4f)
        assertTrue(at(normal, 1450 + 150).numberScale > 1.2f)
        assertEquals(1f, at(normal, 1450 + 380).numberScale, 1e-4f)
    }

    @Test fun rankChangeAtPlus380TheNewShapeIsLockedAndDimmed() {
        val f = at(rank, 1450 + 380)
        assertEquals(Rank.ATHLETE, f.shapeRank)
        assertFalse(f.numberVisible); assertTrue(f.lockVisible)
        assertEquals(0.3f, f.shapeScale, 1e-3f); assertEquals(0f, f.shapeAlpha, 1e-3f)
        assertEquals(Rank.CIVIL, f.colorTo) // les couleurs ne basculent qu'au déverrouillage
        assertEquals(LevelUpFrame.HALO_ALPHA, f.haloAlpha, 1e-4f)
        val later = at(rank, 1450 + 380 + 450)
        assertEquals(LevelUpFrame.FILL_ALPHA_LOCKED, later.fillAlpha, 1e-3f)
        assertEquals(LevelUpFrame.HALO_ALPHA_LOCKED, later.haloAlpha, 1e-3f)
        assertEquals(1f, later.shapeScale, 0.02f); assertEquals(1f, later.shapeAlpha, 1e-4f)
    }

    @Test fun oldShapeLeavesDuringTheFirst360ms() {
        assertEquals(1f, at(rank, 1450).shapeScale, 0f)
        val f = at(rank, 1450 + 360)
        assertEquals(0.3f, f.shapeScale, 1e-3f); assertEquals(-30f, f.shapeRotationDeg, 1e-3f); assertEquals(0f, f.shapeAlpha, 1e-3f)
        assertEquals(Rank.CIVIL, f.shapeRank)
    }

    @Test fun lockShakesBetweenMinusAndPlusTwelve() {
        val angles = (0..420 step 10).map { LevelUpFrames.shake(it.toLong()) }
        assertEquals(0f, angles.first(), 1e-4f); assertEquals(0f, angles.last(), 1e-4f)
        assertEquals(-12f, angles.min(), 0.2f); assertEquals(12f, angles.max(), 0.2f)
        // en boucle
        assertEquals(at(rank, 1450 + 500).lockRotationDeg, at(rank, 1450 + 500 + 420).lockRotationDeg, 1e-3f)
    }

    @Test fun rankChangeAtPlus1150TheLockFliesAwayAndColorsSwitch() {
        val f = at(rank, 1450 + 1150)
        assertEquals(Rank.CIVIL, f.colorFrom); assertEquals(Rank.ATHLETE, f.colorTo); assertEquals(0f, f.colorMix, 1e-4f)
        assertEquals(1f, at(rank, 1450 + 1150 + 300).colorMix, 1e-4f)
        assertEquals(LevelUpFrame.RING_ALPHA, f.ringFlashAlpha, 1e-4f)
        assertTrue(f.numberVisible); assertTrue(f.lockVisible)
        assertEquals(1f, f.lockAlpha, 1e-4f)
        val gone = at(rank, 1450 + 1150 + 420)
        assertEquals(0f, gone.lockAlpha, 1e-3f); assertEquals(-30f, gone.lockOffsetYDp, 1e-3f); assertEquals(1.6f, gone.lockScale, 1e-3f)
        assertEquals(20f, gone.lockRotationDeg, 1e-3f)
        assertEquals(LevelUpFrame.FILL_ALPHA_LOCKED, f.fillAlpha, 1e-3f)
        assertEquals(1f, at(rank, 1450 + 1150 + 450).fillAlpha, 1e-3f)
        assertTrue(at(rank, 1450 + 1150 + 200).shapeScale > 1.1f) // pop 1 → 1,16 → 1
        assertEquals(1f, at(rank, 1450 + 1150 + 520).shapeScale, 1e-3f)
        assertEquals(0f, at(rank, 1450 + 1150 + 700).ringFlashAlpha, 1e-4f)
        // le chiffre réapparaît avec son rebond
        assertTrue(at(rank, 1450 + 1150 + 150).numberScale > 1.2f)
    }

    @Test fun rankChangeAtPlus1650TheRankTextAppears() {
        assertEquals(0f, at(rank, 1450 + 1650).rankTextAlpha, 0f)
        assertEquals(14f, at(rank, 1450 + 1650).rankTextOffsetYDp, 1e-4f)
        val f = at(rank, 1450 + 1650 + 420)
        assertEquals(1f, f.rankTextAlpha, 1e-4f); assertEquals(0f, f.rankTextOffsetYDp, 1e-4f)
        assertFalse(at(rank, 1450 + 1649).lockAlpha == 0f && !at(rank, 1450 + 1649).lockVisible)
        assertFalse(at(rank, 1450 + 1650).lockVisible)
    }

    @Test fun noRankTextWithoutRankChange() {
        assertEquals(0f, LevelUpFrames.final(normal, h).rankTextAlpha, 0f)
        assertEquals(1f, LevelUpFrames.final(rank, h).rankTextAlpha, 0f)
    }

    @Test fun ctaAppearsAtEndPlus150() {
        assertFalse(at(normal, normal.ctaAtMs - 1).ctaActive)
        val f = at(normal, normal.ctaAtMs)
        assertTrue(f.ctaActive); assertEquals(0f, f.ctaAlpha, 0f); assertEquals(20f, f.ctaOffsetYDp, 1e-4f)
        val g = at(normal, normal.endMs)
        assertEquals(1f, g.ctaAlpha, 1e-4f); assertEquals(0f, g.ctaOffsetYDp, 1e-4f); assertTrue(g.done)
    }

    @Test fun finalStateIsTheSameWhateverTheTimeAfterTheEnd() {
        listOf(7 to 8, 6 to 9, 9 to 10, 8 to 11, 1 to 50, 49 to 50).forEach { (a, b) ->
            val tl = LevelUpTimeline(a, b)
            val end = LevelUpFrames.at(tl, tl.endMs + 5000, h, animateChevrons = false)
            assertEquals("$a→$b", LevelUpFrames.final(tl, h), end)
            val f = LevelUpFrames.final(tl, h)
            assertEquals(b, f.numberLevel); assertEquals(Rank.of(b), f.shapeRank); assertEquals(Rank.of(b), f.colorTo)
            assertEquals(150f, f.titleTopDp, 0f); assertEquals(0.92f, f.titleScale, 1e-3f)
            assertEquals(LevelUpFrame.HALO_ALPHA, f.haloAlpha, 0f); assertEquals(1f, f.fillAlpha, 0f)
            assertTrue(f.numberVisible); assertFalse(f.lockVisible); assertTrue(f.done); assertTrue(f.ctaActive)
            assertEquals(0f, f.chevronShiftDp, 0f)
        }
    }

    @Test fun chevronsScrollSeamlesslyAtTheMockupSpeed() {
        val speed = LevelUpFrame.CHEVRON_SPEED_DP_PER_S
        assertEquals(320f, speed, 1e-3f)
        val a = at(normal, 1000).chevronShiftDp; val b = at(normal, 1010).chevronShiftDp
        assertEquals(speed * 0.010f, b - a, 1e-2f)
        // le motif revient à lui-même à chaque période (40 dp = 125 ms) : pas de saut
        val period = 125L
        assertEquals(0f, at(normal, 800 + period).chevronShiftDp.let { minOf(it, 40f - it) }, 1e-2f)
        // prisme : période de 4 chevrons (500 ms)
        val g = LevelUpTimeline(49, 50)
        assertEquals(160f, LevelUpFrame.chevronPeriodDp(true), 0f)
        assertTrue(LevelUpFrames.at(g, 3000, h).chevronShiftDp < 160f)
    }

    @Test fun titleStaysFlatWhenScreenIsShorter() {
        assertEquals(0.44f * 700f, LevelUpFrames.at(normal, 100, 700f).titleTopDp, 1e-3f)
        assertEquals(PbMotion.Glide.transform(1f), 1f, 1e-4f)
    }
}
