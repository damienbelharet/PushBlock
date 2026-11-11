package com.pushblock.app.mouvement

import com.pushblock.app.ui.theme.PbMotion

/**
 * Mouvement de Progrès (docs/PLAN_mouvement.md §23) : règles et cadres PURS (aucune horloge, `t` est toujours donné), testés à horloge figée.
 */

/**
 * Décalage entre les barres d'un graphique de [n] barres : pas = min([PbMotion.Stagger], [PbMotion.StaggerMax] / (n − 1)). Le retard total ne dépasse JAMAIS le
 * plafond et l'écart entre deux barres reste régulier (pas de bloc de barres qui partent ensemble). 7 barres : 30 ms, la 7e part à 180 ms ; 30 barres : ≈ 10 ms.
 */
object BarStagger {
    /** Retard de la barre [i] sur [n] (ms entières : `i × plafond / (n − 1)` quand le pas de 30 ms dépasserait le plafond). */
    fun delay(i: Int, n: Int): Int {
        if (n <= 1 || i <= 0) return 0
        val k = i.coerceAtMost(n - 1)
        return minOf(k * PbMotion.Stagger, k * PbMotion.StaggerMax / (n - 1))
    }

    /** Fin de la dernière barre d'un graphique de [n] barres, [durationMs] après son départ. */
    fun endMs(n: Int, durationMs: Int = PbMotion.BarRise): Int = delay(n - 1, n) + durationMs
}

/** Cadre d'un graphique à barres (mini-graphique du hub, graphique du détail) à l'instant [t] : tout est fonction de `t`. */
object BarsFrame {
    /**
     * Hauteur affichée de la barre [i] (fraction de la zone, 0..1) : de 0 à sa hauteur [targets] `[i]` en [PbMotion.BarRise] ms (courbe `Decelerate`), après le
     * départ [start] du graphique et le retard de la barre ([BarStagger]).
     */
    fun rise(t: Long, start: Long, i: Int, targets: List<Float>): Float =
        PbMotion.lerp(0f, targets[i], PbMotion.progress(t, start + BarStagger.delay(i, targets.size), PbMotion.BarRise, PbMotion.Decelerate))

    /** Échelle du sceau (ou de la coche) de la barre [i] : 0 jusqu'à la fin de la montée de sa barre, puis `Pop` ([PbMotion.PopBadge] ms, avec dépassement). */
    fun seal(t: Long, start: Long, i: Int, n: Int): Float =
        PbMotion.Pop.transform(PbMotion.progress(t, start + BarStagger.delay(i, n) + PbMotion.BarRise, PbMotion.PopBadge))
}
