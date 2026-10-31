package com.pushblock.app.parcours

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.ui.components.RankBadge
import com.pushblock.app.ui.components.RankShapes
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.xp.Rank
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Planche des huit formes de rang figées (accent avec le numéro du premier niveau du rang, et verrouillée), à ×1,3. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h560dp-xxhdpi")
class RankShapesCaptureTest {
    @get:Rule val rule = createComposeRule()

    @Test fun allRanks() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.3f)) {
                PushBlockTheme {
                    Column(Modifier.background(PbColors.Background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        Rank.entries.chunked(3).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                row.forEach { rank ->
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            RankBadge(rank, 64.dp, PbColors.XpAccent, number = "${rank.fromLevel}", numberSize = 22.sp)
                                            Box(Modifier.size(44.dp).clip(RankShapes.of(rank)).background(PbColors.RankLockedShape))
                                        }
                                        Text(rank.title, fontSize = 13.sp, color = PbColors.TextSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/rank_shapes_final.png")
    }
}
