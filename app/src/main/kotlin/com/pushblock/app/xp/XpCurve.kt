package com.pushblock.app.xp

import com.pushblock.app.home.LevelProgress
import kotlin.math.sqrt

/** Courbe de niveaux : passer du niveau n à n + 1 coûte 25 × n XP, donc XP total pour être niveau n = 12,5 × n × (n − 1). */
object XpCurve {
    /** XP total pour atteindre [level] (0 pour le niveau 1 et en dessous). */
    fun xpForLevel(level: Int): Int = if (level <= 1) 0 else 25 * level * (level - 1) / 2

    /** Niveau atteint avec [xp] XP au total (1 au minimum). */
    fun levelOf(xp: Int): Int {
        val x = xp.coerceAtLeast(0)
        var n = ((1.0 + sqrt(1.0 + 0.32 * x)) / 2.0).toInt().coerceAtLeast(1)
        // Garde : l'arrondi flottant ne doit jamais décaler le niveau d'une frontière.
        while (xpForLevel(n + 1) <= x) n++
        while (n > 1 && xpForLevel(n) > x) n--
        return n
    }

    /** Niveau atteint, XP totale, seuil du niveau atteint (from) et du suivant (to). */
    fun progress(xp: Int): LevelProgress {
        val x = xp.coerceAtLeast(0)
        val level = levelOf(x)
        return LevelProgress(level, x, xpForLevel(level), xpForLevel(level + 1))
    }
}
