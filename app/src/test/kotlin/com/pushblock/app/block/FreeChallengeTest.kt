package com.pushblock.app.block

import org.junit.Assert.assertEquals
import org.junit.Test

/** Barème et plafond du défi libre. */
class FreeChallengeTest {
    private val min = 60_000L
    private val ten = FreeChallenge.OPTIONS[0]
    private val twenty = FreeChallenge.OPTIONS[1]
    private val thirty = FreeChallenge.OPTIONS[2]

    @Test fun scale_is_10_20_30_pushups_for_5_12_20_minutes() {
        assertEquals(listOf(10 to 5, 20 to 12, 30 to 20), FreeChallenge.OPTIONS.map { it.pushUps to it.minutes })
        assertEquals(listOf(5 * min, 12 * min, 20 * min), FreeChallenge.OPTIONS.map { FreeChallenge.gainMs(it, 0L) })
    }

    @Test fun cap_is_30_minutes_a_day() {
        assertEquals(30 * min, FreeChallenge.DAILY_CAP_MS)
        assertEquals(30 * min, FreeChallenge.remainingMs(0L))
        assertEquals(25 * min, FreeChallenge.remainingMs(5 * min))
    }

    @Test fun choice_over_the_cap_shows_the_real_gain() {
        // 20 min déjà gagnées : il reste 10 min, donc 20 pompes (12 min) donnent 10 et 30 pompes (20 min) donnent 10.
        assertEquals(5 * min, FreeChallenge.gainMs(ten, 20 * min))
        assertEquals(10 * min, FreeChallenge.gainMs(twenty, 20 * min))
        assertEquals(10 * min, FreeChallenge.gainMs(thirty, 20 * min))
        assertEquals("+10 min", FreeChallenge.gainLabel(FreeChallenge.gainMs(thirty, 20 * min)))
    }

    @Test fun at_the_cap_choices_remain_but_give_nothing() {
        listOf(ten, twenty, thirty).forEach { assertEquals(0L, FreeChallenge.gainMs(it, 30 * min)) }
        assertEquals("0 min (plafond atteint)", FreeChallenge.gainLabel(0L))
        assertEquals(0L, FreeChallenge.remainingMs(45 * min)) // jamais négatif
    }

    @Test fun labels() {
        assertEquals("Encore 25 min à gagner aujourd'hui", FreeChallenge.remainingLabel(5 * min))
        assertEquals("Encore 30 min à gagner aujourd'hui", FreeChallenge.remainingLabel(0L))
        assertEquals("Plafond atteint pour aujourd'hui", FreeChallenge.remainingLabel(30 * min))
        assertEquals("+12 min", FreeChallenge.gainLabel(12 * min))
    }
}
