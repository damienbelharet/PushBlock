package com.pushblock.app.mouvement

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.RankBadge
import com.pushblock.app.ui.components.rankColor
import com.pushblock.app.ui.components.rankOnColor
import com.pushblock.app.ui.components.shapeScale
import com.pushblock.app.ui.theme.ParcoursDims
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.xp.Rank
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Chantier Mouvement, étape 1 : trois options pour la BARRE d'XP du rang Doomscroller (la forme reste grise #C4C7C5). Une barre grise aurait
 * l'air désactivée. Captures ×1,3 (448 × 997 dp), écrites dans docs/ref/mouvement/doomscroller/. Une image par option (`option_A/B/C.png`) et une
 * comparaison des trois (`comparaison.png`). Chaque option montre trois barres au même remplissage : celle du badge de l'Accueil (4 dp, sous la
 * forme), celle de l'en-tête du Parcours (10 dp) et celle de l'écran de fin de défi (8 dp), à 15 % puis 40 % puis 85 %.
 * Les barres sont dessinées ici avec un pinceau : l'option retenue sera portée dans le vrai composant à la phase 1.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class DoomscrollerBarOptionsTest {
    @get:Rule val rule = createComposeRule()

    private val out = "build/docs-ref/mouvement/doomscroller"

    private class Option(val letter: String, val title: String, val detail: String, val brush: (Float) -> Brush)

    /** A : blanc lumineux ; B : bleu XP ; C : dégradé gris → vert PNJ, étalé sur toute la piste (la couleur dépend de la position, pas du remplissage). */
    private val options = listOf(
        Option("A", "Blanc lumineux", "#FFFFFF") { Brush.horizontalGradient(listOf(Color.White, Color.White)) },
        Option("B", "Bleu XP", "#A8C7FA") { Brush.horizontalGradient(listOf(PbColors.XpAccent, PbColors.XpAccent)) },
        Option("C", "Dégradé gris → vert", "#C4C7C5 → #8FD8A0") { trackWidth ->
            Brush.horizontalGradient(listOf(Color(0xFFC4C7C5), Color(0xFF8FD8A0)), startX = 0f, endX = trackWidth)
        },
    )

    @Composable
    private fun Bar(fraction: Float, height: Dp, track: Color, option: Option, modifier: Modifier = Modifier) {
        val density = LocalDensity.current
        androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50)).background(track)) {
            val trackPx = with(density) { maxWidth.toPx() }
            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(RoundedCornerShape(50)).background(option.brush(trackPx)))
        }
    }

    @Composable
    private fun OptionBlock(option: Option, scale: Float) {
        val rank = Rank.DOOMSCROLLER
        val shape = 32.dp * shapeScale(scale)
        Column(
            Modifier.fillMaxWidth().background(PbColors.Card, RoundedCornerShape(20.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Option ${option.letter} · ${option.title} (${option.detail})", color = PbColors.TextPrimary, fontSize = 16.sp)
            listOf(0.15f, 0.40f, 0.85f).forEach { f ->
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    // Badge de l'Accueil : forme du rang (grise) + barre de 4 dp dessous, même largeur que la forme.
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        RankBadge(rank, shape, rankColor(rank), number = "1", numberSize = 14.sp, numberColor = rankOnColor(rank))
                        Bar(f, 4.dp, PbColors.HeaderBarTrack, option, Modifier.width(shape))
                    }
                    // En-tête du Parcours (10 dp) puis écran de fin (8 dp), sur fond de leur piste d'origine.
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Bar(f, ParcoursDims.HeaderBar, PbColors.HeaderBarTrack, option)
                        Bar(f, 8.dp, PbColors.Track, option)
                        Text("${(f * 100).toInt()} %", color = PbColors.TextSecondary, fontSize = 12.sp)
                    }
                }
            }
        }
    }

    private fun show(scale: Float, content: @Composable () -> Unit) {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), LocalMotionEnabled provides false) {
                PushBlockTheme {
                    Column(Modifier.fillMaxSize().background(PbColors.Background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun single(index: Int) {
        val o = options[index]
        show(1.3f) { OptionBlock(o, 1.3f) }
        rule.onRoot().captureRoboImage("$out/option_${o.letter}.png")
    }

    @Test fun optionA() = single(0)
    @Test fun optionB() = single(1)
    @Test fun optionC() = single(2)

    @Test fun comparison() {
        show(1.3f) { options.forEach { OptionBlock(it, 1.3f) } }
        rule.onRoot().captureRoboImage("$out/comparaison.png")
    }
}
