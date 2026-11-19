package com.pushblock.app.mouvement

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
import com.pushblock.app.progress.HubValue
import com.pushblock.app.progress.ProgressMetrics
import com.pushblock.app.ui.components.Appearance
import com.pushblock.app.ui.components.LocalAppearance
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.MetricColors
import com.pushblock.app.ui.components.ShownText
import com.pushblock.app.ui.screen.ProgressHubBody
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbMotion
import com.pushblock.app.ui.theme.PushBlockTheme
import java.io.File
import kotlin.math.roundToInt
import org.junit.AfterClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Phase 4a : captures Roborazzi à horloge FIGÉE (début, milieu, fin) du hub Progrès à ×1,0 / 1,3 / 1,5 / 2,0 (une capture par instant et par échelle). Écrit
 * `mesure_phase4a.json` (cadres des mini-graphiques et des valeurs, texte affiché et attendu à l'image, avancement attendu de chaque barre calculé par la
 * chronologie PURE) pour `docs/ref/tools/measure_progres.py`. Sorties dans `app/build/docs-ref/mouvement/phase4a`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class Phase4aCaptureTest {
    @get:Rule val rule = createComposeRule()

    private fun sx(s: Float) = s.toString().replace('.', '_')
    private fun hex(c: Color) = "\"#%08X\"".format(c.toArgb())
    private fun f(v: Float) = "%.5f".format(java.util.Locale.ROOT, v)
    private fun nodes(): List<SemanticsNode> = rule.onAllNodes(SemanticsMatcher("tous") { true }, useUnmergedTree = true).fetchSemanticsNodes()
    private fun rect(n: SemanticsNode) = n.boundsInRoot.let { "[${it.left.toInt()},${it.top.toInt()},${it.right.toInt()},${it.bottom.toInt()}]" }

    private fun run(scale: Float) {
        dateExecution("Phase4aCaptureTest")
        // Jours de [HubFixtures] décalés sur une date FIXE (indépendante de la date d'exécution), fuseau fixe.
        val base = HubFixtures.inputs()
        val inputs = base.copy(
            stats = base.stats.copy(days = base.stats.days.mapKeys { it.key - base.today + FIXED_DAY }), today = FIXED_DAY, zone = java.time.ZoneOffset.UTC,
        )
        val keys = ProgressMetrics.screenKeys(inputs) + ProgressMetrics.activityKeys
        val metrics = keys.map { ProgressMetrics.resolve(it, inputs) }
        val values = metrics.map { m ->
            val src = m.source
            HubValue.of(src, src.value(inputs.today), src.firstDay != null && src.firstDay!! <= inputs.today, inputs.streak)
        }
        val appearance = Appearance.frozen(0L)
        rule.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, scale), LocalMotionEnabled provides true, LocalAppearance provides appearance,
            ) { PushBlockTheme { ProgressHubBody(inputs, appearance, { _, _ -> }, {}) } }
        }
        for ((label, t) in listOf("debut" to 0L, "milieu" to 100L, "fin" to 3000L)) {
            appearance.now = t
            rule.waitForIdle()
            val file = "build/docs-ref/mouvement/phase4a/hub_${label}_x${sx(scale)}.png"
            rule.onRoot().captureRoboImage(file)
            val ns = nodes()
            val bars = ns.filter { (it.config.getOrNull(SemanticsProperties.TestTag) ?: "") == "hub_minibars" }
            val vals = ns.filter { it.config.contains(ShownText) }
            val cards = metrics.indices.joinToString(",") { i ->
                val start = HomeCascade.cardDelay(i).toLong()
                val colors = MetricColors.of(metrics[i].palette)
                val rise = (0 until 7).map { b -> BarsFrame.rise(t, start, b, List(7) { 1f }) }
                val vp = PbMotion.progress(t, start, PbMotion.CountUp, PbMotion.Decelerate)
                val expectedText = values[i].text((vp * values[i].number).roundToInt())
                val barRect = bars.getOrNull(i)?.let { rect(it) } ?: "null"
                val valRect = vals.getOrNull(i)?.let { rect(it) } ?: "null"
                val shownText = vals.getOrNull(i)?.config?.get(ShownText) ?: ""
                """{"key":"${keys[i]}","start":$start,"bars":$barRect,"value":$valRect,"shown":"$shownText","expected":"$expectedText","rise":[${rise.joinToString(",") { f(it) }}],""" +
                    """"light":${hex(colors.light)},"dark":${hex(colors.dark)},"track":${hex(colors.track)}}"""
            }
            record("""{"file":"${File(file).name}","scale":$scale,"t":$t,"density":3.0,"card":${hex(PbColors.Card)},"cards":[$cards]}""")
        }
    }

    @Test fun x1_0() = run(1.0f)
    @Test fun x1_3() = run(1.3f)
    @Test fun x1_5() = run(1.5f)
    @Test fun x2_0() = run(2.0f)

    companion object {
        /** Mercredi 18 novembre 2026 : mêmes captures quel que soit le jour où le test tourne. */
        val FIXED_DAY: Long = java.time.LocalDate.of(2026, 11, 18).toEpochDay()

        /**
         * Note la date système vue par la JVM de test (`app/build/tmp/phase4_dates_execution.txt`) : sert seulement à prouver que deux
         * exécutions à des dates différentes donnent les mêmes captures. Ne change rien aux captures.
         */
        fun dateExecution(test: String) {
            File("build/tmp").mkdirs()
            File("build/tmp/phase4_dates_execution.txt").appendText("$test\t${java.time.LocalDate.now()}\t${java.time.ZoneId.systemDefault()}\n")
        }

        private val records = mutableListOf<String>()
        @Synchronized fun record(json: String) { records += json }

        @AfterClass @JvmStatic fun writeJson() {
            File("build/docs-ref/mouvement/phase4a").mkdirs()
            File("build/docs-ref/mouvement/phase4a/mesure_phase4a.json").writeText("[\n${records.joinToString(",\n")}\n]\n")
        }
    }
}
