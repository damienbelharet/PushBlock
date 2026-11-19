package com.pushblock.app.horloge

import com.pushblock.app.stats.FreePending
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.time.ClockState
import com.pushblock.app.time.FakeClockSource
import com.pushblock.app.usage.UsageStore
import com.pushblock.app.usage.UsageTracker
import com.pushblock.app.util.Constants
import com.pushblock.app.xp.InMemoryXpLedger
import com.pushblock.app.xp.XpRepository
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/*
 * Phase 5a (PLAN_horloge_serie.md §17.3, §17.5) : défi libre de bout en bout. UsageTracker réel sous Robolectric, horloges simulées
 * (jours fixes), processus tué puis relancé (mémoire vidée, disque gardé), journal d'XP en mémoire. Deux applis surveillées par
 * défaut (Instagram, Instagram Lite) : le crédit attend le choix ; Lite bloquée = une seule appli éligible, attribution directe.
 * Une seule méthode par classe (singletons de processus).
 */

private val Z5A: ZoneId = ZoneId.of("Europe/Paris")
private const val IG = Constants.DEFAULT_MONITORED_PACKAGE
private const val LITE = Constants.DEFAULT_MONITORED_PACKAGE_LITE
private const val MN = 60_000L
private val J5A = LocalDate.of(2025, 6, 18).toEpochDay()
private fun at5a(day: Long, h: Int, m: Int = 0, s: Int = 0) =
    LocalDate.ofEpochDay(day).atTime(h, m, s).atZone(Z5A).toInstant().toEpochMilli()

abstract class Defi5a : Processus() {
    protected val ledger = InMemoryXpLedger()

    protected suspend fun start(day: Long, h: Int, m: Int = 0, s: Int = 0) {
        XpRepository.ledgerForTest = ledger
        val w = at5a(day, h, m, s)
        install(FakeClockSource(wallMs = w, elapsedMs = 50_000_000L, bootCount = 7, zone = Z5A, networkMs = w))
        launch()
        assertEquals("deux applis surveillées par défaut", setOf(IG, LITE), UsageTracker.state.value.packages)
    }

    protected suspend fun launch() {
        UsageTracker.setServiceConnected(true)
        UsageTracker.ensureLoaded(ctx)
    }

    protected suspend fun settle() {
        UsageTracker.awaitWritesForTest()
        XpRepository.flush()
    }

    protected fun today() = ClockState.today.value!!
    protected fun st() = UsageTracker.state.value
    protected fun limit(pkg: String) = st().usage.getValue(pkg).dayLimitMs
    protected fun row(day: Long) = stats()[day]
}

/** Scénario C : tué sur « Où mettre ton temps ? » → crédit relu, feuille due, attribué une fois ; `freeMinutes` à l'attribution. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DefiLibreTueSurLeChoixTest : Defi5a() {
    @Test fun credit_relu_et_attribue_une_fois() = runBlocking {
        start(J5A, 10)
        assertEquals(12 * MN, UsageTracker.completeFreeChallenge(20, 12))
        settle()
        assertEquals(12 * MN, st().freePendingMs)
        assertEquals("freeMinutes écrit à l'attribution seulement", 0, row(J5A)!!.freeMinutes)
        assertEquals(1, row(J5A)!!.freeChallenges)
        kill()

        step(MN)
        launch()
        assertEquals("crédit relu", 12 * MN, st().freePendingMs)
        assertTrue("feuille due au retour (Q44)", st().freePickerDue)
        assertEquals(12 * MN, UsageTracker.applyFreeCredit(IG, 12 * MN))
        assertEquals(0L, UsageTracker.applyFreeCredit(LITE, 12 * MN))
        settle()
        assertEquals(27 * MN, limit(IG))
        assertEquals(15 * MN, limit(LITE))
        assertEquals(12, row(J5A)!!.freeMinutes)
        assertEquals(mapOf(IG to 12 * MN), row(J5A)!!.freeBonus)
        assertNull(StatsRepository.meta().freePending)
        kill()

        step(MN)
        launch()
        assertEquals(27 * MN, limit(IG))
        assertEquals(0L, st().freePendingMs)
    }
}

/** Tué entre les stats et le minuteur : supplément et plafond relus des stats (la sauvegarde du minuteur n'en sait rien). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DefiLibreTueEntreStatsEtMinuteurTest : Defi5a() {
    @Test fun supplement_et_plafond_relus() = runBlocking {
        start(J5A, 10)
        UsageTracker.forceBlock(LITE)
        settle()
        val before = UsageStore.load(ctx)!!
        assertEquals("une seule appli éligible : attribution directe", 20 * MN, UsageTracker.completeFreeChallenge(30, 20))
        settle()
        assertEquals(35 * MN, limit(IG))
        UsageStore.save(ctx, before)
        kill()

        step(MN)
        launch()
        assertEquals(35 * MN, limit(IG))
        assertEquals("plafond = max(sauvegardé, supplément)", 20 * MN, st().freeCreditMs)
        assertEquals(0L, st().freePendingMs)
    }
}

/** Q45 : crédit en attente au minuit de confiance → expiré ; pompes et défi gardés, `freeMinutes` à 0. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DefiLibreMinuitEnAttenteTest : Defi5a() {
    @Test fun credit_expire_a_minuit() = runBlocking {
        start(J5A, 23, 50)
        UsageTracker.completeFreeChallenge(20, 12)
        settle()
        assertEquals(12 * MN, st().freePendingMs)
        assertEquals(FreePending(J5A, 12 * MN), StatsRepository.meta().freePending)
        val xp = XpRepository.state.value.totalXp
        step(15 * MN)
        UsageTracker.refresh()
        settle()
        assertEquals(J5A + 1, today())
        assertEquals(0L, st().freePendingMs)
        assertNull("expiré sur le disque aussi", StatsRepository.meta().freePending)
        assertEquals(0, row(J5A)!!.freeMinutes)
        assertEquals(20, row(J5A)!!.pushUps)
        assertEquals(1, row(J5A)!!.freeChallenges)
        assertTrue(XpRepository.state.value.totalXp >= xp)
        kill()
        step(MN)
        launch()
        assertEquals(0L, st().freePendingMs)
    }
}

/** Toutes bloquées : pas de feuille ; débloquée par un défi de blocage → feuille due, attribution. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DefiLibreToutesBloqueesTest : Defi5a() {
    @Test fun feuille_apres_le_deblocage() = runBlocking {
        start(J5A, 10)
        UsageTracker.forceBlock(IG)
        UsageTracker.forceBlock(LITE)
        assertEquals(12 * MN, UsageTracker.completeFreeChallenge(20, 12))
        settle()
        assertEquals(12 * MN, st().freePendingMs)
        assertFalse(st().freePickerDue)
        assertEquals(0L, UsageTracker.applyFreeCredit(IG, 12 * MN))
        UsageTracker.completeChallenge(IG, 0L, 10)
        settle()
        assertTrue(st().freePickerDue)
        assertEquals(listOf(IG), st().freeTargets)
        assertEquals(12 * MN, UsageTracker.applyFreeCredit(IG, 12 * MN))
        assertEquals(15 * MN + 12 * MN, limit(IG))
    }
}

/** Défi libre à cheval sur minuit : gain au NOUVEAU jour, sur son plafond ; rien écrit dans le jour clos. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DefiLibreChevalMinuitTest : Defi5a() {
    @Test fun gain_au_nouveau_jour() = runBlocking {
        start(J5A, 23, 40)
        UsageTracker.forceBlock(LITE)
        UsageTracker.completeFreeChallenge(30, 20)
        UsageTracker.completeFreeChallenge(20, 12) // plafond : 10
        settle()
        assertEquals(mapOf(IG to 30 * MN), row(J5A)!!.freeBonus)
        assertEquals(30 * MN, st().freeCreditMs)
        step(19 * MN + 50_000) // 23:59:50, le défi commence
        UsageTracker.refresh()
        step(30_000) // fini à 00:00:20
        assertEquals("plafond du nouveau jour", 20 * MN, UsageTracker.completeFreeChallenge(30, 20))
        settle()
        assertEquals(J5A + 1, today())
        val closed = row(J5A)!!
        assertEquals(2, closed.freeChallenges)
        assertEquals(mapOf(IG to 30 * MN), closed.freeBonus)
        assertEquals(30, closed.freeMinutes)
        assertTrue("jour clos", closed.frozen != null)
        assertEquals(1, row(J5A + 1)!!.freeChallenges)
        assertEquals("deux applis débloquées au nouveau jour : en attente", FreePending(J5A + 1, 20 * MN), StatsRepository.meta().freePending)
        assertEquals(15 * MN, limit(IG))
    }
}

/**
 * Point 2 de la relecture : jour provisoire, supplément et crédit en attente, `CORRECTION` ; tué après l'écriture des stats décalées,
 * avant l'ancre (sauvegarde du minuteur encore sur le jour provisoire) → relus sur le vrai jour.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DefiLibreCorrectionTueAvantAncreTest : Provisoire() {
    @Test fun relus_sur_le_vrai_jour() = runBlocking {
        val p = LocalDate.of(2025, 6, 15).toEpochDay()
        val r = p - 3
        installOffline(p)
        UsageTracker.setServiceConnected(true)
        UsageTracker.completeFreeChallenge(20, 12)
        UsageTracker.applyFreeCredit(Constants.DEFAULT_MONITORED_PACKAGE, 12 * MN)
        UsageTracker.completeFreeChallenge(10, 5)
        settle()
        val before = UsageStore.load(ctx)!!
        confirm(at5a(r, 12))
        assertEquals(r, ClockState.today.value)
        assertEquals(mapOf(Constants.DEFAULT_MONITORED_PACKAGE to 12 * MN), stats()[r]!!.freeBonus)
        assertEquals(FreePending(r, 5 * MN), StatsRepository.meta().freePending)
        UsageStore.save(ctx, before)
        kill()

        step(5_000)
        UsageTracker.ensureLoaded(ctx)
        settle()
        assertEquals(r, ClockState.today.value)
        val s = UsageTracker.state.value
        assertEquals(27 * MN, s.usage.getValue(Constants.DEFAULT_MONITORED_PACKAGE).dayLimitMs)
        assertEquals(5 * MN, s.freePendingMs)
        assertEquals(17 * MN, s.freeCreditMs)
    }
}

/** REBOOT : borne basse sur le même jour → supplément gardé ; nouveau jour confirmé → remis à zéro. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DefiLibreRebootTest : Defi5a() {
    @Test fun garde_le_meme_jour_remet_au_nouveau() = runBlocking {
        start(J5A, 10)
        UsageTracker.forceBlock(LITE)
        UsageTracker.completeFreeChallenge(30, 20)
        settle()
        kill()
        fake.bootCount = 8
        fake.elapsedMs = 60_000L
        fake.wallMs += 2 * MN
        fake.networkMs = fake.wallMs
        launch()
        assertEquals(J5A, today())
        assertEquals("même jour : gardé", 35 * MN, limit(IG))
        assertEquals(20 * MN, st().freeCreditMs)
        settle()
        kill()
        fake.bootCount = 9
        fake.elapsedMs = 60_000L
        fake.wallMs = at5a(J5A + 1, 9)
        fake.networkMs = fake.wallMs
        launch()
        assertEquals(J5A + 1, today())
        assertEquals(15 * MN, limit(IG))
        assertEquals(0L, st().freeCreditMs)
    }
}

/** Point 5 : ligne du nouveau jour déjà porteuse (écrite juste après minuit, tué avec le minuteur d'avant minuit) → relue au MIDNIGHT. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DefiLibreLigneCibleMinuitTest : Defi5a() {
    @Test fun ligne_cible_relue() = runBlocking {
        start(J5A, 23, 59, 50)
        settle()
        val before = UsageStore.load(ctx)!!
        step(20_000)
        UsageTracker.refresh()
        assertEquals(J5A + 1, today())
        UsageTracker.completeFreeChallenge(20, 12)
        UsageTracker.applyFreeCredit(IG, 12 * MN)
        UsageTracker.completeFreeChallenge(10, 5)
        settle()
        UsageStore.save(ctx, before)
        kill()

        step(5_000)
        launch()
        assertEquals(J5A + 1, today())
        assertEquals(27 * MN, limit(IG))
        assertEquals(5 * MN, st().freePendingMs)
        assertEquals(17 * MN, st().freeCreditMs)
    }
}

/** §17.4 : l'XP ne bouge pas à l'attribution ni à la relance ; `freeMinutes` = gain réel, écrit à l'attribution. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DefiLibreXpTest : Defi5a() {
    @Test fun xp_inchangee_a_l_attribution() = runBlocking {
        start(J5A, 10)
        UsageTracker.completeFreeChallenge(30, 20)
        UsageTracker.completeFreeChallenge(30, 20) // plafond : 10
        settle()
        val xp = XpRepository.state.value.totalXp
        assertEquals(0, row(J5A)!!.freeMinutes)
        assertEquals(30 * MN, UsageTracker.applyFreeCredit(IG, 30 * MN))
        settle()
        assertEquals(xp, XpRepository.state.value.totalXp)
        assertEquals(30, row(J5A)!!.freeMinutes)
        kill()
        step(MN)
        launch()
        settle()
        assertEquals(xp, XpRepository.state.value.totalXp)
    }
}

/** Migration : sauvegarde d'avant la 5a (plafond 20, cumul déjà diminué) ; plafond gardé, nouveau gain = supplément, cumul intact. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DefiLibreMigrationTest : Defi5a() {
    @Test fun plafond_garde_et_cumul_intact() = runBlocking {
        start(J5A, 10)
        UsageTracker.forceBlock(LITE)
        settle()
        val old = UsageStore.load(ctx)!!
        UsageStore.save(ctx, old.copy(freeCreditMs = 20 * MN, used = old.used + (IG to 5 * MN)))
        kill()
        step(MN)
        launch()
        assertEquals(20 * MN, st().freeCreditMs)
        assertEquals(10 * MN, UsageTracker.completeFreeChallenge(30, 20))
        settle()
        assertEquals(5 * MN, st().usedMs(IG))
        assertEquals(25 * MN, limit(IG))
    }
}
