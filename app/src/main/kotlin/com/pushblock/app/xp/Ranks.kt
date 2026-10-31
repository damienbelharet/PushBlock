package com.pushblock.app.xp

/** Un rang : le nom du rang est le titre du joueur. [fromLevel] = premier niveau du rang. */
enum class Rank(val title: String, val fromLevel: Int, val rarity: String, val colorArgb: Long, val phrase: String) {
    DOOMSCROLLER("Doomscroller", 1, "COMMUN", 0xFFC4C7C5, "Le pouce chauffe, pas les bras."),
    PNJ("PNJ", 3, "PEU COMMUN", 0xFF8FD8A0, "Tu existes, c'est un début."),
    CIVIL("Civil", 6, "RARE", 0xFFA8C7FA, "Une vie normale, enfin."),
    ATHLETE("Athlète", 10, "SUPER RARE", 0xFF6FD8E8, "Tu bouges plus que tu ne scrolles."),
    MACHINE("Machine", 20, "ÉPIQUE", 0xFFCDB4FF, "Rien ne t'arrête."),
    MASTER("Master", 30, "MYTHIQUE", 0xFFFFB2BC, "Les autres prennent exemple."),
    LEGENDE("Légende", 40, "LÉGENDAIRE", 0xFFF6C944, "Ton pouce a pris sa retraite."),

    /** Couleur = premier arrêt du prisme (voir [RankColors.PRISM]). */
    GIGACHAD("Gigachad", 50, "ULTIME", 0xFFA8C7FA, "L'algorithme te supplie de revenir.");

    /** Rareté dite par TalkBack (« super rare »). */
    val spokenRarity: String get() = rarity.lowercase()

    /** Le rang prismatique (dégradé au lieu d'une couleur). */
    val isPrism: Boolean get() = this == GIGACHAD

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

/** Couleurs dérivées des rangs (pur, testé : contrastes). Toutes en ARGB opaque (Long). */
object RankColors {
    /** Dégradé prismatique de Gigachad. */
    val PRISM = longArrayOf(0xFFA8C7FA, 0xFFCDB4FF, 0xFFFFB2BC, 0xFFF6C944)

    /** Fond du texte « atteint » : la même couleur, très sombre, teinte conservée (L = 0,12) : texte sur la forme pleine. */
    fun onColor(argb: Long): Long {
        val (h, s, _) = toHsl(argb)
        return fromHsl(h, s.coerceAtMost(0.7f), 0.12f)
    }

    /** Couleur de la phrase : 25 % de blanc mélangés à la couleur du rang. */
    fun phraseColor(argb: Long): Long = mix(argb, 0xFFFFFFFF, 0.25f)

    /** Mélange de [a] vers [b] (part [t]). */
    fun mix(a: Long, b: Long, t: Float): Long {
        fun ch(shift: Int) = (((a shr shift) and 0xFF) * (1 - t) + ((b shr shift) and 0xFF) * t).toInt().coerceIn(0, 255).toLong()
        return 0xFF000000 or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /** [argb] posée à l'opacité [alpha] sur le fond [bg]. */
    fun over(argb: Long, alpha: Float, bg: Long): Long = mix(bg, argb, alpha)

    /** Luminance relative WCAG. */
    fun luminance(argb: Long): Double {
        fun lin(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * lin(16) + 0.7152 * lin(8) + 0.0722 * lin(0)
    }

    /** Rapport de contraste WCAG entre deux couleurs. */
    fun contrast(a: Long, b: Long): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun toHsl(argb: Long): Triple<Float, Float, Float> {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val mx = maxOf(r, g, b)
        val mn = minOf(r, g, b)
        val l = (mx + mn) / 2f
        if (mx == mn) return Triple(0f, 0f, l)
        val d = mx - mn
        val s = if (l > 0.5f) d / (2f - mx - mn) else d / (mx + mn)
        val h = when (mx) {
            r -> (g - b) / d + (if (g < b) 6 else 0)
            g -> (b - r) / d + 2
            else -> (r - g) / d + 4
        } / 6f
        return Triple(h, s, l)
    }

    private fun fromHsl(h: Float, s: Float, l: Float): Long {
        fun hue(p: Float, q: Float, t0: Float): Float {
            val t = if (t0 < 0) t0 + 1 else if (t0 > 1) t0 - 1 else t0
            return when {
                t < 1f / 6 -> p + (q - p) * 6 * t
                t < 0.5f -> q
                t < 2f / 3 -> p + (q - p) * (2f / 3 - t) * 6
                else -> p
            }
        }
        val q = if (l < 0.5f) l * (1 + s) else l + s - l * s
        val p = 2 * l - q
        val r = if (s == 0f) l else hue(p, q, h + 1f / 3)
        val g = if (s == 0f) l else hue(p, q, h)
        val b = if (s == 0f) l else hue(p, q, h - 1f / 3)
        fun c(x: Float) = (x * 255f + 0.5f).toInt().coerceIn(0, 255).toLong()
        return 0xFF000000 or (c(r) shl 16) or (c(g) shl 8) or c(b)
    }
}

/**
 * Arènes déjà affichées pleines (persistées). Une arène s'anime (atténuée → pleine + haptique) tant qu'elle n'a jamais été affichée pleine, sans
 * limite de délai. Au premier lancement de cette version ([initialized] faux), toutes les arènes déjà atteintes sont marquées vues.
 */
data class ArenaSeen(val seen: Set<Rank> = emptySet(), val initialized: Boolean = false) {
    /** Applique la migration du premier lancement : tout ce qui est atteint est déjà vu. */
    fun reconciled(reached: Set<Rank>): ArenaSeen = if (initialized) this else ArenaSeen(seen + reached, true)

    /** L'arène de [rank] doit-elle s'animer à son affichage ? */
    fun shouldAnimate(rank: Rank): Boolean = initialized && rank !in seen

    fun withSeen(rank: Rank): ArenaSeen = copy(seen = seen + rank)

    companion object {
        /** Rangs atteints au niveau [level]. */
        fun reachedRanks(level: Int): Set<Rank> = Rank.entries.filter { it.fromLevel <= level }.toSet()
    }
}
