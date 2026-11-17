package com.pushblock.app.horloge

import com.pushblock.app.home.WeeklyGoals
import com.pushblock.app.settings.TimerSettings
import com.pushblock.app.time.AnchorMigration
import com.pushblock.app.time.DayCause
import com.pushblock.app.time.DayChange
import com.pushblock.app.time.Moment
import com.pushblock.app.time.splitAtDayStart
import com.pushblock.app.usage.ScreenTimeHarness
import com.pushblock.app.usage.TimerHarness
import com.pushblock.app.usage.UsageSnapshot
import com.pushblock.app.usage.UsageTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/*
 * Phase 3a du chantier horloge + série (docs/PLAN_horloge_serie.md §15.7) : horloge de confiance branchée sur le minuteur et le
 * temps d'écran. Tests purs (TimerHarness = même ClockDriver que UsageTracker).
 */

private val paris: ZoneId = ZoneId.of("Europe/Paris")
private const val IG = "com.instagram.android"
private const val YT = "com.google.android.youtube"
private const val MIN = 60_000L
private const val HOUR = 60 * MIN

private fun at(d: Int, h: Int, m: Int, s: Int = 0, month: Int = 10) =
    LocalDateTime.of(2026, month, d, h, m, s).atZone(paris).toInstant().toEpochMilli()

private fun day(d: Int, month: Int = 10) = LocalDate.of(2026, month, d).toEpochDay()

/** Migration d'un téléphone déjà installé (§15.2, Q26). */
class AnchorMigrationTest {
    private var elapsed = 5_000_000L

    private fun snap(lastWall: Long, lastElapsed: Long, dayEpoch: Long, grace: Map<String, Long> = mapOf(IG to 0L)) = UsageSnapshot(
        used = mapOf(IG to 3 * MIN), dayEpoch = dayEpoch, thresholds = mapOf(IG to 15 * MIN), graceUntil = grace,
        lastWallMs = lastWall, lastElapsedMs = lastElapsed, emergencyLeft = 1, emergencyPerDay = 2,
    )

    @Test fun meme_demarrage_graine_avancee_par_r1() {
        val h = TimerHarness(paris, elapsedNow = { elapsed })
        val seedElapsed = elapsed
        elapsed += 10 * MIN
        h.restore(snap(at(29, 14, 0), seedElapsed, day(29)), at(29, 14, 10))
        val t = h.driver.last!!
        assertEquals(at(29, 14, 10), t.nowMs)
        assertEquals(day(29), t.day)
        assertTrue(t.coherent)
        assertFalse(t.unconfirmed)
        assertFalse("la migration n'est jamais provisoire", t.provisional)
        assertEquals("cumul gardé (même jour)", 3 * MIN, h.state().usedMs(IG))
    }

    @Test fun redemarrage_graine_puis_borne_basse() {
        val h = TimerHarness(paris, elapsedNow = { elapsed })
        elapsed = 2 * MIN
        h.restore(snap(at(29, 14, 0), 9_000_000L, day(29)), at(30, 9, 0))
        val t = h.driver.last!!
        assertTrue(h.last!!.rebooted)
        assertTrue(t.unconfirmed)
        assertEquals("borne basse : graine + temps de ce démarrage", at(29, 14, 2), t.nowMs)
        assertEquals(day(29), t.day)
        assertEquals("rien remis à zéro sans confirmation", 3 * MIN, h.state().usedMs(IG))
    }

    @Test fun sans_lastWallMs_premiere_ancre_comme_une_installation_neuve() {
        assertNull(AnchorMigration.seed(Long.MIN_VALUE, 1L, day(29), paris))
        assertNull(AnchorMigration.seed(1L, Long.MIN_VALUE, day(29), paris))
        val h = TimerHarness(paris, elapsedNow = { elapsed })
        h.restore(snap(Long.MIN_VALUE, Long.MIN_VALUE, day(29)), at(29, 14, 0))
        assertTrue("installation neuve sans heure réseau : jour provisoire", h.driver.anchor!!.provisional)
        assertEquals(day(29), h.last!!.day)
    }

    @Test fun ancienne_grace_murale_convertie_et_bornee() {
        val wall = at(29, 14, 0)
        val e = 7_000_000L
        val got = AnchorMigration.graceFromWall(
            mapOf("a" to wall + 3 * MIN, "b" to wall + 30 * MIN, "c" to wall - MIN, "d" to 0L), wall, e, 5 * MIN,
        )
        assertEquals(mapOf("a" to e + 3 * MIN, "b" to e + 5 * MIN, "c" to 0L, "d" to 0L), got)
        // Par le chargement : le joker en cours reste actif 3 min de temps réel.
        val h = TimerHarness(paris, elapsedNow = { elapsed })
        val seedElapsed = elapsed
        elapsed += MIN
        h.restore(snap(at(29, 13, 59), seedElapsed, day(29), mapOf(IG to at(29, 14, 3))), at(29, 14, 0))
        assertEquals(elapsed + 3 * MIN, h.state().graceEndElapsed(IG))
    }

    @Test fun jamais_provisoire_heure_reseau_adoptee_sans_correction_ni_recul_du_jour() {
        // Téléphone en avance d'une heure au moment de la mise à jour, le 30 à 0 h 30 ; heure réseau : le 29 à 23 h 30.
        val h = TimerHarness(paris, elapsedNow = { elapsed })
        val seedElapsed = elapsed
        elapsed += MIN
        h.clock.networkMs = at(29, 23, 31)
        h.restore(snap(at(30, 0, 30), seedElapsed, day(30)), at(30, 0, 31))
        val m = h.last!!
        assertNull("aucun changement de jour, pas de CORRECTION", m.dayChange)
        assertNull(m.correctionMs)
        assertEquals("le jour ne recule pas (R5)", day(30), m.day)
        assertFalse(h.driver.anchor!!.provisional)
        assertEquals("l'ancre est posée sur l'heure réseau", at(29, 23, 31), h.driver.anchor!!.wallMs)
        assertEquals("l'heure de confiance stagne", at(30, 0, 31), m.nowMs)
    }

    @Test fun grace_a_travers_un_redemarrage_reste_diminue() {
        // Fin à 1 000 000 + 10 min, dernier avancement à 1 000 000 + 2 min : reste 8 min ; 3 min depuis le démarrage → reste 5 min.
        val got = AnchorMigration.graceAfterReboot(mapOf("a" to 1_000_000L + 10 * MIN, "b" to 0L), 1_000_000L + 2 * MIN, 3 * MIN)
        assertEquals(mapOf("a" to 8 * MIN, "b" to 0L), got)
        assertEquals(mapOf("a" to 0L), AnchorMigration.graceAfterReboot(mapOf("a" to 1_000_000L + 10 * MIN), 1_000_000L + 2 * MIN, 9 * MIN))
    }
}

/** Les quatre causes du §15.4, une ligne du tableau par test : minuteur et temps d'écran. */
class DayCauseTimerTest {
    private var elapsed = 5_000_000L
    private val usage = mutableMapOf<Pair<Long, String>, Long>()
    private val screen = mutableMapOf<Pair<Long, String>, Long>()

    private fun harness() = TimerHarness(
        paris, elapsedNow = { elapsed }, onUsage = { d, p, ms -> usage.merge(d to p, ms, Long::plus) },
    )

    private fun screenHarness() = ScreenTimeHarness(paris, elapsedNow = { elapsed }, onUsage = { d, p, ms -> screen.merge(d to p, ms, Long::plus) })

    /** Instagram limité à 5 min, ouvert à [start] ; 5 min réelles plus tard il est bloqué, un joker (durée 0) est pris. */
    private fun blockedAndJokerUsed(h: TimerHarness, start: Long) {
        h.applySettings(TimerSettings(mapOf(IG to 5 * MIN), 2), start)
        h.onSystemState(true, false, start)
        h.onForegroundChanged(IG, start)
        elapsed += 5 * MIN
        h.onTick(start + 5 * MIN)
        assertTrue(h.state().isBlocked(IG))
        assertTrue(h.useEmergency(IG, start + 5 * MIN, 0L))
    }

    @Test fun midnight_remise_a_zero_et_coupe() {
        val h = harness()
        val s = screenHarness()
        blockedAndJokerUsed(h, at(29, 23, 50)) // bloquée : le comptage continue (joker de durée 0)
        s.sync(YT, true, false, at(29, 23, 55))
        elapsed += 8 * MIN
        h.onTick(at(30, 0, 3))
        s.sync(YT, true, false, at(30, 0, 3))
        assertEquals(DayChange(day(29), day(30), DayCause.MIDNIGHT), h.last!!.dayChange)
        val st = h.state()
        assertEquals("seul l'après-minuit compte au nouveau jour", 3 * MIN, st.usedMs(IG))
        assertEquals("jokers rechargés", 2, st.emergencyLeft)
        assertEquals(10 * MIN, usage[day(29) to IG])
        assertEquals(3 * MIN, usage[day(30) to IG])
        assertEquals(5 * MIN, screen[day(29) to YT])
        assertEquals(3 * MIN, screen[day(30) to YT])
    }

    @Test fun reboot_heure_confirmee_remise_a_zero() {
        val h = harness()
        h.clock.networkMs = at(29, 22, 0) // ancre confirmée (pas provisoire) dès le premier avancement
        blockedAndJokerUsed(h, at(29, 22, 0))
        assertFalse(h.driver.anchor!!.provisional)
        val snap = h.snapshot()
        elapsed = 2 * MIN // téléphone éteint la nuit
        val h2 = harness()
        h2.clock.networkMs = at(30, 8, 0)
        h2.restore(snap, at(30, 8, 0))
        assertEquals(DayCause.REBOOT, h2.last!!.dayChange!!.cause)
        val st = h2.state()
        assertEquals(0L, st.usedMs(IG))
        assertFalse(st.isBlocked(IG))
        assertEquals(2, st.emergencyLeft)
    }

    /** Q22 révisée : jour provisoire, nuit éteinte, heure réseau au matin → REBOOT, remise à zéro ; les lignes restent sur leur jour. */
    @Test fun jour_provisoire_nuit_eteinte_reseau_au_matin_reboot_remise_a_zero() {
        val h = harness() // installation neuve sans heure réseau : jour provisoire
        blockedAndJokerUsed(h, at(29, 22, 0))
        assertTrue(h.driver.anchor!!.provisional)
        assertEquals(mapOf((day(29) to IG) to 5 * MIN), usage)
        val snap = h.snapshot()
        elapsed = 2 * MIN
        val h2 = harness()
        h2.clock.networkMs = at(30, 7, 2)
        h2.restore(snap, at(30, 7, 2))
        assertEquals(DayChange(day(29), day(30), DayCause.REBOOT), h2.last!!.dayChange)
        assertEquals(0L, h2.state().usedMs(IG))
        assertFalse(h2.state().isBlocked(IG))
        assertEquals(2, h2.state().emergencyLeft)
        assertEquals("lignes laissées sur leur jour, rien déplacé", mapOf((day(29) to IG) to 5 * MIN), usage)
    }

    @Test fun reanchor_heure_reseau_en_avant_remise_a_zero() {
        // Graine de migration (pas encore confirmée par le réseau dans ce démarrage) ; l'heure réseau dit le lendemain matin.
        val h = harness()
        val seedElapsed = elapsed
        elapsed += MIN
        h.clock.networkMs = at(30, 9, 0)
        val snap = UsageSnapshot(
            used = mapOf(IG to 5 * MIN), dayEpoch = day(29), thresholds = mapOf(IG to 5 * MIN),
            lastWallMs = at(29, 23, 0), lastElapsedMs = seedElapsed, emergencyLeft = 0, emergencyPerDay = 2,
        )
        h.restore(snap, at(29, 23, 1))
        assertEquals(DayChange(day(29), day(30), DayCause.REANCHOR), h.last!!.dayChange)
        assertEquals(0L, h.state().usedMs(IG))
        assertEquals(2, h.state().emergencyLeft)
    }

    /**
     * P24 : un changement de jour qui n'est pas un vrai minuit fait avancer la semaine des objectifs (avant : `weekStart` restait
     * sur l'ancienne semaine jusqu'au minuit cohérent suivant). Dimanche 1er novembre au soir → lundi 2 au matin.
     */
    @Test fun p24_semaine_avancee_au_reanchor_et_au_reboot() {
        // REANCHOR : graine de migration, l'heure réseau dit le lundi matin.
        val h = harness()
        val seedElapsed = elapsed
        elapsed += MIN
        h.clock.networkMs = at(2, 9, 0, month = 11)
        val snap = UsageSnapshot(
            used = mapOf(IG to MIN), dayEpoch = day(1, 11), thresholds = mapOf(IG to 5 * MIN), weekStart = WeeklyGoals.mondayOf(day(1, 11)),
            lastWallMs = at(1, 23, 0, month = 11), lastElapsedMs = seedElapsed, emergencyLeft = 2, emergencyPerDay = 2,
        )
        h.restore(snap, at(1, 23, 1, month = 11))
        assertEquals(DayCause.REANCHOR, h.last!!.dayChange!!.cause)
        assertEquals("nouvelle semaine", day(2, 11), h.state().weekStart)

        // REBOOT : heure confirmée le dimanche soir, téléphone éteint la nuit, heure réseau le lundi matin.
        val r = harness()
        r.clock.networkMs = at(1, 22, 0, month = 11)
        blockedAndJokerUsed(r, at(1, 22, 0, month = 11))
        assertEquals(WeeklyGoals.mondayOf(day(1, 11)), r.state().weekStart)
        val rs = r.snapshot()
        elapsed = 2 * MIN
        val r2 = harness()
        r2.clock.networkMs = at(2, 8, 0, month = 11)
        r2.restore(rs, at(2, 8, 0, month = 11))
        assertEquals(DayCause.REBOOT, r2.last!!.dayChange!!.cause)
        assertEquals("nouvelle semaine", day(2, 11), r2.state().weekStart)
    }

    /**
     * CORRECTION (installation neuve, jour provisoire, pas de redémarrage) : téléphone réglé au lundi 2 novembre, vrai jour le
     * dimanche 1er. Pas de remise à zéro ; la semaine recule (seul cas) ; l'intervalle en cours va entièrement au vrai jour.
     */
    @Test fun correction_pas_de_remise_a_zero_semaine_qui_recule_intervalle_au_vrai_jour() {
        val h = harness()
        val s = screenHarness()
        val phone = at(2, 14, 0, month = 11)
        blockedAndJokerUsed(h, phone)
        assertEquals(WeeklyGoals.mondayOf(day(2, 11)), h.state().weekStart)
        s.sync(YT, true, false, phone + 5 * MIN)
        elapsed += 4 * MIN
        h.clock.networkMs = at(1, 14, 9, month = 11)
        s.clock.networkMs = at(1, 14, 9, month = 11)
        h.onTick(phone + 9 * MIN)
        s.sync(YT, true, false, phone + 9 * MIN)
        val c = h.last!!.dayChange!!
        assertEquals(DayCause.CORRECTION, c.cause)
        assertEquals(day(2, 11), c.from)
        assertEquals(day(1, 11), c.to)
        val st = h.state()
        assertEquals("cumul gardé", 9 * MIN, st.usedMs(IG))
        assertEquals("jokers gardés", 1, st.emergencyLeft)
        assertEquals("la semaine recule", WeeklyGoals.mondayOf(day(1, 11)), st.weekStart)
        assertEquals("intervalle en cours entièrement au vrai jour", 4 * MIN, usage[day(1, 11) to IG])
        assertEquals(4 * MIN, screen[day(1, 11) to YT])
        assertNull("rien de coupé côté jour provisoire au temps d'écran", screen[day(2, 11) to YT])
    }
}

/** Coupe d'un intervalle compté au changement de jour (§15.4) : somme des deux parts = durée elapsed, toujours. */
class CoupeMinuitTest {
    private var elapsed = 5_000_000L

    @Test fun formule_pure() {
        val m = Moment(at(30, 0, 3), 0L, day(30), paris)
        assertEquals(2 * MIN to 3 * MIN, splitAtDayStart(5 * MIN, m))
        assertEquals("durée plus courte que le temps depuis minuit : tout au nouveau jour", 0L to MIN, splitAtDayStart(MIN, m))
        assertEquals(0L to 0L, splitAtDayStart(-5L, m))
    }

    @Test fun stagnation_l_heure_de_confiance_ne_mesure_rien() {
        // Heure de confiance figée 1 min après minuit, 30 min réelles comptées : 1 min au nouveau jour, 29 à l'ancien.
        val m = Moment(at(30, 0, 1), 0L, day(30), paris)
        val (old, new) = splitAtDayStart(30 * MIN, m)
        assertEquals(MIN, new)
        assertEquals(29 * MIN, old)
        assertEquals(30 * MIN, old + new)
    }

    @Test fun changement_de_fuseau_vers_l_est_pendant_le_comptage() {
        val got = mutableMapOf<Long, Long>()
        val h = TimerHarness(paris, elapsedNow = { elapsed }, onUsage = { d, _, ms -> got.merge(d, ms, Long::plus) })
        h.applySettings(TimerSettings(mapOf(IG to 60 * MIN), 2), at(29, 23, 30))
        h.onForegroundChanged(IG, at(29, 23, 30))
        elapsed += 10 * MIN
        h.clock.zone = ZoneId.of("Asia/Tokyo") // 7 h 40 le 30 à Tokyo
        h.onTick(at(29, 23, 40))
        assertEquals(DayCause.MIDNIGHT, h.last!!.dayChange!!.cause)
        assertEquals(day(30), h.last!!.day)
        assertEquals("somme = durée elapsed", 10 * MIN, got.values.sum())
        assertEquals("depuis minuit à Tokyo bien plus que 10 min : tout au nouveau jour", 10 * MIN, got[day(30)])
    }

    @Test fun saut_de_2_min_a_23h59_dans_la_tolerance() {
        val got = mutableMapOf<Long, Long>()
        val h = TimerHarness(paris, elapsedNow = { elapsed }, onUsage = { d, _, ms -> got.merge(d, ms, Long::plus) })
        h.applySettings(TimerSettings(mapOf(IG to 60 * MIN), 2), at(29, 23, 57, 30))
        h.onForegroundChanged(IG, at(29, 23, 57, 30))
        elapsed += MIN // vrai 23 h 58 min 30 s, téléphone corrigé de +2 min : 0 h 0 min 30 s
        h.onTick(at(30, 0, 0, 30))
        assertEquals(DayCause.MIDNIGHT, h.last!!.dayChange!!.cause)
        assertEquals(30_000L, got[day(29)])
        assertEquals(30_000L, got[day(30)])
        assertEquals("somme = 1 min elapsed", MIN, got.values.sum())
    }
}

/** Grâce et joker en elapsedRealtime (§15.5, Q25, Q32). */
class GraceElapsedTest {
    private var elapsed = 5_000_000L

    private fun blockedWithJoker(h: TimerHarness, start: Long, jokerMs: Long) {
        h.applySettings(TimerSettings(mapOf(IG to 5 * MIN), 2), start)
        h.onForegroundChanged(IG, start)
        elapsed += 5 * MIN
        h.onTick(start + 5 * MIN)
        assertTrue(h.useEmergency(IG, start + 5 * MIN, jokerMs))
        h.onForegroundChanged("launcher", start + 5 * MIN)
    }

    @Test fun joker_a_travers_un_redemarrage_reste_diminue_du_temps_de_demarrage() {
        val h = TimerHarness(paris, elapsedNow = { elapsed })
        blockedWithJoker(h, at(29, 14, 0), 5 * MIN)
        val snap = h.snapshot()
        elapsed = 2 * MIN // redémarrage : au moins 2 min se sont écoulées
        val h2 = TimerHarness(paris, elapsedNow = { elapsed })
        h2.restore(snap, at(29, 14, 8))
        assertTrue(h2.last!!.rebooted)
        assertEquals("reste 5 min − 2 min de démarrage", 5 * MIN, h2.state().graceEndElapsed(IG))
        assertNull(h2.state().blockTarget(4 * MIN))
        assertEquals(IG, h2.state().blockTarget(5 * MIN))
    }

    @Test fun joker_pendant_une_stagnation_dure_le_temps_reel() {
        // Migration : téléphone 3 h en avance à la mise à jour, heure réseau juste : l'heure de confiance stagne 3 h.
        val h = TimerHarness(paris, elapsedNow = { elapsed })
        val seedElapsed = elapsed
        elapsed += MIN
        h.clock.networkMs = at(29, 11, 1)
        val snap = UsageSnapshot(
            used = mapOf(IG to 5 * MIN), dayEpoch = day(29), thresholds = mapOf(IG to 5 * MIN),
            lastWallMs = at(29, 14, 0), lastElapsedMs = seedElapsed, emergencyLeft = 2, emergencyPerDay = 2,
        )
        h.restore(snap, at(29, 14, 1))
        val frozen = h.last!!.nowMs
        assertTrue(h.useEmergency(IG, at(29, 14, 1), 5 * MIN))
        elapsed += 6 * MIN
        h.clock.networkMs = at(29, 11, 7)
        h.refresh(at(29, 14, 7))
        assertEquals("l'heure de confiance stagne", frozen, h.last!!.nowMs)
        assertEquals("le joker de 5 min est fini après 6 min réelles", IG, h.state().blockTarget(elapsed))
    }
}

/** Sauvegarde forcée et cadence en elapsed (§15.2). */
class SauvegardeTest {
    private fun m(elapsed: Long, nowMs: Long = at(29, 14, 0), change: DayChange? = null, correction: Long? = null) =
        Moment(nowMs, elapsed, day(29), paris, change, correction)

    @Test fun forcee_quand_une_appli_devient_bloquee() {
        assertTrue(UsageTracker.shouldSave(false, m(1_000L), emptySet(), setOf(IG), stopped = false, pending = false, lastSaveElapsedMs = 1_000L))
        assertFalse(UsageTracker.shouldSave(false, m(1_000L), setOf(IG), setOf(IG), stopped = false, pending = false, lastSaveElapsedMs = 1_000L))
    }

    @Test fun forcee_au_changement_de_jour_et_a_la_correction() {
        assertTrue(UsageTracker.shouldSave(false, m(1_000L, change = DayChange(day(28), day(29), DayCause.MIDNIGHT)), emptySet(), emptySet(), false, false, 1_000L))
        assertTrue(UsageTracker.shouldSave(false, m(1_000L, correction = 3 * HOUR), emptySet(), emptySet(), false, false, 1_000L))
    }

    @Test fun cadence_en_elapsed_un_saut_d_heure_ne_declenche_ni_ne_bloque() {
        // 9 s réelles, mais l'heure a sauté d'un jour : pas de sauvegarde.
        assertFalse(UsageTracker.shouldSave(false, m(10_000L, nowMs = at(30, 14, 0)), emptySet(), emptySet(), false, pending = true, lastSaveElapsedMs = 1_000L))
        // 10 s réelles, l'heure a reculé d'un jour : sauvegarde.
        assertTrue(UsageTracker.shouldSave(false, m(11_000L, nowMs = at(28, 14, 0)), emptySet(), emptySet(), false, pending = true, lastSaveElapsedMs = 1_000L))
        assertFalse("rien en attente", UsageTracker.shouldSave(false, m(60_000L), emptySet(), emptySet(), false, pending = false, lastSaveElapsedMs = 1_000L))
    }
}
