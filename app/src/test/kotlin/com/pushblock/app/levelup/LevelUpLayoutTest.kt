package com.pushblock.app.levelup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Placement vertical : rien ne bouge sur l'écran de référence tant que ça tient ; sinon le bloc du badge remonte, puis la pile se compresse. */
class LevelUpLayoutTest {
    @Test fun referenceScreenKeepsTheSpecPositionsWhenTheTextFits() {
        val p = LevelUpLayout.compute(997f, 138f) // texte de rang à ×1,0 (puce + nom + phrase)
        assertEquals(1f, p.scale, 0f); assertEquals(0f, p.shiftDp, 0f)
        assertEquals(300f, p.badgeTopDp, 0f); assertEquals(560f, p.rankTextTopDp, 0f); assertEquals(150f, p.titleTopDp, 0f)
        assertEquals(98f, p.bandTopDp, 0f); assertEquals(226f, p.bandBottomDp, 0f)
        assertEquals(901f, p.ctaTopDp, 0f)
        assertTrue(p.fits)
    }

    @Test fun noRankTextNeverMovesAnythingOnTheReferenceScreen() {
        val p = LevelUpLayout.compute(997f, 0f)
        assertEquals(1f, p.scale, 0f); assertEquals(0f, p.shiftDp, 0f); assertTrue(p.fits)
    }

    @Test fun tallRankTextMakesTheBadgeBlockRiseBeforeAnythingElse() {
        // 560 + 360 + 16 = 936 > 901 : il manque 35 dp, la remontée possible est de 40 dp
        val p = LevelUpLayout.compute(997f, 360f)
        assertEquals(35f, p.shiftDp, 0.01f); assertEquals(1f, p.scale, 0f)
        assertEquals(265f, p.badgeTopDp, 0.01f); assertEquals(525f, p.rankTextTopDp, 0.01f)
        assertTrue(p.fits)
        assertTrue("le badge reste sous la bande du bas", p.badgeTopDp >= LevelUpLayout.BAND_BOTTOM + LevelUpLayout.BAND_HEIGHT)
        assertEquals(901f - 16f, p.contentBottomDp, 0.01f)
    }

    @Test fun veryTallRankTextCompressesTheStackAfterTheMaxRise() {
        val p = LevelUpLayout.compute(997f, 420f)
        assertEquals(40f, p.shiftDp, 0.01f)
        assertTrue(p.scale < 1f)
        assertTrue(p.fits)
        assertTrue(p.contentBottomDp + LevelUpLayout.MIN_GAP <= p.ctaTopDp + 0.01f)
    }

    @Test fun shortScreen_360x740_atNormalAndLargeFont_fitsWithoutOverlap() {
        for (block in listOf(138f, 200f)) {
            val p = LevelUpLayout.compute(740f, block)
            assertTrue("bloc $block dp : $p", p.fits)
            assertTrue(p.badgeTopDp + p.badgeSizeDp <= p.rankTextTopDp)
            assertTrue(p.rankTextTopDp + block + LevelUpLayout.MIN_GAP <= p.ctaTopDp + 0.01f)
        }
    }

    @Test fun haloFadeRadiusFollowsTheMockupGradient() {
        // radial-gradient circle (farthest-corner) sur un élément de 340 dp, extinction à 62 % : 0,62 × 170 × √2
        assertEquals(149.06f, LevelUpLayout.haloFadeRadiusDp(200f), 0.05f)
    }
}
