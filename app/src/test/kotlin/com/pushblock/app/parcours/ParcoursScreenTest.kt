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
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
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

    private fun one(tag: String, unmerged: Boolean = false) = nodes(tag, unmerged).let { all -> all.singleOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag } ?: all.single() }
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
        val texts = nodes("parcours_title:") + nodes("parcours_line:") + nodes("parcours_range:") + nodes("parcours_phrase:") + nodes("parcours_pill:") + nodes("parcours_header_name") + nodes("parcours_header_xp") + nodes("parcours_header_level")
        assertTrue("aucun texte affiché", texts.size >= 6)
        val bad = texts.filter { truncated(layout(it)) }.map { "${tag(it)}[${layout(it).lineCount} lignes]" }
        assertTrue("textes sur plus de 2 lignes ou coupés à ×$fontScale : $bad", bad.isEmpty())
        val list = frame(one("parcours_list"))
        val left = ParcoursDims.CardLeft.value * s * density
        val right = (ParcoursDims.REF_WIDTH - ParcoursDims.SideMargin.value) * s * density
        nodes("parcours_row:", unmerged = false).forEach { row ->
            val f = frame(row)
            val key = tag(row).removePrefix("parcours_row:")
            when {
                key == "finale" -> { // la finale : pleine largeur moins 16 dp, centrée sur l'ÉCRAN (rien ne l'encadre à gauche)
                    assertEquals("bord gauche de $key", 16f * s * density, f.left - list.left, 2f)
                    assertEquals("bord droit de $key", 16f * s * density, list.right - f.right, 2f)
                }
                key == "reward:50" -> { // récompense finale : la largeur des autres cartes, centrée sur l'écran
                    assertEquals("centre de $key", list.center.x, f.center.x, 2f)
                    assertEquals("largeur de $key", right - left, f.width, 2f)
                }
                key.startsWith("rank:") -> { // arène : pleine largeur, sans carte
                    assertEquals("bord gauche de $key", list.left, f.left, 2f)
                    assertEquals("bord droit de $key", list.right, f.right, 2f)
                }
                else -> {
                    assertEquals("bord gauche de $key", left, f.left, 2f)
                    assertEquals("bord droit de $key", right, f.right, 2f)
                }
            }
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

    @Test fun startOfTheJourneyHasTheArenaAtTheBottomAndTheMarkerOnTheCard() {
        show(XpState.from(emptyList()), 1.3f)
        capture("L1_x1_3")
        val list = frame(one("parcours_list"))
        val arena = frame(one("parcours_row:rank:doomscroller"))
        assertTrue("arène en bas de la liste", list.bottom - arena.bottom < 40f * density)
        val card = frame(one("parcours_row:progress:1"))
        assertEquals(card.center.y, frame(one("parcours_marker")).center.y, 1.5f * density)
    }

    @Test fun fromLevelFiftyTheMarkerSitsAtTheEndOfTheRailUnderTheFinaleAndThereIsNoProgressCard() {
        for (level in listOf(50, 55)) {
            show(xpAt(level, into = 30), 1.3f)
            capture("L${level}_x1_3")
            assertTrue(nodes("parcours_row:progress:", unmerged = false).isEmpty())
            val reward = frame(one("parcours_row:reward:50"))
            val marker = frame(one("parcours_marker"))
            assertTrue("repère sous la récompense finale", marker.top >= reward.bottom - 1f)
            assertEquals("Gigachad", textOf(one("parcours_header_name", unmerged = true)))
            assertEquals("Niveau max atteint", textOf(one("parcours_line:finale", unmerged = true)))
        }
    }

    // --- arènes et finale ---

    private fun shapeSize(tag: String) = frame(one(tag, unmerged = true)).width / density

    @Test fun arenaShapesAre104ForLockedAndCurrentRankAnd88ForPassedRanks() {
        show(level7, 1.0f)
        // rang actuel (Civil) et arène verrouillée (Athlète) : 104 dp ; rang dépassé (PNJ) : 88 dp
        assertEquals(ParcoursDims.ArenaShape.value * s, shapeSize("parcours_shape:rank:civil"), 1f)
        scrollToTag("parcours_row:rank:athlete")
        assertEquals(ParcoursDims.ArenaShape.value * s, shapeSize("parcours_shape:rank:athlete"), 1f)
        scrollToTag("parcours_row:rank:pnj")
        assertEquals(ParcoursDims.ArenaShapePassed.value * s, shapeSize("parcours_shape:rank:pnj"), 1f)
    }

    @Test fun anArenaIsCenteredHasNoCardBackgroundAndTheRailRunsBehindIt() {
        show(level7, 1.0f)
        scrollToTag("parcours_row:rank:athlete")
        capture("L7_x1_0_arena")
        val img = ImageIO.read(File("build/outputs/roborazzi/parcours/L7_x1_0_arena.png"))
        val arena = frame(one("parcours_row:rank:athlete"))
        val list = frame(one("parcours_list"))
        val shape = frame(one("parcours_shape:rank:athlete", unmerged = true))
        assertEquals("forme centrée sur la colonne des cartes", cardAxis(), shape.center.x, 1.5f)
        val axis = cardAxis()
        for (id in listOf("title", "line", "range", "phrase", "pill")) {
            val n = frame(one("parcours_$id:rank:athlete", unmerged = true))
            assertEquals("$id centré sur la colonne des cartes", axis, n.center.x, 1.5f)
        }
        // le rail (piste) continue derrière l'arène : pixel de piste entre le haut et le bas de l'arène, à gauche des textes
        val railX = (ParcoursDims.RailLeft.value + ParcoursDims.RailWidth.value / 2) * s * density
        val y = (arena.top + arena.bottom) / 2f
        val p = pixel(img, railX, y)
        assertTrue("rail derrière l'arène : ${p.toList()}", !near(p, 0x13, 0x13, 0x14, 6))
        // pas de fond de carte : un point de l'arène hors halo (marge) est la couleur du fond
        val corner = pixel(img, arena.right - 4f, arena.top + 2f)
        assertTrue("sans fond : ${corner.toList()}", near(corner, 0x13, 0x13, 0x14, 12))
    }

    @Test fun theLockedArenaShapeIsDimmedAndTheReachedOneIsFullColor() {
        show(level7, 1.0f)
        capture("L7_x1_0_shapes")
        val img = ImageIO.read(File("build/outputs/roborazzi/parcours/L7_x1_0_shapes.png"))
        val reached = frame(one("parcours_shape:rank:civil", unmerged = true))
        val rp = pixel(img, reached.center.x - reached.width * 0.30f, reached.center.y)
        scrollToTag("parcours_row:rank:athlete")
        capture("L7_x1_0_shapes_locked")
        val img2 = ImageIO.read(File("build/outputs/roborazzi/parcours/L7_x1_0_shapes_locked.png"))
        val locked = frame(one("parcours_shape:rank:athlete", unmerged = true))
        val lp = pixel(img2, locked.center.x - locked.width * 0.30f, locked.center.y)
        // 38 % de #6FD8E8 sur le fond (halo à peine) : nettement plus sombre que la couleur pleine ; Civil plein = #A8C7FA
        assertTrue("forme verrouillée atténuée : ${lp.toList()}", lp[1] < 0x90 && lp[1] > 0x40)
        assertTrue("forme atteinte pleine : ${rp.toList()}", near(rp, 0xA8, 0xC7, 0xFA, 24))
    }

    @Test fun theFinaleSitsAtTheTopTheRailStopsUnderItWithARingAndNothingAbove() {
        show(level7, 1.3f)
        scrollToTop()
        capture("L7_x1_3_finale")
        val img = ImageIO.read(File("build/outputs/roborazzi/parcours/L7_x1_3_finale.png"))
        val finale = frame(one("parcours_row:finale"))
        val reward = frame(one("parcours_row:reward:50"))
        val legendTop = reward.bottom + 28f * density * s
        assertTrue("récompense finale sous la finale", reward.top >= finale.bottom - 1f)
        // rien sur le rail au-dessus de la finale : fond pur à la hauteur de la couronne, sur l'axe du rail
        val railX = (ParcoursDims.RailLeft.value + ParcoursDims.RailWidth.value / 2) * s * density
        val above = pixel(img, railX, finale.center.y)
        assertTrue("pas de rail au-dessus : ${above.toList()}", near(above, 0x13, 0x13, 0x14, 8))
        // sous la récompense finale : anneau puis piste jusqu'à l'arène Légende
        val belowReward = pixel(img, railX, reward.bottom + 70f * s * density) // dans la piste sous l'anneau (48 dp de vide, anneau 20 dp)
        assertTrue("piste sous la finale : ${belowReward.toList()}", near(belowReward, 0x26, 0x27, 0x28, 10))
    }

    @Test fun theFinaleHasTheCrown156AndTheTextsOfTheMockup() {
        show(level7, 1.0f)
        scrollToTop()
        assertEquals(ParcoursDims.CrownShape.value * s, shapeSize("parcours_shape:finale"), 1.5f)
        assertEquals("Gigachad", textOf(one("parcours_title:finale", unmerged = true)))
        assertEquals("Niveau 50 · le sommet du Parcours", textOf(one("parcours_line:finale", unmerged = true)))
        assertEquals("« L'algorithme te supplie de revenir. »", textOf(one("parcours_phrase:finale", unmerged = true)))
        assertEquals("ULTIME · NIVEAU MAX", textOf(one("parcours_pill:finale", unmerged = true)))
        assertEquals("Récompense finale", textOf(one("parcours_title:reward:50", unmerged = true)))
        assertEquals("Niveau 50", textOf(one("parcours_line:reward:50", unmerged = true)))
        assertTrue("pas de numéro sur la couronne verrouillée", nodes("parcours_finale_number", true).isEmpty())
    }

    @Test fun theReachedFinaleShowsFiftyInTheCrownBody() {
        show(xpAt(50, into = 5, levelDays = (2..50).associateWith { oct30 }), 1.3f)
        scrollToTop()
        capture("L50_x1_3_finale")
        val crown = frame(one("parcours_shape:finale", unmerged = true))
        val number = frame(one("parcours_finale_number", unmerged = true))
        assertEquals("50", textOf(one("parcours_finale_number", unmerged = true)))
        assertTrue("« 50 » dans le corps (sous les creux)", number.center.y > crown.top + crown.height * 0.55f && number.bottom <= crown.bottom)
        assertEquals(crown.center.x, number.center.x, 1.5f)
    }

    @Test fun everyRankColorAppearsOnItsOwnArena() {
        show(xpAt(60), 1.0f)
        // les formes atteintes d'une même planche : on vérifie les couleurs de capture une à une en faisant défiler
        val ranks = listOf("pnj" to intArrayOf(0x8F, 0xD8, 0xA0), "civil" to intArrayOf(0xA8, 0xC7, 0xFA), "athlete" to intArrayOf(0x6F, 0xD8, 0xE8),
            "machine" to intArrayOf(0xCD, 0xB4, 0xFF), "master" to intArrayOf(0xFF, 0xB2, 0xBC), "legende" to intArrayOf(0xF6, 0xC9, 0x44))
        for ((id, rgb) in ranks) {
            rule.runOnIdle { }
            scrollToTag("parcours_row:rank:$id")
            capture("arena_$id")
            val img = ImageIO.read(File("build/outputs/roborazzi/parcours/arena_$id.png"))
            val shape = frame(one("parcours_shape:rank:$id", unmerged = true))
            val p = pixel(img, shape.center.x - shape.width * 0.30f, shape.center.y)
            assertTrue("$id : ${p.toList()}", near(p, rgb[0], rgb[1], rgb[2], 30))
        }
    }

    @Test fun theFinaleTextsAndTheShortRewardTitleFitOnOneLineAtScale1_3() {
        show(level7, 1.3f)
        scrollToTop()
        listOf("parcours_line:reward:50", "parcours_title:reward:50", "parcours_line:finale").forEach { assertEquals(it, 1, layout(one(it, unmerged = true)).lineCount) }
        show(xpAt(50, into = 5, levelDays = (2..50).associateWith { oct30 }), 1.3f)
        scrollToTop()
        assertEquals("Niveau max atteint", textOf(one("parcours_line:finale", unmerged = true)))
        assertEquals(1, layout(one("parcours_line:finale", unmerged = true)).lineCount)
        assertEquals(1, layout(one("parcours_line:reward:50", unmerged = true)).lineCount)
        scrollToTag("parcours_row:reward:45")
        assertEquals("Récompense · niv. 45", textOf(one("parcours_title:reward:45", unmerged = true)))
        assertEquals(1, layout(one("parcours_title:reward:45", unmerged = true)).lineCount)
    }

    /** Axe vertical de la colonne des cartes : milieu entre leur bord gauche (x = 80) et leur bord droit (marge de 16), en px. */
    private fun cardAxis(): Float = (ParcoursDims.CardLeft.value + (ParcoursDims.REF_WIDTH - ParcoursDims.SideMargin.value)) / 2f * s * density

    @Test fun arenasAndTheFinaleAreCenteredOnTheCardColumnAxisAtEveryScale() {
        for (scale in listOf(1.0f, 1.3f, 1.5f, 2.0f)) {
            show(level7, scale)
            for (rank in listOf("civil", "athlete")) {
                scrollToTag("parcours_row:rank:$rank")
                val axis = cardAxis()
                assertEquals("×$scale forme $rank", axis, frame(one("parcours_shape:rank:$rank", unmerged = true)).center.x, 1.5f)
                for (id in listOf("pill", "title", "line", "range", "phrase")) {
                    assertEquals("×$scale $id $rank", axis, frame(one("parcours_$id:rank:$rank", unmerged = true)).center.x, 1.5f)
                }
                // le texte ne dépasse pas la colonne des cartes
                val left = ParcoursDims.CardLeft.value * s * density
                val right = (ParcoursDims.REF_WIDTH - ParcoursDims.SideMargin.value) * s * density
                for (id in listOf("title", "line", "range", "phrase")) {
                    val f = frame(one("parcours_$id:rank:$rank", unmerged = true))
                    assertTrue("×$scale $id $rank hors colonne : $f", f.left >= left - 1.5f && f.right <= right + 1.5f)
                }
            }
            scrollToTop()
            // la finale est centrée sur l'axe de l'ÉCRAN (les arènes, sur celui de la colonne des cartes)
            val screenAxis = frame(one("parcours_list")).center.x
            for (id in listOf("shape", "pill", "title", "line", "phrase")) {
                assertEquals("×$scale finale $id", screenAxis, frame(one("parcours_$id:finale", unmerged = true)).center.x, 1.5f)
            }
            assertEquals("×$scale carte Récompense finale", screenAxis, frame(one("parcours_row:reward:50")).center.x, 1.5f)
            assertTrue("l'axe de l'écran n'est pas celui des cartes", kotlin.math.abs(screenAxis - cardAxis()) > 10f * density)
        }
    }

    /** Défilement maximal : tout en haut du contenu (la finale), quelle que soit sa hauteur. */
    private fun scrollToVeryTop() {
        scrollToTop()
        repeat(8) { rule.onNodeWithTag("parcours_list").performTouchInput { swipeDown(durationMillis = 80) } }
        rule.waitForIdle()
    }

    @Test fun theFinaleStandsApartFrom48dpAboveTheRailEndAndNeverSticksUnderTheHeader() {
        for (scale in listOf(1.0f, 1.3f, 2.0f)) {
            show(level7, scale)
            scrollToVeryTop()
            val reward = frame(one("parcours_row:reward:50"))
            val end = frame(one("parcours_finale_end", unmerged = true))
            assertEquals("×$scale 48 dp entre la carte et la fin du rail", 48f * s * density, end.top - reward.bottom, 2f)
            // en haut de la liste : au moins 32 dp entre le bas de l'en-tête (haut de la liste) et le haut visible du halo (70 % du rayon)
            val list = frame(one("parcours_list"))
            val crown = frame(one("parcours_shape:finale", unmerged = true))
            val haloTop = crown.center.y - 0.7f * ParcoursDims.FinaleHalo.value * s * density / 2f
            assertTrue("×$scale halo à ${(haloTop - list.top) / density} dp du haut de la liste", haloTop - list.top >= 32f * density - 2f)
            // le halo est 20 % plus grand qu'avant (360 dp)
            assertEquals(432f, ParcoursDims.FinaleHalo.value, 0.01f)
        }
    }

    @Test fun balancedPhraseNeverLeavesALoneWordOnTheSecondLine() {
        show(level7, 1.3f)
        scrollToTag("parcours_row:rank:athlete")
        val l = layout(one("parcours_phrase:rank:athlete", unmerged = true))
        if (l.lineCount == 2) {
            val first = l.getLineEnd(0, visibleEnd = true)
            val text = textOf(one("parcours_phrase:rank:athlete", unmerged = true))
            val second = text.substring(first).trim()
            assertTrue("mot seul sur la 2e ligne : « $second »", second.split(' ').size >= 2)
        }
    }

    @Test fun theTwoChipsSitSideBySideOnOneLineAt1_3AndWrapCleanlyBeyond() {
        show(level7, 1.3f)
        val a = frame(one("parcours_chip_reward")); val b = frame(one("parcours_chip_badges"))
        assertEquals("même ligne", a.top, b.top, 2f)
        assertTrue("côte à côte", a.right <= b.left)
        for (scale in listOf(1.5f, 2.0f)) {
            show(level7, scale)
            val x = frame(one("parcours_chip_reward")); val y = frame(one("parcours_chip_badges"))
            assertTrue("×$scale pas de chevauchement", x.right <= y.left + 1f || x.bottom <= y.top + 1f)
            assertTrue("×$scale dans l'écran", y.right <= rule.onRoot().fetchSemanticsNode().size.width.toFloat() + 1f)
            assertTrue("×$scale texte de la puce Badges : ${layout(one("parcours_chip_badges_text", unmerged = true)).lineCount} lignes", layout(one("parcours_chip_badges_text", unmerged = true)).lineCount <= 2)
        }
    }

    private fun scrollToTop() {
        rule.onNodeWithTag("parcours_list").performScrollToIndex(ParcoursRows.build(xpState.value).lastIndex)
        rule.waitForIdle()
    }

    private fun scrollToTag(tag: String) {
        val key = tag.removePrefix("parcours_row:")
        val i = ParcoursRows.build(xpState.value).indexOfFirst { it.key == key }
        rule.onNodeWithTag("parcours_list").performScrollToIndex(i)
        rule.waitForIdle()
    }

    // --- en-tête et puces ---

    @Test fun headerTextsAndChips() {
        show(level7, 1.3f)
        assertEquals("Civil", textOf(one("parcours_header_name", true)))
        assertEquals("Niveau 7", textOf(one("parcours_header_level", true)))
        assertEquals("65 / 175 XP", textOf(one("parcours_header_xp", true)))
        assertEquals("Niveau 10", textOf(one("parcours_chip_reward_text", true)))
        assertEquals("Prochaine récompense au niveau 10", one("parcours_chip_reward", false).config[SemanticsProperties.ContentDescription].single())
        assertEquals("Badges, 0 paliers sur 23".replace("0 paliers", "0 palier"), one("parcours_chip_badges", false).config[SemanticsProperties.ContentDescription].single())
        // la puce « Badges · N / 23 » est de retour (N = paliers obtenus), zone tactile ≥ 48 dp
        assertEquals("Badges 0 / 23", textOf(one("parcours_chip_badges_text", true)))
        assertTrue(frame(one("parcours_chip_badges")).height >= 48f * density - 1f)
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
        assertNull(config("level:8").getOrNull(SemanticsProperties.ProgressBarRangeInfo))
        // le texte voisin est fusionné : pas de texte orphelin dans l'arbre fusionné
        assertTrue(nodes("parcours_row:", unmerged = false).all { it.config.getOrNull(SemanticsProperties.Text) == null })
        scrollToTag("parcours_row:rank:civil")
        assertEquals("Arène Civil, rare, atteinte le 30 octobre", sentence("rank:civil"))
        scrollToTag("parcours_row:reward:10")
        assertEquals("Récompense mystère, niveau 10, verrouillé, dans 3 niveaux", sentence("reward:10"))
        scrollToTag("parcours_row:rank:athlete")
        assertEquals("Arène Athlète, super rare, verrouillée, débloquée au niveau 10", sentence("rank:athlete"))
        scrollToTop()
        assertEquals("Gigachad, niveau maximum, verrouillé", sentence("finale"))
        assertEquals("Récompense finale, niveau 50, verrouillé", sentence("reward:50"))
    }

    @Test fun reachedRowsAndRewardsBelowThePlayer() {
        show(level10, 1.3f)
        scrollToTag("parcours_row:rank:athlete")
        assertEquals("Niveau 9, atteint le 29 octobre", sentence("level:9"))
        assertEquals("Arène Athlète, super rare, atteinte le 29 octobre", sentence("rank:athlete"))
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
