package com.pushblock.app.mouvement

import com.pushblock.app.ui.theme.PbMotion

/**
 * Durée des tours d'un gain qui franchit plusieurs niveaux (écran de fin du défi libre, docs/PLAN_mouvement.md §16.3). Pur, testé.
 *
 * Pour [levels] niveaux franchis, la barre fait [levels] « tours » avant le dernier : finir l'ancien niveau (puis la pause [PbMotion.XpWrap]), puis un
 * niveau intermédiaire plein par bascule suivante ([PbMotion.XpLevelTurn] puis la pause [PbMotion.XpTurnPause]) ; le DERNIER tour (jusqu'à la nouvelle
 * valeur) garde toujours sa durée normale. Chaque tour dure min(durée normale, [PbMotion.XpTurnsBudget] / nombre de tours) : la durée totale ne diminue
 * jamais quand le nombre de niveaux augmente ; elle croît puis se plafonne à budget + dernier tour (+ [PbMotion.ResultStart] depuis l'affichage).
 * Ne concerne pas l'écran « LEVEL UP ! » (sa propre chronologie, inchangée).
 */
object XpTurns {
    /** Durées normales (ms) des [levels] tours qui précèdent le dernier : [firstFillMs] = remplissage de la fin de l'ancien niveau. */
    fun normalTours(levels: Int, firstFillMs: Int): List<Int> {
        require(levels >= 1) { "au moins un niveau franchi" }
        return List(levels) { i -> if (i == 0) firstFillMs + PbMotion.XpWrap else PbMotion.XpLevelTurn + PbMotion.XpTurnPause }
    }

    /**
     * Durées appliquées : min(normale, budget / nombre de tours) pour chaque tour. La division entière perdrait jusqu'à n − 1 ms de budget (la durée
     * totale baisserait de quelques ms en passant de 6 à 7 niveaux) : le reste est réparti, 1 ms de plus pour les premiers tours, donc la somme des
     * tours tous plafonnés vaut exactement le budget.
     */
    fun tourDurations(normal: List<Int>, budget: Int = PbMotion.XpTurnsBudget): List<Int> {
        if (normal.isEmpty()) return emptyList()
        val n = normal.size
        return normal.mapIndexed { i, d -> minOf(d, budget / n + if (i < budget % n) 1 else 0) }
    }

    /** Durée de la barre seule (depuis son départ) : tous les tours puis le dernier ([lastFillMs], jamais raccourci). */
    fun barMs(levels: Int, firstFillMs: Int, lastFillMs: Int): Int = tourDurations(normalTours(levels, firstFillMs)).sum() + lastFillMs

    /** Durée depuis l'affichage de l'écran : délai de départ [PbMotion.ResultStart] puis la barre. */
    fun totalMs(levels: Int, firstFillMs: Int, lastFillMs: Int): Int = PbMotion.ResultStart + barMs(levels, firstFillMs, lastFillMs)
}
