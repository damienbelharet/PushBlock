package com.pushblock.app.journey

import com.pushblock.app.xp.LevelRewards
import com.pushblock.app.xp.Rank
import com.pushblock.app.xp.XpRules
import com.pushblock.app.xp.XpState

/** Une ligne de la voie à rail (du bas vers le haut). Voir docs/PLAN_parcours.md §3quater.4. */
sealed interface ParcoursRow {
    /** Clé stable (LazyColumn, tests). */
    val key: String

    /** Arène d'un rang (jusqu'à Légende) : tient lieu de ligne pour le premier niveau du rang. Pas une carte. */
    data class Arena(val rank: Rank) : ParcoursRow { override val key = "rank:${rank.name.lowercase()}" }

    /** Finale Gigachad, tout en haut : remplace le niveau 50 et sa récompense (intégrée sous la finale, [Reward] 50 n'est pas dans la liste). */
    data object Finale : ParcoursRow { override val key = "finale" }

    /** Niveau atteint ou à venir (jamais le niveau actuel : c'est la carte de progression). */
    data class Level(val level: Int) : ParcoursRow { override val key = "level:$level" }

    /** Carte de progression : « Vers le niveau [level] + 1 », sur la position du joueur. Une seule. */
    data class Progress(val level: Int) : ParcoursRow { override val key = "progress:$level" }

    /** Récompense du niveau [level] (multiple de 5 ; 50 = « Récompense finale », intégrée à la finale) : « Récompense mystère » tant qu'elle n'est pas codée. */
    data class Reward(val level: Int) : ParcoursRow { override val key = "reward:$level" }
}

/** État d'une ligne : [REACHED] atteinte / obtenue, [UPCOMING] à venir (verrouillée). */
enum class RowState { REACHED, UPCOMING }

/**
 * Liste des lignes (logique pure, testée). Pour chaque niveau L de 1 à 50, de bas en haut :
 * 1. l'arène du rang si L ouvre un rang (elle tient lieu de ligne de niveau), sinon la ligne de niveau (sauf si L est le niveau actuel) ;
 * 2. la récompense de L si L est un multiple de 5, **juste après son niveau** (au-dessus de l'arène aux niveaux 10, 20, 30, 40) ;
 * 3. au niveau 50, la finale Gigachad (elle porte la récompense finale), tout en haut ;
 * 4. la carte de progression si L est le niveau actuel (jusqu'au niveau 49) : elle remplace la ligne de niveau et vient après la récompense
 *    de L, qui est déjà obtenue et reste donc sur la partie remplie du rail.
 */
object ParcoursRows {
    fun build(xp: XpState): List<ParcoursRow> = buildList {
        val current = xp.level
        for (level in 1..XpRules.LAST_PATH_LEVEL) {
            if (level == XpRules.LAST_PATH_LEVEL) {
                add(ParcoursRow.Finale)
                continue
            }
            val rank = Rank.startingAt(level)
            if (rank != null) add(ParcoursRow.Arena(rank)) else if (level != current) add(ParcoursRow.Level(level))
            if (LevelRewards.forLevel(level) != null) add(ParcoursRow.Reward(level))
            if (level == current && level < XpRules.LAST_PATH_LEVEL) add(ParcoursRow.Progress(level))
        }
    }

    fun state(row: ParcoursRow, xp: XpState): RowState = when (row) {
        is ParcoursRow.Arena -> if (xp.level >= row.rank.fromLevel) RowState.REACHED else RowState.UPCOMING
        ParcoursRow.Finale -> if (xp.level >= XpRules.LAST_PATH_LEVEL) RowState.REACHED else RowState.UPCOMING
        is ParcoursRow.Level -> if (xp.level >= row.level) RowState.REACHED else RowState.UPCOMING
        is ParcoursRow.Progress -> RowState.REACHED
        is ParcoursRow.Reward -> if (xp.level >= row.level) RowState.REACHED else RowState.UPCOMING
    }

    /**
     * Index de la ligne où se pose le repère du joueur : la carte de progression ; au niveau 50 et au-delà (pas de carte), la finale.
     */
    fun playerIndex(rows: List<ParcoursRow>, xp: XpState): Int {
        val progress = rows.indexOfFirst { it is ParcoursRow.Progress }
        if (progress >= 0) return progress
        return rows.indexOfFirst { it == ParcoursRow.Finale }.coerceAtLeast(0)
    }

    /** Position du remplissage du rail (en lignes : indice + part de la ligne du joueur, 0,5 = son centre). */
    fun railPosition(rows: List<ParcoursRow>, xp: XpState): Float = playerIndex(rows, xp) + 0.5f

    /** Niveau auquel appartient une ligne (l'arène = premier niveau de son rang, la finale = dernier niveau du chemin). */
    fun levelOf(row: ParcoursRow): Int = when (row) {
        is ParcoursRow.Arena -> row.rank.fromLevel
        ParcoursRow.Finale -> XpRules.LAST_PATH_LEVEL
        is ParcoursRow.Level -> row.level
        is ParcoursRow.Progress -> row.level
        is ParcoursRow.Reward -> row.level
    }

    /** Rang (donc couleur du rail) d'une ligne : celui de son niveau ; la finale est Gigachad (prisme). */
    fun rankOf(row: ParcoursRow): Rank = if (row == ParcoursRow.Finale) Rank.GIGACHAD else Rank.of(levelOf(row))

    /**
     * Position du remplissage du rail quand le joueur est au niveau [level] : le milieu de la dernière ligne de ce niveau (sa carte de
     * progression s'il est le niveau actuel). Au-delà du chemin : la finale.
     */
    fun railPositionAt(rows: List<ParcoursRow>, level: Int): Float {
        val l = level.coerceIn(1, XpRules.LAST_PATH_LEVEL)
        return rows.indexOfLast { levelOf(it) == l }.coerceAtLeast(0) + 0.5f
    }

    /** Le niveau juste au-dessus du joueur (« prochain niveau » : texte plus clair sur la maquette). */
    fun isNextLevel(row: ParcoursRow, xp: XpState): Boolean = row is ParcoursRow.Level && row.level == xp.level + 1

    /** Le prochain rang pas encore atteint (« Rang suivant ») ; null au dernier rang. */
    fun nextRank(xp: XpState): Rank? = Rank.next(xp.level)

    /** Index de la prochaine récompense (null après la dernière) ; la récompense 50 est portée par la finale. */
    fun nextRewardIndex(rows: List<ParcoursRow>, xp: XpState): Int? =
        LevelRewards.nextRewardLevel(xp.level)?.let { level ->
            rows.indexOfFirst { if (level == XpRules.LAST_PATH_LEVEL) it == ParcoursRow.Finale else it is ParcoursRow.Reward && it.level == level }.takeIf { it >= 0 }
        }

    /** La récompense de [level] est-elle la prochaine (seule celle-là dit « dans N niveaux ») ? */
    fun isNextReward(level: Int, xp: XpState): Boolean = LevelRewards.nextRewardLevel(xp.level) == level
}
