package com.pushblock.app.block

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChallengeProgressionTest {
    @Test fun progression_10_15_20_25_30_then_capped() {
        val seq = (0..6).map { ChallengeProgression.required(10, it, true) }
        assertEquals(listOf(10, 15, 20, 25, 30, 30, 30), seq)
    }

    @Test fun base_above_cap_stays_base() {
        assertEquals(35, ChallengeProgression.required(35, 0, true))
        assertEquals(35, ChallengeProgression.required(35, 3, true))
    }

    @Test fun base_near_cap_is_clamped() {
        assertEquals(30, ChallengeProgression.required(28, 1, true))
    }

    @Test fun disabled_always_base() {
        assertEquals(10, ChallengeProgression.required(10, 4, false))
    }

    @Test fun label_only_when_progressive() {
        assertEquals("Défi n°1 aujourd'hui", ChallengeProgression.label(0, true))
        assertEquals("Défi n°3 aujourd'hui", ChallengeProgression.label(2, true))
        assertNull(ChallengeProgression.label(2, false))
    }

    @Test fun config_requiredFor_uses_setting() {
        assertEquals(20, BlockConfig(requiredPushUps = 10, progressive = true).requiredFor(2))
        assertEquals(10, BlockConfig(requiredPushUps = 10, progressive = false).requiredFor(2))
    }
}
