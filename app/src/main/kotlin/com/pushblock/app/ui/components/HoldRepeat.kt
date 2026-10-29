package com.pushblock.app.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.withTimeoutOrNull

/** Rythme de la répétition automatique d'un bouton maintenu appuyé (pur, testable). */
object HoldRepeat {
    /** Attente avant la première répétition. */
    const val INITIAL_DELAY_MS = 500L
    private const val FIRST_INTERVAL_MS = 220L
    private const val MIN_INTERVAL_MS = 40L

    /** Attente avant la répétition n° [repeatIndex] (0 = la première, après [INITIAL_DELAY_MS]) : l'intervalle diminue de 15 % à chaque répétition. */
    fun delayMs(repeatIndex: Int): Long {
        if (repeatIndex <= 0) return INITIAL_DELAY_MS
        var d = FIRST_INTERVAL_MS.toDouble()
        repeat(repeatIndex - 1) { d *= 0.85 }
        return d.toLong().coerceAtLeast(MIN_INTERVAL_MS)
    }
}

/**
 * Bouton à répétition : [onClick] à l'appui, puis, si le doigt reste posé, répété avec [HoldRepeat] (accélère après ~0,5 s).
 * S'arrête au relâchement, à l'annulation du geste ou dès que [enabled] devient faux (borne atteinte).
 */
fun Modifier.holdRepeatClickable(enabled: Boolean, description: String, onClick: () -> Unit): Modifier = composed {
    // Le dernier onClick (valeur à jour du réglage) est relu à chaque répétition, pas celui du premier appui.
    val current by rememberUpdatedState(onClick)
    Modifier
        .semantics(mergeDescendants = true) {
            role = Role.Button
            contentDescription = description
            if (enabled) onClick { current(); true }
        }
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                awaitFirstDown()
                current()
                var n = 0
                // withTimeoutOrNull renvoie null quand le délai expire sans relâchement : on répète.
                while (withTimeoutOrNull(HoldRepeat.delayMs(n)) { waitForUpOrCancellation(); true } == null) {
                    current()
                    n++
                }
            }
        }
}
