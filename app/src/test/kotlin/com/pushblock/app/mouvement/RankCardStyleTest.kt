package com.pushblock.app.mouvement

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.RankCardStyle
import com.pushblock.app.ui.components.RankXpBar
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.xp.Rank
import com.pushblock.app.xp.RankColors
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Carte de progression teintée par le rang : contraste ≥ 4,5:1 de chaque texte sur le pire arrêt du fond, pour chaque rang et pendant chaque fondu. */
class RankCardStyleTest {
    private fun argb(c: Color): Long = 0xFF000000L or (c.toArgb().toLong() and 0xFFFFFF)

    private fun worstContrast(text: Color, background: List<Color>): Double = background.minOf { RankColors.contrast(argb(text), argb(it)) }

    @Test fun everyRankKeepsAtLeast4_5ToOneOnTitleAndSecondaryText() {
        Rank.entries.forEach { rank ->
            val bg = RankCardStyle.background(rank)
            val title = worstContrast(RankCardStyle.title(rank), bg)
            val secondary = worstContrast(RankCardStyle.secondary(rank), bg)
            assertTrue("${rank.title} : titre ${"%.2f".format(title)}:1", title >= 4.5)
            assertTrue("${rank.title} : texte secondaire ${"%.2f".format(secondary)}:1", secondary >= 4.5)
        }
    }

    @Test fun contrastHoldsDuringEveryRankFade() {
        val ranks = Rank.entries
        for (i in 0 until ranks.size - 1) {
            for (step in 0..10) {
                val frame = XpFillFrame(1, 0, 25, 0f, ranks[i], ranks[i + 1], step / 10f, 0f)
                val bg = RankCardStyle.backgroundAt(frame)
                val ctx = "${ranks[i].title} → ${ranks[i + 1].title}, mix ${step / 10f}"
                assertTrue("$ctx : titre", worstContrast(RankCardStyle.titleAt(frame), bg) >= 4.5)
                assertTrue("$ctx : secondaire", worstContrast(RankCardStyle.secondaryAt(frame), bg) >= 4.5)
            }
        }
    }

    @Test fun backgroundIsTheRankColourAt16PercentOverTheAppBackground() {
        val civil = RankCardStyle.background(Rank.CIVIL).single()
        assertEquals(RankColors.over(Rank.CIVIL.colorArgb, 0.16f, 0xFF131314), argb(civil))
        assertEquals(4, RankCardStyle.background(Rank.GIGACHAD).size)
        // Doomscroller : gris neutre (canaux proches).
        val grey = RankCardStyle.background(Rank.DOOMSCROLLER).single().toArgb()
        assertTrue(abs(((grey shr 16) and 255) - (grey and 255)) <= 4)
    }

    @Test fun fadeStartsAtTheOldRankAndEndsAtTheNewOne() {
        val a = XpFillFrame(3, 0, 50, 0f, Rank.DOOMSCROLLER, Rank.PNJ, 0f, 0f)
        val b = a.copy(mix = 1f)
        assertEquals(RankCardStyle.background(Rank.DOOMSCROLLER), RankCardStyle.backgroundAt(a))
        assertEquals(RankCardStyle.background(Rank.PNJ), RankCardStyle.backgroundAt(b))
        assertEquals(RankCardStyle.title(Rank.PNJ), RankCardStyle.titleAt(b))
    }
}

/** Gigachad : le prisme s'étale sur la LONGUEUR TOTALE de la piste ; la partie remplie n'en montre que la portion atteinte (mesuré sur les pixels). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class PrismBarTest {
    @get:Rule val rule = createComposeRule()

    @Test fun theFilledPartShowsOnlyTheReachedPortionOfThePrism() {
        // Niveau 50, 30 % de la portée (1 250 XP) : remplissage de 30 % de la piste.
        val frame = XpFillFrame.posed(XpPos(50, 375))
        rule.setContent {
            CompositionLocalProviderMotionOff {
                PushBlockTheme { Box(Modifier.fillMaxSize().background(PbColors.Background).padding(16.dp)) { RankXpBar(frame, 20.dp, PbColors.HeaderBarTrack, Modifier.width(300.dp)) } }
            }
        }
        rule.waitForIdle()
        val file = File("build/docs-ref/mouvement/prisme/prisme_piste_complete_30pct.png")
        rule.onRoot().captureRoboImage(file.path)
        val img = ImageIO.read(file)
        val density = 3f
        val left = (16 * density).toInt(); val width = (300 * density).toInt(); val y = ((16 + 10) * density).toInt()
        fun at(u: Float) = img.getRGB(left + (u * width).toInt(), y)
        fun stop(i: Int) = RankColors.PRISM[i].toInt()
        fun chan(c: Int, sh: Int) = (c shr sh) and 255
        // Couleur attendue à la fraction u de la PISTE (dégradé à 4 arrêts étalé sur toute la piste).
        fun expected(u: Float): IntArray {
            val f = u * 3f; val i = minOf(f.toInt(), 2); val t = f - i
            return IntArray(3) { k -> val sh = 16 - 8 * k; (chan(stop(i), sh) + (chan(stop(i + 1), sh) - chan(stop(i), sh)) * t).toInt() }
        }
        for (u in listOf(0.03f, 0.15f, 0.27f)) {
            val e = expected(u); val p = at(u)
            val gap = maxOf(abs(chan(p, 16) - e[0]), abs(chan(p, 8) - e[1]), abs(chan(p, 0) - e[2]))
            assertTrue("à ${(u * 100).toInt()} % de la piste : écart $gap (attendu ${e.toList()}, lu ${listOf(chan(p, 16), chan(p, 8), chan(p, 0))})", gap <= 12)
        }
        // Le bout du remplissage (27 %) est encore proche du violet : jamais l'or du dernier arrêt (#F6C944), qui n'apparaît que piste pleine.
        val end = at(0.27f)
        assertTrue("le bout du remplissage n'est pas doré", chan(end, 0) > 0xA0)
        // Au-delà du remplissage : la piste (pas de prisme).
        assertTrue("la piste commence après 30 %", abs(chan(at(0.6f), 16) - 0x2A) <= 6)
    }
}

@androidx.compose.runtime.Composable
private fun CompositionLocalProviderMotionOff(content: @androidx.compose.runtime.Composable () -> Unit) =
    androidx.compose.runtime.CompositionLocalProvider(LocalMotionEnabled provides false, content = content)
