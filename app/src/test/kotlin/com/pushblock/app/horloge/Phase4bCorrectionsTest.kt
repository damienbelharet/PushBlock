package com.pushblock.app.horloge

import com.pushblock.app.home.DayFailure
import com.pushblock.app.progress.ConditionState
import com.pushblock.app.progress.StreakSource
import com.pushblock.app.progress.WeekObjective
import com.pushblock.app.stats.DayCalendar
import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.FrozenDay
import com.pushblock.app.stats.StatsData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Corrections de la 4b (19/11) : phrase et condition d'un jour « PushBlock désactivé » (Progrès, Série), espaces insécables. Purs. */
class Phase4bCorrectionsTest {
    private val min = 60_000L
    private val ig = "com.instagram.android"
    private val limits = mapOf(ig to 60 * min)
    private val today = 20_000L
    private val nb = ' '

    private fun ok() = DayStats(usageMs = 10 * min, perApp = mapOf(ig to 10 * min), frozen = FrozenDay(0L, limits, 50, true))
    private fun off(extra: DayStats.() -> DayStats = { this }, closed: Boolean = true) =
        DayStats(usageMs = 10 * min, perApp = mapOf(ig to 10 * min), unmonitoredMs = 16 * min, frozen = if (closed) FrozenDay(0L, limits, 50, false) else null).extra()

    private fun source(days: Map<Long, DayStats>, calendar: DayCalendar = DayCalendar()) =
        StreakSource(StatsData(days, calendar), today, limits, false, 0, 3)

    private fun phrase(s: StreakSource, day: Long) = s.dayPhraseAt(day, s.value(day), 1, day == today, s.hasData(day), false)

    @Test fun jour_passe_desactive_phrase_et_condition() {
        val s = source(mapOf(today - 2 to ok(), today - 1 to off(), today to ok().copy(frozen = null)))
        assertEquals("Jour non validé : PushBlock était désactivé. Record : 3${nb}jours.", phrase(s, today - 1))
        val c = s.conditions(today - 1)
        assertEquals("PushBlock activé", c.first().name)
        assertEquals(ConditionState.FAIL, c.first().state)
        assertEquals(1, c.count { it.name == "PushBlock activé" })
    }

    @Test fun jour_sans_ligne_apres_gaps_known_from_desactive() {
        val s = source(mapOf(today - 2 to ok(), today to ok().copy(frozen = null)), DayCalendar(gapsKnownFrom = today - 5))
        assertEquals("Jour non validé : PushBlock était désactivé. Record : 3${nb}jours.", phrase(s, today - 1))
        assertEquals("PushBlock activé", s.conditions(today - 1).first().name)
    }

    @Test fun aujourdhui_desactive_phrase_et_condition() {
        val s = source(mapOf(today - 1 to ok(), today to off(closed = false)))
        assertEquals("PushBlock a été désactivé aujourd'hui : ta série est interrompue. Record : 3${nb}jours.", phrase(s, today))
        assertEquals("PushBlock activé", s.conditions(today).first().name)
    }

    @Test fun plusieurs_causes_comme_l_objectif_de_la_semaine() {
        val past = off({ copy(emergencies = 1, perApp = mapOf(ig to 75 * min), usageMs = 75 * min) })
        val s = source(mapOf(today - 1 to past, today to off({ copy(emergencies = 2) }, closed = false)))
        assertEquals(
            "Jour non validé : PushBlock était désactivé, Instagram a dépassé sa limite et un joker a été utilisé. Record : 3${nb}jours.",
            phrase(s, today - 1),
        )
        assertEquals(
            "PushBlock a été désactivé aujourd'hui et 2${nb}jokers ont été utilisés : ta série est interrompue. Record : 3${nb}jours.",
            phrase(s, today),
        )
    }

    @Test fun autres_jours_sans_condition_ni_phrase_nouvelle() {
        val s = source(mapOf(today - 2 to ok(), today - 1 to ok().copy(emergencies = 1, frozen = FrozenDay(0L, limits, 50, false)), today to ok().copy(frozen = null)))
        for (d in listOf(today - 2, today - 1, today)) assertFalse("jour $d", s.conditions(d).any { it.name == "PushBlock activé" })
        assertEquals("Jour non validé : une limite a été atteinte. Record : 3${nb}jours.", phrase(s, today - 1))
        assertEquals("Jour validé : tu es resté sous tes limites. Record : 3${nb}jours.", phrase(s, today - 2))
        assertEquals("Tu es sous tes limites aujourd'hui : ta série continue. Record : 3${nb}jours.", phrase(s, today))
        assertEquals("1${nb}joker utilisé", s.conditions(today - 1).last().status)
    }

    @Test fun nombre_et_mot_insecables() {
        assertEquals("1${nb}joker", WeekObjective.short(DayFailure.Emergencies(1)))
        assertEquals("3${nb}jokers", WeekObjective.short(DayFailure.Emergencies(3)))
        assertEquals("1${nb}défi de blocage", WeekObjective.short(DayFailure.BlockChallenges(1)))
        assertEquals("2${nb}défis de blocage", WeekObjective.short(DayFailure.BlockChallenges(2)))
        assertEquals("2${nb}jokers ont été utilisés", WeekObjective.sentence(DayFailure.Emergencies(2)))
        assertEquals("2${nb}défis de blocage ont été lancés", WeekObjective.sentence(DayFailure.BlockChallenges(2)))
        for (f in listOf(DayFailure.Emergencies(1), DayFailure.Emergencies(4), DayFailure.BlockChallenges(1), DayFailure.BlockChallenges(4))) {
            assertTrue(WeekObjective.short(f), !Regex("\\d ").containsMatchIn(WeekObjective.short(f)))
        }
    }
}
