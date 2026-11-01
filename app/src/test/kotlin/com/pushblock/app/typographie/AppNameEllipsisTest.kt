package com.pushblock.app.typographie

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.pushblock.app.home.AppRow
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.screen.TimeLeftCard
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

/**
 * Nom d'appli de la carte « Temps restant » à ×2,0 : affiché avec des points de suspension (c'est voulu), mais le texte lu par TalkBack
 * (propriété sémantique `Text`, jamais raccourcie par l'affichage) reste le nom complet, et aucun `contentDescription` ne le remplace par une version tronquée.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class AppNameEllipsisTest {
    @get:Rule val rule = createComposeRule()

    private fun show(scale: Float) {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), LocalMotionEnabled provides false) {
                PushBlockTheme {
                    // Même largeur utile que sur un téléphone étroit : le nom doit se partager la ligne avec « 120 min / 120 min ».
                    Box(Modifier.width(320.dp)) {
                        TimeLeftCard(listOf(AppRow("com.instagram.lite", "Instagram Lite", usedMs = 0L, thresholdMs = 120 * 60_000L, blocked = false)))
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun nameNode() = rule.onNode(hasText("Instagram Lite"), useUnmergedTree = true).fetchSemanticsNode()

    private fun layout(): TextLayoutResult {
        val out = mutableListOf<TextLayoutResult>()
        nameNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(out)
        return out.first()
    }

    @Test fun atX2_0TheNameIsEllipsizedButTalkBackReadsTheWholeName() {
        show(2.0f)
        val node = nameNode()
        assertTrue("à ×2,0 le nom doit être affiché avec des points de suspension", layout().isLineEllipsized(0))
        // Ce que TalkBack lit : la propriété sémantique Text (texte complet), sans contentDescription qui le raccourcirait.
        assertEquals("Instagram Lite", node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text })
        assertEquals("Instagram Lite", layout().layoutInput.text.text)
        assertEquals(null, node.config.getOrNull(SemanticsProperties.ContentDescription))
        // Le parent fusionné (ce que TalkBack annonce) contient aussi le nom complet.
        val merged = rule.onNode(SemanticsMatcher("texte fusionné contenant le nom") { n ->
            n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Instagram Lite" } == true
        }, useUnmergedTree = false).fetchSemanticsNode()
        assertTrue(merged.config.getOrNull(SemanticsProperties.Text)!!.any { it.text == "Instagram Lite" })
    }

    @Test fun atX1_0TheNameIsNotEllipsized() {
        show(1.0f)
        assertFalse("à ×1,0 le nom tient en entier", layout().isLineEllipsized(0))
    }
}
