package com.pushblock.app.parcours

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.journey.NodeState
import com.pushblock.app.ui.components.RewardNodeView
import com.pushblock.app.ui.components.RewardShapeChoice
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PushBlockTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Gemme et arche côte à côte, verrouillé et obtenu, à ×1,3 : capture pour choisir la forme du nœud récompense. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h300dp-xxhdpi")
class RewardShapesCaptureTest {
    @get:Rule val rule = createComposeRule()

    @Test fun gemAndArchSideBySide() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.3f)) {
                PushBlockTheme {
                    Column(Modifier.background(PbColors.Background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        listOf(RewardShapeChoice.GEM to "Gemme", RewardShapeChoice.ARCH to "Arche").forEach { (shape, name) ->
                            Row(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(name, color = PbColors.TextPrimary, fontSize = 16.sp, modifier = Modifier.padding(end = 4.dp))
                                RewardNodeView(NodeState.LOCKED, 1.15f, shape = shape)
                                RewardNodeView(NodeState.OBTAINED, 1.15f, shape = shape)
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/reward_shapes.png")
    }
}
