package com.pushblock.app.mouvement

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.settings.AppSettings
import com.pushblock.app.settings.SettingsRepository
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.screen.FreeChallengeResultScreen
import com.pushblock.app.ui.screen.SettingsScreen
import com.pushblock.app.ui.screen.SettingsViewModel
import com.pushblock.app.ui.theme.PushBlockTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Phase 5a : les trois cas que le panneau développeur ne produit pas, capturés à ×1,3 dans leur état final (sans animation).
 * Sorties dans `app/build/docs-ref/mouvement/phase5a` (jamais dans `docs/ref`).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class Phase5aCasLimitesTest {
    @get:Rule val rule = createComposeRule()

    private val out = "build/docs-ref/mouvement/phase5a"
    private val nb = ' '

    /** Le singleton des réglages est remis à zéro : les tests suivants repartent des valeurs par défaut. */
    @After fun leaveNoTrace() {
        SettingsRepository.install(ApplicationProvider.getApplicationContext<Context>(), AppSettings())
    }

    private fun texts(): List<String> =
        rule.onAllNodes(SemanticsMatcher("tous") { true }, useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text)?.map { t -> t.text } ?: emptyList() }

    private fun showResult(view: ResultView) {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.3f), LocalMotionEnabled provides false) {
                PushBlockTheme { FreeChallengeResultScreen(view, {}) }
            }
        }
        rule.waitForIdle()
    }

    /** Décision du 14/11/2026 : à 0 pompe aucun écran n'est affiché, `onDone` est appelé directement. */
    @Test fun ecranDeFin_0_pompe_aucun_ecran() {
        var done = 0
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.3f), LocalMotionEnabled provides false) {
                PushBlockTheme { FreeChallengeResultScreen(ResultView(ResultParams(XpPos(11, 20), XpPos(11, 20), 0, 0, false), "Instagram", null, null), { done++ }) }
            }
        }
        rule.waitForIdle()
        assertEquals("onDone appelé une fois", 1, done)
        rule.onAllNodesWithTag("result_root").assertCountEquals(0)
        rule.onAllNodesWithTag("result_summary").assertCountEquals(0)
        assertTrue("aucun texte affiché, vu ${texts()}", texts().isEmpty())
    }

    @Test fun ecranDeFin_1h28min() {
        showResult(ResultView(ResultParams(XpPos(11, 20), XpPos(11, 80), 88, 30, false), "Instagram", null, null))
        val t = texts()
        assertTrue("« +1 h 28 min sur Instagram » attendu, vu $t", t.any { it == "+1${nb}h${nb}28${nb}min sur Instagram" })
        rule.onRoot().captureRoboImage("$out/cas_fin_1h28min_x1_3.png")
    }

    @Test fun reglages_en_attente_pour_demain_x1_0() = reglagesEnAttente(1.0f, "x1_0")
    @Test fun reglages_en_attente_pour_demain_x1_3() = reglagesEnAttente(1.3f, "x1_3")
    @Test fun reglages_en_attente_pour_demain_x1_5() = reglagesEnAttente(1.5f, "x1_5")
    @Test fun reglages_en_attente_pour_demain_x2_0() = reglagesEnAttente(2.0f, "x2_0")

    private fun reglagesEnAttente(scale: Float, tag: String) {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val base = AppSettings()
        SettingsRepository.install(ctx, base)
        val ig = base.apps.keys.first()
        // Assouplissements : seuil de l'appli 15 → 30 min et pompes par défi 10 → 5 (attendent le prochain vrai minuit).
        SettingsRepository.request(ctx, base.copy(apps = base.apps + (ig to 30), pushUps = 5))
        val pending = SettingsRepository.state.value.pending()
        assertEquals("deux réglages en attente : $pending", 2, pending.size)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), LocalMotionEnabled provides false) {
                PushBlockTheme { SettingsScreen(SettingsViewModel(), {}) }
            }
        }
        rule.waitForIdle()
        val t = texts()
        assertTrue("section « En attente pour demain » absente : $t", t.contains("En attente pour demain"))
        assertTrue("ligne de durée absente : $t", t.any { it.endsWith("15${nb}min → 30${nb}min demain") || it.contains("→") && it.endsWith("demain") })
        // L'icône horloge a la taille du texte (13 sp) à chaque échelle de police : elle suit l'échelle.
        val icons = rule.onAllNodesWithTag("pending_icon", useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue("au moins 3 icônes d'attente (section + ligne de durée + pompes), vu ${icons.size}", icons.size >= 3)
        // Conversion sp → px exacte de Compose (non linéaire au-delà de ×1,0 sur Android récent), la même que celle du texte.
        val expectedPx = with(Density(ctx.resources.displayMetrics.density, scale)) { 13.sp.toPx() }
        icons.forEach { assertEquals("taille de l'icône à ×$scale", expectedPx, it.size.height.toFloat(), 1.5f) }
        rule.onRoot().captureRoboImage("$out/cas_reglages_en_attente_$tag.png")
    }
}
