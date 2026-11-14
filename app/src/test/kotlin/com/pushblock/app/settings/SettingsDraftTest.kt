package com.pushblock.app.settings

import com.pushblock.app.pushup.ViewMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Réglages en brouillon : rien ne change avant confirmation, récapitulatif immédiat / demain, annulation. */
class SettingsDraftTest {
    private val ig = "com.instagram.android"
    private val lite = "com.instagram.lite"
    private val tiktok = "com.zhiliaoapp.musically"

    private var state = SettingsState(AppSettings())
    private val draft = SettingsDraft { state.requested }

    @Test fun editing_the_draft_changes_nothing_until_confirmed() {
        val before = state
        draft.edit { it.copy(pushUps = 25, apps = it.apps + (tiktok to 15) + (ig to 5)) }
        draft.edit { it.copy(emergencyPerDay = 0, beep = true) }
        assertNotEquals(before.requested, draft.current)
        assertEquals(before, state) // actifs ET demandés intacts
        assertTrue(draft.isDirty(state))

        // « Confirmer » : seulement alors le brouillon devient la demande.
        state = state.request(draft.current)
        draft.reset()
        assertEquals(25, state.active.pushUps)
        assertEquals(5, state.active.apps.getValue(ig))
        assertTrue(tiktok in state.active.apps)
        assertFalse(draft.isDirty(state))
    }

    @Test fun nothing_to_validate_without_difference() {
        assertFalse(draft.isDirty(state))
        draft.edit { it.copy(pushUps = 30) }
        assertTrue(draft.isDirty(state))
        draft.edit { it.copy(pushUps = state.requested.pushUps) } // retour à la valeur d'origine
        assertFalse(draft.isDirty(state))
    }

    @Test fun summary_separates_immediate_from_tomorrow() {
        val changes = state.changes(
            state.requested.copy(
                apps = mapOf(ig to 10, lite to 30, tiktok to 20), // Instagram baissé, Lite monté, TikTok ajoutée
                pushUps = 5, // assouplissement
                emergencyPerDay = 1, // durcissement
                defaultMode = ViewMode.PROFILE, // neutre
            ),
        )
        fun find(label: String) = changes.single { it.label == label }
        assertTrue(find("Seuil Instagram").immediate && find("Seuil Instagram").from == "15 min" && find("Seuil Instagram").to == "10 min")
        assertFalse(find("Seuil Instagram Lite").immediate)
        assertTrue(find("Appli ajoutée").immediate)
        assertFalse(find("Pompes par défi").immediate)
        assertTrue(find("Jokers par jour").immediate)
        assertTrue(find("Mode caméra par défaut").immediate)
        assertEquals(6, changes.size)

        // Le récapitulatif annonce exactement ce que request() fera.
        val applied = state.request(state.requested.copy(apps = mapOf(ig to 10, lite to 30, tiktok to 20), pushUps = 5, emergencyPerDay = 1))
        assertEquals(10, applied.active.apps.getValue(ig))
        assertEquals(15, applied.active.apps.getValue(lite))
        assertEquals(10, applied.active.pushUps)
        assertEquals(1, applied.active.emergencyPerDay)
    }

    @Test fun removing_an_app_is_listed_for_tomorrow() {
        val c = state.changes(state.requested.copy(apps = state.requested.apps - lite)).single()
        assertEquals("Appli retirée", c.label)
        assertFalse(c.immediate)
    }

    @Test fun cancel_resets_the_draft_to_the_current_state() {
        draft.edit { it.copy(pushUps = 40, apps = emptyMap()) }
        draft.reset()
        assertEquals(state.requested, draft.current)
        assertFalse(draft.isDirty(state))
    }

    @Test fun pending_loosening_stays_visible_and_cancelling_it_is_immediate() {
        state = state.request(state.requested.copy(apps = mapOf(ig to 30, lite to 15), pushUps = 20 - 15))
        assertEquals("15 min → 30 min demain", state.pendingFor("Seuil Instagram")!!.text())
        assertEquals(30, state.pendingThresholdFor(ig))

        // Le brouillon part de l'état demandé (30) ; remettre 15 annule l'attente, et c'est immédiat.
        assertEquals(30, draft.current.apps.getValue(ig))
        draft.edit { it.copy(apps = it.apps + (ig to 15)) }
        val c = state.changes(draft.current).single { it.label == "Seuil Instagram" }
        assertEquals("30 min", c.from)
        assertEquals("15 min", c.to)
        assertTrue(c.immediate)
        state = state.request(draft.current)
        assertEquals(null, state.pendingThresholdFor(ig))
        assertEquals(15, state.active.apps.getValue(ig))
    }

    @Test fun cancel_pending_button_restores_active_values_only_for_pending_items() {
        state = state.request(state.requested.copy(apps = mapOf(ig to 30), pushUps = 5)) // Lite retirée, Instagram 30, pompes 5 : tout en attente
        draft.edit { it.copy(beep = true) } // modification sans rapport, non validée
        val cancelled = state.cancelPendingIn(draft.current)
        assertEquals(mapOf(ig to 15, lite to 15), cancelled.apps)
        assertEquals(10, cancelled.pushUps)
        assertTrue(cancelled.beep) // le reste du brouillon est conservé
        state = state.request(cancelled)
        assertTrue(state.pending().isEmpty())
    }

    @Test fun loosened_threshold_in_the_draft_after_a_pending_one_is_still_tomorrow() {
        state = state.request(state.requested.copy(apps = mapOf(ig to 10, lite to 15))) // actif 10
        val c = state.changes(state.requested.copy(apps = mapOf(ig to 12, lite to 15))).single()
        assertEquals("10 min", c.from)
        assertFalse(c.immediate) // 12 > 10 actif : demain
    }
}
