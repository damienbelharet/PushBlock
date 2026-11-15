package com.pushblock.app.mouvement

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.block.ChallengeRing
import com.pushblock.app.home.TileIcon
import com.pushblock.app.home.TileTone
import com.pushblock.app.home.TileUiState
import com.pushblock.app.ui.components.HomeTile
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.PageIndicator
import com.pushblock.app.ui.components.ShakeMotion
import com.pushblock.app.ui.components.rememberArenaAnim
import com.pushblock.app.ui.components.rememberMarkerScale
import com.pushblock.app.ui.components.shake
import com.pushblock.app.ui.screen.Tab
import com.pushblock.app.ui.screen.onboardingTransition
import com.pushblock.app.ui.screen.scrollToPageAnimated
import com.pushblock.app.ui.screen.tabTransition
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PushBlockTheme
import java.io.File
import kotlinx.coroutines.launch
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Phase 5b, preuve « aucun changement visible » (docs/PLAN_mouvement.md §25.7) : chaque élément dont l'animation migre vers `PbMotion` est capturé à HORLOGE FIGÉE
 * (16 ms = début, puis 150 / 400 ms = milieu, puis la fin) aux échelles ×1,3 et ×2,0. Le dossier de sortie vient du fichier `app/build/tmp/phase5b_phase.txt`
 * (« avant » ou « apres ») : on lance le test AVANT la migration, puis APRÈS ; [Phase5bComparaisonTest] compare les deux dossiers pixel à pixel.
 * Les décors ne contiennent que le composant testé, appelé comme en production (mêmes fonctions : `tabTransition`, `onboardingTransition`, `scrollToPageAnimated`, …).
 * Sorties dans `app/build/docs-ref/mouvement/phase5b/<phase>/`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class Phase5bAvantApresTest {
    @get:Rule val rule = createComposeRule()

    private val phase = runCatching { File("build/tmp/phase5b_phase.txt").readText().trim() }.getOrDefault("avant")
    private val dir = File("build/docs-ref/mouvement/phase5b/$phase").also { it.mkdirs() }

    /** Instants de capture (ms après le déclenchement) : début, milieu, milieu, fin. */
    private val times = listOf(16, 150, 400, 3000)

    private fun host(scale: Float, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), LocalMotionEnabled provides true) {
                PushBlockTheme { Box(Modifier.fillMaxSize().background(PbColors.Background)) { content() } }
            }
        }
        rule.mainClock.advanceTimeByFrame()
    }

    /** Déclenche [trigger], puis capture aux instants [times] (avance cumulée, horloge figée). */
    private fun play(name: String, scale: Float, extra: List<Int> = emptyList(), trigger: () -> Unit) {
        val tag = "x" + scale.toString().replace('.', '_')
        rule.runOnIdle { trigger() }
        var elapsed = 0
        for (t in (times + extra).sorted()) {
            rule.mainClock.advanceTimeBy((t - elapsed).toLong())
            elapsed = t
            rule.onRoot().captureRoboImage(File(dir, "${name}_${tag}_t${t.toString().padStart(4, '0')}.png").path)
        }
    }

    // ——— Anneau du défi (RingStep) ———
    private fun ring(scale: Float) {
        var count by mutableIntStateOf(0)
        host(scale) { Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) { ChallengeRing(count, 5, false) } }
        play("anneau_defi", scale) { count = 3 }
    }
    @Test fun anneau_x1_3() = ring(1.3f)
    @Test fun anneau_x2_0() = ring(2.0f)

    // ——— Tuile de l'Accueil (4 couleurs animées) ———
    private fun tuile(scale: Float) {
        var tone by mutableStateOf(TileTone.PURPLE)
        host(scale) {
            HomeTile(TileUiState(tone, TileIcon.SCREEN, "1 h 12", "Temps d'écran", 0.6f), Modifier.size(180.dp, 70.dp).padding(8.dp))
        }
        play("tuile_couleurs", scale) { tone = TileTone.AMBER }
    }
    @Test fun tuile_x1_3() = tuile(1.3f)
    @Test fun tuile_x2_0() = tuile(2.0f)

    // ——— Points de pagination (animateDpAsState) ———
    private fun points(scale: Float) {
        var current by mutableIntStateOf(0)
        host(scale) { PageIndicator(4, current, Modifier.padding(24.dp)) }
        play("points_pagination", scale) { current = 2 }
    }
    @Test fun points_x1_3() = points(1.3f)
    @Test fun points_x2_0() = points(2.0f)

    // ——— Onglets (MainShell) ———
    private fun onglets(scale: Float) {
        var tab by mutableStateOf(Tab.HOME)
        val colors = mapOf(Tab.HOME to Color(0xFF204060), Tab.PROGRESS to Color(0xFF406020), Tab.JOURNEY to Color(0xFF602040), Tab.SETTINGS to Color(0xFF404040))
        host(scale) {
            AnimatedContent(targetState = tab, transitionSpec = { tabTransition() }, label = "tab") { t ->
                Box(Modifier.fillMaxSize().background(colors.getValue(t)).padding(24.dp)) { Text(t.label, color = Color.White) }
            }
        }
        play("onglets", scale) { tab = Tab.JOURNEY }
    }
    @Test fun onglets_x1_3() = onglets(1.3f)
    @Test fun onglets_x2_0() = onglets(2.0f)

    // ——— Onboarding (PermissionsScreen) ———
    private fun onboarding(scale: Float) {
        var index by mutableIntStateOf(0)
        var previous by mutableIntStateOf(0)
        val colors = listOf(Color(0xFF204060), Color(0xFF406020), Color(0xFF602040))
        host(scale) {
            AnimatedContent(targetState = index, transitionSpec = { onboardingTransition(previous) }, label = "onboarding") { i ->
                Box(Modifier.fillMaxSize().background(colors[i]).padding(24.dp)) { Text("Étape $i", color = Color.White) }
            }
        }
        play("onboarding", scale) { previous = index; index = 1 }
    }
    @Test fun onboarding_x1_3() = onboarding(1.3f)
    @Test fun onboarding_x2_0() = onboarding(2.0f)

    // ——— Défilement animé vers une page (éditeur de l'Accueil) ———
    @OptIn(ExperimentalFoundationApi::class)
    private fun pages(scale: Float) {
        var go by mutableIntStateOf(-1)
        val colors = listOf(Color(0xFF204060), Color(0xFF406020), Color(0xFF602040))
        host(scale) {
            val pager = rememberPagerState { 3 }
            androidx.compose.runtime.LaunchedEffect(go) { if (go >= 0) pager.scrollToPageAnimated(go) }
            HorizontalPager(pager, Modifier.fillMaxSize()) { i -> Box(Modifier.fillMaxSize().background(colors[i]).padding(24.dp)) { Text("Page $i", color = Color.White) } }
        }
        play("defilement_page", scale) { go = 2 }
    }
    @Test fun pages_x1_3() = pages(1.3f)
    @Test fun pages_x2_0() = pages(2.0f)

    // ——— Repère du joueur : arrivée en ressort puis respiration (boucle) ———
    private fun repere(scale: Float) {
        host(scale) {
            val s = rememberMarkerScale()
            Box(Modifier.fillMaxSize().padding(40.dp)) { Box(Modifier.size(80.dp).graphicsLayer { scaleX = s; scaleY = s }.background(PbColors.ButtonFill)) }
        }
        play("repere_joueur", scale, extra = listOf(1200, 1800)) { }
    }
    @Test fun repere_x1_3() = repere(1.3f)
    @Test fun repere_x2_0() = repere(2.0f)

    // ——— Arène : zoom, halo, révélation (délai 250 ms) ———
    private fun arene(scale: Float) {
        host(scale) {
            val a = rememberArenaAnim(unseen = true, onRevealed = {})
            Box(Modifier.fillMaxSize().padding(40.dp)) {
                Box(Modifier.size(120.dp).graphicsLayer { alpha = a.halo }.background(PbColors.AccentBlue))
                Box(Modifier.offset(20.dp, 20.dp).size(80.dp).graphicsLayer { scaleX = a.zoom; scaleY = a.zoom; alpha = a.reveal }.background(PbColors.ButtonFill))
            }
        }
        play("arene", scale, extra = listOf(250, 600, 900)) { }
    }
    @Test fun arene_x1_3() = arene(1.3f)
    @Test fun arene_x2_0() = arene(2.0f)

    // ——— Tremblement d'une ligne verrouillée ———
    private fun tremblement(scale: Float) {
        val anim = Animatable(0f)
        var launch by mutableIntStateOf(0)
        host(scale) {
            val scope = rememberCoroutineScope()
            androidx.compose.runtime.LaunchedEffect(launch) { if (launch > 0) scope.launch { anim.shake(true) } }
            Row(Modifier.fillMaxWidth().padding(24.dp)) {
                Box(Modifier.offset(x = ShakeMotion.offsetDp(anim.value).dp).size(120.dp, 40.dp).background(PbColors.ButtonFill))
            }
        }
        play("tremblement", scale, extra = listOf(30, 60, 90, 200)) { launch = 1 }
    }
    @Test fun tremblement_x1_3() = tremblement(1.3f)
    @Test fun tremblement_x2_0() = tremblement(2.0f)
}
