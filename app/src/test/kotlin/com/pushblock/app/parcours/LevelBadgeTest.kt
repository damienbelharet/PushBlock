package com.pushblock.app.parcours

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.ui.components.LevelBadge
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.levelBadgeSentence
import com.pushblock.app.ui.screen.TopRow
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PushBlockTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class LevelBadgeTest {
    @get:Rule val rule = createComposeRule()

    private val density get() = rule.density.density
    private fun node(tag: String): SemanticsNode =
        rule.onAllNodes(SemanticsMatcher("tag $tag") { it.config.getOrNull(SemanticsProperties.TestTag) == tag }, useUnmergedTree = true).fetchSemanticsNodes().single()
    private fun frame(n: SemanticsNode) = Rect(n.positionInRoot, Size(n.size.width.toFloat(), n.size.height.toFloat()))

    private val xpState = androidx.compose.runtime.mutableStateOf(xpAt(10, 175))
    private val scaleState = androidx.compose.runtime.mutableFloatStateOf(1f)
    private val streakState = androidx.compose.runtime.mutableIntStateOf(1)
    private var contentSet = false

    private fun show(level: Int, into: Int, fontScale: Float, streak: Int = 1) {
        xpState.value = xpAt(level, into); scaleState.floatValue = fontScale; streakState.intValue = streak
        if (!contentSet) {
            contentSet = true
            rule.setContent {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scaleState.floatValue), LocalMotionEnabled provides false) {
                    PushBlockTheme {
                        Column(Modifier.fillMaxSize().background(PbColors.Background).padding(horizontal = 16.dp, vertical = 8.dp)) {
                            val xp = xpState.value
                            TopRow(streakState.intValue, onDevTools = {}, onStreak = {}, level = { LevelBadge(xp, xp.progress.fraction, onClick = {}) })
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun check(fontScale: Float, level: Int = 10, into: Int = 175, streak: Int = 1) {
        show(level, into, fontScale, streak)
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/home/home_level_x${fontScale.toString().replace('.', '_')}_L$level.png")
        val badge = frame(node("home_level_badge"))
        val title = frame(rule.onAllNodes(SemanticsMatcher("PushBlock") { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "PushBlock" } == true }, useUnmergedTree = true).fetchSemanticsNodes().single())
        assertTrue("×$fontScale le badge ne touche pas le titre : $badge / $title", badge.right <= title.left)
        assertTrue("×$fontScale zone tactile ≥ 48 dp", badge.height >= 48f * density - 1f && badge.width >= 48f * density - 1f)
        val shape = frame(node("home_level_shape"))
        assertTrue("forme ≥ 32 dp", shape.width >= 32f * density - 1f)
        assertTrue(frame(node("home_level_bar")).height / density in 3.9f..4.1f)
        assertTrue("×$fontScale dans l'écran", badge.right <= rule.onRoot().fetchSemanticsNode().size.width.toFloat())
    }

    @Test fun at1_0() = check(1.0f)
    @Test fun at1_3() = check(1.3f)
    @Test fun at1_5() = check(1.5f)
    @Test fun at2_0() = check(2.0f)
    @Test fun at2_0WithAThreeDigitStreak() = check(2.0f, streak = 365)
    @Test fun gigachadAndBigLevels() { check(1.3f, 50, 0); check(1.3f, 120, 10) }

    @Test fun shapeIsAbout32dpAndBarIsSideBySideAtScale1_3() {
        show(10, 175, 1.3f)
        val shape = frame(node("home_level_shape")); val bar = frame(node("home_level_bar"))
        assertEquals(32f * 1.15f, shape.width / density, 1.5f)
        assertTrue("barre à droite de la forme", bar.left >= shape.right)
        // proportion forme / largeur d'écran (Liftoff 01 : avatar 70 px sur 897 ≈ 0,078 ; ici 32 dp sur 448 dp ≈ 0,071 à ×1,0)
        show(10, 175, 1.0f)
        assertEquals(32f / 448f, frame(node("home_level_shape")).width / density / 448f, 0.003f)
    }

    @Test fun barDropsUnderTheShapeFromScale1_5() {
        show(10, 175, 1.5f)
        assertTrue(frame(node("home_level_bar")).top >= frame(node("home_level_shape")).bottom)
    }

    @Test fun oneTalkBackElementWithTheExactSentence() {
        show(10, 175, 1.3f)
        val c = rule.onAllNodes(SemanticsMatcher("badge") { it.config.getOrNull(SemanticsProperties.TestTag) == "home_level_badge" }, useUnmergedTree = false).fetchSemanticsNodes().single().config
        assertEquals("Rang Athlète, niveau 10, 175 sur 250 XP, ouvrir le Parcours", c[SemanticsProperties.ContentDescription].single())
        assertEquals(Role.Button, c[SemanticsProperties.Role])
        assertEquals("Rang Gigachad, niveau 50, 0 sur 1 250 XP, ouvrir le Parcours", levelBadgeSentence(xpAt(50, 0)))
    }
}
