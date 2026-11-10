package com.pushblock.app.mouvement

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import com.pushblock.app.home.GoalContext
import com.pushblock.app.home.PageType
import com.pushblock.app.home.RingUiState
import com.pushblock.app.ui.components.Appearance
import com.pushblock.app.ui.components.LocalAppearance
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.revealCard
import com.pushblock.app.ui.screen.HomeModules
import com.pushblock.app.ui.screen.HomePageUi
import com.pushblock.app.ui.screen.HomeUiState
import com.pushblock.app.ui.theme.PushBlockTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Visibilité ≥ 50 % sur de VRAIS défilements (Robolectric) : une carte hors écran ne part qu'au seuil de 50 % et une seule fois ; une page du carrousel
 * ne part qu'à sa première apparition (page 2 → 1 → 2 sans rejeu). Voir `HomeCascadeTest` pour les règles pures.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class HomeVisibilityUiTest {
    @get:Rule val rule = createComposeRule()

    @Test fun anOffscreenCardStartsOnlyAboveFiftyPercentAndNeverReplays() {
        val session = Appearance.session()
        val scroll = androidx.compose.runtime.mutableStateOf<androidx.compose.foundation.ScrollState?>(null)
        rule.setContent {
            val state = rememberScrollState()
            scroll.value = state
            CompositionLocalProvider(LocalMotionEnabled provides true, LocalAppearance provides session) {
                PushBlockTheme {
                    // Zone défilante de 600 dp ; carte A (0..300) visible d'emblée ; carte B (800..1200, 400 dp) hors écran.
                    Box(Modifier.fillMaxWidth().height(600.dp).onGloballyPositioned { session.viewport = it.boundsInWindow() }) {
                        Column(Modifier.verticalScroll(state)) {
                            Box(Modifier.fillMaxWidth().height(300.dp).revealCard(0, 0))
                            Box(Modifier.fillMaxWidth().height(500.dp))
                            Box(Modifier.fillMaxWidth().height(400.dp).revealCard(2, 2))
                        }
                    }
                }
            }
        }
        fun scrollToDp(dp: Int) {
            val px = with(rule.density) { dp.dp.toPx() }.toInt()
            rule.runOnUiThread { runBlocking { scroll.value!!.scrollTo(px) } }
            rule.waitForIdle()
        }
        rule.waitForIdle()
        assertEquals("carte visible d'emblée : son retard de cascade", 0L, session.tracker.startOf(0))
        assertNull("carte hors écran : pas partie", session.tracker.startOf(2))
        // 40 % visible (B de 440 à 600 dp dans la zone) : sous le seuil.
        scrollToDp(360)
        assertNull("40 % : sous le seuil, pas partie", session.tracker.startOf(2))
        // 60 % visible : au-dessus du seuil, départ à l'instant courant, SANS retard de cascade.
        session.now = 1_000L
        scrollToDp(440)
        assertEquals("60 % : part, sans retard de cascade", 1_000L, session.tracker.startOf(2))
        // Second défilement : pas de rejeu.
        session.now = 5_000L
        scrollToDp(0)
        scrollToDp(440)
        assertEquals("un nouveau défilement ne la rejoue pas", 1_000L, session.tracker.startOf(2))
    }

    @Test fun carouselPageTwoThenOneThenTwoDoesNotReplay() {
        val session = Appearance.session()
        val page = HomePageUi(PageType.RING_TILES, null, null, listOf(null, null, null))
        val ring = RingUiState(0, 50, "Pompes")
        val state = HomeUiState(0L, 1, 1, emptyList(), emptyList(), GoalContext(7, 0), ring, ring, listOf(page, page, page), emptyMap())
        rule.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides true, LocalAppearance provides session) { PushBlockTheme { HomeModules(state) } }
        }
        rule.waitForIdle()
        assertNull("page 1 : appartient à la carte du module", session.tracker.startOf(HomeCascade.pageSlot(0)))
        assertNull("page 2 pas encore vue", session.tracker.startOf(HomeCascade.pageSlot(1)))
        session.now = 1_000L
        rule.onRoot().performTouchInput { swipeLeft() } // page 2
        rule.waitForIdle()
        assertEquals("page 2 : part à sa première apparition", 1_000L, session.tracker.startOf(HomeCascade.pageSlot(1)))
        session.now = 5_000L
        rule.onRoot().performTouchInput { swipeRight() } // page 1
        rule.waitForIdle()
        rule.onRoot().performTouchInput { swipeLeft() } // page 2 de nouveau
        rule.waitForIdle()
        assertEquals("page 2 → 1 → 2 : pas de rejeu", 1_000L, session.tracker.startOf(HomeCascade.pageSlot(1)))
        assertNotNull(session.tracker.startOf(HomeCascade.pageSlot(1)))
        assertNull("page 3 jamais vue", session.tracker.startOf(HomeCascade.pageSlot(2)))
    }
}
