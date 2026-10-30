package com.pushblock.app.geometry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** Géométrie des formes (cookie, trèfle) : nombre de points, rayon, nombre de lobes. */
class RadialShapeTest {
    private fun radii(w: Float, h: Float, lobes: Int, amp: Float, steps: Int = 360) =
        RadialShape.points(w, h, lobes, amp, steps).map { (x, y) -> hypot(x - w / 2f, y - h / 2f) }

    @Test fun point_count_and_closed_contour() {
        val pts = RadialShape.points(100f, 100f, 9, 0.06f, steps = 240)
        assertEquals(241, pts.size)
        assertEquals(pts.first().first, pts.last().first, 1e-3f)
        assertEquals(pts.first().second, pts.last().second, 1e-3f)
        assertEquals(361, RadialShape.points(100f, 100f, 4, 0.14f, steps = 360).size)
    }

    @Test fun radius_stays_between_base_times_one_minus_and_plus_amplitude() {
        for ((lobes, amp) in listOf(9 to 0.06f, 4 to 0.14f, 12 to 0.07f)) {
            val base = RadialShape.baseRadius(104f, 104f, amp)
            val r = radii(104f, 104f, lobes, amp)
            assertEquals(base * (1 + amp), r.max(), 0.05f)
            assertEquals(base * (1 - amp), r.min(), 0.05f)
            // Les sommets restent dans la zone dessinée.
            assertTrue(r.max() <= 52f + 0.05f)
        }
    }

    @Test fun number_of_lobes_matches() {
        for ((lobes, amp) in listOf(9 to 0.06f, 4 to 0.14f, 12 to 0.07f)) {
            val r = radii(200f, 200f, lobes, amp, steps = 720).dropLast(1)
            val peaks = r.indices.count { i -> r[i] > r[(i + r.size - 1) % r.size] && r[i] >= r[(i + 1) % r.size] && r[i] > 100f / (1 + amp) }
            assertEquals("lobes=$lobes", lobes, peaks)
        }
    }

    @Test fun uses_the_smaller_side_and_is_centered() {
        val pts = RadialShape.points(200f, 100f, 9, 0.06f)
        assertEquals(100f, pts.map { it.first }.average().toFloat(), 1f)
        assertEquals(50f, pts.map { it.second }.average().toFloat(), 1f)
        assertTrue(pts.all { it.second in 0f..100f })
    }

    @Test fun flat_shape_is_a_circle() {
        val r = radii(80f, 80f, 9, 0f)
        assertTrue(r.max() - r.min() < 1e-3f)
    }
}
