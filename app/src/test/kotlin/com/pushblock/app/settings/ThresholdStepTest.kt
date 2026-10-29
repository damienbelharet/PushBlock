package com.pushblock.app.settings

import com.pushblock.app.ui.components.HoldRepeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Seuil par pas de 5 min (5 à 120) et rythme de la répétition d'un bouton maintenu. */
class ThresholdStepTest {
    @Test fun plusAndMinusStepByFive() {
        assertEquals(20, AppSettings.stepThreshold(15, 1))
        assertEquals(10, AppSettings.stepThreshold(15, -1))
    }

    @Test fun boundsAreRespected() {
        assertEquals(5, AppSettings.stepThreshold(5, -1))
        assertEquals(120, AppSettings.stepThreshold(120, 1))
        assertEquals(120, AppSettings.stepThreshold(118, 1))
    }

    @Test fun oldValuesSnapToTheNextMultiple() {
        assertEquals(10, AppSettings.stepThreshold(7, 1))
        assertEquals(5, AppSettings.stepThreshold(7, -1))
        assertEquals(15, AppSettings.stepThreshold(11, 1))
        assertEquals(10, AppSettings.stepThreshold(11, -1))
    }

    @Test fun fullRangeWalkedInFives() {
        var v = 5
        val seen = mutableListOf(v)
        while (v < 120) { v = AppSettings.stepThreshold(v, 1); seen += v }
        assertEquals((5..120 step 5).toList(), seen)
    }

    @Test fun holdRepeatWaitsHalfASecondThenAccelerates() {
        assertEquals(500L, HoldRepeat.delayMs(0))
        assertTrue(HoldRepeat.delayMs(1) < 500L)
        for (i in 1..30) assertTrue(HoldRepeat.delayMs(i + 1) <= HoldRepeat.delayMs(i))
        assertEquals(40L, HoldRepeat.delayMs(100)) // plancher
    }
}
