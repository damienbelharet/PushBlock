package com.pushblock.app.permissions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingLogicTest {
    private val all = PermissionStatus(camera = true, notifications = true, accessibility = true)

    @Test fun first_launch_always_needs_onboarding() {
        assertTrue(OnboardingLogic.needsOnboarding(done = false, status = all))
    }

    @Test fun done_and_all_granted_goes_home() {
        assertFalse(OnboardingLogic.needsOnboarding(done = true, status = all))
    }

    @Test fun done_but_vital_permission_missing_goes_back_to_onboarding() {
        assertTrue(OnboardingLogic.needsOnboarding(true, all.copy(accessibility = false)))
        assertTrue(OnboardingLogic.needsOnboarding(true, all.copy(camera = false)))
        assertTrue(OnboardingLogic.needsOnboarding(true, all.copy(notifications = false)))
    }

    @Test fun battery_is_not_vital() {
        assertFalse(OnboardingLogic.needsOnboarding(true, all.copy(batteryExempt = false)))
    }

    @Test fun welcome_page_only_before_first_completion() {
        assertEquals(OnboardingStep.WELCOME, OnboardingLogic.steps(done = false).first())
        assertFalse(OnboardingStep.WELCOME in OnboardingLogic.steps(done = true))
    }

    @Test fun start_index_is_zero_on_first_launch() {
        assertEquals(0, OnboardingLogic.startIndex(false, PermissionStatus()))
    }

    @Test fun start_index_targets_first_missing_permission_after_completion() {
        val steps = OnboardingLogic.steps(true)
        val i = OnboardingLogic.startIndex(true, all.copy(camera = false))
        assertEquals(OnboardingStep.CAMERA, steps[i])
        val j = OnboardingLogic.startIndex(true, PermissionStatus())
        assertEquals(OnboardingStep.ACCESSIBILITY, steps[j])
    }

    @Test fun start_index_is_last_page_when_nothing_missing() {
        val steps = OnboardingLogic.steps(true)
        assertEquals(OnboardingStep.FINISH, steps[OnboardingLogic.startIndex(true, all)])
    }

    @Test fun pages_without_permission_count_as_granted() {
        assertTrue(OnboardingLogic.isGranted(OnboardingStep.WELCOME, PermissionStatus()))
        assertTrue(OnboardingLogic.isGranted(OnboardingStep.FINISH, PermissionStatus()))
        assertFalse(OnboardingLogic.isGranted(OnboardingStep.CAMERA, PermissionStatus()))
    }
}
