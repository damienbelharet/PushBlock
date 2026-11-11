package com.pushblock.app.mouvement

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.pushblock.app.home.GoalKind
import com.pushblock.app.home.WeeklyGoal
import com.pushblock.app.progress.ObjectiveDay
import com.pushblock.app.progress.ObjectiveDayState
import com.pushblock.app.progress.WeekObjective
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.rememberDetailAppearance
import com.pushblock.app.ui.screen.GoalCard
import com.pushblock.app.ui.theme.PushBlockTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * G8, détail d'un objectif (docs/PLAN_mouvement.md §24) : la carte est animée par un `Reveal` SANS mémoire ; tout part de 0 à CHAQUE ouverture (y compris au retour d'un détail de
 * jour : c'est une nouvelle ouverture de l'objectif), et « Supprimer les animations » = état final dès la première image.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class GoalDetailMotionTest {
    @get:Rule val rule = createComposeRule()

    private val mon = 20_000L
    private val goal: WeeklyGoal get() {
        val states = listOf(ObjectiveDayState.VALID, ObjectiveDayState.VALID, ObjectiveDayState.VALID, ObjectiveDayState.TODAY) + List(3) { ObjectiveDayState.FUTURE }
        return WeeklyGoal(GoalKind.DAYS_UNDER_LIMITS, 3, 7, WeekObjective(mon, mon + 3, states.mapIndexed { i, s -> ObjectiveDay(mon + i, s) }, false))
    }

    private fun step(ms: Long) { Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(ms) }
    private fun subtitle() = rule.onNodeWithTag("goal_subtitle", useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
    private fun announced() = rule.onNodeWithTag("goal_subtitle", useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString("")

    private var open by mutableStateOf(true)
    private var settled by mutableStateOf(false)
    private fun start(motion: Boolean = true) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides motion) {
                // Même câblage que GoalDetailScreen : une ouverture joue, le retour d'un détail de jour ([settled]) est posé.
                PushBlockTheme { if (open) Box { GoalCard(goal, letters = true, reveal = rememberDetailAppearance(Unit, play = !settled).reveal(0)) } }
            }
        }
    }

    @Test fun anOpeningStartsFromZeroWithoutMemoryButAReturnFromADayDetailIsSettled() {
        start()
        step(16)
        assertTrue("le compteur part de 0 : ${subtitle()}", subtitle().startsWith("0"))
        assertNotEquals("à l'ouverture le compteur part de 0", announced(), subtitle())
        step(2_000)
        assertEquals("fin de l'animation : la valeur finale", announced(), subtitle())
        // Retour d'un détail de jour : posé, rien ne rejoue.
        open = false; step(50)
        settled = true
        open = true; step(16)
        assertEquals("retour : posé, aucun rejeu", announced(), subtitle())
        step(2_000)
        assertEquals(announced(), subtitle())
        // Nouvelle OUVERTURE (depuis l'Accueil) : repart de 0, sans mémoire.
        open = false; step(50)
        settled = false
        open = true; step(16)
        assertTrue("nouvelle ouverture : de 0 : ${subtitle()}", subtitle().startsWith("0"))
        step(2_000)
        assertEquals(announced(), subtitle())
    }

    @Test fun withoutAnimationsTheFinalStateIsThereFromTheFirstFrame() {
        start(motion = false)
        step(16)
        assertEquals(announced(), subtitle())
    }
}
