package com.pushblock.app.horloge

import com.pushblock.app.home.HomeLogic
import com.pushblock.app.stats.ChallengeEntry
import com.pushblock.app.stats.CrossedRange
import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.FrozenDay
import com.pushblock.app.stats.StatsBook
import com.pushblock.app.stats.StatsData
import com.pushblock.app.stats.StatsMeta
import com.pushblock.app.time.DayCause
import com.pushblock.app.time.DayChange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/*
 * Phase 3b (PLAN_horloge_serie.md §15.4, §15.7) : stats sous le Moment, règles PURES ([StatsBook]).
 */

private const val IG = "com.instagram.android"
private const val MIN = 60_000L

private fun row(usageMin: Long, challenges: Int = 0) =
    DayStats(usageMs = usageMin * MIN, challenges = challenges, perApp = mapOf(IG to usageMin * MIN))

private fun correction(from: Long, to: Long) = DayChange(from, to, DayCause.CORRECTION, (to - from) * 86_400_000L)

/** `CORRECTION` côté stats : décalage des jours provisoires depuis une copie, limites, clé d'idempotence, fusion. */
class CorrectionStatsTest {
    private val p = 20_800L // jour provisoire

    /** Jours P, P+1, P+2 écrits pendant le jour provisoire (et notés), plus un jour d'historique P−30 hors provisoire. */
    private fun provisionalBook(): StatsBook {
        var b = StatsBook(StatsData(mapOf(p - 30 to row(99))))
        b = b.write(p, true) { it.addUsage(p, IG, 10 * MIN) }.noteProvisionalLimits(p, mapOf(IG to 15 * MIN))
        b = b.write(p + 1, true) { it.addUsage(p + 1, IG, 11 * MIN) }.noteProvisionalLimits(p + 1, mapOf(IG to 20 * MIN))
        b = b.write(p + 2, true) { it.addUsage(p + 2, IG, 12 * MIN) }.noteProvisionalLimits(p + 2, mapOf(IG to 25 * MIN))
        return b
    }

    @Test fun meme_jour_rien_ne_bouge_cle_posee_jours_provisoires_vides() {
        val b = provisionalBook().endProvisional(correction(p + 2, p + 2))
        assertEquals(setOf(p - 30, p, p + 1, p + 2), b.data.days.keys)
        assertEquals(12 * MIN, b.data.days[p + 2]?.usageMs)
        assertTrue(b.meta.provisionalDays.isEmpty())
        assertEquals("${p + 2}>${p + 2}", b.meta.correctionDone)
        // Même jour sans DayChange (correctionMs seul) : lignes et limites gardées, jours provisoires vidés.
        val c = provisionalBook().endProvisional(null)
        assertEquals(provisionalBook().data, c.data)
        assertTrue(c.meta.provisionalDays.isEmpty())
        assertEquals(provisionalBook().meta.provisionalLimits, c.meta.provisionalLimits)
    }

    @Test fun jour_en_arriere_jours_consecutifs_decales_sans_cascade() {
        val b = provisionalBook().endProvisional(correction(p + 2, p - 3)) // décalage −5
        assertEquals(setOf(p - 30, p - 5, p - 4, p - 3), b.data.days.keys)
        assertEquals(10 * MIN, b.data.days[p - 5]?.usageMs)
        assertEquals(11 * MIN, b.data.days[p - 4]?.usageMs)
        assertEquals(12 * MIN, b.data.days[p - 3]?.usageMs)
    }

    @Test fun en_avant_d_un_jour_sans_cascade_copie_prise_avant() {
        // Décalage +1 sur trois jours consécutifs : un décalage en place jour par jour ferait P → P+1 → P+2 → P+3 (cascade).
        val b = provisionalBook().endProvisional(correction(p + 2, p + 3))
        assertEquals(setOf(p - 30, p + 1, p + 2, p + 3), b.data.days.keys)
        assertEquals(10 * MIN, b.data.days[p + 1]?.usageMs)
        assertEquals(11 * MIN, b.data.days[p + 2]?.usageMs)
        assertEquals(12 * MIN, b.data.days[p + 3]?.usageMs)
    }

    @Test fun seuls_les_jours_provisoires_bougent() {
        val b = provisionalBook().endProvisional(correction(p + 2, p - 3))
        assertEquals("historique hors provisoire intact", row(99), b.data.days[p - 30])
    }

    @Test fun jour_clos_jamais_deplace() {
        val frozen = FrozenDay(0L, emptyMap(), 50, true)
        val book = provisionalBook().let { it.copy(data = StatsData(it.data.days + (p to it.data.days.getValue(p).copy(frozen = frozen)))) }
        val logged = mutableListOf<Long>()
        val b = book.endProvisional(correction(p + 2, p - 3)) { logged += it }
        assertEquals(listOf(p), logged)
        assertEquals("jour clos laissé en place", frozen, b.data.days[p]?.frozen)
        assertEquals(10 * MIN, b.data.days[p]?.usageMs)
        assertFalse((p - 5) in b.data.days)
    }

    @Test fun limites_de_chaque_jour_deplacees() {
        val b = provisionalBook().endProvisional(correction(p + 2, p - 3))
        assertEquals(
            mapOf(p - 5 to mapOf(IG to 15 * MIN), p - 4 to mapOf(IG to 20 * MIN), p - 3 to mapOf(IG to 25 * MIN)),
            b.meta.provisionalLimits,
        )
    }

    @Test fun rejouee_sans_double_decalage() {
        val once = provisionalBook().endProvisional(correction(p + 2, p - 3))
        val twice = once.endProvisional(correction(p + 2, p - 3))
        assertEquals(once, twice)
        // Même après relecture du disque (clé et jours provisoires vides dans la même écriture).
        val reread = StatsBook(
            StatsData.decode(once.data.encode()),
            StatsMeta.decode(
                once.meta.encodeProvisionalDays(), once.meta.encodeProvisionalLimits(), once.meta.correctionDone, once.meta.encodeCrossed(),
                once.meta.confirmedFrom?.toString(), // phase 4a : confirmed_from, même écriture
            ),
        )
        assertEquals(p - 3, reread.meta.confirmedFrom)
        assertEquals(reread, reread.endProvisional(correction(p + 2, p - 3)))
        assertEquals(once.meta.provisionalLimits, reread.meta.provisionalLimits)
    }

    @Test fun cible_existante_fusionnee_jamais_ecrasee() {
        val log = listOf(ChallengeEntry(1_000L, 20))
        val book = provisionalBook().let { it.copy(data = StatsData(it.data.days + (p - 5 to DayStats(usageMs = 3 * MIN, perApp = mapOf(IG to 3 * MIN), challenges = 1, pushUps = 20, challengeLog = log)))) }
        val b = book.endProvisional(correction(p + 2, p - 3)) // P → P−5, qui existe déjà
        val merged = b.data.days.getValue(p - 5)
        assertEquals(13 * MIN, merged.usageMs)
        assertEquals(1, merged.challenges)
        assertEquals(log, merged.challengeLog)
    }
}

/** Pendant le jour provisoire : ni purge ni clôture ; clôture à la confirmation, chaque jour avec ses limites. */
class ProvisionalFreezeTest {
    private val r = 20_500L

    @Test fun jour_provisoire_400_jours_en_avance_historique_garde() {
        val history = StatsData(mapOf(r - 300 to row(5), r - 10 to row(6)))
        val provisional = StatsBook(history).write(r + 400, true) { it.addUsage(r + 400, IG, MIN) }
        assertEquals(setOf(r - 300, r - 10, r + 400), provisional.data.days.keys)
        assertEquals(setOf(r + 400), provisional.meta.provisionalDays)
        // Le même ajout hors jour provisoire purge (référence : c'est bien la purge qui est suspendue).
        val confirmed = StatsBook(history).write(r + 400, false) { it.addUsage(r + 400, IG, MIN) }
        assertEquals(setOf(r + 400), confirmed.data.days.keys)
    }

    @Test fun cloture_a_la_confirmation_chaque_jour_avec_ses_limites() {
        var b = StatsBook()
        b = b.write(r, true) { it.addUsage(r, IG, 20 * MIN) }.noteProvisionalLimits(r, mapOf(IG to 15 * MIN))
        b = b.write(r + 1, true) { it.addUsage(r + 1, IG, 20 * MIN) }.noteProvisionalLimits(r + 1, mapOf(IG to 30 * MIN))
        b = b.write(r + 2, true) { it.addUsage(r + 2, IG, 1 * MIN) }.noteProvisionalLimits(r + 2, mapOf(IG to 30 * MIN))
        b = b.endProvisional(correction(r + 2, r + 2))
        val current = mapOf(IG to 60 * MIN) // limites relevées depuis : jamais prises pour un jour provisoire plus bas
        b = b.freezeBefore(r + 2, 0L, { d -> com.pushblock.app.usage.DayLimits.effective(b.meta.provisionalLimits[d].orEmpty(), current) }, 50, null, HomeLogic::dayValid)
        assertEquals(mapOf(IG to 15 * MIN), b.data.days[r]?.frozen?.appLimits)
        assertEquals("20 min > 15 min : raté", false, b.data.days[r]?.frozen?.validated)
        assertEquals(mapOf(IG to 30 * MIN), b.data.days[r + 1]?.frozen?.appLimits)
        assertEquals("20 min ≤ 30 min : validé", true, b.data.days[r + 1]?.frozen?.validated)
        assertNull("aujourd'hui jamais clos", b.data.days[r + 2]?.frozen)
        assertEquals("limites des jours clos oubliées, celles d'aujourd'hui gardées", setOf(r + 2), b.meta.provisionalLimits.keys)
    }
}

/** Plage de jours enjambés notée (sautée ou non), une fois, sans ligne par jour. */
class CrossedRangeTest {
    @Test fun plage_notee_sautee_ou_non_pas_de_ligne_par_jour() {
        val data = StatsData(mapOf(100L to row(1)))
        var b = StatsBook(data)
        b = b.noteCrossed(DayChange(100, 105, DayCause.MIDNIGHT))
        b = b.noteCrossed(DayChange(105, 106, DayCause.MIDNIGHT)) // minuit ordinaire : rien
        b = b.noteCrossed(DayChange(106, 110, DayCause.REBOOT))
        b = b.noteCrossed(DayChange(110, 112, DayCause.REANCHOR))
        b = b.noteCrossed(DayChange(112, 100, DayCause.CORRECTION)) // jamais de plage pour une correction
        b = b.noteCrossed(DayChange(106, 110, DayCause.REBOOT)) // rejouée (processus tué) : pas de doublon
        assertEquals(
            listOf(CrossedRange(101, 104, false), CrossedRange(107, 109, true), CrossedRange(111, 111, true)),
            b.meta.crossed,
        )
        assertEquals("aucune ligne par jour enjambé", data, b.data)
        val text = b.meta.encodeCrossed()
        assertEquals("101-104:non,107-109:sauté,111-111:sauté", text)
        assertEquals(b.meta.crossed, StatsMeta.decode(null, null, null, text).crossed)
        assertEquals("jours négatifs (1970 et avant) relus", listOf(CrossedRange(-3, -1, true)), StatsMeta.decode(null, null, null, "-3--1:sauté").crossed)
    }
}

/** Instants de défi strictement croissants (clé d'XP `pushups:<instant>`), même quand l'heure de confiance stagne. */
class InstantsDefiPursTest {
    @Test fun strictement_croissants_pendant_une_stagnation() {
        val now = 1_800_000_000_000L
        var b = StatsBook()
        val instants = (1..3).map {
            val at = b.nextChallengeAtMs(now) // même heure de confiance à chaque fois (stagnation)
            b = b.write(20_000, false) { d -> d.addChallenge(20_000, 10, atMs = at) }
            at
        }
        assertEquals(listOf(now, now + 1, now + 2), instants)
        assertEquals("heure qui avance : prise telle quelle", now + 5_000, b.nextChallengeAtMs(now + 5_000))
    }
}
