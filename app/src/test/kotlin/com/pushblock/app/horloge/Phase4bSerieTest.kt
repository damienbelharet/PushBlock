package com.pushblock.app.horloge

import com.pushblock.app.home.DayFailure
import com.pushblock.app.home.DayVerdict
import com.pushblock.app.home.HomeLogic
import com.pushblock.app.home.VerdictKind
import com.pushblock.app.settings.TimerSettings
import com.pushblock.app.stats.CrossedRange
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.time.ClockState
import com.pushblock.app.time.FakeClockSource
import com.pushblock.app.usage.UsageStore
import com.pushblock.app.usage.UsageTracker
import com.pushblock.app.xp.AppEligibility
import com.pushblock.app.xp.InMemoryXpLedger
import com.pushblock.app.xp.XpEngine
import com.pushblock.app.xp.XpEntry
import com.pushblock.app.xp.XpRepository
import com.pushblock.app.xp.XpSource
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/*
 * Phase 4b (PLAN_horloge_serie.md §16.3, §16.4, §16.6) : série, semaine et coupures de bout en bout. UsageTracker réel sous
 * Robolectric, horloges simulées (jours fixes), processus tué puis relancé (mémoire vidée, disque gardé), journal d'XP en mémoire.
 * Une seule méthode par classe (singletons de processus).
 */

private val Z4B: ZoneId = ZoneId.of("Europe/Paris")
private const val IG4B = "com.instagram.android"
private const val TT4B = "com.zhiliaoapp.musically"
private const val M4B = 60_000L
private const val H4B = 60 * M4B
private const val D4B = 24 * H4B
private val J4B = LocalDate.of(2025, 6, 18).toEpochDay() // mercredi
private fun at4b(day: Long, h: Int, m: Int = 0, s: Int = 0) =
    LocalDate.ofEpochDay(day).atTime(h, m, s).atZone(Z4B).toInstant().toEpochMilli()

/** Base : installation sur un jour fixe, service connecté, journal d'XP en mémoire, catégories d'applis choisies par le test. */
abstract class Serie4b : Processus() {
    protected val ledger = InMemoryXpLedger()
    private val savedCategory = AppEligibility.categoryOf
    /** Catégorie Android par appli (4 = SOCIAL, éligible ; -1 = inconnue) ; posée après chaque chargement (le chargement la remplace). */
    protected var categories: Map<String, Int> = mapOf(IG4B to AppEligibility.CATEGORY_SOCIAL)

    @After fun restoreCategory() {
        AppEligibility.categoryOf = savedCategory
    }

    protected suspend fun start(day: Long, h: Int, m: Int = 0, network: Boolean = true, connected: Boolean = true) {
        XpRepository.ledgerForTest = ledger
        val w = at4b(day, h, m)
        install(FakeClockSource(wallMs = w, elapsedMs = 50_000_000L, bootCount = 7, zone = Z4B, networkMs = if (network) w else null))
        launch(connected)
    }

    /** Lancement du processus (premier ou après [kill]) : service connecté d'abord (comme `onServiceConnected`), puis chargement. */
    protected suspend fun launch(connected: Boolean = true) {
        if (connected) UsageTracker.setServiceConnected(true)
        UsageTracker.ensureLoaded(ctx)
        val c = categories
        AppEligibility.categoryOf = { c[it] ?: AppEligibility.CATEGORY_UNDEFINED }
    }

    protected suspend fun settle() {
        UsageTracker.awaitWritesForTest()
        XpRepository.flush()
    }

    protected fun today() = ClockState.today.value!!
    protected fun thresholds() = UsageTracker.effectiveThresholds(UsageTracker.state.value, today())
    protected fun streak() = HomeLogic.streak(StatsRepository.data.value, today(), thresholds(), UsageTracker.state.value.anyBlocked)
    protected fun verdict(day: Long) = DayVerdict.of(StatsRepository.data.value, day, today(), thresholds(), UsageTracker.state.value.anyBlocked)
    protected suspend fun entries(): List<XpEntry> = ledger.load()
    protected suspend fun has(key: String) = entries().any { it.key == key }
}

// ---------------------------------------------------------------- P3 de bout en bout

/** P3 : téléphone avancé d'un jour puis revenu (sans heure réseau) : J n'est ni clos ni `day_valid` ; un défi de blocage sur J casse la série. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P3AvanceUnJourPuisRetourTest : Serie4b() {
    @Test fun j_ni_clos_ni_valide_et_le_defi_casse_la_serie() = runBlocking {
        start(J4B, 10)
        fake.networkMs = null // plus d'heure réseau : seule l'heure du téléphone parle
        UsageTracker.refresh()
        fake.wallMs += D4B
        UsageTracker.refresh()
        assertEquals("jour de confiance inchangé", J4B, today())
        step(M4B)
        fake.wallMs -= D4B
        UsageTracker.refresh()
        settle()
        assertEquals(J4B, today())
        assertNull("J pas clos", stats()[J4B]?.frozen)
        assertFalse("pas de day_valid", has(XpEngine.dayValidKey(J4B)))
        UsageTracker.forceBlock(IG4B)
        UsageTracker.completeChallenge(IG4B, 0L, 10, startDay = J4B)
        settle()
        assertEquals(1, stats()[J4B]?.challenges)
        assertEquals("défi de blocage sur J : série à 0", 0, streak())
    }
}

/** P3, répété 30 fois : 0 XP de jour, 0 badge. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P3TrenteAllersRetoursTest : Serie4b() {
    @Test fun aucune_xp_de_jour_aucun_badge() = runBlocking {
        start(J4B, 10)
        fake.networkMs = null
        repeat(30) {
            fake.wallMs += D4B
            UsageTracker.refresh()
            step(M4B)
            fake.wallMs -= D4B
            UsageTracker.refresh()
        }
        settle()
        assertEquals(J4B, today())
        val bonus = entries().filter { it.source in setOf(XpSource.DAY_VALID, XpSource.DAY_COMPLETE, XpSource.WEEK_UNDER_LIMITS, XpSource.BADGE) }
        assertTrue("aucune XP de jour ni badge : $bonus", bonus.isEmpty())
        assertTrue("aucun jour clos", stats().values.all { it.frozen == null })
    }
}

/** P3 : téléphone à J+30 d'un coup, puis 24 h stables (R4, `REANCHOR`) : 30 jours sautés, série et badges inchangés. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P3TrenteJoursPuisVingtQuatreHeuresTest : Serie4b() {
    @Test fun trente_jours_sautes() = runBlocking {
        start(J4B, 10)
        fake.networkMs = null
        UsageTracker.refresh()
        fake.wallMs += 30 * D4B
        UsageTracker.refresh()
        assertEquals("pas encore de réancrage", J4B, today())
        step(D4B) // 24 h de temps réel, téléphone toujours 30 jours en avance
        UsageTracker.refresh()
        settle()
        val t = today()
        assertEquals("R4 : réancré sur l'heure du téléphone", J4B + 31, t)
        val skipped = StatsRepository.meta().crossed.single()
        assertEquals(CrossedRange(J4B + 1, J4B + 30, true), skipped)
        (J4B + 1..J4B + 30).forEach { assertEquals("jour $it", VerdictKind.SAUTE, verdict(it).kind) }
        assertEquals("J validé + aujourd'hui, les 30 jours enjambés ne comptent pas", 2, streak())
        assertTrue("aucun badge de série", entries().none { it.key.startsWith("badge:serie:") })
        assertTrue("aucun day_valid sur les jours sautés", (J4B + 1..J4B + 30).none { has(XpEngine.dayValidKey(it)) })
    }
}

// ---------------------------------------------------------------- P10 (Q4, Q34)

/**
 * P10, service coupé (même démarrage, processus mort, plage `MIDNIGHT`) : J−2 validé, J−1 sans mesure, J sous les limites → série 1.
 * Processus mort à J−2 23 h 50 (instant de mort connu), relancé à J 00 h 10 : 10 min sur J−2, 24 h sur J−1, 10 min sur J.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P10ServiceCoupeTest : Serie4b() {
    @Test fun serie_1() = runBlocking {
        start(J4B - 2, 8)
        UsageTracker.refresh()
        step(at4b(J4B - 2, 23, 50) - fake.wallMs)
        UsageTracker.heartbeat()
        fake.deathElapsedMs = fake.elapsedMs
        kill()
        step(at4b(J4B, 0, 10) - fake.wallMs)
        launch()
        settle()
        assertEquals(J4B, today())
        assertEquals(CrossedRange(J4B - 1, J4B - 1, false), StatsRepository.meta().crossed.single())
        assertEquals(10 * M4B, stats()[J4B - 2]?.unmonitoredMs)
        assertEquals(true, stats()[J4B - 2]?.frozen?.validated)
        assertEquals(DayVerdict(VerdictKind.RATE, listOf(DayFailure.NotMonitored)), verdict(J4B - 1))
        assertEquals(10 * M4B, stats()[J4B]?.unmonitoredMs)
        assertEquals(1, streak())
    }
}

/** P10, téléphone éteint (`BOOT_COUNT` changé, heure réseau, plage `REBOOT`) → série 2 ; rien compté sur l'ancien démarrage. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P10TelephoneEteintTest : Serie4b() {
    @Test fun serie_2() = runBlocking {
        start(J4B - 2, 8)
        UsageTracker.refresh()
        step(at4b(J4B - 2, 23, 50) - fake.wallMs)
        UsageTracker.heartbeat()
        kill()
        fake.bootCount = 8
        fake.elapsedMs = 10 * M4B
        fake.wallMs = at4b(J4B, 0, 10)
        fake.networkMs = fake.wallMs
        launch()
        settle()
        assertEquals(J4B, today())
        assertEquals(CrossedRange(J4B - 1, J4B - 1, true), StatsRepository.meta().crossed.single())
        assertEquals(VerdictKind.SAUTE, verdict(J4B - 1).kind)
        assertEquals(0L, stats()[J4B - 2]?.unmonitoredMs)
        assertEquals(true, stats()[J4B - 2]?.frozen?.validated)
        assertEquals(2, streak())
    }
}

/** P10 (Q34) : service connecté, aucun usage de la journée → ligne vide notée, jour validé (et `day_valid`). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P10ServiceConnecteSansUsageTest : Serie4b() {
    @Test fun ligne_vide_jour_valide() = runBlocking {
        start(J4B, 9)
        settle()
        assertNotNull("ligne vide du jour (touch)", stats()[J4B])
        assertEquals(0L, stats()[J4B]!!.usageMs)
        step(at4b(J4B + 1, 8) - fake.wallMs) // nuit sans aucun événement
        UsageTracker.refresh()
        settle()
        assertEquals(true, stats()[J4B]?.frozen?.validated)
        assertEquals(0L, stats()[J4B]?.unmonitoredMs)
        assertEquals(2, streak())
        assertTrue(has(XpEngine.dayValidKey(J4B)))
        assertEquals("gaps_known_from = lendemain du premier avancement", J4B + 1, StatsRepository.meta().gapsKnownFrom)
    }
}

// ---------------------------------------------------------------- P14 (§16.4)

/** P14 : bloqué à 23 h 50, dernière pompe à 00 h 01 → pompes et XP sur J+1 en défi libre sans gain ; J+1 pas raté ; difficulté inchangée. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P14MinuitPendantDefiTest : Serie4b() {
    @Test fun defi_libre_sans_gain_sur_le_jour_qui_commence() = runBlocking {
        start(J4B, 23, 50)
        UsageTracker.forceBlock(IG4B)
        assertTrue(IG4B in UsageTracker.state.value.blocked)
        val startDay = ClockState.today.value // lancement du défi
        step(11 * M4B) // 00 h 01
        UsageTracker.completeChallenge(IG4B, 0L, 20, startDay)
        settle()
        assertEquals(J4B + 1, today())
        val d = stats()[J4B + 1]!!
        assertEquals("aucun défi de blocage sur J+1", 0, d.challenges)
        assertEquals(1, d.freeChallenges)
        assertEquals(20, d.freePushUps)
        assertEquals("sans gain de temps", 0, d.freeMinutes)
        assertEquals(20, d.pushUps)
        assertEquals("rien sur J", 0, stats()[J4B]?.challenges ?: 0)
        val e = entries().single { it.key == XpEngine.pushUpsKey(d.challengeLog.single().atMs) }
        assertEquals(XpSource.PUSHUPS_FREE, e.source)
        assertEquals(J4B + 1, e.day)
        assertTrue("J+1 pas raté", verdict(J4B + 1).counts)
        assertEquals("difficulté inchangée", 0, UsageStore.load(ctx)!!.challengesToday)
    }
}

/** P14 : même résultat si l'appli est encore bloquée après minuit (condition `startDay < today` seule) ; elle est débloquée. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P14EncoreBloqueeApresMinuitTest : Serie4b() {
    @Test fun encore_bloquee() = runBlocking {
        start(J4B, 23, 50)
        UsageTracker.forceBlock(IG4B)
        val startDay = ClockState.today.value
        step(11 * M4B)
        UsageTracker.refresh()
        UsageTracker.forceBlock(IG4B) // encore bloquée sur J+1
        assertTrue(IG4B in UsageTracker.state.value.blocked)
        UsageTracker.completeChallenge(IG4B, 0L, 20, startDay)
        settle()
        val d = stats()[J4B + 1]!!
        assertEquals(0, d.challenges)
        assertEquals(1, d.freeChallenges)
        assertFalse("débloquée", IG4B in UsageTracker.state.value.blocked)
        assertEquals(0, UsageStore.load(ctx)!!.challengesToday)
        assertTrue(entries().any { it.source == XpSource.PUSHUPS_FREE && it.day == J4B + 1 })
    }
}

/** P14, témoin : même défi sans minuit = défi de blocage (compté, série cassée, difficulté +1 défi). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P14TemoinSansMinuitTest : Serie4b() {
    @Test fun defi_de_blocage() = runBlocking {
        start(J4B, 22, 0)
        UsageTracker.forceBlock(IG4B)
        val startDay = ClockState.today.value
        step(5 * M4B)
        UsageTracker.completeChallenge(IG4B, 0L, 20, startDay)
        settle()
        val d = stats()[J4B]!!
        assertEquals(1, d.challenges)
        assertEquals(0, d.freeChallenges)
        assertEquals(0, streak())
        assertEquals(1, UsageStore.load(ctx)!!.challengesToday)
        assertTrue(entries().any { it.source == XpSource.PUSHUPS_BLOCK && it.day == J4B })
    }
}

// ---------------------------------------------------------------- P16

/** P16 : appli éligible ajoutée à 23 h 58 → le jour clos n'est pas éligible (limites de début de journée), pas de `day_valid`. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P16AppliAjouteeA23h58Test : Serie4b() {
    @Test fun jour_clos_non_eligible() = runBlocking {
        categories = mapOf(TT4B to AppEligibility.CATEGORY_SOCIAL) // Instagram « inconnue », TikTok éligible
        start(J4B, 9)
        step(at4b(J4B, 23, 58) - fake.wallMs)
        UsageTracker.applySettings(TimerSettings(mapOf(IG4B to 15 * M4B, TT4B to 15 * M4B), 2))
        step(3 * M4B)
        UsageTracker.refresh()
        settle()
        val f = stats()[J4B]!!.frozen!!
        assertTrue(f.validated)
        assertFalse("TikTok n'était pas là au début de la journée : ${f.eligibleApps}", f.hasEligibleApp)
        assertFalse(has(XpEngine.dayValidKey(J4B)))
    }
}

/** P16, témoin : appli éligible présente dès le début de la journée → `day_valid`. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P16TemoinTest : Serie4b() {
    @Test fun jour_clos_eligible() = runBlocking {
        start(J4B, 9)
        step(at4b(J4B + 1, 0, 1) - fake.wallMs)
        UsageTracker.refresh()
        settle()
        assertEquals(setOf(IG4B), stats()[J4B]!!.frozen!!.eligibleApps)
        assertTrue(has(XpEngine.dayValidKey(J4B)))
    }
}

/**
 * P16 pendant un jour provisoire, puis confirmation : appli éligible ajoutée à 23 h 58 du jour provisoire P, confirmation (`CORRECTION`
 * P → R) à 23 h 59 : les limites de début de journée viennent de `provisional_limits` décalées sur R ; à minuit, R est clos non éligible.
 */
abstract class P16Provisoire : Serie4b() {
    protected suspend fun scenario(addAt2358: Boolean) {
        val p = J4B
        val r = p + 10
        start(p, 12, network = false)
        assertTrue(ClockState.status.value!!.provisional)
        step(at4b(p, 23, 58) - fake.wallMs)
        if (addAt2358) UsageTracker.applySettings(TimerSettings(mapOf(IG4B to 15 * M4B, TT4B to 15 * M4B), 2))
        else UsageTracker.refresh()
        step(M4B)
        fake.networkMs = at4b(r, 23, 59)
        UsageTracker.refresh()
        assertEquals(r, today())
        assertEquals(r, StatsRepository.meta().confirmedFrom)
        step(2 * M4B) // R+1 00 h 01
        UsageTracker.refresh()
        settle()
        assertEquals(r + 1, today())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P16ProvisoireTest : P16Provisoire() {
    @Test fun r_clos_non_eligible() = runBlocking {
        categories = mapOf(TT4B to AppEligibility.CATEGORY_SOCIAL)
        scenario(addAt2358 = true)
        val r = J4B + 10
        val f = stats()[r]!!.frozen!!
        assertFalse("limites de début de journée = celles du jour provisoire (Instagram seul) : ${f.eligibleApps}", f.hasEligibleApp)
        assertFalse(has(XpEngine.dayValidKey(r)))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P16ProvisoireTemoinTest : P16Provisoire() {
    @Test fun r_clos_eligible() = runBlocking {
        scenario(addAt2358 = false) // Instagram éligible dès le début du jour provisoire
        val r = J4B + 10
        assertEquals(setOf(IG4B), stats()[r]!!.frozen!!.eligibleApps)
        assertTrue(has(XpEngine.dayValidKey(r)))
    }
}

// ---------------------------------------------------------------- Q41 : coupures partielles

/** Service actif à 00 h 00 min 01 s, puis coupé toute la journée, rouvert le lendemain : ligne présente, ≈ 24 h, jour raté. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CoupureJourneeEntiereTest : Serie4b() {
    @Test fun jour_rate() = runBlocking {
        start(J4B - 1, 23, 0)
        step(at4b(J4B, 0, 0, 1) - fake.wallMs)
        UsageTracker.refresh()
        UsageTracker.setServiceConnected(false)
        step(D4B)
        UsageTracker.setServiceConnected(true)
        settle()
        assertEquals(J4B + 1, today())
        assertEquals(D4B - 1_000L, stats()[J4B]!!.unmonitoredMs)
        assertEquals(1_000L, stats()[J4B + 1]!!.unmonitoredMs)
        assertEquals(false, stats()[J4B]!!.frozen!!.validated)
        assertEquals(DayVerdict(VerdictKind.RATE, listOf(DayFailure.NotMonitored)), verdict(J4B))
        assertFalse(has(XpEngine.dayValidKey(J4B)))
    }
}

/** Processus tué par une installation (instant de mort connu, `ApplicationExitInfo`) et relancé 10 s après : 10 s comptées, jour validé. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CoupureReinstallation10sTest : Serie4b() {
    @Test fun dix_secondes() = runBlocking {
        start(J4B, 8)
        step(2 * H4B)
        UsageTracker.heartbeat() // repère « connecté » sauvegardé à 10 h
        step(2 * H4B)
        fake.deathElapsedMs = fake.elapsedMs // mort à 12 h
        kill()
        step(10_000L)
        launch()
        settle()
        assertEquals(10_000L, stats()[J4B]!!.unmonitoredMs)
        step(at4b(J4B + 1, 0, 5) - fake.wallMs)
        UsageTracker.refresh()
        settle()
        assertEquals(true, stats()[J4B]!!.frozen!!.validated)
        assertTrue(has(XpEngine.dayValidKey(J4B)))
    }
}

/** Témoin sans `ApplicationExitInfo` : coupure comptée depuis le dernier repère (prudent) : 2 h 10 s, jour raté. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CoupureReinstallationSansExitInfoTest : Serie4b() {
    @Test fun depuis_le_repere() = runBlocking {
        start(J4B, 8)
        step(2 * H4B)
        UsageTracker.heartbeat()
        step(2 * H4B)
        fake.deathElapsedMs = null
        kill()
        step(10_000L)
        launch()
        settle()
        assertEquals(2 * H4B + 10_000L, stats()[J4B]!!.unmonitoredMs)
        assertEquals(VerdictKind.AUJOURDHUI, verdict(J4B).kind)
        assertEquals(listOf<DayFailure>(DayFailure.NotMonitored), verdict(J4B).failures)
    }
}

/** Processus vivant, service coupé (`onUnbind`) puis relié : repère « coupé » sauvegardé à la déconnexion ; au-delà de 15 min, raté. */
abstract class CoupureProcessusVivant : Serie4b() {
    protected suspend fun scenario(cutMs: Long, rate: Boolean) {
        start(J4B, 9)
        step(H4B)
        UsageTracker.setServiceConnected(false)
        settle()
        assertTrue("repère « coupé » sauvegardé : ${UsageStore.load(ctx)!!.watch}", UsageStore.load(ctx)!!.watch!!.endsWith(":0"))
        step(cutMs)
        UsageTracker.setServiceConnected(true)
        settle()
        assertEquals(cutMs, stats()[J4B]!!.unmonitoredMs)
        assertEquals("aujourd'hui déjà raté ?", rate, !verdict(J4B).counts)
        step(at4b(J4B + 1, 0, 5) - fake.wallMs)
        UsageTracker.refresh()
        settle()
        assertEquals(!rate, stats()[J4B]!!.frozen!!.validated)
        assertEquals(!rate, has(XpEngine.dayValidKey(J4B)))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CoupureProcessusVivant16MinTest : CoupureProcessusVivant() {
    @Test fun seize_minutes_rate() = runBlocking { scenario(16 * M4B, rate = true) }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CoupureProcessusVivant10sTest : CoupureProcessusVivant() {
    @Test fun dix_secondes_valide() = runBlocking { scenario(10_000L, rate = false) }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CoupureProcessusVivant14MinTest : CoupureProcessusVivant() {
    @Test fun quatorze_minutes_valide() = runBlocking { scenario(14 * M4B, rate = false) }
}

/** Coupure de 23 h 50 à 00 h 20 : 10 min sur J, 20 min sur J+1 → J validé, J+1 raté. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CoupureAMinuitTest : Serie4b() {
    @Test fun coupee_a_minuit() = runBlocking {
        start(J4B, 23, 0)
        step(50 * M4B)
        UsageTracker.setServiceConnected(false)
        step(30 * M4B)
        UsageTracker.setServiceConnected(true)
        settle()
        assertEquals(J4B + 1, today())
        assertEquals(10 * M4B, stats()[J4B]!!.unmonitoredMs)
        assertEquals(20 * M4B, stats()[J4B + 1]!!.unmonitoredMs)
        assertEquals("J clos en connaissant sa coupure : validé", true, stats()[J4B]!!.frozen!!.validated)
        assertFalse("J+1 déjà raté", verdict(J4B + 1).counts)
        step(at4b(J4B + 2, 0, 5) - fake.wallMs)
        UsageTracker.refresh()
        settle()
        assertEquals(false, stats()[J4B + 1]!!.frozen!!.validated)
        assertTrue(has(XpEngine.dayValidKey(J4B)))
        assertFalse(has(XpEngine.dayValidKey(J4B + 1)))
    }
}

/** Service connecté, écran éteint 8 h sans aucun avancement : rien de compté, jour validé. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EcranEteintConnecteTest : Serie4b() {
    @Test fun huit_heures_de_silence() = runBlocking {
        start(J4B, 9)
        UsageTracker.onScreenChanged(false)
        step(8 * H4B)
        UsageTracker.onScreenChanged(true)
        settle()
        assertEquals(0L, stats()[J4B]!!.unmonitoredMs)
        step(at4b(J4B + 1, 0, 5) - fake.wallMs)
        UsageTracker.refresh()
        settle()
        assertEquals(true, stats()[J4B]!!.frozen!!.validated)
    }
}

/** Téléphone redémarré (`BOOT_COUNT` changé) pendant une coupure : rien de compté sur l'ancien démarrage. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CoupureRedemarrageTest : Serie4b() {
    @Test fun rien_sur_l_ancien_demarrage() = runBlocking {
        start(J4B, 9)
        step(H4B)
        UsageTracker.setServiceConnected(false) // coupé à 10 h, repère sauvegardé
        settle()
        kill()
        fake.bootCount = 8
        fake.elapsedMs = M4B
        fake.wallMs = at4b(J4B, 14)
        fake.networkMs = fake.wallMs
        launch()
        settle()
        assertEquals(J4B, today())
        assertEquals(0L, stats()[J4B]!!.unmonitoredMs)
        assertTrue(verdict(J4B).counts)
    }
}

// ---------------------------------------------------------------- Q42

/** Q42 : `gaps_known_from` = lendemain du premier avancement ; relancé le lendemain puis 10 jours plus tard : jamais reposé. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GapsKnownFromJamaisReposeTest : Serie4b() {
    @Test fun valeur_inchangee() = runBlocking {
        start(J4B, 10)
        settle()
        assertEquals(J4B + 1, StatsRepository.meta().gapsKnownFrom)
        kill()
        step(D4B)
        launch()
        settle()
        assertEquals(J4B + 1, today())
        assertEquals("relancé le lendemain : inchangé", J4B + 1, StatsRepository.meta().gapsKnownFrom)
        kill()
        step(10 * D4B)
        launch()
        settle()
        assertEquals(J4B + 11, today())
        assertEquals("relancé 10 jours plus tard : inchangé", J4B + 1, StatsRepository.meta().gapsKnownFrom)
    }
}
