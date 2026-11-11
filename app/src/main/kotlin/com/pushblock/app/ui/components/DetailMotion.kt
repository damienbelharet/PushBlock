package com.pushblock.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import com.pushblock.app.ui.theme.PbMotion

/**
 * Mouvement d'un écran détail de Progrès (docs/PLAN_mouvement.md §24) : deux horloges indépendantes, toutes deux à zéro à leur création.
 * - [open] : l'OUVERTURE de l'écran (arc, grand nombre) ; elle ne rejoue jamais ;
 * - [chart] : le GRAPHIQUE, relancé à chaque changement de période ([epoch] change : un nouvel exemplaire, donc départ à 0, sans file d'attente).
 */
class DetailMotion(val open: Reveal, val chart: Reveal, val epoch: Int) {
    companion object {
        /** Tout est posé à l'état final (aperçus, tests, retour sur un détail déjà ouvert, animations coupées). */
        val Settled = DetailMotion(Reveal.Settled, Reveal.Settled, 0)
    }
}

/** Durée après laquelle plus rien ne bouge dans un écran détail : décalage max des barres + montée + pop du sceau. */
const val DETAIL_SPAN_MS = PbMotion.StaggerMax + PbMotion.BarRise + PbMotion.PopBadge

/**
 * Apparition à UNE seule carte (le slot 0) dont l'horloge part de 0 à la première composition et s'arrête quand tout est posé. Un [key] différent
 * donne une nouvelle apparition (départ à 0). [play] faux ou « Supprimer les animations » : [Appearance.Settled] (état final, identique au pixel).
 */
@Composable
fun rememberDetailAppearance(key: Any?, play: Boolean): Appearance {
    if (!play || !LocalMotionEnabled.current) return Appearance.Settled
    val a = remember(key) { Appearance.session().also { it.tracker.reportCard(0, 0, true, 0L); it.now = 0L } }
    LaunchedEffect(a) {
        var base = Long.MIN_VALUE
        while (a.now < DETAIL_SPAN_MS) {
            val frame = withFrameMillis { it }
            if (base == Long.MIN_VALUE) base = frame
            a.now = frame - base
        }
    }
    return a
}
