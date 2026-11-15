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

    // Le monde factice. Heure du téléphone = heure réelle + shift ; heure réseau = heure réelle + netShift (si en ligne).
    private var real = at(29, 14, 0)
    private var shift = 0L
    private var netShift = 0L
    private var elapsed = 5_000_000L
    private var boot: Int? = 97
    private var zone = paris
    private var online = false
    private var autoTime = true
    private var api = 34

    private var anchor: TrustedAnchor? = null
    private val changes = mutableListOf<DayChange>()
    private var previousNow = Long.MIN_VALUE

    private fun reading() = ClockReading(real + shift, elapsed, boot, zone, if (online) real + netShift else null, autoTime, api)

    /**
     * Une lecture : l'ancre passe par son texte à chaque fois, comme si elle était sauvegardée puis relue.
     * Invariant vérifié à CHAQUE lecture de CHAQUE test : l'heure de confiance ne recule jamais, sauf à la correction d'un jour provisoire.
     */
    private fun tick(): TrustedTime {
        val wasProvisional = anchor?.provisional == true
        val t = TrustedClock.advance(anchor, reading())
        anchor = TrustedAnchor.decode(t.anchor.encode())
        assertEquals("aller-retour de l'ancre", t.anchor, anchor)
        if (!(wasProvisional && !t.provisional)) assertTrue("l'heure de confiance a reculé", t.nowMs >= previousNow)
        previousNow = t.nowMs
        t.dayChange?.let { changes += it }
        return t
    }

    /** Première ancre confirmée par l'heure réseau (ni provisoire ni à confirmer), puis hors ligne. */
    private fun start(): TrustedTime {
        online = true
        val t = tick()
        online = false
        assertFalse(t.provisional)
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
        start()
        val t = live(3 * hour)
        assertTrue(t.coherent)
        assertEquals(real, t.nowMs)
        assertEquals(real, t.anchor.wallMs)
        assertEquals(elapsed, t.anchor.elapsedMs)
        assertTrue(changes.isEmpty())
    }

    @Test fun r2_recul_l_ancre_ne_bouge_pas_et_l_heure_de_confiance_est_l_heure_attendue() {
        start()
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
        start()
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

    @Test fun petite_correction_en_arriere_acceptee_l_heure_de_confiance_stagne_sans_reculer() {
        start()
        live(hour)
        val before = real
        shift = -30 * sec
        var t = tick()
        assertTrue(t.coherent)
        assertEquals("l'ancre suit le téléphone", real - 30 * sec, t.anchor.wallMs)
        assertEquals("l'heure de confiance ne recule pas", before, t.nowMs)
        sleep(10 * sec)
        assertEquals("elle stagne", before, tick().nowMs)
        sleep(min)
        t = tick()
        assertEquals("puis elle suit de nouveau", real - 30 * sec, t.nowMs)
    }

    // ---------- Budget d'écart ----------

    @Test fun derive_lente_par_petits_sauts_bornee_par_le_budget() {
        start()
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
        start()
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
        start()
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
        start()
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
        start()
        live(5 * min)
        setPhone(at(28, 23, 50))
        sleep(sec)
        assertEquals(day(29), tick().day)
        val t = live(11 * min, step = min) // le téléphone repasse « minuit » du 28 au 29
        assertEquals(day(29), t.day)
        assertTrue(changes.isEmpty())
    }

    @Test fun recul_durable_de_3_jours_les_jours_changent_au_vrai_minuit_sans_reancrage() {
        start()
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
        start()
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
        start()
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
        start()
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
        start()
        sleep(3 * dayMs) // service coupé, téléphone allumé
        val c = tick().dayChange!!
        assertEquals(DayChange(day(29), day(29) + 3, DayCause.MIDNIGHT), c)
        assertEquals(2, c.crossed.count())
        assertFalse("téléphone allumé : pas « sauté » (Q4)", c.crossedSkipped)
    }

    // ---------- Fuseau (R6) et heure d'été ----------

    @Test fun fuseau_vers_l_est_date_en_avant_adoptee() {
        real = at(29, 20, 0)
        start()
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
        start()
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
        start()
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
        start()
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
        start()
        assertEquals(day(28, 3), live(11 * hour + 59 * min + 59 * sec).day)
        assertEquals(day(29, 3), live(sec).day)
        assertEquals(day(29, 3), live(22 * hour + 59 * min + 59 * sec).day) // le 29 mars 2026 dure 23 h
        assertEquals(day(30, 3), live(sec).day)
        assertEquals(2, changes.size)
    }

    @Test fun heure_d_hiver_jour_de_25_h() {
        real = at(24, 12, 0)
        start()
        assertEquals(day(24), live(11 * hour + 59 * min + 59 * sec).day)
        assertEquals(day(25), live(sec).day)
        assertEquals(day(25), live(24 * hour + 59 * min + 59 * sec).day) // le 25 octobre 2026 dure 25 h
        assertEquals(day(26), live(sec).day)
        assertEquals(2, changes.size)
    }

    // ---------- Redémarrage (R8) : borne basse, puis confirmation ----------

    @Test fun redemarrage_heure_de_confiance_egale_borne_basse_heure_du_telephone_ignoree() {
        start()
        reboot(5 * hour)
        val t = tick()
        assertTrue(t.unconfirmed)
        assertFalse(t.coherent)
        assertEquals("dernière heure de confiance + temps depuis le démarrage", at(29, 14, 2), t.nowMs)
        assertEquals(day(29), t.day)
        assertNull(t.dayChange)
    }

    @Test fun redemarrage_a_2_min_pres_de_la_borne_basse_confirmation_immediate() {
        start()
        reboot(90 * sec) // éteint 1 min 30 : le téléphone est 1 min 30 en avance sur la borne basse
        var t = tick()
        assertFalse("rien à gagner : confirmé tout de suite", t.unconfirmed)
        assertTrue(t.coherent)
        assertEquals(real, t.nowMs)
        // Au-delà de 2 min : inchangé.
        reboot(3 * min)
        t = tick()
        assertTrue(t.unconfirmed)
        assertEquals(real - 3 * min, t.nowMs)
    }

    @Test fun redemarrage_apres_plusieurs_heures_incoherentes_la_borne_basse_compte_ces_heures() {
        start()
        live(hour) // 15 h : dernier point cohérent
        setPhone(at(29, 9, 0))
        val before = live(3 * hour) // 18 h réelles, ancre restée à 15 h
        assertEquals(at(29, 15, 0), before.anchor.wallMs)
        assertEquals(3 * hour, before.anchor.lastElapsedMs - before.anchor.elapsedMs)
        assertEquals(at(29, 18, 0), before.nowMs)
        reboot(2 * hour, upMs = 5 * min)
        val t = tick()
        assertEquals("15 h + 3 h vues avant l'arrêt + 5 min depuis le démarrage", at(29, 18, 5), t.nowMs)
        assertTrue(t.unconfirmed)
    }

    @Test fun redemarrage_dans_la_nuit_confirme_par_l_heure_reseau_nouveau_jour() {
        real = at(29, 21, 0)
        start()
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
        start()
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
        start()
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
        start()
        real = at(30, 7, 0)
        elapsed = 6 * hour // redémarrage invisible : pas de numéro, elapsedRealtime plus grand
        val t = tick()
        assertFalse(t.coherent)
        assertEquals("au moins 5 h 57 se sont écoulées", at(29, 21, 0) + 5 * hour + 57 * min, t.nowMs)
        assertEquals(DayChange(day(29), day(30), DayCause.MIDNIGHT), t.dayChange)
    }

    @Test fun baisse_d_elapsed_egale_redemarrage_meme_avec_un_numero_identique() {
        elapsed = 10 * hour
        start()
        sleep(hour)
        elapsed = 2 * min // le numéro lu reste 97
        assertTrue(tick().unconfirmed)
    }

    @Test fun numero_de_demarrage_qui_devient_illisible() {
        start()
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
        start()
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
        start()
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
        start()
        reboot(2 * dayMs) // vrai 31 à 21 h 02, sans réseau
        assertEquals(at(29, 21, 2), tick().nowMs)
        live(3 * hour) // la borne basse passe minuit
        assertEquals(listOf(DayChange(day(29), day(30), DayCause.MIDNIGHT)), changes)
        online = true
        val t = tick() // vrai 1er novembre à 0 h 02
        assertEquals(real, t.nowMs)
        val c = t.dayChange!!
        assertEquals(DayChange(day(30), day(29) + 3, DayCause.REBOOT), c)
        assertEquals(listOf(day(31)), c.crossed.toList())
        assertTrue(c.crossedSkipped)
    }

    @Test fun hors_ligne_48_h_apres_un_redemarrage_deux_minuits_non_sautes() {
        start()
        reboot(10 * min) // vrai 29 à 14 h 12, API 34, jamais d'heure réseau
        var t = tick()
        assertTrue(t.unconfirmed)
        t = live(23 * hour, step = hour)
        assertTrue("toujours la borne basse", t.unconfirmed)
        t = live(25 * hour, step = hour)
        assertEquals(day(31), t.day)
        assertEquals(listOf(DayChange(day(29), day(30), DayCause.MIDNIGHT), DayChange(day(30), day(31), DayCause.MIDNIGHT)), changes)
        assertTrue(changes.none { it.crossedSkipped })
    }

    @Test fun r4_ecart_en_avant_stable_24_h_vaut_confirmation_sans_reseau() {
        real = at(29, 21, 0)
        start()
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
        start()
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
        start()
        reboot(10 * min)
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
        start()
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
        real = at(29, 21, 0)
        assertFalse(tick().provisional) // « Heure automatique » activée : première ancre confirmée
        autoTime = false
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

    @Test fun avant_l_api_33_heure_reculee_heure_auto_reactivee_hors_ligne_redemarrage_jamais_sous_la_borne_basse() {
        api = 32
        tick() // 14 h, « Heure automatique » activée
        autoTime = false
        setPhone(at(29, 8, 0))
        tick()
        autoTime = true // hors ligne : le téléphone reste à 8 h
        assertEquals(real, tick().nowMs)
        reboot(min)
        val lower = at(29, 14, 2)
        var t = tick()
        assertFalse("« Heure automatique » confirme", t.unconfirmed)
        assertEquals("l'ancre est posée sur l'heure du téléphone", at(29, 8, 3), t.anchor.wallMs)
        assertEquals("l'heure de confiance ne descend pas sous la borne basse", lower, t.nowMs)
        var steps = 0
        while (real + shift < lower) { // le téléphone met 6 h à rattraper la borne basse
            t = live(10 * min)
            assertEquals("stagne tant que le téléphone est en retard", maxOf(lower, real + shift), t.nowMs)
            steps++
        }
        assertTrue(steps > 30)
        t = live(hour)
        assertEquals("puis suit le téléphone", real + shift, t.nowMs)
        assertEquals(day(29), t.day)
        assertTrue(changes.isEmpty())
    }

    // ---------- Première ancre : jour provisoire (jusqu'à la première confirmation) ----------

    @Test fun premiere_ancre_30_jours_en_avance_un_minuit_puis_heure_reseau_correction_vers_le_vrai_jour() {
        shift = 30 * dayMs
        var t = tick()
        assertEquals(day(29) + 30, t.day)
        assertTrue(t.provisional)
        t = live(10 * hour + min, step = hour) // un minuit du téléphone
        assertEquals(listOf(DayChange(day(29) + 30, day(29) + 31, DayCause.MIDNIGHT)), changes)
        assertTrue("toujours provisoire après un changement de jour", t.provisional)
        online = true
        t = tick() // vrai 30 à 0 h 01
        assertEquals(real, t.nowMs)
        assertEquals(day(30), t.day)
        assertFalse(t.provisional)
        val c = t.dayChange!!
        assertEquals(DayChange(day(29) + 31, day(30), DayCause.CORRECTION, -30 * dayMs), c)
        assertTrue("ce n'est pas un minuit : aucun jour enjambé", c.crossed.isEmpty())
        assertFalse(c.crossedSkipped)
        changes.clear()
        t = live(24 * hour) // minuits normaux ensuite
        assertEquals(day(31), t.day)
        t = live(24 * hour)
        assertEquals(day(29) + 3, t.day)
        assertEquals(listOf(DayChange(day(30), day(31), DayCause.MIDNIGHT), DayChange(day(31), day(29) + 3, DayCause.MIDNIGHT)), changes)
    }

    @Test fun premiere_ancre_en_1970_puis_heure_reseau_correction_sans_jour_enjambe() {
        setPhone(100_000L)
        assertEquals(0L, tick().day)
        live(hour)
        online = true
        val t = tick()
        assertEquals(real, t.nowMs)
        assertEquals(day(29), t.day)
        val c = t.dayChange!!
        assertEquals(DayChange(0L, day(29), DayCause.CORRECTION, real - (100_000L + hour)), c)
        assertTrue(c.crossed.isEmpty())
        assertFalse(t.provisional)
    }

    @Test fun premiere_ancre_en_1970_sans_reseau_corrigee_par_r4_apres_h() {
        setPhone(100_000L)
        assertEquals(0L, tick().day)
        shift = 0 // l'heure du téléphone devient juste, sans heure réseau
        assertEquals(0L, tick().day)
        var t = live(23 * hour + 50 * min)
        assertFalse(t.coherent)
        assertTrue(t.provisional)
        t = live(10 * min)
        assertTrue(t.coherent)
        assertFalse(t.provisional)
        assertEquals(real, t.nowMs)
        assertEquals(day(30), t.day)
        val c = t.dayChange!!
        assertEquals(DayCause.CORRECTION, c.cause)
        assertTrue(c.crossed.isEmpty())
    }

    @Test fun q24_jour_provisoire_corrige_de_3_h_dans_le_meme_jour_aucun_changement_de_jour_mais_correctionMs() {
        shift = 3 * hour // première ancre : le téléphone affiche 17 h au lieu de 14 h
        assertNull(tick().correctionMs)
        assertNull(live(10 * min).correctionMs)
        online = true
        var t = tick()
        assertEquals(real, t.nowMs)
        assertFalse(t.provisional)
        assertNull("même jour : aucun changement de jour", t.dayChange)
        assertEquals("l'écart est quand même transmis", -3 * hour, t.correctionMs)
        t = live(10 * min)
        assertNull("une seule fois", t.correctionMs)
    }

    @Test fun q24_jour_provisoire_confirme_dans_la_tolerance_pas_de_correctionMs() {
        shift = 90 * sec
        tick()
        online = true
        val t = tick()
        assertFalse(t.provisional)
        assertNull(t.dayChange)
        assertNull(t.correctionMs)
    }

    @Test fun q24_correction_avec_changement_de_jour_meme_ecart_des_deux_cotes() {
        shift = 30 * dayMs
        tick()
        online = true
        val t = tick()
        assertEquals(DayChange(day(29) + 30, day(29), DayCause.CORRECTION, -30 * dayMs), t.dayChange)
        assertEquals(-30 * dayMs, t.correctionMs)
    }

    @Test fun q21_avant_l_api_33_jour_provisoire_corrige_depuis_l_heure_du_telephone() {
        api = 32
        autoTime = false
        shift = 3 * dayMs // première ancre sans « Heure automatique » : jour provisoire, 3 jours en avance
        var t = tick()
        assertTrue(t.provisional)
        assertEquals(day(29) + 3, t.day)
        live(hour)
        autoTime = true
        shift = 5 * min // réglage réactivé : le téléphone corrige son heure (à 5 min près)
        t = tick()
        assertFalse(t.provisional)
        assertEquals("on repart de l'heure du téléphone", real + 5 * min, t.nowMs)
        assertEquals(day(29), t.day)
        val c = t.dayChange!!
        assertEquals(DayChange(day(29) + 3, day(29), DayCause.CORRECTION, 5 * min - 3 * dayMs), c)
        assertTrue(c.crossed.isEmpty())
    }

    /** Q22 révisée : jour confirmé en avant du jour provisoire après un redémarrage = REBOOT (jours enjambés sautés), pas CORRECTION. */
    @Test fun q22_ancre_provisoire_redemarrage_puis_heure_reseau_3_jours_plus_tard_reboot_jours_enjambes_sautes() {
        assertTrue(tick().provisional)
        reboot(3 * dayMs) // vrai 1er novembre à 14 h 02
        online = true
        val t = tick()
        assertFalse(t.unconfirmed)
        assertFalse(t.provisional)
        assertEquals(real, t.nowMs)
        assertNull("pas de correction", t.correctionMs)
        val c = t.dayChange!!
        assertEquals("REBOOT, pas CORRECTION", DayChange(day(29), day(29) + 3, DayCause.REBOOT), c)
        assertEquals(listOf(day(30), day(31)), c.crossed.toList())
        assertTrue(c.crossedSkipped)
    }

    /** Q22 révisée : premier jour provisoire, nuit éteinte, heure réseau au matin : un vrai nouveau jour, donc remise à zéro (REBOOT). */
    @Test fun q22_jour_provisoire_nuit_eteinte_reseau_au_matin_reboot_remise_a_zero() {
        real = at(29, 22, 0)
        val first = tick()
        assertTrue(first.provisional)
        assertEquals(day(29), first.day)
        reboot(9 * hour) // vrai 30 à 7 h 02
        var t = tick() // hors ligne : borne basse, toujours le 29
        assertTrue(t.unconfirmed)
        assertEquals(day(29), t.day)
        sleep(min)
        online = true
        t = tick()
        assertFalse(t.unconfirmed)
        assertFalse(t.provisional)
        assertEquals(real, t.nowMs)
        assertEquals(day(30), t.day)
        assertNull(t.correctionMs)
        assertEquals("remise à zéro : REBOOT, aucun jour enjambé", DayChange(day(29), day(30), DayCause.REBOOT), t.dayChange)
        assertTrue(t.dayChange!!.crossed.isEmpty())
    }

    /** Q22 révisée, sens inverse : jour provisoire en avance, redémarrage, heure réseau en arrière : CORRECTION, comme avant. */
    @Test fun q22_jour_provisoire_en_avance_redemarrage_heure_reseau_en_arriere_correction() {
        shift = 3 * dayMs
        assertTrue(tick().provisional)
        reboot(hour)
        online = true
        val t = tick()
        assertFalse(t.unconfirmed)
        assertFalse(t.provisional)
        assertEquals(real, t.nowMs)
        val c = t.dayChange!!
        assertEquals(DayCause.CORRECTION, c.cause)
        assertEquals(day(29) + 3, c.from)
        assertEquals(day(29), c.to)
        assertTrue(c.crossed.isEmpty())
    }

    /** Amendement du 15/11 (§15.4) : installation neuve, jour provisoire, PAS de redémarrage, heure réseau un jour en avant → CORRECTION. */
    @Test fun jour_provisoire_sans_redemarrage_heure_reseau_un_jour_en_avant_correction_pas_reboot() {
        shift = -dayMs // téléphone réglé un jour en retard à l'installation
        val first = tick()
        assertTrue(first.provisional)
        assertEquals(day(28), first.day)
        sleep(hour)
        online = true
        val t = tick()
        assertFalse(t.provisional)
        assertFalse(t.rebooted)
        assertEquals(real, t.nowMs)
        val c = t.dayChange!!
        assertEquals("CORRECTION, pas REBOOT", DayChange(day(28), day(29), DayCause.CORRECTION, dayMs), c)
        assertTrue(c.crossed.isEmpty())
        assertEquals(dayMs, t.correctionMs)
    }

    /** Phase 3a (Q32) : `rebooted` vrai seulement à l'avancement où le redémarrage est reconnu. */
    @Test fun rebooted_seulement_a_l_avancement_du_redemarrage() {
        assertFalse(start().rebooted)
        assertFalse(live(hour).rebooted)
        reboot(hour)
        assertTrue("numéro de démarrage changé", tick().rebooted)
        assertFalse("avancement suivant : plus de redémarrage", live(min).rebooted)
        boot = null // numéro illisible : repli sur la baisse d'elapsedRealtime
        reboot(hour)
        assertTrue("elapsed qui baisse", tick().rebooted)
    }

    @Test fun q23_ancre_provisoire_redemarrage_telephone_a_2_min_pres_de_la_borne_basse() {
        assertTrue(tick().provisional)
        reboot(90 * sec)
        val t = tick()
        assertFalse("±2 min : fin de unconfirmed", t.unconfirmed)
        assertTrue("mais le jour reste provisoire", t.provisional)
        assertEquals(real, t.nowMs)
        assertNull(t.dayChange)
        assertNull(t.correctionMs)
    }

    /** Q25 révisée : au redémarrage, la borne basse repart de l'heure réelle estimée ; l'heure de confiance continue de stagner. */
    @Test fun q25_redemarrage_pendant_une_stagnation_la_borne_basse_repart_de_l_heure_reelle_estimee() {
        start()
        shift = 3 * dayMs
        tick()
        live(24 * hour) // R4 : l'heure de confiance passe 3 jours en avance
        reboot(min)
        online = true
        val frozen = tick().nowMs // heure réseau en retard de 3 jours : l'heure de confiance stagne
        assertEquals(frozen, live(hour).nowMs)
        online = false
        reboot(10 * min) // second redémarrage, hors ligne, pendant la stagnation
        val t = tick()
        assertEquals("borne basse = heure réelle estimée (sans le temps éteint)", real - 10 * min, t.anchor.wallMs)
        assertEquals("l'heure de confiance stagne, sans avancer du temps de démarrage", frozen, t.nowMs)
        assertTrue("téléphone 3 jours en avance de la borne basse : non confirmé", t.unconfirmed)
        assertNull(t.dayChange)
        assertEquals("elle stagne encore une heure plus tard", frozen, live(hour).nowMs)
    }

    /**
     * Q25 révisée : l'heure de confiance stagne à 23 h 52 (heure réseau en retard d'1 h) ; un redémarrage hors ligne de 11 min ne doit pas
     * faire passer minuit (avec l'ancienne borne basse, lastNowMs + 10 min = 0 h 02). Le jour change seulement au vrai minuit.
     */
    @Test fun q25_stagnation_puis_redemarrage_hors_ligne_pas_de_minuit_avant_le_vrai_minuit() {
        start() // vrai 29 à 14 h
        shift = hour
        tick()
        live(24 * hour) // R4 : l'heure de confiance passe 1 h en avance (vrai 30 à 14 h)
        live(at(30, 22, 50) - real) // vrai 30 à 22 h 50, confiance 23 h 50
        assertEquals(at(30, 23, 50), previousNow)
        reboot(min) // vrai 22 h 53
        online = true
        var t = tick()
        val frozen = t.nowMs
        assertEquals("stagnation : l'heure réseau est en retard d'1 h", at(30, 23, 52), frozen)
        assertEquals(day(30), t.day)
        online = false
        changes.clear()
        reboot(min, upMs = 10 * min) // vrai 23 h 04
        t = tick()
        assertEquals("stagne : pas de minuit en quelques minutes", frozen, t.nowMs)
        assertEquals(day(30), t.day)
        while (real < at(31, 0, 0) - min) {
            sleep(min)
            t = tick()
        }
        assertTrue("aucun changement de jour avant le vrai minuit", changes.isEmpty())
        assertEquals(day(30), t.day)
        t = live(2 * min, step = min) // vrai 31 à 0 h 00 passé
        assertEquals(listOf(DayChange(day(30), day(31), DayCause.MIDNIGHT)), changes)
    }

    // ---------- Heure réseau ----------

    @Test fun heure_reseau_qui_saute_d_un_jour_dans_un_demarrage_deja_confirme_rien_avant_24_h() {
        online = true
        tick()
        live(min)
        netShift = dayMs // l'heure réseau saute de +1 jour en 1 min
        var t = tick()
        assertEquals(real, t.nowMs)
        assertEquals(day(29), t.day)
        t = live(23 * hour + 50 * min)
        assertEquals("heure de confiance = heure réelle", real, t.nowMs)
        assertEquals(listOf(DayChange(day(29), day(30), DayCause.MIDNIGHT)), changes)
        t = live(10 * min) // écart stable pendant 24 h : R4
        assertEquals(real + dayMs, t.nowMs)
        assertEquals(DayChange(day(30), day(31), DayCause.REANCHOR), t.dayChange)
    }

    @Test fun heure_reseau_qui_saute_de_3_jours_reancrage_apres_24_h_jours_enjambes_sautes() {
        online = true
        tick()
        netShift = 3 * dayMs
        tick()
        live(23 * hour + 50 * min)
        val c = live(10 * min).dayChange!!
        assertEquals(DayChange(day(30), day(30) + 3, DayCause.REANCHOR), c)
        assertEquals(listOf(day(31), day(31) + 1), c.crossed.toList())
        assertTrue(c.crossedSkipped)
    }

    @Test fun heure_reseau_qui_recule_dans_un_demarrage_deja_confirme_ignoree() {
        online = true
        tick()
        netShift = -dayMs
        val t = live(48 * hour, step = hour)
        assertEquals(real, t.nowMs)
        assertEquals(day(31), t.day)
        assertTrue(changes.all { it.cause == DayCause.MIDNIGHT })
    }

    @Test fun heure_confirmee_en_retard_apres_redemarrage_l_heure_stagne_et_le_jour_ne_recule_pas() {
        start()
        shift = 3 * dayMs
        tick()
        var t = live(24 * hour) // R4 : l'heure de confiance passe 3 jours en avance
        assertEquals(real + 3 * dayMs, t.nowMs)
        val aheadDay = t.day
        assertEquals(day(30) + 3, aheadDay)
        reboot(min)
        online = true
        val floor = previousNow + 2 * min // borne basse
        t = tick()
        assertFalse(t.unconfirmed)
        assertEquals("l'ancre est posée sur l'heure réseau", real, t.anchor.wallMs)
        assertEquals("l'heure de confiance ne recule pas", floor, t.nowMs)
        assertEquals(aheadDay, t.day)
        changes.clear()
        t = live(2 * dayMs, step = hour)
        assertEquals("elle stagne", floor, t.nowMs)
        assertTrue(changes.isEmpty())
        t = live(dayMs + hour, step = hour)
        assertEquals("puis l'heure réseau l'a rattrapée", real, t.nowMs)
        assertEquals(TrustedClock.dayOf(real, paris), t.day)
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
            TrustedAnchor(at(29, 14, 0), 5_000_000L, 97, "Europe/Paris", day(29), 5_000_000L, at(29, 14, 0)),
            TrustedAnchor(
                wallMs = at(29, 14, 0), elapsedMs = 0L, bootCount = null, zoneId = "America/Argentina/Buenos_Aires", trustedDay = day(29),
                lastElapsedMs = 7_200_000L, lastNowMs = at(29, 16, 0), driftScaled = -45_000L, aheadOffsetMs = 86_400_000L,
                aheadSinceMs = at(29, 15, 0), unconfirmed = true, provisional = false, networkConfirmed = true,
            ),
            TrustedAnchor(-5L, 12L, 0, "UTC", -1L, 12L, -5L, 0L, null, 3L, false, true, false),
        )
        for (a in anchors) assertEquals(a, TrustedAnchor.decode(a.encode()))
    }

    @Test fun ancre_relue_meme_suite_que_l_ancre_d_origine() {
        start()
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
        start() // téléphone A, le 29 à 14 h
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
        assertEquals(DayChange(day(29), day(30), DayCause.REBOOT), t.dayChange)
        assertEquals(real, t.nowMs)
        assertEquals(3, t.anchor.bootCount)
    }

    // ---------- Module pur ----------

    @Test fun module_pur_aucun_appel_android_ni_horloge_systeme() {
        // Seule exception (§15.1) : l'adaptateur Android, seul lecteur des horloges du système.
        val files = File("src/main/kotlin/com/pushblock/app/time").listFiles()!!.filter { it.extension == "kt" && it.name != "AndroidClockSource.kt" }
        assertTrue(files.isNotEmpty())
        val forbidden = listOf(
            "import android", "androidx.", "SystemClock", "currentTimeMillis", "nanoTime", ".now(", "systemDefault", "Clock.system", "TimeZone",
        )
        for (f in files) for (word in forbidden) assertFalse("${f.name} contient « $word »", f.readText().contains(word))
    }
}
