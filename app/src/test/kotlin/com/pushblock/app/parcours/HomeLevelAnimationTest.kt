package com.pushblock.app.parcours

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import com.pushblock.app.mouvement.XpFillFrame
import com.pushblock.app.mouvement.XpPos
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.rememberXpFill
import com.pushblock.app.xp.XpShownRepository
import com.pushblock.app.xp.XpSurface
import com.pushblock.app.xp.journeyDataStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Remplissage d'XP d'une surface (docs/PLAN_mouvement.md §3.3) : départ = dernière valeur VUE, persistée ; coupé par « Supprimer les animations » ;
 * même niveau → de la valeur vue à la nouvelle ; niveau plus haut → barre pleine puis de 0 ; rien d'enregistré ou valeur au-dessus → posée.
 * L'horloge des images est figée (`mainClock`).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HomeLevelAnimationTest {
    @get:Rule val rule = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    // Le DataStore « journey » est un singleton de processus : on le vide avant et après (voir PROJECT_STATE.md).
    @Before fun clean() = runBlocking { context.journeyDataStore.edit { it.clear() }; XpShownRepository.resetForTest(); XpShownRepository.ensureLoaded(context) }
    @After fun cleanAfter() = runBlocking { XpShownRepository.flush(); context.journeyDataStore.edit { it.clear() }; XpShownRepository.resetForTest() }

    private fun seen(level: Int, into: Int) = runBlocking { XpShownRepository.acknowledge(context, XpSurface.HOME, XpPos(level, into)) }

    /** Images vues pendant que l'horloge avance par pas de 50 ms jusqu'à [ms]. */
    private fun frames(motion: Boolean, target: XpPos, ms: Int): List<XpFillFrame> {
        val out = mutableListOf<XpFillFrame>()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides motion) {
                out += rememberXpFill(XpSurface.HOME, com.pushblock.app.parcours.xpAt(target.level, target.into))
            }
        }
        repeat(ms / 50) { rule.mainClock.advanceTimeBy(50) }
        rule.waitForIdle()
        return out
    }

    @Test fun startsFromTheLastSeenValueAtTheSameLevel() {
        seen(10, 50)
        val f = frames(true, XpPos(10, 175), 100)
        assertEquals(50, f.first().into)
        assertEquals(XpPos(10, 50).fraction, f.first().fraction, 0.0001f)
    }

    @Test fun reachesTheTargetAndPersistsItOnceFinished() {
        seen(10, 50)
        val f = frames(true, XpPos(10, 175), 1200)
        assertEquals(175, f.last().into)
        runBlocking { XpShownRepository.flush() }
        assertEquals(XpPos(10, 175), XpShownRepository.entry(XpSurface.HOME))
        assertTrue("jamais en arrière : ${f.map { it.into }}", f.map { it.into } == f.map { it.into }.sorted())
    }

    @Test fun aHigherLevelFillsToTheEndThenRestartsFromZero() {
        seen(9, 200)
        val f = frames(true, XpPos(10, 20), 3000)
        assertEquals(9, f.first().level)
        assertTrue("passe par une barre pleine au niveau 9", f.any { it.level == 9 && it.fraction == 1f })
        assertEquals(10, f.last().level)
        assertEquals(20, f.last().into)
    }

    @Test fun withoutMotionTheFinalValueIsSetFromTheFirstFrameAndRemembered() {
        seen(10, 50)
        val f = frames(false, XpPos(10, 175), 500)
        assertEquals(setOf(175), f.map { it.into }.toSet())
        runBlocking { XpShownRepository.flush() }
        assertEquals(XpPos(10, 175), XpShownRepository.entry(XpSurface.HOME))
    }

    @Test fun nothingRememberedMeansNoAnimation() {
        val f = frames(true, XpPos(3, 40), 500)
        assertEquals(setOf(40), f.map { it.into }.toSet())
    }

    @Test fun aRememberedValueAboveTheCurrentOneIsPosedWithoutAnimation() {
        seen(12, 100) // XP remise à zéro depuis
        val f = frames(true, XpPos(1, 0), 500)
        assertEquals(setOf(0), f.map { it.into }.toSet())
        assertEquals(setOf(1), f.map { it.level }.toSet())
    }

    @Test fun underALevelUpScreenTheBarStaysFrozenThenRestartsFromZeroInTheNewRank() {
        seen(9, 200)
        val hold = androidx.compose.runtime.mutableStateOf(true)
        val out = mutableListOf<XpFillFrame>()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides true) {
                out += rememberXpFill(XpSurface.HOME, com.pushblock.app.parcours.xpAt(10, 20), hold = hold.value)
            }
        }
        repeat(40) { rule.mainClock.advanceTimeBy(50) } // 2 s sous le voile
        assertEquals("figée pendant l'écran : un seul niveau, une seule valeur", setOf(9 to 200), out.map { it.level to it.into }.toSet())
        assertEquals(com.pushblock.app.xp.Rank.CIVIL, out.last().rank)
        runBlocking { XpShownRepository.flush() }
        assertEquals("rien n'est mémorisé sous le voile", XpPos(9, 200), XpShownRepository.entry(XpSurface.HOME))
        out.clear()
        rule.mainClock.autoAdvance = true // la fermeture : l'horloge tourne seule jusqu'à la fin de l'animation
        rule.runOnUiThread { hold.value = false }
        rule.waitForIdle()
        assertTrue("images reçues après la fermeture : ${out.size}", out.isNotEmpty())
        // La recomposition due à la fermeture montre d'abord l'image figée (1 image, avant que l'effet ne parte) ; ensuite, plus jamais le niveau 9.
        val afterFirstNewFrame = out.dropWhile { it.level == 9 }
        assertTrue("la barre est passée au niveau 10 : ${out.map { it.level to it.into }}", afterFirstNewFrame.isNotEmpty())
        assertTrue("au plus une image figée avant la bascule", out.size - afterFirstNewFrame.size <= 1)
        assertEquals("repart de 0 dans le nouveau niveau", 0, afterFirstNewFrame.first().into)
        assertEquals(com.pushblock.app.xp.Rank.ATHLETE, afterFirstNewFrame.first().rank)
        assertTrue("jamais de retour au niveau 9", afterFirstNewFrame.all { it.level == 10 })
        assertEquals(20, out.last().into)
        runBlocking { XpShownRepository.flush() }
        assertEquals("mémoire écrite seulement après l'animation", XpPos(10, 20), XpShownRepository.entry(XpSurface.HOME))
    }

    @Test fun resettingTheXpPutsEverySurfaceBackToLevel1At0_andItSurvivesARestart() {
        seen(10, 50)
        runBlocking { XpShownRepository.acknowledge(context, XpSurface.PARCOURS, XpPos(12, 7)) }
        runBlocking { XpShownRepository.reset(context, XpPos(1, 0)) }
        XpSurface.entries.forEach { assertEquals(it.name, XpPos(1, 0), XpShownRepository.entry(it)) }
        XpShownRepository.resetForTest() // nouveau démarrage du processus : relu depuis le DataStore
        runBlocking { XpShownRepository.ensureLoaded(context) }
        XpSurface.entries.forEach { assertEquals(it.name, XpPos(1, 0), XpShownRepository.entry(it)) }
        // XP à 0 au retour sur l'écran : rien à animer.
        val f = frames(true, XpPos(1, 0), 500)
        assertEquals(setOf(0), f.map { it.into }.toSet())
    }

    @Test fun eachSurfaceHasItsOwnMemory() {
        seen(10, 50)
        assertEquals(null, XpShownRepository.entry(XpSurface.PARCOURS))
    }
}
