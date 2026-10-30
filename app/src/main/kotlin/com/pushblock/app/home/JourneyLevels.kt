package com.pushblock.app.home

/** Niveau du Parcours en cours : [level] à atteindre, entre [from] (seuil du niveau d'avant) et [to] pompes. */
data class LevelProgress(val level: Int, val total: Int, val from: Int, val to: Int) {
    /** Part du chemin parcourue vers [level], 0..1. */
    val fraction: Float get() = ((total - from).toFloat() / (to - from)).coerceIn(0f, 1f)
    val remaining: Int get() = (to - total).coerceAtLeast(0)
}

/** Niveaux selon le total de pompes (docs/DESIGN.md) : 1 = 50, 2 = 100, 3 = 250, 4 = 500, 5 = 1 000, puis +750 par niveau. */
object JourneyLevels {
    private val FIRST = intArrayOf(50, 100, 250, 500, 1_000)

    /** Total de pompes qui atteint [level] (0 pour le niveau 0). */
    fun threshold(level: Int): Int = when {
        level <= 0 -> 0
        level <= FIRST.size -> FIRST[level - 1]
        else -> FIRST.last() + 750 * (level - FIRST.size)
    }

    /** Niveau en cours (le premier dont le seuil n'est pas encore atteint) et sa progression. */
    fun progress(total: Int): LevelProgress {
        val t = total.coerceAtLeast(0)
        var level = 1
        while (threshold(level) <= t) level++
        return LevelProgress(level, t, threshold(level - 1), threshold(level))
    }

    /** Ce que débloque l'atteinte du niveau [level] (« Débloque le squat »), null si rien ; affiché même si l'exercice n'existe pas encore. */
    fun unlockLine(level: Int): String? = com.pushblock.app.journey.Exercise.unlockLine(level)
}
