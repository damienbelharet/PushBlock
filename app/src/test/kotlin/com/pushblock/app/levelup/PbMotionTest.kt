package com.pushblock.app.levelup

import com.pushblock.app.ui.theme.PbMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PbMotionTest {
    private val all = listOf(PbMotion.Pop, PbMotion.PopSoft, PbMotion.Glide, PbMotion.In, PbMotion.Out, PbMotion.Linear, PbMotion.Ease, PbMotion.InOut)

    @Test fun everyCurveStartsAtZeroAndEndsAtOne() {
        all.forEach {
            assertEquals(0f, it.transform(0f), 1e-4f)
            assertEquals(1f, it.transform(1f), 1e-4f)
        }
    }

    @Test fun popCurvesOvershootAndOthersDoNot() {
        assertTrue(PbMotion.Pop.transform(0.5f) > 1f)
        assertTrue(PbMotion.PopSoft.transform(0.5f) > 1f)
        assertTrue(PbMotion.Pop.transform(0.5f) > PbMotion.PopSoft.transform(0.5f)) // 1,6 dépasse plus que 1,5
        listOf(PbMotion.Glide, PbMotion.In, PbMotion.Out, PbMotion.Ease, PbMotion.InOut).forEach { c ->
            (1..99).forEach { i -> assertTrue(c.transform(i / 100f) <= 1.0001f) }
        }
    }

    @Test fun linearIsLinear() {
        (0..10).forEach { assertEquals(it / 10f, PbMotion.Linear.transform(it / 10f), 1e-6f) }
    }

    @Test fun inIsSlowAtStartAndOutIsFastAtStart() {
        assertTrue(PbMotion.In.transform(0.3f) < 0.3f)
        assertTrue(PbMotion.Out.transform(0.3f) > 0.3f)
    }

    @Test fun progressIsClampedAndPassesThroughTheCurve() {
        assertEquals(0f, PbMotion.progress(50, 100, 200), 0f)
        assertEquals(1f, PbMotion.progress(500, 100, 200), 0f)
        assertEquals(0.5f, PbMotion.progress(200, 100, 200), 1e-6f)
        assertEquals(PbMotion.Out.transform(0.5f), PbMotion.progress(200, 100, 200, PbMotion.Out), 1e-6f)
    }

    @Test fun namedDurationsAreTheValuesOfTheMockupCode() {
        assertEquals(listOf(220, 200, 420, 480, 520, 380, 360, 900, 700, 300, 400, 450, 420, 420, 420, 300, 1400),
            listOf(PbMotion.Scrim, PbMotion.Fade, PbMotion.PopTitle, PbMotion.PopBadge, PbMotion.PopUnlock, PbMotion.Bounce, PbMotion.Exit,
                PbMotion.RingEntry, PbMotion.RingFlash, PbMotion.Color, PbMotion.Halo, PbMotion.ShapeFade, PbMotion.Shake, PbMotion.LockGone,
                PbMotion.RankText, PbMotion.Cta, PbMotion.ChevronCycle))
    }
}
