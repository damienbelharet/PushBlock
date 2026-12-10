package com.pushblock.app.horloge

import com.pushblock.app.time.AndroidClockSource
import com.pushblock.app.time.ClockReading
import com.pushblock.app.time.ClockSource
import com.pushblock.app.time.ClockState
import com.pushblock.app.time.FakeClockSource
import com.pushblock.app.usage.UsageTracker
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/*
 * Q31 (décision du 09/12, mode lourd) : coût des lectures d'horloge. (1) `BOOT_COUNT` lu une fois par processus (un redémarrage du téléphone tue le
 * processus : la valeur ne peut pas changer pendant sa vie) ; (2) un seul `read()` par tick du service (avant : `refreshSystemState()` puis `tick()`,
 * deux avancements). L'heure réseau n'est PAS mise en cache (écarté par Damien).
 */

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Q31BootCountTest {
    @Test fun boot_count_lu_une_seule_fois_par_processus() {
        var calls = 0
        val src = AndroidClockSource(org.robolectric.RuntimeEnvironment.getApplication()) { calls++; 7 }
        val reads = (1..3).map { src.read() }
        assertEquals("numéro de démarrage rendu à chaque lecture", listOf(7, 7, 7), reads.map { it.bootCount })
        assertEquals("BOOT_COUNT lu une seule fois", 1, calls)
    }

    @Test fun boot_count_illisible_reste_null_sans_relire() {
        var calls = 0
        val src = AndroidClockSource(org.robolectric.RuntimeEnvironment.getApplication()) { calls++; null }
        repeat(3) { assertEquals(null, src.read().bootCount) }
        assertEquals(1, calls)
    }
}

/** Source qui compte ses lectures complètes (`read()`), autour d'une source simulée. */
private class Compteur(val inner: FakeClockSource) : ClockSource {
    var reads = 0
    override fun read(): ClockReading { reads++; return inner.read() }
    override fun elapsedMs(): Long = inner.elapsedMs()
    override fun lastDeathElapsedMs(): Long? = inner.lastDeathElapsedMs()
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Q31TickTest : Processus() {
    private val zone: ZoneId = ZoneId.of("Europe/Paris")
    private val day = LocalDate.of(2026, 6, 15).toEpochDay()
    private val ig = "com.instagram.android"

    private fun counting(): Compteur {
        val wall = LocalDate.ofEpochDay(day).atTime(14, 0).atZone(zone).toInstant().toEpochMilli()
        val f = FakeClockSource(wallMs = wall, elapsedMs = 50_000_000L, bootCount = 7, zone = zone, networkMs = wall)
        install(f)
        val c = Compteur(f)
        ClockState.source = c
        return c
    }

    private suspend fun countingInstagram() {
        UsageTracker.ensureLoaded(ctx)
        UsageTracker.awaitWritesForTest()
        UsageTracker.setServiceConnected(true)
        UsageTracker.onSystemState(true, false)
        UsageTracker.onForegroundChanged(ig)
        assertTrue("précondition : Instagram compté", UsageTracker.state.value.counting)
    }

    @Test fun un_seul_read_par_tick_du_service() = runBlocking {
        val c = counting()
        countingInstagram()
        repeat(3) {
            step(1_000)
            val before = c.reads
            UsageTracker.serviceTick(interactive = true, locked = false)
            assertEquals("lectures d'horloge du tick ${it + 1}", 1, c.reads - before)
        }
        UsageTracker.awaitWritesForTest()
    }

    @Test fun le_tick_compte_toujours_le_temps_et_suit_l_etat_du_systeme() = runBlocking {
        counting()
        countingInstagram()
        val used0 = UsageTracker.state.value.usage.getValue(ig).usedMs
        repeat(5) { step(1_000); UsageTracker.serviceTick(interactive = true, locked = false) }
        assertEquals("5 s comptées", used0 + 5_000, UsageTracker.state.value.usage.getValue(ig).usedMs)
        // Écran éteint lu au tick : le comptage s'arrête dans le même avancement, la seconde écoulée est comptée une fois.
        step(1_000)
        UsageTracker.serviceTick(interactive = false, locked = true)
        assertEquals("comptage arrêté par l'état lu au tick", false, UsageTracker.state.value.counting)
        val usedOff = UsageTracker.state.value.usage.getValue(ig).usedMs
        assertEquals("la seconde de l'extinction est comptée une fois, ni perdue ni doublée", used0 + 6_000, usedOff)
        step(1_000)
        UsageTracker.serviceTick(interactive = false, locked = true)
        assertEquals("plus rien compté écran éteint", usedOff, UsageTracker.state.value.usage.getValue(ig).usedMs)
        UsageTracker.awaitWritesForTest()
    }

    @Test fun ecran_allume_verrouille_puis_reprise_sans_seconde_perdue_ni_doublee() = runBlocking {
        counting()
        countingInstagram()
        val used0 = used()
        repeat(2) { step(1_000); UsageTracker.serviceTick(interactive = true, locked = false) }
        step(1_000)
        UsageTracker.serviceTick(interactive = true, locked = true)
        assertEquals("comptage arrêté par le verrouillage", false, UsageTracker.state.value.counting)
        assertEquals("la seconde du verrouillage est comptée une fois", used0 + 3_000, used())
        step(1_000)
        UsageTracker.serviceTick(interactive = true, locked = true)
        // La seconde qui précède la reprise était verrouillée : elle ne compte pas.
        step(1_000)
        UsageTracker.serviceTick(interactive = true, locked = false)
        assertEquals("comptage repris", true, UsageTracker.state.value.counting)
        assertEquals("rien de compté sous le verrou", used0 + 3_000, used())
        repeat(2) { step(1_000); UsageTracker.serviceTick(interactive = true, locked = false) }
        assertEquals("secondes après la reprise", used0 + 5_000, used())
        UsageTracker.awaitWritesForTest()
    }

    @Test fun le_tick_corrige_le_premier_plan_par_la_fenetre_active() = runBlocking {
        counting()
        countingInstagram()
        val launcher = "com.android.launcher"
        var active: String? = ig
        val savedProvider = UsageTracker.activeWindowProvider
        UsageTracker.activeWindowProvider = { active }
        try {
            val used0 = used()
            // La fenêtre active n'est plus Instagram, sans événement : le tick corrige, la seconde écoulée reste à Instagram.
            active = launcher
            step(1_000)
            UsageTracker.serviceTick(interactive = true, locked = false)
            assertEquals("premier plan corrigé", launcher, UsageTracker.state.value.foregroundPackage)
            assertEquals("comptage arrêté", false, UsageTracker.state.value.counting)
            assertEquals(used0 + 1_000, used())
            step(1_000)
            UsageTracker.serviceTick(interactive = true, locked = false)
            assertEquals("rien hors d'Instagram", used0 + 1_000, used())
            // Retour sur Instagram, toujours sans événement.
            active = ig
            step(1_000)
            UsageTracker.serviceTick(interactive = true, locked = false)
            assertEquals(ig, UsageTracker.state.value.foregroundPackage)
            assertEquals("comptage repris", true, UsageTracker.state.value.counting)
            assertEquals("le temps d'avant la correction n'est pas à Instagram", used0 + 1_000, used())
            step(1_000)
            UsageTracker.serviceTick(interactive = true, locked = false)
            assertEquals(used0 + 2_000, used())
        } finally {
            UsageTracker.activeWindowProvider = savedProvider
        }
        UsageTracker.awaitWritesForTest()
    }

    private fun used() = UsageTracker.state.value.usage.getValue(ig).usedMs
}
