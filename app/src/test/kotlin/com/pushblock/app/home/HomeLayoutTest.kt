package com.pushblock.app.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Modèle de pages de l'Accueil : types de page, emplacements vides, validité après chaque modification, stockage. */
class HomeLayoutTest {
    private val d = HomeLayout.DEFAULT

    @Test fun defaultIsTheTwoOriginalRingPages() {
        assertEquals(2, d.pages.size)
        assertEquals(PageType.RING_TILES, d.pages[0].type)
        assertEquals(HomeRing.DAILY, d.pages[0].ring)
        assertEquals(listOf(HomeTileId.SCREEN_TODAY, HomeTileId.BLOCKED_APP, HomeTileId.JOKERS), d.pages[0].tiles)
        assertEquals(HomeRing.WEEKLY, d.pages[1].ring)
        assertEquals(listOf(HomeTileId.WEEK_PUSHUPS, HomeTileId.AVERAGE_SCREEN, HomeTileId.CHALLENGES_TODAY), d.pages[1].tiles)
        assertEquals(listOf(HomeTileId.STREAK, HomeTileId.BEST_STREAK), d.available)
    }

    @Test fun slotCountsFollowThePageType() {
        assertEquals(3, HomePage.empty(PageType.RING_TILES).tiles.size)
        assertEquals(6, HomePage.empty(PageType.GRID).tiles.size)
        assertNull(HomePage.empty(PageType.GRID).ring)
    }

    @Test fun roundTripWithGridEmptySlotsAndRemovedRing() {
        val l = d.clearTile(0, 1).setRing(1, null).addPage(PageType.GRID).addTile(2, HomeTileId.BLOCKED_APP)
        assertEquals(l, HomeLayout.decode(l.encode()))
        assertEquals("RING_TILES:DAILY:SCREEN_TODAY,_,JOKERS;RING_TILES:_:WEEK_PUSHUPS,AVERAGE_SCREEN,CHALLENGES_TODAY;GRID:_:BLOCKED_APP,_,_,_,_,_", l.encode())
    }

    @Test fun blankOrGarbageGivesDefault() {
        assertEquals(d, HomeLayout.decode(null))
        assertEquals(d, HomeLayout.decode(""))
        assertEquals(d, HomeLayout.decode("n'importe quoi"))
        assertEquals(d, HomeLayout.decode("DAILY:SCREEN_TODAY")) // ancien format
    }

    @Test fun unknownTypeDroppedUnknownTileOrRingBecomeEmpty() {
        val l = HomeLayout.decode("RING_TILES:MOON:SCREEN_TODAY,OLD,JOKERS;CUBE:_:WEEK_PUSHUPS;GRID:_:WEEK_PUSHUPS")
        assertEquals(2, l.pages.size)
        assertNull(l.pages[0].ring)
        assertEquals(listOf(HomeTileId.SCREEN_TODAY, null, HomeTileId.JOKERS), l.pages[0].tiles)
        assertEquals(PageType.GRID, l.pages[1].type)
        assertEquals(HomeTileId.WEEK_PUSHUPS, l.pages[1].tiles[0])
        assertEquals(6, l.pages[1].tiles.size)
    }

    @Test fun decodeFixesSlotCountDuplicatesAndGridRing() {
        val l = HomeLayout.decode("RING_TILES:DAILY:WEEK_PUSHUPS,WEEK_PUSHUPS,JOKERS,SCREEN_TODAY;GRID:WEEKLY:JOKERS,AVERAGE_SCREEN")
        assertEquals(listOf(HomeTileId.WEEK_PUSHUPS, null, HomeTileId.JOKERS), l.pages[0].tiles)
        assertEquals(listOf(null, HomeTileId.AVERAGE_SCREEN, null, null, null, null), l.pages[1].tiles)
        assertNull(l.pages[1].ring)
    }

    // --- Migration : la tuile « Niveau » est retirée (badge de la rangée du haut) ---

    @Test fun retiredLevelTileIsRemovedAndTheFollowingOnesMoveUp() {
        val l = HomeLayout.decode("RING_TILES:DAILY:SCREEN_TODAY,BLOCKED_APP,JOKERS;RING_TILES:WEEKLY:LEVEL,AVERAGE_SCREEN,CHALLENGES_TODAY")
        assertEquals(listOf(HomeTileId.SCREEN_TODAY, HomeTileId.BLOCKED_APP, HomeTileId.JOKERS), l.pages[0].tiles)
        assertEquals(listOf(HomeTileId.AVERAGE_SCREEN, HomeTileId.CHALLENGES_TODAY, null), l.pages[1].tiles) // aucun trou au milieu
        assertEquals(HomeRing.WEEKLY, l.pages[1].ring)
    }

    @Test fun retiredLevelTileInTheMiddleOfAGridClosesTheGap() {
        val l = HomeLayout.decode("GRID:_:JOKERS,LEVEL,AVERAGE_SCREEN,_,STREAK,_")
        assertEquals(listOf(HomeTileId.JOKERS, HomeTileId.AVERAGE_SCREEN, null, HomeTileId.STREAK, null, null), l.pages[0].tiles)
    }

    @Test fun retiredLevelTileAloneLeavesAnEmptyPageAndNeverComesBack() {
        val l = HomeLayout.decode("RING_TILES:_:LEVEL,_,_")
        assertTrue(l.pages[0].isBlank)
        assertEquals(l, HomeLayout.decode(l.encode()))
        assertFalse(l.encode().contains("LEVEL"))
    }

    @Test fun savedOriginalLayoutKeepsItsOtherTilesAfterMigration() {
        // L'ancienne disposition d'origine, telle qu'enregistrée avant la phase 3.
        val l = HomeLayout.decode("RING_TILES:DAILY:SCREEN_TODAY,BLOCKED_APP,JOKERS;RING_TILES:WEEKLY:LEVEL,AVERAGE_SCREEN,CHALLENGES_TODAY")
        assertEquals(HomeTileId.WEEK_PUSHUPS in l.used, false) // la nouvelle tuile n'est pas imposée aux dispositions déjà enregistrées
        assertTrue(HomeTileId.WEEK_PUSHUPS in l.available)
    }

    @Test fun decodeCapsAtFourPages() {
        val raw = List(8) { "GRID:_:_" }.joinToString(";")
        assertEquals(4, HomeLayout.decode(raw).pages.size)
    }

    @Test fun clearTileKeepsTheSlotEmpty() {
        val l = d.clearTile(0, 1)
        assertEquals(listOf(HomeTileId.SCREEN_TODAY, null, HomeTileId.JOKERS), l.pages[0].tiles)
        assertTrue(HomeTileId.BLOCKED_APP in l.available)
    }

    @Test fun removedRingLeavesAnEmptyRingSlot() {
        val l = d.setRing(0, null)
        assertNull(l.pages[0].ring)
        assertEquals(d.pages[0].tiles, l.pages[0].tiles)
        assertEquals(HomeRing.DAILY, l.setRing(0, HomeRing.DAILY).pages[0].ring)
    }

    @Test fun gridPageHasNoRing() {
        val l = d.addPage(PageType.GRID)
        assertNull(l.pages[2].ring)
        assertEquals(l, l.setRing(2, HomeRing.WEEKLY))
    }

    @Test fun setTileFillsTheChosenEmptySlotOnly() {
        val l = d.clearTile(0, 1)
        assertEquals(HomeTileId.BLOCKED_APP, l.setTile(0, 1, HomeTileId.BLOCKED_APP).pages[0].tiles[1])
        assertEquals(l, l.setTile(0, 1, HomeTileId.WEEK_PUSHUPS)) // déjà placée page 2
        assertEquals(l, l.setTile(0, 5, HomeTileId.BLOCKED_APP)) // emplacement inconnu
        assertEquals(l, l.setTile(9, 0, HomeTileId.BLOCKED_APP)) // page inconnue
    }

    @Test fun addTileUsesFirstEmptySlotAndNeedsRoom() {
        assertEquals(d, d.addTile(0, HomeTileId.WEEK_PUSHUPS))
        val l = d.clearTile(0, 2)
        assertEquals(d, l.addTile(0, HomeTileId.JOKERS))
        val g = d.addPage(PageType.GRID).clearTile(0, 0)
        assertEquals(HomeTileId.SCREEN_TODAY, g.addTile(2, HomeTileId.SCREEN_TODAY).pages[2].tiles[0])
    }

    @Test fun swapTilesWorksWithAnEmptySlot() {
        val l = d.clearTile(0, 2).swapTiles(0, 0, 2)
        assertEquals(listOf(null, HomeTileId.BLOCKED_APP, HomeTileId.SCREEN_TODAY), l.pages[0].tiles)
        assertEquals(d, d.swapTiles(0, 0, 3))
    }

    @Test fun pageCountStaysBetweenOneAndFour() {
        var l = d
        repeat(10) { l = l.addPage(PageType.GRID) }
        assertEquals(HomeLayout.MAX_PAGES, l.pages.size)
        assertFalse(l.canAddPage)
        repeat(10) { l = l.removePage(0) }
        assertEquals(HomeLayout.MIN_PAGES, l.pages.size)
        assertFalse(l.canRemovePage)
    }

    @Test fun movePageReorders() {
        val l = d.movePage(0, 1)
        assertEquals(HomeRing.WEEKLY, l.pages[0].ring)
        assertEquals(HomeRing.DAILY, l.pages[1].ring)
    }

    @Test fun normalizedRemovesDuplicatesAcrossPages() {
        val l = HomeLayout(listOf(HomePage.ringPage(HomeRing.DAILY, HomeTileId.WEEK_PUSHUPS), HomePage.grid(HomeTileId.WEEK_PUSHUPS, HomeTileId.JOKERS))).normalized()
        assertEquals(HomeTileId.WEEK_PUSHUPS, l.pages[0].tiles[0])
        assertNull(l.pages[1].tiles[0])
        assertEquals(HomeTileId.JOKERS, l.pages[1].tiles[1])
    }

    @Test fun aRingIsPlacedOnlyOnce() {
        assertEquals(d, d.setRing(1, HomeRing.DAILY)) // déjà sur la page 1
        assertTrue(d.availableRings.isEmpty())
        val l = d.setRing(0, null)
        assertEquals(listOf(HomeRing.DAILY), l.availableRings)
        assertEquals(HomeRing.DAILY, l.setRing(1, HomeRing.DAILY).pages[1].ring)
    }

    @Test fun decodeDropsDuplicateRings() {
        val l = HomeLayout.decode("RING_TILES:DAILY:_,_,_;RING_TILES:DAILY:_,_,_")
        assertEquals(HomeRing.DAILY, l.pages[0].ring)
        assertNull(l.pages[1].ring)
    }

    @Test fun addRingNeedsAFreeRingSlotAndAFreeRing() {
        val l = d.setRing(0, null)
        assertEquals(HomeRing.DAILY, l.addRing(0, HomeRing.DAILY).pages[0].ring)
        assertEquals(l, l.addRing(0, HomeRing.WEEKLY)) // WEEKLY est sur la page 2
        assertEquals(d, d.addRing(0, HomeRing.DAILY)) // la page a déjà son anneau
        val g = l.addPage(PageType.GRID)
        assertEquals(g, g.addRing(2, HomeRing.DAILY)) // une grille n'a pas d'anneau
    }

    @Test fun newPagesAreBlankAndOnlyBlankPagesCanBeRecognised() {
        val l = d.addPage(PageType.RING_TILES)
        assertTrue(l.pages[2].isBlank)
        assertFalse(l.pages[0].isBlank)
        assertNull(l.pages[2].ring)
    }
}
