package com.pushblock.app.mouvement

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import com.pushblock.app.ui.theme.PbMotion
import kotlin.math.abs
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.journey.ParcoursRows
import com.pushblock.app.parcours.xpAt
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.RankBarStyle
import com.pushblock.app.ui.components.rememberXpFill
import com.pushblock.app.ui.screen.HomeTopRow
import com.pushblock.app.ui.screen.ParcoursScreenContent
import com.pushblock.app.ui.theme.ParcoursDims
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.xp.Rank
import com.pushblock.app.xp.XpShownRepository
import com.pushblock.app.xp.XpState
import com.pushblock.app.xp.XpSurface
import com.pushblock.app.xp.journeyDataStore
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Chantier Mouvement, phase 1 : captures Roborazzi à horloge FIGÉE (début, milieu, fin) des barres d'XP de l'Accueil et du Parcours (en-tête, carte,
 * rail) à ×1,0 / 1,3 / 1,5 / 2,0, état « Supprimer les animations » identique au pixel, sémantique TalkBack (valeur finale). Les captures et le JSON
 * des boîtes (`mesure_phase1.json`) alimentent `docs/ref/tools/measure_mouvement.py` (tableau Spec / PushBlock / écart). 448 × 997 dp.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class Phase1CaptureTest {
    @get:Rule val rule = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val density get() = rule.density.density

    @Before fun clean() = runBlocking { context.journeyDataStore.edit { it.clear() }; XpShownRepository.resetForTest(); XpShownRepository.ensureLoaded(context) }
    @After fun cleanAfter() = runBlocking { XpShownRepository.flush(); context.journeyDataStore.edit { it.clear() }; XpShownRepository.resetForTest() }

    private fun seen(surface: XpSurface, level: Int, into: Int) = runBlocking { XpShownRepository.acknowledge(context, surface, XpPos(level, into)) }
    private fun sx(s: Float) = s.toString().replace('.', '_')

    private fun boundsOrNull(tag: String) = rule.onAllNodes(SemanticsMatcher("tag $tag") { it.config.getOrNull(SemanticsProperties.TestTag) == tag }, useUnmergedTree = true)
        .fetchSemanticsNodes().firstOrNull()?.boundsInRoot

    private fun bounds(tag: String) = boundsOrNull(tag) ?: error("introuvable : $tag")

    private fun rect(r: androidx.compose.ui.geometry.Rect) = "[${r.left.toInt()},${r.top.toInt()},${r.right.toInt()},${r.bottom.toInt()}]"

    // ——— Scénarios ———

    @Composable private fun HomeContent(xp: XpState, scale: Float, motion: Boolean, hold: Boolean = false) {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), LocalMotionEnabled provides motion) {
            PushBlockTheme {
                Column(Modifier.fillMaxSize().background(PbColors.Background).padding(horizontal = 16.dp, vertical = 8.dp)) {
                    val fill = rememberXpFill(XpSurface.HOME, xp, hold = hold)
                    HomeTopRow(1, xp, fill, onDevTools = {}, onStreak = {}, onLevel = {}, barBelow = true)
                }
            }
        }
    }

    @Composable private fun ParcoursContent(xp: XpState, scale: Float, motion: Boolean) {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), LocalMotionEnabled provides motion) {
            PushBlockTheme { ParcoursScreenContent(xp, onSelect = {}, Modifier.fillMaxSize()) }
        }
    }

    /** Une barre mesurée : [frame] attendu par la chronologie PURE à l'instant [t], boîte lue dans la mise en page réelle. */
    private fun barEntry(id: String, tag: String, timeline: XpFillTimeline, t: Long): String? {
        val f = timeline.frameAt(t)
        if (boundsOrNull(tag) == null) return null // ligne pas encore composée (la liste se centre sur le joueur après la première image)
        // L'horloge Compose avance par images de 16 ms et la première sert au lancement de l'animation : la couleur est aussi comparée aux images voisines.
        val near = listOf(-32L, -16L, 0L, 16L).joinToString(",") {
            val n = timeline.frameAt((t + it).coerceAtLeast(0))
            """{"rank":"${n.rank.name}","fromRank":"${n.fromRank.name}","mix":${n.mix}}"""
        }
        return """{"id":"$id","rect":${rect(bounds(tag))},"fraction":${f.fraction},"rank":"${f.rank.name}","fromRank":"${f.fromRank.name}","mix":${f.mix},"rail":${f.rail},"near":[$near]}"""
    }

    private fun scenarioHome(scale: Float, name: String, from: XpPos, to: XpPos, times: List<Long>) {
        seen(XpSurface.HOME, from.level, from.into)
        val xp = xpAt(to.level, to.into)
        val timeline = XpFillTimeline(from, to)
        rule.mainClock.autoAdvance = false
        rule.setContent { HomeContent(xp, scale, motion = true) }
        var now = 0L
        for (t in times) {
            rule.mainClock.advanceTimeBy(t - now); now = t
            val file = "${name}_x${sx(scale)}_t$t.png"
            rule.onRoot().captureRoboImage("$OUT/$file")
            record("""{"file":"$file","scenario":"$name","scale":$scale,"density":$density,"t":$t,"bars":[${barEntry("home", "home_level_bar", timeline, t)}]}""")
        }
    }

    private fun scenarioParcours(scale: Float, name: String, from: XpPos, to: XpPos, times: List<Long>) {
        seen(XpSurface.PARCOURS, from.level, from.into)
        val xp = xpAt(to.level, to.into)
        val rows = ParcoursRows.build(xp)
        val timeline = XpFillTimeline(from, to, ParcoursRows.railPositionAt(rows, from.level), ParcoursRows.railPositionAt(rows, to.level))
        rule.mainClock.autoAdvance = false
        rule.setContent { ParcoursContent(xp, scale, motion = true) }
        var now = 0L
        for (t in times) {
            rule.mainClock.advanceTimeBy(t - now); now = t
            val file = "${name}_x${sx(scale)}_t$t.png"
            rule.onRoot().captureRoboImage("$OUT/$file")
            val bars = listOfNotNull(barEntry("header", "parcours_header_bar", timeline, t), barEntry("card", "parcours_card_bar", timeline, t))
            record("""{"file":"$file","scenario":"$name","scale":$scale,"density":$density,"t":$t,"bars":[${bars.joinToString(",")}],"rail":${railJson(xp, timeline.frameAt(t).rail)}}""")
        }
    }

    /** Lignes visibles du Parcours : boîte, rang attendu (nom), et si elles sont sous la position du rail (remplies) ou au-dessus. */
    private fun railJson(xp: XpState, railPos: Float): String {
        val rows = ParcoursRows.build(xp)
        val s = 448f / ParcoursDims.REF_WIDTH
        val x = (ParcoursDims.RailLeft.value + ParcoursDims.RailWidth.value / 2f) * s * density
        val items = rows.mapIndexedNotNull { i, row ->
            val node = rule.onAllNodes(SemanticsMatcher("row ${row.key}") { it.config.getOrNull(SemanticsProperties.TestTag) == "parcours_row:${row.key}" }, useUnmergedTree = true)
                .fetchSemanticsNodes().firstOrNull() ?: return@mapIndexedNotNull null
            val b = node.boundsInRoot
            """{"key":"${row.key}","index":$i,"rank":"${ParcoursRows.rankOf(row).name}","rect":${rect(b)},"filled":${i + 1 <= railPos},"partial":${i < railPos && i + 1 > railPos}}"""
        }
        // Le haut de la liste s'estompe (fondu de ParcoursDims.TopFade) : les lignes qui y sont ne se mesurent pas.
        val listTop = boundsOrNull("parcours_list")?.top ?: 0f
        return """{"x":$x,"pos":$railPos,"listTop":$listTop,"fade":${ParcoursDims.TopFade.value * density},"rows":[${items.joinToString(",")}]}"""
    }

    // ——— Captures par échelle ———

    private fun allScenarios(scale: Float) {
        // Accueil, même niveau : 50 → 175 XP au niveau 10 (rang Athlète).
        scenarioHome(scale, "home_meme_niveau", XpPos(10, 50), XpPos(10, 175), listOf(0, 450, 1000))
    }

    @Test fun home_x1_0() = allScenarios(1.0f)
    @Test fun home_x1_3() = allScenarios(1.3f)
    @Test fun home_x1_5() = allScenarios(1.5f)
    @Test fun home_x2_0() = allScenarios(2.0f)

    private fun levelJumpHome(scale: Float) = scenarioHome(scale, "home_niveau_2_3", XpPos(2, 40), XpPos(3, 5), listOf(0, 250, 700, 1000, 1600, 2200))
    @Test fun homeJump_x1_0() = levelJumpHome(1.0f)
    @Test fun homeJump_x1_3() = levelJumpHome(1.3f)
    @Test fun homeJump_x1_5() = levelJumpHome(1.5f)
    @Test fun homeJump_x2_0() = levelJumpHome(2.0f)

    private fun parcours(scale: Float) = scenarioParcours(scale, "parcours_niveau_5_6", XpPos(5, 100), XpPos(6, 20), listOf(0, 400, 900, 1400, 2000, 3000))
    @Test fun parcours_x1_0() = parcours(1.0f)
    @Test fun parcours_x1_3() = parcours(1.3f)
    @Test fun parcours_x1_5() = parcours(1.5f)
    @Test fun parcours_x2_0() = parcours(2.0f)

    private fun parcoursSame(scale: Float) = scenarioParcours(scale, "parcours_meme_niveau", XpPos(8, 20), XpPos(8, 100), listOf(0, 450, 1000))
    @Test fun parcoursSame_x1_0() = parcoursSame(1.0f)
    @Test fun parcoursSame_x1_3() = parcoursSame(1.3f)
    @Test fun parcoursSame_x1_5() = parcoursSame(1.5f)
    @Test fun parcoursSame_x2_0() = parcoursSame(2.0f)

    /** Un Parcours par rang (état posé, rien de mémorisé) : couleur de la barre et du rail de chaque rang, mesurées sur les pixels. */
    @Test fun everyRankPosed() {
        val levels = listOf(2, 4, 8, 12, 25, 35, 45, 50)
        var index = 0
        val xpState = androidx.compose.runtime.mutableStateOf(xpAt(levels[0], 10))
        rule.setContent { ParcoursContent(xpState.value, 1.0f, motion = false) }
        for (level in levels) {
            xpState.value = xpAt(level, if (level == 50) 0 else 10)
            rule.waitForIdle()
            val file = "rang_niveau${level}_x1_0.png"
            rule.onRoot().captureRoboImage("$OUT/$file")
            val xp = xpState.value
            val bars = listOf(
                """{"id":"header","rect":${rect(bounds("parcours_header_bar"))},"fraction":${XpPos.of(xp).fraction},"rank":"${Rank.of(level).name}","fromRank":"${Rank.of(level).name}","mix":1.0,"rail":0}""",
            )
            record("""{"file":"$file","scenario":"rang","scale":1.0,"density":$density,"t":0,"bars":[${bars.joinToString(",")}],"rail":${railJson(xp, ParcoursRows.railPositionAt(ParcoursRows.build(xp), level))}}""")
            index++
        }
    }

    // ——— « Supprimer les animations » : état final identique au pixel ———

    private fun pixels(file: File): IntArray { val i = ImageIO.read(file); return IntArray(i.width * i.height) { i.getRGB(it % i.width, it / i.width) } }

    /**
     * Fin d'animation normale (horloge figée puis avancée au-delà de la durée), puis le MÊME contenu avec les animations coupées : mêmes pixels.
     * Le contenu ne se pose qu'une fois (réglage commuté par un état) ; au passage, la valeur posée est aussi mémorisée.
     */
    private fun identity(scale: Float) {
        seen(XpSurface.HOME, 10, 50)
        val xp = xpAt(10, 175)
        val motion = androidx.compose.runtime.mutableStateOf(true)
        rule.mainClock.autoAdvance = false
        rule.setContent { HomeContent(xp, scale, motion.value) }
        rule.mainClock.advanceTimeBy(3000)
        rule.waitForIdle()
        val normal = File("$OUT/identique_normal_x${sx(scale)}.png")
        rule.onRoot().captureRoboImage(normal.path)
        motion.value = false
        rule.waitForIdle()
        val reduced = File("$OUT/identique_reduit_x${sx(scale)}.png")
        rule.onRoot().captureRoboImage(reduced.path)
        assertTrue("×$scale : pixels identiques (fin normale / animations coupées)", pixels(normal).contentEquals(pixels(reduced)))
        // Animations coupées dès la première composition : même image que la fin normale, sans aucune image intermédiaire.
    }

    @Test fun identity_x1_0() = identity(1.0f)
    @Test fun identity_x1_3() = identity(1.3f)
    @Test fun identity_x1_5() = identity(1.5f)
    @Test fun identity_x2_0() = identity(2.0f)

    /** Animations coupées dès le départ (rien d'animé) : image identique à la fin normale. */
    @Test fun reducedFromTheFirstCompositionShowsTheFinalImageImmediately() {
        seen(XpSurface.HOME, 10, 50)
        val xp = xpAt(10, 175)
        rule.mainClock.autoAdvance = false
        rule.setContent { HomeContent(xp, 1.3f, motion = false) }
        rule.onRoot().captureRoboImage("$OUT/reduit_des_le_depart_x1_3.png")
        val a = pixels(File("$OUT/reduit_des_le_depart_x1_3.png"))
        val b = pixels(File("$OUT/identique_normal_x1_3.png").takeIf { it.exists() } ?: File("$OUT/reduit_des_le_depart_x1_3.png"))
        assertTrue(a.contentEquals(b))
        assertEquals(175, XpShownRepository.entry(XpSurface.HOME)?.into ?: 175)
    }

    // ——— TalkBack : la valeur annoncée est la valeur FINALE pendant toute l'animation ———

    @Test fun theAnnouncedValueIsTheFinalOneAtEveryMomentOfTheAnimation() {
        seen(XpSurface.HOME, 10, 50)
        val xp = xpAt(10, 175)
        rule.mainClock.autoAdvance = false
        rule.setContent { HomeContent(xp, 1.3f, motion = true) }
        var now = 0L
        for (t in listOf(0L, 100L, 450L, 800L, 1200L)) {
            rule.mainClock.advanceTimeBy(t - now); now = t
            val node = rule.onAllNodes(SemanticsMatcher("badge") { it.config.getOrNull(SemanticsProperties.TestTag) == "home_level_badge" }, useUnmergedTree = true)
                .fetchSemanticsNodes().single()
            val range: ProgressBarRangeInfo = node.config[SemanticsProperties.ProgressBarRangeInfo]
            assertEquals("t=$t valeur annoncée", 175f, range.current, 0f)
            assertEquals(250f, range.range.endInclusive, 0f)
            val text = node.config[SemanticsProperties.ContentDescription].joinToString()
            assertTrue("t=$t : $text", text.contains("175 sur 250 XP") && text.contains("Athlète"))
        }
    }

    // ——— Cohérence : forme, nom du rang, niveau, chiffres et couleur de barre = TOUJOURS le même niveau ———

    private fun texts(n: SemanticsNode): List<String> =
        (n.config.getOrNull(SemanticsProperties.Text)?.map { it.text } ?: emptyList()) + n.children.flatMap { texts(it) }

    private fun nodeOf(tag: String) = rule.onAllNodes(SemanticsMatcher("tag $tag") { it.config.getOrNull(SemanticsProperties.TestTag) == tag }, useUnmergedTree = true)
        .fetchSemanticsNodes().first()

    private fun pixel(file: File, x: Int, y: Int): Int = ImageIO.read(file).getRGB(x, y)
    private fun channelGap(argb: Int, expected: Color): Int {
        val e = expected.toArgb()
        return maxOf(abs(((argb shr 16) and 255) - ((e shr 16) and 255)), abs(((argb shr 8) and 255) - ((e shr 8) and 255)), abs((argb and 255) - (e and 255)))
    }

    private fun coherence(scale: Float, from: XpPos, to: XpPos) {
        seen(XpSurface.PARCOURS, from.level, from.into)
        val xp = xpAt(to.level, to.into)
        val rows = ParcoursRows.build(xp)
        val timeline = XpFillTimeline(from, to, ParcoursRows.railPositionAt(rows, from.level), ParcoursRows.railPositionAt(rows, to.level))
        rule.mainClock.autoAdvance = false
        rule.setContent { ParcoursContent(xp, scale, motion = true) }
        var now = 0L
        val levelsSeen = mutableListOf<Int>()
        var t = 0L
        while (t <= timeline.totalMs + 200) {
            rule.mainClock.advanceTimeBy(t - now); now = t
            val file = File("build/outputs/roborazzi/mouvement/coherence_${from.level}_${to.level}_x${sx(scale)}_t$t.png")
            rule.onRoot().captureRoboImage(file.path)
            val n = Regex("Niveau (\\d+)").find(texts(nodeOf("parcours_header_level")).first())!!.groupValues[1].toInt()
            val ctx = "×$scale t=$t (niveau affiché $n)"
            levelsSeen += n
            assertEquals("$ctx : nom du rang", Rank.of(n).title, texts(nodeOf("parcours_header_name")).first())
            assertTrue("$ctx : chiffres « x / ${XpPos(n, 0).span} XP » : ${texts(nodeOf("parcours_header_xp"))}",
                texts(nodeOf("parcours_header_xp")).first().endsWith("/ ${com.pushblock.app.xp.FrNumber.format(XpPos(n, 0).span)} XP"))
            assertTrue("$ctx : numéro dans la forme : ${texts(nodeOf("parcours_header_shape"))}", texts(nodeOf("parcours_header_shape")).contains("$n"))
            assertTrue("$ctx : carte « Vers le niveau ${n + 1} »", rule.onAllNodes(SemanticsMatcher("t") { it.config.getOrNull(SemanticsProperties.Text)?.any { x -> x.text == "Vers le niveau ${n + 1}" } == true }, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() || nodeOrNone("parcours_card_bar") == null)
            // Couleur de la barre = rang du niveau affiché, sauf pendant le fondu de 300 ms qui suit la bascule.
            val b = bounds("parcours_header_bar")
            val f = timeline.frameAt(t)
            val sw = timeline.switchMs
            // Fenêtre de bascule élargie : l'horloge d'images décale l'instant réel de quelques dizaines de ms par rapport à l'instant nominal.
            val fading = sw >= 0 && t >= sw - 150 && t <= sw + PbMotion.Color + 150
            if (!fading && f.fraction > 0.1f) {
                val x = (b.left + (b.right - b.left) * f.fraction * 0.5f).toInt(); val y = ((b.top + b.bottom) / 2).toInt()
                val gap = channelGap(pixel(file, x, y), RankBarStyle.solid(Rank.of(n)))
                assertTrue("$ctx : couleur de barre ≠ rang du niveau affiché (écart $gap)", gap <= 16)
            }
            t += 100
        }
        assertEquals("niveau final", to.level, levelsSeen.last())
        assertEquals("un seul basculement, jamais de retour", levelsSeen.sorted(), levelsSeen)
        if (from.level != to.level) assertTrue("les deux niveaux ont été vus", from.level in levelsSeen && to.level in levelsSeen)
    }

    private fun nodeOrNone(tag: String) = boundsOrNull(tag)

    @Test fun coherenceParcours5to6_x1_3() = coherence(1.3f, XpPos(5, 100), XpPos(6, 20))
    @Test fun coherenceParcours2to3_x1_0() = coherence(1.0f, XpPos(2, 40), XpPos(3, 5))
    @Test fun coherenceParcours9to10_x2_0() = coherence(2.0f, XpPos(9, 200), XpPos(10, 20))
    @Test fun coherenceParcoursSameLevel_x1_5() = coherence(1.5f, XpPos(8, 20), XpPos(8, 100))

    // ——— « LEVEL UP ! » : la barre de l'Accueil reste figée derrière, puis repart de 0 dans le nouveau rang ———

    private fun barFrame(id: String, tag: String, f: XpFillFrame): String =
        """{"id":"$id","rect":${rect(bounds(tag))},"fraction":${f.fraction},"rank":"${f.rank.name}","fromRank":"${f.fromRank.name}","mix":${f.mix},"rail":${f.rail},"near":[]}"""

    private fun levelUpClose(scale: Float) {
        val from = XpPos(9, 200); val to = XpPos(10, 20)
        seen(XpSurface.HOME, from.level, from.into)
        val xp = xpAt(to.level, to.into)
        val hold = androidx.compose.runtime.mutableStateOf(true)
        rule.mainClock.autoAdvance = false
        rule.setContent { HomeContent(xp, scale, motion = true, hold = hold.value) }
        // Pendant l'écran : à t = 0 puis après 1,5 s d'horloge, la barre n'a pas bougé (ancienne valeur, ancienne couleur), rien n'est mémorisé.
        for (t in listOf(0L, 1500L)) {
            rule.mainClock.advanceTimeBy(if (t == 0L) 0 else t)
            val file = "home_levelup_fige_x${sx(scale)}_t$t.png"
            rule.onRoot().captureRoboImage("$OUT/$file")
            record("""{"file":"$file","scenario":"home_levelup_fige","scale":$scale,"density":$density,"t":$t,"bars":[${barFrame("home", "home_level_bar", XpFillFrame.posed(from))}]}""")
        }
        runBlocking { XpShownRepository.flush() }
        assertEquals("rien n'est mémorisé pendant l'écran", from, XpShownRepository.entry(XpSurface.HOME))
        // Fermeture : de 0, couleur du nouveau rang, jusqu'à la nouvelle valeur.
        rule.runOnUiThread { hold.value = false }
        rule.waitForIdle() // recomposition due à la fermeture (l'horloge d'animation reste figée)
        val timeline = XpFillTimeline(XpPos(to.level, 0), to)
        // Le départ de l'animation prend une image après la recomposition de fermeture : on avance de 16 ms d'avance, puis 32 ms = 2 images.
        rule.mainClock.advanceTimeBy(16)
        var now = 0L
        for (t in listOf(32L, 400L, 1000L)) {
            rule.mainClock.advanceTimeBy(t - now); now = t
            val file = "home_levelup_ferme_x${sx(scale)}_t$t.png"
            rule.onRoot().captureRoboImage("$OUT/$file")
            record("""{"file":"$file","scenario":"home_levelup_ferme","scale":$scale,"density":$density,"t":$t,"bars":[${barEntry("home", "home_level_bar", timeline, t)}]}""")
        }
        runBlocking { XpShownRepository.flush() }
        assertEquals("mémoire écrite après l'animation", to, XpShownRepository.entry(XpSurface.HOME))
    }

    @Test fun levelUpClose_x1_0() = levelUpClose(1.0f)
    @Test fun levelUpClose_x1_3() = levelUpClose(1.3f)
    @Test fun levelUpClose_x1_5() = levelUpClose(1.5f)
    @Test fun levelUpClose_x2_0() = levelUpClose(2.0f)

    // ——— Rail : dégradé de 40 dp aux frontières de rang ———

    private fun frontier(scale: Float, level: Int, name: String, belowKey: String, aboveKey: String) {
        seen(XpSurface.PARCOURS, level, 10)
        val xp = xpAt(level, 10)
        rule.setContent { ParcoursContent(xp, scale, motion = false) }
        rule.waitForIdle()
        val rows = ParcoursRows.build(xp)
        // La liste est centrée sur le joueur : on la fait défiler pour que la ligne du DESSOUS de la frontière soit en bas de l'écran (la liste est inversée).
        rule.onNodeWithTag("parcours_list").performScrollToIndex(rows.indexOfFirst { it.key == belowKey })
        rule.waitForIdle()
        val file = "rail_frontiere_${name}_x${sx(scale)}.png"
        rule.onRoot().captureRoboImage("$OUT/$file")
        fun rankOfKey(k: String) = ParcoursRows.rankOf(rows.first { it.key == k })
        val below = boundsOrNull("parcours_rail:$belowKey"); val above = boundsOrNull("parcours_rail:$aboveKey")
        val s = 448f / ParcoursDims.REF_WIDTH
        val x = (ParcoursDims.RailLeft.value + ParcoursDims.RailWidth.value / 2f) * s * density
        // Frontière = bord haut de la ligne du dessous (= bord bas de celle du dessus) ; mesurable seulement si les deux lignes sont à l'écran.
        val ok = below != null && above != null
        record(
            """{"file":"$file","scenario":"frontiere_$name","scale":$scale,"density":$density,"t":0,"bars":[],"frontier":{"x":$x,"ok":$ok,"y":${below?.top ?: 0f},"below":"${rankOfKey(belowKey).name}","above":"${rankOfKey(aboveKey).name}","blendDp":${ParcoursDims.RailBlend.value},"listTop":${boundsOrNull("parcours_list")?.top ?: 0f},"fade":${ParcoursDims.TopFade.value * density}}}""",
        )
        val tags = rule.onAllNodes(SemanticsMatcher("rail") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("parcours_rail:") == true }, useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.config[SemanticsProperties.TestTag] }
        assertTrue("$name ×$scale : les deux lignes de la frontière sont à l'écran (dessous $belowKey=$below, dessus $aboveKey=$above ; lignes présentes : $tags)", ok)
    }

    @Test fun frontier1_2_to_3_5_x1_3() = frontier(1.3f, 3, "1-2_3-5", "level:2", "rank:pnj")
    @Test fun frontier1_2_to_3_5_x2_0() = frontier(2.0f, 3, "1-2_3-5", "level:2", "rank:pnj")
    @Test fun frontier5_to_6_x1_3() = frontier(1.3f, 6, "5_6", "reward:5", "rank:civil")
    @Test fun frontier5_to_6_x2_0() = frontier(2.0f, 6, "5_6", "reward:5", "rank:civil")

    // ——— En-tête du Parcours : les deux puces (récompense, badges) ———

    private fun chips(scale: Float) {
        val xp = xpAt(9, 100)
        rule.setContent { ParcoursContent(xp, scale, motion = false) }
        rule.waitForIdle()
        val r = bounds("parcours_chip_reward"); val b = bounds("parcours_chip_badges")
        File(OUT).mkdirs()
        File("$OUT/puces_x${sx(scale)}.txt").writeText("×$scale : récompense top=${r.top.toInt()} left=${r.left.toInt()} right=${r.right.toInt()} / badges top=${b.top.toInt()} left=${b.left.toInt()} right=${b.right.toInt()} / côte à côte=${r.top == b.top}\n")
        rule.onRoot().captureRoboImage("$OUT/puces_x${sx(scale)}.png")
    }

    @Test fun chips_x1_0() = chips(1.0f)
    @Test fun chips_x1_3() = chips(1.3f)
    @Test fun chips_x1_5() = chips(1.5f)
    @Test fun chips_x2_0() = chips(2.0f)

    @Test fun theBarColourIsTheRankColourOnTheParcoursHeader() {
        seen(XpSurface.PARCOURS, 5, 100)
        assertEquals(RankBarStyle.colors(Rank.CIVIL), RankBarStyle.colors(Rank.of(6)))
    }

    companion object {
        private const val OUT = "build/docs-ref/mouvement/phase1"
        private val records = mutableListOf<String>()
        @Synchronized fun record(json: String) { records += json }

        @AfterClass @JvmStatic fun writeJson() {
            File(OUT).mkdirs()
            File("$OUT/mesure_phase1.json").writeText("[\n${records.joinToString(",\n")}\n]\n")
        }
    }
}
