package com.pushblock.app.parcours

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.home.GoalKind
import com.pushblock.app.home.WeeklyGoal
import com.pushblock.app.home.WeeklyGoals
import com.pushblock.app.progress.ObjectiveDebug
import com.pushblock.app.progress.ObjectiveScenario
import com.pushblock.app.ui.screen.GoalCard
import com.pushblock.app.ui.theme.PbDims
import com.pushblock.app.ui.theme.PushBlockTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Le sous-titre de la carte « 7 jours sous tes limites » (Accueil) tient sur UNE ligne à ×1,3 dans tous ses états. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class GoalCardTextTest {
    @get:Rule val rule = createComposeRule()
    private val scale = mutableFloatStateOf(1.3f)
    private val monday = WeeklyGoals.mondayOf(LocalDate.of(2026, 11, 2).toEpochDay())

    private fun goal(sc: ObjectiveScenario): WeeklyGoal {
        val o = ObjectiveDebug.objective(sc, monday)
        return WeeklyGoal(GoalKind.DAYS_UNDER_LIMITS, o.validatedCount, 7, o)
    }

    private fun subtitleLines(sc: ObjectiveScenario, fontScale: Float): Pair<String, Int> {
        scale.floatValue = fontScale
        val g = goal(sc)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale.floatValue)) {
                PushBlockTheme { GoalCard(g, Modifier.padding(horizontal = PbDims.ScreenMargin)) }
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/goal_card/${sc.name}_x${fontScale.toString().replace('.', '_')}.png")
        val node = rule.onNodeWithTag("goal_subtitle").fetchSemanticsNode()
        val out = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(out)
        return node.config[SemanticsProperties.Text].single().text to out[0].lineCount
    }

    private fun check(sc: ObjectiveScenario, expected: String) {
        val (text, lines) = subtitleLines(sc, 1.3f)
        assertEquals(expected, text)
        assertEquals("« $text » à ×1,3 : $lines lignes", 1, lines)
    }

    @Test fun inProgress() = check(ObjectiveScenario.IN_PROGRESS, "3 jours sur 7")
    @Test fun lateStartWithMissingDays() = check(ObjectiveScenario.LATE_START, "1 jour sur 7")
    @Test fun missedThisWeek() = check(ObjectiveScenario.MISSED_CLOSED_DAY, "Manqué cette semaine")
    @Test fun missedToday() = check(ObjectiveScenario.MISSED_TODAY, "Manqué cette semaine")
    @Test fun reachedOnMonday() = check(ObjectiveScenario.REACHED_MONDAY, "Semaine réussie")
    @Test fun missedOnMonday() = check(ObjectiveScenario.MISSED_MONDAY, "Semaine manquée")
    @Test fun notEnoughData() = check(ObjectiveScenario.NOT_ENOUGH_DATA_MONDAY, "Pas assez de données")

    @Test fun longestTextAlsoFitsAtScale1_5() {
        val (text, lines) = subtitleLines(ObjectiveScenario.NOT_ENOUGH_DATA_MONDAY, 1.5f)
        assertTrue("« $text » à ×1,5 : $lines lignes", lines <= 2) // information : à ×1,5 deux lignes sont acceptables
    }
}
