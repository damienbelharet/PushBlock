package com.pushblock.app.horloge

import com.pushblock.app.home.HomeLogic
import com.pushblock.app.stats.StatsData
import com.pushblock.app.xp.XpContext
import com.pushblock.app.xp.XpEngine
import com.pushblock.app.xp.XpLedgerView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 0 du chantier horloge + série (docs/PLAN_horloge_serie.md) : reproduction des problèmes de série (P3, P10) sur les règles pures.
 * Chaque test décrit le comportement ATTENDU ; il a été vu rouge une fois, puis ignoré jusqu'à la phase qui le corrige.
 * Phase 4b (§16.3) : P3 A, P3 B et P10 réactivés (verdict d'un jour : règle 1, aujourd'hui jamais figé ; règle 6, trou d'historique sauté ;
 * série des badges sur les jours clos).
 */
class ReproSerieTest {
    private val ig = "com.instagram.android"
    private val min = 60_000L
    private val limits = mapOf(ig to 15 * min)
    private val j = 20_000L // jour réel J (epoch day)

    private fun StatsData.close(today: Long) = freezeBefore(today, 0L, limits, 50, setOf(ig), HomeLogic::dayValid)

    /** Scénario A : la date passe à J+1 (J clos validé), puis revient à J ; le dépassement et le défi de blocage de J doivent compter. */
    @Test fun p3_avance_d_un_jour_puis_retour_ne_fige_pas_aujourdhui() {
        val afterJump = StatsData().addUsage(j, ig, 5 * min).close(today = j + 1)
        val backOnJ = afterJump.addUsage(j, ig, 20 * min).addChallenge(j, 20)
        assertEquals("J dépassé avec un défi de blocage : série à 0", 0, HomeLogic.streak(backOnJ, j, limits, false))
    }

    /** Scénario B : J−1 validé, date réglée sur J+30 d'un coup ; les 30 jours enjambés sont sautés (ni série ni badge). */
    @Test fun p3_avance_de_30_jours_ne_fabrique_ni_serie_ni_badge() {
        val stats = StatsData().addUsage(j - 1, ig, 5 * min).close(today = j + 30)
        val ctx = XpContext(stats, j + 30, limits, false, 50, null, startDay = j - 1, eligibleNow = true)
        val streak = XpEngine.streakOf(ctx)
        assertTrue("série = J−1 + aujourd'hui au plus, obtenu $streak", streak <= 2)
        val serie = XpEngine.badges(XpLedgerView(emptyList()), ctx, 0L).filter { it.key.contains(":serie:") }
        assertTrue("aucun badge de série, obtenu ${serie.map { it.key }}", serie.isEmpty())
    }

    /**
     * P10 selon Q4 (15/11) : un jour sans ligne (service coupé, même démarrage = raté ; téléphone éteint = sauté) ne valide jamais la série.
     * J−2 validé, J−1 sans mesure, J sous les limites : série 1 (raté) ou 2 (sauté), jamais 3.
     */
    @Test fun p10_jour_sans_mesure_ne_valide_pas_la_serie() {
        val stats = StatsData().addUsage(j - 2, ig, 5 * min).close(today = j - 1).addUsage(j, ig, 5 * min)
        val streak = HomeLogic.streak(stats, j, limits, false)
        assertTrue("J−1 sans mesure ne compte pas comme validé, obtenu $streak", streak <= 2)
    }
}
