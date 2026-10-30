package com.pushblock.app.pushup

import org.junit.Test
import org.junit.Assert.assertEquals

class FrontDisplayCountTest {
    @Test fun `pendant la calibration chaque pompe faite s'affiche`() {
        assertEquals(0, FrontState(stage = FrontStage.CALIBRATING, calibrationRepsDone = 0).displayCount)
        assertEquals(1, FrontState(stage = FrontStage.CALIBRATING, calibrationRepsDone = 1).displayCount)
        assertEquals(2, FrontState(stage = FrontStage.CALIBRATING, calibrationRepsDone = 2).displayCount)
    }

    @Test fun `fin de calibration sans saut ni double compte`() {
        assertEquals(2, FrontState(stage = FrontStage.COUNTING, count = 2, calibrationRepsDone = 2).displayCount)
        assertEquals(5, FrontState(stage = FrontStage.COUNTING, count = 5, calibrationRepsDone = 2).displayCount)
    }
}
