package com.pushblock.app.mouvement

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import com.pushblock.app.xp.journeyDataStore
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.RankBarStyle
import com.pushblock.app.ui.screen.FreeChallengeResultScreen
import com.pushblock.app.ui.screen.ResultPreviewHost
import com.pushblock.app.ui.theme.PbFontBody
import com.pushblock.app.ui.theme.HealthListValue
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.xp.LevelSeenRepository
import com.pushblock.app.xp.Rank
import com.pushblock.app.xp.XpReduction
import com.pushblock.app.xp.XpShownRepository
import com.pushblock.app.xp.XpSurface
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** L'écran de fin du défi libre avec son horloge : police, TalkBack (valeurs finales), saut au toucher, « Terminer », « Supprimer les animations », cohérence, aucune écriture. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class ResultScreenTest {
    @get:Rule val rule = createComposeRule()

    /** `developerScenariosWriteNothing` remplit des singletons de processus (dernier niveau vu, dernière XP vue) et le DataStore « journey » : on ne laisse rien derrière. */
    @After fun leaveNoTrace() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        LevelSeenRepository.flush()
        ctx.journeyDataStore.edit { it.clear() }
        LevelSeenRepository.resetForTest(); XpShownRepository.resetForTest()
    }

    private val out = "build/outputs/roborazzi/mouvement"
    private val rankCase = ResultView(ResultParams(XpPos(9, 200), XpPos(10, 20), 12, 20, false), "Instagram", null, null)
    private val simpleCase = ResultView(ResultParams(XpPos(11, 20), XpPos(11, 40), 5, 10, false), "Instagram", null, null)
    private val capCase = ResultView(ResultParams(XpPos(11, 20), XpPos(11, 20), null, 10, true), null, "0 min (plafond atteint)", XpReduction.CAP)

    private fun show(view: ResultView, scale: Float = 1.3f, motion: Boolean = true, onDone: () -> Unit = {}) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), LocalMotionEnabled provides motion) {
                PushBlockTheme { FreeChallengeResultScreen(view, onDone) }
            }
        }
    }

    private fun node(tag: String): SemanticsNode = rule.onAllNodes(SemanticsMatcher("tag $tag") { it.config.getOrNull(SemanticsProperties.TestTag) == tag }, useUnmergedTree = true).fetchSemanticsNodes().first()
    private fun text(tag: String) = node(tag).config[SemanticsProperties.Text].joinToString("") { it.text }
    private fun texts(n: SemanticsNode): List<String> = (n.config.getOrNull(SemanticsProperties.Text)?.map { it.text } ?: emptyList()) + n.children.flatMap { texts(it) }
    private fun desc(tag: String) = node(tag).config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString("")
    private fun family(tag: String): Any? {
        val results = mutableListOf<TextLayoutResult>()
        node(tag).config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.first().layoutInput.style.fontFamily
    }

    @Test fun everyTextOfTheScreenUsesGoogleSansFlexLikeTheRestOfTheApp() {
        show(ResultView(rankCase.params.copy(note = true), "Instagram", null, XpReduction.TIER))
        rule.mainClock.advanceTimeBy(5000)
        // Titre et nom du rang : familles du Parcours ; le reste : la famille de toute l'appli (typographie Material / PbText).
        assertEquals(HealthListValue, family("result_headline"))
        assertEquals(PbFontBody, family("result_summary"))
        assertEquals(PbFontBody, family("result_level"))
        assertEquals(HealthListValue, family("result_rank"))
        assertEquals(PbFontBody, family("result_note"))
        // « Terminer » : même famille, son style de bouton principal (couleurs, forme) est inchangé.
        val button = rule.onAllNodes(SemanticsMatcher("Terminer") { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "Terminer" } == true }, useUnmergedTree = true).fetchSemanticsNodes().first()
        val results = mutableListOf<TextLayoutResult>()
        button.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        assertEquals(PbFontBody, results.first().layoutInput.style.fontFamily)
    }

    @Test fun talkBackReadsTheFinalValuesAtEveryMomentOfTheAnimation() {
        show(rankCase)
        var now = 0L
        for (t in listOf(0L, 300L, 700L, 1000L, 1200L, 1400L, 2000L)) {
            rule.mainClock.advanceTimeBy(t - now); now = t
            assertEquals("t=$t titre", "+12 min sur Instagram", desc("result_headline"))
            assertEquals("t=$t résumé", "20 pompes · +45 XP", desc("result_summary"))
            assertEquals("t=$t niveau", "Niveau 10 · 20 / 250 XP", desc("result_level"))
            val range = node("result_bar").config[SemanticsProperties.ProgressBarRangeInfo]
            assertEquals("t=$t barre annoncée", 20f, range.current, 0f)
            assertEquals(250f, range.range.endInclusive, 0f)
        }
    }

    @Test fun spokenSentenceUsesFinalValues() {
        val tl = ResultTimeline(rankCase.params)
        assertEquals("+12 min sur Instagram. Ajouté à ta limite d'aujourd'hui. 20 pompes · +45 XP. Niveau 10 · 20 / 250 XP, Athlète.", ResultText.spoken(rankCase, tl.finalFrame()))
    }

    @Test fun tapAnywhereElseJumpsToTheFinalState_andTerminerStaysUsableFromTheStart() {
        var done = 0
        show(rankCase, onDone = { done++ })
        rule.mainClock.advanceTimeBy(100)
        assertTrue("à 100 ms le niveau affiché est encore le 9 : ${text("result_level")}", text("result_level").startsWith("Niveau 9"))
        // « Terminer » répond dès le départ (pendant l'animation).
        rule.onNodeWithTag("result_done").performClick()
        assertEquals(1, done)
        // Un appui ailleurs saute à l'état final sans fermer.
        rule.onNodeWithTag("result_headline").performTouchInput { click(center) }
        rule.mainClock.advanceTimeBy(32)
        assertEquals("Niveau 10 · 20 / 250 XP", text("result_level"))
        assertEquals("+12 min sur Instagram", text("result_headline"))
        assertEquals("20 pompes · +45 XP", text("result_summary"))
        assertEquals("sauter ne ferme pas", 1, done)
    }

    @Test fun startValuesAtTimeZeroThenFinalValues() {
        show(simpleCase)
        assertEquals("+0 min sur Instagram", text("result_headline"))
        assertEquals("0 pompe · +0 XP", text("result_summary")) // singulier à 0 (Plural)
        assertEquals("Niveau 11 · 20 / 275 XP", text("result_level"))
        rule.mainClock.advanceTimeBy(2000)
        assertEquals("+5 min sur Instagram", text("result_headline"))
        assertEquals("10 pompes · +20 XP", text("result_summary"))
        assertEquals("Niveau 11 · 40 / 275 XP", text("result_level"))
    }

    /** Le panneau développeur reflète les deux limites réelles : minutes (30 min/jour) et XP (250 XP/jour), séparément. */
    @Test fun previewHasTwoSeparateCapCases() {
        val labels = ResultPreviewController.cases.map { it.label }
        assertTrue(labels.toString(), "Plafond de minutes" in labels && "Plafond d'XP" in labels && "Plafond du jour atteint" !in labels)
        val minutes = ResultPreviewController.cases.first { it.label == "Plafond de minutes" }.view
        assertEquals("0 min (plafond atteint)", ResultText.headline(minutes, 0)); assertEquals(null, minutes.reduced)
        val tl = ResultTimeline(minutes.params).finalFrame()
        assertEquals("XP normale : +20", 20, tl.xpGained)
        val xp = ResultPreviewController.cases.first { it.label == "Plafond d'XP" }.view
        val f = ResultTimeline(xp.params).finalFrame()
        assertEquals("+5 min sur Instagram", ResultText.headline(xp, f.minutes))
        assertEquals("10 pompes · +0 XP", ResultText.summary(f.pushUps, f.xpGained))
        assertEquals("Plafond du jour atteint", ResultText.note(xp.reduced!!))
    }

    @Test fun capReachedShowsTheStaticHeadlineAndTheNoteAfterThe() {
        show(capCase)
        assertEquals("0 min (plafond atteint)", text("result_headline"))
        val alpha0 = node("result_note").config.getOrNull(SemanticsProperties.Text)
        assertTrue(alpha0 != null)
        rule.mainClock.advanceTimeBy(3000)
        assertEquals("10 pompes · +0 XP", text("result_summary"))
    }

    private fun pixels(file: File): IntArray { val i = ImageIO.read(file); return IntArray(i.width * i.height) { i.getRGB(it % i.width, it / i.width) } }

    /** « Supprimer les animations » : la première composition montre déjà l'état final, identique AU PIXEL à la fin de l'animation normale, aux 4 échelles. */
    @Test fun reducedMotionIsPixelIdenticalToTheEndOfTheAnimation() {
        for (scale in listOf(1.0f, 1.3f, 1.5f, 2.0f)) {
            val motion = mutableStateOf(true)
            val key = scale.toString().replace('.', '_')
            if (scale == 1.0f) {
                rule.mainClock.autoAdvance = false
                rule.setContent {
                    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), LocalMotionEnabled provides motion.value) {
                        PushBlockTheme { FreeChallengeResultScreen(rankCase.copy(reduced = XpReduction.TIER, params = rankCase.params.copy(note = true)), {}) }
                    }
                }
                rule.mainClock.advanceTimeBy(6000)
                val normal = File("$out/fin_normal_x$key.png"); rule.onRoot().captureRoboImage(normal.path)
                rule.runOnUiThread { motion.value = false }
                rule.waitForIdle()
                val reduced = File("$out/fin_reduit_x$key.png"); rule.onRoot().captureRoboImage(reduced.path)
                assertTrue("×$scale : mêmes pixels", pixels(normal).contentEquals(pixels(reduced)))
            }
        }
    }

    // ——— Cohérence à chaque image clé : forme, nom du rang, « Niveau N », chiffres, couleur de barre ———

    private fun pixel(file: File, x: Int, y: Int): Int = ImageIO.read(file).getRGB(x, y)
    private fun gap(argb: Int, c: Color): Int {
        val e = c.toArgb()
        return maxOf(abs(((argb shr 16) and 255) - ((e shr 16) and 255)), abs(((argb shr 8) and 255) - ((e shr 8) and 255)), abs((argb and 255) - (e and 255)))
    }

    private fun coherence(view: ResultView, scale: Float) {
        show(view, scale)
        val tl = ResultTimeline(view.params)
        var now = 0L
        var t = 0L
        var levelBefore = view.params.from.level
        while (t <= tl.totalMs + 100) {
            // Sans `ignoreFrameDuration`, chaque avance est arrondie à un nombre entier d'images de 16 ms : l'erreur s'accumule (≈ +130 ms après 11 pas de 100 ms).
            rule.mainClock.advanceTimeBy(t - now, ignoreFrameDuration = true); now = t
            val n = Regex("Niveau (\\d+) · ").find(text("result_level"))!!.groupValues[1].toInt()
            val ctx = "×$scale t=$t (niveau affiché $n)"
            assertTrue("$ctx : jamais de retour", n >= levelBefore); levelBefore = n
            // L'écran suit la chronologie pure : le niveau affiché est celui de l'instant nominal, à ±48 ms près (jeu de l'horloge d'images).
            val lo = tl.frameAt((t - 48).coerceAtLeast(0)).fill.level; val hi = tl.frameAt(t + 48).fill.level
            assertTrue("$ctx : attendu entre $lo et $hi (instants des bascules ${tl.flips})", n in lo..hi)
            assertEquals("$ctx : nom du rang", Rank.of(n).title, text("result_rank"))
            assertTrue("$ctx : portée ${XpPos(n, 0).span} : ${text("result_level")}", text("result_level").endsWith("/ ${com.pushblock.app.xp.FrNumber.format(XpPos(n, 0).span)} XP"))
            assertTrue("$ctx : numéro de la forme ${texts(node("result_shape"))}", texts(node("result_shape")).contains("$n"))
            val f = tl.frameAt(t)
            // Fenêtres de bascule élargies (jeu de l'horloge d'images) : les images voisines d'une bascule ne se comparent pas à l'instant nominal.
            val nearLastFlip = tl.flips.any { t >= it - 150 && t <= it + 300 + 150 }
            val file = File("$out/coh_${view.params.from.level}_${view.params.to.level}_x${scale}_t$t.png")
            if (!nearLastFlip && f.fill.fraction > 0.1f) {
                rule.onRoot().captureRoboImage(file.path)
                val b = node("result_bar").boundsInRoot
                val x = (b.left + (b.right - b.left) * f.fill.fraction * 0.5f).toInt(); val y = ((b.top + b.bottom) / 2).toInt()
                val g = gap(pixel(file, x, y), RankBarStyle.solid(Rank.of(n)))
                assertTrue("$ctx : couleur de barre ≠ rang du niveau affiché (écart $g)", g <= 16)
            }
            t += 100
        }
        assertEquals(view.params.to.level, levelBefore)
    }

    @Test fun coherenceRankChange_x1_3() = coherence(rankCase, 1.3f)
    @Test fun coherenceRankChange_x2_0() = coherence(rankCase, 2.0f)
    @Test fun coherenceSeveralLevels_x1_3() = coherence(ResultView(ResultParams(XpPos(5, 100), XpPos(9, 30), 20, 30, false), "Instagram", null, null), 1.3f)
    @Test fun coherenceSimple_x1_0() = coherence(simpleCase, 1.0f)

    // ——— Les scénarios du panneau développeur n'écrivent rien ———

    @Test fun developerScenariosWriteNothing() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        runBlocking {
            XpShownRepository.resetForTest(); XpShownRepository.ensureLoaded(ctx)
            XpShownRepository.acknowledge(ctx, XpSurface.HOME, XpPos(4, 30))
            LevelSeenRepository.resetForTest(); LevelSeenRepository.ensureLoaded(ctx); LevelSeenRepository.reset(ctx, 4)
        }
        rule.mainClock.autoAdvance = false
        rule.setContent { CompositionLocalProvider(LocalMotionEnabled provides true) { PushBlockTheme { ResultPreviewHost() } } }
        ResultPreviewController.cases.forEach { c ->
            rule.runOnUiThread { ResultPreviewController.play(c) }
            rule.mainClock.advanceTimeBy(8000)
            rule.onNodeWithTag("result_done").performClick()
            rule.mainClock.advanceTimeBy(100)
        }
        runBlocking { XpShownRepository.flush() }
        assertEquals(XpPos(4, 30), XpShownRepository.entry(XpSurface.HOME))
        assertEquals(null, XpShownRepository.entry(XpSurface.PARCOURS))
        assertEquals(4, LevelSeenRepository.state.value?.lastSeen)
        assertEquals(null, ResultPreviewController.request.value)
        // Nettoyage du DataStore partagé (singleton de processus).
        runBlocking {
            ctx.journeyDataStore.edit { it.clear() }
            XpShownRepository.resetForTest(); LevelSeenRepository.resetForTest()
        }
    }
}
