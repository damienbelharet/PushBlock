package com.pushblock.app.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonitorableAppsTest {
    private val forbidden = MonitorableApps.forbidden(
        "com.pushblock.app", listOf("com.google.android.apps.nexuslauncher", "com.google.android.dialer", null, "com.google.android.apps.messaging"),
    )

    @Test fun forbidden_contains_all_required() {
        for (p in listOf(
            "com.pushblock.app", "com.google.android.apps.nexuslauncher", "com.android.settings",
            "com.google.android.dialer", "com.google.android.apps.messaging", "com.android.systemui",
        )) assertTrue(p, p in forbidden)
        assertFalse("com.instagram.android" in forbidden)
    }

    @Test fun filter_removes_forbidden_only() {
        val kept = MonitorableApps.filter(setOf("com.instagram.android", "com.android.settings", "com.pushblock.app"), forbidden)
        assertEquals(setOf("com.instagram.android"), kept)
    }

    @Test fun stored_forbidden_apps_removed_silently_from_active_and_requested() {
        val base = SettingsState(
            active = AppSettings(apps = mapOf("com.instagram.android" to 15, "com.android.settings" to 15)),
            requested = AppSettings(apps = mapOf("com.instagram.android" to 15, "com.google.android.dialer" to 15)),
        )
        val clean = base.withoutPackages(forbidden)
        assertEquals(setOf("com.instagram.android"), clean.active.packages)
        assertEquals(setOf("com.instagram.android"), clean.requested.packages)
    }
}
