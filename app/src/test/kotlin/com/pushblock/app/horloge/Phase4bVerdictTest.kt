package com.pushblock.app.horloge

import com.pushblock.app.home.DayFailure
import com.pushblock.app.home.DayVerdict
import com.pushblock.app.home.HomeLogic
import com.pushblock.app.home.VerdictKind
import com.pushblock.app.progress.ObjectiveDayState
import com.pushblock.app.progress.ObjectiveStatus
import com.pushblock.app.progress.ProgressModel
import com.pushblock.app.progress.Span
import com.pushblock.app.progress.StreakSource
import com.pushblock.app.progress.WeekObjectives
import com.pushblock.app.stats.CrossedRange
import com.pushblock.app.stats.DayCalendar
import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.FrozenDay
import com.pushblock.app.stats.StatsBook
import com.pushblock.app.stats.StatsData
import com.pushblock.app.time.DayCause
import com.pushblock.app.time.DayChange
import com.pushblock.app.time.Moment
import com.pushblock.app.usage.ServiceWatch
import com.pushblock.app.usage.Unmonitored
import com.pushblock.app.xp.XpContext
import com.pushblock.app.xp.XpEngine
import com.pushblock.app.xp.XpEntry
import com.pushblock.app.xp.XpLedgerView
import com.pushblock.app.xp.XpSource
import com.pushblock.app.xp.XpState
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/*
 * Phase 4b (PLAN_horloge_serie.md §16.3, §16.6) : verdict d'un jour, série, semaine, Progrès, badges de série, mesure des coupures.
 * Tests purs (aucun Android).
 */

private const val IG = "com.instagram.android"
private const val MIN = 60_000L
private val LIMITS = mapOf(IG to 15 * MIN)
private val T = LocalDate.of(2026, 11, 5).toEpochDay() // jeudi : aujourd'hui

private fun closed(ok: Boolean, eligible: Boolean = true, unmonitoredMs: Long = 0L) =
    DayStats(frozen = FrozenDay(0L, LIMITS, 50, ok, if (eligible) setOf(IG) else emptySet()), unmonitoredMs = unmonitoredMs)

private fun data(cal: DayCalendar = DayCalendar(), vararg d: Pair<Long, DayStats>) = StatsData(mapOf(*d), cal)

private fun v(s: StatsData, day: Long, blocked: Boolean = false) = DayVerdict.of(s, day, T, LIMITS, blocked)

/** Les 6 règles du §16.3, dans l'ordre ; ligne contre plage ; série, record, semaine et Progrès lisent le même verdict. */
class DayVerdictTest {
    @Test fun regle1_a_venir_et_aujourdhui_jamais_fige() {
        val s = data(DayCalendar(), T - 1 to closed(true), T to closed(false))
        assertEquals(VerdictKind.A_VENIR, v(s, T + 1).kind)
        // P3 A : un `frozen` posé sur aujourd'hui (horloge avancée puis revenue) est ignoré : règle du jour en cours.
        assertEquals(DayVerdict(VerdictKind.AUJOURDHUI), v(s, T))
        val defi = data(DayCalendar(), T to DayStats(challenges = 1, pushUps = 10))
        assertEquals(listOf<DayFailure>(DayFailure.BlockChallenges(1)), v(defi, T).failures)
        assertEquals(listOf<DayFailure>(DayFailure.AppBlockedNow), v(data(DayCalendar(), T to DayStats()), T, blocked = true).failures)
        // Q41 : aujourd'hui, plus de 15 min sans surveillance = « déjà raté ».
        val coupe = data(DayCalendar(), T to DayStats(unmonitoredMs = 16 * MIN))
        assertEquals(DayVerdict(VerdictKind.AUJOURDHUI, listOf(DayFailure.NotMonitored)), v(coupe, T))
        assertFalse(v(coupe, T).counts)
    }

    @Test fun regle2_hors_serie_avant_le_depart_meme_avec_une_ligne() {
        // t0, t1 : jours provisoires décalés (§16.2), lignes closes validées mais avant confirmed_from.
        val s = data(DayCalendar(confirmedFrom = T - 2), T - 4 to closed(true), T - 3 to closed(true), T - 2 to closed(true))
        assertEquals(VerdictKind.HORS_SERIE, v(s, T - 5).kind) // avant la première ligne
        assertEquals(VerdictKind.HORS_SERIE, v(s, T - 4).kind)
        assertEquals(VerdictKind.HORS_SERIE, v(s, T - 3).kind)
        assertEquals(VerdictKind.VALIDE, v(s, T - 2).kind)
        assertEquals("série : R − 2 et R − 1 n'en font pas partie", 2, HomeLogic.streak(s, T, LIMITS, false))
        assertEquals(T - 2, DayVerdict.startOf(s, T))
    }

    @Test fun regle3_ligne_presente() {
        val s = data(
            DayCalendar(crossed = listOf(CrossedRange(T - 6, T - 1, true))),
            T - 6 to closed(true), // ligne dans une plage sautée : la ligne l'emporte
            T - 5 to closed(false),
            T - 4 to DayStats(perApp = mapOf(IG to 20 * MIN), usageMs = 20 * MIN), // pas encore clos : règle actuelle
            T - 3 to closed(true, unmonitoredMs = 15 * MIN), // pile 15 min : toléré
            T - 2 to closed(true, unmonitoredMs = 15 * MIN + 1), // au-delà : raté même figé validé
        )
        assertEquals(VerdictKind.VALIDE, v(s, T - 6).kind)
        assertEquals(VerdictKind.RATE, v(s, T - 5).kind)
        assertEquals(listOf<DayFailure>(DayFailure.AppOverLimit(IG, 20 * MIN, 15 * MIN)), v(s, T - 4).failures)
        assertEquals(VerdictKind.VALIDE, v(s, T - 3).kind)
        assertEquals(DayVerdict(VerdictKind.RATE, listOf(DayFailure.NotMonitored)), v(s, T - 2))
    }

    @Test fun regles4_5_6_jours_sans_ligne() {
        val s = data(
            DayCalendar(
                crossed = listOf(CrossedRange(T - 9, T - 8, true), CrossedRange(T - 6, T - 5, false)),
                gapsKnownFrom = T - 3,
            ),
            T - 10 to closed(true),
        )
        assertEquals("plage sautée (téléphone éteint, heure corrigée)", VerdictKind.SAUTE, v(s, T - 9).kind)
        assertEquals(VerdictKind.SAUTE, v(s, T - 8).kind)
        assertEquals("trou d'avant gaps_known_from (Q35)", VerdictKind.SAUTE, v(s, T - 7).kind)
        assertEquals("plage non sautée (téléphone allumé, rien mesuré)", DayVerdict(VerdictKind.RATE, listOf(DayFailure.NotMonitored)), v(s, T - 6))
        assertEquals(VerdictKind.SAUTE, v(s, T - 4).kind)
        assertEquals("Q34 : à partir de gaps_known_from, pas de ligne = pas surveillé", DayVerdict(VerdictKind.RATE, listOf(DayFailure.NotMonitored)), v(s, T - 3))
        assertEquals(VerdictKind.RATE, v(s, T - 1).kind)
        assertEquals("sans gaps_known_from : sauté", VerdictKind.SAUTE, v(data(DayCalendar(), T - 10 to closed(true)), T - 1).kind)
    }

    @Test fun serie_et_record_a_travers_les_jours_sautes() {
        val skipped = DayCalendar(crossed = listOf(CrossedRange(T - 4, T - 2, true)))
        val s = data(skipped, T - 6 to closed(false), T - 5 to closed(true), T - 1 to closed(true))
        assertEquals("aujourd'hui + T−1 + T−5 (T−4..T−2 sautés), T−6 arrête", 3, HomeLogic.streak(s, T, LIMITS, false))
        val midnight = DayCalendar(crossed = listOf(CrossedRange(T - 4, T - 2, false)))
        assertEquals("même trou, téléphone allumé sans mesure : raté", 2, HomeLogic.streak(data(midnight, T - 6 to closed(false), T - 5 to closed(true), T - 1 to closed(true)), T, LIMITS, false))
        // Record : T−12 ok, T−11 ok, T−10 sauté, T−9 ok, T−8 raté, T−7 ok, T−6 ok, T−5 raté, aujourd'hui seul ensuite.
        val r = data(
            DayCalendar(crossed = listOf(CrossedRange(T - 10, T - 10, true)), gapsKnownFrom = T - 4),
            T - 12 to closed(true), T - 11 to closed(true), T - 9 to closed(true), T - 8 to closed(false),
            T - 7 to closed(true), T - 6 to closed(true), T - 5 to closed(false),
        )
        assertEquals(3, HomeLogic.bestStreak(r, T, LIMITS, false))
        assertEquals("T−4..T−1 sans ligne après gaps_known_from : ratés", 1, HomeLogic.streak(r, T, LIMITS, false))
    }

    @Test fun semaine_sans_donnees_et_pushblock_desactive() {
        val monday = T - 3 // lundi 2 novembre 2026
        val s = data(
            DayCalendar(crossed = listOf(CrossedRange(monday, monday, true)), gapsKnownFrom = monday + 2),
            monday - 1 to closed(true), monday + 1 to closed(true),
        )
        val o = WeekObjectives.build(s, monday, T, LIMITS, false)
        assertEquals(ObjectiveDayState.NO_DATA, o.days[0].state) // sauté
        assertEquals(ObjectiveDayState.VALID, o.days[1].state)
        assertEquals(ObjectiveDayState.FAILED, o.days[2].state) // sans ligne après gaps_known_from
        assertEquals(listOf<DayFailure>(DayFailure.NotMonitored), o.days[2].failures)
        assertEquals("PushBlock désactivé", o.days[2].reason)
        assertEquals(ObjectiveStatus.MISSED, o.status)
        assertEquals("Objectif manqué : mercredi, PushBlock était désactivé. Nouvel essai lundi.", o.headline)
        // Coupure de plus de 15 min sur une ligne, avec une autre cause : les deux sont listées, PushBlock d'abord.
        val both = data(DayCalendar(), monday to DayStats(perApp = mapOf(IG to 27 * MIN), usageMs = 27 * MIN, unmonitoredMs = 20 * MIN))
        val day = WeekObjectives.build(both, monday, T, LIMITS, false).days[0]
        assertTrue(day.reason, day.reason.startsWith("PushBlock désactivé · Instagram +12"))
        // Hors série (avant confirmed_from) : sans données.
        val hors = data(DayCalendar(confirmedFrom = monday + 1), monday to closed(true), monday + 1 to closed(true))
        assertEquals(ObjectiveDayState.NO_DATA, WeekObjectives.build(hors, monday, T, LIMITS, false).days[0].state)
    }

    @Test fun progres_saute_pas_de_donnees_desactive_pas_valide() {
        val s = data(
            DayCalendar(crossed = listOf(CrossedRange(T - 2, T - 2, true)), gapsKnownFrom = T - 1),
            T - 3 to closed(true),
        )
        val src = StreakSource(s, T, LIMITS, false, current = 2, record = 2)
        assertFalse("sauté : pas de données", src.hasData(T - 2))
        assertTrue(src.hasData(T - 1))
        assertEquals("PushBlock désactivé : pas validé", 0L, src.value(T - 1))
        assertEquals("Pas de données pour ce jour.", ProgressModel.build(src, Span.DAY, 2, T).coaching)
        assertEquals(listOf(com.pushblock.app.progress.TextPart("Pas validé", true)), src.parts(src.value(T - 1)))
        assertEquals("aujourd'hui seul : T−1 (PushBlock désactivé) arrête la série", 1, src.streakAt(T))
        assertEquals(1, src.streakAt(T - 3))
    }
}

/** Décision 2 : le temps d'écran total au-delà de sa limite ne fait jamais rater un jour (série, `day_valid`, semaine). */
class Decision2Test {
    @Test fun ecran_total_depasse_applis_sous_leurs_limites_jour_valide() {
        val d = T - 1
        val day = DayStats(usageMs = 10 * MIN, perApp = mapOf(IG to 10 * MIN), screenPerApp = mapOf("com.android.chrome" to 6 * 60 * MIN))
        val frozen = StatsData(mapOf(d to day)).freezeBefore(T, 2 * 60 * MIN, LIMITS, 50, setOf(IG), HomeLogic::dayValid)
        assertTrue(frozen.days.getValue(d).frozen!!.validated)
        assertEquals(VerdictKind.VALIDE, v(frozen, d).kind)
        assertEquals(2, HomeLogic.streak(frozen, T, LIMITS, false))
        val ctx = XpContext(frozen, T, LIMITS, false, 50, null, startDay = d)
        assertTrue(XpEngine.catchUp(XpLedgerView(emptyList()), ctx, 0L).any { it.key == XpEngine.dayValidKey(d) })
        val monday = T - 3
        assertEquals(ObjectiveDayState.VALID, WeekObjectives.build(frozen, monday, T, LIMITS, false).days[(d - monday).toInt()].state)
    }
}

/** P15 : 29 jours clos validés sans appli éligible, Instagram (éligible) ajouté le 30ᵉ : aucun badge de série. */
class P15SerieSansAppliEligibleTest {
    private fun ctx(eligibleDays: Boolean): XpContext {
        val days = (T - 30 until T).associateWith { closed(true, eligible = eligibleDays) }
        return XpContext(StatsData(days), T, LIMITS, false, 50, null, startDay = T - 30, eligibleNow = true)
    }

    @Test fun aucun_badge_de_serie() {
        val c = ctx(eligibleDays = false)
        assertEquals(0, XpEngine.streakOf(c))
        assertTrue(XpEngine.badges(XpLedgerView(emptyList()), c, 0L).none { it.key.contains(":serie:") })
    }

    @Test fun temoin_trente_jours_eligibles_badges() {
        val c = ctx(eligibleDays = true)
        assertEquals(30, XpEngine.streakOf(c))
        val keys = XpEngine.badges(XpLedgerView(emptyList()), c, 0L).map { it.key }
        assertTrue(keys.toString(), keys.contains("badge:serie:1") && keys.contains("badge:serie:2"))
    }
}

/**
 * Q7 et §16.5 : série des badges sur les jours CLOS seulement ; un badge acquis est gardé (et le total d'XP aussi) quand la série
 * recalculée baisse (trous d'historique sautés, jour raté) ; le record sauvegardé ne fait que monter.
 */
class SerieBadgeAcquisTest {
    @Test fun aujourdhui_ne_compte_pas_et_un_jour_ouvert_non_plus() {
        // 6 jours clos validés + aujourd'hui « bon » : 6 (pas de badge de 7 jours avant la clôture d'aujourd'hui).
        val days = (T - 6 until T).associateWith { closed(true) } + (T to DayStats())
        val c = XpContext(StatsData(days), T, LIMITS, false, 50, null, startDay = T - 6)
        assertEquals(6, XpEngine.streakOf(c))
        assertTrue(XpEngine.badges(XpLedgerView(emptyList()), c, 0L).none { it.key.contains(":serie:") })
        // Le lendemain (aujourd'hui clos) : 7, le badge tombe.
        val next = XpContext(StatsData(days + (T to closed(true))), T + 1, LIMITS, false, 50, null, startDay = T - 6)
        assertEquals(7, XpEngine.streakOf(next))
        // Jour validé mais pas encore clos (pas de `frozen`) : arrête la série des badges.
        val open = XpContext(StatsData((T - 6 until T - 1).associateWith { closed(true) } + (T - 1 to DayStats())), T, LIMITS, false, 50, null, startDay = T - 6)
        assertEquals(0, XpEngine.streakOf(open))
        // Un jour sauté est passé, sans compter.
        val withSkip = XpContext(
            StatsData((T - 8 until T).filter { it != T - 4 }.associateWith { closed(true) }, DayCalendar(crossed = listOf(CrossedRange(T - 4, T - 4, true)))),
            T, LIMITS, false, 50, null, startDay = T - 8,
        )
        assertEquals(7, XpEngine.streakOf(withSkip))
    }

    @Test fun badge_et_total_gardes_quand_la_serie_baisse() {
        val badge = XpEntry("badge:serie:1", T - 2, 1L, XpSource.BADGE, 50)
        val view = XpLedgerView(listOf(badge))
        // Série recalculée : 1 seul jour clos validé (T−2 raté).
        val days = mapOf(T - 3 to closed(true), T - 2 to closed(false), T - 1 to closed(true))
        val c = XpContext(StatsData(days), T, LIMITS, false, 50, null, startDay = T - 3)
        assertEquals(1, XpEngine.streakOf(c))
        val added = XpEngine.evaluate(view, c, 2L)
        assertTrue("rien n'est retiré (journal en ajout seul) ; pas de badge recrédité", added.none { it.source == XpSource.BADGE && it.key == badge.key })
        assertEquals(50 + added.sumOf { it.amount }, XpState.from(view.entries + added).totalXp)
        assertEquals("le record sauvegardé ne fait que monter", 10, HomeLogic.streakRecord(stored = 10, computedBest = 3, current = 1))
    }
}

/** Q41, mesure pure : repère, coupure aux minuits de confiance, saut, redémarrage, mort du processus. */
class UnmonitoredMesureTest {
    private val zone = ZoneId.of("Europe/Paris")
    private fun at(day: Long, h: Int, m: Int = 0) = LocalDate.ofEpochDay(day).atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    private fun moment(day: Long, nowMs: Long, elapsed: Long, change: DayChange? = null, rebooted: Boolean = false) =
        Moment(nowMs, elapsed, day, zone, change, rebooted = rebooted)

    @Test fun repere_encode_et_relu() {
        val w = ServiceWatch(7, 123_456L, false)
        assertEquals("7:123456:0", w.encode())
        assertEquals(w, ServiceWatch.decode(w.encode()))
        assertEquals(ServiceWatch(null, 5L, true), ServiceWatch.decode(":5:1"))
        assertNull(ServiceWatch.decode("abc"))
        assertNull(ServiceWatch.decode("7:x:0"))
    }

    @Test fun rien_si_connecte_ou_apres_un_redemarrage() {
        val m = moment(T, at(T, 10), 10_000_000L)
        assertTrue(Unmonitored.parts(ServiceWatch(7, 1_000L, true), 7, m, null).isEmpty())
        assertTrue("autre démarrage", Unmonitored.parts(ServiceWatch(6, 1_000L, false), 7, m, null).isEmpty())
        assertTrue("redémarrage reconnu", Unmonitored.parts(ServiceWatch(7, 1_000L, false), 7, m.copy(rebooted = true), null).isEmpty())
        assertEquals(listOf(T to 10_000_000L - 1_000L), Unmonitored.parts(ServiceWatch(7, 1_000L, false), 7, m, null))
    }

    @Test fun coupee_aux_minuits_et_saut_au_jour_de_depart() {
        // De 23 h 50 (J) à 00 h 20 (J+1) : 10 min sur J, 20 min sur J+1.
        val e0 = 50_000_000L
        val m = moment(T + 1, at(T + 1, 0, 20), e0 + 30 * MIN, DayChange(T, T + 1, DayCause.MIDNIGHT))
        assertEquals(listOf(T to 10 * MIN, T + 1 to 20 * MIN), Unmonitored.parts(ServiceWatch(7, e0, false), 7, m, m.dayChange))
        // Deux minuits : J (10 min), J+1 (24 h), J+2 (20 min).
        val m2 = moment(T + 2, at(T + 2, 0, 20), e0 + 24 * 60 * MIN + 30 * MIN, DayChange(T, T + 2, DayCause.MIDNIGHT))
        assertEquals(listOf(T to 10 * MIN, T + 1 to 24 * 60 * MIN, T + 2 to 20 * MIN), Unmonitored.parts(ServiceWatch(7, e0, false), 7, m2, m2.dayChange))
        // Saut en avant (R4) : tout au jour de départ ; correction d'un jour provisoire : tout au jour corrigé.
        val re = moment(T + 5, at(T + 5, 10), e0 + 30 * MIN, DayChange(T, T + 5, DayCause.REANCHOR))
        assertEquals(listOf(T to 30 * MIN), Unmonitored.parts(ServiceWatch(7, e0, false), 7, re, re.dayChange))
        val co = moment(T, at(T, 10), e0 + 30 * MIN, DayChange(0L, T, DayCause.CORRECTION))
        assertEquals(listOf(T to 30 * MIN), Unmonitored.parts(ServiceWatch(7, e0, false), 7, co, co.dayChange))
    }

    @Test fun mort_du_processus() {
        val saved = ServiceWatch(7, 1_000L, true)
        assertEquals("connecté jusqu'à la mort, coupé ensuite", ServiceWatch(7, 9_000L, false), Unmonitored.afterDeath(saved, 9_000L))
        assertEquals("mort inconnue : depuis le repère (prudent)", ServiceWatch(7, 1_000L, false), Unmonitored.afterDeath(saved, null))
        assertEquals("mort plus ancienne que le repère (autre processus) : depuis le repère", ServiceWatch(7, 1_000L, false), Unmonitored.afterDeath(saved, 500L))
        val off = ServiceWatch(7, 1_000L, false)
        assertEquals("déjà coupé : inchangé", off, Unmonitored.afterDeath(off, 9_000L))
        assertNull(Unmonitored.afterDeath(null, 9_000L))
    }
}

/** Q42 (pur) : `gaps_known_from` posé une seule fois, jamais remplacé, et relu tel quel. */
class GapsKnownFromLivreTest {
    @Test fun pose_une_fois() {
        val b = StatsBook().noteGapsKnownFrom(T + 1)
        assertEquals(T + 1, b.meta.gapsKnownFrom)
        assertEquals(T + 1, b.noteGapsKnownFrom(T + 11).meta.gapsKnownFrom)
        assertEquals("fusion disque / mémoire : le disque d'abord", T + 1, b.meta.mergedWith(StatsBook().noteGapsKnownFrom(T + 5).meta).gapsKnownFrom)
        assertEquals(T + 1, b.meta.calendar().gapsKnownFrom)
    }
}
