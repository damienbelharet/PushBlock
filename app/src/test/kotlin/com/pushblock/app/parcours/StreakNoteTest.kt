package com.pushblock.app.parcours

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.progress.MetricInputs
import com.pushblock.app.progress.ProgressMetricKey
import com.pushblock.app.progress.ProgressMetrics
import com.pushblock.app.progress.ProgressModel
import com.pushblock.app.progress.Span
import com.pushblock.app.stats.StatsData
import com.pushblock.app.ui.components.MetricColors
import com.pushblock.app.ui.screen.ProgressDetailContent
import com.pushblock.app.ui.theme.PushBlockTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Détail de la Série : la ligne secondaire « Aucune appli surveillée… » n'existe que si on la demande (aucune appli éligible). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class StreakNoteTest {
    @get:Rule val rule = createComposeRule()
    private val today = LocalDate.of(2026, 11, 3).toEpochDay()

    private fun show(note: String?) {
        val metric = ProgressMetrics.resolve(ProgressMetricKey.STREAK, MetricInputs(StatsData(), today, 3 * 3_600_000L, 50, emptyMap(), false, 0, java.time.ZoneId.systemDefault()))
        val model = ProgressModel.build(metric.source, Span.DAY, 0, today)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.3f)) {
                PushBlockTheme {
                    ProgressDetailContent(metric.title, model, MetricColors.of(metric.palette), { }, Span.DAY, {}, {}, {}, {}, {}, note = note)
                }
            }
        }
        rule.waitForIdle()
    }

    @Test fun theNoteIsShownWhenNoMonitoredAppIsEligible() {
        show("Aucune appli surveillée ne rapporte d'XP de jour validé.")
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/streak_note_x1_3.png")
        val text = rule.onNodeWithTag("progress_note").fetchSemanticsNode().config[SemanticsProperties.Text].single().text
        assertEquals("Aucune appli surveillée ne rapporte d'XP de jour validé.", text)
    }

    @Test fun noNoteOtherwise() {
        show(null)
        assertEquals(0, rule.onAllNodesWithTagCount("progress_note"))
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTagCount(tag: String) =
        onAllNodes(androidx.compose.ui.test.hasTestTag(tag)).fetchSemanticsNodes().size
}
