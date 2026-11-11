package com.pushblock.app.mouvement

import com.pushblock.app.home.AppRow
import com.pushblock.app.home.HomeLogic
import com.pushblock.app.home.HomeTileId
import com.pushblock.app.home.HomeTiles
import com.pushblock.app.home.HomeTilesInput
import com.pushblock.app.home.TileValue
import com.pushblock.app.ui.theme.PbMotion
import com.pushblock.app.xp.FrNumber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Phase 3 : règles PURES de la cascade, de la révélation des cartes, de l'apparition et des valeurs qui défilent (docs/PLAN_mouvement.md §19). */
class HomeCascadeTest {
    // ——— Retards ———

    @Test fun cardDelaysAreSixtyMsPerCardCappedAtThreeHundredSixty() {
        assertEquals(listOf(0, 60, 120, 180, 240, 300, 360, 360, 360), (0..8).map { HomeCascade.cardDelay(it) })
    }

    @Test fun indicesTightenWhenTimeLeftIsAbsent() {
        val with = HomeCascade.indices(true, 3)
        assertEquals(listOf(0, 1, 2), listOf(with.topRow, with.modules, with.timeLeft))
        assertEquals(listOf(3, 4, 5), with.goals)
        val without = HomeCascade.indices(false, 3)
        assertNull(without.timeLeft)
        assertEquals(listOf(2, 3, 4), without.goals)
    }

    @Test fun staggerInsideACardIsThirtyMsCappedAtThreeHundred() {
        assertEquals(listOf(0, 30, 60, 90), (0..3).map { HomeCascade.staggerOffset(it) })
        assertEquals(300, HomeCascade.staggerOffset(40))
    }

    // ——— Visibilité ≥ 50 % ———

    @Test fun cardNeedsHalfOfItselfInsideTheScrollArea() {
        // zone 0..1000, carte de 400 px
        assertTrue(HomeCascade.enoughVisible(0f, 400f, 0f, 1000f))
        assertTrue(HomeCascade.enoughVisible(800f, 1200f, 0f, 1000f)) // 200 / 400 = 50 %
        assertFalse(HomeCascade.enoughVisible(810f, 1210f, 0f, 1000f)) // 190 / 400
        assertTrue(HomeCascade.enoughVisible(-200f, 200f, 0f, 1000f)) // sortie par le haut : 200 / 400
        assertFalse(HomeCascade.enoughVisible(1000f, 1400f, 0f, 1000f))
    }

    @Test fun aCardTallerThanTheAreaNeedsHalfOfTheArea() {
        assertTrue(HomeCascade.enoughVisible(0f, 3000f, 0f, 1000f))
        assertFalse(HomeCascade.enoughVisible(700f, 3700f, 0f, 1000f)) // 300 / 500
    }

    // ——— Suiveur de révélation ———

    @Test fun visibleCardsStartAtTheirCascadeDelay() {
        val t = RevealTracker()
        t.reportCard(slot = 2, index = 2, visible = true, nowMs = 5)
        assertEquals(120L, t.startOf(2))
    }

    @Test fun offscreenCardStartsWhenFirstVisibleWithoutCascadeDelay() {
        val t = RevealTracker()
        t.reportCard(5, 5, visible = false, nowMs = 0)
        assertNull(t.startOf(5))
        t.reportCard(5, 5, visible = false, nowMs = 400)
        assertNull(t.startOf(5))
        t.reportCard(5, 5, visible = true, nowMs = 2500)
        assertEquals(2500L, t.startOf(5)) // pas 300 ms de retard en plus
    }

    @Test fun aStartedCardNeverReplaysWhenScrolledAgain() {
        val t = RevealTracker()
        t.reportCard(5, 5, false, 0)
        t.reportCard(5, 5, true, 2500)
        t.reportCard(5, 5, false, 3000)
        t.reportCard(5, 5, true, 9000)
        assertEquals(2500L, t.startOf(5))
    }

    @Test fun carouselPageStartsTheFirstTimeItIsShownAndNeverAgain() {
        val t = RevealTracker()
        t.reportPage(0, 100)
        assertNull(t.startOf(HomeCascade.pageSlot(0))) // la première page appartient à la carte du module
        assertNull(t.startOf(HomeCascade.pageSlot(1)))
        t.reportPage(1, 3000)
        assertEquals(3000L, t.startOf(HomeCascade.pageSlot(1)))
        t.reportPage(1, 8000) // retour sur la page : pas rejouée
        assertEquals(3000L, t.startOf(HomeCascade.pageSlot(1)))
    }

    @Test fun aNewAppearanceStartsFromScratch() {
        val first = RevealTracker().also { it.reportCard(1, 1, true, 0) }
        val second = RevealTracker()
        assertEquals(60L, first.startOf(1))
        assertNull(second.startOf(1))
    }

    @Test fun clockStopsAfterEverythingThatStartedIsDone() {
        val t = RevealTracker()
        assertEquals(0L, t.endMs())
        t.reportCard(3, 3, true, 0)
        assertEquals(180L + HomeCascade.SpanMs, t.endMs())
    }

    // ——— Chronologie d'un élément ———

    @Test fun elementIsAtItsStartStateUntilItsCardStarts() {
        assertEquals(0f, HomeCascade.progress(1000, null, 0, 800, PbMotion.Decelerate), 0f)
        assertEquals(0f, HomeCascade.progress(-1, 0, 0, 800, PbMotion.Decelerate), 0f) // apparition retenue : t = −1
        assertEquals(0f, HomeCascade.progress(60, 60, 0, 800, PbMotion.Decelerate), 0f)
        assertEquals(1f, HomeCascade.progress(60 + 800, 60, 0, 800, PbMotion.Decelerate), 0f)
        assertEquals(1f, HomeCascade.progress(5000, 60, 30, 800, PbMotion.Decelerate), 0f)
    }

    @Test fun elementsOfACardFollowEachOtherByStagger() {
        val ring = HomeCascade.progress(200, 60, HomeCascade.staggerOffset(0), PbMotion.GaugeFill, PbMotion.Linear)
        val tile3 = HomeCascade.progress(200, 60, HomeCascade.staggerOffset(3), PbMotion.GaugeFill, PbMotion.Linear)
        assertTrue(ring > tile3)
        assertEquals((200 - 60) / 800f, ring, 1e-6f)
        assertEquals((200 - 60 - 90) / 800f, tile3, 1e-6f)
    }

    // ——— Apparition : retenue LEVEL UP et déclencheurs ———

    @Test fun levelUpHoldOnlyDelaysTheStartOfAnEntryOnTheHomeScreen() {
        assertFalse(AppearanceGate.started(alreadyStarted = false, hold = true)) // retenue au début
        assertTrue(AppearanceGate.started(alreadyStarted = false, hold = false)) // le voile se ferme : ça part
        assertTrue(AppearanceGate.started(alreadyStarted = true, hold = true)) // une montée devient en attente plus tard : ça continue
        assertTrue(AppearanceGate.started(alreadyStarted = true, hold = false))
    }

    // ——— Valeurs qui défilent ———

    @Test fun smallBarChangesAreFollowedDirectlyAndBigOnesAreAnimated() {
        assertTrue(GaugeFollow.direct(0.50f, 0.519f))
        assertFalse(GaugeFollow.direct(0.50f, 0.525f))
        assertTrue(GaugeFollow.direct(0.40f, 0.381f))
    }

    @Test fun durationsAreWholeMinutesInTheSingleFormatAtEveryFrame() {
        val v = TileValue.Duration(118)
        val labels = (0..10).map { v.text((it / 10f * v.number).let { x -> Math.round(x).toInt() }) }
        assertEquals("0 min", labels.first())
        assertEquals("1 h 58 min", labels.last())
        // chaque image est une durée entière du format unique
        for (m in 0..118) assertEquals(HomeLogic.durationLabel(m * 60_000L), v.text(m))
        assertEquals("59 min", v.text(59))
        assertEquals("1 h", v.text(60))
        assertEquals("1 h 01 min", v.text(61))
    }

    @Test fun onlyTheNumeratorScrollsAndFrNumberIsAppliedAtEveryFrame() {
        val v = TileValue.CountOf(1234, 2000)
        assertEquals("0 / 2 000", v.text(0))
        assertEquals("1 234 / 2 000", v.text(1234))
        assertEquals("999 / 2 000", v.text(999))
        assertEquals("1 000 / 2 000", v.text(1000))
        for (n in 0..1234 step 7) assertEquals(FrNumber.format(n) + " / " + FrNumber.format(2000), v.text(n))
    }

    @Test fun jokersAgreeAtEveryFrame() {
        val v = TileValue.Jokers(2)
        assertEquals("0 restant", v.text(0))
        assertEquals("1 restant", v.text(1))
        assertEquals("2 restants", v.text(2))
    }

    @Test fun finalTextOfEveryTileIsTheTextDisplayedWithoutAnimation() {
        val min = 60_000L
        val input = HomeTilesInput(118 * min, 180 * min, 22 * 60, listOf(AppRow("a", "Insta", 2 * min, 60 * min, false)), 3, 2, 3, 0, 93 * min, weekPushUps = 1234, weekGoal = 2000, streak = 12, bestStreak = 15)
        for (id in HomeTileId.entries) {
            val tile = HomeTiles.of(id, input)
            val shown = tile.shown ?: continue
            assertEquals("tuile $id", tile.value, shown.text())
        }
        assertEquals("1 h 58 min", HomeTiles.screenToday(input).value)
        assertEquals("58 min", HomeTiles.blockedApp(input).value) // temps restant : format unique, comme le reste
        assertEquals("1 h 33 min", HomeTiles.averageScreen(input).value)
        assertEquals("1 234 / 2 000", HomeTiles.weekPushUps(input).value)
        assertEquals("2 restants", HomeTiles.jokers(input).value)
    }

    @Test fun overshootKeepsTheBarCappedAndTheNumberGoesToTheRealValue() {
        // 130 pompes sur un objectif de 100 : barre plafonnée à 100 %, chiffre jusqu'à 130 (un seul avancement p)
        val ring = com.pushblock.app.home.RingUiState(130, 100, "x")
        assertEquals(1f, ring.fraction, 0f)
        val p = 0.5f
        assertEquals(0.5f, p * ring.fraction, 1e-6f)
        assertEquals(65, Math.round(p * ring.value))
        assertEquals(130, Math.round(1f * ring.value))
    }

    @Test fun zeroIsPlacedAtOnce() {
        val ring = com.pushblock.app.home.RingUiState(0, 50, "x")
        for (p in listOf(0f, 0.3f, 1f)) {
            assertEquals(0f, p * ring.fraction, 0f)
            assertEquals(0, Math.round(p * ring.value))
        }
    }
}
