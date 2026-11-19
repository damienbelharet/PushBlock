package com.pushblock.app.mouvement

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.Icon
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.progress.FakeLimits
import com.pushblock.app.progress.ProgressDebug
import com.pushblock.app.progress.ProgressModel
import com.pushblock.app.progress.ScreenTotalSource
import com.pushblock.app.progress.Span
import com.pushblock.app.ui.components.Appearance
import com.pushblock.app.ui.components.DetailMotion
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.MetricColors
import com.pushblock.app.ui.screen.ProgressDetailContent
import com.pushblock.app.ui.theme.PushBlockTheme
import java.io.File
import java.time.ZoneOffset
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * « Supprimer les animations » = état final de l'animation du détail, IDENTIQUE au pixel, aux 4 échelles : l'écran posé ([DetailMotion.Settled]) contre le même écran
 * après toute l'animation (horloge figée bien après la fin). Vue J (arc, barres horaires) puis vue S (sceaux). Une capture par échelle, vue et état.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class Phase4bPixelIdentityTest {
    @get:Rule val rule = createComposeRule()

    private fun check(span: Span, offset: Int, scale: Float) {
        Phase4aCaptureTest.dateExecution("Phase4bPixelIdentityTest")
        val today = Phase4aCaptureTest.FIXED_DAY // date fixe : mêmes captures quel que soit le jour d'exécution
        val limit = 3 * 3_600_000L
        val data = ProgressDebug.fake(today, FakeLimits(limit, emptyMap(), 150), ZoneOffset.UTC, nowMs = 0L)
        val model = ProgressModel.build(ScreenTotalSource(data, today, limit), span, offset, today)
        var settled by mutableStateOf(true)
        rule.setContent {
            val frozen = androidx.compose.runtime.remember { Appearance.frozen(4_000L, cards = 0..0, pages = 1..0) }
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), LocalMotionEnabled provides !settled) {
                PushBlockTheme {
                    ProgressDetailContent(
                        "Temps d'écran total", model, MetricColors.Screen, { Icon(Icons.Filled.PhoneAndroid, null, tint = it) }, span, {}, {}, {}, {}, {},
                        motion = if (settled) DetailMotion.Settled else DetailMotion(frozen.reveal(0), frozen.reveal(0), 0),
                    )
                }
            }
        }
        val dir = File("build/tmp/phase4b_identite").also { it.mkdirs() }
        val a = File(dir, "pose_${span.name}_$scale.png"); val b = File(dir, "fin_${span.name}_$scale.png")
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(a.path)
        rule.runOnIdle { settled = false }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(b.path)
        val posed = ImageIO.read(a); val end = ImageIO.read(b)
        assertEquals("détail ${span.name} ×$scale : taille", posed.width to posed.height, end.width to end.height)
        var diff = 0
        for (y in 0 until posed.height) for (x in 0 until posed.width) if (posed.getRGB(x, y) != end.getRGB(x, y)) diff++
        assertEquals("détail ${span.name} ×$scale : pixels différents", 0, diff)
    }

    @Test fun x1_0() { check(Span.DAY, 1, 1.0f) }
    @Test fun x1_3() { check(Span.DAY, 1, 1.3f) }
    @Test fun x1_5() { check(Span.DAY, 1, 1.5f) }
    @Test fun x2_0() { check(Span.DAY, 1, 2.0f) }
    @Test fun semaine_x1_3() { check(Span.WEEK, 0, 1.3f) }
    @Test fun semaine_x2_0() { check(Span.WEEK, 0, 2.0f) }
}
