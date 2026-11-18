package com.pushblock.app.horloge

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.time.ClockState
import com.pushblock.app.time.FakeClockSource
import com.pushblock.app.time.TrustedAnchor
import com.pushblock.app.usage.UsageStore
import com.pushblock.app.usage.UsageTracker
import com.pushblock.app.xp.InMemoryXpLedger
import com.pushblock.app.xp.XpEntry
import com.pushblock.app.xp.XpLedgerStore
import com.pushblock.app.xp.XpRepository
import com.pushblock.app.xp.XpSource
import com.pushblock.app.xp.journeyDataStore
import java.time.LocalDate
import java.time.ZoneId
import java.util.Collections
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
 * Phase 4a (PLAN_horloge_serie.md §16.2, §16.6) : fin du jour provisoire d'une installation neuve côté XP. UsageTracker réel sous
 * Robolectric, horloges simulées, installation hors ligne (pas d'heure réseau : jour provisoire), confirmation par l'heure réseau.
 * Journal d'XP piloté ([JournalPilote]) : écritures perdues, décalage en échec ou retenu, ordre des écritures. Une méthode par classe.
 */

private val Z: ZoneId = ZoneId.of("Europe/Paris")
private const val DAY_MS = 86_400_000L
private fun atZ(day: Long, h: Int, m: Int = 0) = LocalDate.ofEpochDay(day).atTime(h, m).atZone(Z).toInstant().toEpochMilli()
private val START_DAY = longPreferencesKey("xp_start_day")
private val START_PROVISIONAL = booleanPreferencesKey("xp_start_provisional")

/** Journal d'XP en mémoire, piloté par le test ; gardé entre deux « processus ». */
class JournalPilote : XpLedgerStore {
    private val inner = InMemoryXpLedger()
    val events: MutableList<String> = Collections.synchronizedList(mutableListOf())
    @Volatile var dropCredit = false
    @Volatile var shiftFailures = 0
    @Volatile var shiftCalls = 0
    @Volatile var gate: CompletableDeferred<Unit>? = null
    /** Ancre lue sur le disque au moment du décalage (ordre stats → XP → ancre). */
    @Volatile var onShift: (suspend () -> Unit)? = null

    override suspend fun load(): List<XpEntry> = inner.load()
    override suspend fun credit(entries: List<XpEntry>): List<XpEntry> {
        events += "credit:" + entries.joinToString(",") { it.key }
        return if (dropCredit) emptyList() else inner.credit(entries)
    }
    override suspend fun clear() = inner.clear()
    override suspend fun shiftDays(delta: Long, marker: XpEntry) {
        shiftCalls++
        gate?.await()
        onShift?.invoke()
        if (shiftFailures > 0) {
            shiftFailures--
            throw java.io.IOException("Room en échec (simulé)")
        }
        events += "shift"
        inner.shiftDays(delta, marker)
    }
}

/** Base : installation neuve hors ligne sur le jour provisoire [p] (heure du téléphone fausse), journal piloté. */
abstract class Provisoire : Processus() {
    protected val ledger = JournalPilote()

    protected suspend fun installOffline(p: Long, h: Int = 12) {
        XpRepository.ledgerForTest = ledger
        install(FakeClockSource(wallMs = atZ(p, h), elapsedMs = 50_000_000L, bootCount = 7, zone = Z, networkMs = null))
        UsageTracker.ensureLoaded(ctx)
        assertTrue("jour provisoire", ClockState.status.value?.provisional == true)
    }

    /** Confirmation par l'heure réseau ([networkMs]) au prochain avancement ; écritures attendues. */
    protected suspend fun confirm(networkMs: Long) {
        fake.networkMs = networkMs
        UsageTracker.refresh()
        settle()
    }

    protected suspend fun settle() {
        UsageTracker.awaitWritesForTest()
        XpRepository.flush()
    }

    protected suspend fun rows() = ledger.load()
    protected suspend fun journey() = ctx.journeyDataStore.data.first()
    protected fun total() = XpRepository.state.value.totalXp
}

/**
 * Provisoire de 3 jours (P0, P1, P2), puis `CORRECTION` vers R (en avant, sans redémarrage) : `confirmed_from = R`, entrées décalées
 * (t0 = R − 2, t1 = R − 1), marqueur, départ figé ; aucun bonus de jour sur t0 / t1 ; total identique ; relance sans second décalage.
 * La série (« 1 à la fin de R ») relève de la 4b (verdict d'un jour).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CorrectionTroisJoursTest : Provisoire() {
    @Test fun provisoire_de_trois_jours_puis_correction() = runBlocking {
        val p0 = LocalDate.of(2025, 6, 10).toEpochDay()
        val r = p0 + 2 + 10
        installOffline(p0)
        UsageTracker.completeFreeChallenge(10, 0)
        step(DAY_MS); UsageTracker.refresh()
        UsageTracker.completeFreeChallenge(12, 0)
        step(DAY_MS); UsageTracker.refresh()
        UsageTracker.completeFreeChallenge(14, 0)
        settle()
        assertEquals(p0 + 2, ClockState.today.value)
        val before = total()
        val keys = (0..2).map { i -> stats()[p0 + i]!!.challengeLog.single().atMs }.map { "pushups:$it" }

        confirm(atZ(r, 12))
        assertEquals(r, ClockState.today.value)
        val meta = StatsRepository.meta()
        assertEquals("confirmed_from = jour du premier moment confirmé", r, meta.confirmedFrom)
        assertEquals("${p0 + 2}>$r", meta.correctionDone)
        val byKey = rows().associateBy { it.key }
        assertEquals("P0 → t0 = R − 2", r - 2, byKey.getValue(keys[0]).day)
        assertEquals("P1 → t1 = R − 1", r - 1, byKey.getValue(keys[1]).day)
        assertEquals("P2 → R", r, byKey.getValue(keys[2]).day)
        assertNotNull("marqueur", byKey["correction:${p0 + 2}>$r"])
        assertEquals("total identique", before, total())
        assertEquals("départ figé sur R", r, journey()[START_DAY])
        assertNull(journey()[START_PROVISIONAL])
        assertEquals("stats décalées de même", setOf(r - 2, r - 1, r), stats().filterValues { it.freeChallenges > 0 }.keys)

        step(DAY_MS); UsageTracker.refresh(); settle() // R clos
        val bonus = setOf(XpSource.DAY_VALID, XpSource.DAY_COMPLETE, XpSource.DAY_GOAL)
        assertTrue("aucun bonus de jour sur t0 / t1", rows().none { it.source in bonus && it.day in (r - 2)..(r - 1) })

        val snapshot = rows().map { it.key to it.day }.toSet()
        kill()
        step(5_000)
        UsageTracker.ensureLoaded(ctx)
        settle()
        assertEquals("relance : aucun second décalage", snapshot, rows().filter { it.key in snapshot.map { s -> s.first } }.map { it.key to it.day }.toSet())
        assertEquals(1, ledger.events.count { it == "shift" })
    }
}

/** Correction de 0 jour (même jour, 10 min d'écart) : aucun décalage ni marqueur ; `confirmed_from` posé ; départ figé. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CorrectionZeroJourTest : Provisoire() {
    @Test fun correction_de_zero_jour() = runBlocking {
        val j = LocalDate.of(2025, 6, 15).toEpochDay()
        installOffline(j, h = 10)
        UsageTracker.completeFreeChallenge(10, 0)
        settle()
        assertEquals(true, journey()[START_PROVISIONAL])
        confirm(atZ(j, 10, 10))
        assertEquals(j, ClockState.today.value)
        assertEquals(j, StatsRepository.meta().confirmedFrom)
        assertNull("pas de correction_done", StatsRepository.meta().correctionDone)
        assertTrue("aucun marqueur", rows().none { it.source == XpSource.CORRECTION })
        assertEquals(0, ledger.shiftCalls)
        assertTrue("entrées sur leur jour", rows().filter { XpSource.isReps(it.source) }.all { it.day == j })
        assertEquals(j, journey()[START_DAY])
        assertNull("fin du provisoire écrite", journey()[START_PROVISIONAL])
    }
}

/** `REBOOT` en avant sur un jour provisoire : `confirmed_from` posé, pas de `correction_done`, entrées laissées sur leur jour. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CorrectionRebootTest : Provisoire() {
    @Test fun reboot_en_avant_sur_un_jour_provisoire() = runBlocking {
        val p = LocalDate.of(2025, 6, 15).toEpochDay()
        installOffline(p)
        UsageTracker.completeFreeChallenge(10, 0)
        settle()
        val key = "pushups:${stats()[p]!!.challengeLog.single().atMs}"
        kill()
        fake.bootCount = 8
        fake.elapsedMs = 60_000L
        fake.wallMs = atZ(p + 2, 9)
        fake.networkMs = atZ(p + 2, 9)
        UsageTracker.ensureLoaded(ctx)
        settle()
        assertEquals(p + 2, ClockState.today.value)
        assertEquals(p + 2, StatsRepository.meta().confirmedFrom)
        assertNull(StatsRepository.meta().correctionDone)
        assertEquals("entrée restée sur son jour", p, rows().single { it.key == key }.day)
        assertTrue(rows().none { it.source == XpSource.CORRECTION })
        assertEquals(p + 2, journey()[START_DAY])
        assertNull(journey()[START_PROVISIONAL])
        step(DAY_MS); UsageTracker.refresh(); settle()
        assertTrue("bonus du jour provisoire refusé", rows().none { it.day == p && it.source == XpSource.DAY_VALID })
    }
}

/** Tué entre le décalage dans Room et l'écriture de `journey` : départ effectif juste (calcul pur), `journey` refait, un seul décalage. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CorrectionTueAvantJourneyTest : Provisoire() {
    @Test fun tue_entre_room_et_journey() = runBlocking {
        val p = LocalDate.of(2025, 6, 15).toEpochDay()
        val r = p - 3
        installOffline(p)
        UsageTracker.completeFreeChallenge(10, 0)
        settle()
        confirm(atZ(r, 12))
        val shiftedRows = rows().map { it.key to it.day }.toSet()
        // Disque tel qu'après un arrêt entre Room (décalé + marqueur) et journey (jamais écrit) :
        ctx.journeyDataStore.edit { it[START_DAY] = p; it[START_PROVISIONAL] = true }
        kill()
        step(5_000)
        UsageTracker.ensureLoaded(ctx)
        settle()
        assertEquals("journey refait : départ = confirmed_from", r, journey()[START_DAY])
        assertNull(journey()[START_PROVISIONAL])
        assertEquals("aucun second décalage", shiftedRows, rows().filter { it.key in shiftedRows.map { s -> s.first } }.map { it.key to it.day }.toSet())
        step(DAY_MS); UsageTracker.refresh(); settle()
        assertTrue("aucun bonus avant R", rows().none { it.source == XpSource.DAY_VALID && it.day < r })
    }
}

/**
 * `day_goal` gagné sur le jour provisoire J+1, `CORRECTION` qui le ramène sur J, puis le vrai J+1 arrive avec l'objectif atteint :
 * bonus crédité une fois sur J+1 (clé neuve), J garde un seul `day_goal`, aucun conflit de clé.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CorrectionDayGoalTest : Provisoire() {
    @Test fun day_goal_sans_collision_de_cle() = runBlocking {
        val j = LocalDate.of(2025, 6, 15).toEpochDay()
        installOffline(j + 1)
        UsageTracker.completeFreeChallenge(50, 0) // objectif de 50 atteint sur le jour provisoire J+1
        settle()
        assertEquals(1, rows().count { it.source == XpSource.DAY_GOAL && it.day == j + 1 })
        confirm(atZ(j, 12)) // CORRECTION J+1 → J
        assertEquals(j, ClockState.today.value)
        assertEquals("day_goal ramené sur J", 1, rows().count { it.source == XpSource.DAY_GOAL && it.day == j })
        val t = fake.wallMs
        fake.wallMs = atZ(j + 1, 0, 10); fake.networkMs = fake.wallMs; fake.elapsedMs += fake.wallMs - t
        UsageTracker.refresh()
        assertEquals(j + 1, ClockState.today.value)
        UsageTracker.completeFreeChallenge(50, 0)
        settle()
        val goals = rows().filter { it.source == XpSource.DAY_GOAL }
        assertEquals("un day_goal sur J", 1, goals.count { it.day == j })
        assertEquals("un day_goal sur le vrai J+1", 1, goals.count { it.day == j + 1 })
        assertEquals("clés distinctes", 2, goals.map { it.key }.toSet().size)
        assertTrue("nouvelle clé day_goal:<jour>@<instant>", goals.single { it.day == j + 1 }.key.contains('@'))
        assertEquals("total = somme du journal", rows().sumOf { it.amount }, total())
    }
}

/** Dégressif poursuivi au bon palier après une `CORRECTION` : 60 pompes pendant le jour provisoire, puis 20 sur R → 20 XP (pas 40). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CorrectionDegressifTest : Provisoire() {
    @Test fun degressif_apres_correction() = runBlocking {
        val p = LocalDate.of(2025, 6, 15).toEpochDay()
        val r = p - 2
        installOffline(p)
        UsageTracker.completeFreeChallenge(60, 0)
        settle()
        confirm(atZ(r, 12))
        step(60_000)
        UsageTracker.completeFreeChallenge(20, 0)
        settle()
        val reps = rows().filter { XpSource.isReps(it.source) }.sortedBy { it.atMs }
        assertEquals(listOf(r, r), reps.map { it.day })
        assertEquals("60 pompes (110 XP), puis 20 au palier suivant (20 XP)", listOf(110, 20), reps.map { it.amount })
    }
}

/**
 * Tué juste après une `CORRECTION` : stats écrites, Room non décalé (échec), ancre confirmée écrite ; un défi des stats absent du
 * journal. Relancé : la `CORRECTION` ne revient pas, `correction_done` sans marqueur → l'étape 0 décale (avant le rattrapage), puis le
 * défi est rattrapé sur R au dégressif qui voit les pompes décalées (20 XP, pas 40), sans double crédit ; plancher calculé après.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CorrectionRepriseChargementTest : Provisoire() {
    @Test fun tue_apres_les_stats_et_avant_room_puis_relance() = runBlocking {
        val p = LocalDate.of(2025, 6, 15).toEpochDay()
        val r = p - 3
        installOffline(p)
        UsageTracker.completeFreeChallenge(60, 0)
        settle()
        ledger.dropCredit = true // XP du défi suivant jamais écrite (tué avant)
        step(60_000)
        UsageTracker.completeFreeChallenge(20, 0)
        settle()
        val key = "pushups:${stats()[p]!!.challengeLog.last().atMs}"
        val published = total()
        ledger.shiftFailures = Int.MAX_VALUE // décalage Room jamais fait avant l'arrêt
        confirm(atZ(r, 12))
        assertEquals("${p}>$r", StatsRepository.meta().correctionDone)
        assertEquals("ancre confirmée écrite", false, TrustedAnchor.decode(UsageStore.load(ctx)!!.anchor)!!.provisional)
        assertTrue("Room pas décalé", rows().none { it.source == XpSource.CORRECTION })
        kill()

        ledger.dropCredit = false
        ledger.shiftFailures = 0
        step(5_000)
        UsageTracker.ensureLoaded(ctx)
        settle()
        val reps = rows().filter { XpSource.isReps(it.source) }.sortedBy { it.atMs }
        assertEquals("décalage fait avant le rattrapage", listOf(r, r), reps.map { it.day })
        assertEquals("défi rattrapé une fois, au dégressif de R", listOf(110, 20), reps.map { it.amount })
        assertEquals(1, rows().count { it.key == key })
        assertTrue("aucune réparation (plancher calculé après)", rows().none { it.source == XpSource.REPAIR })
        assertTrue("XP jamais sous la publiée", total() >= published)
        assertEquals(r, journey()[START_DAY])
    }
}

/**
 * Verrous (§16.2) : décalage retenu par une porte pendant que 200 avancements, des évaluations, des défis et `flush` tournent en
 * parallèle ; porte ouverte → tout finit (aucune attente circulaire) ; l'ancre est encore provisoire au moment du décalage (ordre
 * stats → XP → ancre) ; aucune entrée écrite avant le marqueur.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VerrousCorrectionTest : Provisoire() {
    @Test fun aucune_attente_circulaire() = runBlocking {
        val p = LocalDate.of(2025, 6, 15).toEpochDay()
        installOffline(p)
        UsageTracker.completeFreeChallenge(10, 0)
        settle()
        val gate = CompletableDeferred<Unit>()
        ledger.gate = gate
        var anchorAtShift: Boolean? = null
        ledger.onShift = { anchorAtShift = TrustedAnchor.decode(UsageStore.load(ctx)?.anchor)?.provisional }
        ledger.events.clear()
        fake.networkMs = atZ(p - 1, 12)
        UsageTracker.refresh() // CORRECTION : la sauvegarde lancée reste retenue dans writeCorrection (porte fermée)
        withTimeout(10_000) {
            val jobs = (0 until 4).map { k ->
                async(Dispatchers.Default) {
                    repeat(50) { UsageTracker.refresh(); if (it % 10 == k) UsageTracker.evaluateXp() }
                }
            } + (0 until 3).map { async(Dispatchers.Default) { UsageTracker.completeFreeChallenge(5, 0) } } +
                listOf(async(Dispatchers.Default) { XpRepository.flush() })
            delay(300)
            assertFalse("rien d'écrit avant le décalage", ledger.events.any { it.startsWith("credit:") })
            gate.complete(Unit)
            jobs.awaitAll()
            UsageTracker.awaitWritesForTest()
            XpRepository.flush()
        }
        assertEquals("ancre encore provisoire au moment du décalage", true, anchorAtShift)
        assertEquals("ancre confirmée ensuite", false, TrustedAnchor.decode(UsageStore.load(ctx)!!.anchor)!!.provisional)
        val shift = ledger.events.indexOf("shift")
        assertTrue("décalage fait", shift >= 0)
        assertTrue("aucune entrée écrite avant le marqueur", ledger.events.withIndex().none { (i, e) -> e.startsWith("credit:") && i < shift })
        assertEquals("3 défis après la correction, sur p − 1", 3, rows().count { it.source == XpSource.PUSHUPS_FREE && it.day == p - 1 && it.reps == 5 })
    }
}

/**
 * Room en échec pendant la fin du jour provisoire : une tentative par sauvegarde (ancre écrite quand même), rien de publié tant que
 * Room échoue, `flush` rend la main ; relance (délai injecté) → publication ; entrées décidées pendant l'échec jamais décalées.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CorrectionEchecRoomTest : Provisoire() {
    @Test fun echec_de_room_puis_reprise() = runBlocking {
        val p = LocalDate.of(2025, 6, 15).toEpochDay()
        val r = p - 1
        XpRepository.retryBaseMs = 20L
        installOffline(p)
        UsageTracker.completeFreeChallenge(10, 0)
        settle()
        val before = total()
        ledger.shiftFailures = Int.MAX_VALUE
        confirm(atZ(r, 12))
        assertEquals("sauvegarde non bloquée : ancre confirmée écrite", false, TrustedAnchor.decode(UsageStore.load(ctx)!!.anchor)!!.provisional)
        step(60_000)
        UsageTracker.completeFreeChallenge(10, 0) // décidé pendant l'échec
        withTimeout(5_000) { XpRepository.flush() } // rend la main
        assertEquals("rien de publié pendant l'échec", before, total())
        assertTrue("rien d'écrit pendant l'échec", rows().count { XpSource.isReps(it.source) } == 1)
        assertTrue("relancé", ledger.shiftCalls >= 2)

        ledger.shiftFailures = 0
        withTimeout(10_000) { while (total() == before) delay(10) }
        settle()
        val reps = rows().filter { XpSource.isReps(it.source) }.sortedBy { it.atMs }
        assertEquals("entrée d'avant décalée, entrée de l'échec jamais décalée", listOf(r, r), reps.map { it.day })
        assertNotNull(rows().singleOrNull { it.source == XpSource.CORRECTION })
        assertEquals("total = somme du journal", rows().sumOf { it.amount }, total())
        assertTrue(total() > before)
    }
}

/** Variante : processus tué pendant l'échec, relancé (Room revenu) → décalage fait à l'étape 0 du chargement. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CorrectionEchecRoomTueTest : Provisoire() {
    @Test fun tue_pendant_l_echec_puis_relance() = runBlocking {
        val p = LocalDate.of(2025, 6, 15).toEpochDay()
        val r = p - 1
        installOffline(p)
        UsageTracker.completeFreeChallenge(10, 0)
        settle()
        val before = total()
        ledger.shiftFailures = Int.MAX_VALUE
        confirm(atZ(r, 12))
        kill()
        ledger.shiftFailures = 0
        step(5_000)
        UsageTracker.ensureLoaded(ctx)
        settle()
        assertEquals(r, rows().single { XpSource.isReps(it.source) }.day)
        assertNotNull(rows().singleOrNull { it.source == XpSource.CORRECTION })
        assertEquals(r, journey()[START_DAY])
        assertTrue(total() >= before)
    }
}
