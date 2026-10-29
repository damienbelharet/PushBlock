package com.pushblock.app.block

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockControllerTest {
    private val ig = "com.instagram.android"
    private val now = 1_000_000L

    private fun launch(
        pkg: String? = ig, blockRequired: Boolean = true, graceUntil: Long = 0L,
        shown: Boolean = false, lastLaunch: Long = 0L, at: Long = now,
        blocked: Set<String> = if (blockRequired) setOf(ig) else emptySet(),
    ) = BlockController.shouldLaunch(pkg, blocked, graceUntil, at, shown, lastLaunch)

    @Test fun instagram_and_block_required_launches() = assertTrue(launch())

    @Test fun other_app_does_nothing() {
        assertFalse(launch(pkg = "com.android.launcher"))
        assertFalse(launch(pkg = "com.pushblock.app"))
        assertFalse(launch(pkg = null))
    }

    @Test fun only_the_blocked_app_triggers_the_block() {
        // TikTok bloquée, Instagram non : ouvrir Instagram ne bloque pas, ouvrir TikTok oui.
        val tiktok = "com.zhiliaoapp.musically"
        assertFalse(launch(pkg = ig, blocked = setOf(tiktok)))
        assertTrue(launch(pkg = tiktok, blocked = setOf(tiktok)))
    }

    @Test fun no_block_required_does_nothing() = assertFalse(launch(blockRequired = false))

    @Test fun during_grace_does_nothing() {
        assertFalse(launch(graceUntil = now + 1))
        assertTrue(launch(graceUntil = now))
    }

    @Test fun challenge_already_shown_does_not_relaunch() = assertFalse(launch(shown = true))

    @Test fun recent_launch_is_debounced_then_allowed_again() {
        assertFalse(launch(lastLaunch = now - 1_000))
        assertTrue(launch(lastLaunch = now - BlockController.RELAUNCH_DEBOUNCE_MS))
    }

    @Test fun return_to_instagram_after_home_relaunches() {
        // Écran fermé par Accueil (shown = false), dernier lancement ancien : le blocage réapparaît tout de suite.
        assertTrue(launch(shown = false, lastLaunch = now - 60_000))
    }

    @Test fun launch_succeeds_only_when_own_window_is_active() {
        assertTrue(BlockController.launchSucceeded("com.pushblock.app", "com.pushblock.app"))
        assertFalse(BlockController.launchSucceeded(ig, "com.pushblock.app"))
        assertFalse(BlockController.launchSucceeded(null, "com.pushblock.app"))
    }
}
