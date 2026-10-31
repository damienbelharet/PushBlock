package com.pushblock.app.parcours

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.journey.ParcoursItem
import com.pushblock.app.journey.ParcoursItems
import com.pushblock.app.journey.ParcoursPath
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.TintedBackground
import com.pushblock.app.ui.screen.ParcoursScreenContent
import com.pushblock.app.ui.theme.ParcoursDims
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.xp.XpBadge
import com.pushblock.app.xp.XpCurve
import com.pushblock.app.xp.XpState
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private fun xpAt(level: Int, into: Int = 0, badges: Map<XpBadge, Long> = emptyMap(), levelDays: Map<Int, Long> = emptyMap()) =
    XpState(true, XpCurve.xpForLevel(level) + into, 0, badges, levelDays)

/**
 * Onglet Parcours rendu en JVM (Robolectric, rendu natif) sur un écran de 448 × 997 dp à 3 px/dp (le Pixel 8 Pro) aux échelles de police
 * 1,0 / 1,3 / 1,5 / 2,0 : captures dans `app/build/outputs/roborazzi/parcours/`, et assertions chiffrées (lignes, débordement, recouvrement
 * texte / tracé, centrage, sémantique) : rien ne se juge à l'œil.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class ParcoursScreenTest {
    @get:Rule val rule = createComposeRule()

    private val octoberDay = LocalDate.of(2026, 10, 12).toEpochDay()
    private val level3 = xpAt(3, into = 40, levelDays = mapOf(2 to octoberDay), badges = mapOf(XpBadge.FIRST_FREE to octoberDay))
    private val level12 = xpAt(
        12, into = 100,
        levelDays = (2..12).associateWith { octoberDay },
        badges = mapOf(
            XpBadge.FIRST_FREE to octoberDay, XpBadge.PUSHUPS_100 to octoberDay, XpBadge.WEEK_NO_JOKER to octoberDay, XpBadge.STREAK_7 to octoberDay,
        ),
    )

    private val fontScaleState = mutableFloatStateOf(1f)

    private fun show(xp: XpState, fontScale: Float, motion: Boolean = false) {
        fontScaleState.floatValue = fontScale
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScaleState.floatValue), LocalMotionEnabled provides motion) {
                PushBlockTheme { TintedBackground(PbColors.TintJourney) { ParcoursScreenContent(xp, onSelect = {}, Modifier.fillMaxSize()) } }
            }
        }
        rule.waitForIdle()
    }

    private fun nodesWithTagPrefix(prefix: String, unmerged: Boolean = true): List<SemanticsNode> =
        rule.onAllNodes(
            SemanticsMatcher("tag $prefix*") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefix) == true },
            useUnmergedTree = unmerged,
        ).fetchSemanticsNodes()

    /** Cadre réel d'un nœud (position et taille non rognées : `boundsInRoot` est coupé à la zone visible, faux pour une ligne à moitié sortie). */
    private fun frame(n: SemanticsNode): Rect = Rect(n.positionInRoot, androidx.compose.ui.geometry.Size(n.size.width.toFloat(), n.size.height.toFloat()))

    private fun tag(n: SemanticsNode) = n.config[SemanticsProperties.TestTag]

    private fun textLayout(n: SemanticsNode): TextLayoutResult {
        val out = mutableListOf<TextLayoutResult>()
        n.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(out)
        return out[0]
    }

    private fun capture(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/parcours/$name.png")

    // --- libellés : 2 lignes au plus, jamais coupés, jamais sous le tracé, à toutes les échelles ---

    private fun checkLabels(fontScale: Float, xp: XpState, name: String) {
        show(xp, fontScale)
        capture("${name}_x${fontScale.toString().replace('.', '_')}")
        val texts = nodesWithTagPrefix("parcours_title:") + nodesWithTagPrefix("parcours_line:") + nodesWithTagPrefix("parcours_header_xp") +
            nodesWithTagPrefix("parcours_header_reward")
        assertTrue("aucun libellé affiché", texts.size >= 6)
        val bad = texts.filter { n ->
            val l = textLayout(n)
            truncated(l)
        }.map { n -> val l = textLayout(n); "${tag(n)}[lines=${l.lineCount}, size=${l.size}]" }
        assertTrue("libellés sur plus de 2 lignes ou coupés à ×$fontScale : ${bad.take(3)}", bad.isEmpty())
        val collisions = pathUnderLabels()
        assertTrue("tracé sous un libellé à ×$fontScale : $collisions", collisions.isEmpty())
    }

    /** Texte sur plus de 2 lignes, ou tronqué par des points de suspension. */
    private fun truncated(l: TextLayoutResult): Boolean = l.lineCount > 2 || (0 until l.lineCount).any { l.isLineEllipsized(it) }

    /** Lignes dont le tracé passe sous le libellé (le point du tracé tombe dans le rectangle du libellé, marge d'un demi-trait). */
    private fun pathUnderLabels(): List<String> {
        val density = rule.density.density
        val margin = ParcoursDims.PathStroke.value * density
        val rise = ParcoursDims.JunctionRise.value * density
        val rows = nodesWithTagPrefix("parcours_row:", unmerged = false)
        val count = ParcoursItems.all.size
        val offenders = mutableListOf<String>()
        for (row in rows) {
            val key = tag(row).removePrefix("parcours_row:")
            val index = ParcoursItems.all.indexOfFirst { it.key == key }
            val r = frame(row)
            val labels = nodesWithTagPrefix("parcours_title:$key") + nodesWithTagPrefix("parcours_line:$key")
            if (labels.isEmpty()) continue
            val rect = labels.map { frame(it) }.reduce { a, b -> Rect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom)) }
                .inflate(margin)
            val cy = r.height / 2f
            val curves = listOfNotNull(
                ParcoursPath.lowerHalf(index, r.width, r.height, cy, rise), ParcoursPath.upperHalf(index, count, r.width, cy, rise),
            )
            val hit = curves.any { c -> ParcoursPath.sample(c, 40).any { p -> rect.contains(Offset(p.x + r.left, p.y + r.top)) } }
            if (hit) {
                val p = curves.flatMap { c -> ParcoursPath.sample(c, 40) }.first { p -> rect.contains(Offset(p.x + r.left, p.y + r.top)) }
                offenders += "$key(row=${r.size}, label=${rect.translate(-r.left, -r.top)}, hit=$p)"
            }
        }
        return offenders
    }

    @Test fun labelsAtScale1_0() = checkLabels(1.0f, level3, "L3")
    @Test fun labelsAtScale1_3() = checkLabels(1.3f, level3, "L3")
    @Test fun labelsAtScale1_5() = checkLabels(1.5f, level3, "L3")
    @Test fun labelsAtScale2_0() = checkLabels(2.0f, level3, "L3")
    @Test fun labelsOnTheUpperPartAtScale1_3() = checkLabels(1.3f, level12, "L12")
    @Test fun labelsOnTheUpperPartAtScale2_0() = checkLabels(2.0f, level12, "L12")

    @Test fun startOfTheJourneyAtScale1_3() {
        show(XpState.from(emptyList()), 1.3f)
        capture("L1_x1_3")
        val list = nodesWithTagPrefix("parcours_list", unmerged = false).single().boundsInRoot
        val first = nodesWithTagPrefix("parcours_row:level:1", unmerged = false).single().boundsInRoot
        // niveau 1 tout en bas de la liste (le chemin monte), niveau courant
        assertTrue("bas de la ligne ${first.bottom} / bas de la liste ${list.bottom}", list.bottom - first.bottom < 80f * rule.density.density)
    }

    @Test fun pastLevelFiftyShowsEverythingObtained() {
        show(xpAt(55, into = 30), 1.3f)
        capture("L55_x1_3")
        val header = nodesWithTagPrefix("parcours_header", unmerged = false).first()
        assertEquals("Niveau 55, 30 sur 1375 XP", header.config[SemanticsProperties.ContentDescription].single())
    }

    // --- mesures chiffrées (docs/ref/tools/measure_parcours.py les compare aux références) ---

    @Test fun writeMeasuresAtScale1_3() {
        show(level3, 1.3f)
        val density = rule.density.density
        val rootW = rule.onRoot().fetchSemanticsNode().size.width
        val labels = nodesWithTagPrefix("parcours_label:")
        val current = "level:3"
        fun lines(prefix: String) = textLayout(nodesWithTagPrefix("$prefix$current").single()).lineCount
        val header = frame(nodesWithTagPrefix("parcours_header", unmerged = false).first())
        val list = frame(nodesWithTagPrefix("parcours_list", unmerged = false).single())
        val rows = nodesWithTagPrefix("parcours_row:", unmerged = false)
        val titles = nodesWithTagPrefix("parcours_title:").map { tag(it).removePrefix("parcours_title:") }.toSet()
        val obtained = rows.map { tag(it).removePrefix("parcours_row:") }.filter { it == "level:1" || it == "level:2" || it == XpBadge.FIRST_FREE.key }
        val json = """
            {
              "fontScale": 1.3, "widthPx": $rootW, "densityPx": $density,
              "currentTitleLines": ${lines("parcours_title:")}, "currentLineLines": ${lines("parcours_line:")},
              "minLabelWidthPx": ${labels.minOf { frame(it).width }.toInt()}, "maxLabelWidthPx": ${labels.maxOf { frame(it).width }.toInt()},
              "headerBottomPx": ${header.bottom.toInt()}, "listTopPx": ${list.top.toInt()}, "fadePx": ${(ParcoursDims.TopFade.value * density).toInt()},
              "visibleRows": ${rows.size}, "rowsWithLabel": ${rows.count { tag(it).removePrefix("parcours_row:") in titles }},
              "obtainedRows": ${obtained.size}, "obtainedRowsWithLabel": ${obtained.count { it in titles }}
            }
        """.trimIndent()
        java.io.File("build/outputs/roborazzi/parcours/measures_x1_3.json").apply { parentFile.mkdirs() }.writeText(json)
        assertEquals(rows.size, rows.count { tag(it).removePrefix("parcours_row:") in titles })
        assertEquals(obtained.size, obtained.count { it in titles })
    }

    // --- ouverture centrée sur le niveau courant ---

    @Test fun theListOpensCenteredOnTheCurrentLevel() {
        show(level12, 1.0f)
        for (scale in listOf(1.0f, 1.3f, 2.0f)) {
            fontScaleState.floatValue = scale
            rule.waitForIdle()
            val list = nodesWithTagPrefix("parcours_list", unmerged = false).single().boundsInRoot
            val row = nodesWithTagPrefix("parcours_row:level:12", unmerged = false).single().boundsInRoot
            val offset = kotlin.math.abs(row.center.y - list.center.y)
            assertTrue("×$scale : centre du niveau 12 à $offset px du centre (liste ${list.height})", offset < list.height * 0.1f)
        }
    }

    // --- sémantique (TalkBack) ---

    private fun row(key: String) = nodesWithTagPrefix("parcours_row:$key", unmerged = false).single().config

    @Test fun currentLevelRowIsOneButtonWithItsProgress() {
        show(level3, 1.3f)
        val c = row("level:3")
        assertEquals(listOf("Niveau 3"), c[SemanticsProperties.ContentDescription])
        assertEquals("en cours, 40 sur 75 XP", c[SemanticsProperties.StateDescription])
        assertEquals(Role.Button, c[SemanticsProperties.Role])
        assertEquals(ProgressBarRangeInfo(40f, 0f..75f), c[SemanticsProperties.ProgressBarRangeInfo])
        assertNotNull(c.getOrNull(SemanticsActions.OnClick))
    }

    @Test fun otherNodesAreSingleElementsWithTheirFullName() {
        show(level3, 1.3f)
        fun sentence(key: String) = row(key).let { "${it[SemanticsProperties.ContentDescription].single()}, ${it[SemanticsProperties.StateDescription]}" }
        assertEquals("Niveau 2, atteint le 12 octobre", sentence("level:2"))
        assertEquals("Niveau 4, verrouillé", sentence("level:4"))
        assertEquals("Badge Premier défi libre, obtenu le 12 octobre", sentence(XpBadge.FIRST_FREE.key))
        // le texte voisin est fusionné : une seule description par ligne, pas de texte orphelin dans l'arbre fusionné
        assertTrue(nodesWithTagPrefix("parcours_row:", unmerged = false).all { it.config.getOrNull(SemanticsProperties.Text) == null })
        assertEquals(null, row("level:4").getOrNull(SemanticsProperties.ProgressBarRangeInfo))
    }

    @Test fun badgesAndMysteryRewardsAroundLevelSix() {
        show(xpAt(6, into = 10, badges = mapOf(XpBadge.PUSHUPS_100 to octoberDay)), 1.3f)
        fun sentence(key: String) = row(key).let { "${it[SemanticsProperties.ContentDescription].single()}, ${it[SemanticsProperties.StateDescription]}" }
        assertEquals("Badge 100 pompes, obtenu le 12 octobre", sentence(XpBadge.PUSHUPS_100.key))
        assertEquals("Récompense mystère, niveau 5, débloquée", sentence("reward:5"))
        assertEquals("Niveau 7, verrouillé", sentence("level:7"))
    }

    @Test fun lockedBadgeAndRewardAboveTheCurrentLevel() {
        show(xpAt(4, into = 10), 1.3f)
        fun sentence(key: String) = row(key).let { "${it[SemanticsProperties.ContentDescription].single()}, ${it[SemanticsProperties.StateDescription]}" }
        assertEquals("Badge 100 pompes, verrouillé", sentence(XpBadge.PUSHUPS_100.key))
        assertEquals("Récompense mystère, niveau 5, verrouillé", sentence("reward:5"))
    }

    @Test fun headerIsOneElementWithTheProgressOfTheRing() {
        show(level3, 1.3f)
        val c = nodesWithTagPrefix("parcours_header", unmerged = false).first().config
        assertEquals(listOf("Niveau 3, 40 sur 75 XP, prochaine récompense mystère au niveau 5"), c[SemanticsProperties.ContentDescription])
        assertEquals(ProgressBarRangeInfo(40f, 0f..75f), c[SemanticsProperties.ProgressBarRangeInfo])
    }

    @Test fun headerShowsTheNextMysteryRewardWithoutAnyRewardText() {
        show(level3, 1.3f)
        val text = nodesWithTagPrefix("parcours_header_reward").single().config[SemanticsProperties.Text].single().text
        assertEquals("Prochaine récompense : ? · niveau 5", text)
    }

    @Test fun mysteryNodesNeverShowARewardLabel() {
        show(level12, 1.3f)
        val titles = nodesWithTagPrefix("parcours_title:reward:").map { it.config[SemanticsProperties.Text].single().text }
        assertTrue(titles.isNotEmpty())
        assertTrue(titles.all { it == "Récompense" })
    }

    @Test fun everyNodeHasALabelEvenTheObtainedOnes() {
        show(level12, 1.3f)
        val rows = nodesWithTagPrefix("parcours_row:", unmerged = false).map { tag(it).removePrefix("parcours_row:") }
        assertTrue(rows.size >= 4)
        val titles = nodesWithTagPrefix("parcours_title:").map { tag(it).removePrefix("parcours_title:") }.toSet()
        assertTrue("sans libellé : ${rows.filter { it !in titles }}", rows.all { it in titles })
        assertTrue(ParcoursItem.Level(2).key in titles || ParcoursItem.Level(11).key in titles)
    }
}
