package com.pushblock.app.horloge

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import com.pushblock.app.stats.StatsData
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.time.ClockState
import com.pushblock.app.time.FakeClockSource
import com.pushblock.app.xp.InMemoryXpLedger
import com.pushblock.app.xp.XpEntry
import com.pushblock.app.xp.XpInputs
import com.pushblock.app.xp.XpLedgerStore
import com.pushblock.app.xp.XpRepository
import com.pushblock.app.xp.journeyDataStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/*
 * Phase 0 du chantier horloge + série (docs/PLAN_horloge_serie.md) : reproduction des pertes de données (P4, P9) et de la garde d'XP (P6).
 * Chaque test décrit le comportement ATTENDU ; il a été vu rouge une fois, puis ignoré jusqu'à la phase qui le corrige.
 * Une seule méthode par classe : les DataStore sont des singletons de processus.
 */

/** P4 : des stats comptées avant la fin du chargement ne doivent pas faire jeter l'historique du disque. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReproStatsChargementTest {
    @After fun clean() {
        StatsRepository.resetForTest()
        ClockState.resetForTest()
    }

    @Test fun p4_chargement_fusionne_le_disque_et_la_memoire() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        // Phase 3 : jour de confiance publié dans ClockState (source simulée), passé au chargement des stats.
        val source = ClockState.source
        FakeClockSource(wallMs = 1_793_000_000_000L, elapsedMs = 5_000_000L).installAndPublish()
        ClockState.source = source
        val today = ClockState.today.value!!
        // Phase 3b : le chargement reçoit le moment du premier avancement.
        val m = com.pushblock.app.time.Moment(1_793_000_000_000L, 5_000_000L, today, java.time.ZoneId.of("Europe/Paris"))
        StatsRepository.resetForTest()
        StatsRepository.ensureLoaded(ctx, m)
        StatsRepository.addUsage(today - 10, "com.instagram.android", 7 * 60_000L)
        StatsRepository.flush(ctx) // historique sur le disque
        StatsRepository.resetForTest() // le processus redémarre
        StatsRepository.addScreenTime(today, "com.android.chrome", 1_000L) // compté avant la fin du chargement
        StatsRepository.ensureLoaded(ctx, m)
        val days = StatsRepository.data.value.days
        assertEquals("historique du disque gardé", 7 * 60_000L, days[today - 10]?.usageMs)
        assertEquals("temps compté pendant le chargement gardé", 1_000L, days[today]?.screenMs)
    }
}

private suspend fun clearJourney(ctx: Context) {
    XpRepository.flush()
    ctx.journeyDataStore.edit { it.clear() }
}

/**
 * P6 (scénario A) : une avance d'horloge passagère ne doit pas bloquer l'XP des vraies pompes ensuite. Phase 4a (§16.6) :
 * `XpRepository.clock` n'existe plus ; l'avance de 3 jours passe par l'horloge simulée et `UsageTracker` (téléphone à J+3 le temps
 * d'un avancement, R2), même assertion.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReproXpGardeTest : Processus() {
    @Test fun p6_vraies_pompes_creditees_apres_une_avance_d_horloge() = runBlocking {
        val zone = java.time.ZoneId.of("Europe/Paris")
        val d = java.time.LocalDate.of(2025, 6, 15).toEpochDay()
        val t = java.time.LocalDate.ofEpochDay(d).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        install(FakeClockSource(wallMs = t, elapsedMs = 50_000_000L, bootCount = 7, zone = zone, networkMs = t))
        com.pushblock.app.usage.UsageTracker.ensureLoaded(ctx)
        step(60_000)
        fake.wallMs += 3 * 86_400_000L // le téléphone passe une fois à J+3 pendant un événement
        com.pushblock.app.usage.UsageTracker.refresh()
        fake.wallMs -= 3 * 86_400_000L // retour à la bonne heure
        step(60_000)
        com.pushblock.app.usage.UsageTracker.completeFreeChallenge(30, 0)
        XpRepository.flush()
        val atMs = stats()[d]!!.challengeLog.single().atMs
        assertNotNull("30 vraies pompes rapportent leur XP", XpRepository.entriesOfDay(d).singleOrNull { it.key == "pushups:$atMs" && it.amount > 0 })
    }
}

/** Journal qui perd les écritures tant que [drop] est vrai : le processus est tué avant l'insertion. */
private class LedgerTueAvantEcriture : XpLedgerStore {
    var drop = true
    private val inner = InMemoryXpLedger()
    override suspend fun load(): List<XpEntry> = inner.load()
    override suspend fun credit(entries: List<XpEntry>): List<XpEntry> = if (drop) emptyList() else inner.credit(entries)
    override suspend fun clear() = inner.clear()
    override suspend fun shiftDays(delta: Long, marker: XpEntry) { if (!drop) inner.shiftDays(delta, marker) }
}

/** P9 : l'XP relue après un redémarrage n'est jamais inférieure à l'XP déjà affichée. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReproXpPublieeTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @Before fun setUp() = runBlocking { clearJourney(ctx); XpRepository.resetForTest() }
    @After fun clean() = runBlocking { clearJourney(ctx); XpRepository.resetForTest() }

    @Test fun p9_xp_affichee_jamais_perdue_au_redemarrage() = runBlocking {
        val ledger = LedgerTueAvantEcriture()
        XpRepository.ensureLoaded(ctx, today = 600, ledger = ledger)
        val inputs = XpInputs(StatsData(), 600, emptyMap(), false, 50)
        XpRepository.recordChallenge(ctx, free = true, reps = 30, atMs = System.currentTimeMillis(), inputs = inputs)
        XpRepository.flush() // phase 1 : l'XP est publiée après son écriture
        val shown = XpRepository.state.value.totalXp
        assertTrue("XP affichée ($shown) > 0", shown > 0)
        XpRepository.resetForTest() // processus tué puis relancé
        ledger.drop = false
        XpRepository.ensureLoaded(ctx, today = 600, ledger = ledger)
        val reread = XpRepository.state.value.totalXp
        assertTrue("XP relue ($reread) ≥ XP affichée ($shown)", reread >= shown)
    }
}
