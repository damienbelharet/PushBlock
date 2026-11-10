package com.pushblock.app.mouvement

import androidx.compose.animation.core.Easing
import com.pushblock.app.ui.theme.PbMotion

/**
 * Glissement PUR d'une valeur de [from] à [to] : fonction du temps seulement (départ, arrivée, instant de début [start], durée, courbe), sans état d'animation.
 * Sert aux valeurs qui changent (écran visible, ou depuis le dernier affichage) ; testé à horloge figée. Avant [start] : [from] ; après la fin : [to].
 */
class FloatGlide(val from: Float, val to: Float, val start: Long, val durationMs: Int, val easing: Easing = PbMotion.Decelerate) {
    fun at(t: Long): Float = PbMotion.lerp(from, to, PbMotion.progress(t, start, durationMs, easing))
    fun done(t: Long): Boolean = t - start >= durationMs
}

/** Fill.at(t) des barres, arcs et chiffres : la même fonction pure pour tous les glissements. */
object Fill {
    fun at(t: Long, from: Float, to: Float, start: Long, durationMs: Int, easing: Easing = PbMotion.Decelerate): Float =
        FloatGlide(from, to, start, durationMs, easing).at(t)
}
