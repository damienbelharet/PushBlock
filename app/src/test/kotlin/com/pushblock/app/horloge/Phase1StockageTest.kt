package com.pushblock.app.horloge

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.pushblock.app.stats.ChallengeEntry
import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.StatsData
import com.pushblock.app.usage.UsageTracker
import com.pushblock.app.xp.InMemoryXpLedger
import com.pushblock.app.xp.TierId
import com.pushblock.app.xp.XpEngine
import com.pushblock.app.xp.XpEntry
import com.pushblock.app.xp.XpInputs
import com.pushblock.app.xp.XpLedgerStore
import com.pushblock.app.xp.XpRepository
import com.pushblock.app.xp.XpSource
import com.pushblock.app.xp.journeyDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/*
 * Phase 1 du chantier horloge + série (docs/PLAN_horloge_serie.md) : tests des corrections sans test de phase 0
 * (P9 erreurs et rattrapage, plancher Q9, P18, P23). Une seule méthode par classe : le DataStore « journey » est un singleton de processus.
 */

/** Journal dont l'écriture échoue (disque plein, base verrouillée) tant que [fail] est vrai. */
private class LedgerEnPanne : XpLedgerStore {
    var fail = true
    val inner = InMemoryXpLedger()
    override suspend fun load(): List<XpEntry> = inner.load()
    override suspend fun credit(entries: List<XpEntry>): List<XpEntry> =
        if (fail) throw java.io.IOException("écriture impossible") else inner.credit(entries)
    override suspend fun clear() = inner.clear()
    override suspend fun shiftDays(delta: Long, marker: XpEntry) =
        if (fail) throw java.io.IOException("écriture impossible") else inner.shiftDays(delta, marker)
}

private val appCtx get() = ApplicationProvider.getApplicationContext<Context>()

private suspend fun propre() {
    XpRepository.flush()
    appCtx.journeyDataStore.edit { it.clear() }
    XpRepository.resetForTest()
}

private fun inputs(today: Long = 600, stats: StatsData = StatsData()) = XpInputs(stats, today, emptyMap(), false, 50)

/** P9 : rien n'est publié avant d'être écrit ; une écriture en échec ne fait pas planter et est reprise à la décision suivante. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P9EcrirePuisPublierTest {
    @Before fun setUp() = runBlocking { propre() }
    @After fun clean() = runBlocking { propre() }

    @Test fun p9_publie_seulement_ce_qui_est_ecrit_et_reprend_une_ecriture_en_echec() = runBlocking {
        val ledger = LedgerEnPanne()
        XpRepository.ensureLoaded(appCtx, today = 600, ledger = ledger)
        assertNotNull(XpRepository.recordChallenge(appCtx, free = true, reps = 30, atMs = System.currentTimeMillis(), inputs = inputs()))
        XpRepository.flush() // l'écriture a échoué : aucun plantage
        assertEquals("rien de publié tant que rien n'est écrit", 0, XpRepository.state.value.totalXp)
        assertNull(XpRepository.lastGain.value)
        assertTrue(XpRepository.pendingBadges.value.isEmpty())

        ledger.fail = false
        XpRepository.evaluate(appCtx, inputs()) // décision suivante : l'écriture en attente est reprise
        XpRepository.flush()
        assertEquals("60 XP de pompes + 25 du badge « Premier défi libre »", 85, XpRepository.state.value.totalXp)
        assertEquals("tout ce qui est publié est écrit", XpRepository.state.value.totalXp, ledger.inner.load().sumOf { it.amount })
        assertEquals(listOf(TierId("defis_libres", 1)), XpRepository.pendingBadges.value)
    }
}

/** P9 (rattrapage) et P18 : un défi présent dans les statistiques mais absent du journal est crédité au chargement, une seule fois. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P9RattrapageTest {
    @Before fun setUp() = runBlocking { propre() }
    @After fun clean() = runBlocking { propre() }

    @Test fun p9_defis_des_stats_absents_du_journal_credites_au_chargement_sans_double() = runBlocking {
        val ledger = InMemoryXpLedger()
        XpRepository.ensureLoaded(appCtx, today = 600, ledger = ledger) // jour de départ du journal : 600
        XpRepository.flush()
        XpRepository.resetForTest()
        val now = System.currentTimeMillis()
        val stats = StatsData(
            mapOf(
                // Défi libre de 30 pompes écrit dans les stats, processus tué avant l'écriture de son XP.
                600L to DayStats(freeChallenges = 1, freePushUps = 30, pushUps = 30, challengeLog = listOf(ChallengeEntry(now - 1_000, 30))),
                // Jour d'avant le départ propre : jamais d'XP.
                599L to DayStats(challenges = 1, pushUps = 10, challengeLog = listOf(ChallengeEntry(now - 86_400_000L, 10))),
            ),
        )
        XpRepository.ensureLoaded(appCtx, today = 600, ledger = ledger, stats = stats)
        assertEquals(60, XpRepository.state.value.totalXp)
        assertEquals("écrit avant d'être publié", listOf(XpEngine.pushUpsKey(now - 1_000)), ledger.load().map { it.key })

        XpRepository.resetForTest()
        XpRepository.ensureLoaded(appCtx, today = 600, ledger = ledger, stats = stats)
        assertEquals("rien de crédité deux fois", 60, XpRepository.state.value.totalXp)
        assertEquals(1, ledger.load().size)
    }
}

/** Q9 : plancher d'XP. Journal relu sous le plus haut total publié (base vidée ou restaurée) : l'écart est recrédité, une seule fois. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Q9PlancherTest {
    @Before fun setUp() = runBlocking { propre() }
    @After fun clean() = runBlocking { propre() }

    @Test fun q9_xp_relue_jamais_sous_le_plus_haut_total_publie() = runBlocking {
        val ledger = InMemoryXpLedger()
        XpRepository.ensureLoaded(appCtx, today = 600, ledger = ledger)
        XpRepository.debugAddXp(appCtx, 500, 600, Long.MIN_VALUE)
        XpRepository.flush()
        assertEquals(500, XpRepository.state.value.totalXp)

        XpRepository.resetForTest()
        ledger.clear() // base corrompue, ou sauvegarde plus ancienne restaurée
        XpRepository.ensureLoaded(appCtx, today = 600, ledger = ledger)
        assertEquals(500, XpRepository.state.value.totalXp)
        assertEquals(listOf(XpSource.REPAIR to 500), ledger.load().map { it.source to it.amount })
        assertEquals("libellé du détail de l'XP du jour", listOf("Correction" to 500), com.pushblock.app.journey.ParcoursDetails.dayBreakdown(ledger.load()))

        XpRepository.resetForTest()
        XpRepository.ensureLoaded(appCtx, today = 600, ledger = ledger)
        assertEquals(500, XpRepository.state.value.totalXp)
        assertEquals("pas de seconde réparation", 1, ledger.load().size)
    }
}

/**
 * P23 : la snackbar d'un badge est mémorisée AVANT l'entrée du journal. Tué entre les deux : la snackbar sans entrée est écartée au
 * chargement, le badge est recrédité ensuite avec sa snackbar, qui survit à un redémarrage.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P23SnackbarBadgeTest {
    @Before fun setUp() = runBlocking { propre() }
    @After fun clean() = runBlocking { propre() }

    @Test fun p23_snackbar_de_badge_jamais_perdue_ni_montree_sans_badge() = runBlocking {
        val ledger = LedgerEnPanne()
        XpRepository.ensureLoaded(appCtx, today = 600, ledger = ledger)
        val now = System.currentTimeMillis()
        XpRepository.recordChallenge(appCtx, free = true, reps = 30, atMs = now, inputs = inputs())
        XpRepository.flush()
        val pendingKey = stringPreferencesKey("xp_badges_pending")
        assertEquals("snackbar écrite avant le journal", "defis_libres:1", appCtx.journeyDataStore.data.first()[pendingKey])

        XpRepository.resetForTest() // tué : journal jamais écrit
        ledger.fail = false
        XpRepository.ensureLoaded(appCtx, today = 600, ledger = ledger)
        assertTrue("badge absent du journal : pas de snackbar", XpRepository.pendingBadges.value.isEmpty())

        XpRepository.recordChallenge(appCtx, free = true, reps = 30, atMs = now + 1, inputs = inputs())
        XpRepository.flush()
        assertEquals(listOf(TierId("defis_libres", 1)), XpRepository.pendingBadges.value)
        XpRepository.resetForTest()
        XpRepository.ensureLoaded(appCtx, today = 600, ledger = ledger)
        assertEquals(listOf(TierId("defis_libres", 1)), XpRepository.pendingBadges.value)
    }
}

/** Journal dont les [failures] prochaines écritures échouent (une écriture = un appel à credit). */
private class LedgerEchecs(var failures: Int = 0) : XpLedgerStore {
    val inner = InMemoryXpLedger()
    var calls = 0
    override suspend fun load(): List<XpEntry> = inner.load()
    override suspend fun credit(entries: List<XpEntry>): List<XpEntry> {
        calls++
        if (failures > 0) { failures--; throw java.io.IOException("écriture impossible") }
        return inner.credit(entries)
    }
    override suspend fun clear() = inner.clear()
    override suspend fun shiftDays(delta: Long, marker: XpEntry) = inner.shiftDays(delta, marker)
}

/**
 * Chargement : rattrapage et réparation du plancher en UNE écriture. Le défi perdu faisait déjà partie de l'XP publiée (plancher) :
 * après un chargement en échec puis un chargement réussi, il ne doit pas être compté deux fois (une fois dans la réparation, une fois rattrapé).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChargementUneEcritureTest {
    @Before fun setUp() = runBlocking { propre() }
    @After fun clean() = runBlocking { propre() }

    @Test fun chargement_rattrapage_et_reparation_tout_ou_rien_sans_double_compte() = runBlocking {
        val ledger = LedgerEchecs()
        val now = System.currentTimeMillis()
        val stats = StatsData(mapOf(600L to DayStats(freeChallenges = 1, freePushUps = 30, pushUps = 30, challengeLog = listOf(ChallengeEntry(now, 30)))))
        XpRepository.ensureLoaded(appCtx, today = 600, ledger = ledger)
        XpRepository.debugAddXp(appCtx, 440, 600, Long.MIN_VALUE)
        XpRepository.recordChallenge(appCtx, free = true, reps = 30, atMs = now, inputs = inputs(stats = stats)) // 60 + badge 25
        XpRepository.flush()
        val floor = XpRepository.state.value.totalXp
        assertEquals(525, floor)

        // Journal perdu (base restaurée) ; le défi est encore dans les stats.
        XpRepository.resetForTest()
        ledger.clear()
        ledger.failures = 1
        ledger.calls = 0
        XpRepository.ensureLoaded(appCtx, today = 600, ledger = ledger, stats = stats)
        assertEquals("une seule écriture au chargement", 1, ledger.calls)
        assertTrue("rien d'écrit après l'échec", ledger.inner.load().isEmpty())
        assertEquals("plancher tenu en mémoire", floor, XpRepository.state.value.totalXp)

        XpRepository.resetForTest()
        XpRepository.ensureLoaded(appCtx, today = 600, ledger = ledger, stats = stats)
        val reread = XpRepository.state.value.totalXp
        assertEquals("ni sous le plancher ni défi compté deux fois", floor, reread)
        assertEquals(reread, ledger.inner.load().sumOf { it.amount })
        assertTrue(XpEngine.pushUpsKey(now) in ledger.inner.load().map { it.key })
    }
}

/** Q2 de la phase 1 : le rattrapage au chargement ne remonte qu'à la veille ; un défi de l'avant-veille absent du journal n'est pas crédité. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RattrapageVeilleTest {
    @Before fun setUp() = runBlocking { propre() }
    @After fun clean() = runBlocking { propre() }

    @Test fun rattrapage_limite_a_la_veille_et_a_aujourd_hui() = runBlocking {
        val ledger = InMemoryXpLedger()
        XpRepository.ensureLoaded(appCtx, today = 590, ledger = ledger) // jour de départ : 590
        XpRepository.flush()
        XpRepository.resetForTest()
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        val stats = StatsData(
            mapOf(
                598L to DayStats(challenges = 1, pushUps = 10, challengeLog = listOf(ChallengeEntry(now - 2 * day, 10))),
                599L to DayStats(challenges = 1, pushUps = 10, challengeLog = listOf(ChallengeEntry(now - day, 10))),
                600L to DayStats(challenges = 1, pushUps = 10, challengeLog = listOf(ChallengeEntry(now - 1_000, 10))),
            ),
        )
        XpRepository.ensureLoaded(appCtx, today = 600, ledger = ledger, stats = stats)
        assertEquals(
            "avant-veille (598) non créditée",
            setOf(XpEngine.pushUpsKey(now - day), XpEngine.pushUpsKey(now - 1_000)),
            ledger.load().map { it.key }.toSet(),
        )
        assertEquals(40, XpRepository.state.value.totalXp)
    }
}

/** P18 : statistiques écrites avant le minuteur ; si elles échouent, le minuteur n'est pas écrit (jamais « débloqué sans défi compté »). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P18OrdreEcrituresTest {
    @Test fun p18_stats_puis_minuteur() = runBlocking {
        val order = mutableListOf<String>()
        UsageTracker.persistInOrder({ order += "stats" }, { order += "minuteur" })
        assertEquals(listOf("stats", "minuteur"), order)

        order.clear()
        runCatching { UsageTracker.persistInOrder({ error("stats en échec") }, { order += "minuteur" }) }
        assertTrue("minuteur non écrit après un échec des stats", order.isEmpty())

        // Phase 4a (§16.2) : fin du jour provisoire de l'XP entre les deux (stats → XP → minuteur + ancre).
        order.clear()
        UsageTracker.persistInOrder({ order += "stats" }, { order += "minuteur" }, { order += "xp" })
        assertEquals(listOf("stats", "xp", "minuteur"), order)
    }
}
