package com.pushblock.app.journey

import com.pushblock.app.xp.LevelRewards
import com.pushblock.app.xp.Rank
import com.pushblock.app.xp.XpRules
import com.pushblock.app.xp.XpState

/** Une ligne de la voie à rail (du bas vers le haut). Voir docs/PLAN_parcours.md §3quater.4. */
sealed interface ParcoursRow {
    /** Clé stable (LazyColumn, tests). */
    val key: String

    /** Bannière d'un rang : tient lieu de ligne pour le premier niveau du rang. */
    data class RankBanner(val rank: Rank) : ParcoursRow { override val key = "rank:${rank.name.lowercase()}" }

    /** Niveau atteint ou à venir (jamais le niveau actuel : c'est la carte de progression). */
    data class Level(val level: Int) : ParcoursRow { override val key = "level:$level" }

    /** Carte de progression : « Vers le niveau [level] + 1 », sur la position du joueur. Une seule. */
    data class Progress(val level: Int) : ParcoursRow { override val key = "progress:$level" }

    /** Récompense du niveau [level] (multiple de 5) : « Récompense mystère » tant qu'elle n'est pas codée. */
    data class Reward(val level: Int) : ParcoursRow { override val key = "reward:$level" }
}

/** État d'une ligne : [REACHED] atteinte / obtenue, [UPCOMING] à venir (verrouillée). */
enum class RowState { REACHED, UPCOMING }

/**
 * Liste des lignes (logique pure, testée). Pour chaque niveau L de 1 à 50, de bas en haut :
 * 1. la bannière du rang si L ouvre un rang (elle tient lieu de ligne de niveau), sinon la ligne de niveau (sauf si L est le niveau actuel) ;
 * 2. la récompense de L si L est un multiple de 5, **juste après son niveau** (au-dessus de la bannière aux niveaux 10, 20, 30, 40, 50) ;
 * 3. la carte de progression si L est le niveau actuel (jusqu'au niveau 49) : elle remplace la ligne de niveau et vient après la récompense
 *    de L, qui est déjà obtenue et reste donc sur la partie remplie du rail.
 */
object ParcoursRows {
    fun build(xp: XpState): List<ParcoursRow> = buildList {
        val current = xp.level
        for (level in 1..XpRules.LAST_PATH_LEVEL) {
            val rank = Rank.startingAt(level)
            if (rank != null) add(ParcoursRow.RankBanner(rank)) else if (level != current) add(ParcoursRow.Level(level))
            if (LevelRewards.forLevel(level) != null) add(ParcoursRow.Reward(level))
            if (level == current && level < XpRules.LAST_PATH_LEVEL) add(ParcoursRow.Progress(level))
        }
    }

    fun state(row: ParcoursRow, xp: XpState): RowState = when (row) {
        is ParcoursRow.RankBanner -> if (xp.level >= row.rank.fromLevel) RowState.REACHED else RowState.UPCOMING
        is ParcoursRow.Level -> if (xp.level >= row.level) RowState.REACHED else RowState.UPCOMING
        is ParcoursRow.Progress -> RowState.REACHED
        is ParcoursRow.Reward -> if (xp.level >= row.level) RowState.REACHED else RowState.UPCOMING
    }

    /**
     * Index de la ligne où se pose le repère du joueur : la carte de progression ; au niveau 50 et au-delà (pas de carte), la bannière du
     * dernier rang.
     */
    fun playerIndex(rows: List<ParcoursRow>, xp: XpState): Int {
        val progress = rows.indexOfFirst { it is ParcoursRow.Progress }
        if (progress >= 0) return progress
        return rows.indexOfFirst { it is ParcoursRow.RankBanner && it.rank == Rank.of(minOf(xp.level, XpRules.LAST_PATH_LEVEL)) }.coerceAtLeast(0)
    }

    /** Position du remplissage du rail (en lignes : indice + part de la ligne du joueur, 0,5 = son centre). */
    fun railPosition(rows: List<ParcoursRow>, xp: XpState): Float = playerIndex(rows, xp) + 0.5f

    /** Le niveau juste au-dessus du joueur (« prochain niveau » : texte plus clair sur la maquette). */
    fun isNextLevel(row: ParcoursRow, xp: XpState): Boolean = row is ParcoursRow.Level && row.level == xp.level + 1

    /** Le prochain rang pas encore atteint (« Rang suivant ») ; null au dernier rang. */
    fun nextRank(xp: XpState): Rank? = Rank.next(xp.level)

    /** Index de la prochaine récompense (null après la dernière). */
    fun nextRewardIndex(rows: List<ParcoursRow>, xp: XpState): Int? =
        LevelRewards.nextRewardLevel(xp.level)?.let { level -> rows.indexOfFirst { it is ParcoursRow.Reward && it.level == level }.takeIf { it >= 0 } }
}
