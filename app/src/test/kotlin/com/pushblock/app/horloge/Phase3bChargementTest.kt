package com.pushblock.app.horloge

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.time.ClockSource
import com.pushblock.app.time.ClockState
import com.pushblock.app.time.FakeClockSource
import com.pushblock.app.time.Moment
import com.pushblock.app.time.TrustedAnchor
import com.pushblock.app.usage.DayLimitsRepository
import com.pushblock.app.usage.UsageStore
import com.pushblock.app.usage.UsageTracker
import com.pushblock.app.xp.XpDatabase
import com.pushblock.app.xp.XpRepository
import com.pushblock.app.xp.journeyDataStore
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/*
 * Phase 3b (PLAN_horloge_serie.md §15.7) : UsageTracker réel sous Robolectric, horloges simulées, processus tué puis relancé (mémoire
 * vidée, disque gardé). Une seule méthode par classe : DataStore et dépôts sont des singletons de processus.
 */

private const val IG = "com.instagram.android"
private val ZONE: ZoneId = ZoneId.of("Europe/Paris")
private const val H = 3_600_000L

private fun at(day: Long, h: Int, m: Int = 0, s: Int = 0) =
    LocalDate.ofEpochDay(day).atTime(h, m, s).atZone(ZONE).toInstant().toEpochMilli()

/** Jour réel d'il y a [n] jours (l'XP garde son horloge murale jusqu'à la phase 4 : les défis doivent être dans le passé réel). */
private fun daysAgo(n: Long) = LocalDate.now(ZONE).toEpochDay() - n

/** Base commune : source simulée, disque vidé avant et après, processus « tué » à la demande. */
abstract class Processus {
    protected val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private var saved: ClockSource? = null
    protected lateinit var fake: FakeClockSource

    /** Le temps passe de [ms] (heure murale, elapsed et heure réseau si elle est lue). */
    protected fun step(ms: Long) {
        fake.wallMs += ms
        fake.elapsedMs += ms
        fake.networkMs = fake.networkMs?.plus(ms)
    }

    /** Le processus meurt : écritures lancées attendues, mémoire vidée, disque gardé. */
    protected suspend fun kill() {
        UsageTracker.awaitWritesForTest()
        XpRepository.flush()
        UsageTracker.resetForTest()
        StatsRepository.resetForTest()
        DayLimitsRepository.resetForTest(ctx, clearDisk = false)
        XpRepository.resetForTest()
        ClockState.resetForTest()
        ClockState.source = fake
    }

    private suspend fun wipe() {
        UsageTracker.awaitWritesForTest()
        XpRepository.flush()
        UsageTracker.resetForTest()
        StatsRepository.clearDiskForTest(ctx)
        DayLimitsRepository.resetForTest(ctx, clearDisk = true)
        UsageStore.clearForTest(ctx)
        ctx.journeyDataStore.edit { it.clear() }
        clearXpLedger()
        XpRepository.ledgerForTest = null
        XpRepository.retryBaseMs = 1_000L
        XpRepository.resetForTest()
        ClockState.resetForTest()
    }

    /**
     * Journal d'XP Room (`xp.db`) : sa base est gardée par [XpRepository] pour tout le processus de test (singleton), donc un test
     * suivant de la même JVM retrouvait les entrées du précédent (même clé `pushups:<atMs>` quand deux tests datent un défi au même
     * instant). Vidé ici (hors du fil principal : Room l'interdit).
     */
    private suspend fun clearXpLedger() {
        val field = XpRepository::class.java.getDeclaredField("database").apply { isAccessible = true }
        val db = field.get(XpRepository) as XpDatabase? ?: return
        withContext(Dispatchers.IO) { db.clearAllTables() }
    }

    /** À appeler en tête du test, avec la première lecture des horloges. */
    protected fun install(source: FakeClockSource) {
        fake = source
        ClockState.source = source
    }

    @Before fun before() = runBlocking {
        saved = ClockState.source
        wipe()
    }

    @After fun after() = runBlocking {
        wipe()
        ClockState.source = saved
    }

    protected fun stats() = StatsRepository.data.value.days
}

/** Test d'ordre (§15.2) : stats puis (minuteur + ancre) ; tué entre les deux juste après minuit, l'état relu est cohérent. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OrdreStatsPuisAncreTest : Processus() {
    @Test fun tue_entre_les_stats_et_l_ancre_etat_relu_coherent() = runBlocking {
        val d = daysAgo(2)
        install(FakeClockSource(wallMs = at(d, 23, 59, 50), elapsedMs = 50_000_000L, bootCount = 7, zone = ZONE, networkMs = at(d, 23, 59, 50)))
        UsageTracker.ensureLoaded(ctx)
        UsageTracker.completeChallenge(IG, 0L, 10)
        UsageTracker.awaitWritesForTest()
        val before = UsageStore.load(ctx)!! // minuteur + ancre d'avant minuit

        step(20_000) // 00:00:10
        UsageTracker.refresh() // minuit : jour d clos, sauvegarde forcée
        UsageTracker.completeChallenge(IG, 0L, 15)
        UsageTracker.awaitWritesForTest()
        val frozenD = stats()[d]?.frozen
        assertNotNull("jour d clos au minuit", frozenD)
        UsageStore.save(ctx, before) // tué entre les deux : stats écrites, minuteur + ancre restés ceux d'avant minuit
        kill()

        step(5_000) // relance (même démarrage)
        UsageTracker.ensureLoaded(ctx)
        UsageTracker.awaitWritesForTest()
        assertEquals("jour de confiance", d + 1, ClockState.today.value)
        assertEquals("défi de la veille compté une fois", 1, stats()[d]?.challenges)
        assertEquals("veille close une seule fois, mêmes limites", frozenD, stats()[d]?.frozen)
        assertEquals("défi d'après minuit compté une fois", 1, stats()[d + 1]?.challenges)
        assertNull(stats()[d + 1]?.frozen)
        val reread = UsageStore.load(ctx)!!
        assertEquals("minuteur sur le jour de confiance", d + 1, reread.dayEpoch)
        assertEquals("ancre sur le jour de confiance", d + 1, TrustedAnchor.decode(reread.anchor)?.trustedDay)
        XpRepository.flush()
        val keys = stats().values.flatMap { s -> s.challengeLog.map { "pushups:${it.atMs}" } }
        keys.forEach { k -> assertEquals("XP de $k une seule fois", 1, (d..d + 1).sumOf { day -> XpRepository.entriesOfDay(day).count { it.key == k } }) }
    }
}

/**
 * Tué juste après minuit entre les stats et l'ancre, puis téléphone redémarré hors ligne (heure du téléphone fausse) : la borne basse est
 * encore la veille. Défi et XP retardés, jamais perdus ; aucune écriture sous un jour passé ; instants strictement croissants.
 */
abstract class TueApresMinuitRedemarrageHorsLigne : Processus() {
    /** Jour d, fixe (ne dépend pas de la date réelle). */
    protected abstract val d: Long

    @Test fun defi_et_xp_retardes_jamais_perdus() = runBlocking {
        val d = d
        // Journal d'XP qui perd ses écritures le temps du défi d'après minuit (phase 4a : plus d'horloge d'XP pour les refuser).
        val ledger = JournalPerdu()
        XpRepository.ledgerForTest = ledger
        install(FakeClockSource(wallMs = at(d, 23, 59, 50), elapsedMs = 50_000_000L, bootCount = 7, zone = ZONE, networkMs = at(d, 23, 59, 50)))
        UsageTracker.ensureLoaded(ctx)
        UsageTracker.awaitWritesForTest()
        val before = UsageStore.load(ctx)!!

        step(20_000) // 00:00:10, jour d+1
        ledger.drop = true // l'écriture d'XP n'a pas lieu (processus tué avant)
        UsageTracker.completeChallenge(IG, 0L, 15)
        UsageTracker.awaitWritesForTest()
        XpRepository.flush()
        val atMs = stats()[d + 1]!!.challengeLog.single().atMs
        UsageStore.save(ctx, before)
        kill()
        ledger.drop = false

        // Téléphone redémarré hors ligne, horloge du téléphone en 1970 : borne basse = 23:59:50 + 5 s, encore le jour d.
        fake.bootCount = 8
        fake.elapsedMs = 5_000L
        fake.networkMs = null
        fake.wallMs = 0L
        UsageTracker.ensureLoaded(ctx)
        XpRepository.flush()
        assertEquals("borne basse : encore la veille", d, ClockState.today.value)
        assertEquals("défi gardé dans sa ligne", 1, stats()[d + 1]?.challenges)
        assertTrue("XP pas encore créditée (jour à venir)", XpRepository.entriesOfDay(d + 1).none { it.key == "pushups:$atMs" })

        UsageTracker.completeChallenge(IG, 0L, 5) // un défi maintenant : sous le jour de confiance d
        UsageTracker.awaitWritesForTest()
        assertTrue("aucune ligne en 1970 ni sous la veille", stats().keys.all { it >= d })
        assertEquals(setOf(d, d + 1), stats().keys)
        assertEquals("instant strictement croissant après le redémarrage", atMs + 1, stats()[d]!!.challengeLog.single().atMs)

        fake.elapsedMs += 10_000L // la borne basse passe minuit
        UsageTracker.refresh()
        XpRepository.flush()
        assertEquals(d + 1, ClockState.today.value)
        val credited = XpRepository.entriesOfDay(d + 1).filter { it.key == "pushups:$atMs" }
        assertEquals("XP du défi retardé créditée une fois, sur son jour", 1, credited.size)
        assertEquals("défi compté une seule fois", 1, stats()[d + 1]?.challenges)
    }
}

/** Jour d = 15/06/2025. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TueApresMinuitRedemarrageHorsLigneTest : TueApresMinuitRedemarrageHorsLigne() {
    override val d = LocalDate.of(2025, 6, 15).toEpochDay()
}

/** Seconde date : d = 28/03/2026, d + 1 = jour du passage à l'heure d'été à Paris. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TueApresMinuitRedemarrageHorsLigneAutreDateTest : TueApresMinuitRedemarrageHorsLigne() {
    override val d = LocalDate.of(2026, 3, 28).toEpochDay()
}

/** Journal d'XP en mémoire qui perd les écritures tant que [drop] est vrai (processus tué avant l'insertion) ; gardé entre deux « processus ». */
class JournalPerdu : com.pushblock.app.xp.XpLedgerStore {
    var drop = false
    private val inner = com.pushblock.app.xp.InMemoryXpLedger()
    override suspend fun load() = inner.load()
    override suspend fun credit(entries: List<com.pushblock.app.xp.XpEntry>) = if (drop) emptyList() else inner.credit(entries)
    override suspend fun clear() = inner.clear()
    override suspend fun shiftDays(delta: Long, marker: com.pushblock.app.xp.XpEntry) { if (!drop) inner.shiftDays(delta, marker) }
}

/**
 * P6 B (inversé en phase 4a, §16.6) : sous un recul d'horloge du téléphone de 3 h (heure réseau juste), le défi est daté en heure de
 * confiance et CRÉDITÉ sur d (avant la phase 4 : refusé par la garde d'horloge de l'XP, désormais supprimée).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class XpSousReculTest : Processus() {
    @Test fun defi_en_heure_de_confiance_credite_sous_recul() = runBlocking {
        val d = LocalDate.of(2025, 6, 15).toEpochDay()
        install(FakeClockSource(wallMs = at(d, 10), elapsedMs = 50_000_000L, bootCount = 7, zone = ZONE, networkMs = at(d, 10)))
        UsageTracker.ensureLoaded(ctx)
        UsageTracker.completeChallenge(IG, 0L, 10)
        XpRepository.flush()
        val first = stats()[d]!!.challengeLog.single().atMs
        assertTrue("témoin : défi crédité à l'heure juste", XpRepository.entriesOfDay(d).any { it.key == "pushups:$first" })

        step(60_000)
        fake.wallMs -= 3 * H // heure du téléphone reculée de 3 h (l'heure réseau reste juste)
        UsageTracker.completeChallenge(IG, 0L, 20)
        XpRepository.flush()
        val second = stats()[d]!!.challengeLog.last().atMs
        assertEquals("défi compté dans les stats, jour de confiance", 2, stats()[d]?.challenges)
        assertTrue("daté en heure de confiance", second >= at(d, 10, 1))
        assertTrue("XP créditée sur d (phase 4 : plus de refus)", XpRepository.entriesOfDay(d).any { it.key == "pushups:$second" })
    }
}

/** P5 A : horloge réglée sur la veille (close, validée) le matin : tout va dans le jour de confiance, la veille ne bouge pas. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P5ReculSurLaVeilleTest : Processus() {
    @Test fun p5_a_ecritures_sous_le_jour_de_confiance() = runBlocking {
        val d = daysAgo(1)
        install(FakeClockSource(wallMs = at(d - 1, 22), elapsedMs = 50_000_000L, bootCount = 7, zone = ZONE, networkMs = at(d - 1, 22)))
        UsageTracker.ensureLoaded(ctx)
        UsageTracker.completeChallenge(IG, 0L, 10)
        step(11 * H) // 09:00 le jour d : veille close
        UsageTracker.refresh()
        val eve = stats()[d - 1]
        assertNotNull(eve?.frozen)

        fake.networkMs = null // hors ligne
        fake.wallMs -= 24 * H // le téléphone est réglé sur la veille
        step(60_000)
        UsageTracker.completeChallenge(IG, 0L, 20)
        UsageTracker.completeChallenge(IG, 0L, 30)
        assertEquals("jour de confiance inchangé", d, ClockState.today.value)
        assertEquals("veille close intacte", eve, stats()[d - 1])
        assertEquals(2, stats()[d]?.challenges)
    }
}

/** P5 B (installation existante) : téléphone redémarré en 1970, hors ligne : aucune ligne en 1970, écritures sous la borne basse. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P5Demarrage1970InstallationExistanteTest : Processus() {
    @Test fun p5_b_borne_basse_jamais_1970() = runBlocking {
        val d = daysAgo(1)
        install(FakeClockSource(wallMs = at(d, 12), elapsedMs = 50_000_000L, bootCount = 7, zone = ZONE, networkMs = at(d, 12)))
        UsageTracker.ensureLoaded(ctx)
        UsageTracker.completeChallenge(IG, 0L, 10)
        kill()

        fake.bootCount = 8
        fake.elapsedMs = 30_000L
        fake.networkMs = null
        fake.wallMs = at(0, 10) // 1er janvier 1970
        UsageTracker.ensureLoaded(ctx)
        UsageTracker.completeChallenge(IG, 0L, 20)
        assertTrue("jour de confiance jamais avant le dernier jour", ClockState.today.value!! >= d)
        assertTrue("aucune ligne en 1970", stats().keys.all { it >= d })
        assertEquals(2, stats()[d]?.challenges)
    }
}

/** P5 B (installation neuve) : premier lancement en 1970 hors ligne = jour provisoire ; l'heure réseau le corrige, rien ne reste en 1970. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P5Demarrage1970InstallationNeuveTest : Processus() {
    @Test fun p5_b_jour_provisoire_corrige() = runBlocking {
        val d = daysAgo(1)
        install(FakeClockSource(wallMs = at(0, 10), elapsedMs = 50_000_000L, bootCount = 7, zone = ZONE))
        UsageTracker.ensureLoaded(ctx)
        assertEquals(0L, ClockState.today.value)
        UsageTracker.completeChallenge(IG, 0L, 10)
        assertEquals(setOf(0L), StatsRepository.meta().provisionalDays)

        step(5 * 60_000L)
        fake.networkMs = at(d, 10, 5) // le réseau arrive (le téléphone reste en 1970)
        UsageTracker.refresh()
        UsageTracker.awaitWritesForTest()
        assertEquals(d, ClockState.today.value)
        assertEquals("rien ne reste en 1970", setOf(d), stats().keys)
        assertEquals(1, stats()[d]?.challenges)
        assertEquals("0>$d", StatsRepository.meta().correctionDone)
        assertTrue(StatsRepository.meta().provisionalDays.isEmpty())
    }
}

/** P17 : date réglée 400 jours en avant (et relance du processus) : l'historique n'est jamais purgé. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P17DateTresEnAvanceTest : Processus() {
    @Test fun p17_historique_garde() = runBlocking {
        val d = daysAgo(1)
        install(FakeClockSource(wallMs = at(d, 12), elapsedMs = 50_000_000L, bootCount = 7, zone = ZONE, networkMs = at(d, 12)))
        UsageTracker.ensureLoaded(ctx)
        StatsRepository.addUsage(d - 300, IG, 60_000L)
        StatsRepository.addUsage(d - 10, IG, 60_000L)
        StatsRepository.flush(ctx)

        fake.networkMs = null
        fake.wallMs += 400 * 24 * H // erreur d'année
        step(1_000)
        UsageTracker.completeChallenge(IG, 0L, 10) // une écriture
        assertEquals(d, ClockState.today.value)
        assertTrue("historique gardé après une écriture", stats().keys.containsAll(listOf(d - 300, d - 10, d)))
        kill()

        step(1_000) // relance, même démarrage, téléphone toujours en avance
        UsageTracker.ensureLoaded(ctx)
        UsageTracker.completeChallenge(IG, 0L, 10)
        assertTrue("historique gardé après le chargement", stats().keys.containsAll(listOf(d - 300, d - 10, d)))
        assertTrue("aucune ligne dans le futur", stats().keys.all { it <= d })
    }
}

/**
 * Installation neuve hors ligne, téléphone 400 jours en avance, historique déjà sur le disque : jour provisoire (ni purge ni clôture),
 * minuit provisoire, puis l'heure réseau corrige (−400 jours) : lignes décalées, chaque jour clos avec ses limites, `day_limits` reprend.
 * Tué après l'écriture des stats de la correction : rejouée sans double décalage, limites relues de la même écriture.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProvisoirePlus400Test : Processus() {
    @Test fun historique_garde_puis_correction_et_cloture() = runBlocking {
        val d = daysAgo(1)
        // Historique (sans ancre ni minuteur sur le disque : installation « neuve » pour le minuteur).
        install(FakeClockSource(wallMs = at(d + 400, 10), elapsedMs = 50_000_000L, bootCount = 7, zone = ZONE))
        StatsRepository.ensureLoaded(ctx, Moment(at(d, 9), 1L, d, ZONE))
        StatsRepository.addUsage(d - 10, IG, 60_000L)
        StatsRepository.flush(ctx)
        StatsRepository.resetForTest()

        UsageTracker.ensureLoaded(ctx)
        assertEquals(d + 400, ClockState.today.value)
        assertTrue(ClockState.status.value!!.provisional)
        UsageTracker.completeChallenge(IG, 0L, 10)
        assertTrue("historique gardé (aucune purge)", (d - 10) in stats())
        assertTrue("aucune clôture pendant le jour provisoire", stats().values.all { it.frozen == null })

        step(15 * H) // 01:00 le jour d+401 (minuit provisoire)
        UsageTracker.refresh()
        UsageTracker.completeChallenge(IG, 0L, 20)
        assertEquals(d + 401, ClockState.today.value)
        assertTrue("toujours aucune clôture", stats().values.all { it.frozen == null })
        assertEquals(setOf(d + 400, d + 401), StatsRepository.meta().provisionalDays)
        val limits = StatsRepository.meta().provisionalLimits
        assertEquals(setOf(d + 400, d + 401), limits.keys)
        UsageTracker.awaitWritesForTest()
        val provisionalSnapshot = UsageStore.load(ctx)!!

        step(5 * 60_000L)
        fake.networkMs = at(d + 1, 1, 5) // le réseau arrive : 400 jours en arrière
        UsageTracker.refresh()
        UsageTracker.awaitWritesForTest()
        assertEquals(d + 1, ClockState.today.value)
        val afterFix = stats()
        assertEquals(setOf(d - 10, d, d + 1), afterFix.keys)
        assertEquals(1, afterFix[d]?.challenges)
        assertEquals(1, afterFix[d + 1]?.challenges)
        assertNotNull("jour d clos à la confirmation", afterFix[d]?.frozen)
        assertEquals("avec SES limites de début de journée", limits[d + 400], afterFix[d]?.frozen?.appLimits)
        assertNull("aujourd'hui jamais clos", afterFix[d + 1]?.frozen)
        assertEquals("${d + 401}>${d + 1}", StatsRepository.meta().correctionDone)
        assertEquals("day_limits reprend avec les limites du jour provisoire", limits[d + 401], DayLimitsRepository.startFor(d + 1))

        UsageStore.save(ctx, provisionalSnapshot) // tué après l'écriture des stats : l'ancre relue est encore provisoire
        DayLimitsRepository.resetForTest(ctx, clearDisk = true) // et day_limits pas encore écrit
        kill()
        step(1_000)
        UsageTracker.ensureLoaded(ctx)
        UsageTracker.awaitWritesForTest()
        assertEquals(d + 1, ClockState.today.value)
        assertEquals("rejouée sans double décalage", afterFix.keys, stats().keys)
        assertEquals(afterFix[d], stats()[d])
        assertEquals("limites relues de la même écriture (stats)", limits[d + 401], StatsRepository.provisionalLimitsFor(d + 1))
        assertEquals("day_limits reprend avec elles", limits[d + 401], DayLimitsRepository.startFor(d + 1))
    }
}

/** Instants de défi strictement croissants après un redémarrage du processus pendant une stagnation (dernier instant relu). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class InstantsDefiRedemarrageTest : Processus() {
    @Test fun strictement_croissants_apres_un_redemarrage() = runBlocking {
        install(FakeClockSource())
        val m = Moment(1_800_000_000_000L, 1L, 20_833L, ZONE) // heure de confiance qui stagne : même nowMs
        StatsRepository.ensureLoaded(ctx, m)
        val a1 = StatsRepository.addChallenge(m, 10)
        val a2 = StatsRepository.addFreeChallenge(m, 10, 5)
        StatsRepository.flush(ctx)
        StatsRepository.resetForTest() // processus relancé
        StatsRepository.ensureLoaded(ctx, m)
        val a3 = StatsRepository.addChallenge(m, 10)
        assertEquals(listOf(m.nowMs, m.nowMs + 1, m.nowMs + 2), listOf(a1, a2, a3))
    }
}
