package com.pushblock.app.horloge

import com.pushblock.app.time.ClockState
import com.pushblock.app.time.FakeClockSource
import com.pushblock.app.usage.UsageTracker
import com.pushblock.app.xp.XpRepository
import com.pushblock.app.xp.XpSource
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
 * Phase 4a (PLAN_horloge_serie.md §16.1, §16.6) : XP sur l'horloge de confiance, UsageTracker réel sous Robolectric, jours fixes.
 * Vus rouges le 18/11 sur le code d'avant la 4a, dans une version qui posait `XpRepository.clock = heure du téléphone` (l'horloge de
 * l'XP d'alors) : défi refusé comme « futur ». Plus aucune horloge d'XP depuis la 4a.
 */

private val ZONE4A: ZoneId = ZoneId.of("Europe/Paris")
private fun at4a(day: Long, h: Int, m: Int = 0, s: Int = 0) =
    LocalDate.ofEpochDay(day).atTime(h, m, s).atZone(ZONE4A).toInstant().toEpochMilli()

/**
 * §14, « horloge reculée sous la veille » : veille sans pompes, aujourd'hui (d) à 100 pompes ; téléphone réglé sur la veille 22 h
 * (heure réseau juste), défi de 20 pompes → entrée sur d, au dégressif de d, créditée tout de suite ; tué, relancé : sans double crédit.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReculSousLaVeilleXpTest : Processus() {
    @Test fun defi_sur_le_jour_de_confiance_au_degressif_du_jour() = runBlocking {
        val d = LocalDate.of(2025, 6, 15).toEpochDay()
        install(FakeClockSource(wallMs = at4a(d, 10), elapsedMs = 50_000_000L, bootCount = 7, zone = ZONE4A, networkMs = at4a(d, 10)))
        UsageTracker.ensureLoaded(ctx)
        UsageTracker.completeFreeChallenge(100, 0)
        XpRepository.flush()
        assertEquals(d, ClockState.today.value)

        step(60_000)
        fake.wallMs = at4a(d - 1, 22) // téléphone réglé sur la veille 22 h (l'heure réseau reste juste)
        UsageTracker.completeFreeChallenge(20, 0)
        XpRepository.flush()
        val atMs = stats()[d]!!.challengeLog.last().atMs
        val entry = XpRepository.entriesOfDay(d).singleOrNull { it.key == "pushups:$atMs" }
        assertTrue("défi crédité tout de suite, sur d", entry != null)
        assertEquals("au dégressif de d (100 pompes déjà faites) : 20 pompes = 10 XP", 10, entry!!.amount)

        kill()
        step(5_000)
        UsageTracker.ensureLoaded(ctx)
        XpRepository.flush()
        assertEquals("aucun double crédit après relance", 1, (d - 1..d).sumOf { day -> XpRepository.entriesOfDay(day).count { it.key == "pushups:$atMs" } })
        assertTrue("jamais une entrée sur la veille", XpRepository.entriesOfDay(d - 1).isEmpty())
        assertEquals(10, XpRepository.entriesOfDay(d).single { it.key == "pushups:$atMs" }.amount)
    }
}

/**
 * P19 : après le minuit de confiance, téléphone reculé à la veille 23 h, puis fuseau vers l'ouest : les défis vont sur aujourd'hui ;
 * `day_goal` et `day_complete` de la veille ne sont jamais crédités.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P19ReculApresMinuitXpTest : Processus() {
    @Test fun defis_sur_aujourd_hui_bonus_de_la_veille_jamais_credites() = runBlocking {
        val d = LocalDate.of(2025, 6, 15).toEpochDay()
        install(FakeClockSource(wallMs = at4a(d, 23, 50), elapsedMs = 50_000_000L, bootCount = 7, zone = ZONE4A, networkMs = at4a(d, 23, 50)))
        UsageTracker.ensureLoaded(ctx)
        step(20 * 60_000L) // 00:10, minuit de confiance passé
        UsageTracker.refresh()
        assertEquals(d + 1, ClockState.today.value)

        fake.wallMs = at4a(d, 23) // téléphone reculé à la veille 23 h
        UsageTracker.completeFreeChallenge(60, 0)
        step(60_000)
        fake.zone = ZoneId.of("America/New_York") // puis fuseau vers l'ouest
        UsageTracker.completeFreeChallenge(30, 0)
        XpRepository.flush()
        assertEquals("jour de confiance inchangé", d + 1, ClockState.today.value)
        assertEquals("défis comptés sur aujourd'hui", 2, stats()[d + 1]?.freeChallenges)
        val keys = stats()[d + 1]!!.challengeLog.map { "pushups:${it.atMs}" }
        keys.forEach { k -> assertTrue("XP de $k sur aujourd'hui", XpRepository.entriesOfDay(d + 1).any { it.key == k }) }
        val veille = XpRepository.entriesOfDay(d)
        assertTrue("aucun day_goal sur la veille", veille.none { it.source == XpSource.DAY_GOAL })
        assertTrue("aucun day_complete sur la veille", veille.none { it.source == XpSource.DAY_COMPLETE })
    }
}
