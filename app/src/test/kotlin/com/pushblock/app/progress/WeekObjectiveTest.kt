package com.pushblock.app.progress

import com.pushblock.app.home.DayFailure
import com.pushblock.app.home.HomeLogic
import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.FrozenDay
import com.pushblock.app.stats.StatsData
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Objectif « 7 jours sous tes limites » : états, raisons, textes. Semaine du lundi 26/10/2026. */
class WeekObjectiveTest {
    private val min = 60_000L
    private val ig = "com.instagram.android"
    private val limits = mapOf(ig to 15 * min)
    private val mon = LocalDate.of(2026, 10, 26).toEpochDay()
    private val tue = mon + 1
    private val wed = mon + 2
    private val thu = mon + 3
    private val fri = mon + 4
    private val sun = mon + 6
    private val nextMon = mon + 7

    private fun stats(vararg d: Pair<Long, DayStats>) = StatsData(mapOf(*d))
    private fun used(ms: Long, challenges: Int = 0, emergencies: Int = 0) =
        DayStats(usageMs = ms, challenges = challenges, emergencies = emergencies, perApp = mapOf(ig to ms))
    private fun ok() = used(5 * min)
    private fun frozen(d: DayStats, appLimit: Long, validated: Boolean) = d.copy(frozen = FrozenDay(3 * 3_600_000L, mapOf(ig to appLimit), 150, validated))
    private fun build(s: StatsData, today: Long, blocked: Boolean = false, l: Map<String, Long> = limits, weekStart: Long = mon) =
        WeekObjectives.build(s, weekStart, today, l, blocked)
    private fun states(o: WeekObjective) = o.days.map { it.state }

    // --- EN COURS ---

    @Test fun inProgressCountsClosedValidDaysAndNeverToday() {
        val o = build(stats(mon to ok(), tue to ok(), wed to ok()), wed)
        assertEquals(ObjectiveStatus.IN_PROGRESS, o.status)
        assertEquals(2, o.validatedCount) // lundi et mardi ; mercredi (aujourd'hui) n'est jamais validé avant minuit
        assertEquals(ObjectiveDayState.TODAY, o.days[2].state)
        assertEquals(5, o.daysLeft) // mercredi → dimanche, aujourd'hui compris
        assertEquals("2 sur 7 · encore 5 j", o.subtitle)
        assertEquals("2 jours validés. Reste sous tes limites jusqu'à dimanche pour l'atteindre.", o.headline)
        assertTrue(o.reachable)
    }

    @Test fun inProgressTextAgreesInNumber() {
        val one = build(stats(mon to ok()), tue)
        assertEquals("1 sur 7 · encore 6 j", one.subtitle)
        assertEquals("1 jour validé. Reste sous tes limites jusqu'à dimanche pour l'atteindre.", one.headline)
        val last = build(stats(mon to ok()), sun)
        assertEquals("1 sur 7 · encore 1 j", last.subtitle) // les jours sans ligne ne comptent pas
        // Aucun jour clos validé : phrase dédiée (état construit à la main, il n'existe pas en conditions réelles).
        val zero = WeekObjective(mon, mon, listOf(ObjectiveDay(mon, ObjectiveDayState.TODAY)) + (1..6).map { ObjectiveDay(mon + it, ObjectiveDayState.FUTURE) }, false)
        assertEquals("Aucun jour validé pour l'instant. Reste sous tes limites jusqu'à dimanche pour l'atteindre.", zero.headline)
    }

    @Test fun todayWarnsAbove80PercentWithoutReachingTheLimit() {
        val o = build(stats(mon to ok(), tue to used(13 * min)), tue)
        assertEquals(ObjectiveDayState.TODAY, o.days[1].state)
        assertTrue(o.days[1].warn)
        assertFalse(build(stats(mon to ok(), tue to used(12 * min)), tue).days[1].warn) // 80 % pile : pas d'alerte (seuil de la Série J)
    }

    // --- MANQUÉ ---

    @Test fun missedByAClosedDayNamesTheDayAndTheReason() {
        val o = build(stats(mon to ok(), tue to used(27 * min), wed to ok()), thu)
        assertEquals(ObjectiveStatus.MISSED, o.status)
        assertEquals(ObjectiveDayState.FAILED, o.days[1].state)
        assertEquals("Instagram +12min", o.days[1].reason)
        assertEquals("Manqué cette semaine", o.subtitle)
        assertEquals("Objectif manqué : mardi, Instagram a dépassé sa limite. Nouvel essai lundi.", o.headline)
        assertFalse(o.reachable)
    }

    @Test fun missedReasonsForJokerAndBlockChallenge() {
        assertEquals("Objectif manqué : mardi, un joker a été utilisé. Nouvel essai lundi.", build(stats(mon to ok(), tue to used(5 * min, emergencies = 1)), wed).headline)
        assertEquals("Objectif manqué : mardi, un défi de blocage a été lancé. Nouvel essai lundi.", build(stats(mon to ok(), tue to used(5 * min, challenges = 1)), wed).headline)
        assertEquals("1 joker", build(stats(mon to ok(), tue to used(5 * min, emergencies = 1)), wed).days[1].reason)
    }

    @Test fun missedFirstFailedDayIsTheEarliestOne() {
        val o = build(stats(mon to ok(), tue to used(5 * min, emergencies = 1), wed to used(20 * min)), thu)
        assertTrue(o.headline.startsWith("Objectif manqué : mardi,"))
        assertEquals(2, o.days.count { it.state == ObjectiveDayState.FAILED })
    }

    @Test fun todayAlreadyFailedMissesTheObjectiveImmediately() {
        val o = build(stats(mon to ok(), tue to ok(), wed to used(5 * min, challenges = 1)), wed)
        assertEquals(ObjectiveDayState.FAILED, o.days[2].state) // pas « validé », mais raté en cours de journée
        assertEquals(ObjectiveStatus.MISSED, o.status)
        assertEquals("Objectif manqué : aujourd'hui, un défi de blocage a été lancé. Nouvel essai lundi.", o.headline)
        assertEquals("Manqué cette semaine", o.subtitle)
    }

    @Test fun todayFailsWhenAnAppIsBlockedNowEvenIfStatsDoNotShowIt() {
        val o = build(stats(mon to ok(), tue to ok()), tue, blocked = true)
        assertEquals(listOf(DayFailure.AppBlockedNow), o.days[1].failures)
        assertEquals("Appli bloquée", o.days[1].reason)
        assertEquals(ObjectiveStatus.MISSED, o.status)
    }

    @Test fun multipleReasonsAreAllListed() {
        val o = build(stats(mon to ok(), tue to used(27 * min, challenges = 1, emergencies = 2)), wed)
        assertEquals("Instagram +12min · 2 jokers · 1 défi de blocage", o.days[1].reason)
        assertEquals(
            "Objectif manqué : mardi, Instagram a dépassé sa limite, 2 jokers ont été utilisés et un défi de blocage a été lancé. Nouvel essai lundi.",
            o.headline,
        )
        assertEquals(
            "Objectif manqué : mardi, un joker a été utilisé et un défi de blocage a été lancé. Nouvel essai lundi.",
            build(stats(mon to ok(), tue to used(5 * min, challenges = 1, emergencies = 1)), wed).headline,
        )
    }

    @Test fun appExactlyAtItsLimitIsFailedWithAnExplicitReason() {
        val o = build(stats(mon to ok(), tue to used(15 * min)), wed)
        assertEquals(ObjectiveDayState.FAILED, o.days[1].state)
        assertEquals("Instagram limite atteinte", o.days[1].reason)
        assertTrue(o.headline.contains("Instagram a atteint sa limite"))
        assertEquals(ObjectiveDayState.VALID, build(stats(mon to ok(), tue to used(15 * min - 1)), wed).days[1].state)
    }

    @Test fun oldLineWithoutPerAppDetailComparesTheTotalToTheSmallestLimit() {
        val o = build(stats(mon to ok(), tue to DayStats(usageMs = 20 * min)), wed)
        assertEquals(ObjectiveDayState.FAILED, o.days[1].state)
        assertEquals("Limite atteinte", o.days[1].reason)
        assertEquals(ObjectiveDayState.VALID, build(stats(mon to ok(), tue to DayStats(usageMs = 10 * min)), wed).days[1].state)
    }

    // --- jours sans données, première semaine ---

    @Test fun daysWithoutDataAreNeverFailedAndNeverCounted() {
        val o = build(stats(wed to ok()), fri)
        assertEquals(listOf(ObjectiveDayState.NO_DATA, ObjectiveDayState.NO_DATA, ObjectiveDayState.VALID, ObjectiveDayState.NO_DATA, ObjectiveDayState.TODAY, ObjectiveDayState.FUTURE, ObjectiveDayState.FUTURE), states(o))
        assertEquals(ObjectiveStatus.IN_PROGRESS, o.status)
        assertEquals("1 sur 7 · encore 3 j", o.subtitle)
        assertEquals("1 jour validé. Reste sous tes limites jusqu'à dimanche pour l'atteindre.", o.headline)
        assertEquals("Pas de données", o.days[0].reason)
        assertFalse(o.days[0].tappable)
        assertTrue(o.days[2].tappable)
        assertTrue(o.days[4].tappable) // aujourd'hui
        assertFalse(o.days[5].tappable) // à venir
        assertFalse(o.reachable) // 1 validé + 3 jours restants < 5 : plus atteignable, mais pas manqué
    }

    @Test fun textAgreesWhenNothingIsValidatedYet() {
        val none = build(stats(fri to ok()), fri)
        assertEquals("0 sur 7 · encore 3 j", none.subtitle)
        assertEquals("Aucun jour validé pour l'instant. Reste sous tes limites jusqu'à dimanche pour l'atteindre.", none.headline)
        val one = build(stats(thu to ok()), fri)
        assertEquals("1 sur 7 · encore 3 j", one.subtitle)
    }

    // --- semaine finie : atteinte, pas assez de données, manquée ---

    @Test fun finishedWeekWithFiveValidDaysAndNoFailureIsReachedEvenWithMissingDays() {
        val s = stats(mon to ok(), tue to ok(), wed to ok(), fri to ok(), sun to ok()) // jeudi et samedi sans ligne
        val o = build(s, nextMon, weekStart = nextMon)
        assertEquals(5, o.validatedCount)
        assertEquals(ObjectiveStatus.REACHED, o.status)
    }

    @Test fun finishedWeekWithFourValidDaysIsNotEnoughData() {
        val s = stats(mon to ok(), tue to ok(), wed to ok(), fri to ok())
        val o = build(s, nextMon, weekStart = nextMon)
        assertEquals(4, o.validatedCount)
        assertEquals(ObjectiveStatus.NOT_ENOUGH_DATA, o.status)
        assertEquals("Pas assez de données", o.subtitle)
        assertEquals("Pas assez de jours avec des données pour valider la semaine : 4 sur 5 au minimum. Nouvel essai aujourd'hui.", o.headline)
        assertFalse(o.reachable)
    }

    @Test fun aFailedDayMakesTheWeekMissedWhateverTheDataDays() {
        val s = stats(mon to ok(), tue to ok(), wed to ok(), thu to ok(), fri to ok(), sun to used(5 * min, emergencies = 1))
        assertEquals(ObjectiveStatus.MISSED, build(s, nextMon, weekStart = nextMon).status)
    }

    @Test fun anInProgressWeekIsNeverReachedBeforeItIsClosed() {
        val s = stats(mon to ok(), tue to ok(), wed to ok(), thu to ok(), fri to ok())
        assertEquals(ObjectiveStatus.IN_PROGRESS, build(s, sun).status) // 5 validés mais dimanche n'est pas clos
    }

    @Test fun anOldClosedWeekIsReachedFromItsFrozenDays() {
        // La semaine du 26/10 jugée le 9/11 (deux semaines plus tard) : tous ses jours sont clos.
        val s = stats(mon to frozen(ok(), 30 * min, true), tue to frozen(ok(), 30 * min, true), wed to frozen(ok(), 30 * min, true), thu to frozen(ok(), 30 * min, true), fri to frozen(ok(), 30 * min, true))
        val o = build(s, mon + 14, weekStart = mon)
        assertEquals(ObjectiveStatus.REACHED, o.status)
    }

    @Test fun missedTakesPrecedenceOverMissingData() {
        val o = build(stats(wed to ok(), thu to used(20 * min)), fri)
        assertEquals(ObjectiveStatus.MISSED, o.status)
        assertEquals("Objectif manqué : jeudi, Instagram a dépassé sa limite. Nouvel essai lundi.", o.headline)
    }

    /** Données réelles du téléphone au 30/10/2026 : un seul jour de stats (aujourd'hui, vendredi), 3 défis de blocage, Instagram 1 min. */
    @Test fun realDataOfThisWeekIsMissedBecauseOfToday() {
        val real = DayStats(usageMs = 60_095, challenges = 3, pushUps = 70, emergencies = 0, perApp = mapOf(ig to 60_095L))
        val o = build(stats(fri to real), fri, l = mapOf(ig to 120 * min))
        assertEquals(listOf(ObjectiveDayState.NO_DATA, ObjectiveDayState.NO_DATA, ObjectiveDayState.NO_DATA, ObjectiveDayState.NO_DATA, ObjectiveDayState.FAILED, ObjectiveDayState.FUTURE, ObjectiveDayState.FUTURE), states(o))
        assertEquals(ObjectiveStatus.MISSED, o.status)
        assertEquals("Manqué cette semaine", o.subtitle)
        assertEquals("Objectif manqué : aujourd'hui, 3 défis de blocage ont été lancés. Nouvel essai lundi.", o.headline)
        assertEquals("3 défis de blocage", o.days[4].reason)
    }

    @Test fun thatSameWeekWithAnOkTodayWouldNotBeMissed() {
        val o = build(stats(fri to used(60_095)), fri, l = mapOf(ig to 120 * min))
        assertEquals(ObjectiveStatus.IN_PROGRESS, o.status) // l'ancien calcul comptait lundi → jeudi comme ratés : « plus atteignable »
        assertEquals(0, o.validatedCount)
    }

    // --- limites figées ---

    @Test fun limitChangedMidWeekClosedDaysKeepTheirOwnLimit() {
        // Mardi : limite figée 10 min, 12 min d'usage → raté, avec le dépassement de CE jour-là (+2 min), alors que la limite actuelle est 60 min.
        val s = stats(
            mon to frozen(used(5 * min), 15 * min, true),
            tue to frozen(used(12 * min), 10 * min, false),
            wed to frozen(used(20 * min), 60 * min, true),
            thu to used(20 * min), // pas encore figé : limites actuelles (60 min) → validé
        )
        val o = build(s, fri, l = mapOf(ig to 60 * min))
        assertEquals(listOf(ObjectiveDayState.VALID, ObjectiveDayState.FAILED, ObjectiveDayState.VALID, ObjectiveDayState.VALID, ObjectiveDayState.TODAY), states(o).take(5))
        assertEquals("Instagram +2min", o.days[1].reason)
    }

    @Test fun frozenValidationBeatsTheCurrentLimit() {
        // Limite figée 30 min : 20 min = validé, même si la limite actuelle (15 min) ne le validerait plus.
        val s = stats(mon to frozen(used(20 * min), 30 * min, true))
        assertEquals(ObjectiveDayState.VALID, build(s, tue, l = limits).days[0].state)
    }

    // --- dimanche → lundi ---

    @Test fun sundayIsNeverValidatedBeforeMidnightThenMondayShowsTheFinishedWeek() {
        val s = stats(mon to ok(), tue to ok(), wed to ok(), thu to ok(), fri to ok())
        val sunday = build(s, sun)
        assertEquals(ObjectiveDayState.TODAY, sunday.days[6].state)
        assertEquals(5, sunday.validatedCount) // samedi n'a pas de ligne : sans données, ni validé ni raté
        assertEquals(ObjectiveStatus.IN_PROGRESS, sunday.status) // 7/7 pas encore : dimanche n'est pas clos
        assertFalse(sunday.finishedWeek)

        val monday = build(s, nextMon, weekStart = nextMon) // le lundi : la carte montre la semaine qui vient de finir
        assertTrue(monday.finishedWeek)
        assertEquals(mon, monday.weekStart)
        assertEquals(ObjectiveStatus.REACHED, monday.status)
        assertEquals("Atteint sem. passée", monday.subtitle)
        assertEquals("Bravo, aucune limite dépassée la semaine dernière (5 jours validés).", monday.headline)
        assertEquals(0, monday.daysLeft)

        val tuesday = build(s, nextMon + 1, weekStart = nextMon) // le mardi : la nouvelle semaine
        assertFalse(tuesday.finishedWeek)
        assertEquals(nextMon, tuesday.weekStart)
        assertEquals(ObjectiveStatus.IN_PROGRESS, tuesday.status)
        assertEquals(0, tuesday.validatedCount) // lundi : jour sans ligne, ni validé ni raté
    }

    @Test fun reachedDuringTheCurrentWeekSaysThisWeekWhenNotFinishedWeek() {
        val full = WeekObjective(mon, sun, (0..6).map { ObjectiveDay(mon + it, ObjectiveDayState.VALID) }, false)
        assertEquals("Bravo, aucune limite dépassée cette semaine (7 jours validés).", full.headline)
        assertTrue(full.reachable)
    }

    @Test fun finishedWeekMissedOnMondayKeepsItsResultAndInvitesANewTry() {
        val o = build(stats(mon to ok(), tue to used(5 * min, emergencies = 1)), nextMon, weekStart = nextMon)
        assertEquals(ObjectiveStatus.MISSED, o.status)
        assertEquals("Manqué sem. passée", o.subtitle)
        assertEquals("Objectif manqué : mardi, un joker a été utilisé. Nouvel essai aujourd'hui.", o.headline)
    }

    @Test fun rowLabelsAreWeekdayAndShortDate() {
        val o = build(stats(mon to ok()), tue)
        assertEquals(listOf("Lundi 26 oct.", "Mardi 27 oct.", "Mercredi 28 oct.", "Jeudi 29 oct.", "Vendredi 30 oct.", "Samedi 31 oct.", "Dimanche 1 nov."), o.days.map { it.label })
        assertEquals("Lundi 1 déc.", WeekObjective.dayLabel(LocalDate.of(2025, 12, 1).toEpochDay()))
    }

    // --- règle unique ---

    @Test fun dayValidIsExactlyNoFailure() {
        val cases = listOf(
            DayStats(), ok(), used(15 * min), used(14 * min), used(5 * min, challenges = 1), used(5 * min, emergencies = 1),
            DayStats(usageMs = 20 * min), DayStats(usageMs = 5 * min), used(30 * min, challenges = 2, emergencies = 1),
        )
        for (d in cases) for (l in listOf(limits, emptyMap(), mapOf(ig to 60 * min, "x" to min))) {
            assertEquals(HomeLogic.failures(d, l).isEmpty(), HomeLogic.dayValid(d, l))
        }
    }

    @Test fun everyClosedDayStateMatchesTheStreakRule() {
        val s = stats(mon to ok(), tue to used(30 * min), wed to used(5 * min, challenges = 1), thu to ok())
        val o = build(s, fri)
        for (i in 0..3) assertEquals(HomeLogic.dayValid(s.days[mon + i]!!, limits), o.days[i].state == ObjectiveDayState.VALID)
        assertNotNull(o.firstFailed)
    }
}
