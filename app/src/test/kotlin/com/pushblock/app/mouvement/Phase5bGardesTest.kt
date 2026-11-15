package com.pushblock.app.mouvement

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.pushblock.app.ui.theme.PbMotion
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Garde (a) de la phase 5b (docs/PLAN_mouvement.md §25.4 a, décision §25.7) : aucune animation écrite hors `ui/theme/PbMotion.kt`.
 * Balayage de `src/main/kotlin` ; commentaires ET chaînes sont blanchis avant la recherche (un KDoc qui cite `tween(` ne compte pas) ; seul PbMotion.kt est exclu.
 * Les composants internes à Material sans spec exposée (PbSheet, AlertDialog, Switch, snackbar) ne sont pas visés : le garde ne regarde que le code écrit ici.
 * Faux négatifs connus : un `AnimationSpec` passé par une variable (exigé : un argument qui contient `PbMotion.`) et le comportement par défaut de Material.
 */
class Phase5bGardesTest {
    private val root = File("src/main/kotlin")
    private val excluded = "ui/theme/PbMotion.kt"

    /** Texte du fichier avec commentaires et chaînes remplacés par des espaces (mêmes positions, mêmes retours à la ligne). */
    internal fun strip(s: String): String {
        val out = StringBuilder(s)
        var i = 0
        fun blank(from: Int, to: Int) { for (k in from until minOf(to, s.length)) if (s[k] != '\n') out[k] = ' ' }
        while (i < s.length) {
            when {
                // Les lignes « import … » ne sont pas du code d'animation.
                (i == 0 || s[i - 1] == '\n') && s.startsWith("import ", i) -> { val e = s.indexOf('\n', i).let { if (it < 0) s.length else it }; blank(i, e); i = e }
                s.startsWith("//", i) -> { val e = s.indexOf('\n', i).let { if (it < 0) s.length else it }; blank(i, e); i = e }
                s.startsWith("/*", i) -> { val e = s.indexOf("*/", i + 2).let { if (it < 0) s.length else it + 2 }; blank(i, e); i = e }
                s.startsWith("\"\"\"", i) -> { val e = s.indexOf("\"\"\"", i + 3).let { if (it < 0) s.length else it + 3 }; blank(i, e); i = e }
                s[i] == '"' -> {
                    var k = i + 1
                    while (k < s.length && s[k] != '"' && s[k] != '\n') { if (s[k] == '\\') k++; k++ }
                    blank(i, k + 1); i = k + 1
                }
                s[i] == '\'' -> {
                    var k = i + 1
                    while (k < s.length && s[k] != '\'' && s[k] != '\n') { if (s[k] == '\\') k++; k++ }
                    blank(i, k + 1); i = k + 1
                }
                else -> i++
            }
        }
        return out.toString()
    }

    /** Contenu des parenthèses de l'appel dont la « ( » est en [open] (équilibré), ou le reste du texte s'il ne se ferme pas. */
    internal fun args(code: String, open: Int): String {
        var depth = 0
        for (k in open until code.length) {
            when (code[k]) { '(' -> depth++; ')' -> { depth--; if (depth == 0) return code.substring(open + 1, k) } }
        }
        return code.substring(open + 1)
    }

    private data class Hit(val file: String, val line: Int, val what: String)

    private fun sources(): List<Pair<String, String>> =
        root.walk().filter { it.extension == "kt" && !it.path.replace('\\', '/').endsWith(excluded) }.map { it.path to strip(it.readText()) }.toList()

    private fun lineOf(code: String, pos: Int) = code.substring(0, pos).count { it == '\n' } + 1

    private val forbidden = Regex(
        "\\b(tween|spring|infiniteRepeatable|snap)\\s*(<[^()]*>)?\\s*\\(|\\bkeyframes\\b|" +
            "\\b(FastOutSlowInEasing|LinearEasing|CubicBezierEasing|FastOutLinearInEasing|LinearOutSlowInEasing)\\b|" +
            "\\b(delayMillis|durationMillis)\\s*=",
    )

    /** Appels dont les arguments doivent citer `PbMotion.` (une spec sans jeton = comportement par défaut de Compose = animation non maîtrisée). */
    private val needsToken = Regex(
        "\\banimate(Color|Dp|Float|Int|Offset|Size|Value|Rect)AsState\\s*(<[^()]*>)?\\(|\\.animateTo\\(|\\banimateScrollTo\\w*\\(|\\banimateScrollBy\\(|\\banimateItem\\(|" +
            "\\b(slideIn|slideOut)(Horizontally|Vertically)?\\(|\\b(fadeIn|fadeOut|scaleIn|scaleOut)\\(|\\b(expand|shrink)(In|Out|Vertically|Horizontally)\\(|" +
            "\\bAnimatedVisibility\\(|\\bCrossfade\\(|\\banimateContentSize\\(|\\bupdateTransition\\(|\\.animate(Float|Color|Dp)\\(",
    )

    @Test fun noAnimationIsWrittenOutsidePbMotion() {
        val hits = mutableListOf<Hit>()
        for ((file, code) in sources()) {
            forbidden.findAll(code).forEach { hits += Hit(file, lineOf(code, it.range.first), "littéral d'animation « ${it.value} »") }
            needsToken.findAll(code).forEach { m ->
                if (m.value.endsWith("(")) {
                    val a = args(code, m.range.last)
                    if (!a.contains("PbMotion.")) hits += Hit(file, lineOf(code, m.range.first), "« ${m.value} » sans jeton PbMotion (spec implicite)")
                }
            }
            // Une transition de contenu doit nommer sa transition de taille : chaque `togetherWith` est suivi de `using`.
            Regex("\\btogetherWith\\b").findAll(code).forEach { m ->
                if (!Regex("\\busing\\b").containsMatchIn(code.substring(m.range.last, minOf(code.length, m.range.last + 300))))
                    hits += Hit(file, lineOf(code, m.range.first), "`togetherWith` sans `using` (transition de taille par défaut)")
            }
            Regex("\\bAnimatedContent\\(").findAll(code).forEach { m ->
                if (!args(code, m.range.last).contains("transitionSpec"))
                    hits += Hit(file, lineOf(code, m.range.first), "`AnimatedContent` sans `transitionSpec` (transition par défaut)")
            }
        }
        assertTrue(
            "animations hors ui/theme/PbMotion.kt (tout passe par les jetons de PbMotion) :\n" +
                hits.joinToString("\n") { "${it.file}:${it.line}  ${it.what}" },
            hits.isEmpty(),
        )
    }

    @Test fun theGuardCatchesWhatItShould() {
        val bad = strip(
            "val a = tween<Float>(200)\nval b = animateColorAsState(c, label = \"x\")\nval c = fadeIn()\nval d = FastOutSlowInEasing\n" +
                "x togetherWith y\nAnimatedContent(s) { }\nval e = animateFloatAsState(1f, animationSpec = tween(3))\n",
        )
        assertTrue(forbidden.findAll(bad).count() >= 3)
        val implicit = needsToken.findAll(bad).filter { !args(bad, it.range.last).contains("PbMotion.") }.count()
        assertEquals("animateColorAsState sans jeton + fadeIn() sans jeton + animateFloatAsState (tween, sans jeton)", 3, implicit)
        val good = strip("val a = animateColorAsState(c, PbMotion.ColorSpring, label = \"x\")")
        assertEquals(0, needsToken.findAll(good).filter { !args(good, it.range.last).contains("PbMotion.") }.count())
    }

    @Test fun commentsAndStringsAreIgnored() {
        val code = strip("// tween(200)\n/* spring( */\nval s = \"tween(3) keyframes\"\n val t = 'a'\n/** KDoc : snap( */ val ok = 1\n")
        assertEquals(0, forbidden.findAll(code).count())
        assertEquals(code.count { it == '\n' }, 5)
    }

    @Test fun snapToIsNotSnap() {
        assertEquals(0, forbidden.findAll(strip("anim.snapTo(1f)")).count())
        assertEquals(1, forbidden.findAll(strip("val x = snap<Float>(1)\n".replace("<Float>", ""))).count())
    }

    // ——— Les jetons « ressort par défaut de Compose » gardent leur valeur littérale (casse bruyamment si une montée de version change un défaut) ———

    private fun SpringSpec<*>.eq(damping: Float, stiffness: Float) { assertEquals(damping, dampingRatio, 0f); assertEquals(stiffness, this.stiffness, 0f) }

    @Test fun defaultSpringTokensKeepTheirLiteralValue() {
        PbMotion.ColorSpring.eq(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium)
        PbMotion.DpSpring.eq(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium)
        assertEquals(spring<Dp>(visibilityThreshold = Dp.VisibilityThreshold), PbMotion.DpSpring)
        PbMotion.SlideSpring.eq(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
        assertEquals(spring<IntOffset>(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset.VisibilityThreshold), PbMotion.SlideSpring)
        PbMotion.FadeSpring.eq(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
        PbMotion.SizeSpring.eq(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
        assertEquals(spring<IntSize>(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntSize.VisibilityThreshold), PbMotion.SizeSpring)
        PbMotion.PageScroll.eq(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium)
        PbMotion.MarkerSpring.eq(0.4f, Spring.StiffnessLow)
        PbMotion.BadgeBounceSpring.eq(0.35f, Spring.StiffnessLow)
    }

    @Test fun tweenTokensKeepTheirLiteralValue() {
        fun TweenSpec<*>.eq(ms: Int, delay: Int = 0) { assertEquals(ms, durationMillis); assertEquals(delay, this.delay) }
        PbMotion.RingSpec.eq(250); PbMotion.ArenaZoomSpec.eq(300); PbMotion.ArenaHaloSpec.eq(400); PbMotion.ArenaRevealSpec.eq(700, 250); PbMotion.RowShakeSpec.eq(300)
        // La courbe « Standard » est celle que Compose applique par défaut à un `tween` (FastOutSlowIn) : identique en 11 points.
        for (k in 0..10) assertEquals(FastOutSlowInEasing.transform(k / 10f), PbMotion.Standard.transform(k / 10f), 0f)
        assertEquals(PbMotion.Decelerate, PbMotion.ArenaZoomSpec.easing)
        assertEquals(PbMotion.Linear, PbMotion.RowShakeSpec.easing)
    }
}
