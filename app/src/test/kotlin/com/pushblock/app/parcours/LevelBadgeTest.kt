package com.pushblock.app.parcours

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.home.HomeLogic
import com.pushblock.app.mouvement.XpFillFrame
import com.pushblock.app.ui.components.LevelBadgeDims
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.levelBadgeSentence
import com.pushblock.app.ui.screen.HomeTopRow
import com.pushblock.app.ui.screen.HomeTopRowDims
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PushBlockTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Rangée du haut de l'Accueil (phase 3, corrections du 31/10/2026) : badge de niveau à gauche, flamme indépendante à sa droite, titre centré,
 * côté droit VIDE. Deux variantes de la barre d'XP (dessous / à droite) testées aux échelles ×1,0 / 1,3 / 1,5 / 2,0.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class LevelBadgeTest {
    @get:Rule val rule = createComposeRule()

    private val density get() = rule.density.density
    private fun node(tag: String): SemanticsNode =
        rule.onAllNodes(SemanticsMatcher("tag $tag") { it.config.getOrNull(SemanticsProperties.TestTag) == tag }, useUnmergedTree = true).fetchSemanticsNodes().single()
    private fun frame(n: SemanticsNode) = Rect(n.positionInRoot, Size(n.size.width.toFloat(), n.size.height.toFloat()))
    private fun textNode(text: String) = rule.onAllNodes(SemanticsMatcher("text $text") { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == text } == true }, useUnmergedTree = true).fetchSemanticsNodes().first()

    private val xpState = mutableStateOf(xpAt(10, 175))
    private val scaleState = androidx.compose.runtime.mutableFloatStateOf(1f)
    private val streakState = androidx.compose.runtime.mutableIntStateOf(1)
    private val belowState = mutableStateOf(true)
    private val serieState = androidx.compose.runtime.mutableFloatStateOf(HomeTopRowDims.SerieScale)
    private var contentSet = false

    private fun show(level: Int, into: Int, fontScale: Float, streak: Int = 1, below: Boolean = true, serie: Float = HomeTopRowDims.SerieScale) {
        serieState.floatValue = serie
        xpState.value = xpAt(level, into); scaleState.floatValue = fontScale; streakState.intValue = streak; belowState.value = below
        if (!contentSet) {
            contentSet = true
            rule.setContent {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scaleState.floatValue), LocalMotionEnabled provides false) {
                    PushBlockTheme {
                        Column(Modifier.fillMaxSize().background(PbColors.Background).padding(horizontal = 16.dp, vertical = 8.dp)) {
                            val xp = xpState.value
                            HomeTopRow(streakState.intValue, xp, XpFillFrame.posed(xp), onDevTools = {}, onStreak = {}, onLevel = {}, barBelow = belowState.value, serieScale = serieState.floatValue)
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    /** Vrai si le titre est tronqué (« … ») : lu dans la mise en page réelle du texte. */
    private fun titleOverflows(): Boolean {
        val results = mutableListOf<TextLayoutResult>()
        textNode("PushBlock").config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.first().hasVisualOverflow
    }

    private val inkReport = StringBuilder("variante;échelle;niveau;série;facteur série;marge d'encre minimale (% de la forme)\n")

    /**
     * Marge minimale (en % de la largeur de la forme) entre la zone d'ENCRE du numéro et le cadre de la forme, mesurée sur les pixels de la capture :
     * le fond hors forme est repéré par remplissage depuis le bord du cadre, l'intérieur de la forme est érodé de 2 px (bord anti-crénelé), et l'encre
     * = pixels intérieurs nettement plus sombres que le remplissage (seuil à mi-chemin entre la luminance médiane du remplissage et la plus sombre).
     */
    private fun inkMarginPercent(png: File, shape: Rect): Float {
        val img = javax.imageio.ImageIO.read(png)
        val x0 = shape.left.toInt(); val y0 = shape.top.toInt(); val w = shape.width.toInt(); val h = shape.height.toInt()
        val bg = PbColors.Background.toArgb()
        fun rgb(x: Int, y: Int) = img.getRGB(x0 + x, y0 + y)
        fun r(c: Int) = (c shr 16) and 255
        fun g(c: Int) = (c shr 8) and 255
        fun b(c: Int) = c and 255
        fun lum(c: Int) = 0.299f * r(c) + 0.587f * g(c) + 0.114f * b(c)
        fun nearBg(c: Int) = Math.abs(r(c) - r(bg)) + Math.abs(g(c) - g(bg)) + Math.abs(b(c) - b(bg)) < 30
        val outside = Array(h) { BooleanArray(w) }
        val queue = ArrayDeque<Int>()
        fun push(x: Int, y: Int) { if (x in 0 until w && y in 0 until h && !outside[y][x] && nearBg(rgb(x, y))) { outside[y][x] = true; queue.add(y * w + x) } }
        for (x in 0 until w) { push(x, 0); push(x, h - 1) }
        for (y in 0 until h) { push(0, y); push(w - 1, y) }
        while (queue.isNotEmpty()) { val p = queue.removeFirst(); val x = p % w; val y = p / w; push(x + 1, y); push(x - 1, y); push(x, y + 1); push(x, y - 1) }
        // intérieur érodé de 2 px
        fun interior(x: Int, y: Int): Boolean {
            for (dy in -2..2) for (dx in -2..2) { val xx = x + dx; val yy = y + dy; if (xx !in 0 until w || yy !in 0 until h || outside[yy][xx]) return false }
            return true
        }
        val lums = ArrayList<Float>(); val inside = Array(h) { BooleanArray(w) }
        for (y in 0 until h) for (x in 0 until w) if (interior(x, y)) { inside[y][x] = true; lums.add(lum(rgb(x, y))) }
        require(lums.isNotEmpty()) { "forme introuvable dans la capture" }
        lums.sort()
        val median = lums[lums.size / 2]; val darkest = lums.first()
        val threshold = darkest + 0.5f * (median - darkest)
        var minX = w; var maxX = -1; var minY = h; var maxY = -1
        for (y in 0 until h) for (x in 0 until w) if (inside[y][x] && lum(rgb(x, y)) < threshold) {
            if (x < minX) minX = x; if (x > maxX) maxX = x; if (y < minY) minY = y; if (y > maxY) maxY = y
        }
        require(maxX >= 0) { "aucune encre de numéro trouvée" }
        val margin = minOf(minX, w - 1 - maxX, minY, h - 1 - maxY)
        return margin * 100f / w
    }

    /** Écrit les marges d'encre relevées pendant ce test (une ligne par vérification). */
    private fun writeInkReport(name: String) {
        File("build/outputs/roborazzi/home").mkdirs()
        File("build/outputs/roborazzi/home/$name").writeText(inkReport.toString())
    }

    /** sp → px comme Android : conversion NON linéaire de l'échelle de police (Density(densité, échelle) de Compose). */
    private fun spPx(sp: Float, fontScale: Float): Float = with(Density(density, fontScale)) { sp.sp.toPx() }

    private fun tag(v: Boolean) = if (v) "dessous" else "droite"
    private fun scaleTag(s: Float) = s.toString().replace('.', '_')

    private data class Row(val badge: Rect, val title: Rect, val flame: Rect, val visualRight: Float, val overflow: Boolean)

    private fun check(fontScale: Float, level: Int = 10, into: Int = 175, streak: Int = 1, below: Boolean = true, serie: Float = HomeTopRowDims.SerieScale): Row {
        show(level, into, fontScale, streak, below, serie)
        val capturePath = "build/outputs/roborazzi/home/home_${tag(below)}_x${scaleTag(fontScale)}_L$level${if (streak != 1) "_s$streak" else ""}${if (serie != HomeTopRowDims.SerieScale) "_k${(serie * 100).toInt()}" else ""}.png"
        rule.onRoot().captureRoboImage(capturePath)
        val badge = frame(node("home_level_badge"))
        val title = frame(textNode("PushBlock"))
        val flame = frame(node("home_streak"))
        val shape = frame(node("home_level_shape"))
        val bar = frame(node("home_level_bar"))
        val visualRight = maxOf(shape.right, bar.right)
        val width = rule.onRoot().fetchSemanticsNode().size.width.toFloat()
        val ctx = "×$fontScale ${tag(below)} série×$serie"
        // Ordre et absence de chevauchement : badge < flamme < titre, côté droit vide.
        assertTrue("$ctx le badge ne touche pas la flamme : $badge / $flame", badge.right <= flame.left)
        assertTrue("$ctx la flamme ne touche pas le titre : $flame / $title", flame.right <= title.left)
        assertTrue("$ctx badge et flamme sont deux éléments distincts", frame(node("home_level_badge")) != frame(node("home_streak")))
        // Zones tactiles ≥ 48 dp, chacune la sienne.
        assertTrue("$ctx zone du badge ≥ 48 dp", badge.height >= 48f * density - 1f && badge.width >= 48f * density - 1f)
        assertTrue("$ctx zone de la flamme ≥ 48 dp", flame.height >= 48f * density - 1f && flame.width >= 48f * density - 1f)
        // Spec de la forme et de la barre (pas comparées à Liftoff) : forme ≥ 32 dp, barre de 4 dp ; dessous, longueur = largeur de la forme.
        assertTrue("$ctx forme ≥ 32 dp", shape.width >= 32f * density - 1f)
        assertEquals("$ctx barre de 4 dp", 4f, bar.height / density, 0.1f)
        if (below) {
            assertEquals("$ctx barre dessous : même largeur que la forme", shape.width, bar.width, 1f)
            assertTrue("$ctx barre sous la forme", bar.top >= shape.bottom)
        } else {
            assertTrue("$ctx barre à droite de la forme", bar.left >= shape.right)
        }
        // Flamme centrée dans l'espace libre entre le badge et le titre : même espace des deux côtés (encre à encre, ±1 dp) et ≥ 16 dp avant le titre.
        val icon = frame(node("home_streak_icon")); val count = frame(node("home_streak_count"))
        val gapL = (icon.left + HomeTopRowDims.flameInkInsetStart(scaleState.floatValue, serieState.floatValue).value * density - visualRight) / density
        val gapR = (title.left + HomeTopRowDims.TitleInkStartEm * spPx(20f, scaleState.floatValue) - (count.right - HomeTopRowDims.NumberInkEndEm * spPx(HomeTopRowDims.NumberSp, scaleState.floatValue) * serieState.floatValue)) / density
        assertEquals("$ctx espace égal des deux côtés de la flamme (gauche $gapL / droite $gapR dp)", gapL, gapR, 1f)
        assertTrue("$ctx au moins 16 dp entre le nombre et le titre ($gapR)", gapR >= HomeTopRowDims.MinFlameToTitle.value - 0.5f)
        assertFalse("$ctx le titre est abrégé", titleOverflows())
        // Le côté droit reste vide : rien à droite du titre ni de la flamme.
        assertTrue("$ctx dans l'écran", badge.left >= 0f && title.right <= width && flame.right <= width)
        // Numéro dans la forme : VRAIE zone d'encre lue dans les pixels de la capture (contour des chiffres), marge ≥ 6 % de la forme de chaque côté.
        val margin = inkMarginPercent(File(capturePath), shape)
        inkReport.append("${tag(below)};×$fontScale;niveau $level;série $streak;série×$serie;%.1f %%\n".format(margin))
        assertTrue("$ctx niveau $level : le numéro est à ${"%.1f".format(margin)} % d'un bord de la forme (minimum 6 %)", margin >= 6f)
        return Row(badge, title, flame, visualRight, titleOverflows())
    }

    @Test fun at1_0() { for (b in listOf(true, false)) check(1.0f, below = b) }
    @Test fun at1_3() { for (b in listOf(true, false)) check(1.3f, below = b) }
    @Test fun at1_5() { for (b in listOf(true, false)) check(1.5f, below = b) }
    @Test fun at2_0() { for (b in listOf(true, false)) check(2.0f, below = b) }
    @Test fun at2_0Level10And50() { check(2.0f, 10, 175); check(2.0f, 50, 0) }
    @Test fun at2_0WithAThreeDigitStreak() { check(2.0f, streak = 365) }
    @Test fun gigachadAndBigLevels() { check(1.3f, 50, 0); check(1.3f, 120, 10); check(2.0f, 120, 10) }
    @Test fun streakAtZeroStillFits() { check(1.3f, streak = 0); check(2.0f, streak = 0) }

    /** Variante « dessous » (installée sur le téléphone) : à ×1,0, ×1,3 et ×1,5 le titre tient en entier ET reste centré sur l'écran. */
    @Test fun belowVariantKeepsTheTitleWholeAndCenteredUpToScale1_3() {
        val width = { rule.onRoot().fetchSemanticsNode().size.width.toFloat() }
        for (scale in listOf(1.0f, 1.3f, 1.5f)) {
            val r = check(scale, below = true)
            assertFalse("×$scale dessous : le titre est abrégé", r.overflow)
            assertEquals("×$scale dessous : titre centré sur l'écran", width() / 2f, (r.title.left + r.title.right) / 2f, 1.5f)
        }
    }

    @Test fun titleStaysWholeAtScale1_5And2_0InTheBelowVariantWhenItFits() {
        // Aucun chevauchement dans tous les cas ; l'abréviation n'est tolérée qu'au-delà de ×1,3 (relevé dans le rapport).
        for (scale in listOf(1.5f, 2.0f)) {
            val r = check(scale, streak = 365, below = true)
            assertTrue(r.flame.right <= r.title.left)
        }
    }

    /** Rapport des deux variantes (titre abrégé ? décalage par rapport au centre ?) : build/outputs/roborazzi/home/rapport_variantes.txt. */
    @Test fun reportBothVariants() {
        val out = StringBuilder("variante;échelle;titre abrégé;décalage du titre / centre écran (dp);espace badge→flamme (dp);espace nombre→titre (dp);hauteur de la rangée (dp)\n")
        for (b in listOf(true, false)) for (s in listOf(1.0f, 1.3f, 1.5f, 2.0f)) {
            val r = check(s, below = b)
            val width = rule.onRoot().fetchSemanticsNode().size.width.toFloat()
            out.append("${tag(b)};×$s;${if (r.overflow) "OUI" else "non"};%.1f;%.1f;%.1f;%.1f\n".format(
                (r.title.left + r.title.right - width) / 2f / density,
                (frame(node("home_streak_icon")).left + HomeTopRowDims.flameInkInsetStart(scaleState.floatValue, serieState.floatValue).value * density - r.visualRight) / density,
                (r.title.left + HomeTopRowDims.TitleInkStartEm * spPx(20f, scaleState.floatValue) - (frame(node("home_streak_count")).right - HomeTopRowDims.NumberInkEndEm * spPx(HomeTopRowDims.NumberSp, scaleState.floatValue) * serieState.floatValue)) / density,
                frame(node("home_top_row")).height / density,
            ))
        }
        File("build/outputs/roborazzi/home").mkdirs()
        File("build/outputs/roborazzi/home/rapport_variantes.txt").writeText(out.toString())
    }

    /** Comparaison côte à côte (l'une sous l'autre) des deux variantes à une échelle donnée : docs/ref/parcours/3/comparaison/. */
    private fun comparison(scale: Float) {
        val file = "build/outputs/roborazzi/comparaison/comparaison_x${scaleTag(scale)}.png"
        scaleState.floatValue = scale
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), LocalMotionEnabled provides false) {
                PushBlockTheme {
                    Column(Modifier.background(PbColors.Background).padding(horizontal = 16.dp, vertical = 8.dp)) {
                        val xp = xpAt(10, 175)
                        Text("barre à droite (actuelle)  ×$scale", color = PbColors.TextSecondary)
                        HomeTopRow(1, xp, XpFillFrame.posed(xp), {}, {}, {}, barBelow = false)
                        Text("barre dessous (nouvelle)  ×$scale", color = PbColors.TextSecondary)
                        HomeTopRow(1, xp, XpFillFrame.posed(xp), {}, {}, {}, barBelow = true)
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(file)
    }

    @Test fun comparison1_0() = comparison(1.0f)
    @Test fun comparison1_3() = comparison(1.3f)
    @Test fun comparison1_5() = comparison(1.5f)
    @Test fun comparison2_0() = comparison(2.0f)

    /** Cas le plus large : niveau 50 (couronne) et série à 3 chiffres à ×1,0 / 1,3 / 1,5 / 2,0 (titre entier, espaces égaux, ≥ 16 dp, zones disjointes, encre du numéro). */
    @Test fun widestCaseLevel50Streak365() {
        for (fs in listOf(1.0f, 1.3f, 1.5f, 2.0f)) {
            val r = check(fs, level = 50, into = 0, streak = 365)
            assertFalse("×$fs titre abrégé", r.overflow)
            assertTrue("×$fs zones tactiles disjointes", r.badge.right <= r.flame.left && r.flame.right <= r.title.left)
        }
        writeInkReport("rapport_encre_cas_large.txt")
    }

    /** Marge d'encre du numéro pour les niveaux 10, 50 et 120 à toutes les échelles : build/outputs/roborazzi/home/rapport_encre.txt. */
    @Test fun inkMarginsOfTheNumber() {
        for (lvl in listOf(10 to 175, 50 to 0, 120 to 10)) for (fs in listOf(1.0f, 1.3f, 1.5f, 2.0f)) check(fs, level = lvl.first, into = lvl.second)
        writeInkReport("rapport_encre.txt")
    }

    /** Rapport flamme / nombre inchangé quand le facteur de taille de la série change : taille de police réelle du nombre et taille de l'icône. */
    @Test fun numberAndFlameKeepTheirProportionWhenSerieScaleChanges() {
        val out = StringBuilder("facteur;police du nombre (px);hauteur de ligne du nombre (px);icône (px);icône / police\n")
        for (k in listOf(1.0f, 1.15f, 1.3f)) {
            show(10, 175, 1.3f, serie = k)
            val results = mutableListOf<TextLayoutResult>()
            textNode("1").config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
            // taille de police réelle du nombre, relue dans la mise en page du texte (px)
            val px = with(results.first().layoutInput.density) { results.first().layoutInput.style.fontSize.toPx() }
            val icon = frame(node("home_streak_icon")).width
            out.append("%.2f;%.2f;%.1f;%.1f;%.3f\n".format(k, px, frame(node("home_streak_count")).height, icon, icon / px))
            // Le rapport flamme / nombre reste le même pour tous les facteurs (même loi pour les deux, en px réels).
            assertEquals("facteur $k : icône / police", 114f / 65.03f, icon / px, 0.04f)
        }
        File("build/outputs/roborazzi/home").mkdirs()
        File("build/outputs/roborazzi/home/rapport_proportion_serie.txt").writeText(out.toString())
    }

    /** La flamme et l'espace flamme → nombre suivent l'échelle de police avec la loi de la forme du badge (shapeScale) ; le nombre suit en sp. */
    @Test fun flameAndGapFollowTheShapeScaleLaw() {
        for (fs in listOf(1.0f, 1.3f, 1.5f, 2.0f)) {
            show(10, 175, fs)
            val icon = frame(node("home_streak_icon"))
            assertEquals("×$fs icône de flamme = base × shapeScale", HomeTopRowDims.flameIcon(fs).value, icon.width / density, 0.6f)
            val shape = frame(node("home_level_shape"))
            assertEquals("×$fs flamme / forme : même loi", HomeTopRowDims.FlameIconBase.value * HomeTopRowDims.SerieScale / LevelBadgeDims.Shape.value, icon.width / shape.width, 0.03f)
        }
    }

    /** Les trois tailles de la série (actuelle, +15 %, +30 %) respectent toutes les règles de la rangée, à ×1,3 et ×2,0 (titre entier, espaces égaux, ≥ 16 dp). */
    @Test fun serieSizesKeepTheRowRules() {
        for (fs in listOf(1.3f, 2.0f)) for (k in listOf(1.0f, 1.15f, 1.3f)) check(fs, serie = k)
    }

    /** Captures côte à côte (l'une sous l'autre) des trois tailles de la série à une échelle donnée : docs/ref/parcours/3/taille_serie/. */
    private fun serieSizes(scale: Float) {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), LocalMotionEnabled provides false) {
                PushBlockTheme {
                    Column(Modifier.background(PbColors.Background).padding(horizontal = 16.dp, vertical = 8.dp)) {
                        val xp = xpAt(10, 175)
                        for ((label, k) in listOf("actuelle (×1,00)" to 1f, "+15 % (×1,15)" to 1.15f, "+30 % (×1,30)" to 1.3f)) {
                            Text("$label  — police ×$scale", color = PbColors.TextSecondary)
                            HomeTopRow(1, xp, XpFillFrame.posed(xp), {}, {}, {}, barBelow = true, serieScale = k)
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/taille_serie/taille_serie_x${scaleTag(scale)}.png")
    }

    @Test fun serieSizes1_3() = serieSizes(1.3f)
    @Test fun serieSizes2_0() = serieSizes(2.0f)

    @Test fun badgeAndFlameAreTwoIndependentTalkBackElements() {
        show(10, 175, 1.3f)
        val badge = rule.onAllNodes(SemanticsMatcher("badge") { it.config.getOrNull(SemanticsProperties.TestTag) == "home_level_badge" }, useUnmergedTree = false).fetchSemanticsNodes().single().config
        assertEquals("Rang Athlète, niveau 10, 175 sur 250 XP, ouvrir le Parcours", badge[SemanticsProperties.ContentDescription].single())
        assertEquals(Role.Button, badge[SemanticsProperties.Role])
        val flame = rule.onAllNodes(SemanticsMatcher("flamme") { it.config.getOrNull(SemanticsProperties.TestTag) == "home_streak" }, useUnmergedTree = false).fetchSemanticsNodes().single().config
        assertEquals("Série de 1 jour, ouvrir le détail", flame[SemanticsProperties.ContentDescription].single())
        assertEquals(Role.Button, flame[SemanticsProperties.Role])
        // Deux éléments distincts : la flamme n'est pas un descendant du badge.
        val badgeNode = rule.onAllNodes(SemanticsMatcher("badge") { it.config.getOrNull(SemanticsProperties.TestTag) == "home_level_badge" }, useUnmergedTree = false).fetchSemanticsNodes().single()
        assertTrue(badgeNode.children.none { it.config.getOrNull(SemanticsProperties.TestTag) == "home_streak" })
        assertEquals("Série de 12 jours, ouvrir le détail", HomeLogic.streakFlameDescription(12))
        assertEquals("Aucune série, ouvrir le détail", HomeLogic.streakFlameDescription(0))
        assertEquals("Rang Gigachad, niveau 50, 0 sur 1 250 XP, ouvrir le Parcours", levelBadgeSentence(xpAt(50, 0)))
    }

    @Test fun flameAndBadgeEachHandleTheirOwnTap() {
        // Les zones tactiles ne se recouvrent pas, même à ×2,0 et avec la barre à droite.
        for (b in listOf(true, false)) for (s in listOf(1.0f, 1.3f, 2.0f)) {
            val r = check(s, below = b)
            assertTrue("×$s ${tag(b)} zones tactiles disjointes", r.badge.right <= r.flame.left)
        }
    }

    @Test fun shapeIsAbout32dpAtScale1_0() {
        show(10, 175, 1.0f)
        assertEquals(32f / 448f, frame(node("home_level_shape")).width / density / 448f, 0.003f)
        assertEquals(32f * 1.15f, LevelBadgeDims.Shape.value * 1.15f, 0.01f)
    }
}

class StreakFlameColorsTest {
    @Test fun flameColorsFollowTheSpec() {
        assertEquals(0xFFFFAD5CL, PbColors.StreakFlame.toArgb().toLong() and 0xFFFFFFFFL)
        assertEquals(0xFF8A9190L, PbColors.StreakFlameOff.toArgb().toLong() and 0xFFFFFFFFL)
        assertEquals(0xFFE2E2E2L, PbColors.StreakText.toArgb().toLong() and 0xFFFFFFFFL)
    }
}
