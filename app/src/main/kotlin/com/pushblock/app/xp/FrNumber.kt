package com.pushblock.app.xp

/** Format français des nombres : **une seule fonction** pour tout l'écran (Badges, feuilles, Parcours, snackbars). */
object FrNumber {
    /** Espace insécable (U+00A0) : se rend à pleine largeur dans toutes les polices (l'espace fine U+202F disparaît dans certaines). */
    const val GROUP = '\u00A0'

    /** 750 → « 750 », 1000 → « 1 000 », 10000 → « 10 000 » (milliers séparés par une espace insécable). */
    fun format(n: Int): String {
        val digits = kotlin.math.abs(n.toLong()).toString()
        val grouped = digits.reversed().chunked(3).joinToString(GROUP.toString()).reversed()
        return if (n < 0) "-$grouped" else grouped
    }
}
