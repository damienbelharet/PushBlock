package com.pushblock.app.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Horloge de confiance (docs/PLAN_horloge_serie.md §5, §9, décisions du §12). Tout est factice : heure réelle, heure du
 * téléphone, elapsedRealtime, numéro de démarrage, fuseau, heure réseau, « Heure automatique », niveau d'API.
 */
class TrustedClockTest {
    private val paris = ZoneId.of("Europe/Paris")
    private val kiritimati = ZoneId.of("Pacific/Kiritimati") // UTC+14
    private val sec = 1_000L
    private val min = 60 * sec
    private val hour = 60 * min
    private val dayMs = 24 * hour

    private fun at(d: Int, h: Int, m: Int, s: Int = 0, month: Int = 10) =
        LocalDateTime.of(2026, month, d, h, m, s).atZone(paris).toInstant().toEpochMilli()

    private fun day(d: Int, month: Int = 10) = LocalDate.of(2026, month, d).toEpochDay()

    // Le monde factice. L'heure du téléphone = heure réelle + décalage choisi par l'utilisateur.
    private var real = at(29, 14, 0)
    private var shift = 0L
    private var elapsed = 5_000_000L
    private var boot: Int? = 97
    private var zone = paris
    private var online = false
    private var autoTime = true
    private var api = 34

    private var anchor: TrustedAnchor? = null
    private val changes = mutableListOf<DayChange>()

    private fun reading() = ClockReading(real + shift, elapsed, boot, zone, if (online) real else null, autoTime, api)

    /** Une lecture : l'ancre passe par son texte à chaque fois, comme si elle était sauvegardée puis relue. */
    private fun tick(): TrustedTime {
        val t = TrustedClock.advance(anchor, reading())
        anchor = TrustedAnchor.decode(t.anchor.encode())
        assertEquals("aller-retour de l'ancre", t.anchor, anchor)
        t.dayChange?.let { changes += it }
        return t
    }

    /** Du temps réel passe, sans lecture. */
    private fun sleep(ms: Long) {
        real += ms
        elapsed += ms
    }

    /** Du temps réel passe, avec une lecture à chaque pas. */
    private fun live(ms: Long, step: Long = 10 * min): TrustedTime {
        var left = ms
        var t: TrustedTime? = null
        while (left > 0) {
            val d = minOf(step, left)
            sleep(d)
            left -= d
            t = tick()
        }
        return t!!
    }

    /** L'utilisateur règle l'heure du téléphone. */
    private fun setPhone(ms: Long) {
        shift = ms - real
    }

    /** Téléphone éteint [offMs], puis rallumé depuis [upMs]. */
    private fun reboot(offMs: Long, upMs: Long = 2 * min) {
        real += offMs + upMs
        elapsed = upMs
        boot = boot?.plus(1)
    }

    // ---------- Première ancre, R1, R2, R3 ----------

    @Test fun premiere_ancre_sur_la_lecture() {
        val t = tick()
        assertEquals(real, t.nowMs)
        assertEquals(day(29), t.day)
        assertTrue(t.coherent)
        assertFalse(t.unconfirmed)
        assertTrue("sans heure réseau : jour provisoire", t.provisional)
        assertNull(t.dayChange)
    }

    @Test fun premiere_ancre_confirmee_pas_provisoire() {
        online = true
        assertFalse(tick().provisional)
        anchor = null
        online = false
        api = 32 // « Heure automatique » activée avant l'API 33
        assertFalse(tick().provisional)
        anchor = null
        autoTime = false
        assertTrue(tick().provisional)
    }

    @Test fun r1_horloge_coherente_l_ancre_avance() {
        tick()
        val t = live(3 * hour)
        assertTrue(t.coherent)
        assertEquals(real, t.nowMs)
        assertEquals(real, t.anchor.wallMs)
        assertEquals(elapsed, t.anchor.elapsedMs)
        assertTrue(changes.isEmpty())
    }

    @Test fun r2_recul_l_ancre_ne_bouge_pas_et_l_heure_de_confiance_est_l_heure_attendue() {
        tick()
        live(hour) // 15 h
        setPhone(at(29, 9, 0))
        sleep(10 * min)
        val t = tick()
        assertFalse(t.coherent)
        assertEquals("heure attendue = ancre + temps écoulé", at(29, 15, 10), t.nowMs)
        assertEquals("l'ancre ne bouge pas", at(29, 15, 0), t.anchor.wallMs)
        assertEquals(day(29), t.day)
    }

    @Test fun r3_retour_dans_la_tolerance_coherente_sans_trace() {
        tick()
        live(hour)
        setPhone(at(29, 9, 0))
        live(30 * min)
        shift = 30 * sec // l'heure automatique revient, à 30 s près
        val t = tick()
        assertTrue(t.coherent)
        assertEquals(real + 30 * sec, t.nowMs)
        assertEquals(real + 30 * sec, t.anchor.wallMs)
        assertNull(t.anchor.aheadSinceMs)
        assertTrue(changes.isEmpty())
    }

    @Test fun petite_correction_reseau_acceptee() {
        tick()
        live(hour)
        shift = -30 * sec
        val t = tick()
        assertTrue(t.coherent)
        assertEquals(real - 30 * sec, t.nowMs)
        assertEquals(real - 30 * sec, t.anchor.wallMs)
    }

    // ---------- Budget d'écart ----------

    @Test fun derive_lente_par_petits_sauts_bornee_par_le_budget() {
        tick()
        var t: TrustedTime? = null
        repeat(30) { // +1 min 50 s toutes les 10 min, chaque saut sous la tolérance : le téléphone finit 55 min en avance
            shift += 110 * sec
            t = live(10 * min)
        }
        assertEquals(55 * min, shift)
        val gained = t!!.nowMs - real
        assertTrue("l'heure de confiance n'a pas suivi au-delà du budget (gagné : $gained ms)", gained in 1..TrustedClock.DRIFT_BUDGET_MS)
        assertFalse(t.coherent)
        assertEquals(day(29), t.day)
    }

    @Test fun budget_en_arriere_puis_reconstitution_sur_24_h() {
        tick()
        shift = -110 * sec
        assertTrue(tick().coherent)
        shift = -220 * sec
        assertTrue(tick().coherent)
        shift = -330 * sec
        assertFalse("troisième saut : budget de 5 min dépassé", tick().coherent)
        shift = -220 * sec
        var t = tick()
        assertTrue(t.coherent)
        assertEquals(-220 * sec * TrustedClock.DRIFT_SCALE, t.anchor.driftScaled)
        t = live(12 * hour)
        assertEquals("12 h : 2 min 30 s reconstituées", -70 * sec * TrustedClock.DRIFT_SCALE, t.anchor.driftScaled)
        t = live(12 * hour)
        assertEquals("24 h : budget entier", 0L, t.anchor.driftScaled)
        shift = -330 * sec
        assertTrue(tick().coherent)
        shift = -440 * sec
        assertTrue(tick().coherent)
        shift = -550 * sec
        assertFalse(tick().coherent)
    }

    @Test fun reconstitution_du_budget_independante_de_la_frequence_des_avancements() {
        tick()
        shift = 60 * sec
        val start = tick().anchor
        assertEquals(60 * sec * TrustedClock.DRIFT_SCALE, start.driftScaled)
        val r0 = reading()
        var a = start
        for (i in 1..1000) a = TrustedClock.advance(a, r0.copy(wallMs = r0.wallMs + i * 100, elapsedMs = r0.elapsedMs + i * 100)).anchor
        val once = TrustedClock.advance(start, r0.copy(wallMs = r0.wallMs + 100 * sec, elapsedMs = r0.elapsedMs + 100 * sec)).anchor
        assertEquals("1 000 avancements de 100 ms = un avancement de 100 s", once, a)
        assertEquals((60 * sec * TrustedClock.DRIFT_SCALE) - 100 * sec, a.driftScaled)
    }

    // ---------- Recul ----------

    @Test fun horloge_reglee_sur_23h59_du_meme_jour_puis_minuit_le_jour_ne_change_pas() {
        tick()
        live(5 * min)
        setPhone(at(29, 23, 59))
        sleep(sec)
        tick()
        val t = live(2 * min, step = 30 * sec) // le téléphone affiche le 30 à 0 h 01
        assertEquals(day(30), TrustedClock.dayOf(real + shift, paris))
        assertEquals(day(29), t.day)
        assertEquals(real, t.nowMs)
        assertTrue(changes.isEmpty())
    }

    @Test fun recul_a_la_veille_puis_minuit_le_jour_ne_recule_pas_et_ne_change_pas() {
        tick()
        live(5 * min)
        setPhone(at(28, 23, 50))
        sleep(sec)
        assertEquals(day(29), tick().day)
        val t = live(11 * min, step = min) // le téléphone repasse « minuit » du 28 au 29
        assertEquals(day(29), t.day)
        assertTrue(changes.isEmpty())
    }

    @Test fun recul_durable_de_3_jours_les_jours_changent_au_vrai_minuit_sans_reancrage() {
        tick()
        shift = -3 * dayMs
        var t = live(10 * hour + min, step = 30 * min) // vrai 30 à 0 h 01
        assertEquals(day(30), t.day)
        assertEquals(listOf(DayChange(day(29), day(30), DayCause.MIDNIGHT)), changes)
        live(23 * hour + 58 * min, step = 30 * min) // vrai 30 à 23 h 59
        assertEquals(1, changes.size)
        t = live(24 * hour + 2 * min, step = 30 * min) // vrai 1er novembre à 0 h 01
        assertEquals(day(29) + 3, t.day)
        assertEquals(3, changes.size)
        assertTrue(changes.all { it.cause == DayCause.MIDNIGHT && it.crossed.isEmpty() })
        assertEquals(real, t.nowMs)
        assertFalse(t.coherent)
        assertEquals("jamais de réancrage en arrière sur l'heure du téléphone", at(29, 14, 0), t.anchor.wallMs)
    }

    // ---------- Avance (R2, R4) ----------

    @Test fun avance_d_un_jour_puis_retour_rien_ne_change_avant_le_vrai_minuit() {
        tick()
        shift = dayMs
        var t = tick()
        assertFalse(t.coherent)
        assertEquals(day(29), t.day)
        shift = 0
        t = tick()
        assertTrue(t.coherent)
        assertEquals(day(29), t.day)
        assertTrue(changes.isEmpty())
        t = live(10 * hour + min)
        assertEquals(day(30), t.day)
        assertEquals(listOf(DayChange(day(29), day(30), DayCause.MIDNIGHT)), changes)
        assertTrue(changes[0].crossed.isEmpty())
    }

    private fun avanceStable(days: Long) {
        tick()
        shift = days * dayMs
        tick()
        var t = live(23 * hour + 50 * min)
        assertFalse("avant H : incohérente", t.coherent)
        assertEquals("avant H : heure de confiance = heure réelle", real, t.nowMs)
        assertEquals("avant H : le jour a changé au vrai minuit seulement", day(30), t.day)
        assertEquals(listOf(DayChange(day(29), day(30), DayCause.MIDNIGHT)), changes)
        t = live(10 * min) // H = 24 h de temps réel avec un écart stable
        assertTrue(t.coherent)
        assertEquals(real + shift, t.nowMs)
        assertEquals(day(30) + days, t.day)
        val jump = t.dayChange!!
        assertEquals(DayChange(day(30), day(30) + days, DayCause.REANCHOR), jump)
        assertEquals("jours enjambés", days - 1, jump.crossed.count().toLong())
        assertEquals(day(30) + 1, jump.crossed.first)
        assertTrue("les jours enjambés sont sautés", jump.crossedSkipped)
    }

    @Test fun r4_avance_de_30_jours_reancrage_apres_h_jours_enjambes_sautes() = avanceStable(30)

    @Test fun r4_avance_de_400_jours_reancrage_apres_h_jours_enjambes_sautes() = avanceStable(400)

    @Test fun r4_ecart_en_avant_qui_change_h_repart() {
        tick()
        shift = 3 * dayMs
        tick()
        live(23 * hour)
        shift = 3 * dayMs + hour // l'écart change : il n'est plus stable
        tick()
        var t = live(23 * hour) // 46 h réelles au total, mais seulement 23 h avec le nouvel écart
        assertFalse(t.coherent)
        assertEquals(real, t.nowMs)
        assertEquals(day(31), t.day)
        assertTrue(changes.all { it.cause == DayCause.MIDNIGHT })
        t = live(hour)
        assertEquals(DayChange(day(31), day(29) + 5, DayCause.REANCHOR), t.dayChange)
    }

    @Test fun meme_demarrage_trois_jours_sans_lecture_jours_enjambes_non_sautes() {
        tick()
        sleep(3 * dayMs) // service coupé, téléphone allumé
        val c = tick().dayChange!!
        assertEquals(DayChange(day(29), day(29) + 3, DayCause.MIDNIGHT), c)
        assertEquals(2, c.crossed.count())
        assertFalse("téléphone allumé : pas « sauté » (Q4)", c.crossedSkipped)
    }

    // ---------- Fuseau (R6) et heure d'été ----------

    @Test fun fuseau_vers_l_est_date_en_avant_adoptee() {
        real = at(29, 20, 0)
        tick()
        zone = ZoneId.of("Asia/Tokyo") // 30 à 4 h
        var t = tick()
        assertEquals(day(30), t.day)
        assertTrue(t.coherent)
        assertEquals(real, t.nowMs)
        t = live(19 * hour + 59 * min)
        assertEquals(day(30), t.day)
        t = live(min) // minuit à Tokyo
        assertEquals(day(31), t.day)
        assertEquals(2, changes.size)
    }

    @Test fun fuseau_vers_l_ouest_date_en_arriere_ignoree() {
        real = at(29, 1, 0)
        tick()
        zone = ZoneId.of("America/New_York") // 28 à 20 h
        assertEquals(day(29), tick().day)
        var t = live(4 * hour + min) // 29 à 0 h 01 à New York : déjà le jour de confiance
        assertEquals(day(29), t.day)
        assertTrue(changes.isEmpty())
        t = live(24 * hour)
        assertEquals(day(30), t.day)
        assertEquals(1, changes.size)
    }

    @Test fun fuseau_aller_retour_un_seul_debut_de_journee_gagne() {
        real = at(29, 13, 0)
        tick()
        zone = kiritimati // 30 à 2 h
        assertEquals(day(30), tick().day)
        zone = paris
        assertEquals(day(30), tick().day)
        var t = live(11 * hour + min) // 30 à 0 h 01 à Paris : pas de second changement
        assertEquals(day(30), t.day)
        assertEquals(1, changes.size)
        t = live(24 * hour)
        assertEquals(day(31), t.day)
        assertEquals(2, changes.size)
    }

    @Test fun fuseau_aller_retour_chaque_apres_midi_pendant_7_jours_au_plus_un_jour_de_plus() {
        real = at(29, 9, 0)
        tick()
        repeat(7) {
            live(6 * hour, step = hour) // 15 h à Paris
            zone = kiritimati
            tick()
            live(hour)
            zone = paris
            tick()
            live(17 * hour, step = hour) // 9 h le lendemain
        }
        // Sans changement de fuseau : 7 minuits en 7 jours réels.
        assertTrue("au plus un changement de jour de plus (obtenu : ${changes.size})", changes.size <= 7 + 1)
        assertTrue(anchor!!.trustedDay <= day(29) + 7 + 1)
        assertTrue(changes.all { it.to == it.from + 1 })
    }

    @Test fun heure_d_ete_jour_de_23_h() {
        real = at(28, 12, 0, month = 3)
        tick()
        assertEquals(day(28, 3), live(11 * hour + 59 * min + 59 * sec).day)
        assertEquals(day(29, 3), live(sec).day)
        assertEquals(day(29, 3), live(22 * hour + 59 * min + 59 * sec).day) // le 29 mars 2026 dure 23 h
        assertEquals(day(30, 3), live(sec).day)
        assertEquals(2, changes.size)
    }

    @Test fun heure_d_hiver_jour_de_25_h() {
        real = at(24, 12, 0)
        tick()
        assertEquals(day(24), live(11 * hour + 59 * min + 59 * sec).day)
        assertEquals(day(25), live(sec).day)
        assertEquals(day(25), live(24 * hour + 59 * min + 59 * sec).day) // le 25 octobre 2026 dure 25 h
        assertEquals(day(26), live(sec).day)
        assertEquals(2, changes.size)
    }

    // ---------- Redémarrage (R8) : borne basse, puis confirmation ----------

    @Test fun redemarrage_heure_de_confiance_egale_borne_basse_heure_du_telephone_ignoree() {
        tick()
        reboot(5 * hour)
        val t = tick()
        assertTrue(t.unconfirmed)
        assertFalse(t.coherent)
        assertEquals("dernière heure de confiance + temps depuis le démarrage", at(29, 14, 2), t.nowMs)
        assertEquals(day(29), t.day)
        assertNull(t.dayChange)
    }

    @Test fun redemarrage_apres_plusieurs_heures_incoherentes_la_borne_basse_compte_ces_heures() {
        tick()
        live(hour) // 15 h : dernier point cohérent
        setPhone(at(29, 9, 0))
        val before = live(3 * hour) // 18 h réelles, ancre restée à 15 h
        assertEquals(at(29, 15, 0), before.anchor.wallMs)
        assertEquals(3 * hour, before.anchor.lastElapsedMs - before.anchor.elapsedMs)
        reboot(2 * hour, upMs = 5 * min)
        val t = tick()
        assertEquals("15 h + 3 h vues avant l'arrêt + 5 min depuis le démarrage", at(29, 18, 5), t.nowMs)
        assertTrue(t.unconfirmed)
    }

    @Test fun redemarrage_dans_la_nuit_confirme_par_l_heure_reseau_nouveau_jour() {
        real = at(29, 21, 0)
        tick()
        reboot(9 * hour + 58 * min)
        online = true
        val t = tick()
        assertEquals(day(30), t.day)
        assertEquals(real, t.nowMs)
        assertFalse(t.unconfirmed)
        assertEquals(DayChange(day(29), day(30), DayCause.REBOOT), t.dayChange)
        assertTrue(t.dayChange!!.crossed.isEmpty())
    }

    @Test fun telephone_eteint_3_jours_jours_enjambes_sautes() {
        real = at(29, 21, 0)
        tick()
        reboot(3 * dayMs)
        online = true
        val c = tick().dayChange!!
        assertEquals(DayChange(day(29), day(29) + 3, DayCause.REBOOT), c)
        assertEquals(listOf(day(30), day(31)), c.crossed.toList())
        assertTrue(c.crossedSkipped)
    }

    @Test fun p11_redemarrage_avec_elapsed_plus_grand_nouveau_jour_par_la_borne_basse() {
        real = at(29, 21, 0)
        elapsed = 3 * min
        tick()
        real = at(30, 7, 0)
        elapsed = 6 * hour // plus grand que le dernier sauvegardé
        boot = 98
        var t = tick()
        assertTrue("redémarrage reconnu par le numéro", t.unconfirmed)
        assertEquals("borne basse : 21 h + 6 h", at(30, 3, 0), t.nowMs)
        assertEquals("nouveau jour sans confirmation", DayChange(day(29), day(30), DayCause.MIDNIGHT), t.dayChange)
        online = true
        t = tick()
        assertEquals(real, t.nowMs)
        assertFalse(t.unconfirmed)
        assertNull(t.dayChange)
    }

    @Test fun p11_sans_numero_de_demarrage_le_jour_change_quand_meme_avec_le_temps_ecoule() {
        boot = null
        real = at(29, 21, 0)
        elapsed = 3 * min
        tick()
        real = at(30, 7, 0)
        elapsed = 6 * hour // redémarrage invisible : pas de numéro, elapsedRealtime plus grand
        val t = tick()
        assertFalse(t.coherent)
        assertEquals("au moins 5 h 57 se sont écoulées", at(29, 21, 0) + 5 * hour + 57 * min, t.nowMs)
        assertEquals(DayChange(day(29), day(30), DayCause.MIDNIGHT), t.dayChange)
    }

    @Test fun baisse_d_elapsed_egale_redemarrage_meme_avec_un_numero_identique() {
        elapsed = 10 * hour
        tick()
        sleep(hour)
        elapsed = 2 * min // le numéro lu reste 97
        assertTrue(tick().unconfirmed)
    }

    @Test fun numero_de_demarrage_qui_devient_illisible() {
        tick()
        boot = null
        var t = live(hour)
        assertFalse("pas de faux redémarrage", t.unconfirmed)
        assertEquals("l'ancien numéro est gardé", 97, t.anchor.bootCount)
        real += 8 * hour
        elapsed = 2 * min // vrai redémarrage, toujours sans numéro : reconnu par la baisse d'elapsedRealtime
        t = tick()
        assertTrue(t.unconfirmed)
        assertNull(t.anchor.bootCount)
        boot = 98 // le numéro redevient lisible : pas de second redémarrage
        sleep(min)
        val lower = t.nowMs + min
        t = tick()
        assertEquals(lower, t.nowMs)
        assertEquals(98, t.anchor.bootCount)
    }

    @Test fun redemarrage_date_avancee_non_confirmee_seuls_les_vrais_minuits_changent_le_jour() {
        tick()
        shift = dayMs // triche : date avancée d'un jour, puis redémarrage
        reboot(min)
        var t = tick()
        assertEquals(day(29), t.day)
        assertTrue(t.unconfirmed)
        assertNull(t.dayChange)
        t = live(9 * hour + 56 * min) // vrai 29 à 23 h 59
        assertEquals(day(29), t.day)
        assertTrue("rien avant le vrai minuit", changes.isEmpty())
        t = live(13 * hour) // vrai 30 à 12 h 59
        assertEquals(day(30), t.day)
        assertEquals(listOf(DayChange(day(29), day(30), DayCause.MIDNIGHT)), changes)
        assertTrue(t.unconfirmed)
    }

    @Test fun redemarrage_date_avancee_puis_heure_reseau_la_triche_ne_donne_rien() {
        tick()
        shift = dayMs
        reboot(min)
        assertEquals(day(29), tick().day)
        online = true
        val t = tick()
        assertEquals(real, t.nowMs)
        assertEquals(day(29), t.day)
        assertFalse(t.unconfirmed)
        assertFalse(t.coherent)
        assertTrue(changes.isEmpty())
        assertEquals(day(30), live(10 * hour).day) // puis le vrai minuit
        assertEquals(listOf(DayChange(day(29), day(30), DayCause.MIDNIGHT)), changes)
    }

    @Test fun redemarrage_hors_ligne_puis_heure_reseau_jours_jusqu_a_l_heure_confirmee_sautes() {
        real = at(29, 21, 0)
        tick()
        reboot(2 * dayMs) // vrai 31 à 21 h 02, sans réseau
        var t = tick()
        assertEquals(at(29, 21, 2), t.nowMs)
        t = live(3 * hour) // la borne basse passe minuit
        assertEquals(listOf(DayChange(day(29), day(30), DayCause.MIDNIGHT)), changes)
        online = true
        t = tick() // vrai 1er novembre à 0 h 02
        assertEquals(real, t.nowMs)
        assertEquals(DayChange(day(30), day(29) + 3, DayCause.REBOOT), t.dayChange)
        val c = t.dayChange!!
        assertEquals(listOf(day(31)), c.crossed.toList())
        assertTrue(c.crossedSkipped)
    }

    @Test fun hors_ligne_48_h_apres_un_redemarrage_deux_minuits_non_sautes() {
        tick()
        reboot(min) // vrai 29 à 14 h 03, API 34, jamais d'heure réseau
        val t = live(48 * hour, step = hour)
        assertEquals(day(31), t.day)
        assertEquals(listOf(DayChange(day(29), day(30), DayCause.MIDNIGHT), DayChange(day(30), day(31), DayCause.MIDNIGHT)), changes)
        assertTrue(changes.none { it.crossedSkipped })
    }

    @Test fun r4_ecart_en_avant_stable_24_h_vaut_confirmation_sans_reseau() {
        real = at(29, 21, 0)
        tick()
        reboot(8 * hour) // nuit éteinte : vrai 30 à 5 h 02, borne basse 29 à 21 h 02
        tick()
        var t = live(23 * hour + 50 * min)
        assertTrue(t.unconfirmed)
        assertEquals(real - 8 * hour, t.nowMs)
        assertEquals(listOf(DayChange(day(29), day(30), DayCause.MIDNIGHT)), changes)
        t = live(10 * min) // 24 h de temps réel avec un écart stable de 8 h
        assertFalse(t.unconfirmed)
        assertTrue(t.coherent)
        assertEquals(real, t.nowMs)
        assertEquals(DayChange(day(30), day(31), DayCause.REBOOT), t.dayChange)
    }

    @Test fun redemarrage_a_23h59_du_meme_jour_non_confirme_minuit_ne_change_pas_le_jour() {
        tick()
        setPhone(at(29, 23, 59))
        reboot(0, upMs = 30 * sec)
        var t = tick()
        assertEquals(day(29), t.day)
        t = live(2 * min, step = 30 * sec) // le téléphone affiche le 30
        assertEquals(day(30), TrustedClock.dayOf(real + shift, paris))
        assertEquals(day(29), t.day)
        assertEquals(at(29, 14, 2, 30), t.nowMs)
        assertTrue(changes.isEmpty())
    }

    @Test fun fuseau_change_pendant_un_redemarrage_non_confirme() {
        real = at(29, 20, 0)
        tick()
        reboot(min)
        assertEquals(day(29), tick().day)
        zone = ZoneId.of("Asia/Tokyo") // borne basse 20 h 02 à Paris = 30 à 4 h 02 à Tokyo
        var t = tick()
        assertTrue(t.unconfirmed)
        assertEquals("R6 s'applique à la borne basse", DayChange(day(29), day(30), DayCause.MIDNIGHT), t.dayChange)
        online = true
        t = tick()
        assertFalse(t.unconfirmed)
        assertEquals(day(30), t.day)
        assertNull(t.dayChange)
    }

    @Test fun redemarrage_heure_avant_l_ancre_1970_borne_basse_puis_heure_reseau() {
        tick()
        live(hour) // 15 h
        reboot(8 * hour)
        setPhone(100_000L) // pile vide : 1970
        var t = tick()
        assertFalse(t.coherent)
        assertTrue(t.unconfirmed)
        assertEquals(at(29, 15, 2), t.nowMs)
        assertEquals(day(29), t.day)
        online = true
        t = tick()
        assertEquals("réancrage sur l'heure réseau", real, t.nowMs)
        assertEquals(day(29), t.day)
        t = live(hour) // vrai minuit (il est 23 h 02)
        assertEquals(day(30), t.day)
        assertEquals(listOf(DayChange(day(29), day(30), DayCause.MIDNIGHT)), changes)
    }

    // ---------- Avant l'API 33 : « Heure automatique » ----------

    @Test fun avant_l_api_33_heure_automatique_confirme_en_repartant_de_l_heure_du_telephone() {
        api = 32
        online = true // ignorée avant l'API 33
        autoTime = false
        real = at(29, 21, 0)
        tick()
        reboot(9 * hour + 58 * min)
        shift = 5 * min
        var t = tick()
        assertEquals("ni heure réseau ni heure du téléphone : borne basse", at(29, 21, 2), t.nowMs)
        assertEquals(day(29), t.day)
        assertTrue(t.unconfirmed)
        autoTime = true
        t = tick()
        assertEquals("on repart de l'heure du téléphone", real + 5 * min, t.nowMs)
        assertFalse(t.unconfirmed)
        assertTrue(t.coherent)
        assertEquals(DayChange(day(29), day(30), DayCause.REBOOT), t.dayChange)
    }

    @Test fun avant_l_api_33_triche_heure_auto_coupee_date_avancee_redemarrage_heure_auto_reactivee_en_ligne() {
        api = 32
        tick() // « Heure automatique » activée : première ancre confirmée
        autoTime = false
        shift = dayMs
        assertEquals(day(29), tick().day)
        reboot(min)
        var t = tick()
        assertTrue(t.unconfirmed)
        assertEquals(day(29), t.day)
        autoTime = true
        shift = 0 // en ligne : le téléphone corrige son heure
        t = tick()
        assertFalse(t.unconfirmed)
        assertEquals(real, t.nowMs)
        assertEquals(day(29), t.day)
        assertTrue("aucun nouveau jour", changes.isEmpty())
    }

    // ---------- Première ancre : jour provisoire ----------

    @Test fun premiere_ancre_3_jours_en_avance_puis_heure_reseau_jour_reel_puis_minuits_normaux() {
        shift = 3 * dayMs
        var t = tick()
        assertEquals(day(29) + 3, t.day)
        assertTrue(t.provisional)
        live(hour)
        online = true
        t = tick()
        assertEquals(real, t.nowMs)
        assertEquals("jour corrigé en arrière", day(29), t.day)
        assertFalse(t.provisional)
        assertEquals(DayChange(day(29) + 3, day(29), DayCause.REANCHOR), t.dayChange)
        assertTrue(t.dayChange!!.crossed.isEmpty())
        changes.clear()
        t = live(9 * hour + min) // vrai 30 à 0 h 01
        assertEquals(day(30), t.day)
        t = live(24 * hour)
        assertEquals(day(31), t.day)
        assertEquals(listOf(DayChange(day(29), day(30), DayCause.MIDNIGHT), DayChange(day(30), day(31), DayCause.MIDNIGHT)), changes)
    }

    @Test fun jour_provisoire_fini_au_premier_changement_de_jour_puis_le_jour_ne_recule_jamais() {
        shift = 3 * dayMs // première ancre prise avec un téléphone en avance de 3 jours
        assertEquals(day(29) + 3, tick().day)
        var t = live(10 * hour + min, step = hour) // un minuit du téléphone : changement de jour émis
        assertEquals(day(29) + 4, t.day)
        assertFalse(t.provisional)
        online = true
        t = tick()
        assertEquals(real, t.nowMs)
        assertEquals("le jour de confiance ne recule plus", day(29) + 4, t.day)
        assertFalse(t.coherent)
        t = live(4 * dayMs, step = hour) // vrai 3 novembre à 0 h 01
        assertEquals(day(29) + 5, t.day)
        assertEquals("un seul changement de plus : quand la date rattrape le jour de confiance", 2, changes.size)
    }

    @Test fun premiere_ancre_en_1970_corrigee_apres_h() {
        setPhone(100_000L)
        assertEquals(0L, tick().day)
        shift = 0 // l'heure du téléphone devient juste, sans heure réseau
        assertEquals(0L, tick().day)
        var t = live(23 * hour + 50 * min)
        assertFalse(t.coherent)
        t = live(10 * min)
        assertTrue(t.coherent)
        assertEquals(real, t.nowMs)
        assertEquals(day(30), t.day)
        assertEquals(DayCause.REANCHOR, t.dayChange!!.cause)
    }

    // ---------- Heure réseau ----------

    @Test fun heure_reseau_en_avant_reancrage_avec_jours_enjambes_sautes() {
        shift = -3 * dayMs // première ancre prise avec un téléphone en retard de 3 jours
        assertEquals(day(26), tick().day)
        var t = live(10 * hour + min, step = hour) // un minuit du téléphone : le jour n'est plus provisoire
        assertEquals(listOf(DayChange(day(26), day(27), DayCause.MIDNIGHT)), changes)
        online = true
        t = tick()
        assertEquals(real, t.nowMs)
        val c = t.dayChange!!
        assertEquals(DayChange(day(27), day(30), DayCause.REANCHOR), c)
        assertEquals(listOf(day(28), day(29)), c.crossed.toList())
        assertTrue(c.crossedSkipped)
    }

    @Test fun heure_reseau_disponible_l_heure_du_telephone_ne_compte_plus() {
        online = true
        tick()
        shift = dayMs
        val t = live(hour)
        assertEquals(real, t.nowMs)
        assertEquals(day(29), t.day)
        assertFalse(t.coherent)
        assertTrue(changes.isEmpty())
    }

    // ---------- Ancre sauvegardée ----------

    @Test fun ancre_encodee_puis_decodee_identique() {
        val anchors = listOf(
            TrustedAnchor(at(29, 14, 0), 5_000_000L, 97, "Europe/Paris", day(29), 5_000_000L),
            TrustedAnchor(at(29, 14, 0), 0L, null, "America/Argentina/Buenos_Aires", day(29), 7_200_000L, -45_000L, 86_400_000L, at(29, 15, 0), true, false),
            TrustedAnchor(-5L, 12L, 0, "UTC", -1L, 12L, 0L, null, 3L, false, true),
        )
        for (a in anchors) assertEquals(a, TrustedAnchor.decode(a.encode()))
    }

    @Test fun ancre_relue_meme_suite_que_l_ancre_d_origine() {
        tick()
        shift = 2 * dayMs
        live(hour)
        val saved = anchor!!
        sleep(hour)
        assertEquals(TrustedClock.advance(saved, reading()), TrustedClock.advance(TrustedAnchor.decode(saved.encode()), reading()))
    }

    @Test fun ancre_illisible_egale_premiere_ancre() {
        val good = tick().anchor.encode()
        val bad = listOf(
            null, "", "n'importe quoi", "2" + good.drop(1), good.substringBeforeLast('|'), "$good|0",
            good.replace("Europe/Paris", "Nulle/Part"), good.replaceFirst("|", "|x"), good.dropLast(1) + "2",
        )
        sleep(hour)
        val first = TrustedClock.advance(null, reading())
        for (text in bad) {
            assertNull("« $text » doit être illisible", TrustedAnchor.decode(text))
            assertEquals(first, TrustedClock.advance(TrustedAnchor.decode(text), reading()))
        }
        assertNull(first.dayChange)
        assertEquals(real, first.nowMs)
    }

    @Test fun restauration_sur_un_autre_telephone() {
        elapsed = 50 * dayMs
        tick() // téléphone A, le 29 à 14 h
        // Téléphone B le lendemain : autre numéro de démarrage, autre elapsedRealtime.
        real = at(30, 10, 0)
        elapsed = hour
        boot = 3
        var t = tick()
        assertTrue(t.unconfirmed)
        assertEquals("borne basse : 14 h + 1 h", at(29, 15, 0), t.nowMs)
        assertEquals(day(29), t.day)
        online = true
        t = tick()
        assertEquals(day(30), t.day)
        assertEquals(real, t.nowMs)
        assertEquals(3, t.anchor.bootCount)
    }

    // ---------- Module pur ----------

    @Test fun module_pur_aucun_appel_android_ni_horloge_systeme() {
        val files = File("src/main/kotlin/com/pushblock/app/time").listFiles()!!.filter { it.extension == "kt" }
        assertTrue(files.isNotEmpty())
        val forbidden = listOf(
            "import android", "androidx.", "SystemClock", "currentTimeMillis", "nanoTime", ".now(", "systemDefault", "Clock.system", "TimeZone",
        )
        for (f in files) for (word in forbidden) assertFalse("${f.name} contient « $word »", f.readText().contains(word))
    }
}
