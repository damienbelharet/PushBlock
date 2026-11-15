package com.pushblock.app.usage

import com.pushblock.app.block.FreeChallenge
import com.pushblock.app.home.ChallengeAction
import com.pushblock.app.home.HomeLogic
import com.pushblock.app.settings.TimerSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** Défi libre dans UsageTimer : plafond du jour (vrai minuit, horloge modifiée), crédit sur une appli, blocage. */
class FreeCreditTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val min = 60_000L
    private fun at(d: Int, h: Int, m: Int) = LocalDateTime.of(2026, 10, d, h, m).atZone(zone).toInstant().toEpochMilli()

    private val ig = "com.instagram.android"
    private val tt = "com.zhiliaoapp.musically"
    private var elapsed = 5_000_000L
    private fun timer() = TimerHarness(zone, elapsedNow = { elapsed }).also {
        it.applySettings(TimerSettings(mapOf(ig to 15 * min, tt to 30 * min), 2), at(29, 9, 0))
    }

    /** Fait compter [ms] à l'appli [pkg] au premier plan à partir de 10:00. */
    private fun use(t: TimerHarness, pkg: String, ms: Long) {
        t.onSystemState(true, false, at(29, 10, 0))
        t.onForegroundChanged(pkg, at(29, 10, 0))
        elapsed += ms
        t.onTick(at(29, 10, 0) + ms)
        t.onForegroundChanged("com.android.launcher", at(29, 10, 0) + ms)
    }

    @Test fun earns_the_scale_then_is_capped_at_30_minutes() {
        val t = timer()
        val now = at(29, 11, 0)
        assertEquals(12 * min, t.earnFreeCredit(12 * min, now))
        assertEquals(12 * min, t.state().freeCreditMs)
        assertEquals(18 * min, t.earnFreeCredit(20 * min, now)) // 20 demandées, 18 restantes
        assertEquals(FreeChallenge.DAILY_CAP_MS, t.state().freeCreditMs)
        assertEquals(0L, t.earnFreeCredit(5 * min, now)) // plafond atteint : rien de plus
        assertEquals(FreeChallenge.DAILY_CAP_MS, t.state().freeCreditMs)
    }

    @Test fun cap_resets_at_real_midnight() {
        val t = timer()
        // Phase 3 : le temps réel passe aussi entre 9 h et 23 h 50 (sinon c'est une heure avancée à la main, plus un vrai minuit).
        elapsed += at(29, 23, 50) - at(29, 9, 0)
        t.earnFreeCredit(30 * min, at(29, 23, 50))
        elapsed += 20 * min
        t.refresh(at(30, 0, 10))
        assertEquals(0L, t.state().freeCreditMs)
        assertEquals(5 * min, t.earnFreeCredit(5 * min, at(30, 0, 11)))
    }

    @Test fun cap_is_not_reset_when_the_clock_is_changed() {
        val t = timer()
        t.earnFreeCredit(30 * min, at(29, 23, 50))
        elapsed += 1_000 // 1 s réelle, mais l'heure murale saute au lendemain
        t.refresh(at(30, 5, 0))
        assertEquals(FreeChallenge.DAILY_CAP_MS, t.state().freeCreditMs)
        assertEquals(0L, t.earnFreeCredit(5 * min, at(30, 5, 1)))
        // Remettre l'horloge en arrière ne rend rien non plus.
        t.refresh(at(29, 23, 55))
        assertEquals(FreeChallenge.DAILY_CAP_MS, t.state().freeCreditMs)
    }

    @Test fun credit_is_saved_and_restored() {
        val t = timer()
        t.earnFreeCredit(12 * min, at(29, 11, 0))
        val t2 = TimerHarness(zone, elapsedNow = { elapsed })
        t2.restore(t.snapshot(), at(29, 11, 5))
        assertEquals(12 * min, t2.state().freeCreditMs)
    }

    @Test fun credit_reduces_the_apps_total_but_never_below_zero() {
        val t = timer()
        use(t, ig, 8 * min)
        assertEquals(8 * min, t.state().usedMs(ig))
        assertEquals(5 * min, t.applyFreeCredit(ig, 5 * min, at(29, 10, 30)))
        assertEquals(3 * min, t.state().usedMs(ig))
        // 12 min de crédit pour 3 min de cumul : le cumul s'arrête à 0, seuls 3 min sont retirés.
        assertEquals(3 * min, t.applyFreeCredit(ig, 12 * min, at(29, 10, 30)))
        assertEquals(0L, t.state().usedMs(ig))
        assertEquals(0L, t.applyFreeCredit(ig, 12 * min, at(29, 10, 30)))
        assertEquals(0L, t.state().usedMs(ig))
    }

    @Test fun credit_only_touches_the_chosen_app() {
        val t = timer()
        use(t, ig, 8 * min)
        use(t, tt, 10 * min)
        t.applyFreeCredit(tt, 4 * min, at(29, 10, 30))
        assertEquals(8 * min, t.state().usedMs(ig))
        assertEquals(6 * min, t.state().usedMs(tt))
        assertEquals(0L, t.applyFreeCredit("com.inconnue", 4 * min, at(29, 10, 30)))
    }

    @Test fun credit_does_not_unblock_and_a_blocking_challenge_does_not_use_it() {
        val t = timer()
        t.forceBlock(ig, at(29, 10, 0))
        assertTrue(t.state().isBlocked(ig))
        // Pendant un blocage : pas de crédit de temps sur l'appli bloquée.
        assertEquals(0L, t.applyFreeCredit(ig, 5 * min, at(29, 10, 1)))
        assertTrue(t.state().isBlocked(ig))
        assertEquals(15 * min, t.state().usedMs(ig))
        // Le défi normal l'efface comme à l'écran de blocage, sans toucher au crédit du jour.
        t.completeChallenge(ig, at(29, 10, 2))
        assertEquals(0L, t.state().freeCreditMs)
        assertEquals(0L, t.state().usedMs(ig))
        assertEquals(1, t.state().challengesToday)
    }

    @Test fun home_button_is_a_normal_challenge_of_the_blocked_app() {
        assertEquals(ChallengeAction.Free, HomeLogic.challengeAction(emptySet(), null))
        assertEquals(ChallengeAction.Blocked(ig), HomeLogic.challengeAction(setOf(ig, tt), ig))
        assertEquals(ChallengeAction.Blocked(tt), HomeLogic.challengeAction(setOf(tt), null)) // sous joker : pas de cible d'écran
        assertEquals(ChallengeAction.Blocked(tt), HomeLogic.challengeAction(setOf(tt), ig)) // cible non bloquée : première bloquée
    }
}
