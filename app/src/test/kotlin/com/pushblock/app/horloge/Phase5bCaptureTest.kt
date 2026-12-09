package com.pushblock.app.horloge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.pushblock.app.home.AppRow
import com.pushblock.app.home.HomeTiles
import com.pushblock.app.home.HomeTilesInput
import com.pushblock.app.mouvement.ResultParams
import com.pushblock.app.mouvement.ResultView
import com.pushblock.app.mouvement.XpPos
import com.pushblock.app.ui.components.HomeTile
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.screen.AppPickerSheet
import com.pushblock.app.ui.screen.FreeChallengeResultScreen
import com.pushblock.app.ui.screen.FreeChallengeSheet
import com.pushblock.app.ui.screen.PageDims
import com.pushblock.app.ui.screen.TimeLeftCard
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbDims
import com.pushblock.app.ui.theme.PushBlockTheme
import java.io.File
import org.junit.AfterClass
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Phase 5b (PLAN_horloge_serie.md §17.6) : carte « Temps restant » avec supplément (« 25 min / 40 min », pastille « +20 min »), tuile d'appli (« 25 min » + « +20 »),
 * feuille « Défi libre », « Où mettre ton temps ? » et écran de fin, aux échelles 1,0 / 1,3 / 1,5 / 2,0, animations coupées. Captures et mesures (chaque texte et
 * chaque pastille : boîte en px, lignes, défauts) dans `app/build/horloge/phase5b/`. Aucun texte coupé ni chevauchant, à aucune échelle.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class Phase5bCaptureTest {
    companion object {
        val SCALES = listOf(1.0f, 1.3f, 1.5f, 2.0f)
        private val rows = java.util.Collections.synchronizedList(mutableListOf<String>())
        private val out = File("build/horloge/phase5b").also { it.mkdirs() }

        @AfterClass @JvmStatic fun write() {
            File(out, "mesures.tsv").writeText("écran\téchelle\télément\ttexte\tlignes\tgauche_px\thaut_px\tdroite_px\tbas_px\tdrapeaux\n" + rows.sorted().joinToString("\n") + "\n")
        }
    }

    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @org.junit.After fun resetDialogScale() = com.pushblock.app.typographie.DialogFontScale.apply(rule.activity, 1f)
    private val scale = mutableFloatStateOf(1f)
    private val min = 60_000L

    private val apps = listOf(
        AppRow("com.instagram.android", "Instagram", 15 * min, 40 * min, false, bonusMs = 20 * min),
        AppRow("com.google.android.youtube", "YouTube", 10 * min, 30 * min, false),
        AppRow("com.zhiliaoapp.musically", "TikTok", 35 * min, 35 * min, true, bonusMs = 5 * min),
    )

    private fun sx(s: Float) = s.toString().replace('.', '_')

    /** Pose [content] une fois, puis capture et mesure aux 4 échelles ; renvoie les défauts par échelle. */
    private fun capture(name: String, content: @Composable () -> Unit): Map<Float, List<String>> {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale.floatValue), LocalMotionEnabled provides false) {
                PushBlockTheme { content() }
            }
        }
        val problems = mutableMapOf<Float, List<String>>()
        for (s in SCALES) {
            scale.floatValue = s
            // Feuilles (fenêtre Dialog du ModalBottomSheet) : leur fenêtre suit aussi l'échelle (5b bis : avant, ×1,0 aux 4 échelles).
            com.pushblock.app.typographie.DialogFontScale.apply(rule.activity, s)
            rule.waitForIdle()
            rule.mainClock.advanceTimeBy(1_500, ignoreFrameDuration = true)
            captureScreenRoboImage("${out.path}/${name}_x${sx(s)}.png")
            val m = MesureTextes.mesurer(rule)
            m.forEach {
                rows += "$name\t×$s\ttexte\t${it.text}\t${it.lines}\t${"%.0f".format(it.left)}\t${"%.0f".format(it.top)}\t${"%.0f".format(it.right)}\t${"%.0f".format(it.bottom)}\t${it.flags.joinToString(",")}"
            }
            for (tag in listOf("bonus_pill", "progress_bar")) {
                rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().forEach { n ->
                    val b = n.boundsInRoot
                    rows += "$name\t×$s\t$tag\t\t\t${"%.0f".format(b.left)}\t${"%.0f".format(b.top)}\t${"%.0f".format(b.right)}\t${"%.0f".format(b.bottom)}\t"
                }
            }
            problems[s] = m.filter { it.flags.isNotEmpty() }.map { "«${it.text}» : ${it.flags}" } + previewBreaks()
        }
        return problems
    }

    /**
     * « Limite du jour : 40 min → 1 h » (5b bis, 09/12) : ce qui suit « Limite du jour : » (avant → après) ne se coupe jamais à l'intérieur ; il passe EN
     * ENTIER à la ligne s'il ne tient pas. Renvoie les coupures fautives (ligne qui finit après le début de la valeur, sans la finir).
     */
    private fun previewBreaks(): List<String> {
        return rule.onAllNodes(androidx.compose.ui.test.hasText("Limite du jour", substring = true), useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { n ->
            val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            n.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            val r = results.firstOrNull() ?: return@mapNotNull null
            val txt = r.layoutInput.text.text
            // Début de la valeur : après « : » (espace avant les deux-points normale ou insécable).
            val start = txt.indexOf(": ", txt.indexOf("Limite du jour")) + 2
            val inside = (0 until r.lineCount - 1).map { r.getLineEnd(it) }.filter { it > start && it < txt.length }
            if (inside.isEmpty()) null else "«${txt.replace(' ', ' ')}» coupée dans la valeur à ${inside.map { txt.substring(start, it).trim() }}"
        }
    }

    private fun assertClean(problems: Map<Float, List<String>>) {
        for ((s, p) in problems) assertTrue("×$s : textes coupés ou chevauchants : $p", p.isEmpty())
    }

    @Test fun carte_temps_restant_avec_supplement() = assertClean(capture("carte_temps_restant") {
        Box(Modifier.fillMaxSize().background(PbColors.Background).padding(horizontal = PbDims.ScreenMargin)) { TimeLeftCard(apps) }
    })

    @Test fun tuile_d_appli_avec_supplement() = assertClean(capture("tuile_appli") {
        val input = HomeTilesInput(0L, 0L, 600, listOf(apps[0]), 0, 0, 0, 0, 0L)
        BoxWithConstraints(Modifier.fillMaxSize().background(PbColors.Background).padding(horizontal = PbDims.ScreenMargin)) {
            val dims = PageDims.of(maxWidth)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HomeTile(HomeTiles.blockedApp(input), Modifier.width(dims.ring).height(dims.tile))
                // Témoin sans supplément (même appli, limite 20 min).
                HomeTile(HomeTiles.blockedApp(input.copy(apps = listOf(AppRow("com.instagram.android", "Instagram", 15 * min, 20 * min, false)))), Modifier.width(dims.ring).height(dims.tile))
            }
        }
    })

    /** Empreinte : les 4 captures d'une feuille sont toutes différentes (5b bis : avant, la fenêtre Dialog restait à ×1,0, PNG identiques octet pour octet). */
    private fun assertScalesDiffer(name: String) {
        val prints = SCALES.associateWith { s -> java.security.MessageDigest.getInstance("SHA-256").digest(File(out, "${name}_x${sx(s)}.png").readBytes()).joinToString("") { "%02x".format(it) } }
        assertTrue("$name : captures identiques entre échelles : $prints", prints.values.toSet().size == SCALES.size)
    }

    @Test fun feuille_defi_libre() {
        assertClean(capture("feuille_defi_libre") { FreeChallengeSheet(earnedTodayMs = 5 * min, onPick = {}, onDismiss = {}) })
        assertScalesDiffer("feuille_defi_libre")
    }

    @Test fun choix_de_l_appli() {
        assertClean(capture("choix_appli") {
            AppPickerSheet(
                listOf("com.instagram.android" to 25 * min, "com.google.android.youtube" to 20 * min, "com.zhiliaoapp.musically" to 0L), onPick = {},
                blocked = setOf("com.zhiliaoapp.musically"), gainMs = 20 * min,
                dayLimits = mapOf("com.instagram.android" to 40 * min, "com.google.android.youtube" to 30 * min, "com.zhiliaoapp.musically" to 35 * min),
            )
        })
        assertScalesDiffer("choix_appli")
    }

    @Test fun ecran_de_fin() = assertClean(capture("ecran_de_fin") {
        FreeChallengeResultScreen(ResultView(ResultParams(XpPos(3, 10), XpPos(3, 50), 20, 30, false), "Instagram", null, null), onDone = {})
    })
}
