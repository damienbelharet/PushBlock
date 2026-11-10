package com.pushblock.app.mouvement

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.journey.ParcoursText
import com.pushblock.app.parcours.xpAt
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.RankBarStyle
import com.pushblock.app.ui.components.RankXpBar
import com.pushblock.app.ui.components.rankColor
import com.pushblock.app.ui.screen.ProgressCard
import com.pushblock.app.ui.theme.HealthBody
import com.pushblock.app.ui.theme.HealthListValue
import com.pushblock.app.ui.theme.ParcoursDims
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.xp.Rank
import com.pushblock.app.xp.RankColors
import com.pushblock.app.xp.XpState
import java.io.File
import org.junit.AfterClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Point de design (à choisir, NON appliqué) : la carte de progression du Parcours garde le bleu XP fixe alors que sa barre prend la couleur du rang.
 * Deux variantes côte à côte à ×1,3 : ACTUELLE (fond #284777, textes bleu clair) et TEINTÉE PAR LE RANG (fond = couleur du rang à 16 % sur le fond de
 * l'appli, comme la puce de rareté ; textes = couleur du rang mélangée à du blanc). Contraste des textes mesuré sur les PIXELS par
 * `docs/ref/tools/measure_carte_rang.py`. Captures dans docs/ref/mouvement/carte_rang/. Écran de 800 × 780 dp pour que chaque carte ait sa largeur réelle.
 * À Gigachad l'appli n'a PAS de carte de progression (le chemin s'arrête à la finale) : cas hypothétique, carte montrée « telle qu'elle serait ».
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w800dp-h1100dp-xxhdpi")
class CarteRangCaptureTest {
    @get:Rule val rule = createComposeRule()
    private val out = "build/docs-ref/mouvement/carte_rang" // jamais docs/ref : les références n'y sont copiées qu'à un arrêt de phase
    private val scale = 1.3f
    private val s = 448f / ParcoursDims.REF_WIDTH

    private data class Case(val rank: Rank, val level: Int, val into: Int)
    private val cases = listOf(
        Case(Rank.DOOMSCROLLER, 2, 30), Case(Rank.PNJ, 4, 60), Case(Rank.ATHLETE, 12, 100), Case(Rank.LEGENDE, 44, 500), Case(Rank.GIGACHAD, 50, 600),
    )

    /** Teinte du fond : couleur du rang à 16 % sur le fond de l'appli (prisme : les quatre arrêts en dégradé horizontal, chacun à 16 %). */
    private fun tintStops(rank: Rank): List<Color> =
        (if (rank.isPrism) RankColors.PRISM.toList() else listOf(rank.colorArgb)).map { Color(RankColors.over(it, 0.16f, 0xFF131314)) }

    private fun background(rank: Rank): Brush = tintStops(rank).let { if (it.size == 1) SolidColor(it[0]) else Brush.horizontalGradient(it) }

    /** Texte principal : la couleur du rang très éclaircie ; texte secondaire : moins. Le prisme prend sa teinte moyenne (#CDB4FF). */
    private fun hue(rank: Rank): Long = if (rank.isPrism) RankColors.PRISM[1] else rank.colorArgb
    private fun titleColor(rank: Rank) = Color(RankColors.mix(hue(rank), 0xFFFFFFFF, 0.80f))
    private fun secondaryColor(rank: Rank) = Color(RankColors.mix(hue(rank), 0xFFFFFFFF, 0.60f))

    /** Copie fidèle de l'ANCIENNE carte (bleu XP fixe), conservée ici pour la comparaison depuis que la vraie carte est teintée (legacy = true). */
    @Composable
    private fun TintedCard(c: Case, xp: XpState, legacy: Boolean = false) {
        val fill = com.pushblock.app.mouvement.XpFillFrame.posed(xp)
        val prefix = if (legacy) "cur" else "tint"
        val titleCol = if (legacy) PbColors.OnXpContainer else titleColor(c.rank)
        val secondCol = if (legacy) PbColors.OnXpContainer.copy(alpha = 0.8f) else secondaryColor(c.rank)
        Column(
            Modifier.fillMaxWidth().heightIn(min = ParcoursDims.ProgressHeight * s).clip(RoundedCornerShape(ParcoursDims.BigRadius * s))
                .background(if (legacy) SolidColor(PbColors.XpContainer) else background(c.rank))
                .padding(horizontal = 20.dp * s, vertical = 18.dp * s),
            verticalArrangement = Arrangement.spacedBy(10.dp * s),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                Text(
                    ParcoursText.progressTitle(c.level), Modifier.weight(1f).testTag("${prefix}_title:${c.rank.name}"), fontFamily = HealthListValue, fontSize = 18.sp, lineHeight = 22.sp,
                    color = titleCol, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text("${fill.percent} %", Modifier.testTag("${prefix}_percent:${c.rank.name}"), fontFamily = HealthListValue, fontSize = 15.sp, lineHeight = 20.sp, color = titleCol, maxLines = 1)
            }
            RankXpBar(fill, ParcoursDims.ProgressBar * s, Color.Black.copy(alpha = 0.28f))
            Text(
                "Encore ${ParcoursText.xpText(fill.remaining)} XP", Modifier.testTag("${prefix}_remaining:${c.rank.name}"), fontFamily = HealthBody, fontSize = 14.sp, lineHeight = 18.sp,
                color = secondCol, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }

    private fun show(list: List<Case>, name: String) {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), LocalMotionEnabled provides false) {
                PushBlockTheme {
                    Column(Modifier.fillMaxSize().background(PbColors.Background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text("Ancienne (bleu XP fixe)", Modifier.weight(1f), color = PbColors.TextSecondary, fontSize = 14.sp)
                            Text("Carte du Parcours (teintée par le rang, retenue)", Modifier.weight(1f), color = PbColors.TextSecondary, fontSize = 14.sp)
                        }
                        list.forEach { c ->
                            val xp = xpAt(c.level, c.into)
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Column(Modifier.weight(1f)) { TintedCard(c, xp, legacy = true) }
                                // La vraie carte du Parcours (désormais teintée par le rang) : elle doit être identique à la copie « teintée » ci-dessus.
                                Column(Modifier.weight(1f)) { ProgressCard(c.level, xp, s, com.pushblock.app.mouvement.XpFillFrame.posed(xp)) }
                            }
                            Text("${c.rank.title} · niveau ${c.level}", color = PbColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.width(300.dp))
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/$name.png")
        // Boîtes des textes (px) et couleurs prévues, pour le script de contraste.
        fun rect(tag: String) = rule.onAllNodes(SemanticsMatcher("tag $tag") { it.config.getOrNull(SemanticsProperties.TestTag) == tag }, useUnmergedTree = true)
            .fetchSemanticsNodes().first().boundsInRoot.let { "[${it.left.toInt()},${it.top.toInt()},${it.right.toInt()},${it.bottom.toInt()}]" }
        val items = list.flatMap { c ->
            // Gauche : ancienne carte (copie) ; droite : la VRAIE carte du Parcours (tags de l'appli), mesurée sur ses pixels.
            listOf(
                """{"variant":"actuelle","rank":"${c.rank.name}","text":"titre","rect":${rect("cur_title:${c.rank.name}")}}""",
                """{"variant":"actuelle","rank":"${c.rank.name}","text":"reste","rect":${rect("cur_remaining:${c.rank.name}")}}""",
                """{"variant":"teintée","rank":"${c.rank.name}","text":"titre","rect":${rect("parcours_title:progress:${c.level}")}}""",
                """{"variant":"teintée","rank":"${c.rank.name}","text":"reste","rect":${rect("parcours_line:progress:${c.level}")}}""",
            )
        }
        record("""{"file":"$name.png","items":[${items.joinToString(",")}]}""")
    }

    @Test fun comparison() = show(cases, "comparaison_x1_3")
    @Test fun doomscroller() = show(listOf(cases[0]), "carte_doomscroller_x1_3")
    @Test fun pnj() = show(listOf(cases[1]), "carte_pnj_x1_3")
    @Test fun athlete() = show(listOf(cases[2]), "carte_athlete_x1_3")
    @Test fun legende() = show(listOf(cases[3]), "carte_legende_x1_3")
    @Test fun gigachad() = show(listOf(cases[4]), "carte_gigachad_x1_3")

    companion object {
        private val records = mutableListOf<String>()
        @Synchronized fun record(json: String) { records += json }

        @AfterClass @JvmStatic fun writeJson() {
            File("build/docs-ref/mouvement/carte_rang").mkdirs()
            File("build/docs-ref/mouvement/carte_rang/mesure_carte.json").writeText("[\n${records.joinToString(",\n")}\n]\n")
        }
    }
}
