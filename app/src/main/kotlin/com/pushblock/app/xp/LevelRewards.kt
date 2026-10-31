package com.pushblock.app.xp

/**
 * Récompense accordée en atteignant [level]. Tant que [implemented] est faux, son nœud du Parcours reste un nœud mystère (« ? ») ;
 * une fois codée, tout niveau déjà dépassé la reçoit rétroactivement (voir [LevelRewards.toGrant]).
 */
data class Reward(val id: String, val level: Int, val implemented: Boolean)

/** Récompenses aux niveaux 5, 10, 15 … 50 (les niveaux 10, 20, 30, 40 et 50 accueilleront la Réparation de série). Aucune n'est encore implémentée. */
object LevelRewards {
    val all: List<Reward> = (5..XpRules.LAST_PATH_LEVEL step 5).map { Reward("level_$it", it, implemented = false) }

    fun forLevel(level: Int): Reward? = all.firstOrNull { it.level == level }

    /** Niveau de la prochaine récompense après [level] (null au-delà de la dernière). */
    fun nextRewardLevel(level: Int): Int? = all.firstOrNull { it.level > level }?.level

    /** Récompenses implémentées, déjà méritées au niveau [level] et pas encore accordées : à créditer (rétroactivement si besoin). */
    fun toGrant(level: Int, granted: Set<String>, rewards: List<Reward> = all): List<Reward> =
        rewards.filter { it.implemented && it.level <= level && it.id !in granted }
}
