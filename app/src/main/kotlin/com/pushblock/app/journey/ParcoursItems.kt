package com.pushblock.app.journey

import com.pushblock.app.xp.LevelRewards
import com.pushblock.app.xp.XpRules
import com.pushblock.app.xp.XpState

/** Un nœud du chemin du Parcours (du bas vers le haut) : un niveau, ou la récompense d'un niveau. Les badges ne sont plus sur le chemin. */
sealed interface ParcoursItem {
    /** Clé stable (LazyColumn, tests). */
    val key: String

    data class Level(val level: Int) : ParcoursItem { override val key = "level:$level" }
    /** Récompense du niveau [level] : « Récompense mystère » tant qu'elle n'est pas implémentée. */
    data class Reward(val level: Int) : ParcoursItem { override val key = "reward:$level" }
}

/** État d'un nœud : gris = [LOCKED] (verrouillé / à venir), couleur = [OBTAINED], [CURRENT] = niveau en cours (anneau d'XP). */
enum class NodeState { OBTAINED, CURRENT, LOCKED }

/**
 * Liste des nœuds (logique pure, testée) : niveaux 1 à 50 et, juste après chaque niveau à récompense (5, 10, … 50), le nœud récompense. Le
 * niveau 1 est en bas ; l'index 0 de la liste est le nœud du bas. Le chemin se remplit toujours dans l'ordre.
 */
object ParcoursItems {
    val all: List<ParcoursItem> = buildList {
        for (level in 1..XpRules.LAST_PATH_LEVEL) {
            add(ParcoursItem.Level(level))
            if (LevelRewards.forLevel(level) != null) add(ParcoursItem.Reward(level))
        }
    }

    /** État d'un nœud. La récompense d'un niveau est obtenue (« débloquée ») en même temps que son niveau. */
    fun state(item: ParcoursItem, xp: XpState): NodeState = when (item) {
        is ParcoursItem.Level -> when {
            item.level == xp.level && item.level <= XpRules.LAST_PATH_LEVEL -> NodeState.CURRENT
            item.level < xp.level -> NodeState.OBTAINED
            else -> NodeState.LOCKED
        }
        is ParcoursItem.Reward -> if (xp.level >= item.level) NodeState.OBTAINED else NodeState.LOCKED
    }

    /**
     * Index du dernier nœud obtenu ou en cours : le tracé est plein jusqu'à lui, pointillé au-delà. Au niveau d'une récompense, c'est le nœud
     * récompense (obtenu avec son niveau) ; au-delà du dernier niveau dessiné, tout le chemin est plein jusqu'au sommet.
     */
    fun pathIndex(items: List<ParcoursItem> = all, xp: XpState): Int {
        if (xp.level > XpRules.LAST_PATH_LEVEL) return items.lastIndex
        val level = items.indexOfFirst { it is ParcoursItem.Level && it.level == xp.level }.coerceAtLeast(0)
        val reward = items.getOrNull(level + 1)
        return if (reward is ParcoursItem.Reward && state(reward, xp) == NodeState.OBTAINED) level + 1 else level
    }

    /** Niveau de la prochaine récompense (null après la dernière). */
    fun nextRewardLevel(xp: XpState): Int? = LevelRewards.nextRewardLevel(xp.level)
}
