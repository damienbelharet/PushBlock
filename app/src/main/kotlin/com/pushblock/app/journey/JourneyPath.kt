package com.pushblock.app.journey

import com.pushblock.app.xp.XpBadge

/** Un élément du chemin du Parcours (du bas vers le haut). */
sealed interface PathItem {
    /** Niveau [level] : [LevelStatus.DONE] réussi, [LevelStatus.CURRENT] en cours, [LevelStatus.FUTURE] à venir ([ahead] = rang après le niveau en cours, 1 = le prochain). */
    data class LevelNode(val level: Int, val status: LevelStatus, val ahead: Int = 0) : PathItem
    data class BadgeNode(val badge: XpBadge) : PathItem
}

enum class LevelStatus { DONE, CURRENT, FUTURE }

/** Disposition du chemin (logique pure, testée) : quels niveaux et badges, dans quel ordre, de quel côté. */
object JourneyPath {
    /** Niveaux à venir affichés au-dessus du niveau en cours. */
    const val FUTURE_LEVELS = 4

    /** Opacité des niveaux à venir selon leur rang (1 = le prochain) : de plus en plus estompés en montant. */
    fun futureAlpha(ahead: Int): Float = when (ahead) {
        1 -> 1f
        2 -> 0.8f
        3 -> 0.55f
        else -> 0.35f
    }

    /**
     * Badges intercalés entre le niveau N et le niveau N + 1 (clé = N). Placement provisoire issu de docs/ref/tools/simulate_xp.py
     * (à valider avant la phase 2a).
     */
    private val BADGES_AFTER_LEVEL: Map<Int, List<XpBadge>> = mapOf(
        1 to listOf(XpBadge.FIRST_FREE),
        5 to listOf(XpBadge.PUSHUPS_100),
        7 to listOf(XpBadge.WEEK_NO_JOKER),
        10 to listOf(XpBadge.STREAK_7),
        11 to listOf(XpBadge.PUSHUPS_500),
        15 to listOf(XpBadge.PUSHUPS_1000),
        20 to listOf(XpBadge.STREAK_30),
        36 to listOf(XpBadge.STREAK_100),
    )

    /** Du niveau 1 jusqu'à [FUTURE_LEVELS] niveaux au-dessus du niveau en cours [current], badges intercalés. */
    fun items(current: Int): List<PathItem> = buildList {
        val last = current + FUTURE_LEVELS
        for (level in 1..last) {
            add(
                PathItem.LevelNode(
                    level, if (level < current) LevelStatus.DONE else if (level == current) LevelStatus.CURRENT else LevelStatus.FUTURE,
                    ahead = (level - current).coerceAtLeast(0),
                ),
            )
            // Pas de badge après le dernier niveau affiché : le chemin se perd dans le vide.
            if (level < last) BADGES_AFTER_LEVEL[level]?.forEach { add(PathItem.BadgeNode(it)) }
        }
    }

    /** Position horizontale du centre d'un nœud (part de la largeur) : alterne gauche / droite, d'où le S. */
    fun centerX(index: Int): Float = if (index % 2 == 0) 0.30f else 0.68f

    /** Hauteur (dp) réservée à un nœud : les niveaux ont plus d'espace que les badges. */
    fun rowHeightDp(item: PathItem): Int = when (item) {
        is PathItem.LevelNode -> if (item.status == LevelStatus.CURRENT) 190 else 150
        is PathItem.BadgeNode -> 110
    }

    /** Index du niveau en cours dans [items]. */
    fun currentIndex(items: List<PathItem>): Int =
        items.indexOfFirst { it is PathItem.LevelNode && it.status == LevelStatus.CURRENT }.coerceAtLeast(0)

    /** Phrase-résumé : « 80 XP avant le niveau 4 » ([nextLevel] = niveau à atteindre). */
    fun summary(remaining: Int, nextLevel: Int): String = "$remaining XP avant le niveau $nextLevel"

    /** Ligne courte sous la phrase-résumé. */
    fun subtitle(weekPushUps: Int): String =
        if (weekPushUps > 0) "Tu avances bien cette semaine." else "Lance un défi libre pour avancer."
}

/** Libellés de dates du Parcours. */
object JourneyDates {
    private val FORMAT = java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.FRANCE)

    /** Date inconnue. */
    const val UNKNOWN_DAY = -1L

    /** « 12 oct. 2026 » ; « » pour une date inconnue ([UNKNOWN_DAY]). */
    fun label(epochDay: Long): String = if (epochDay == UNKNOWN_DAY) "" else java.time.LocalDate.ofEpochDay(epochDay).format(FORMAT)

    /** « Réussi le 12 oct. 2026 » (ou « Réussi » sans date), avec le verbe donné. */
    fun sentence(verb: String, epochDay: Long): String = label(epochDay).let { if (it.isEmpty()) verb else "$verb le $it" }
}
