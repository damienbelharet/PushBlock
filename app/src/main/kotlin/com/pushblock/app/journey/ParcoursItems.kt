package com.pushblock.app.journey

import com.pushblock.app.xp.LevelRewards
import com.pushblock.app.xp.XpBadge
import com.pushblock.app.xp.XpRules
import com.pushblock.app.xp.XpState

/** Un nœud du chemin du Parcours (du bas vers le haut). */
sealed interface ParcoursItem {
    /** Clé stable (LazyColumn, tests). */
    val key: String

    data class Level(val level: Int) : ParcoursItem { override val key = "level:$level" }
    data class Badge(val badge: XpBadge) : ParcoursItem { override val key = badge.key }
    /** Récompense du niveau [level] : nœud mystère tant qu'elle n'est pas implémentée. */
    data class Reward(val level: Int) : ParcoursItem { override val key = "reward:$level" }
}

/** État d'un nœud : gris = [LOCKED] (verrouillé / à venir), couleur = [OBTAINED], [CURRENT] = niveau en cours (anneau d'XP). */
enum class NodeState { OBTAINED, CURRENT, LOCKED }

/**
 * Liste des nœuds (logique pure, testée) : niveaux 1 à 50, nœud mystère après chaque niveau à récompense, badges intercalés. Le niveau 1 est
 * en bas ; l'index 0 de la liste est le nœud du bas.
 */
object ParcoursItems {
    /** Badges intercalés entre le niveau N et le niveau N + 1 (clé = N), placés d'après docs/ref/tools/simulate_xp.py (validé). */
    val BADGES_AFTER_LEVEL: Map<Int, List<XpBadge>> = mapOf(
        2 to listOf(XpBadge.FIRST_FREE),
        5 to listOf(XpBadge.PUSHUPS_100),
        8 to listOf(XpBadge.WEEK_NO_JOKER),
        10 to listOf(XpBadge.STREAK_7),
        13 to listOf(XpBadge.PUSHUPS_500),
        18 to listOf(XpBadge.PUSHUPS_1000),
        22 to listOf(XpBadge.STREAK_30),
        40 to listOf(XpBadge.STREAK_100),
    )

    val all: List<ParcoursItem> = buildList {
        for (level in 1..XpRules.LAST_PATH_LEVEL) {
            add(ParcoursItem.Level(level))
            if (LevelRewards.forLevel(level) != null) add(ParcoursItem.Reward(level))
            BADGES_AFTER_LEVEL[level]?.forEach { add(ParcoursItem.Badge(it)) }
        }
    }

    /**
     * État d'un nœud. Un badge obtenu reste « obtenu » même au-dessus du niveau courant (sur la partie pointillée du chemin) ; la
     * récompense d'un niveau est obtenue quand le niveau est atteint.
     */
    fun state(item: ParcoursItem, xp: XpState): NodeState = when (item) {
        is ParcoursItem.Level -> when {
            item.level == xp.level && item.level <= XpRules.LAST_PATH_LEVEL -> NodeState.CURRENT
            item.level < xp.level -> NodeState.OBTAINED
            else -> NodeState.LOCKED
        }
        is ParcoursItem.Badge -> if (xp.isUnlocked(item.badge)) NodeState.OBTAINED else NodeState.LOCKED
        is ParcoursItem.Reward -> if (xp.level >= item.level) NodeState.OBTAINED else NodeState.LOCKED
    }

    /**
     * Index du nœud jusqu'où le tracé est plein, pointillé au-delà : le nœud du niveau courant ; au-delà du dernier niveau dessiné, tout le
     * chemin est plein jusqu'au sommet.
     */
    fun pathIndex(items: List<ParcoursItem> = all, xp: XpState): Int =
        if (xp.level > XpRules.LAST_PATH_LEVEL) items.lastIndex
        else items.indexOfFirst { it is ParcoursItem.Level && it.level == xp.level }.coerceAtLeast(0)

    /** Niveau de la prochaine récompense (null après la dernière). */
    fun nextRewardLevel(xp: XpState): Int? = LevelRewards.nextRewardLevel(xp.level)
}
