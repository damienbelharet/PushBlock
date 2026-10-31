package com.pushblock.app.parcours

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.junit4.createComposeRule
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.MotionSettings
import com.pushblock.app.ui.components.ShownXpMemory
import com.pushblock.app.ui.components.rememberShownFraction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** « Supprimer les animations » (`ANIMATOR_DURATION_SCALE` = 0) coupe le remplissage des barres et des anneaux d'XP : les deux cas, en JVM. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MotionTest {
    @get:Rule val rule = createComposeRule()

    private fun run(motion: Boolean, target: Float, level: Int, memory: ShownXpMemory): List<Float> {
        val seen = mutableListOf<Float>()
        rule.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides motion) {
                val shown = rememberShownFraction(target, level, memory)
                SideEffect { seen += shown }
            }
        }
        rule.waitForIdle()
        return seen
    }

    @Test fun durationScaleZeroMeansNoAnimation() {
        assertFalse(MotionSettings.enabled(0f))
        assertTrue(MotionSettings.enabled(1f))
        assertTrue(MotionSettings.enabled(0.5f))
        assertTrue(MotionSettings.enabled(10f))
    }

    @Test fun withoutAnimationsTheBarShowsTheValueFromTheFirstFrame() {
        val memory = ShownXpMemory()
        val seen = run(motion = false, target = 0.5f, level = 3, memory)
        assertEquals(0.5f, seen.first(), 0f)
        assertTrue(seen.all { it == 0.5f })
        assertEquals(0.5f, memory.fraction, 0f)
        assertEquals(3, memory.level)
    }

    @Test fun withAnimationsTheFirstDisplayFillsFromZero() {
        val memory = ShownXpMemory()
        val seen = run(motion = true, target = 0.5f, level = 3, memory)
        assertEquals(0f, seen.first(), 0f)
        assertEquals(0.5f, seen.last(), 0.001f)
        assertTrue("remplissage progressif : ${seen.size} valeurs", seen.size > 3)
        assertEquals(seen, seen.sorted()) // jamais en arrière
        assertEquals(0.5f, memory.fraction, 0f)
    }

    @Test fun theNextVisitStartsFromThePreviousValueNotFromZero() {
        val memory = ShownXpMemory().apply { level = 3; fraction = 0.2f }
        val seen = run(motion = true, target = 0.6f, level = 3, memory)
        assertEquals(0.2f, seen.first(), 0f)
        assertEquals(0.6f, seen.last(), 0.001f)
    }

    @Test fun aNewLevelRestartsTheBarFromZero() {
        val memory = ShownXpMemory().apply { level = 2; fraction = 0.9f }
        val seen = run(motion = true, target = 0.1f, level = 3, memory)
        assertEquals(0f, seen.first(), 0f)
        assertEquals(0.1f, seen.last(), 0.001f)
    }

    @Test fun withoutAnimationsAnUpdateIsImmediate() {
        val memory = ShownXpMemory().apply { level = 3; fraction = 0.2f }
        val seen = run(motion = false, target = 0.6f, level = 3, memory)
        assertTrue(seen.all { it == 0.6f })
    }
}
