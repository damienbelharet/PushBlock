package com.pushblock.app.mouvement

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.ui.components.Appearance
import com.pushblock.app.ui.components.LocalAppearance
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.screen.ProgressHubBody
import com.pushblock.app.ui.theme.PushBlockTheme
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** « Supprimer les animations » = état final de l'animation du hub Progrès, IDENTIQUE au pixel, aux 4 échelles (une capture par échelle et par état, jamais en boucle). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class Phase4aPixelIdentityTest {
    @get:Rule val rule = createComposeRule()

    private fun check(scale: Float) {
        val inputs = HubFixtures.inputs()
        var settled by mutableStateOf(true)
        rule.setContent {
            val frozen = remember { Appearance.frozen(4_000L) }
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, scale), LocalMotionEnabled provides !settled,
                LocalAppearance provides (if (settled) Appearance.Settled else frozen),
            ) { PushBlockTheme { ProgressHubBody(inputs, LocalAppearance.current, { _, _ -> }, {}) } }
        }
        val dir = File("build/tmp/phase4a_identite").also { it.mkdirs() }
        val a = File(dir, "pose_$scale.png"); val b = File(dir, "fin_$scale.png")
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(a.path)
        rule.runOnIdle { settled = false }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(b.path)
        val posed = ImageIO.read(a); val end = ImageIO.read(b)
        assertEquals("hub ×$scale : taille", posed.width to posed.height, end.width to end.height)
        var diff = 0
        for (y in 0 until posed.height) for (x in 0 until posed.width) if (posed.getRGB(x, y) != end.getRGB(x, y)) diff++
        assertEquals("hub ×$scale : pixels différents", 0, diff)
    }

    @Test fun x1_0() = check(1.0f)
    @Test fun x1_3() = check(1.3f)
    @Test fun x1_5() = check(1.5f)
    @Test fun x2_0() = check(2.0f)
}
