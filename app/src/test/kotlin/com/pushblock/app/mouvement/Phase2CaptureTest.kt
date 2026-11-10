package com.pushblock.app.mouvement

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.screen.FreeChallengeResultScreen
import com.pushblock.app.ui.theme.PushBlockTheme
import java.io.File
import org.junit.AfterClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Phase 2 : captures Roborazzi à horloge FIGÉE (début, milieu, fin) de l'écran de fin du défi libre, pour les 5 cas du panneau développeur, à ×1,0 / 1,3 / 1,5 / 2,0
 * (448 × 997 dp). Écrit `mesure_phase2.json` (boîtes de la barre, textes lus dans l'arbre sémantique, valeurs attendues de la chronologie pure à l'instant nominal et
 * aux images voisines) pour `docs/ref/tools/measure_fin_defi.py` (tableau Spec / PushBlock / écart).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class Phase2CaptureTest {
    @get:Rule val rule = createComposeRule()

    private fun node(tag: String): SemanticsNode = rule.onAllNodes(SemanticsMatcher("tag $tag") { it.config.getOrNull(SemanticsProperties.TestTag) == tag }, useUnmergedTree = true).fetchSemanticsNodes().first()
    private fun text(tag: String) = node(tag).config[SemanticsProperties.Text].joinToString("") { it.text }.replace("\"", "'")
    private fun rect(tag: String) = node(tag).boundsInRoot.let { "[${it.left.toInt()},${it.top.toInt()},${it.right.toInt()},${it.bottom.toInt()}]" }
    private fun sx(s: Float) = s.toString().replace('.', '_')

    private fun frameJson(f: ResultFrame) =
        """{"minutes":${f.minutes},"pushUps":${f.pushUps},"xp":${f.xpGained},"level":${f.fill.level},"into":${f.fill.into},"span":${f.fill.span},"fraction":${f.fill.fraction},""" +
            """"rank":"${f.fill.rank.name}","fromRank":"${f.fill.fromRank.name}","mix":${f.fill.mix}}"""

    private fun run(index: Int, scale: Float) {
        val c = ResultPreviewController.cases[index]
        val tl = ResultTimeline(c.view.params)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), LocalMotionEnabled provides true) {
                PushBlockTheme { FreeChallengeResultScreen(c.view, {}) }
            }
        }
        val slug = listOf("gain_simple", "niveau_7_8", "rang_9_10", "niveaux_5_9", "plafond_minutes", "plafond_xp")[index]
        var now = 0L
        // Début, milieu (juste après la bascule quand il y en a une, sinon à mi-course), fin.
        val mid = if (tl.flips.isNotEmpty()) tl.flips.first() + 150L else (tl.barEnd + 400L) / 2
        for ((label, t) in listOf("debut" to 0L, "milieu" to mid, "fin" to tl.totalMs + 60L)) {
            rule.mainClock.advanceTimeBy(t - now, ignoreFrameDuration = true); now = t
            val file = "build/docs-ref/mouvement/fin_defi/${slug}_${label}_x${sx(scale)}.png"
            rule.onRoot().captureRoboImage(file)
            val near = listOf(-16L, 0L, 16L).joinToString(",") { frameJson(tl.frameAt((t + it).coerceAtLeast(0))) }
            record(
                """{"file":"${File(file).name}","case":"$slug","scale":$scale,"t":$t,"total":${tl.totalMs},"bar":${rect("result_bar")},""" +
                    """"texts":{"headline":"${text("result_headline")}","summary":"${text("result_summary")}","level":"${text("result_level")}","rank":"${text("result_rank")}"},""" +
                    """"expected":[$near]}""",
            )
        }
    }

    @Test fun simple_x1_0() = run(0, 1.0f)
    @Test fun simple_x1_3() = run(0, 1.3f)
    @Test fun simple_x1_5() = run(0, 1.5f)
    @Test fun simple_x2_0() = run(0, 2.0f)
    @Test fun level_x1_0() = run(1, 1.0f)
    @Test fun level_x1_3() = run(1, 1.3f)
    @Test fun level_x1_5() = run(1, 1.5f)
    @Test fun level_x2_0() = run(1, 2.0f)
    @Test fun rank_x1_0() = run(2, 1.0f)
    @Test fun rank_x1_3() = run(2, 1.3f)
    @Test fun rank_x1_5() = run(2, 1.5f)
    @Test fun rank_x2_0() = run(2, 2.0f)
    @Test fun several_x1_0() = run(3, 1.0f)
    @Test fun several_x1_3() = run(3, 1.3f)
    @Test fun several_x1_5() = run(3, 1.5f)
    @Test fun several_x2_0() = run(3, 2.0f)
    @Test fun cap_x1_0() = run(4, 1.0f)
    @Test fun cap_x1_3() = run(4, 1.3f)
    @Test fun cap_x1_5() = run(4, 1.5f)
    @Test fun cap_x2_0() = run(4, 2.0f)
    @Test fun capxp_x1_0() = run(5, 1.0f)
    @Test fun capxp_x1_3() = run(5, 1.3f)
    @Test fun capxp_x1_5() = run(5, 1.5f)
    @Test fun capxp_x2_0() = run(5, 2.0f)

    companion object {
        private val records = mutableListOf<String>()
        @Synchronized fun record(json: String) { records += json }

        @AfterClass @JvmStatic fun writeJson() {
            File("build/docs-ref/mouvement/fin_defi").mkdirs()
            File("build/docs-ref/mouvement/fin_defi/mesure_phase2.json").writeText("[\n${records.joinToString(",\n")}\n]\n")
        }
    }
}
