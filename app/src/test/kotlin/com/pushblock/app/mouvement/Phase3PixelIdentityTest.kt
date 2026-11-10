package com.pushblock.app.mouvement

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import javax.imageio.ImageIO
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.pushblock.app.home.AppRow
import com.pushblock.app.home.GoalKind
import com.pushblock.app.home.HomeRing
import com.pushblock.app.home.HomeTileId
import com.pushblock.app.home.HomeTiles
import com.pushblock.app.home.HomeTilesInput
import com.pushblock.app.home.PageType
import com.pushblock.app.home.RingUiState
import com.pushblock.app.home.WeeklyGoal
import com.pushblock.app.progress.ObjectiveDay
import com.pushblock.app.progress.ObjectiveDayState
import com.pushblock.app.progress.WeekObjective
import com.pushblock.app.ui.components.Appearance
import com.pushblock.app.ui.components.LocalAppearance
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.screen.GoalsSection
import com.pushblock.app.ui.screen.HomePageUi
import com.pushblock.app.ui.screen.HomePageView
import com.pushblock.app.ui.screen.HomeTopRow
import com.pushblock.app.ui.screen.PageDims
import com.pushblock.app.ui.screen.TimeLeftCard
import com.pushblock.app.ui.theme.PbDims
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.xp.XpCurve
import com.pushblock.app.xp.XpState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** « Supprimer les animations » (apparition posée, animations coupées) = état final de l'animation, IDENTIQUE au pixel, aux 4 échelles, pour chaque élément de l'Accueil animé. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class Phase3PixelIdentityTest {
    @get:Rule val rule = createComposeRule()

    private val min = 60_000L
    private val mon = 20_000L
    private val input = HomeTilesInput(45 * min, 180 * min, 22 * 60, listOf(AppRow("a", "Insta", 20 * min, 60 * min, false)), 1, 2, 2, 0, 90 * min, weekPushUps = 200, weekGoal = 200, streak = 3, bestStreak = 3)

    private fun check(scale: Float) {
        val screen = HomeTiles.screenToday(input)
        val tiles = listOf(HomeTileId.SCREEN_TODAY to screen, HomeTileId.BLOCKED_APP to HomeTiles.blockedApp(input), HomeTileId.WEEK_PUSHUPS to HomeTiles.weekPushUps(input))
        val page = HomePageUi(PageType.RING_TILES, HomeRing.DAILY, RingUiState(37, 50, "Pompes"), tiles)
        val dims = PageDims.of(448.dp - PbDims.ScreenMargin * 2)
        val apps = listOf(AppRow("a", "Instagram", 12 * min, 60 * min, false), AppRow("b", "TikTok", 45 * min, 60 * min, false))
        val obj = WeekObjective(mon, mon + 4, listOf(ObjectiveDayState.VALID, ObjectiveDayState.VALID, ObjectiveDayState.FAILED, ObjectiveDayState.VALID, ObjectiveDayState.TODAY, ObjectiveDayState.FUTURE, ObjectiveDayState.FUTURE).mapIndexed { i, s -> ObjectiveDay(mon + i, s) }, false)
        val goals = listOf(WeeklyGoal(GoalKind.FREE_CHALLENGES, 2, 3), WeeklyGoal(GoalKind.DAYS_UNDER_LIMITS, 3, 7, obj), WeeklyGoal(GoalKind.DAYS_WITHOUT_JOKER, 3, 3))
        val xp = XpState(true, XpCurve.xpForLevel(7) + 40, 0, emptyMap(), emptyMap())
        var which by mutableIntStateOf(0)
        var settled by mutableStateOf(true)
        rule.setContent {
            val frozen = remember { Appearance.frozen(3_000L) }
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, scale), LocalMotionEnabled provides !settled,
                LocalAppearance provides (if (settled) Appearance.Settled else frozen),
            ) {
                PushBlockTheme {
                    Box(Modifier.padding(8.dp)) {
                        val a = LocalAppearance.current
                        when (which) {
                            0 -> HomePageView(page, dims, false, {}, {}, {}, edit = null, reveal = a.reveal(1))
                            1 -> TimeLeftCard(apps, 2)
                            2 -> GoalsSection(goals, {}, firstCardIndex = 3)
                            else -> HomeTopRow(12, xp, XpFillFrame.posed(xp), {}, {}, {}, reveal = a.reveal(0))
                        }
                    }
                }
            }
        }
        for (w in 0..3) {
            rule.runOnIdle { which = w; settled = true }
            rule.waitForIdle()
            val dir = File("build/tmp/phase3_identite").also { it.mkdirs() }
            val a = File(dir, "pose_${w}_${scale}.png")
            val b = File(dir, "fin_${w}_${scale}.png")
            rule.onRoot().captureRoboImage(a.path)
            rule.runOnIdle { settled = false }
            rule.waitForIdle()
            rule.onRoot().captureRoboImage(b.path)
            val posed = ImageIO.read(a)
            val end = ImageIO.read(b)
            assertEquals("élément $w ×$scale : taille", posed.width to posed.height, end.width to end.height)
            var diff = 0
            for (y in 0 until posed.height) for (x in 0 until posed.width) if (posed.getRGB(x, y) != end.getRGB(x, y)) diff++
            assertEquals("élément $w ×$scale : pixels différents", 0, diff)
        }
    }

    @Test fun x1_0() = check(1.0f)
    @Test fun x1_3() = check(1.3f)
    @Test fun x1_5() = check(1.5f)
    @Test fun x2_0() = check(2.0f)
}
