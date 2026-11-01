package com.pushblock.app.mouvement

import com.pushblock.app.ui.theme.PbMotion
import com.pushblock.app.xp.Rank
import com.pushblock.app.xp.XpCurve
import com.pushblock.app.xp.XpState
import kotlin.math.roundToInt

/** Une position sur la courbe d'XP : [level] et XP gagnée dans ce niveau ([into]). */
data class XpPos(val level: Int, val into: Int) : Comparable<XpPos> {
    val span: Int get() = XpCurve.xpForLevel(level + 1) - XpCurve.xpForLevel(level)
    val fraction: Float get() = if (span <= 0) 0f else (into.toFloat() / span).coerceIn(0f, 1f)
    override fun compareTo(other: XpPos): Int = compareValuesBy(this, other, { it.level }, { it.into })

    companion object {
        fun of(xp: XpState): XpPos = XpPos(xp.level, xp.progress.xpInto)
    }
}

/**
 * Ce qui est dessiné à un instant d'un remplissage d'XP (pur) : [level], [into] et [span] sont ceux du segment affiché (le chiffre « x / y XP »
 * défile avec la barre), [rank] la couleur de barre, [fromRank] la précédente et [mix] (0..1) l'avancement du fondu de l'une à l'autre,
 * [rail] la position du remplissage du rail (en lignes, voir `ParcoursRows.railPosition`).
 */
data class XpFillFrame(
    val level: Int, val into: Int, val span: Int, val fraction: Float, val fromRank: Rank, val rank: Rank, val mix: Float, val rail: Float,
) {
    /** Rang de la forme et du nom : TOUJOURS celui du niveau affiché [level] (jamais en avance sur la barre). */
    val shownRank: Rank get() = Rank.of(level)
    val remaining: Int get() = (span - into).coerceAtLeast(0)
    val percent: Int get() = (fraction * 100f).toInt().coerceIn(0, 100)

    companion object {
        /** Image posée (sans animation) : valeur finale. */
        fun posed(pos: XpPos, rail: Float = 0f): XpFillFrame =
            XpFillFrame(pos.level, pos.into, pos.span, pos.fraction, Rank.of(pos.level), Rank.of(pos.level), 1f, rail)

        fun posed(xp: XpState, rail: Float = 0f): XpFillFrame = posed(XpPos.of(xp), rail)
    }
}

/**
 * Chronologie du remplissage d'une barre d'XP de [from] à [to] (pure : tout est une fonction de `t`, les tests figent l'horloge).
 * - même niveau : une seule course de [PbMotion.XpFill] ms ;
 * - niveau plus haut : barre jusqu'au bout (tout décrit encore l'ancien niveau), pause [PbMotion.XpWrap], puis, ENSEMBLE à l'instant où la barre repart
 *   de 0 : forme, nom du rang, niveau et chiffres passent au nouveau niveau, la couleur de barre fond vers celle du nouveau rang ([PbMotion.Color]) et
 *   le rail avance de [railFrom] à [railTo] (les niveaux intermédiaires sont sautés : l'écran « LEVEL UP ! » les raconte) ;
 * - [from] absent ou au-dessus de [to] (premier lancement, XP remise à zéro) : rien à animer, [totalMs] = 0.
 */
class XpFillTimeline(from: XpPos?, val to: XpPos, railFrom: Float = 0f, private val railTo: Float = 0f) {
    val from: XpPos = from?.takeIf { it <= to } ?: to
    private val wrap = this.from.level < to.level
    private val railFrom: Float = if (wrap) railFrom else railTo

    /** Fin de la première course (barre pleine) si le niveau change, sinon fin de la course unique. */
    private val firstMs: Int = when {
        wrap -> (PbMotion.XpFill * (1f - this.from.fraction)).roundToInt().coerceAtLeast(PbMotion.XpFillMin)
        this.from.into < to.into -> PbMotion.XpFill
        else -> 0
    }
    private val secondStart: Int = if (wrap) firstMs + PbMotion.XpWrap else firstMs
    private val secondMs: Int = if (wrap && to.into > 0) (PbMotion.XpFill * to.fraction).roundToInt().coerceAtLeast(PbMotion.XpFillMin) else 0
    private val railMs: Int =
        if (wrap && railTo > this.railFrom) ((railTo - this.railFrom) * PbMotion.RailFillPerRow).toInt().coerceIn(PbMotion.RailFillMin, PbMotion.RailFillMax) else 0

    /**
     * Fin de tout : la bascule vers le nouveau niveau ([secondStart]) fait partir ensemble la barre depuis 0, le fondu de couleur ([PbMotion.Color]) et
     * le rail ; forme, nom du rang, niveau et chiffres basculent à cet instant précis (règle de cohérence : un seul niveau décrit à chaque instant).
     */
    val totalMs: Int = if (wrap) secondStart + maxOf(secondMs, PbMotion.Color, railMs) else firstMs

    /** Instant de la bascule vers le nouveau niveau (forme, rang, niveau, chiffres, départ de la barre depuis 0) ; -1 si le niveau ne change pas. */
    val switchMs: Int = if (wrap) secondStart else -1

    private val fromRank = Rank.of(this.from.level)
    private val toRank = Rank.of(to.level)

    fun frameAt(t: Long): XpFillFrame {
        if (totalMs == 0) return XpFillFrame.posed(to, railTo)
        if (!wrap) {
            val p = PbMotion.progress(t, 0, firstMs, PbMotion.Decelerate)
            val f = PbMotion.lerp(from.fraction, to.fraction, p)
            val into = if (t >= firstMs) to.into else (from.into + (to.into - from.into) * p).roundToInt()
            return XpFillFrame(to.level, into, to.span, f, fromRank, toRank, 1f, railTo)
        }
        return if (t < secondStart) {
            // Barre qui finit le niveau d'origine, puis pause barre pleine : TOUT décrit encore l'ancien niveau (forme, rang, chiffres, couleur).
            val p = PbMotion.progress(t, 0, firstMs, PbMotion.Decelerate)
            val f = PbMotion.lerp(from.fraction, 1f, p)
            val into = if (t >= firstMs) from.span else (from.into + (from.span - from.into) * p).roundToInt()
            XpFillFrame(from.level, into, from.span, f, fromRank, fromRank, 1f, railFrom)
        } else {
            val mix = PbMotion.progress(t, secondStart.toLong(), PbMotion.Color, PbMotion.Ease)
            val rail = PbMotion.lerp(railFrom, railTo, PbMotion.progress(t, secondStart.toLong(), railMs.coerceAtLeast(1), PbMotion.Decelerate))
            val p = PbMotion.progress(t, secondStart.toLong(), secondMs.coerceAtLeast(1), PbMotion.Decelerate)
            val f = PbMotion.lerp(0f, to.fraction, p)
            val into = if (t >= secondStart + secondMs) to.into else (to.into * p).roundToInt()
            XpFillFrame(to.level, into, to.span, f, fromRank, toRank, mix, rail)
        }
    }
}

/** Compteur : entier interpolé de [from] à [to] avec l'avancement [p] (0..1), exact en 0 et en 1. */
object Count {
    fun value(from: Int, to: Int, p: Float): Int = when {
        p <= 0f -> from
        p >= 1f -> to
        else -> (from + (to - from) * p).roundToInt()
    }
}
