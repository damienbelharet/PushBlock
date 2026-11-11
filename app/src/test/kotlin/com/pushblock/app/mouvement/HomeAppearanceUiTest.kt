package com.pushblock.app.mouvement

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.pushblock.app.home.AppRow
import com.pushblock.app.home.GoalKind
import com.pushblock.app.home.RingUiState
import com.pushblock.app.home.WeeklyGoal
import com.pushblock.app.progress.ObjectiveDay
import com.pushblock.app.progress.ObjectiveDayState
import com.pushblock.app.progress.WeekObjective
import com.pushblock.app.ui.components.Appearance
import com.pushblock.app.ui.components.LocalAppearance
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.RingGauge
import com.pushblock.app.ui.screen.GoalsSection
import com.pushblock.app.ui.screen.TimeLeftCard
import com.pushblock.app.ui.theme.PbMotion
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

/** Phase 3 : horloge d'apparition (retenue LEVEL UP seulement au début), suivi des valeurs, sémantique TalkBack (valeur finale à chaque instant). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class HomeAppearanceUiTest {
    @get:Rule val rule = createComposeRule()

    private fun content(t: Long, body: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides true, LocalAppearance provides Appearance.frozen(t)) { PushBlockTheme { body() } }
        }
    }

    private fun descriptions() = rule.onAllNodes(SemanticsMatcher("tous") { true }, useUnmergedTree = true).fetchSemanticsNodes()

    @Test fun ringAnnouncesTheFinalValueWhateverTheFrame() {
        content(100) { RingGauge(RingUiState(37, 50, "Pompes"), 200.dp, reveal = LocalAppearance.current.reveal(1)) }
        val d = descriptions().mapNotNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString("") }
        assertTrue(d.toString(), "37 pompes sur 50" in d)
    }

    @Test fun timeLeftRowAnnouncesTheFinalMinutesWhileTheDisplayedNumberIsStillScrolling() {
        val apps = listOf(AppRow("a", "Instagram", 12 * 60_000L, 60 * 60_000L, false)) // reste 48 min
        content(300) { TimeLeftCard(apps, 2) }
        val node = descriptions().first { it.config.contains(com.pushblock.app.ui.components.ShownText) }
        // TalkBack : le texte annoncé est le texte FINAL (durationLabel), même quand l'image courante est une autre durée.
        assertEquals("48 min", node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text })
        assertNotEquals("48 min", node.config[com.pushblock.app.ui.components.ShownText]) // t = 300 ms : le défilement est en cours
    }

    @Test fun goalSubtitleAnnouncesTheFinalCountWhileItScrolls() {
        val mon = 20_000L
        val states = listOf(ObjectiveDayState.VALID, ObjectiveDayState.VALID, ObjectiveDayState.VALID, ObjectiveDayState.TODAY) + List(3) { ObjectiveDayState.FUTURE }
        val obj = WeekObjective(mon, mon + 3, states.mapIndexed { i, s -> ObjectiveDay(mon + i, s) }, false)
        content(250) { GoalsSection(listOf(WeeklyGoal(GoalKind.DAYS_UNDER_LIMITS, 3, 7, obj)), {}, firstCardIndex = 3) }
        val node = rule.onNodeWithTag("goal_subtitle", useUnmergedTree = true).fetchSemanticsNode()
        assertEquals("3 jours sur 7", node.config[SemanticsProperties.ContentDescription].joinToString(""))
        assertNotEquals("3 jours sur 7", node.config[SemanticsProperties.Text].joinToString("") { it.text })
    }

    @Test fun settledAppearanceShowsTheFinalTextsEverywhere() {
        val apps = listOf(AppRow("a", "Instagram", 12 * 60_000L, 60 * 60_000L, false))
        rule.setContent { CompositionLocalProvider(LocalMotionEnabled provides false) { PushBlockTheme { TimeLeftCard(apps, 2) } } }
        val texts = descriptions().mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { s -> s.text } }
        assertTrue(texts.toString(), "48 min" in texts)
    }
}
