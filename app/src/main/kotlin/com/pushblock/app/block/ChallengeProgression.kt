package com.pushblock.app.block

/** Difficulté progressive (logique pure) : +5 pompes par défi déjà réussi aujourd'hui, plafonné à 30. */
object ChallengeProgression {
    const val STEP = 5
    const val CAP = 30

    /**
     * Pompes exigées : [base] si la difficulté est désactivée ; sinon base + 5 × [completedToday], plafonné à 30
     * (ou à [base] si elle dépasse déjà 30 : on ne descend jamais sous la base).
     */
    fun required(base: Int, completedToday: Int, progressive: Boolean): Int {
        if (!progressive) return base
        return maxOf(base, minOf(CAP, base + STEP * completedToday.coerceAtLeast(0)))
    }

    /** « Défi n°X aujourd'hui » si la difficulté est active, sinon null. */
    fun label(completedToday: Int, progressive: Boolean): String? =
        if (progressive) "Défi n°${completedToday.coerceAtLeast(0) + 1} aujourd'hui" else null
}
