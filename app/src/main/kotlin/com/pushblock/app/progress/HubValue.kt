package com.pushblock.app.progress

import com.pushblock.app.text.pompes

/** Style d'un morceau de la valeur d'une carte du hub : chiffres en grand, unité d'une durée en petit, unité d'un compteur (« pompes », « j »). */
enum class HubStyle { DIGIT, SMALL, UNIT }

data class HubPart(val text: String, val style: HubStyle)

/**
 * Valeur d'une carte du hub sous forme structurée (Mouvement, phase 4) : [number] est ce qui défile de 0 à la valeur finale ; [parts] donne le texte affiché pour
 * un nombre donné (durées : format unique de `HomeLogic.durationLabel`, nombres : `FrNumber` à CHAQUE image). [parts] sans argument = texte final.
 * Même principe que `TileValue` de l'Accueil : la mise en page est calculée sur le texte final, le texte courant est dessiné dedans.
 */
sealed interface HubValue {
    val number: Int
    fun parts(n: Int = number): List<HubPart>

    /** Texte brut (descriptions TalkBack : toujours la valeur FINALE). */
    fun text(n: Int = number): String = parts(n).joinToString("") { it.text }

    /** Durée en minutes entières : « 58 min », « 1 h 58 min ». */
    data class Duration(val minutes: Int) : HubValue {
        override val number get() = minutes
        override fun parts(n: Int) = DurationText.parts(n * 60_000L).map { HubPart(it.text, if (it.big) HubStyle.DIGIT else HubStyle.SMALL) }
    }

    /** Nombre suivi d'une unité (« 70 pompes », « 3 j »). */
    data class Count(val n: Int, val unit: String, val singular: String = unit) : HubValue {
        override val number get() = n
        /** Singulier pour 0 et 1 (« 0 pompe », « 1 pompe »), à CHAQUE image du défilement. */
        override fun parts(n: Int) = listOf(HubPart(fmt(n.toLong()), HubStyle.DIGIT), HubPart(com.pushblock.app.text.Plural.word(n.toLong(), singular, unit), HubStyle.UNIT))
    }

    /** Texte qui ne défile pas (« Pas de données »). */
    data class Fixed(val s: String) : HubValue {
        override val number get() = 0
        override fun parts(n: Int) = listOf(HubPart(s, HubStyle.DIGIT))
    }

    companion object {
        /** La valeur de la carte [src] : mêmes cas que l'ancien texte du hub (durée, série, pompes). */
        fun of(src: DaySource, value: Long, hasData: Boolean, streak: Int): HubValue = when {
            !hasData -> Fixed("Pas de données")
            src.kind == MetricKind.DURATION -> Duration((value.coerceAtLeast(0L) / 60_000L).toInt())
            src.kind == MetricKind.YES_NO -> Count(streak, " j")
            else -> Count(value.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(), " ${pompes(2)}", " ${pompes(1)}")
        }
    }
}
