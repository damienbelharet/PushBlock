package com.pushblock.app.levelup

import com.pushblock.app.xp.Rank

/** Textes de l'écran de montée de niveau (purs, testés). */
object LevelUpText {
    /** Puce de rareté : celle du rang, sauf Gigachad (« ULTIME · NIVEAU MAX » sur cet écran seulement, spec). */
    fun rarityLabel(rank: Rank): String = if (rank == Rank.GIGACHAD) "ULTIME · NIVEAU MAX" else rank.rarity

    /** Phrase du rang entre guillemets français, avec les espaces de la maquette. */
    fun phrase(rank: Rank): String = "« ${rank.phrase} »"

    /** Rareté dite par TalkBack (« super rare » ; Gigachad : « ultime, niveau max »). */
    fun spokenRarity(rank: Rank): String = if (rank == Rank.GIGACHAD) "ultime, niveau max" else rank.spokenRarity

    /** Annonce TalkBack : « Niveau 10 atteint. Nouveau rang : Athlète, super rare. » ou « Niveau 8 atteint. » (niveau final ; rang annoncé s'il change). */
    fun announcement(from: Int, to: Int): String {
        val rank = Rank.of(to)
        val base = "Niveau $to atteint."
        return if (Rank.of(from) != rank) "$base Nouveau rang : ${rank.title}, ${spokenRarity(rank)}." else base
    }

    /** Description de la forme (aria-label de la maquette) : « Athlète, niveau 10 ». */
    fun shapeDescription(rank: Rank, level: Int): String = "${rank.title}, niveau $level"
}
