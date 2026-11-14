package com.pushblock.app.typographie

import com.github.takahirom.roborazzi.captureRoboImage
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.ResourceFont
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.pushblock.app.R
import com.pushblock.app.mouvement.ResultParams
import com.pushblock.app.mouvement.ResultView
import com.pushblock.app.mouvement.XpPos
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.screen.FreeChallengeResultScreen
import com.pushblock.app.ui.theme.HealthBody
import com.pushblock.app.ui.theme.HealthDigit
import com.pushblock.app.ui.theme.HealthListValue
import com.pushblock.app.ui.theme.PbFontBody
import com.pushblock.app.ui.theme.PbFontDisplay
import com.pushblock.app.ui.theme.PbText
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.ui.theme.PushBlockTypography
import com.pushblock.app.ui.theme.TNUM
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Typographie : la source (styles Material et PbText), aucune famille en dur, et les chiffres à chasse fixe MESURÉS SUR LES PIXELS. */
@OptIn(ExperimentalTextApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class TypographieTest {
    @get:Rule val rule = createComposeRule()

    private fun isFlex(f: FontFamily?) = f is FontListFontFamily && f.fonts.isNotEmpty() && f.fonts.all { it is ResourceFont && it.resId == R.font.google_sans_flex }

    @Test fun everyMaterialAndPbTextStyleIsGoogleSansFlex() {
        val t = PushBlockTypography
        val styles = mapOf(
            "displayLarge" to t.displayLarge, "displayMedium" to t.displayMedium, "displaySmall" to t.displaySmall, "headlineLarge" to t.headlineLarge,
            "headlineMedium" to t.headlineMedium, "headlineSmall" to t.headlineSmall, "titleLarge" to t.titleLarge, "titleMedium" to t.titleMedium,
            "bodyLarge" to t.bodyLarge, "bodyMedium" to t.bodyMedium, "labelLarge" to t.labelLarge, "labelSmall" to t.labelSmall,
            "titleSmall" to t.titleSmall, "bodySmall" to t.bodySmall, "labelMedium" to t.labelMedium,
            "PbText.Subtitle" to PbText.Subtitle, "PbText.BigNumber" to PbText.BigNumber, "PbText.Label" to PbText.Label, "PbText.Badge" to PbText.Badge,
        )
        styles.forEach { (name, s) -> assertTrue("$name : ${s.fontFamily}", isFlex(s.fontFamily)) }
        // Une fonte par graisse : Medium / SemiBold / Bold ne sont jamais synthétisés.
        listOf(PbFontBody, PbFontDisplay).forEach { fam ->
            val fonts = (fam as FontListFontFamily).fonts
            assertEquals((100..900 step 100).toList(), fonts.map { it.weight.weight })
        }
    }

    /** Aucun écran ne garde Roboto / la famille par défaut en dur : seul `Monospace` (écran de test du détecteur) est permis. */
    @Test fun noHardcodedDefaultFamilyAnywhereInTheSources() {
        val offenders = File("src/main/kotlin").walk().filter { it.extension == "kt" && it.name != "Type.kt" }.flatMap { f ->
            f.readLines().mapIndexedNotNull { i, l ->
                val code = l.substringBefore("//")
                // Seule exception : le secours d'une police embarquée introuvable (jamais atteint, la police est dans l'APK).
                if (code.contains("ResourcesCompat.getFont")) null
                else if (Regex("FontFamily\\.(Default|SansSerif|Serif|Cursive)|Typeface\\.(DEFAULT|SANS_SERIF|SERIF)").containsMatchIn(code)) "${f.name}:${i + 1}" else null
            }
        }.toList()
        assertTrue("familles en dur : $offenders", offenders.isEmpty())
    }

    // ——— Chiffres à chasse fixe, sur les pixels ———

    private val scale = mutableFloatStateOf(1f)
    private val sample = mutableStateOf("")
    private val style = mutableStateOf(TextStyle.Default)

    /** Capture Roborazzi relue en pixels (`captureToImage` ne fonctionne pas dans ce rendu JVM). */
    private fun shot(node: androidx.compose.ui.test.SemanticsNodeInteraction, name: String): BufferedImage {
        val f = File("build/outputs/roborazzi/typographie/$name.png")
        node.captureRoboImage(f.path)
        return ImageIO.read(f)
    }

    private fun inkRuns(b: BufferedImage): List<IntRange> {
        val cols = BooleanArray(b.width) { x -> (0 until b.height).any { y -> val p = b.getRGB(x, y); ((p shr 16) and 255) > 90 } }
        val runs = mutableListOf<IntRange>(); var start = -1
        for (x in cols.indices) { if (cols[x] && start < 0) start = x; if (!cols[x] && start >= 0) { runs += start until x; start = -1 } }
        if (start >= 0) runs += start until cols.size
        return runs
    }

    /** « I d I » : l'écart entre le début du premier et du second « I » vaut l'avance du « I » + celle du chiffre : il ne change pas d'un chiffre à l'autre si, et seulement si, les chiffres ont tous la même largeur. */
    private fun digitSpread(s: TextStyle, sc: Float): Int {
        scale.floatValue = sc; style.value = s
        rule.waitForIdle()
        // UNE seule capture pour les dix chiffres (dix lignes empilées) : une capture par chiffre faisait monter la mémoire native à 3 Go.
        val img = shot(rule.onNodeWithTag("sample"), "chiffre")
        val colTop = rule.onNodeWithTag("sample").fetchSemanticsNode().boundsInRoot.top.toInt()
        val gaps = (0..9).map { d ->
            val r = rule.onNodeWithTag("sample$d").fetchSemanticsNode().boundsInRoot
            val row = img.getSubimage(0, r.top.toInt() - colTop, img.width, r.height.toInt())
            val runs = inkRuns(row)
            runs.last().first - runs.first().first
        }
        return gaps.max() - gaps.min()
    }

    @Test fun tnumMakesEveryDigitTheSameWidthOnThePixels() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale.floatValue)) {
                PushBlockTheme {
                    androidx.compose.foundation.layout.Column(Modifier.background(Color.Black).testTag("sample")) {
                        for (d in 0..9) Box(Modifier.testTag("sample$d")) { Text("I${d}I", style = style.value, color = Color.White, maxLines = 1, softWrap = false) }
                    }
                }
            }
        }
        val families = mapOf("PbText.Label" to PbText.Label, "PbText.Subtitle" to PbText.Subtitle, "PbText.BigNumber" to PbText.BigNumber,
            "HealthBody" to TextStyle(fontFamily = HealthBody, fontSize = 15.sp), "HealthListValue" to TextStyle(fontFamily = HealthListValue, fontSize = 16.sp),
            "HealthDigit" to TextStyle(fontFamily = HealthDigit, fontSize = 42.sp))
        val report = StringBuilder("famille\téchelle\tsans tnum (écart max entre chiffres, px)\tavec tnum (px)\n")
        for ((name, s) in families) for (sc in listOf(1.0f, 1.3f, 1.5f, 2.0f)) {
            val without = digitSpread(s, sc)
            val with = digitSpread(s.copy(fontFeatureSettings = TNUM), sc)
            report.append("$name\t×$sc\t$without\t$with\n")
            assertTrue("$name ×$sc : sans tnum les chiffres devraient différer (témoin) : $without px", without >= 3)
            assertTrue("$name ×$sc : avec tnum tous les chiffres doivent avoir la même largeur : écart $with px", with <= 1)
        }
        // Sortie dans app/build/typographie : docs/ref/typographie ne change que sur demande explicite.
        File(TypographieCaptureTest.OUT).mkdirs()
        File("${TypographieCaptureTest.OUT}/tnum_pixels.tsv").writeText(report.toString())
    }

    /** Écran réel : « +11 min » et « +18 min » (idem « +1 h 28 min » et « +1 h 21 min ») ont exactement la même emprise d'encre ; « 11 pompes », « 88 pompes », « 81 pompes » et « 18 pompes » aussi. */
    @Test fun resultScreenHeadlineAndSummaryDoNotMoveWhenDigitsChange() {
        val view = mutableStateOf(ResultView(ResultParams(XpPos(11, 20), XpPos(11, 40), 11, 11, false), "Instagram", null, null))
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale.floatValue), LocalMotionEnabled provides false) {
                PushBlockTheme { FreeChallengeResultScreen(view.value, {}) }
            }
        }
        fun ink(tag: String): IntRange {
            val node = rule.onNodeWithTag(tag).fetchSemanticsNode()
            val b = shot(rule.onRoot(), "ecran_fin")
            val r = node.boundsInRoot
            val cols = (r.left.toInt() until r.right.toInt()).filter { x -> (r.top.toInt() until r.bottom.toInt()).any { y -> ((b.getRGB(x, y) shr 16) and 255) > 90 } }
            return cols.first()..cols.last()
        }
        for (sc in listOf(1.0f, 1.3f, 1.5f, 2.0f)) {
            scale.floatValue = sc
            val cases = listOf(11 to 11, 88 to 88, 18 to 81, 81 to 18)
            val spans = cases.map { (m, p) ->
                view.value = ResultView(ResultParams(XpPos(11, 20), XpPos(11, 40), m, p, false), "Instagram", null, null)
                rule.waitForIdle()
                ink("result_headline") to ink("result_summary")
            }
            val s = spans.map { it.second }
            // Titre : « +11 min » / « +18 min » d'un côté, « +1 h 28 min » / « +1 h 21 min » de l'autre (durationLabel : autre texte, autre largeur) ;
            // à l'intérieur d'une même forme de texte, l'emprise d'encre ne bouge pas.
            for ((forme, groupe) in cases.indices.groupBy { cases[it].first >= 60 }) {
                val h = groupe.map { spans[it].first }
                assertTrue("×$sc titre (${if (forme) "≥ 1 h" else "< 1 h"}) : $h", h.all { kotlin.math.abs(it.first - h[0].first) <= 1 && kotlin.math.abs(it.last - h[0].last) <= 1 })
            }
            // Le résumé commence par un chiffre : son bord gauche d'encre suit la forme du glyphe (« 1 » ou « 8 », ≤ 4 px) ; le bord droit, lui, ne bouge pas.
            assertTrue("×$sc résumé : $s", s.all { kotlin.math.abs(it.first - s[0].first) <= 4 && kotlin.math.abs(it.last - s[0].last) <= 1 })
        }
    }
}
