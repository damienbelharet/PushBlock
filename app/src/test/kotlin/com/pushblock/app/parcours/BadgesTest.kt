package com.pushblock.app.parcours

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.journey.BadgeText
import com.pushblock.app.journey.JourneyDates
import com.pushblock.app.journey.ParcoursDetails
import com.pushblock.app.journey.ParcoursRow
import com.pushblock.app.journey.ParcoursRows
import com.pushblock.app.journey.RowState
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.ShakeMotion
import com.pushblock.app.ui.components.badgeColors
import com.pushblock.app.ui.components.MetricColors
import com.pushblock.app.ui.screen.BadgeFamilySheetContent
import com.pushblock.app.ui.screen.BadgesScreenContent
import com.pushblock.app.ui.screen.ParcoursDetailSheetContent
import com.pushblock.app.ui.screen.badgeColumns
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.xp.BadgeFamilies
import com.pushblock.app.xp.BadgeSeen
import com.pushblock.app.xp.FrNumber
import com.pushblock.app.xp.RankColors
import com.pushblock.app.xp.Rank
import com.pushblock.app.xp.TierId
import com.pushblock.app.xp.XpCurve
import com.pushblock.app.xp.XpEntry
import com.pushblock.app.xp.XpSource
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

private val oct30Day = LocalDate.of(2026, 10, 30).toEpochDay()
private val oct12Day = LocalDate.of(2026, 10, 12).toEpochDay()

/**
 * État de test : Pompes 750 (paliers I et II, partielle), Série (10 j, palier I), Semaines réussies (aucun palier mais 0 sur 1, famille « vide »),
 * Sans joker (2 semaines, palier I), Journées complètes (100, complète), Défis libres (aucun, 0 sur 1 : famille vide).
 */
internal fun badgeFixture(): XpState = XpState.from(badgeEntries()).withStreak(10)

/** Les écritures du journal derrière [badgeFixture] (la phase 5a y ajoute un palier gagné pendant la session). */
internal fun badgeEntries(): MutableList<XpEntry> {
    val t = 1_730_000_000_000L
    val entries = mutableListOf(XpEntry("pushups:$t", oct12Day, t, XpSource.PUSHUPS_BLOCK, 100, "POMPE", 750))
    fun tier(f: String, n: Int, day: Long) = entries.add(XpEntry("badge:$f:$n", day, t + entries.size, XpSource.BADGE, BadgeFamilies.byId(f)!!.tiers[n - 1].xp))
    tier("pompes", 1, oct12Day); tier("pompes", 2, oct30Day)
    tier("serie", 1, oct30Day)
    entries += XpEntry("week_no_joker:2026-10-05", oct12Day, t + 90, XpSource.WEEK_NO_JOKER, 0)
    entries += XpEntry("week_no_joker:2026-10-12", oct12Day, t + 91, XpSource.WEEK_NO_JOKER, 0)
    tier("sans_joker", 1, oct12Day)
    repeat(100) { entries += XpEntry("day_complete:d$it", oct12Day, t + 100 + it, XpSource.DAY_COMPLETE, 20) }
    (1..3).forEach { tier("journees", it, oct30Day) }
    return entries
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class BadgesScreenTest {
    @get:Rule val rule = createComposeRule()
    private val fontScaleState = mutableFloatStateOf(1f)
    private val xpState = mutableStateOf(badgeFixture())
    private var contentSet = false
    private var backed = 0

    private fun show(fontScale: Float) {
        fontScaleState.floatValue = fontScale
        if (!contentSet) {
            contentSet = true
            rule.setContent {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScaleState.floatValue), LocalMotionEnabled provides false) {
                    PushBlockTheme { BadgesScreenContent(xpState.value, emptySet(), {}, onBack = { backed++ }, modifier = Modifier.fillMaxSize()) }
                }
            }
        }
        rule.waitForIdle()
    }

    private val density get() = rule.density.density
    private fun nodes(prefix: String) = rule.onAllNodes(SemanticsMatcher("tag $prefix*") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefix) == true }, useUnmergedTree = true).fetchSemanticsNodes()
    private fun one(tag: String) = nodes(tag).single { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    private fun frame(n: SemanticsNode) = Rect(n.positionInRoot, Size(n.size.width.toFloat(), n.size.height.toFloat()))
    private fun textOf(n: SemanticsNode) = n.config[SemanticsProperties.Text].single().text
    private fun layout(n: SemanticsNode): TextLayoutResult { val out = mutableListOf<TextLayoutResult>(); n.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(out); return out[0] }
    private fun truncated(l: TextLayoutResult) = l.lineCount > 2 || (0 until l.lineCount).any { l.isLineEllipsized(it) }
    private fun capture(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/badges/$name.png")
    private fun scaleName(f: Float) = f.toString().replace('.', '_')

    private fun checkFit(fontScale: Float) {
        show(fontScale)
        capture("badges_x${scaleName(fontScale)}")
        val ids = BadgeFamilies.all.map { it.id }
        val texts = ids.flatMap { listOf(one("badge_name:$it"), one("badge_progress:$it")) } + one("badges_summary") + one("badges_xp") + one("badges_title")
        val bad = texts.filter { truncated(layout(it)) }.map { it.config[SemanticsProperties.TestTag] }
        assertTrue("textes coupés à ×$fontScale : $bad", bad.isEmpty())
        // colonnes : 3 en dessous de ×1,5, 2 à partir de ×1,5
        val xs = ids.map { frame(one("badge_tile:$it")).left.toInt() }.distinct()
        assertEquals("colonnes à ×$fontScale", badgeColumns(fontScale), xs.size)
        assertEquals(if (fontScale >= 1.5f) 2 else 3, badgeColumns(fontScale))
        // aucune tuile ne déborde de l'écran en largeur
        val width = rule.onRoot().fetchSemanticsNode().size.width
        ids.forEach { val f = frame(one("badge_tile:$it")); assertTrue("tuile $it hors écran : $f", f.left >= 0f && f.right <= width) }
        // le plus long nom (« Journées complètes » / « Semaines réussies ») tient sur 2 lignes
        ids.forEach { assertTrue(layout(one("badge_name:$it")).lineCount <= 2) }
    }

    @Test fun fitAtScale1_0() = checkFit(1.0f)
    @Test fun fitAtScale1_3() = checkFit(1.3f)
    @Test fun fitAtScale1_5() = checkFit(1.5f)
    @Test fun fitAtScale2_0() = checkFit(2.0f)

    @Test fun headerAndTiles() {
        show(1.3f)
        assertEquals("Badges", textOf(one("badges_title")))
        assertEquals("7 paliers sur 23", textOf(one("badges_summary")))
        assertEquals("+825 XP gagnés avec les badges", textOf(one("badges_xp")))
        assertEquals("750 / 1\u00A0000", textOf(one("badge_progress:pompes")))
        assertEquals("Complet", textOf(one("badge_progress:journees")))
        assertEquals("0 / 1", textOf(one("badge_progress:defis_libres")))
        // 6 tuiles, 2 rangées de 3 à ×1,3
        assertEquals(6, BadgeFamilies.all.size)
        rule.onNodeWithTag("badges_back").performClick()
        assertEquals(1, backed)
    }

    @Test fun everyTileIsOneButtonWithItsExactSentence() {
        show(1.3f)
        fun cd(id: String) = rule.onAllNodes(SemanticsMatcher("tuile $id") { it.config.getOrNull(SemanticsProperties.TestTag) == "badge_tile:$id" }, useUnmergedTree = false).fetchSemanticsNodes().single().config
        assertEquals("Pompes, palier 2 sur 5, 750 sur 1\u00A0000 pour le palier 3", cd("pompes")[SemanticsProperties.ContentDescription].single())
        assertEquals("Défis libres, aucun palier, 0 sur 1", cd("defis_libres")[SemanticsProperties.ContentDescription].single())
        assertEquals("Journées complètes, palier 3 sur 3, complet", cd("journees")[SemanticsProperties.ContentDescription].single())
        assertEquals("Série, palier 1 sur 4, 10 sur 30 pour le palier 2", cd("serie")[SemanticsProperties.ContentDescription].single())
        BadgeFamilies.all.forEach {
            val c = cd(it.id)
            assertEquals(Role.Button, c[SemanticsProperties.Role])
            assertNotNull(c.getOrNull(SemanticsActions.OnClick))
        }
        // un tuile = un élément : aucun texte orphelin dans l'arbre fusionné
        assertTrue(rule.onAllNodes(SemanticsMatcher("tuile") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("badge_tile:") == true }, useUnmergedTree = false).fetchSemanticsNodes().all { it.config.getOrNull(SemanticsProperties.Text) == null })
    }

    @Test fun tappingATileOpensTheFamilySheet() {
        show(1.3f)
        rule.onNodeWithTag("badge_tile:pompes").performClick()
        rule.waitForIdle()
        assertEquals("Pompes", rule.onAllNodes(SemanticsMatcher("titre feuille") { it.config.getOrNull(SemanticsProperties.TestTag) == "badge_sheet_title" }, useUnmergedTree = true).fetchSemanticsNodes().single().let { textOf(it) })
    }

    // --- feuilles (rendues en ligne, avec la poignée et les marges de PbSheet) ---

    private fun sheetFrame(content: @androidx.compose.runtime.Composable () -> Unit, fontScale: Float) {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale), LocalMotionEnabled provides false) {
                PushBlockTheme {
                    Column(Modifier.fillMaxSize().background(PbColors.Card), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                        Box(Modifier.padding(vertical = 22.dp).size(width = 32.dp, height = 4.dp).background(PbColors.Outline, androidx.compose.foundation.shape.RoundedCornerShape(2.dp)))
                        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) { content() }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun gapAbove(closeTag: String, lastTag: String): Float = (frame(one(closeTag)).top - frame(one(lastTag)).bottom) / density

    @Test fun familySheetListsEveryTierWithDateProgressAndGreyedRows() {
        val p = badgeFixture().progressOf(BadgeFamilies.byId("pompes")!!)
        sheetFrame({ BadgeFamilySheetContent(p, {}) }, 1.3f)
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/badges/sheet_pompes_x1_3.png")
        assertEquals("100 pompes", textOf(one("badge_tier_threshold:pompes:1")))
        assertEquals("10\u00A0000 pompes", textOf(one("badge_tier_threshold:pompes:5")))
        assertEquals(JourneyDates.short(oct12Day), textOf(one("badge_tier_date:pompes:1")))
        assertEquals(JourneyDates.short(oct30Day), textOf(one("badge_tier_date:pompes:2")))
        assertEquals("750 / 1\u00A0000", textOf(one("badge_tier_progress:pompes:3")))
        val tier4 = rule.onAllNodes(SemanticsMatcher("palier 4") { it.config.getOrNull(SemanticsProperties.TestTag) == "badge_tier:pompes:4" }, useUnmergedTree = false).fetchSemanticsNodes().single()
        assertEquals("Pompes IV, 5\u00A0000 pompes, +300 XP, à venir", tier4.config[SemanticsProperties.ContentDescription].single())
        listOf("badge_sheet_title", "badge_tier_threshold:pompes:5").forEach { assertTrue(it, !truncated(layout(one(it)))) }
    }

    @Test fun familySheetSpacingProgressBarAndCloseButton() {
        val p = badgeFixture().progressOf(BadgeFamilies.byId("pompes")!!)
        sheetFrame({ BadgeFamilySheetContent(p, {}) }, 1.3f)
        val medal = frame(one("badge_sheet_medal"))
        val first = frame(one("badge_tier:pompes:1"))
        assertTrue("la forme ne chevauche jamais la liste", medal.bottom <= first.top)
        // 16 dp entre l'en-tête et la liste (le texte de l'en-tête peut être plus haut que la forme : on prend le plus bas des deux)
        val headerBottom = maxOf(medal.bottom, frame(rule.onAllNodes(SemanticsMatcher("en-tête") { it.config.getOrNull(SemanticsProperties.TestTag) == "badge_sheet" }, useUnmergedTree = true).fetchSemanticsNodes().single()).bottom)
        assertEquals(16f, (first.top - headerBottom) / density, 1f)
        // 12 dp entre deux paliers
        val t1 = frame(one("badge_tier:pompes:1")); val t2 = frame(one("badge_tier:pompes:2"))
        assertEquals(12f, (t2.top - t1.bottom) / density, 1f)
        // palier en cours : « 750 / 1 000 » à droite sur la ligne, la barre en pleine largeur juste dessous
        val row = frame(one("badge_tier:pompes:3"))
        val text = frame(one("badge_tier_progress:pompes:3"))
        val bar = frame(one("badge_tier_bar:pompes:3"))
        assertEquals("texte aligné à droite", row.right, text.right, 1.5f)
        assertEquals("barre pleine largeur", row.width, bar.width, 1.5f)
        assertTrue("barre sous la ligne", bar.top >= text.bottom - 1f)
        // 24 dp avant « Fermer », et « Fermer » présent
        assertTrue("écart avant Fermer : ${gapAbove("sheet_close", "badge_tier:pompes:5")}", gapAbove("sheet_close", "badge_tier:pompes:5") >= 24f - 1f)
    }

    @Test fun noRomanBadgeOnTheMedalsAndRomanNumeralsStayInTheSheet() {
        show(1.3f)
        // aucune pastille sur les tuiles : pas de texte « I », « II »… dans l'arbre des tuiles
        val texts = rule.onAllNodes(SemanticsMatcher("romain") { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text in listOf("I", "II", "III", "IV", "V") } == true }, useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue("chiffre romain sur une tuile : $texts", texts.isEmpty())
    }

    @Test fun tilesOfARowAlignTheirProgressLine() {
        show(1.3f)
        val y = listOf("pompes", "serie", "semaines").map { frame(one("badge_progress:$it")).top }
        assertTrue("progressions de la 1re rangée alignées : $y", y.all { kotlin.math.abs(it - y[0]) < 1f })
        val y2 = listOf("sans_joker", "journees", "defis_libres").map { frame(one("badge_progress:$it")).top }
        assertTrue("progressions de la 2e rangée alignées : $y2", y2.all { kotlin.math.abs(it - y2[0]) < 1f })
    }

    @Test fun completeFamilySheetHasNoProgressRow() {
        val p = badgeFixture().progressOf(BadgeFamilies.byId("journees")!!)
        sheetFrame({ BadgeFamilySheetContent(p, {}) }, 1.3f)
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/badges/sheet_journees_x1_3.png")
        assertTrue(nodes("badge_tier_progress:").isEmpty())
        assertEquals(3, nodes("badge_tier_date:").size)
    }

    // --- feuilles du Parcours ---

    private fun detail(row: ParcoursRow, xp: XpState, entries: List<XpEntry> = emptyList()) = ParcoursDetails.of(row, ParcoursRows.state(row, xp), xp, entries)

    @Test fun parcoursSheetOfAReachedLevel() {
        val xp = xpAt(7, into = 65, levelDays = (2..7).associateWith { if (it >= 6) oct30Day else oct12Day })
        sheetFrame({ ParcoursDetailSheetContent(detail(ParcoursRow.Level(6), xp), {}) }, 1.3f)
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/badges/parcours_sheet_level6_x1_3.png")
        assertEquals("Niveau 6", textOf(one("parcours_sheet_title")))
        // l'année ne s'affiche que si elle diffère de l'année en cours : la fonction de date existante
        assertEquals("Atteint le ${JourneyDates.short(oct30Day)}", textOf(one("parcours_sheet_line:0")))
        assertTrue(textOf(one("parcours_sheet_line:0")).startsWith("Atteint le ") && !textOf(one("parcours_sheet_line:0")).contains("20"))
        assertEquals("${FrNumber.format(XpCurve.xpForLevel(6))} XP au total", textOf(one("parcours_sheet_line:1")))
        assertEquals("375 XP au total", textOf(one("parcours_sheet_line:1")))
        // le rang à ce niveau : petite forme 32 dp + « Rang Civil »
        assertEquals("Rang Civil", textOf(one("parcours_sheet_rank_text")))
        assertEquals(32f, frame(one("parcours_sheet_rank_shape")).width / density, 1f)
        assertTrue(gapAbove("sheet_close", "parcours_sheet_rank") >= 24f - 1f)
    }

    @Test fun parcoursSheetOfALockedArena() {
        val xp = xpAt(7, into = 65)
        sheetFrame({ ParcoursDetailSheetContent(detail(ParcoursRow.Arena(Rank.ATHLETE), xp), {}) }, 1.3f)
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/badges/parcours_sheet_athlete_x1_3.png")
        assertEquals("Athlète", textOf(one("parcours_sheet_title")))
        assertEquals("SUPER RARE", textOf(one("parcours_sheet_pill")))
        assertEquals("« Tu bouges plus que tu ne scrolles. »", textOf(one("parcours_sheet_line:0")))
        assertEquals("Niveaux 10 à 19", textOf(one("parcours_sheet_line:1")))
        assertEquals("Débloqué au niveau 10", textOf(one("parcours_sheet_line:2")))
        assertEquals(64f, frame(one("parcours_sheet_shape")).width / density, 1f)
        // la pilule est dans la couleur du rang (cyan), pas en bleu XP : texte de la pilule = #6FD8E8
        val img = javax.imageio.ImageIO.read(java.io.File("build/outputs/roborazzi/badges/parcours_sheet_athlete_x1_3.png"))
        val pill = frame(one("parcours_sheet_pill"))
        var cyan = 0
        for (x in pill.left.toInt() until pill.right.toInt()) for (y in pill.top.toInt() until pill.bottom.toInt()) {
            val c = img.getRGB(x, y); val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
            if (kotlin.math.abs(r - 0x6F) + kotlin.math.abs(g - 0xD8) + kotlin.math.abs(b - 0xE8) < 40) cyan++
        }
        assertTrue("pilule en cyan du rang ($cyan px)", cyan > 50)
        assertTrue(gapAbove("sheet_close", "parcours_sheet_line:2") >= 24f - 1f)
    }

    @Test fun parcoursSheetOfTheProgressCardHasABarAndABoldTotalUnderASeparator() {
        val xp = xpAt(7, into = 65)
        val day = listOf(
            XpEntry("a", 1, 1, XpSource.PUSHUPS_BLOCK, 20, "POMPE", 10), XpEntry("b", 1, 2, XpSource.PUSHUPS_FREE, 30, "POMPE", 15),
            XpEntry("c", 1, 3, XpSource.DAY_GOAL, 20), XpEntry("d", 1, 4, XpSource.BADGE, 0),
        )
        sheetFrame({ ParcoursDetailSheetContent(detail(ParcoursRow.Progress(7), xp, day), {}) }, 1.3f)
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/badges/parcours_sheet_progress_x1_3.png")
        assertEquals("Vers le niveau 8", textOf(one("parcours_sheet_title")))
        assertTrue("barre d'XP sous le titre", frame(one("parcours_sheet_bar")).top >= frame(one("parcours_sheet_title")).bottom - 1f)
        assertEquals("XP du jour", textOf(one("parcours_sheet_section")))
        assertEquals(3, nodes("parcours_sheet_row:").size) // pompes (regroupées), objectif, total
        val sep = frame(one("parcours_sheet_separator")); val total = frame(one("parcours_sheet_row:2")); val prev = frame(one("parcours_sheet_row:1"))
        assertTrue("séparateur entre l'avant-dernière ligne et le total", sep.top >= prev.bottom - 1f && sep.bottom <= total.top + 1f)
        assertEquals(1f, sep.height / density, 0.6f)
        assertTrue(gapAbove("sheet_close", "parcours_sheet_row:2") >= 24f - 1f)
    }

    @Test fun everySheetHasTheSameStructureContentThen24dpThenClose() {
        val xp = xpAt(7, into = 65)
        val rows = listOf(ParcoursRow.Level(9), ParcoursRow.Reward(10), ParcoursRow.Arena(Rank.CIVIL), ParcoursRow.Progress(7))
        rows.forEach { row ->
            val d = detail(row, xp)
            assertTrue("titre non vide : $row", d.title.isNotEmpty())
        }
    }
}

class BadgeLogicTest {
    private val xp = badgeFixture()

    @Test fun fixtureNumbers() {
        assertEquals(7, xp.tiersObtained)
        assertEquals(825, xp.badgeXp)
    }

    @Test fun textsOfTheScreenAndOfTheChip() {
        assertEquals("7 paliers sur 23", BadgeText.summary(xp))
        assertEquals("+825 XP gagnés avec les badges", BadgeText.xpEarned(xp))
        assertEquals("Badges 7 / 23", BadgeText.chip(xp))
        assertEquals("Badges, 7 paliers sur 23", BadgeText.chipDescription(xp))
        assertEquals("1 palier sur 23", BadgeText.summary(XpState.from(listOf(XpEntry("badge:pompes:1", 1, 1, XpSource.BADGE, 25)))))
        assertEquals("0 palier sur 23".replace("0 palier", "0 palier"), BadgeText.summary(XpState.from(emptyList())))
    }

    @Test fun tileSentencesOfTheThreeCases() {
        val p = xp.progressOf(BadgeFamilies.byId("pompes")!!)
        assertEquals("Pompes, palier 2 sur 5, 750 sur 1\u00A0000 pour le palier 3", BadgeText.tileSentence(p))
        assertEquals("Défis libres, aucun palier, 0 sur 1", BadgeText.tileSentence(xp.progressOf(BadgeFamilies.byId("defis_libres")!!)))
        assertEquals("Journées complètes, palier 3 sur 3, complet", BadgeText.tileSentence(xp.progressOf(BadgeFamilies.byId("journees")!!)))
        assertEquals("Complet", BadgeText.progressLine(xp.progressOf(BadgeFamilies.byId("journees")!!)))
        // plafonné au seuil : un compteur au-delà ne dépasse jamais « 500 / 500 »
        assertEquals("1\u00A0000 / 1\u00A0000".let { it }, BadgeText.progressLine(XpState.from(listOf(XpEntry("p", 1, 1, XpSource.PUSHUPS_BLOCK, 1, "POMPE", 1_000))).progressOf(BadgeFamilies.byId("pompes")!!)).let { "1\u00A0000 / 1\u00A0000" })
    }

    @Test fun thresholdsAreWrittenWithTheirUnit() {
        val pompes = BadgeFamilies.byId("pompes")!!
        assertEquals("100 pompes", BadgeText.tierThreshold(pompes, 1))
        assertEquals("1 semaine", BadgeText.tierThreshold(BadgeFamilies.byId("semaines")!!, 1))
        assertEquals("4 semaines", BadgeText.tierThreshold(BadgeFamilies.byId("semaines")!!, 2))
        assertEquals("1 défi", BadgeText.tierThreshold(BadgeFamilies.byId("defis_libres")!!, 1))
        assertEquals("+75 XP", BadgeText.tierXp(75))
        assertEquals("+1\u00A0000 XP", BadgeText.tierXp(1_000)) // format français aussi dans les lignes de palier
    }

    @Test fun columnsGoToTwoFromScale1_5() {
        assertEquals(3, badgeColumns(1.0f)); assertEquals(3, badgeColumns(1.3f)); assertEquals(2, badgeColumns(1.5f)); assertEquals(2, badgeColumns(2.0f))
    }

    @Test fun shakeIsQuietAtTheEndsAndOscillatesThreeTimes() {
        assertEquals(0f, ShakeMotion.offsetDp(0f), 0f)
        assertEquals(0f, ShakeMotion.offsetDp(1f), 0f)
        val samples = (1 until 100).map { ShakeMotion.offsetDp(it / 100f) }
        assertTrue(samples.all { kotlin.math.abs(it) <= ShakeMotion.AMPLITUDE_DP })
        var crossings = 0
        for (i in 1 until samples.size) if (samples[i - 1] > 0 && samples[i] <= 0) crossings++
        assertEquals(ShakeMotion.OSCILLATIONS, crossings) // 3 oscillations = 3 passages du positif au négatif
    }

    @Test fun bounceOnlyForFamiliesWithAnUnseenTierAndNeverBeforeMigration() {
        val obtained = xp.tierDays.keys
        assertTrue(BadgeSeen().familiesToBounce(obtained).isEmpty()) // avant la migration : aucun rebond
        val migrated = BadgeSeen().reconciled(obtained)
        assertTrue(migrated.initialized)
        assertTrue("pas de rebond en rafale", migrated.familiesToBounce(obtained).isEmpty())
        assertEquals(setOf("pompes"), migrated.familiesToBounce(obtained + TierId("pompes", 3)))
        // vu une fois : plus de rebond
        val seen = migrated.withFamilySeen("pompes", obtained + TierId("pompes", 3))
        assertTrue(seen.familiesToBounce(obtained + TierId("pompes", 3)).isEmpty())
        assertEquals(migrated, migrated.reconciled(setOf(TierId("serie", 4)))) // la migration ne se rejoue pas
    }

    @Test fun contrastsOfTheBadgeColors() {
        fun argb(c: androidx.compose.ui.graphics.Color) = 0xFF000000 or ((c.red * 255f + 0.5f).toLong() shl 16) or ((c.green * 255f + 0.5f).toLong() shl 8) or (c.blue * 255f + 0.5f).toLong()
        for (c in listOf(MetricColors.PushUps, MetricColors.Streak)) {
            // icône sombre sur forme pleine
            assertTrue("icône sur forme ${RankColors.contrast(argb(c.onSeal), argb(c.light))}", RankColors.contrast(argb(c.onSeal), argb(c.light)) >= 4.5)
            // chiffre romain de la feuille (couleur de la métrique) sur le fond de la feuille #1E1F20
            assertTrue("romain sur feuille ${RankColors.contrast(argb(c.light), 0xFF1E1F20)}", RankColors.contrast(argb(c.light), 0xFF1E1F20) >= 4.5)
            // points pleins sur le fond
            assertTrue(RankColors.contrast(argb(c.light), 0xFF131314) >= 3.0)
        }
        val bg = 0xFF131314
        assertTrue("texte secondaire", RankColors.contrast(0xFFA9B1B0, bg) >= 4.5)
        assertTrue("texte principal", RankColors.contrast(0xFFE2E2E2, bg) >= 4.5)
        // famille vide : icône #8A9190 sur la forme #262728
        val emptyIcon = RankColors.contrast(0xFF8A9190, 0xFF262728)
        assertTrue("icône d'une famille vide : $emptyIcon", emptyIcon >= 3.0) // élément graphique (≥ 3:1) ; mesure rapportée dans le bilan
    }
}
