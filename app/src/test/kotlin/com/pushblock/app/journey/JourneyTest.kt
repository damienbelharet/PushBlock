package com.pushblock.app.journey

import com.pushblock.app.home.JourneyLevels
import com.pushblock.app.stats.StatsData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Niveaux, total à vie, badges (déblocage unique), exercices et disposition du chemin. */
class JourneyTest {
    private val today = 20_000L

    @Test fun level_thresholds() {
        assertEquals(listOf(50, 100, 250, 500, 1_000, 1_750, 2_500, 3_250), (1..8).map { JourneyLevels.threshold(it) })
    }

    @Test fun level_in_progress_follows_the_total() {
        assertEquals(1, JourneyLevels.progress(0).level)
        assertEquals(1, JourneyLevels.progress(49).level)
        assertEquals(2, JourneyLevels.progress(50).level) // 50 atteint le niveau 1 : le niveau 2 est en cours
        val p = JourneyLevels.progress(120)
        assertEquals(3, p.level)
        assertEquals(100, p.from)
        assertEquals(250, p.to)
        assertEquals(130, p.remaining)
        assertEquals(6, JourneyLevels.progress(1_000).level)
        assertEquals(7, JourneyLevels.progress(1_750).level)
    }

    @Test fun lifetime_starts_at_the_sum_of_existing_stats() {
        val stats = StatsData().addChallenge(today - 40, 10).addChallenge(today - 2, 30).addChallenge(today, 10)
        val s = Journey.initial(stats)
        assertEquals(50, s.pushUps)
        assertTrue(s.ready)
        // 50 pompes : le niveau 1 est déjà acquis, sans date et sans célébration.
        assertEquals(mapOf(1 to Journey.UNKNOWN_DAY), s.levelDates)
        assertTrue(s.pending.isEmpty())
        assertEquals(0, Journey.initial(StatsData()).pushUps)
        // Les défis libres comptent aussi.
        assertEquals(30, Journey.initial(StatsData().addFreeChallenge(today, 20, 12).addChallenge(today, 10)).pushUps)
    }

    @Test fun adding_reps_celebrates_each_level_crossed_once() {
        var s = Journey.initial(StatsData())
        s = Journey.addReps(s, Exercise.POMPE, 45, today)
        assertTrue(s.pending.isEmpty())
        s = Journey.addReps(s, Exercise.POMPE, 10, today + 1)
        assertEquals(listOf<Celebration>(Celebration.Level(1)), s.pending)
        assertEquals(today + 1, s.levelDates[1])
        // Un grand saut franchit deux niveaux.
        s = Journey.addReps(s, Exercise.POMPE, 200, today + 2)
        assertEquals(255, s.pushUps)
        assertEquals(listOf(Celebration.Level(1), Celebration.Level(2), Celebration.Level(3)), s.pending)
        assertEquals(today + 2, s.levelDates[3])
        // Sans franchissement : rien de plus.
        assertEquals(s.pending, Journey.addReps(s, Exercise.POMPE, 5, today + 3).pending)
        assertEquals(s, Journey.addReps(s, Exercise.POMPE, 0, today))
        // Fermer la célébration affichée retire la première.
        assertEquals(listOf(Celebration.Level(2), Celebration.Level(3)), Journey.dismiss(s).pending)
    }

    @Test fun other_exercises_do_not_move_the_pushup_level() {
        val s = Journey.addReps(Journey.empty(), Exercise.SQUAT, 400, today)
        assertEquals(0, s.pushUps)
        assertEquals(400, s.total(Exercise.SQUAT))
        assertTrue(s.pending.isEmpty())
    }

    @Test fun level_4_unlocks_the_squat_even_though_it_is_not_implemented() {
        assertEquals("Débloque le squat", JourneyLevels.unlockLine(4))
        assertNull(JourneyLevels.unlockLine(3))
        assertNull(JourneyLevels.unlockLine(5))
        assertFalse(Exercise.SQUAT.implemented)
        assertTrue(Exercise.POMPE.implemented)
        assertEquals(listOf(Exercise.SQUAT), Exercise.unlockedBy(4))
    }

    @Test fun pushup_badges_unlock_once_at_100_500_1000() {
        var s = Journey.empty()
        s = Journey.evaluate(Journey.addReps(s, Exercise.POMPE, 99, today), BadgeInputs(), today)
        assertTrue(s.badgeDates.isEmpty())
        s = Journey.evaluate(Journey.addReps(s, Exercise.POMPE, 1, today), BadgeInputs(), today + 1)
        assertEquals(mapOf(Badge.PUSHUPS_100 to today + 1), s.badgeDates)
        assertEquals(1, s.pending.count { it == Celebration.BadgeUnlocked(Badge.PUSHUPS_100) })
        // Réévaluer ne débloque rien de nouveau, ne change pas la date et ne célèbre pas une seconde fois.
        val again = Journey.evaluate(s, BadgeInputs(), today + 5)
        assertEquals(s, again)
        s = Journey.evaluate(Journey.addReps(s, Exercise.POMPE, 900, today + 6), BadgeInputs(), today + 6)
        assertEquals(setOf(Badge.PUSHUPS_100, Badge.PUSHUPS_500, Badge.PUSHUPS_1000), s.badgeDates.keys)
        assertEquals(today + 1, s.badgeDates[Badge.PUSHUPS_100])
    }

    @Test fun streak_free_challenge_and_no_joker_badges() {
        var s = Journey.empty()
        s = Journey.evaluate(s, BadgeInputs(streak = 3), today)
        assertEquals(setOf(Badge.STREAK_3), s.badgeDates.keys)
        s = Journey.evaluate(s, BadgeInputs(streak = 7, daysWithoutJoker = 7), today + 4)
        assertEquals(setOf(Badge.STREAK_3, Badge.STREAK_7, Badge.WEEK_NO_JOKER), s.badgeDates.keys)
        // La série retombe : le badge reste acquis, à sa date.
        s = Journey.evaluate(s, BadgeInputs(streak = 0), today + 5)
        assertEquals(today, s.badgeDates[Badge.STREAK_3])
        assertFalse(Badge.STREAK_30 in s.badgeDates)
        s = Journey.evaluate(Journey.addFreeChallenge(s), BadgeInputs(), today + 6)
        assertEquals(today + 6, s.badgeDates[Badge.FIRST_FREE])
        s = Journey.evaluate(Journey.addFreeChallenge(s), BadgeInputs(), today + 7)
        assertEquals(1, s.pending.count { it == Celebration.BadgeUnlocked(Badge.FIRST_FREE) })
        assertEquals(Badge.entries.map { it.id }.size, Badge.entries.map { it.id }.toSet().size) // identifiants uniques
    }

    @Test fun first_evaluation_on_existing_history_is_silent() {
        val seeded = Journey.evaluate(Journey.initial(StatsData().addChallenge(today, 150)), BadgeInputs(streak = 3), today)
        assertEquals(setOf(Badge.PUSHUPS_100, Badge.STREAK_3), seeded.badgeDates.keys)
        assertTrue(seeded.badgeDates.values.all { it == Journey.UNKNOWN_DAY })
        assertTrue(seeded.pending.isEmpty())
        assertTrue(seeded.badgesSeeded)
        // Ensuite, un nouveau badge se célèbre bien.
        val next = Journey.evaluate(seeded, BadgeInputs(streak = 7), today + 4)
        assertEquals(listOf<Celebration>(Celebration.BadgeUnlocked(Badge.STREAK_7)), next.pending)
    }

    @Test fun days_without_joker_stop_at_the_last_joker_and_the_first_stat() {
        val stats = StatsData().addChallenge(today - 9, 10).addEmergency(today - 5).addChallenge(today - 1, 10)
        assertEquals(5, Journey.daysWithoutJoker(stats, today)) // today-4 .. today
        assertEquals(1, Journey.daysWithoutJoker(StatsData(), today))
        val calm = StatsData().addChallenge(today - 6, 10)
        assertEquals(7, Journey.daysWithoutJoker(calm, today))
        assertEquals(0, Journey.daysWithoutJoker(StatsData().addEmergency(today), today))
    }

    @Test fun state_is_stored_and_read_back() {
        val s = Journey.addReps(Journey.empty(), Exercise.POMPE, 130, today).let { Journey.evaluate(it, BadgeInputs(streak = 3), today) }
        assertEquals(s.lifetime, Journey.decodeLifetime(Journey.encodeLifetime(s.lifetime)))
        assertEquals(s.levelDates, Journey.decodeInts(Journey.encodeInts(s.levelDates)))
        assertEquals(s.badgeDates, Journey.decodeBadges(Journey.encodeBadges(s.badgeDates)))
        assertEquals(s.pending, Journey.decodePending(Journey.encodePending(s.pending)))
        assertTrue(Journey.decodePending("n'importe quoi,L:x,B:inconnu").isEmpty())
        assertTrue(Journey.decodeLifetime("").isEmpty())
    }

    @Test fun dev_set_pushups_celebrates_nothing_and_forgets_higher_levels() {
        var s = Journey.addReps(Journey.empty(), Exercise.POMPE, 300, today)
        s = Journey.dismiss(Journey.dismiss(Journey.dismiss(s)))
        s = Journey.setPushUps(s, 245, today)
        assertEquals(245, s.pushUps)
        assertEquals(setOf(1, 2), s.levelDates.keys)
        assertTrue(s.pending.isEmpty())
    }

    @Test fun path_layout_levels_badges_and_alternating_sides() {
        val items = JourneyPath.items(current = 3)
        val levels = items.filterIsInstance<PathItem.LevelNode>()
        assertEquals((1..7).toList(), levels.map { it.level })
        assertEquals(listOf(LevelStatus.DONE, LevelStatus.DONE, LevelStatus.CURRENT) + List(4) { LevelStatus.FUTURE }, levels.map { it.status })
        assertEquals(listOf(1, 2, 3, 4), levels.filter { it.status == LevelStatus.FUTURE }.map { it.ahead })
        assertEquals(PathItem.LevelNode(3, LevelStatus.CURRENT, 0), items[JourneyPath.currentIndex(items)])
        // Pas de badge après le dernier niveau affiché, aucun badge en double.
        assertTrue(items.last() is PathItem.LevelNode)
        val badges = items.filterIsInstance<PathItem.BadgeNode>().map { it.badge }
        assertEquals(badges.size, badges.toSet().size)
        assertTrue(Badge.STREAK_7 in badges)
        assertTrue(JourneyPath.centerX(0) < 0.5f && JourneyPath.centerX(1) > 0.5f && JourneyPath.centerX(2) < 0.5f)
        assertTrue(JourneyPath.futureAlpha(1) > JourneyPath.futureAlpha(2) && JourneyPath.futureAlpha(2) > JourneyPath.futureAlpha(3))
        assertEquals("130 pompes avant le niveau 3", JourneyPath.summary(130, 3))
        assertEquals("1 pompe avant le niveau 2", JourneyPath.summary(1, 2))
    }

    @Test fun dates_are_formatted_in_french() {
        assertEquals("", JourneyDates.label(Journey.UNKNOWN_DAY))
        assertEquals("Réussi", JourneyDates.sentence("Réussi", Journey.UNKNOWN_DAY))
        assertTrue(JourneyDates.sentence("Débloqué", java.time.LocalDate.of(2026, 10, 30).toEpochDay()).startsWith("Débloqué le 30 oct"))
    }
}
