package com.pushblock.app.levelup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.screen.LevelUpBadge
import com.pushblock.app.ui.screen.LevelUpContent
import com.pushblock.app.ui.screen.LevelUpScreen
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.xp.Rank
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
 * Montée de niveau (phase 4, B) : captures aux échelles ×1,0 / 1,3 / 1,5 / 2,0 (état final, images clés à l'horloge figée, « Supprimer les
 * animations »), absence de chevauchement, marge d'encre du numéro, et relevés (JSON + variantes) pour `docs/ref/tools/measure_levelup.py`.
 * Écran de 448 × 997 dp (le Pixel 8 Pro) ; captures dans docs/ref/levelup/captures/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class LevelUpCaptureTest {
    @get:Rule val rule = createComposeRule()

    private val scales = listOf(1.0f, 1.3f, 1.5f, 2.0f)
    private val density get() = rule.density.density
    private val out = "build/docs-ref/levelup/captures"

    private val tlState = mutableStateOf(LevelUpTimeline(7, 8))
    private val tState = mutableLongStateOf(0L)
    private val scaleState = mutableFloatStateOf(1f)
    private val fakeState = mutableStateOf(true)
    private val modeState = mutableIntStateOf(0) // 0 contenu figé, 1 écran complet sans animations, 2 badge seul (variantes)
    private val badgeFrame = mutableStateOf(LevelUpFrames.final(LevelUpTimeline(9, 10), 997f))
    private var contentSet = false

    private fun show(tl: LevelUpTimeline, t: Long, fontScale: Float, fake: Boolean = false, mode: Int = 0) {
        tlState.value = tl; tState.longValue = t; scaleState.floatValue = fontScale; fakeState.value = fake; modeState.intValue = mode
        if (!contentSet) {
            contentSet = true
            rule.setContent {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scaleState.floatValue), LocalMotionEnabled provides false) {
                    PushBlockTheme {
                        Box(Modifier.fillMaxSize().background(PbColors.Background)) {
                            when (modeState.intValue) {
                                2 -> Box(Modifier.align(Alignment.TopCenter).offset(y = 300.dp)) { LevelUpBadge(Modifier.size(200.dp), badgeFrame.value) }
                                1 -> LevelUpScreen(tlState.value.from, tlState.value.to, onContinue = {})
                                else -> {
                                    if (fakeState.value) FakeHome()
                                    LevelUpContent(tlState.value, tState.longValue, onContinue = {}, onSkip = {}, chevronShiftDp = { 0f })
                                }
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    /** Écran de l'Accueil derrière le voile (blocs sombres), seulement pour les captures à regarder. */
    @androidx.compose.runtime.Composable
    private fun FakeHome() {
        Box(Modifier.fillMaxSize().padding(16.dp)) {
            Box(Modifier.align(Alignment.TopStart).padding(top = 80.dp).size(190.dp).clip(RoundedCornerShape(95.dp)).background(PbColors.Card))
            Box(Modifier.align(Alignment.TopEnd).padding(top = 80.dp).size(190.dp, 190.dp).clip(RoundedCornerShape(22.dp)).background(PbColors.Card))
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 120.dp).size(400.dp, 150.dp).clip(RoundedCornerShape(28.dp)).background(PbColors.Card))
        }
    }

    private fun tag(t: String) = SemanticsMatcher("tag $t") { it.config.getOrNull(SemanticsProperties.TestTag) == t }
    private fun node(t: String): SemanticsNode = rule.onAllNodes(tag(t), useUnmergedTree = true).fetchSemanticsNodes().single()
    private fun nodeOrNull(t: String): SemanticsNode? = rule.onAllNodes(tag(t), useUnmergedTree = true).fetchSemanticsNodes().singleOrNull()
    private fun box(t: String): Rect = node(t).boundsInRoot
    private fun textNode(text: String) = rule.onAllNodes(SemanticsMatcher("text $text") { it.config.getOrNull(SemanticsProperties.Text)?.any { x -> x.text == text } == true }, useUnmergedTree = true).fetchSemanticsNodes().first()
    private fun layoutOf(n: SemanticsNode): TextLayoutResult { val r = mutableListOf<TextLayoutResult>(); n.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(r); return r.first() }
    private fun sx(v: Float) = v.toString().replace('.', '_')

    // ——— Captures à regarder ———

    @Test fun finalStates_atFourScales() {
        val cases = listOf("7to8" to (7 to 8), "9to10" to (9 to 10), "49to50" to (49 to 50), "119to120" to (119 to 120))
        for ((name, ft) in cases) for (s in scales) {
            val tl = LevelUpTimeline(ft.first, ft.second)
            show(tl, LevelUpFrames.FINAL_MS, s, fake = true)
            rule.onRoot().captureRoboImage("$out/final_${name}_x${sx(s)}.png")
        }
    }

    @Test fun keyFrames_normalLevel_atFourScales() {
        val tl = LevelUpTimeline(7, 8)
        for (s in scales) for (t in listOf(60L, 800L, 1450L)) {
            show(tl, t, s, fake = true)
            rule.onRoot().captureRoboImage("$out/kf_7to8_t${t}_x${sx(s)}.png")
        }
    }

    @Test fun keyFrames_rankChange_atFourScales() {
        val tl = LevelUpTimeline(9, 10)
        val rs = tl.rankStart!!
        for (s in scales) for (d in listOf(380L, 1150L, 1650L)) {
            show(tl, rs + d, s, fake = true)
            rule.onRoot().captureRoboImage("$out/kf_9to10_rank+${d}_x${sx(s)}.png")
        }
    }

    // ——— « Supprimer les animations » : identique à l'état final normal ———

    @Test fun reducedMotionFinalIsPixelIdenticalToTheNormalFinal() {
        for ((from, to) in listOf(7 to 8, 9 to 10, 49 to 50)) for (s in scales) {
            val tl = LevelUpTimeline(from, to)
            show(tl, LevelUpFrames.FINAL_MS, s, mode = 0)
            val normalPath = "build/outputs/roborazzi/levelup/cmp_normal_${from}to${to}_x${sx(s)}.png"
            rule.onRoot().captureRoboImage(normalPath)
            show(tl, 0, s, mode = 1) // écran complet, LocalMotionEnabled = faux : état final dès la première composition
            val reducedPath = if (from == 9 && to == 10) "$out/final_reduit_9to10_x${sx(s)}.png" else "build/outputs/roborazzi/levelup/cmp_reduit_${from}to${to}_x${sx(s)}.png"
            rule.onRoot().captureRoboImage(reducedPath)
            val normal = javax.imageio.ImageIO.read(File(normalPath)); val reduced = javax.imageio.ImageIO.read(File(reducedPath))
            assertEquals(normal.width, reduced.width); assertEquals(normal.height, reduced.height)
            var diff = 0
            for (y in 0 until normal.height) for (x in 0 until normal.width) if (normal.getRGB(x, y) != reduced.getRGB(x, y)) diff++
            assertEquals("$from→$to ×$s : $diff pixels différents entre l'état final normal et « Supprimer les animations »", 0, diff)
            show(tl, LevelUpFrames.FINAL_MS, s, mode = 0) // revient au mode 0 pour la boucle suivante
        }
    }

    // ——— Rien ne se chevauche, rien n'est coupé (final, 4 échelles) ———

    @Test fun noOverlapNoTruncation_atFourScales() {
        val cases = listOf(7 to 8, 9 to 10, 49 to 50, 119 to 120, 8 to 11, 1 to 50)
        val w = 448f * density
        for ((from, to) in cases) for (s in scales) {
            val tl = LevelUpTimeline(from, to)
            show(tl, LevelUpFrames.FINAL_MS, s)
            val ctx = "$from→$to ×$s"
            val title = box("lu_title"); val badge = box("lu_badge"); val cta = box("lu_cta")
            val bandB = box("lu_band_bottom")
            val margin = 24f * density
            assertTrue("$ctx titre dans la largeur moins 24 dp : $title", title.left >= margin - 1f && title.right <= w - margin + 1f)
            for (t in listOf("LEVEL ", "UP", " !")) {
                val l = layoutOf(textNode(t))
                assertEquals("$ctx le titre reste sur une ligne ($t)", 1, l.lineCount)
                // `hasVisualOverflow` n'est pas utilisable ici (largeur de mesure volontairement très grande : faux positif) ; une seule ligne
                // et des bornes dans la largeur moins 24 dp (assertion plus haut) prouvent que rien n'est coupé.
                assertTrue("$ctx le titre doit tenir : ${l.size}", l.size.width > 0)
            }
            assertTrue("$ctx titre / bande du bas : $title / $bandB", title.bottom <= bandB.top)
            assertTrue("$ctx titre / badge : $title / $badge", title.bottom <= badge.top)
            assertTrue("$ctx badge dans l'écran", badge.left >= 0f && badge.right <= w)
            assertTrue("$ctx bouton dans l'écran", cta.left >= 0f && cta.right <= w && cta.bottom <= 997f * density)
            assertEquals("$ctx bouton 56 dp", 56f, cta.height / density, 0.6f)
            if (tl.rankChanged) {
                val rank = box("lu_rank")
                assertTrue("$ctx badge / texte de rang : $badge / $rank", badge.bottom <= rank.top)
                assertTrue("$ctx texte de rang / bouton : $rank / $cta", rank.bottom + LevelUpLayout.MIN_GAP * density - 1f <= cta.top)
                assertTrue("$ctx texte de rang dans la largeur", rank.left >= 0f && rank.right <= w)
                for (t in listOf(Rank.of(to).title, LevelUpText.rarityLabel(Rank.of(to)), LevelUpText.phrase(Rank.of(to)))) {
                    val l = layoutOf(textNode(t))
                    // Rien n'est coupé : pas de maxLines, pas de dépassement en hauteur, chaque ligne tient dans la largeur disponible.
                    assertFalse("$ctx texte de rang coupé en hauteur ($t)", l.didOverflowHeight)
                    for (i in 0 until l.lineCount) assertTrue("$ctx ligne $i de « $t » trop large", l.getLineRight(i) <= w - 2 * margin + 1f)
                    assertTrue("$ctx « $t » dans la pile", textNode(t).boundsInRoot.let { it.left >= 0f && it.right <= w })
                }
            }
        }
    }

    // ——— Le numéro dans la forme : marge d'encre ≥ 6 % (même règle que le badge de l'Accueil) ———

    private val inkReport = StringBuilder("niveau;échelle;marge d'encre minimale (% de la forme)\n")

    @Test fun numberInk_marginAtLeastSixPercent_atFourScales() {
        for (level in listOf(2, 5, 9, 10, 19, 25, 35, 45, 50, 99, 100, 120)) for (s in scales) {
            val tl = LevelUpTimeline(level - 1, level)
            badgeFrame.value = LevelUpFrames.final(tl, 997f).copy(haloAlpha = 0f, ringEntryAlpha = 0f, ringFlashAlpha = 0f)
            show(tl, 0, s, mode = 2)
            val path = "build/outputs/roborazzi/levelup/ink_${level}_x${sx(s)}.png"
            rule.onRoot().captureRoboImage(path)
            val shape = box("lu_shape")
            val margin = inkMarginPercent(File(path), shape)
            inkReport.append("$level;×$s;%.1f %%\n".format(margin))
            assertTrue("niveau $level ×$s : le numéro est à ${"%.1f".format(margin)} % d'un bord de la forme (minimum 6 %)", margin >= 6f)
        }
        File(out).mkdirs()
        File("$out/rapport_encre.txt").writeText(inkReport.toString())
    }

    /** Même algorithme que `LevelBadgeTest.inkMarginPercent` : l'encre = pixels intérieurs nettement plus sombres que le remplissage. */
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
        return minOf(minX, w - 1 - maxX, minY, h - 1 - maxY) * 100f / w
    }

    // ——— Relevés pour le script de mesure (×1,0 : l'échelle de la spec) ———

    private fun json(name: String, r: Rect) = "\"$name\": [${"%.2f".format(r.left / density)}, ${"%.2f".format(r.top / density)}, ${"%.2f".format(r.right / density)}, ${"%.2f".format(r.bottom / density)}]"

    @Test fun writeMeasurementInputs_atReferenceScale() {
        File(out).mkdirs()
        val lines = mutableListOf<String>()
        val tl = LevelUpTimeline(9, 10)
        // 1. Titre au centre (t = 700 : échelle 1, bord haut à 44 %)
        show(tl, 700, 1f)
        lines += json("title_center_t700", box("lu_title"))
        rule.onRoot().captureRoboImage("$out/mesure_t700.png")
        // 2. État final avec changement de rang
        show(tl, LevelUpFrames.FINAL_MS, 1f)
        rule.onRoot().captureRoboImage("$out/mesure_final.png")
        lines += json("title_final", box("lu_title")) // échelle 0,92 : le script dé-échelonne
        for (t in listOf("lu_band_top", "lu_band_bottom", "lu_badge", "lu_shape", "lu_number", "lu_rank", "lu_chip", "lu_name", "lu_phrase", "lu_cta")) lines += json(t, box(t))
        fun fs(text: String) = layoutOf(textNode(text)).layoutInput.style.fontSize.value
        val r = Rank.ATHLETE
        lines += "\"font_title\": ${fs("LEVEL ")}"
        lines += "\"font_number\": ${fs("10")}"
        lines += "\"font_chip\": ${fs(LevelUpText.rarityLabel(r))}"
        lines += "\"font_name\": ${fs(r.title)}"
        lines += "\"font_phrase\": ${fs(LevelUpText.phrase(r))}"
        lines += "\"font_cta\": ${fs("Continuer")}"
        lines += "\"chip_text_width\": ${layoutOf(textNode(LevelUpText.rarityLabel(r))).size.width / density}"
        lines += "\"chip_text_height\": ${layoutOf(textNode(LevelUpText.rarityLabel(r))).size.height / density}"
        // 3. Cadenas (phase verrouillée, forme posée et tremblement à 0° : +380 + 630 ms, après la fin du pop d'entrée de 480 ms)
        show(tl, tl.rankStart!! + 380 + 630, 1f)
        lines += json("lock", box("lu_lock"))
        rule.onRoot().captureRoboImage("$out/mesure_lock.png")
        // 4. Variantes du badge seul : halo seul, anneau à l'échelle 1 et 1,7
        val base = LevelUpFrames.final(tl, 997f)
        badgeFrame.value = base.copy(shapeAlpha = 0f, ringEntryAlpha = 0f, ringFlashAlpha = 0f)
        show(tl, 0, 1f, mode = 2); rule.onRoot().captureRoboImage("$out/mesure_halo.png")
        badgeFrame.value = base.copy(shapeAlpha = 0f, haloAlpha = 0f, ringFlashAlpha = 0f, ringEntryScale = 1f, ringEntryAlpha = 1f)
        show(tl, 0, 1f, mode = 2); rule.onRoot().captureRoboImage("$out/mesure_anneau_1_0.png")
        badgeFrame.value = base.copy(shapeAlpha = 0f, haloAlpha = 0f, ringFlashAlpha = 0f, ringEntryScale = 1.7f, ringEntryAlpha = 1f)
        show(tl, 0, 1f, mode = 2); rule.onRoot().captureRoboImage("$out/mesure_anneau_1_7.png")
        File("$out/mesure_boites.json").writeText("{\n  \"density\": $density,\n  " + lines.joinToString(",\n  ") + "\n}\n")
    }
}
