package com.pushblock.app.horloge

import com.pushblock.app.home.HomeLogic
import com.pushblock.app.settings.TimerSettings
import com.pushblock.app.stats.StatsData
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.time.ClockState
import com.pushblock.app.time.TrustedAnchor
import com.pushblock.app.usage.TimerHarness
import com.pushblock.app.usage.UsageSnapshot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Phase 0 du chantier horloge + série (docs/PLAN_horloge_serie.md) : reproduction des problèmes du minuteur.
 * Chaque test décrit le comportement ATTENDU ; vu rouge en phase 0, réactivé en phase 3a. Scénarios et assertions inchangés : seule
 * l'entrée passe par [TimerHarness] (horloge de confiance) et sa source simulée.
 */
class ReproMinuteurTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val ig = "com.instagram.android"
    private val min = 60_000L
    private fun at(d: Int, h: Int, m: Int, s: Int = 0) =
        LocalDateTime.of(2026, 10, d, h, m, s).atZone(zone).toInstant().toEpochMilli()

    private var elapsed = 5_000_000L

    @After fun cleanup() = ClockState.resetForTest()

    /** Minuteur à Paris, Instagram limité à 5 min, 2 jokers par jour. */
    private fun timer() = TimerHarness(zone, elapsedNow = { elapsed }).also {
        it.applySettings(TimerSettings(mapOf(ig to 5 * min), 2), at(29, 9, 0))
    }

    /** Le 29 à 14 h : 5 min d'Instagram (bloqué), les 2 jokers pris, 10 min de défi libre gagnées ; puis retour au lanceur à 14 h 05. */
    private fun blockedWithEverythingUsed(t: TimerHarness): Long {
        t.onSystemState(true, false, at(29, 14, 0))
        t.onForegroundChanged(ig, at(29, 14, 0))
        elapsed += 5 * min
        t.onTick(at(29, 14, 5))
        assertTrue(t.state().isBlocked(ig))
        assertTrue(t.useEmergency(ig, at(29, 14, 5), 0L))
        assertTrue(t.useEmergency(ig, at(29, 14, 5), 0L))
        assertEquals(10 * min, t.earnFreeCredit(10 * min, at(29, 14, 5)))
        t.onForegroundChanged("com.android.launcher", at(29, 14, 5))
        return at(29, 14, 5)
    }

    private fun assertNothingReset(t: TimerHarness) {
        val s = t.state()
        assertEquals("cumul gardé jusqu'au vrai minuit", 5 * min, s.usedMs(ig))
        assertTrue("appli toujours bloquée", s.isBlocked(ig))
        assertEquals("jokers non rechargés", 0, s.emergencyLeft)
        assertEquals("plafond du défi libre non remis à zéro", 10 * min, s.freeCreditMs)
    }

    @Test fun p1_horlogeReglee_sur_23h59_puis_minuit_ne_remet_rien_a_zero() {
        val t = timer()
        blockedWithEverythingUsed(t)
        elapsed += 1_000 // 1 s réelle : l'heure passe de 14 h 05 à 23 h 59 (même jour, aucun contrôle)
        t.refresh(at(29, 23, 59))
        elapsed += 2 * min // 2 min réelles : « minuit » passe
        t.refresh(at(30, 0, 1))
        assertNothingReset(t)
    }

    @Test fun p1_horlogeReculee_a_la_veille_puis_minuit_ne_remet_rien_a_zero() {
        val t = timer()
        blockedWithEverythingUsed(t)
        elapsed += 1_000 // 1 s réelle : l'heure recule au 28 à 23 h 50
        t.refresh(at(28, 23, 50))
        elapsed += 11 * min // 11 min réelles : « minuit » du 28 au 29 passe
        t.refresh(at(29, 0, 1))
        assertNothingReset(t)
    }

    /**
     * Fuseaux choisis à 25 h d'écart (UTC−11 et UTC+14) : leurs dates diffèrent à tout instant. Phase 3 : le fuseau change dans la
     * source simulée (plus de `TimeZone.setDefault`), l'horloge de confiance est publiée dans `ClockState` comme dans l'appli.
     */
    private inline fun withZoneChange(block: (TimerHarness, Long) -> Unit) {
        val t = TimerHarness(zone = ZoneId.of("Pacific/Pago_Pago"), elapsedNow = { elapsed }, publish = true)
        val now = at(29, 12, 0)
        t.refresh(now)
        t.clock.zone = ZoneId.of("Pacific/Kiritimati")
        elapsed += 1_000
        t.refresh(now + 1_000)
        block(t, now)
    }

    @Test fun p2_changement_de_fuseau_un_seul_aujourdhui() {
        withZoneChange { t, _ ->
            assertEquals("le minuteur et les stats doivent avoir le même jour", StatsRepository.todayEpoch(), t.snapshot().dayEpoch)
        }
    }

    @Test fun p2_changement_de_fuseau_ne_clot_pas_le_jour_du_minuteur() {
        withZoneChange { t, _ ->
            val timerDay = t.snapshot().dayEpoch
            val stats = StatsData().addUsage(timerDay, ig, min)
                .freezeBefore(StatsRepository.todayEpoch(), 0L, mapOf(ig to 15 * min), 50, null, HomeLogic::dayValid)
            assertNull("le jour en cours du minuteur ne doit pas être clos (ni validé)", stats.days[timerDay]?.frozen)
        }
    }

    /** Phase 3 : la grâce est en elapsedRealtime ; « maintenant » pour l'appli à bloquer est donc l'elapsed courant. */
    @Test fun p7_joker_de_5_min_ne_dure_que_5_min_reelles_meme_si_l_heure_recule() {
        val t = timer()
        t.onSystemState(true, false, at(29, 14, 0))
        t.onForegroundChanged(ig, at(29, 14, 0))
        elapsed += 5 * min
        t.onTick(at(29, 14, 5))
        assertTrue(t.useEmergency(ig, at(29, 14, 5), 5 * min))
        t.onForegroundChanged("com.android.launcher", at(29, 14, 5))
        elapsed += 1_000 // l'heure recule de 3 h (même jour : aucun contrôle)
        t.refresh(at(29, 11, 5))
        elapsed += 6 * min // 6 min réelles : le joker de 5 min est fini
        val now = at(29, 11, 11)
        t.refresh(now)
        assertEquals("le blocage doit revenir après 5 min réelles", ig, t.state().blockTarget(elapsed))
    }

    /**
     * Téléphone éteint 3 min après un démarrage, redémarré dans la nuit, déverrouillé le matin 6 h après ce démarrage :
     * elapsedRealtime (6 h) dépasse le dernier sauvegardé (3 min), le redémarrage n'est pas reconnu.
     * Attendu (décision du 15/11) : nouveau jour par la borne basse, sans confirmation : la dernière heure de confiance (29 à 21 h)
     * plus les 6 h écoulées depuis le démarrage donnent le 30 à 3 h, minuit est donc réellement passé.
     * Phase 3 : instantané sans ancre, donc par la migration (graine du 29 à 21 h).
     */
    @Test fun p11_redemarrage_avec_elapsed_plus_grand_est_reconnu() {
        val day29 = java.time.Instant.ofEpochMilli(at(29, 12, 0)).atZone(zone).toLocalDate().toEpochDay()
        val snap = UsageSnapshot(
            used = mapOf(ig to 5 * min), dayEpoch = day29, thresholds = mapOf(ig to 5 * min), graceUntil = mapOf(ig to 0L),
            lastWallMs = at(29, 21, 0), lastElapsedMs = 3 * min, emergencyLeft = 0, emergencyPerDay = 2,
        )
        elapsed = 6 * 60 * min
        val t = TimerHarness(zone, elapsedNow = { elapsed })
        t.restore(snap, at(30, 7, 0))
        val s = t.state()
        assertEquals("cumul du nouveau jour à 0", 0L, s.usedMs(ig))
        assertTrue("appli débloquée au nouveau jour", !s.isBlocked(ig))
        assertEquals("jokers rechargés", 2, s.emergencyLeft)
    }

    /** Variante ajoutée en phase 3 (§15.7) : le vrai cas, ancre sauvegardée et `BOOT_COUNT` qui change (elapsed plus grand). */
    @Test fun p11_redemarrage_avec_elapsed_plus_grand_reconnu_par_le_numero_de_demarrage() {
        val day29 = java.time.Instant.ofEpochMilli(at(29, 12, 0)).atZone(zone).toLocalDate().toEpochDay()
        val anchor = TrustedAnchor(
            wallMs = at(29, 21, 0), elapsedMs = 3 * min, bootCount = 41, zoneId = zone.id, trustedDay = day29,
            lastElapsedMs = 3 * min, lastNowMs = at(29, 21, 0),
        )
        val snap = UsageSnapshot(
            used = mapOf(ig to 5 * min), dayEpoch = day29, thresholds = mapOf(ig to 5 * min),
            emergencyLeft = 0, emergencyPerDay = 2, anchor = anchor.encode(),
        )
        elapsed = 6 * 60 * min
        val t = TimerHarness(zone, elapsedNow = { elapsed })
        t.clock.bootCount = 42
        t.restore(snap, at(30, 7, 0))
        val s = t.state()
        assertTrue("redémarrage reconnu", t.last!!.rebooted)
        assertEquals("cumul du nouveau jour à 0", 0L, s.usedMs(ig))
        assertTrue("appli débloquée au nouveau jour", !s.isBlocked(ig))
        assertEquals("jokers rechargés", 2, s.emergencyLeft)
    }

    /**
     * Triche (décision Q2 du 15/11) : le 29 à 14 h 05, tout est consommé ; date avancée d'un jour, puis redémarrage du téléphone.
     * Le minuteur est restauré après ce redémarrage, sans aucune confirmation du nouveau jour (ni heure réseau, ni heure automatique).
     * Attendu : cumuls, blocage, jokers et plafond intacts.
     */
    @Test fun p11_redemarrage_date_avancee_non_confirmee_ne_remet_rien_a_zero() {
        val day29 = java.time.Instant.ofEpochMilli(at(29, 12, 0)).atZone(zone).toLocalDate().toEpochDay()
        val snap = UsageSnapshot(
            used = mapOf(ig to 5 * min), dayEpoch = day29, thresholds = mapOf(ig to 5 * min), graceUntil = mapOf(ig to 0L),
            lastWallMs = at(29, 14, 5), lastElapsedMs = 10 * 60 * min, emergencyLeft = 0, emergencyPerDay = 2,
            freeCreditMs = 10 * min,
        )
        elapsed = 2 * min // redémarrage : elapsedRealtime repart de zéro
        val t = TimerHarness(zone, elapsedNow = { elapsed })
        t.restore(snap, at(30, 14, 8))
        assertNothingReset(t)
    }

    @Test fun p13_saut_d_horloge_pendant_le_comptage_ne_compte_pas_de_temps() {
        val t = TimerHarness(zone, elapsedNow = { elapsed })
        t.onSystemState(true, false, at(29, 14, 0))
        t.onForegroundChanged(ig, at(29, 14, 0))
        elapsed += 1_000
        t.onTick(at(29, 14, 0, 1))
        elapsed += 1_000 // 1 s réelle, mais l'heure automatique corrige de +40 min
        t.onTick(at(29, 14, 40, 2))
        assertEquals("seules les 2 s réelles comptent", 2_000L, t.state().usedMs(ig))
    }
}
