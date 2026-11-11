package com.pushblock.app.home

import com.pushblock.app.xp.FrNumber

/**
 * Valeur d'une tuile sous forme structurée (Mouvement, phase 3) : [number] est ce qui défile de 0 à la valeur finale ; [text] est le texte affiché pour
 * un nombre donné (`FrNumber` et format de durée unique appliqués à CHAQUE image). [text] sans argument = texte final.
 * Valeur 0 : le texte final est posé tout de suite (rien à faire défiler).
 */
sealed interface TileValue {
    val number: Int
    fun text(n: Int = number): String

    /** Durée en minutes entières : « 58 min », « 1 h 58 min » (format unique de [HomeLogic.durationLabel]). */
    data class Duration(val minutes: Int) : TileValue {
        override val number get() = minutes
        override fun text(n: Int) = HomeLogic.durationLabel(n * 60_000L)
    }

    /** Temps restant d'une appli, en minutes entières : même format unique que [Duration] (« 48 min », « 1 h 05 min »). */
    data class Minutes(val n: Int) : TileValue {
        override val number get() = n
        override fun text(n: Int) = HomeLogic.durationLabel(n * 60_000L)
    }

    /** Nombre seul suivi d'un [suffix] (« 3 j »). */
    data class Count(val n: Int, val suffix: String = "") : TileValue {
        override val number get() = n
        override fun text(n: Int) = "${FrNumber.format(n)}$suffix"
    }

    /** « n / total » : seul le numérateur défile. */
    data class CountOf(val n: Int, val total: Int) : TileValue {
        override val number get() = n
        override fun text(n: Int) = "${FrNumber.format(n)} / ${FrNumber.format(total)}"
    }

    /** « 2 restants » / « 1 restant » (accord à chaque image). */
    data class Jokers(val n: Int) : TileValue {
        override val number get() = n
        override fun text(n: Int) = HomeLogic.jokersLabel(n)
    }

    /** Texte qui ne défile pas (« Bloquée », « — », chrono du Joker). */
    data class Fixed(val s: String) : TileValue {
        override val number get() = 0
        override fun text(n: Int) = s
    }
}
