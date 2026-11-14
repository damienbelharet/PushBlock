package com.pushblock.app.mouvement

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.journey.BadgeText
import com.pushblock.app.parcours.badgeFixture
import com.pushblock.app.ui.components.Appearance
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.ShownText
import com.pushblock.app.ui.components.badgeColors
import com.pushblock.app.ui.screen.BadgeFamilySheetContent
import com.pushblock.app.ui.screen.BadgesScreenContent
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbMotion
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.xp.BadgeFamilies
import java.io.File
import org.junit.AfterClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Phase 5a : captures Roborazzi à horloge FIGÉE (début 0 ms, milieu 350 ms, fin 3 000 ms) de l'écran Badges et de la feuille d'une famille, à ×1,0 / 1,3 / 1,5 / 2,0.
 * Écrit `mesure_phase5a.json` (cadre de la barre du palier en cours, couleurs, fraction attendue par la chronologie PURE, textes affichés et attendus) pour
 * `docs/ref/tools/measure_badges_mouvement.py`. Sorties dans `app/build/docs-ref/mouvement/phase5a`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class Phase5aCaptureTest {
    @get:Rule val rule = createComposeRule()

    private fun sx(s: Float) = s.toString().replace('.', '_')
    private fun hex(c: Color) = "\"#%08X\"".format(c.toArgb())
    private fun f(v: Float) = "%.5f".format(java.util.Locale.ROOT, v)
    private fun nodes(): List<SemanticsNode> = rule.onAllNodes(SemanticsMatcher("tous") { true }, useUnmergedTree = true).fetchSemanticsNodes()
    private fun rect(n: SemanticsNode?) = n?.boundsInRoot?.let { "[${it.left.toInt()},${it.top.toInt()},${it.right.toInt()},${it.bottom.toInt()}]" } ?: "null"
    private fun tag(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.TestTag) ?: ""

    private fun run(scale: Float, sheet: Boolean) {
        val xp = badgeFixture()
        val family = BadgeFamilies.byId("pompes")!!
        val p = xp.progressOf(family)
        val appearance = Appearance.frozen(0L, cards = 0..9)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), LocalMotionEnabled provides true) {
                PushBlockTheme {
                    if (sheet) Column(Modifier.fillMaxSize().background(PbColors.Card).padding(horizontal = 20.dp)) { BadgeFamilySheetContent(p, {}, appearance.reveal(0)) }
                    else BadgesScreenContent(xp, emptySet(), {}, {}, Modifier.fillMaxSize(), appearance = appearance)
                }
            }
        }
        val colors = badgeColors(family)
        val finalFraction = p.counter.toFloat() / p.next!!.threshold
        val view = if (sheet) "feuille" else "ecran"
        for ((label, t) in listOf("debut" to 0L, "milieu" to 350L, "fin" to 3000L)) {
            appearance.now = t
            rule.waitForIdle()
            val file = "build/docs-ref/mouvement/phase5a/badges_${view}_${label}_x${sx(scale)}.png"
            rule.onRoot().captureRoboImage(file)
            val ns = nodes()
            val bar = ns.firstOrNull { tag(it) == "badge_tier_bar:pompes:3" }
            val progressTag = if (sheet) "badge_tier_progress:pompes:3" else "badge_progress:pompes"
            val shownText = ns.firstOrNull { tag(it) == progressTag }?.config?.getOrNull(ShownText) ?: ""
            val head = ns.firstOrNull { tag(it) == "badges_summary" }?.config?.getOrNull(ShownText) ?: ""
            val progress = PbMotion.progress(t, 0L, PbMotion.GaugeFill, PbMotion.Decelerate)
            val countP = PbMotion.progress(t, if (sheet) 0L else 60L, PbMotion.CountUp, PbMotion.Decelerate) // tuile « pompes » = carte 1 : départ à 60 ms
            val expectedCount = Math.round(PbMotion.lerp(0f, BadgeText.finalCounter(p).toFloat(), if (sheet) progress else countP))
            val expected = BadgeText.progressLine(p, expectedCount)
            record(
                """{"file":"${File(file).name}","view":"$view","scale":$scale,"t":$t,"density":3.0,"bg":${hex(if (sheet) PbColors.Card else PbColors.Background)},"bar":${rect(bar)},""" +
                    """"fraction":${f(finalFraction * progress)},"fill":${hex(colors.light)},"track":${hex(PbColors.RailTrack)},"shown":"${shownText.replace(' ', '_')}",""" +
                    """"expected":"${expected.replace(' ', '_')}","summary":"$head"}""",
            )
        }
    }

    @Test fun feuille_x1_0() = run(1.0f, sheet = true)
    @Test fun feuille_x1_3() = run(1.3f, sheet = true)
    @Test fun feuille_x1_5() = run(1.5f, sheet = true)
    @Test fun feuille_x2_0() = run(2.0f, sheet = true)
    @Test fun ecran_x1_0() = run(1.0f, sheet = false)
    @Test fun ecran_x1_3() = run(1.3f, sheet = false)
    @Test fun ecran_x1_5() = run(1.5f, sheet = false)
    @Test fun ecran_x2_0() = run(2.0f, sheet = false)

    companion object {
        private val records = mutableListOf<String>()
        @Synchronized fun record(json: String) { records += json }

        @AfterClass @JvmStatic fun writeJson() {
            File("build/docs-ref/mouvement/phase5a").mkdirs()
            File("build/docs-ref/mouvement/phase5a/mesure_phase5a.json").writeText("[\n${records.joinToString(",\n")}\n]\n")
        }
    }
}
