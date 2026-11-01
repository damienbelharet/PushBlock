package com.pushblock.app.parcours

import com.pushblock.app.ui.components.MotionSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** « Supprimer les animations » (`ANIMATOR_DURATION_SCALE` = 0) coupe toute animation : la règle de lecture du réglage système. */
class MotionTest {
    @Test fun durationScaleZeroMeansNoAnimation() {
        assertFalse(MotionSettings.enabled(0f))
        assertTrue(MotionSettings.enabled(1f))
        assertTrue(MotionSettings.enabled(0.5f))
        assertTrue(MotionSettings.enabled(10f))
    }
}
