package com.pushblock.app.horloge

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.progress.ProgressMetricKey
import com.pushblock.app.progress.ProgressMetrics
import com.pushblock.app.progress.ProgressModel
import com.pushblock.app.progress.MetricInputs
import com.pushblock.app.progress.Span
import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.FrozenDay
import com.pushblock.app.stats.StatsData
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.MetricColors
import com.pushblock.app.ui.screen.ProgressDetailContent
import com.pushblock.app.ui.theme.PushBlockTheme
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Correction de la 4b (19/11) : détail Série, vue J, d'un jour raté parce que PushBlock était désactivé ([com.pushblock.app.home.DayFailure.NotMonitored]).
 * Vrai écran ([ProgressDetailContent]), animations supprimées, 448 dp de large (Pixel 8 Pro), haut de 2 000 dp (toute la liste visible à ×2,0).
 * - mardi 17/11 (clos, coupure de 27 min) aux 4 échelles : phrase « Jour non validé : PushBlock était désactivé. », condition « PushBlock activé » rouge ;
 * - aujourd'hui mercredi 18/11 (coupure de 20 min ET Instagram au-delà de sa limite) à ×1,3 : phrase à deux causes ;
 * - lundi 16/11 (validé) à ×1,3 : pas de condition « PushBlock activé ».
 * Aucun texte coupé ni chevauchant. Sorties : `app/build/horloge/phase4b_serie/` (captures et `mesures.tsv`).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h2000dp-xxhdpi")
class Phase4bSerieDesactiveCaptureTest {
    @get:Rule val rule = createComposeRule()
    private val out = File("build/horloge/phase4b_serie").also { it.mkdirs() }

    private companion object {
        const val MIN = 60_000L
        const val IG = "com.instagram.android"
        val TODAY: Long = LocalDate.of(2026, 11, 18).toEpochDay()
        val LIMITS = mapOf(IG to 60 * MIN)

        fun ok(used: Long) = DayStats(usageMs = used, perApp = mapOf(IG to used), frozen = FrozenDay(180 * MIN, LIMITS, 50, true))

        /** 11/11 à 16/11 validés ; 17/11 coupure de 27 min (sous la limite) ; aujourd'hui coupure de 20 min et Instagram à 72 min. */
        val inputs = MetricInputs(
            StatsData(
                (TODAY - 7 until TODAY - 1).associateWith { ok(30 * MIN) } +
                    mapOf(
                        TODAY - 1 to DayStats(usageMs = 20 * MIN, perApp = mapOf(IG to 20 * MIN), unmonitoredMs = 27 * MIN, frozen = FrozenDay(180 * MIN, LIMITS, 50, false)),
                        TODAY to DayStats(usageMs = 72 * MIN, perApp = mapOf(IG to 72 * MIN), unmonitoredMs = 20 * MIN),
                    ),
            ),
            TODAY, 180 * MIN, 50, LIMITS, false, 5, ZoneOffset.UTC,
        )
    }

    private var offset by mutableStateOf(1)
    private val scale = mutableFloatStateOf(1f)

    private fun model(offset: Int) =
        ProgressModel.build(ProgressMetrics.resolve(ProgressMetricKey.STREAK, inputs).source, Span.DAY, offset, TODAY)

    private fun capture(name: String, rows: MutableList<String>): List<Mesure> {
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("${out.path}/$name.png")
        val m = MesureTextes.mesurer(rule)
        m.forEach {
            rows += "$name\t${it.text}\t${it.lines}\t${"%.0f".format(it.left)}\t${"%.0f".format(it.top)}\t${"%.0f".format(it.right)}\t${"%.0f".format(it.bottom)}\t${it.flags.joinToString(",")}"
        }
        return m
    }

    @Test fun detail_serie_jour_pushblock_desactive() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale.floatValue), LocalMotionEnabled provides false) {
                PushBlockTheme {
                    ProgressDetailContent(
                        "Série", model(offset), MetricColors.Streak, { Icon(Icons.Filled.LocalFireDepartment, null, tint = it) }, Span.DAY, {}, {}, {}, {}, {},
                    )
                }
            }
        }
        val rows = mutableListOf("capture\ttexte\tlignes\tgauche_px\thaut_px\tdroite_px\tbas_px\tdrapeaux")
        val problems = mutableListOf<String>()
        fun sx(s: Float) = s.toString().replace('.', '_')

        // Mardi 17/11, aux quatre échelles.
        for (s in listOf(1.0f, 1.3f, 1.5f, 2.0f)) {
            scale.floatValue = s; offset = 1
            val m = capture("serie_mardi_desactive_x${sx(s)}", rows)
            val texts = m.map { it.text }
            assertTrue("×$s : phrase : $texts", texts.any { it == "Jour non validé : PushBlock était désactivé. Record : 6 jours." })
            // « 6 jours » jamais coupé entre le nombre et le mot.
            val phrase = m.first { it.text.startsWith("Jour non validé") }
            val k = phrase.layout.layoutInput.text.text.lastIndexOf("6 jours")
            assertEquals("×$s : « 6 jours » sur deux lignes", MesureTextes.lineOf(phrase, k), MesureTextes.lineOf(phrase, k + 2))
            assertTrue("×$s : condition « PushBlock activé » : $texts", texts.contains("PushBlock activé") && texts.contains("Désactivé"))
            problems += m.filter { it.flags.isNotEmpty() }.map { "×$s «${it.text}» : ${it.flags}" }
        }
        // Aujourd'hui, deux causes, et un jour validé (témoin), à ×1,3.
        scale.floatValue = 1.3f
        offset = 0
        val today = capture("serie_aujourdhui_desactive_x1_3", rows).map { it.text }
        assertTrue(
            "aujourd'hui : phrase : $today",
            today.any { it == "PushBlock a été désactivé aujourd'hui et Instagram a dépassé sa limite : ta série est interrompue. Record : 6 jours." },
        )
        assertTrue("aujourd'hui : condition : $today", today.contains("PushBlock activé"))
        offset = 2
        val valid = capture("serie_lundi_valide_x1_3", rows).map { it.text }
        assertTrue("lundi validé : pas de condition « PushBlock activé » : $valid", !valid.contains("PushBlock activé"))
        File(out, "mesures.tsv").writeText(rows.joinToString("\n") + "\n")
        assertEquals("textes coupés ou chevauchants", emptyList<String>(), problems)
    }
}
