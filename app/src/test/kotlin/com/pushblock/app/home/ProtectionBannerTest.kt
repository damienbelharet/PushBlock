package com.pushblock.app.home

import com.pushblock.app.permissions.PermissionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectionBannerTest {
    private val ok = PermissionStatus(camera = true, notifications = true, accessibility = true)

    @Test fun nothingWhenProtected() = assertNull(ProtectionBanner.of(ok))

    @Test fun accessibilityOffIsRedAndGreysOut() {
        val b = ProtectionBanner.of(ok.copy(accessibility = false))
        assertEquals(ProtectionBanner.ACCESSIBILITY_OFF, b)
        assertTrue(b!!.greysOut)
    }

    @Test fun accessibilityWinsOverNotifications() =
        assertEquals(ProtectionBanner.ACCESSIBILITY_OFF, ProtectionBanner.of(ok.copy(accessibility = false, notifications = false)))

    @Test fun notificationsOffIsAmberWithoutGreying() {
        val b = ProtectionBanner.of(ok.copy(notifications = false))
        assertEquals(ProtectionBanner.NOTIFICATIONS_OFF, b)
        assertFalse(b!!.greysOut)
    }
}
