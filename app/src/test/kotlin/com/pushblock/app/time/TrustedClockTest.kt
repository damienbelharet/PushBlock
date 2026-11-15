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
        assertNull(t.pendingDay)
        assertNull(t.dayChange)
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
        assertNull(t.pendingDay)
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
        assertNull(t.pendingDay)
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
        assertNull(t.pendingDay)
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
        zone = ZoneId.of("Pacific/Kiritimati") // UTC+14 : 30 à 2 h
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

    // ---------- Redémarrage (R8, Q2) ----------

    @Test fun redemarrage_dans_la_nuit_confirme_par_l_heure_reseau_nouveau_jour() {
        real = at(29, 21, 0)
        tick()
        reboot(9 * hour + 58 * min)
        online = true
        val t = tick()
        assertEquals(day(30), t.day)
        assertNull(t.pendingDay)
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

    @Test fun p11_redemarrage_avec_elapsed_plus_grand_reconnu_par_le_numero() {
        real = at(29, 21, 0)
        elapsed = 3 * min
        tick()
        real = at(30, 7, 0)
        elapsed = 6 * hour // plus grand que le dernier sauvegardé
        boot = 98
        var t = tick()
        assertTrue("redémarrage reconnu", t.anchor.unconfirmed)
        assertEquals(day(29), t.day)
        assertEquals(day(30), t.pendingDay)
        online = true
        t = tick()
        assertEquals(DayChange(day(29), day(30), DayCause.REBOOT), t.dayChange)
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

    @Test fun repli_sans_numero_baisse_d_elapsed_egale_redemarrage() {
        boot = null
        api = 32
        real = at(29, 21, 0)
        elapsed = 10 * hour
        tick()
        real = at(30, 7, 0)
        elapsed = 2 * min
        val t = tick()
        assertEquals(DayChange(day(29), day(30), DayCause.REBOOT), t.dayChange)
    }

    @Test fun redemarrage_date_avancee_non_confirmee_rien_n_est_remis_a_zero() {
        tick()
        shift = dayMs // triche : date avancée d'un jour, puis redémarrage
        reboot(min)
        var t = tick()
        assertEquals("le jour de confiance ne change pas", day(29), t.day)
        assertEquals("jour à confirmer", day(30), t.pendingDay)
        assertNull(t.dayChange)
        t = live(48 * hour, step = hour) // « Heure automatique » activée ne confirme rien à partir de l'API 33
        assertEquals(day(29), t.day)
        assertEquals(day(29) + 3, t.pendingDay)
        assertTrue("aucun changement de jour signalé", changes.isEmpty())
    }

    @Test fun redemarrage_date_avancee_puis_heure_reseau_la_triche_ne_donne_rien() {
        tick()
        shift = dayMs
        reboot(min)
        assertEquals(day(30), tick().pendingDay)
        online = true
        val t = tick()
        assertEquals(real, t.nowMs)
        assertEquals(day(29), t.day)
        assertNull(t.pendingDay)
        assertFalse(t.coherent)
        assertTrue(changes.isEmpty())
        assertEquals(day(30), live(10 * hour).day) // puis le vrai minuit
        assertEquals(listOf(DayChange(day(29), day(30), DayCause.MIDNIGHT)), changes)
    }

    @Test fun redemarrage_jour_a_confirmer_puis_heure_reseau_nouveau_jour() {
        real = at(29, 21, 0)
        tick()
        reboot(9 * hour + 58 * min) // nuit réelle, sans réseau au réveil
        var t = tick()
        assertEquals(day(29), t.day)
        assertEquals(day(30), t.pendingDay)
        t = live(hour)
        assertEquals(day(29), t.day)
        assertTrue(changes.isEmpty())
        online = true
        t = tick()
        assertEquals(day(30), t.day)
        assertNull(t.pendingDay)
        assertEquals(listOf(DayChange(day(29), day(30), DayCause.REBOOT)), changes)
    }

    @Test fun redemarrage_a_23h59_du_meme_jour_non_confirme_minuit_ne_change_pas_le_jour() {
        tick()
        setPhone(at(29, 23, 59))
        reboot(0, upMs = 30 * sec)
        var t = tick()
        assertEquals(day(29), t.day)
        assertNull("même date : rien à confirmer pour l'instant", t.pendingDay)
        t = live(2 * min, step = 30 * sec)
        assertEquals(day(29), t.day)
        assertEquals(day(30), t.pendingDay)
        assertTrue(changes.isEmpty())
    }

    @Test fun avant_l_api_33_heure_automatique_confirme_et_l_heure_reseau_est_ignoree() {
        api = 32
        online = true // ignorée avant l'API 33
        autoTime = false
        real = at(29, 21, 0)
        tick()
        reboot(9 * hour + 58 * min)
        shift = 5 * min
        var t = tick()
        assertEquals("heure réseau ignorée : heure du téléphone", real + 5 * min, t.nowMs)
        assertEquals(day(29), t.day)
        assertEquals(day(30), t.pendingDay)
        autoTime = true
        t = tick()
        assertEquals(DayChange(day(29), day(30), DayCause.REBOOT), t.dayChange)
        assertNull(t.pendingDay)
    }

    @Test fun redemarrage_heure_avant_l_ancre_1970_incoherente() {
        tick()
        live(hour) // 15 h
        reboot(8 * hour)
        setPhone(100_000L) // pile vide : 1970
        var t = tick()
        assertFalse(t.coherent)
        assertEquals("dernière heure de confiance + temps depuis le démarrage", at(29, 15, 2), t.nowMs)
        assertEquals(day(29), t.day)
        assertNull(t.pendingDay)
        online = true
        t = tick()
        assertEquals("réancrage sur l'heure réseau", real, t.nowMs)
        assertEquals(day(29), t.day)
        t = live(hour) // vrai minuit (il est 23 h 02)
        assertEquals(day(30), t.day)
        assertEquals(listOf(DayChange(day(29), day(30), DayCause.MIDNIGHT)), changes)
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

    @Test fun heure_reseau_en_arriere_reancre_l_heure_mais_le_jour_ne_recule_jamais() {
        shift = 3 * dayMs // première ancre prise avec un téléphone en avance de 3 jours
        assertEquals(day(29) + 3, tick().day)
        online = true
        var t = tick()
        assertEquals(real, t.nowMs)
        assertEquals("le jour de confiance ne recule jamais", day(29) + 3, t.day)
        assertFalse(t.coherent)
        t = live(3 * dayMs + 10 * hour + min, step = hour) // vrai 2 novembre à 0 h 01
        assertEquals(day(29) + 4, t.day)
        assertEquals("un seul changement : quand la date rattrape le jour de confiance", 1, changes.size)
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
            TrustedAnchor(at(29, 14, 0), 0L, null, "America/Argentina/Buenos_Aires", day(29), 7_200_000L, -45_000L, 86_400_000L, at(29, 15, 0), true),
            TrustedAnchor(-5L, 12L, 0, "UTC", -1L, 12L, 0L, null, 3L, false),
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
        assertEquals(day(29), t.day)
        assertEquals(day(30), t.pendingDay)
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
