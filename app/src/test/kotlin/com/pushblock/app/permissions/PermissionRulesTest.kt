package com.pushblock.app.permissions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionRulesTest {
    @Test fun done_needs_camera_notifications_and_accessibility() {
        assertTrue(PermissionStatus(camera = true, notifications = true, accessibility = true).canFinish)
        assertFalse(PermissionStatus(camera = false, notifications = true, accessibility = true).canFinish)
        assertFalse(PermissionStatus(camera = true, notifications = false, accessibility = true).canFinish)
        assertFalse(PermissionStatus(camera = true, notifications = true, accessibility = false).canFinish)
        assertFalse(PermissionStatus().canFinish)
    }

    @Test fun battery_exemption_is_optional() {
        assertTrue(PermissionStatus(camera = true, notifications = true, accessibility = true, batteryExempt = false).canFinish)
        assertFalse(PermissionStatus(batteryExempt = true).canFinish)
    }

    @Test fun missing_lists_required_items_only() {
        assertEquals(listOf("Notifications"), PermissionStatus(camera = true, accessibility = true).missing)
        assertTrue(PermissionStatus(true, true, true).missing.isEmpty())
    }
}
