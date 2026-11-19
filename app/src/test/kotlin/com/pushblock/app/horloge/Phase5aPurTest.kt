package com.pushblock.app.horloge

import com.pushblock.app.home.DayFailure
import com.pushblock.app.home.DayVerdict
import com.pushblock.app.home.HomeLogic
import com.pushblock.app.home.VerdictKind
import com.pushblock.app.progress.AppSource
import com.pushblock.app.progress.ConditionState
import com.pushblock.app.progress.DurationText
import com.pushblock.app.progress.StreakSource
import com.pushblock.app.settings.TimerSettings
import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.FreePending
import com.pushblock.app.stats.StatsBook
import com.pushblock.app.stats.StatsData
import com.pushblock.app.stats.StatsMeta
import com.pushblock.app.time.DayCause
import com.pushblock.app.time.DayChange
import com.pushblock.app.usage.FreeState
import com.pushblock.app.usage.TimerHarness
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/*
 * Phase 5a (PLAN_horloge_serie.md §17.2, §17.3, §17.5) : défi libre, option A, logique pure. Minuteur (supplément, crédit en
 * attente, garde, Q43 (a), changement de jour avec relecture), lignes de stats (15ᵉ champ, somme, correction) et validation (P12,
 * Progrès et Série d'accord sur un jour clos).
 */

private val Z5: ZoneId = ZoneId.of("Europe/Paris")
private const val IG5 = "com.instagram.android"
private const val TT5 = "com.zhiliaoapp.musically"
private const val MIN5 = 60_000L
private fun at5(d: Int, h: Int, m: Int) = LocalDateTime.of(2026, 10, d, h, m).atZone(Z5).toInstant().toEpochMilli()

/** Minuteur à deux applis (15 et 30 min), horloge cohérente ; [freeStateOf] = ce que les stats rendent pour un jour. */
private class Minuteur5(freeStateOf: (Long) -> FreeState? = { null }) {
    var elapsed = 5_000_000L
    val t = TimerHarness(Z5, elapsedNow = { elapsed }, freeStateOf = freeStateOf).also {
        it.applySettings(TimerSettings(mapOf(IG5 to 15 * MIN5, TT5 to 30 * MIN5), 2), at5(29, 9, 0))
    }

    /** Temps réel jusqu'à [to] (heure murale et elapsed avancent ensemble), puis un avancement. */
    fun goTo(from: Long, to: Long) {
        elapsed += to - from
        t.refresh(to)
    }

    fun use(pkg: String, ms: Long, at: Long) {
        t.onSystemState(true, false, at)
        t.onForegroundChanged(pkg, at)
        elapsed += ms
        t.onTick(at + ms)
        t.onForegroundChanged("com.android.launcher", at + ms)
    }

    fun limit(pkg: String) = t.state().usage.getValue(pkg).dayLimitMs
}

class DefiLibreMinuteurTest {
    /** §17.2 « Défis successifs » : gains additionnés en attente (plafond 30), un seul choix, un seul crédit. */
    @Test fun second_defi_additionne_le_credit_en_attente() {
        val m = Minuteur5()
        assertEquals(20 * MIN5, m.t.earnFreeCredit(20 * MIN5, at5(29, 10, 0)))
        assertEquals(10 * MIN5, m.t.earnFreeCredit(20 * MIN5, at5(29, 10, 5)))
        assertEquals(30 * MIN5, m.t.state().freePendingMs)
        assertTrue(m.t.state().freePickerDue)
        assertEquals(30 * MIN5, m.t.applyFreeCredit(IG5, 30 * MIN5, at5(29, 10, 6)))
        assertEquals(0L, m.t.applyFreeCredit(TT5, 30 * MIN5, at5(29, 10, 6)))
        assertEquals(45 * MIN5, m.limit(IG5))
        assertEquals(30 * MIN5, m.limit(TT5))
        assertEquals(0L, m.t.state().freePendingMs)
        assertFalse(m.t.state().freePickerDue)
    }

    /** Q43 (a) sous joker : l'appli bloquée en grâce ne reçoit rien, le crédit reste en attente, l'autre appli le reçoit. */
    @Test fun q43_appli_bloquee_sous_joker_ne_recoit_rien() {
        val m = Minuteur5()
        m.t.forceBlock(IG5, at5(29, 10, 0))
        assertTrue(m.t.useEmergency(IG5, at5(29, 10, 1), 5 * MIN5))
        assertEquals(listOf(TT5), m.t.state().freeTargets)
        m.t.earnFreeCredit(5 * MIN5, at5(29, 10, 2))
        assertEquals(0L, m.t.applyFreeCredit(IG5, 5 * MIN5, at5(29, 10, 2)))
        assertTrue(m.t.state().isBlocked(IG5))
        assertEquals(15 * MIN5, m.limit(IG5))
        assertEquals(5 * MIN5, m.t.state().freePendingMs)
        assertEquals(5 * MIN5, m.t.applyFreeCredit(TT5, 5 * MIN5, at5(29, 10, 3)))
    }

    /** Toutes bloquées : aucune feuille ; un défi de blocage débloque une appli → feuille due, crédit attribuable. */
    @Test fun toutes_bloquees_puis_deblocage() {
        val m = Minuteur5()
        m.t.forceBlock(IG5, at5(29, 10, 0))
        m.t.forceBlock(TT5, at5(29, 10, 0))
        m.t.earnFreeCredit(12 * MIN5, at5(29, 10, 1))
        assertEquals(12 * MIN5, m.t.state().freePendingMs)
        assertTrue(m.t.state().freeTargets.isEmpty())
        assertFalse("pas de feuille sans appli pour recevoir", m.t.state().freePickerDue)
        m.t.completeChallenge(IG5, at5(29, 10, 2))
        assertEquals(listOf(IG5), m.t.state().freeTargets)
        assertTrue(m.t.state().freePickerDue)
        assertEquals(12 * MIN5, m.t.applyFreeCredit(IG5, 12 * MIN5, at5(29, 10, 3)))
        assertEquals(27 * MIN5, m.limit(IG5))
    }

    /** Minuit de confiance : supplément remis à zéro, crédit en attente expiré (Q45), plafond neuf. */
    @Test fun minuit_remet_le_supplement_et_expire_l_attente() {
        val m = Minuteur5()
        m.goTo(at5(29, 9, 0), at5(29, 23, 0)) // vrai temps écoulé (sinon : heure avancée à la main, pas un minuit)
        m.t.earnFreeCredit(12 * MIN5, at5(29, 23, 0))
        m.t.applyFreeCredit(IG5, 12 * MIN5, at5(29, 23, 0))
        m.t.earnFreeCredit(5 * MIN5, at5(29, 23, 0))
        assertEquals(27 * MIN5, m.limit(IG5))
        assertEquals(5 * MIN5, m.t.state().freePendingMs)
        m.goTo(at5(29, 23, 0), at5(30, 0, 5))
        assertEquals(15 * MIN5, m.limit(IG5))
        assertEquals(0L, m.t.state().freePendingMs)
        assertEquals(0L, m.t.state().freeCreditMs)
    }

    /** §17.3 : à un changement de jour en direct, la ligne CIBLE déjà porteuse est relue (supplément, attente, plafond = max). */
    @Test fun minuit_relit_la_ligne_cible() {
        val d30 = java.time.LocalDate.of(2026, 10, 30).toEpochDay()
        val m = Minuteur5 { d -> if (d == d30) FreeState(mapOf(IG5 to 20 * MIN5), 5 * MIN5) else null }
        m.goTo(at5(29, 9, 0), at5(29, 22, 0))
        m.t.earnFreeCredit(30 * MIN5, at5(29, 22, 0))
        m.goTo(at5(29, 22, 0), at5(30, 0, 5))
        assertEquals(35 * MIN5, m.limit(IG5))
        assertEquals(5 * MIN5, m.t.state().freePendingMs)
        assertEquals("plafond = supplément + attente", 25 * MIN5, m.t.state().freeCreditMs)
        assertEquals(5 * MIN5, m.t.earnFreeCredit(20 * MIN5, at5(30, 0, 6)))
    }

    /** Chargement : supplément relu des stats (absent de la sauvegarde du minuteur) ; blocage jugé avec lui ; plafond = max. */
    @Test fun restore_relit_le_supplement_et_juge_le_blocage_avec() {
        val d29 = java.time.LocalDate.of(2026, 10, 29).toEpochDay()
        val m = Minuteur5()
        m.t.earnFreeCredit(12 * MIN5, at5(29, 10, 0))
        m.t.applyFreeCredit(IG5, 12 * MIN5, at5(29, 10, 0))
        m.use(IG5, 20 * MIN5, at5(29, 10, 0)) // 20 min < 27 : pas bloquée
        assertFalse(m.t.state().isBlocked(IG5))
        val snap = m.t.snapshot().copy(freeCreditMs = 0L) // sauvegarde du minuteur plus ancienne que les stats
        val r = TimerHarness(Z5, elapsedNow = { m.elapsed }, freeStateOf = { d -> if (d == d29) FreeState(mapOf(IG5 to 12 * MIN5), 0L) else null })
        r.restore(snap, at5(29, 10, 21))
        assertEquals(27 * MIN5, r.state().usage.getValue(IG5).dayLimitMs)
        assertFalse("pas bloquée au chargement (20 < 27)", r.state().isBlocked(IG5))
        assertEquals("plafond relu des stats", 12 * MIN5, r.state().freeCreditMs)
    }
}

class StatsFreeBonusTest {
    private val d = 20_000L

    /** 15ᵉ champ : relu ; anciennes lignes à 13 et 14 champs : vide ; `unmonitoredMs` et `frozen` vides gardent leur place. */
    @Test fun quinzieme_champ_relu_et_anciennes_lignes() {
        val s = StatsData(mapOf(d to DayStats(usageMs = 5, perApp = mapOf(IG5 to 5L), freeBonus = mapOf(IG5 to 12 * MIN5, TT5 to 5 * MIN5))))
        val text = s.encode()
        assertEquals(15, text.split(';').size)
        assertEquals(mapOf(IG5 to 12 * MIN5, TT5 to 5 * MIN5), StatsData.decode(text).days.getValue(d).freeBonus)
        val line13 = "$d;5;0;0;0;$IG5=5;;;;;;;"
        val line14 = "$d;5;0;0;0;$IG5=5;;;;;;;;300000"
        assertEquals(emptyMap<String, Long>(), StatsData.decode(line13).days.getValue(d).freeBonus)
        assertEquals(300_000L, StatsData.decode(line14).days.getValue(d).unmonitoredMs)
        assertEquals(emptyMap<String, Long>(), StatsData.decode(line14).days.getValue(d).freeBonus)
    }

    @Test fun somme_par_plus_et_fusion() {
        val a = DayStats(freeBonus = mapOf(IG5 to 5 * MIN5))
        val b = DayStats(freeBonus = mapOf(IG5 to 12 * MIN5, TT5 to 1 * MIN5))
        assertEquals(mapOf(IG5 to 17 * MIN5, TT5 to 1 * MIN5), (a + b).freeBonus)
        val merged = StatsData(mapOf(d to a)).mergedWith(StatsData(mapOf(d to b)))
        assertEquals(mapOf(IG5 to 17 * MIN5, TT5 to 1 * MIN5), merged.days.getValue(d).freeBonus)
    }

    /** `CORRECTION` p → r : ligne décalée avec son supplément, crédit en attente décalé dans le même objet (une écriture). */
    @Test fun correction_decale_le_supplement_et_l_attente() {
        val p = 20_010L
        val r = 20_007L
        val book = StatsBook(
            StatsData(mapOf(p to DayStats(freeChallenges = 2, freeBonus = mapOf(IG5 to 12 * MIN5)))),
            StatsMeta(provisionalDays = setOf(p), freePending = FreePending(p, 5 * MIN5)),
        )
        val out = book.endProvisional(DayChange(p, r, DayCause.CORRECTION))
        assertEquals(mapOf(IG5 to 12 * MIN5), out.data.days.getValue(r).freeBonus)
        assertEquals(FreePending(r, 5 * MIN5), out.meta.freePending)
        // Rejouée (même clé) : rien ne bouge deux fois.
        assertEquals(FreePending(r, 5 * MIN5), out.endProvisional(DayChange(p, r, DayCause.CORRECTION)).meta.freePending)
    }
}

class DefiLibreValidationTest {
    private val today = 20_100L
    private val past = today - 1

    /** P12 : 15 min, 10 min d'usage, +12, encore 10 min → 20 < 27 : validé. */
    @Test fun p12_supplement_compte_dans_la_validation() {
        val d = DayStats(usageMs = 20 * MIN5, perApp = mapOf(IG5 to 20 * MIN5), freeChallenges = 1, freeBonus = mapOf(IG5 to 12 * MIN5))
        assertEquals(emptyList<DayFailure>(), HomeLogic.failures(d, mapOf(IG5 to 15 * MIN5)))
    }

    @Test fun depassement_avec_la_limite_du_jour() {
        val d = DayStats(usageMs = 30 * MIN5, perApp = mapOf(IG5 to 30 * MIN5), freeBonus = mapOf(IG5 to 12 * MIN5))
        assertEquals(listOf(DayFailure.AppOverLimit(IG5, 30 * MIN5, 27 * MIN5)), HomeLogic.failures(d, mapOf(IG5 to 15 * MIN5)))
    }

    /** Jour clos avec supplément : figé validé ; Progrès (vue appli) et Série affichent la même limite et le même verdict. */
    @Test fun jour_clos_progres_et_serie_d_accord() {
        val row = DayStats(usageMs = 20 * MIN5, perApp = mapOf(IG5 to 20 * MIN5), freeBonus = mapOf(IG5 to 12 * MIN5))
        val stats = StatsData(mapOf(past to row, today to DayStats(freeBonus = mapOf(IG5 to 5 * MIN5))))
            .freezeBefore(today, 120 * MIN5, mapOf(IG5 to 15 * MIN5), 30, validate = HomeLogic::dayValid)
        assertTrue("figé validé", stats.days.getValue(past).frozen!!.validated)
        val limits = mapOf(IG5 to 15 * MIN5)
        assertEquals(VerdictKind.VALIDE, DayVerdict.of(stats, past, today, limits, false).kind)
        val app = AppSource(stats, IG5, "Instagram", today, 15 * MIN5)
        assertEquals("Progrès, jour clos = figée + supplément", 27 * MIN5, app.goal(past))
        assertTrue(app.met(app.value(past), app.goal(past)))
        assertEquals("Progrès, aujourd'hui = actuelle + supplément du jour", 20 * MIN5, app.goal(today))
        val serie = StreakSource(stats, today, limits, false, 1, 1).conditions(past).first { it.metricKey.endsWith(IG5) }
        assertEquals("${DurationText.plain(20 * MIN5)} sur ${DurationText.plain(27 * MIN5)}", serie.status)
        assertEquals(ConditionState.OK, serie.state) // 20 < 80 % de 27 (21,6) : OK ; avec la limite seule (15) : FAIL
    }
}
