package com.pushblock.app.mouvement

import com.pushblock.app.ui.components.GaugeGlide
import com.pushblock.app.ui.components.GaugeShown
import com.pushblock.app.ui.theme.PbMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Glissements des valeurs qui changent : fonctions PURES du temps (départ, arrivée, instant de début, durée, courbe), testées à horloge figée. */
class GlideTest {
    @Test fun beforeStartItIsTheDepartureAndAfterTheEndTheArrival() {
        val g = FloatGlide(10f, 40f, start = 1_000, durationMs = 800)
        assertEquals(10f, g.at(0), 0f)
        assertEquals(10f, g.at(1_000), 0f)
        assertEquals(40f, g.at(1_800), 0f)
        assertEquals(40f, g.at(9_000), 0f)
    }

    @Test fun midWayFollowsTheDecelerateCurveExactly() {
        val g = FloatGlide(10f, 40f, 1_000, 800)
        for (t in listOf(1_100L, 1_200L, 1_400L, 1_700L)) {
            val p = PbMotion.Decelerate.transform((t - 1_000) / 800f)
            assertEquals("t=$t", 10f + 30f * p, g.at(t), 1e-4f)
        }
        // décélération : la première moitié du temps fait plus de la moitié du chemin
        assertTrue(g.at(1_400) > 25f)
    }

    @Test fun fillAtIsTheSameFunctionAndTheCurveCanOvershootForPop() {
        assertEquals(FloatGlide(0f, 1f, 0, 480, PbMotion.Pop).at(200), Fill.at(200, 0f, 1f, 0, 480, PbMotion.Pop), 0f)
        val max = (0..480 step 8).maxOf { Fill.at(it.toLong(), 0f, 1f, 0, 480, PbMotion.Pop) }
        assertTrue("Pop dépasse 1 : $max", max > 1f)
        assertEquals(1f, Fill.at(480, 0f, 1f, 0, 480, PbMotion.Pop), 0f)
    }

    @Test fun doneOnlyAtTheEnd() {
        val g = FloatGlide(0f, 1f, 100, 500)
        assertFalse(g.done(599))
        assertTrue(g.done(600))
    }

    @Test fun barAndNumberOfAGaugeGlideAdvanceTogether() {
        val g = GaugeGlide(GaugeShown(0.4f, 40f), GaugeShown(0.7f, 70f), start = 0, durationMs = 800)
        for (t in listOf(0L, 100L, 300L, 800L)) {
            val s = g.at(t)
            assertEquals("t=$t : même image", s.fraction * 100f, s.number, 1e-3f) // fraction = nombre / 100 à chaque image
        }
        assertEquals(GaugeShown(0.7f, 70f), g.at(800))
    }

    @Test fun reversedGlideGoesDownAndBackToItsStart() {
        val g = FloatGlide(70f, 40f, 0, 800)
        assertEquals(70f, g.at(0), 0f)
        assertTrue(g.at(200) < 70f && g.at(200) > 40f)
        assertEquals(40f, g.at(800), 0f)
    }
}
