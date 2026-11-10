package com.pushblock.app.mouvement

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.home.AppRow
import com.pushblock.app.home.HomeTiles
import com.pushblock.app.home.HomeTilesInput
import com.pushblock.app.home.TileUiState
import com.pushblock.app.ui.components.HomeTile
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.screen.PageDims
import com.pushblock.app.ui.theme.PbDims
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
 * Phase 3, avant de toucher au format des durées : tuiles à valeur en durée, à ×1,0 / 1,3 / 1,5 / 2,0, avec la taille de police EFFECTIVE de la valeur
 * (après auto-size, lue dans le résultat de mise en page du texte) et son rapport à la taille maximale. [PHASE] = « avant » puis « apres » (même test,
 * sorties dans `app/build/docs-ref/mouvement/phase3/tuiles_<phase>_x<échelle>.png` et `tuiles_<phase>.json`, copiées dans docs/ref à l'arrêt de phase).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class Phase3TuilesTailleTest {
    @get:Rule val rule = createComposeRule()

    private val min = 60_000L
    private fun input(screen: Long, avg: Long, app: AppRow) =
        HomeTilesInput(screen, 12 * 60 * min, 12 * 60, listOf(app), 0, 2, 2, 0, avg)

    private fun cases(): List<Pair<String, TileUiState>> {
        val app = AppRow("a", "Insta", 2 * min, 60 * min, false, jokerTotalMs = 5 * min)
        return listOf(
            "ecran_45" to HomeTiles.screenToday(input(45 * min, 90 * min, app)),
            "ecran_1h58" to HomeTiles.screenToday(input(118 * min, 90 * min, app)),
            "ecran_10h58" to HomeTiles.screenToday(input(658 * min, 90 * min, app)),
            "moyenne_1h33" to HomeTiles.averageScreen(input(60 * min, 93 * min, app)),
            "appli_58" to HomeTiles.blockedApp(input(60 * min, 90 * min, app)),
            "jokers_2" to HomeTiles.jokers(input(60 * min, 90 * min, app)),
        )
    }

    private fun run(scale: Float) {
        val list = cases()
        var maxSp = 0f
        var maxLine = 0f
        var maxLabelSp = 0f
        var maxLabelLine = 0f
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), LocalMotionEnabled provides false) {
                PushBlockTheme {
                    val dims = PageDims.of(448.dp - PbDims.ScreenMargin * 2)
                    // Référence : hauteur de ligne de la police à la taille MAXIMALE (0,293 h) ; l'auto-size n'expose pas la taille choisie.
                    val tm = androidx.compose.ui.text.rememberTextMeasurer()
                    val density = LocalDensity.current
                    maxSp = dims.tile.value * 0.293f / scale
                    val ref = tm.measure("0", androidx.compose.ui.text.TextStyle(fontFamily = com.pushblock.app.ui.theme.HealthValue, fontSize = with(density) { (dims.tile * 0.293f).toSp() }, fontFeatureSettings = com.pushblock.app.ui.theme.TNUM))
                    maxLine = ref.getLineBottom(0) - ref.getLineTop(0)
                    maxLabelSp = dims.tile.value * 0.187f / scale
                    val refLabel = tm.measure("0", androidx.compose.ui.text.TextStyle(fontFamily = com.pushblock.app.ui.theme.HealthLabel, fontSize = with(density) { (dims.tile * 0.187f).toSp() }, fontFeatureSettings = com.pushblock.app.ui.theme.TNUM))
                    maxLabelLine = refLabel.getLineBottom(0) - refLabel.getLineTop(0)
                    Column(Modifier.padding(8.dp)) {
                        list.forEach { (_, tile) ->
                            HomeTile(tile, Modifier.size(dims.ring, dims.tile))
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        val sx = scale.toString().replace('.', '_')
        rule.onRoot().captureRoboImage("build/docs-ref/mouvement/phase3/tuiles_${PHASE}_x$sx.png")
        // Chaque tuile : texte de la valeur puis libellé (ordre de composition).
        val nodes = rule.onAllNodes(SemanticsMatcher("texte") { it.config.getOrNull(SemanticsActions.GetTextLayoutResult) != null }, useUnmergedTree = true).fetchSemanticsNodes()
        for ((i, name) in list.map { it.first }.withIndex()) {
            val valueNode = nodes[i * 2]
            val results = mutableListOf<TextLayoutResult>()
            valueNode.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
            val r = results.first()
            val text = valueNode.config[SemanticsProperties.Text].joinToString("") { it.text }
            val labelNode = nodes[i * 2 + 1]
            val lr = mutableListOf<TextLayoutResult>()
            labelNode.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(lr)
            val l = lr.first()
            val labelText = labelNode.config[SemanticsProperties.Text].joinToString("") { it.text }
            val f = { v: Float -> "%.2f".format(java.util.Locale.ROOT, v) }
            val overlap = valueNode.boundsInRoot.bottom - labelNode.boundsInRoot.top
            record(
                """{"phase":"$PHASE","scale":$scale,"case":"$name","text":"$text","sp":${f(maxSp * (r.getLineBottom(0) - r.getLineTop(0)) / maxLine)},"maxSp":${f(maxSp)},"lines":${r.lineCount},""" +
                    """"label":"$labelText","labelSp":${f(maxLabelSp * (l.getLineBottom(0) - l.getLineTop(0)) / maxLabelLine)},"labelMaxSp":${f(maxLabelSp)},""" +
                    """"valueBox":[${valueNode.boundsInRoot.top.toInt()},${valueNode.boundsInRoot.bottom.toInt()}],"labelBox":[${labelNode.boundsInRoot.top.toInt()},${labelNode.boundsInRoot.bottom.toInt()}],"boxOverlapPx":${overlap.toInt()}}""",
            )
        }
    }

    @Test fun x1_0() = run(1.0f)
    @Test fun x1_3() = run(1.3f)
    @Test fun x1_5() = run(1.5f)
    @Test fun x2_0() = run(2.0f)

    companion object {
        const val PHASE = "etiquettes_apres"
        private val records = mutableListOf<String>()
        @Synchronized fun record(json: String) { records += json }

        @AfterClass @JvmStatic fun writeJson() {
            File("build/docs-ref/mouvement/phase3").mkdirs()
            File("build/docs-ref/mouvement/phase3/tuiles_$PHASE.json").writeText("[\n${records.joinToString(",\n")}\n]\n")
        }
    }
}
