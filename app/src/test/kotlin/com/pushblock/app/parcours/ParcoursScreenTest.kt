package com.pushblock.app.parcours

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.journey.JourneyDates
import com.pushblock.app.journey.ParcoursRows
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.screen.ParcoursScreenContent
import com.pushblock.app.ui.theme.ParcoursDims
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.xp.XpState
import java.io.File
import java.time.LocalDate
import javax.imageio.ImageIO
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Onglet Parcours « voie à rail » rendu en JVM (Robolectric, rendu natif) sur 448 × 997 dp à 3 px/dp (le Pixel 8 Pro) aux échelles de police
 * 1,0 / 1,3 / 1,5 / 2,0 : captures dans `app/build/outputs/roborazzi/parcours/` et assertions chiffrées (rien ne se coupe, géométrie de la
 * maquette, repère, rail, centrage, sémantique TalkBack).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class ParcoursScreenTest {
    @get:Rule val rule = createComposeRule()

    private val oct30 = LocalDate.of(2026, 10, 30).toEpochDay()
    private val oct29 = LocalDate.of(2026, 10, 29).toEpochDay()
    private val level7 = xpAt(7, into = 65, levelDays = (2..7).associateWith { if (it >= 6) oct30 else oct29 })
    private val level10 = xpAt(10, into = 40, levelDays = (2..10).associateWith { oct29 })
    private val fontScaleState = mutableFloatStateOf(1f)

    private val xpState = mutableStateOf(level7)
    private var contentSet = false

    /** Affiche l'écran ; rappelé dans le même test, il met seulement à jour le niveau et l'échelle de police (le contenu ne se pose qu'une fois). */
    private fun show(xp: XpState, fontScale: Float, motion: Boolean = false) {
        fontScaleState.floatValue = fontScale
        xpState.value = xp
        if (!contentSet) {
            contentSet = true
            rule.setContent {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScaleState.floatValue), LocalMotionEnabled provides motion) {
                    PushBlockTheme { ParcoursScreenContent(xpState.value, onSelect = {}, Modifier.fillMaxSize()) }
                }
            }
        }
        rule.waitForIdle()
    }

    private val density get() = rule.density.density
    private val s get() = 448f / ParcoursDims.REF_WIDTH

    private fun nodes(prefix: String, unmerged: Boolean = true): List<SemanticsNode> =
        rule.onAllNodes(
            SemanticsMatcher("tag $prefix*") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefix) == true }, useUnmergedTree = unmerged,
        ).fetchSemanticsNodes()

    private fun one(tag: String, unmerged: Boolean = false) = nodes(tag, unmerged).single()
    private fun tag(n: SemanticsNode) = n.config[SemanticsProperties.TestTag]

    /** Cadre réel (`boundsInRoot` est rogné à la zone visible, faux pour une ligne à moitié sortie). */
    private fun frame(n: SemanticsNode) = Rect(n.positionInRoot, Size(n.size.width.toFloat(), n.size.height.toFloat()))

    private fun textOf(n: SemanticsNode) = n.config[SemanticsProperties.Text].single().text

    private fun layout(n: SemanticsNode): TextLayoutResult {
        val out = mutableListOf<TextLayoutResult>()
        n.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(out)
        return out[0]
    }

    /** Texte sur plus de 2 lignes, ou tronqué par des points de suspension. */
    private fun truncated(l: TextLayoutResult) = l.lineCount > 2 || (0 until l.lineCount).any { l.isLineEllipsized(it) }

    private fun capture(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/parcours/$name.png")

    private fun scaleName(f: Float) = f.toString().replace('.', '_')

    private fun pixel(img: java.awt.image.BufferedImage, x: Float, y: Float): IntArray {
        val p = img.getRGB(x.toInt().coerceIn(0, img.width - 1), y.toInt().coerceIn(0, img.height - 1))
        return intArrayOf((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF)
    }

    private fun near(c: IntArray, r: Int, g: Int, b: Int, tol: Int = 14) = abs(c[0] - r) + abs(c[1] - g) + abs(c[2] - b) <= tol

    // --- rien ne se coupe, géométrie de la maquette, à toutes les échelles ---

    private fun checkFit(fontScale: Float, xp: XpState, name: String) {
        show(xp, fontScale)
        capture("${name}_x${scaleName(fontScale)}")
        val texts = nodes("parcours_title:") + nodes("parcours_line:") + nodes("parcours_header_name") + nodes("parcours_header_xp") + nodes("parcours_header_level")
        assertTrue("aucun texte affiché", texts.size >= 6)
        val bad = texts.filter { truncated(layout(it)) }.map { "${tag(it)}[${layout(it).lineCount} lignes]" }
        assertTrue("textes sur plus de 2 lignes ou coupés à ×$fontScale : $bad", bad.isEmpty())
        val list = frame(one("parcours_list"))
        val left = ParcoursDims.CardLeft.value * s * density
        val right = (ParcoursDims.REF_WIDTH - ParcoursDims.SideMargin.value) * s * density
        nodes("parcours_row:", unmerged = false).forEach { row ->
            val f = frame(row)
            val key = tag(row).removePrefix("parcours_row:")
            val banner = key.startsWith("rank:")
            val expectedLeft = if (banner) ParcoursDims.SideMargin.value * s * density else left
            assertEquals("bord gauche de $key", expectedLeft, f.left, 2f)
            assertEquals("bord droit de $key", right, f.right, 2f)
            assertTrue("carte $key sortie de la liste en largeur", f.left >= list.left && f.right <= list.right)
        }
    }

    @Test fun fitAtScale1_0() = checkFit(1.0f, level7, "L7")
    @Test fun fitAtScale1_3() = checkFit(1.3f, level7, "L7")
    @Test fun fitAtScale1_5() = checkFit(1.5f, level7, "L7")
    @Test fun fitAtScale2_0() = checkFit(2.0f, level7, "L7")
    @Test fun fitOnARankStartAtScale1_3() = checkFit(1.3f, level10, "L10")
    @Test fun fitOnARankStartAtScale2_0() = checkFit(2.0f, level10, "L10")
    @Test fun fitAtTheStartAtScale2_0() = checkFit(2.0f, XpState.from(emptyList()), "L1")

    @Test fun theMinimumHeightsOfTheCardsMatchTheMockupAtScale1() {
        show(level7, 1.0f)
        capture("L7_x1_0_heights")
        fun h(tag: String) = frame(one(tag)).height / density
        // hauteur de la carte = hauteur de la ligne moins la marge verticale ; mesure sur la carte (la ligne porte la marge)
        assertEquals(ParcoursDims.ProgressHeight.value * s, h("parcours_row:progress:7"), 2f)
        assertEquals(ParcoursDims.LevelRowHeight.value * s, h("parcours_row:level:8"), 2f)
        assertEquals(ParcoursDims.RewardHeight.value * s, h("parcours_row:reward:5"), 2f)
    }

    // --- repère, rail, centrage ---

    @Test fun theMarkerIsCenteredOnTheProgressCardAndOnTheRail() {
        for (scale in listOf(1.0f, 1.3f, 2.0f)) {
            show(level7, scale)
            val card = frame(one("parcours_row:progress:7"))
            val marker = frame(one("parcours_marker"))
            assertEquals("×$scale : centre vertical du repère", card.center.y, marker.center.y, 1.5f * density)
            val railCenterX = (ParcoursDims.RailLeft.value + ParcoursDims.RailWidth.value / 2) * s * density
            assertEquals("×$scale : centre horizontal du repère", railCenterX, marker.center.x, 1.5f * density)
            assertTrue("×$scale : le repère ne touche pas la carte", marker.right < card.left)
        }
    }

    @Test fun theRailIsFilledFromTheBottomUpToTheMarker() {
        show(level7, 1.3f)
        capture("L7_rail_x1_3")
        val img = ImageIO.read(File("build/outputs/roborazzi/parcours/L7_rail_x1_3.png"))
        val marker = frame(one("parcours_marker"))
        val x = marker.center.x
        val below = pixel(img, x, marker.bottom + 14f * density)
        val above = pixel(img, x, marker.top - 14f * density)
        assertTrue("rail sous le repère : ${below.toList()}", near(below, 0xA8, 0xC7, 0xFA))
        assertTrue("rail au-dessus du repère : ${above.toList()}", near(above, 0x26, 0x27, 0x28))
    }

    @Test fun theListOpensCenteredOnThePlayerAtSeveralScales() {
        show(level7, 1.0f)
        for (scale in listOf(1.0f, 1.3f, 2.0f)) {
            fontScaleState.floatValue = scale
            rule.waitForIdle()
            val list = frame(one("parcours_list"))
            val card = frame(one("parcours_row:progress:7"))
            val offset = abs(card.center.y - list.center.y)
            assertTrue("×$scale : centre de la carte à $offset px du centre (liste ${list.height})", offset < list.height * 0.1f)
        }
    }

    @Test fun startOfTheJourneyHasTheBannerAtTheBottomAndTheMarkerOnTheCard() {
        show(XpState.from(emptyList()), 1.3f)
        capture("L1_x1_3")
        val list = frame(one("parcours_list"))
        val banner = frame(one("parcours_row:rank:doomscroller"))
        assertTrue("bannière en bas de la liste", list.bottom - banner.bottom < 40f * density)
        val card = frame(one("parcours_row:progress:1"))
        assertEquals(card.center.y, frame(one("parcours_marker")).center.y, 1.5f * density)
    }

    @Test fun fromLevelFiftyTheMarkerSitsOnTheLastBannerAndThereIsNoProgressCard() {
        for (level in listOf(50, 55)) {
            show(xpAt(level, into = 30), 1.3f)
            capture("L${level}_x1_3")
            assertTrue(nodes("parcours_row:progress:", unmerged = false).isEmpty())
            assertEquals(frame(one("parcours_row:rank:gigachad")).center.y, frame(one("parcours_marker")).center.y, 1.5f * density)
            assertEquals("Gigachad", textOf(one("parcours_header_name", unmerged = true)))
        }
    }

    // --- en-tête et puces ---

    @Test fun headerTextsAndChips() {
        show(level7, 1.3f)
        assertEquals("Civil", textOf(one("parcours_header_name", true)))
        assertEquals("Niveau 7", textOf(one("parcours_header_level", true)))
        assertEquals("65 / 175 XP", textOf(one("parcours_header_xp", true)))
        assertEquals("Récompense · niveau 10", textOf(nodes("parcours_chip_reward", true).single().let { n -> rule.onAllNodes(SemanticsMatcher("texte de la puce") { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text.startsWith("Récompense ·") } == true }, useUnmergedTree = true).fetchSemanticsNodes().single() }))
        // la puce « Badges » est masquée tant que la collection n'existe pas (2b)
        val all = rule.onAllNodes(SemanticsMatcher("texte « Badges »") { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith("Badges") } == true }, useUnmergedTree = true)
        assertEquals(0, all.fetchSemanticsNodes().size)
    }

    @Test fun rewardChipScrollsToTheNextReward() {
        show(level7, 1.3f)
        rule.onNodeWithTag("parcours_chip_reward").performClick()
        rule.waitForIdle()
        val list = frame(one("parcours_list"))
        val reward = frame(one("parcours_row:reward:10"))
        assertTrue("récompense 10 visible et près du centre : ${reward.center.y} / ${list.center.y}", abs(reward.center.y - list.center.y) < list.height * 0.15f)
    }

    @Test fun noRewardChipAfterTheLastReward() {
        show(xpAt(50), 1.3f)
        assertTrue(nodes("parcours_chip_reward", true).isEmpty())
    }

    // --- sémantique TalkBack ---

    private fun config(key: String) = one("parcours_row:$key").config

    private fun sentence(key: String) = config(key).let { "${it[SemanticsProperties.ContentDescription].single()}, ${it[SemanticsProperties.StateDescription]}" }

    @Test fun progressCardIsOneButtonWithItsProgress() {
        show(level7, 1.3f)
        val c = config("progress:7")
        assertEquals(listOf("Vers le niveau 8"), c[SemanticsProperties.ContentDescription])
        assertEquals("37 %, encore 110 XP", c[SemanticsProperties.StateDescription])
        assertEquals(Role.Button, c[SemanticsProperties.Role])
        assertEquals(ProgressBarRangeInfo(65f, 0f..175f), c[SemanticsProperties.ProgressBarRangeInfo])
        assertNotNull(c.getOrNull(SemanticsActions.OnClick))
    }

    @Test fun everyRowIsASingleElementWithItsFullName() {
        show(level7, 1.3f)
        assertEquals("Niveau 8, verrouillé", sentence("level:8"))
        assertEquals("Niveau 9, verrouillé", sentence("level:9"))
        assertEquals("Rang suivant Athlète, niveau 10, verrouillé", sentence("rank:athlete"))
        assertEquals("Rang Civil, atteint le 30 octobre", sentence("rank:civil"))
        assertEquals("Récompense mystère, niveau 10, verrouillé, dans 3 niveaux", sentence("reward:10"))
        // le texte voisin est fusionné : pas de texte orphelin dans l'arbre fusionné, et aucune ligne de niveau avec une progression
        assertTrue(nodes("parcours_row:", unmerged = false).all { it.config.getOrNull(SemanticsProperties.Text) == null })
        assertNull(config("level:8").getOrNull(SemanticsProperties.ProgressBarRangeInfo))
    }

    @Test fun reachedRowsAndRewardsBelowThePlayer() {
        show(level10, 1.3f)
        assertEquals("Niveau 9, atteint le 29 octobre", sentence("level:9"))
        assertEquals("Rang Athlète, atteint le 29 octobre", sentence("rank:athlete"))
        assertEquals("Récompense du niveau 10, obtenue le 29 octobre", sentence("reward:10"))
    }

    @Test fun anObtainedRewardBelowThePlayer() {
        show(level7, 1.0f)
        assertEquals("Récompense du niveau 5, obtenue le 29 octobre", sentence("reward:5"))
    }

    @Test fun headerIsOneElementWithTheProgressOfTheBar() {
        show(level7, 1.3f)
        val c = one("parcours_header").config
        assertEquals(listOf("Civil, niveau 7, 65 sur 175 XP"), c[SemanticsProperties.ContentDescription])
        assertEquals(ProgressBarRangeInfo(65f, 0f..175f), c[SemanticsProperties.ProgressBarRangeInfo])
    }

    @Test fun theMarkerIsDecorativeAndHasNoSemantics() {
        show(level7, 1.3f)
        val c = one("parcours_marker").config
        assertNull(c.getOrNull(SemanticsProperties.ContentDescription))
        assertNull(c.getOrNull(SemanticsProperties.Text))
    }

    @Test fun everyRowHasALabelAndDatesAreShortAndWithoutAYearThisYear() {
        show(level7, 1.3f)
        val rows = nodes("parcours_row:", unmerged = false).map { tag(it).removePrefix("parcours_row:") }
        val titles = nodes("parcours_title:").map { tag(it).removePrefix("parcours_title:") }.toSet()
        assertTrue(rows.size >= 4)
        assertTrue("sans libellé : ${rows.filter { it !in titles }}", rows.all { it in titles })
        val date = nodes("parcours_line:level:").map { textOf(it) }.firstOrNull()
        if (date != null) assertTrue(date, !date.contains("2026") || JourneyDates.short(oct30, 2025)!!.contains("2026"))
    }

    @Test fun theListBuildsFromTheLevelOnly() {
        assertEquals(ParcoursRows.build(level7), ParcoursRows.build(xpAt(7)))
    }

    // --- mesures chiffrées (docs/ref/tools/measure_parcours.py) ---

    @Test fun writeMeasuresAtScale1_3() {
        show(level7, 1.3f)
        val width = rule.onRoot().fetchSemanticsNode().size.width
        val header = frame(one("parcours_header"))
        val list = frame(one("parcours_list"))
        val json = """
            {
              "fontScale": 1.3, "widthPx": $width, "densityPx": $density,
              "headerBottomPx": ${frame(one("parcours_chip_reward", true)).bottom.toInt()}, "headerTopPx": ${header.top.toInt()}, "listTopPx": ${list.top.toInt()},
              "fadePx": ${(ParcoursDims.TopFade.value * density).toInt()},
              "markerPx": ${frame(one("parcours_marker")).width.toInt()}, "headerShapePx": ${frame(one("parcours_header_shape", true)).width.toInt()}
            }
        """.trimIndent()
        File("build/outputs/roborazzi/parcours/measures_x1_3.json").apply { parentFile.mkdirs() }.writeText(json)
    }
}
