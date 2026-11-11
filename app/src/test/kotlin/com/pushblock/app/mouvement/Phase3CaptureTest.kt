package com.pushblock.app.mouvement

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.home.AppRow
import com.pushblock.app.home.GoalKind
import com.pushblock.app.home.HomeRing
import com.pushblock.app.home.HomeTileId
import com.pushblock.app.home.HomeTiles
import com.pushblock.app.home.HomeTilesInput
import com.pushblock.app.home.PageType
import com.pushblock.app.home.RingUiState
import com.pushblock.app.home.WeeklyGoal
import com.pushblock.app.progress.ObjectiveDay
import com.pushblock.app.progress.ObjectiveDayState
import com.pushblock.app.progress.WeekObjective
import com.pushblock.app.ui.components.Appearance
import com.pushblock.app.ui.components.GaugeMemory
import com.pushblock.app.ui.components.GaugeShown
import com.pushblock.app.ui.components.LocalGaugeMemory
import com.pushblock.app.ui.components.LocalAppearance
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.palette
import com.pushblock.app.ui.screen.GoalsSection
import com.pushblock.app.ui.screen.HomeTopRow
import com.pushblock.app.ui.screen.PageDims
import com.pushblock.app.ui.screen.TimeLeftCard
import com.pushblock.app.ui.screen.HomePageUi
import com.pushblock.app.ui.screen.HomePageView
import com.pushblock.app.ui.screen.usageColor
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbDims
import com.pushblock.app.ui.theme.PbMotion
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.xp.FrNumber
import com.pushblock.app.xp.XpCurve
import com.pushblock.app.xp.XpState
import java.io.File
import kotlin.math.roundToInt
import org.junit.AfterClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Phase 3 : captures Roborazzi à horloge FIGÉE (début, milieu, fin) des éléments de l'Accueil (module principal, « Temps restant », « Objectifs », rangée du haut)
 * à ×1,0 / 1,3 / 1,5 / 2,0, jamais de plein cadre en boucle (un élément par test). Écrit `mesure_phase3.json` (cadres des nœuds, textes de l'arbre sémantique, valeurs
 * attendues calculées par la chronologie PURE) pour `docs/ref/tools/measure_accueil.py`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class Phase3CaptureTest {
    @get:Rule val rule = createComposeRule()

    private val min = 60_000L
    private val mon = 20_000L
    private fun sx(s: Float) = s.toString().replace('.', '_')
    private fun hex(c: Color) = "\"#%08X\"".format(c.toArgb())
    private fun f(v: Float) = "%.5f".format(java.util.Locale.ROOT, v)

    private fun p(t: Long, slot: Int, offset: Int, dur: Int, easing: androidx.compose.animation.core.Easing = PbMotion.Decelerate, delay: Int = 0) =
        HomeCascade.progress(t, HomeCascade.cardDelay(slot).toLong(), offset + delay, dur, easing)

    private fun nodes(): List<SemanticsNode> = rule.onAllNodes(SemanticsMatcher("tous") { true }, useUnmergedTree = true).fetchSemanticsNodes()
    private fun rect(n: SemanticsNode) = n.boundsInRoot.let { "[${it.left.toInt()},${it.top.toInt()},${it.right.toInt()},${it.bottom.toInt()}]" }
    private fun desc(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString("") ?: ""
    private fun tag(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.TestTag) ?: ""
    // Texte lu : le texte DESSINÉ à l'image pour un StableText (ShownText ; sa sémantique « Text » est le texte final), sinon le texte de l'arbre.
    private fun texts(): String = nodes().mapNotNull { it.config.getOrNull(com.pushblock.app.ui.components.ShownText) ?: it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { s -> s.text } }
        .joinToString(",") { "\"" + it.replace("\"", "'") + "\"" }

    private val input = HomeTilesInput(45 * min, 180 * min, 12 * 60, listOf(AppRow("a", "Insta", 20 * min, 60 * min, false)), 1, 2, 2, 0, 90 * min, weekPushUps = 120, weekGoal = 200)

    /** [mid] : instant du milieu choisi PAR ÉLÉMENT (la courbe `Decelerate` est déjà à 90 % au quart de la durée : un milieu à mi-durée ne montrerait rien). */
    private fun run(element: String, scale: Float, mid: Long, content: @androidx.compose.runtime.Composable () -> Unit, expected: (Long) -> String, extra: (Long) -> String = { "" }, memory: GaugeMemory? = null) {
        val appearance = Appearance.frozen(0L)
        rule.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, scale), LocalMotionEnabled provides true, LocalAppearance provides appearance,
                LocalGaugeMemory provides memory,
            ) {
                PushBlockTheme { Box(Modifier.padding(8.dp)) { content() } }
            }
        }
        for ((label, t) in listOf("debut" to 0L, "milieu" to mid, "fin" to 3000L)) {
            appearance.now = t
            rule.waitForIdle()
            val file = "build/docs-ref/mouvement/phase3/${element}_${label}_x${sx(scale)}.png"
            rule.onRoot().captureRoboImage(file)
            val ns = nodes()
            val nodeJson = ns.filter { desc(it).isNotEmpty() || tag(it) in setOf("progress_bar", "goal_circles") }
                .joinToString(",") { """{"desc":"${desc(it).replace("\"", "'")}","tag":"${tag(it)}","rect":${rect(it)}}""" }
            record(
                """{"file":"${File(file).name}","element":"$element","scale":$scale,"t":$t,"density":3.0,"nodes":[$nodeJson],"texts":[${texts()}],""" +
                    """"expected":{${expected(t)}}${extra(t).let { if (it.isEmpty()) "" else ",$it" }}}""",
            )
        }
    }

    private fun module(scale: Float) {
        val screen = HomeTiles.screenToday(input)
        val app = HomeTiles.blockedApp(input)
        val week = HomeTiles.weekPushUps(input)
        val tiles = listOf(screen, app, week)
        val ring = RingUiState(37, 50, "Pompes")
        val page = HomePageUi(PageType.RING_TILES, HomeRing.DAILY, ring, listOf(HomeTileId.SCREEN_TODAY to screen, HomeTileId.BLOCKED_APP to app, HomeTileId.WEEK_PUSHUPS to week))
        val dims = PageDims.of(448.dp - PbDims.ScreenMargin * 2)
        run(
            "module", scale, 180L,
            { val a = LocalAppearance.current; HomePageView(page, dims, false, {}, {}, {}, edit = null, reveal = a.reveal(1)) },
            { t ->
                val pr = p(t, 1, 0, PbMotion.GaugeFill)
                val tp = tiles.indices.map { p(t, 1, HomeCascade.staggerOffset(it + 1), PbMotion.GaugeFill) }
                val fills = tiles.mapIndexed { i, ti -> (if (ti.rewarded) 1f else ti.fill.coerceIn(0f, 1f)) * tp[i] }
                val tileTexts = tiles.mapIndexed { i, ti -> ti.shown!!.text((tp[i] * ti.shown!!.number).roundToInt()) }
                """"ring":{"p":${f(pr)},"fraction":${f(ring.fraction * pr)},"text":"${FrNumber.format((pr * ring.value).roundToInt())}","color":${hex(PbColors.RingProgress)},"track":${hex(PbColors.RingTrack)}},""" +
                    """"tiles":[${tiles.indices.joinToString(",") { i -> """{"p":${f(tp[i])},"fill":${f(fills[i])},"text":"${tileTexts[i]}","light":${hex(tiles[i].tone.palette().gaugeLight)},"bg":${hex(tiles[i].tone.palette().background)}}""" }}]"""
            },
            { """"dims":{"ring":${dims.ring.value},"tile":${dims.tile.value},"column":${dims.column.value}}""" },
        )
    }

    private val apps = listOf(
        AppRow("a", "Instagram", 12 * min, 60 * min, false),
        AppRow("b", "TikTok", 45 * min, 60 * min, false),
        AppRow("c", "YouTube", 20 * min, 90 * min, false),
    )

    private fun timeLeft(scale: Float) = run(
        "temps_restant", scale, 240L, { TimeLeftCard(apps, 2) },
        { t ->
            val rows = apps.mapIndexed { i, a ->
                val pp = p(t, 2, HomeCascade.staggerOffset(i), PbMotion.GaugeFill)
                """{"p":${f(pp)},"fraction":${f(a.fraction * pp)},"text":"${com.pushblock.app.home.HomeLogic.durationLabel((pp * Math.ceil(a.remainingMs / 60_000.0)).roundToInt() * 60_000L)}","color":${hex(usageColor(a.level))},"track":${hex(PbColors.Track)}}"""
            }
            """"rows":[${rows.joinToString(",")}]"""
        },
    )

    private fun objective() = WeekObjective(
        mon, mon + 4,
        listOf(ObjectiveDayState.VALID, ObjectiveDayState.VALID, ObjectiveDayState.FAILED, ObjectiveDayState.VALID, ObjectiveDayState.TODAY, ObjectiveDayState.FUTURE, ObjectiveDayState.FUTURE)
            .mapIndexed { i, s -> ObjectiveDay(mon + i, s) },
        false,
    )

    private fun goals(scale: Float) {
        val obj = objective()
        val list = listOf(WeeklyGoal(GoalKind.FREE_CHALLENGES, 2, 3), WeeklyGoal(GoalKind.DAYS_UNDER_LIMITS, 3, 7, obj), WeeklyGoal(GoalKind.DAYS_WITHOUT_JOKER, 3, 3))
        run(
            "objectifs", scale, 340L, { GoalsSection(list, {}, firstCardIndex = 3) },
            { t ->
                val circles = (0..2).map { i -> if (i < 2) p(t, 3, i * PbMotion.CircleStep, PbMotion.Color) else 0f }
                val bars = (0..6).map { i -> p(t, 4, HomeCascade.staggerOffset(i), PbMotion.BarRise) }
                val count = p(t, 4, 0, PbMotion.CountUp)
                val seal = p(t, 5, 0, PbMotion.PopBadge, PbMotion.Pop)
                """"circles":[${circles.joinToString(",") { f(it) }}],"bars":[${bars.joinToString(",") { f(it) }}],"states":["V","V","F","V","T","U","U"],""" +
                    """"subtitle":"${obj.inProgressSubtitle((count * 3).roundToInt())}","seal":${f(seal)},"blue":${hex(PbColors.AccentBlue)},"red":${hex(PbColors.UsageRed)},"track":${hex(PbColors.Track)},"sealColor":${hex(PbColors.GoalSeal)}"""
            },
        )
    }

    private fun topRow(scale: Float) {
        val xp = XpState(true, XpCurve.xpForLevel(7) + 40, 0, emptyMap(), emptyMap())
        run(
            "rangee_haut", scale, 100L,
            { val a = LocalAppearance.current; HomeTopRow(12, xp, com.pushblock.app.mouvement.XpFillFrame.posed(xp), {}, {}, {}, reveal = a.reveal(0)) },
            { t -> val pp = p(t, 0, 0, PbMotion.CountUp); """"flame":{"p":${f(pp)},"text":"${FrNumber.format((9 + pp * 3).roundToInt())}"}""" },
            // La flamme part de la dernière série vue (9), jamais de 0 : 9 → 12.
            memory = object : GaugeMemory {
                override fun last(key: String) = if (key == "flame") GaugeShown(0f, 9f) else null
                override fun put(key: String, value: GaugeShown) {}
            },
        )
    }

    @Test fun module_x1_0() = module(1.0f)
    @Test fun module_x1_3() = module(1.3f)
    @Test fun module_x1_5() = module(1.5f)
    @Test fun module_x2_0() = module(2.0f)
    @Test fun tempsRestant_x1_0() = timeLeft(1.0f)
    @Test fun tempsRestant_x1_3() = timeLeft(1.3f)
    @Test fun tempsRestant_x1_5() = timeLeft(1.5f)
    @Test fun tempsRestant_x2_0() = timeLeft(2.0f)
    @Test fun objectifs_x1_0() = goals(1.0f)
    @Test fun objectifs_x1_3() = goals(1.3f)
    @Test fun objectifs_x1_5() = goals(1.5f)
    @Test fun objectifs_x2_0() = goals(2.0f)
    @Test fun rangeeHaut_x1_0() = topRow(1.0f)
    @Test fun rangeeHaut_x1_3() = topRow(1.3f)
    @Test fun rangeeHaut_x1_5() = topRow(1.5f)
    @Test fun rangeeHaut_x2_0() = topRow(2.0f)

    companion object {
        private val records = mutableListOf<String>()
        @Synchronized fun record(json: String) { records += json }

        @AfterClass @JvmStatic fun writeJson() {
            File("build/docs-ref/mouvement/phase3").mkdirs()
            File("build/docs-ref/mouvement/phase3/mesure_phase3.json").writeText("[\n${records.joinToString(",\n")}\n]\n")
        }
    }
}
