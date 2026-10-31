package com.pushblock.app.home

/**
 * Niveau atteint [level] avec [total] XP ; [from] = XP du niveau atteint, [to] = XP du niveau suivant.
 * L'XP dans le niveau est [xpInto] sur [xpSpan].
 */
data class LevelProgress(val level: Int, val total: Int, val from: Int, val to: Int) {
    val xpInto: Int get() = total - from
    val xpSpan: Int get() = to - from

    /** Part du chemin parcourue vers le niveau suivant, 0..1. */
    val fraction: Float get() = (xpInto.toFloat() / xpSpan).coerceIn(0f, 1f)
    val remaining: Int get() = (to - total).coerceAtLeast(0)
}
