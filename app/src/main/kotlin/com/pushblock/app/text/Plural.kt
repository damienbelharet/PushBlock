package com.pushblock.app.text

import com.pushblock.app.xp.FrNumber

/**
 * Accord des mots comptés (docs/PLAN_mouvement.md §25) : en français 0 et 1 prennent le SINGULIER (« 0 pompe », « 1 pompe », « 2 pompes »).
 * Un seul endroit pour « pompe(s) » : aucun écran n'écrit son propre `if (n > 1) "s"` (test : `PluralGuardTest`).
 */
object Plural {
    /** [singular] pour 0 et 1, [plural] au-delà. */
    fun word(n: Long, singular: String, plural: String): String = if (n > 1L) plural else singular
}

/** « pompe » pour 0 et 1, « pompes » au-delà (le mot seul : quand le nombre est écrit à part ou animé). */
fun pompes(n: Long): String = Plural.word(n, "pompe", "pompes")

fun pompes(n: Int): String = pompes(n.toLong())

/** « 0 pompe », « 1 pompe », « 12 pompes », « 1 200 pompes » (nombre au format français, espace insécable). */
fun pompesCount(n: Int): String = "${FrNumber.format(n)} ${pompes(n)}"
