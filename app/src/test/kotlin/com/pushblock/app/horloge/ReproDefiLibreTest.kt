package com.pushblock.app.horloge

import com.pushblock.app.settings.TimerSettings
import com.pushblock.app.usage.TimerHarness
import org.junit.Assert.assertEquals
import org.junit.Ignore
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Phase 0 du chantier horloge + série (docs/PLAN_horloge_serie.md) : reproduction de P8 (crédit du défi libre) avec l'option A
 * décidée le 15/11 : le gain devient un supplément de limite de l'appli pour la journée, l'usage brut n'est jamais modifié.
 * Chaque test décrit le comportement ATTENDU ; il a été vu rouge une fois, puis ignoré jusqu'à la phase qui le corrige.
 */
class ReproDefiLibreTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val ig = "com.instagram.android"
    private val min = 60_000L
    private fun at(h: Int, m: Int) = LocalDateTime.of(2026, 10, 29, h, m).atZone(zone).toInstant().toEpochMilli()

    private var elapsed = 5_000_000L
    private fun timer() = TimerHarness(zone, elapsedNow = { elapsed }).also {
        it.applySettings(TimerSettings(mapOf(ig to 15 * min), 2), at(8, 0))
    }

    private fun use(t: TimerHarness, ms: Long) {
        t.onSystemState(true, false, at(8, 30))
        t.onForegroundChanged(ig, at(8, 30))
        elapsed += ms
        t.onTick(at(8, 30) + ms)
        t.onForegroundChanged("com.android.launcher", at(8, 30) + ms)
    }

    /** Scénario A : 9 h, Instagram à 0 min sur 15, +20 min gagnées : 35 min utilisables, plafond à 20. */
    @Ignore("P8 — corrigé en phase 5")
    @Test fun p8_gain_du_matin_utilisable() {
        val t = timer()
        val gained = t.earnFreeCredit(20 * min, at(9, 0))
        t.applyFreeCredit(ig, gained, at(9, 0))
        assertEquals(35 * min, t.state().remainingMs(ig))
        assertEquals(20 * min, t.state().freeCreditMs)
    }

    /** Scénario B : Instagram à 8 min, +12 min : 19 min restantes, usage brut gardé à 8 min. */
    @Ignore("P8 — corrigé en phase 5")
    @Test fun p8_gain_entier_meme_au_dela_du_cumul_et_usage_brut_intact() {
        val t = timer()
        use(t, 8 * min)
        val gained = t.earnFreeCredit(12 * min, at(9, 0))
        t.applyFreeCredit(ig, gained, at(9, 0))
        assertEquals(19 * min, t.state().remainingMs(ig))
        assertEquals("usage brut jamais modifié", 8 * min, t.state().usedMs(ig))
    }

    /** Scénario D : deux appuis pour un seul gain : un seul crédit. */
    @Ignore("P8 — corrigé en phase 5")
    @Test fun p8_double_appui_un_seul_credit() {
        val t = timer()
        use(t, 10 * min)
        val gained = t.earnFreeCredit(5 * min, at(9, 0))
        t.applyFreeCredit(ig, gained, at(9, 0))
        t.applyFreeCredit(ig, gained, at(9, 0))
        assertEquals(10 * min, t.state().remainingMs(ig))
    }
}
