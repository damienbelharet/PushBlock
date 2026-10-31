package com.pushblock.app.parcours

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.ProcessShownHomeXp
import com.pushblock.app.ui.components.ProcessShownXp
import com.pushblock.app.ui.components.ShownXpMemory
import com.pushblock.app.ui.components.rememberShownFraction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Animation de la barre d'XP du badge de l'Accueil : elle part de la dernière valeur affichée (mémoire de processus) et est COUPÉE quand
 * « Supprimer les animations » est actif (LocalMotionEnabled = false) : la valeur cible est posée dès la première composition.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HomeLevelAnimationTest {
    @get:Rule val rule = createComposeRule()

    /** Valeur renvoyée par [rememberShownFraction] à la toute première composition (avant toute image d'animation). */
    private fun firstValue(motion: Boolean, memory: ShownXpMemory, target: Float, level: Int): Float {
        var first: Float? = null
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides motion) {
                val v = rememberShownFraction(target, level, memory)
                if (first == null) first = v
            }
        }
        return first!!
    }

    @Test fun withoutMotionTheTargetIsSetImmediatelyEvenIfAnOlderValueIsRemembered() {
        val memory = ShownXpMemory().apply { this.level = 10; fraction = 0.2f }
        assertEquals(0.7f, firstValue(motion = false, memory, target = 0.7f, level = 10), 0f)
    }

    @Test fun withoutMotionNoIntermediateValueIsEverShown() {
        val memory = ShownXpMemory().apply { this.level = 10; fraction = 0.2f }
        val seen = mutableListOf<Float>()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides false) { seen += rememberShownFraction(0.7f, 10, memory) }
        }
        repeat(20) { rule.mainClock.advanceTimeBy(100) }
        rule.waitForIdle()
        assertEquals("aucune valeur autre que la cible : $seen", setOf(0.7f), seen.toSet())
    }

    @Test fun withMotionTheBarStartsFromTheLastShownValueSameLevel() {
        val memory = ShownXpMemory().apply { this.level = 10; fraction = 0.2f }
        assertEquals(0.2f, firstValue(motion = true, memory, target = 0.7f, level = 10), 0f)
    }

    @Test fun withMotionTheBarStartsFromZeroAfterALevelChange() {
        val memory = ShownXpMemory().apply { this.level = 9; fraction = 0.9f }
        assertEquals(0f, firstValue(motion = true, memory, target = 0.1f, level = 10), 0f)
    }

    @Test fun theHomeBarHasItsOwnMemoryDistinctFromTheParcoursHeader() {
        assertNotSame(ProcessShownXp, ProcessShownHomeXp)
    }
}
