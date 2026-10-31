package com.pushblock.app.xp

/** Un rang : le nom du rang est le titre du joueur. [fromLevel] = premier niveau du rang. */
enum class Rank(val title: String, val fromLevel: Int) {
    DOOMSCROLLER("Doomscroller", 1),
    PNJ("PNJ", 3),
    CIVIL("Civil", 6),
    ATHLETE("Athlète", 10),
    MACHINE("Machine", 20),
    MASTER("Master", 30),
    LEGENDE("Légende", 40),
    GIGACHAD("Gigachad", 50);

    /** Dernier niveau du rang (aucune borne pour le dernier rang). */
    val toLevel: Int? get() = entries.getOrNull(ordinal + 1)?.let { it.fromLevel - 1 }

    companion object {
        /** Rang d'un niveau (1 au minimum). */
        fun of(level: Int): Rank = entries.last { it.fromLevel <= level.coerceAtLeast(1) }

        /** Rang suivant celui du niveau donné, null pour le dernier. */
        fun next(level: Int): Rank? = entries.getOrNull(of(level).ordinal + 1)

        /** Un niveau ouvre-t-il un rang ? */
        fun startingAt(level: Int): Rank? = entries.firstOrNull { it.fromLevel == level }
    }
}
