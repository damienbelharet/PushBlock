package com.pushblock.app.mouvement

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.Icon
import androidx.compose.runtime.CompositionLocalProvider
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
import com.pushblock.app.ui.components.ShownText
import com.pushblock.app.ui.screen.ProgressDetailContent
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbMotion
import com.pushblock.app.ui.theme.PushBlockTheme
import java.io.File
import java.time.ZoneOffset
import kotlin.math.roundToLong
import org.junit.AfterClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Phase 4b : captures Roborazzi à horloge FIGÉE (début, milieu, fin) du détail d'une métrique (vue J à ×1,0 / 1,3 / 1,5 / 2,0 ; S et M à ×1,3). Écrit
 * `mesure_phase4b.json` (cadre du graphique, couleurs, avancement attendu de chaque barre par la chronologie PURE, texte du grand nombre affiché et attendu)
 * pour `docs/ref/tools/measure_detail_mouvement.py`. Sorties dans `app/build/docs-ref/mouvement/phase4b`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class Phase4bCaptureTest {
    @get:Rule val rule = createComposeRule()

    private fun sx(s: Float) = s.toString().replace('.', '_')
    private fun hex(c: Color) = "\"#%08X\"".format(c.toArgb())
    private fun f(v: Float) = "%.5f".format(java.util.Locale.ROOT, v)
    private fun nodes(): List<SemanticsNode> = rule.onAllNodes(SemanticsMatcher("tous") { true }, useUnmergedTree = true).fetchSemanticsNodes()
    private fun rect(n: SemanticsNode) = n.boundsInRoot.let { "[${it.left.toInt()},${it.top.toInt()},${it.right.toInt()},${it.bottom.toInt()}]" }

    /**
     * [partial] : un jour SOUS la limite (108 min sur 3 h, arc à 60 %, un seul jour de données) au lieu des jours factices (au-dessus de la limite : arc plein) ;
     * le jeu de mesures s'appelle alors « DAYP » (étiquette de la mesure, le modèle est bien celui de la vue J).
     */
    private fun run(span: Span, offset: Int, scale: Float, partial: Boolean = false) {
        Phase4aCaptureTest.dateExecution("Phase4bCaptureTest")
        val today = Phase4aCaptureTest.FIXED_DAY // date fixe : mêmes captures quel que soit le jour d'exécution
        val limit = 3 * 3_600_000L
        val data = if (!partial) ProgressDebug.fake(today, FakeLimits(limit, emptyMap(), 150), ZoneOffset.UTC, nowMs = 0L) else {
            val hours = (8..19).associateWith { 9 * 60_000L } // 12 h x 9 min = 108 min
            com.pushblock.app.stats.StatsData(
                mapOf(
                    today - 1 to com.pushblock.app.stats.DayStats(
                        screenPerApp = mapOf("com.instagram.android" to 108 * 60_000L), screenHours = hours,
                        frozen = com.pushblock.app.stats.FrozenDay(limit, emptyMap(), 150, true),
                    ),
                ),
            )
        }
        val label0 = if (partial) "DAYP" else span.name
        val model = ProgressModel.build(ScreenTotalSource(data, today, limit), span, offset, today)
        val appearance = Appearance.frozen(0L, cards = 0..0, pages = 1..0)
        val motion = DetailMotion(appearance.reveal(0), appearance.reveal(0), 0)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), LocalMotionEnabled provides true) {
                PushBlockTheme {
                    ProgressDetailContent("Temps d'écran total", model, MetricColors.Screen, { Icon(Icons.Filled.PhoneAndroid, null, tint = it) }, span, {}, {}, {}, {}, {}, motion = motion)
                }
            }
        }
        val n = model.bars.size
        val bigSpan = if (model.gauge != null) PbMotion.GaugeFill else PbMotion.CountUp
        for ((label, t) in listOf("debut" to 0L, "milieu" to 250L, "fin" to 3000L)) {
            appearance.now = t
            rule.waitForIdle()
            val file = "build/docs-ref/mouvement/phase4b/detail_${label0.lowercase()}_${label}_x${sx(scale)}.png"
            rule.onRoot().captureRoboImage(file)
            val ns = nodes()
            val chart = ns.firstOrNull { (it.config.getOrNull(SemanticsProperties.TestTag) ?: "") == "progress_chart" }
            val big = ns.firstOrNull { (it.config.getOrNull(SemanticsProperties.TestTag) ?: "") == "progress_big" }
            val shown = big?.config?.getOrNull(ShownText) ?: ""
            val p = PbMotion.progress(t, 0L, bigSpan, PbMotion.Decelerate)
            val expected = model.bigPartsAt((model.bigNumber * p).roundToLong()).joinToString("") { it.text }
            val gauge = ns.firstOrNull { (it.config.getOrNull(SemanticsProperties.TestTag) ?: "") == "progress_gauge" }
            // Fraction attendue de l'arc à l'image : cible (plafonnée à 1) x avancement GaugeFill (chronologie pure).
            val arc = (model.gauge?.coerceIn(0f, 1f) ?: 0f) * PbMotion.progress(t, 0L, PbMotion.GaugeFill, PbMotion.Decelerate)
            val rise = (0 until n).map { b -> BarsFrame.rise(t, 0L, b, List(n) { 1f }) }
            val c = MetricColors.Screen
            record(
                """{"file":"${File(file).name}","span":"$label0","scale":$scale,"t":$t,"density":3.0,"bg":${hex(PbColors.Background)},"n":$n,""" +
                    """"chart":${chart?.let { rect(it) } ?: "null"},"big":${big?.let { rect(it) } ?: "null"},"gauge":${gauge?.let { rect(it) } ?: "null"},"arc":${f(arc)},"shown":"$shown","expected":"$expected",""" +
                    """"rise":[${rise.joinToString(",") { f(it) }}],"light":${hex(c.light)},"dark":${hex(c.dark)},"track":${hex(c.track)}}""",
            )
        }
    }

    @Test fun jour_x1_0() = run(Span.DAY, 1, 1.0f)
    @Test fun jour_x1_3() = run(Span.DAY, 1, 1.3f)
    @Test fun jour_x1_5() = run(Span.DAY, 1, 1.5f)
    @Test fun jour_x2_0() = run(Span.DAY, 1, 2.0f)
    @Test fun jourPartiel_x1_0() = run(Span.DAY, 1, 1.0f, partial = true)
    @Test fun jourPartiel_x1_3() = run(Span.DAY, 1, 1.3f, partial = true)
    @Test fun jourPartiel_x1_5() = run(Span.DAY, 1, 1.5f, partial = true)
    @Test fun jourPartiel_x2_0() = run(Span.DAY, 1, 2.0f, partial = true)
    @Test fun semaine_x1_3() = run(Span.WEEK, 0, 1.3f)
    @Test fun mois_x1_3() = run(Span.MONTH, 0, 1.3f)
    @Test fun trimestre_x1_3() = run(Span.QUARTER, 0, 1.3f)
    @Test fun annee_x1_3() = run(Span.YEAR, 0, 1.3f)

    companion object {
        private val records = mutableListOf<String>()
        @Synchronized fun record(json: String) { records += json }

        @AfterClass @JvmStatic fun writeJson() {
            File("build/docs-ref/mouvement/phase4b").mkdirs()
            File("build/docs-ref/mouvement/phase4b/mesure_phase4b.json").writeText("[\n${records.joinToString(",\n")}\n]\n")
        }
    }
}
