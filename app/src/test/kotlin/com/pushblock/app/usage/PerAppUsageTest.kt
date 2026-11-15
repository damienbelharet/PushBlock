package com.pushblock.app.usage

import com.pushblock.app.block.BlockConfig
import com.pushblock.app.block.BlockController
import com.pushblock.app.settings.TimerSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** Un compteur et un seuil par appli surveillée. */
class PerAppUsageTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val ig = "com.instagram.android"
    private val tt = "com.zhiliaoapp.musically"
    private val t0 = LocalDateTime.of(2026, 10, 29, 12, 0, 0).atZone(zone).toInstant().toEpochMilli()
    private fun sec(n: Long) = n * 1000
    private val blockedEvents = mutableListOf<String>()
    private val usage = mutableListOf<Triple<Long, String, Long>>()
    private var elapsed = 5_000_000L

    /** Instagram : 10 s, TikTok : 20 s. */
    private fun timer(): TimerHarness {
        val t = TimerHarness(
            zone, elapsedNow = { elapsed }, onBlockRequired = { blockedEvents += it },
            onUsage = { d, p, ms -> usage += Triple(d, p, ms) },
        )
        t.applySettings(TimerSettings(mapOf(ig to sec(10), tt to sec(20)), 2), t0)
        return t
    }

    private fun TimerHarness.at(offsetSec: Long) = t0 + sec(offsetSec).also { elapsed = 5_000_000L + sec(offsetSec) }

    /** Phase 3 : instant en elapsedRealtime (base de la grâce, §15.5) correspondant à [at]. */
    private fun el(offsetSec: Long) = 5_000_000L + sec(offsetSec)

    @Test fun two_apps_have_independent_cumuls_counted_only_in_foreground() {
        val t = timer()
        t.onForegroundChanged(ig, t.at(0))
        t.onForegroundChanged(tt, t.at(6)) // Instagram 6 s
        t.onTick(t.at(11)) // TikTok 5 s
        t.onForegroundChanged(ig, t.at(11))
        t.onTick(t.at(12)) // Instagram 7 s
        val s = t.state()
        assertEquals(sec(7), s.usedMs(ig))
        assertEquals(sec(5), s.usedMs(tt))
        assertEquals(sec(10), s.thresholdMs(ig))
        assertEquals(sec(20), s.thresholdMs(tt))
        // Une appli non surveillée ne compte pour personne.
        t.onForegroundChanged("com.android.chrome", t.at(13))
        t.onTick(t.at(60))
        assertEquals(sec(8), t.state().usedMs(ig))
        assertEquals(sec(5), t.state().usedMs(tt))
        // Statistiques détaillées par appli.
        assertEquals(sec(8), usage.filter { it.second == ig }.sumOf { it.third })
        assertEquals(sec(5), usage.filter { it.second == tt }.sumOf { it.third })
    }

    @Test fun only_the_app_over_its_threshold_is_blocked() {
        val t = timer()
        t.onForegroundChanged(ig, t.at(0))
        t.onTick(t.at(10))
        t.onForegroundChanged(tt, t.at(10))
        t.onTick(t.at(15)) // TikTok 5 s sur 20
        val s = t.state()
        assertEquals(setOf(ig), s.blocked)
        assertEquals(listOf(ig), blockedEvents)
        // Au premier plan : seule Instagram déclenche l'écran de blocage.
        assertFalse(BlockController.shouldLaunch(tt, s.blocked, s.graceEndElapsed(tt), el(15), false))
        assertTrue(BlockController.shouldLaunch(ig, s.blocked, s.graceEndElapsed(ig), el(15), false))
        assertEquals(ig, s.blockTarget(el(15)))
    }

    @Test fun challenge_resets_only_the_concerned_app() {
        val t = timer()
        t.onForegroundChanged(ig, t.at(0))
        t.onTick(t.at(10))
        t.onForegroundChanged(tt, t.at(10))
        t.onTick(t.at(30)) // TikTok 20 s : bloquée aussi
        assertEquals(setOf(ig, tt), t.state().blocked)
        val ttBefore = t.state().usedMs(tt)
        t.completeChallenge(ig, t.at(30)) // même instant : le cumul de TikTok n'a pas bougé
        val s = t.state()
        assertEquals(0L, s.usedMs(ig))
        assertFalse(s.isBlocked(ig))
        assertTrue(s.isBlocked(tt)) // TikTok reste bloquée, son cumul est conservé
        assertEquals(ttBefore, s.usedMs(tt))
        assertEquals(1, s.challengesToday)
    }

    @Test fun progressive_difficulty_counts_challenges_of_all_apps() {
        val t = timer()
        t.forceBlock(ig, t.at(0))
        t.forceBlock(tt, t.at(0))
        val config = BlockConfig(requiredPushUps = 10, progressive = true)
        assertEquals(10, config.requiredFor(t.state().challengesToday))
        t.completeChallenge(ig, t.at(1))
        assertEquals(15, config.requiredFor(t.state().challengesToday)) // le défi d'Instagram durcit celui de TikTok
        t.completeChallenge(tt, t.at(2))
        assertEquals(20, config.requiredFor(t.state().challengesToday))
        repeat(10) { t.completeChallenge(ig, t.at(3L + it)) }
        assertEquals(30, config.requiredFor(t.state().challengesToday)) // plafonné
    }

    @Test fun emergency_only_for_the_blocked_app_with_shared_quota_and_no_reset() {
        val t = timer()
        t.forceBlock(ig, t.at(0))
        t.onForegroundChanged(tt, t.at(1))
        // TikTok n'est pas bloquée : l'urgence est refusée et ne consomme rien.
        assertFalse(t.useEmergency(tt, t.at(2), sec(300)))
        assertEquals(2, t.state().emergencyLeft)
        assertTrue(t.useEmergency(ig, t.at(3), sec(300)))
        val s = t.state()
        assertEquals(1, s.emergencyLeft) // quota commun
        assertTrue(s.graceEndElapsed(ig) > el(3))
        assertEquals(0L, s.graceEndElapsed(tt)) // la grâce ne concerne pas TikTok
        assertEquals(sec(10), s.usedMs(ig)) // cumul non remis à zéro
        assertTrue(s.isBlocked(ig)) // le blocage reviendra
        assertNull(s.blockTarget(el(4))) // en urgence : plus d'appli à bloquer maintenant
        assertEquals(ig, s.blockTarget(s.graceEndElapsed(ig) + 1)) // la fin de l'urgence la rebloque
    }

    @Test fun real_midnight_resets_every_cumul() {
        val t = timer()
        val before = LocalDateTime.of(2026, 10, 29, 23, 59, 55).atZone(zone).toInstant().toEpochMilli()
        // Phase 3 : le temps réel passe aussi depuis t0 (sinon c'est une heure avancée à la main, plus un vrai minuit).
        elapsed += before - t0
        t.onForegroundChanged(ig, before)
        elapsed += sec(3)
        t.onForegroundChanged(tt, before + sec(3))
        elapsed += sec(30)
        t.onTick(before + sec(33)) // 00:00:28
        val s = t.state()
        assertEquals(0L, s.usedMs(ig))
        assertEquals(sec(28), s.usedMs(tt))
        assertEquals(0, s.challengesToday)
    }

    @Test fun snapshot_roundtrip_restores_every_app() {
        val t = timer()
        t.onForegroundChanged(ig, t.at(0))
        t.onTick(t.at(4))
        val restored = timer().also { it.restore(t.snapshot(), t.at(5)) }
        assertEquals(sec(4), restored.state().usedMs(ig))
        assertEquals(sec(20), restored.state().thresholdMs(tt))
        assertTrue(restored.state().blocked.isEmpty())
    }

    // --- Migration de l'ancien format (un cumul, un seuil) ---

    @Test fun legacy_state_gives_threshold_to_every_app_and_cumul_to_instagram() {
        val legacy = UsageSnapshot.fromLegacy(
            usedMs = sec(400), dayEpoch = 20_000L, thresholdMs = sec(600), packages = setOf(ig, "com.instagram.lite", tt),
            graceUntilMs = 123L, emergencyLeft = 1, challengesToday = 3,
        )
        assertEquals(mapOf(ig to sec(600), "com.instagram.lite" to sec(600), tt to sec(600)), legacy.thresholds)
        assertEquals(mapOf(ig to sec(400), "com.instagram.lite" to 0L, tt to 0L), legacy.used)
        assertEquals(setOf(ig, "com.instagram.lite", tt), legacy.graceUntil.keys)
        assertEquals(1, legacy.emergencyLeft)
        assertEquals(3, legacy.challengesToday)
    }

    @Test fun legacy_cumul_without_instagram_is_dropped_to_zero() {
        val legacy = UsageSnapshot.fromLegacy(sec(400), 20_000L, sec(600), setOf(tt), 0L)
        assertEquals(mapOf(tt to 0L), legacy.used)
        assertEquals(mapOf(tt to sec(600)), legacy.thresholds)
    }

    @Test fun legacy_over_threshold_stays_blocked_after_restore() {
        val day = t0.let { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toEpochDay() }
        val t = TimerHarness(zone, elapsedNow = { elapsed }, onBlockRequired = { blockedEvents += it })
        t.restore(UsageSnapshot.fromLegacy(sec(900), day, sec(600), setOf(ig, tt), 0L), t0)
        assertTrue(t.state().isBlocked(ig))
        assertFalse(t.state().isBlocked(tt))
        assertTrue(blockedEvents.isEmpty()) // restitué sans ré-émettre
    }
}
