package com.pushblock.app.mouvement

import com.pushblock.app.ui.theme.PbMotion
import com.pushblock.app.xp.Rank
import com.pushblock.app.xp.XpCurve
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Valeurs de l'écran de fin du défi libre (docs/PLAN_mouvement.md §16) : [from] = position d'XP avant le défi, [to] = après ; [minutes] gagnées sur l'appli
 * (null = pas de « +N min » à faire défiler) ; [pushUps] ; [note] = une mention (« XP réduite… », « Plafond du jour atteint ») à faire apparaître.
 */
data class ResultParams(val from: XpPos, val to: XpPos, val minutes: Int?, val pushUps: Int, val note: Boolean)

/** Tout ce qui est dessiné à un instant : chiffres qui défilent, image de la barre (un seul niveau décrit), rebond du niveau, opacité de la mention. */
data class ResultFrame(
    val minutes: Int, val pushUps: Int, val xpGained: Int, val fill: XpFillFrame,
    /** Avancement linéaire 0..1 du rebond de « Niveau N » depuis la dernière bascule (1 = au repos). */
    val bounceT: Float, val noteAlpha: Float,
) {
    /** Échelle de « Niveau N » et de la forme : 1 → 1,28 → 1 (même amplitude que l'écran de montée de niveau). */
    val levelScale: Float get() = 1f + 0.28f * sin(PI * bounceT).toFloat()
}

/**
 * Chronologie PURE de l'écran de fin (une fonction de t, tests à horloge figée). Voir le tableau du plan : départ des « +N min » à [PbMotion.ResultLead],
 * des pompes, de la barre et des XP à [PbMotion.ResultStart], mention [PbMotion.ResultNoteGap] après la fin de la barre. La barre : même niveau = une
 * course [PbMotion.XpFill] ; niveaux franchis = [XpTurns] (tours sous budget, dernier tour jamais raccourci) ; à chaque bascule forme, nom du rang, niveau,
 * chiffres passent ensemble au nouveau niveau, et la barre repart de 0 ; seule la DERNIÈRE bascule fond la couleur ([PbMotion.Color]).
 */
class ResultTimeline(private val p: ResultParams) {
    private class Fill(val start: Int, val dur: Int, val level: Int, val f0: Float, val f1: Float)

    private val start = PbMotion.ResultStart
    private val fills = mutableListOf<Fill>()

    /** Instants (ms) des bascules : après chaque tour. */
    val flips: List<Int>
    val levelsCrossed: Int = (p.to.level - p.from.level).coerceAtLeast(0)

    /** Fin de la barre (ms depuis l'affichage). */
    val barEnd: Int
    val totalMs: Int

    init {
        val flipList = mutableListOf<Int>()
        var cursor = start
        if (levelsCrossed == 0) {
            val dur = if (p.to.into > p.from.into) PbMotion.XpFill else 0
            fills += Fill(cursor, dur, p.to.level, p.from.fraction, if (dur > 0) p.to.fraction else p.from.fraction)
            cursor += dur
        } else {
            val firstFill = (PbMotion.XpFill * (1f - p.from.fraction)).roundToInt().coerceAtLeast(PbMotion.XpFillMin)
            val normal = XpTurns.normalTours(levelsCrossed, firstFill)
            val applied = XpTurns.tourDurations(normal)
            for (i in 0 until levelsCrossed) {
                val segNormal = if (i == 0) firstFill else PbMotion.XpLevelTurn
                val segDur = (applied[i].toFloat() * segNormal / normal[i]).roundToInt()
                fills += Fill(cursor, segDur, p.from.level + i, if (i == 0) p.from.fraction else 0f, 1f)
                cursor += applied[i]
                flipList += cursor
            }
            val lastFill = if (p.to.into > 0) (PbMotion.XpFill * p.to.fraction).roundToInt().coerceAtLeast(PbMotion.XpFillMin) else 0
            fills += Fill(cursor, lastFill, p.to.level, 0f, p.to.fraction)
            cursor += lastFill
        }
        flips = flipList
        barEnd = cursor
        val noteEnd = if (p.note) barEnd + PbMotion.ResultNoteGap + PbMotion.Fade else 0
        val lastFadeEnd = if (levelsCrossed > 0) flipList.last() + PbMotion.Color else 0
        totalMs = maxOf(barEnd, noteEnd, lastFadeEnd, PbMotion.ResultLead + PbMotion.CountUp, start + PbMotion.CountUp)
    }

    private fun abs(level: Int, into: Int) = XpCurve.xpForLevel(level) + into

    fun frameAt(t: Long): ResultFrame {
        val minutes = Count.value(0, p.minutes ?: 0, PbMotion.progress(t, PbMotion.ResultLead.toLong(), PbMotion.CountUp, PbMotion.Decelerate))
        val pushUps = Count.value(0, p.pushUps, PbMotion.progress(t, start.toLong(), PbMotion.CountUp, PbMotion.Decelerate))
        // Niveau affiché : le départ, puis un de plus à chaque bascule passée.
        val passed = flips.count { t >= it }
        val level = p.from.level + passed
        val span = XpPos(level, 0).span
        // Course de remplissage du niveau affiché (ou pause barre pleine si la course est finie).
        val fill = fills.getOrNull(passed)
        val (fraction, into) = when {
            fill == null || t < start && levelsCrossed == 0 && fill.dur == 0 -> p.from.fraction to p.from.into
            t < fill.start -> (if (passed == 0) p.from.fraction else 0f) to (if (passed == 0) p.from.into else 0)
            fill.dur == 0 || t >= fill.start + fill.dur ->
                if (passed < levelsCrossed) 1f to span else p.to.fraction to p.to.into
            else -> {
                val f = PbMotion.lerp(fill.f0, fill.f1, PbMotion.progress(t, fill.start.toLong(), fill.dur, PbMotion.Decelerate))
                f to (f * span).roundToInt().coerceIn(0, span)
            }
        }
        val rank = Rank.of(level)
        val lastFlip = flips.lastOrNull()
        val fillFrame = if (lastFlip != null && t >= lastFlip) {
            XpFillFrame(level, into, span, fraction, Rank.of(level - 1), rank, PbMotion.progress(t, lastFlip.toLong(), PbMotion.Color, PbMotion.Ease), 0f)
        } else {
            XpFillFrame(level, into, span, fraction, rank, rank, 1f, 0f)
        }
        val gained = abs(level, into) - abs(p.from.level, p.from.into)
        val lastBounceStart = flips.lastOrNull { t >= it }
        val bounce = if (lastBounceStart == null) 1f else PbMotion.progress(t, lastBounceStart.toLong(), PbMotion.Bounce)
        val noteAlpha = if (p.note) PbMotion.progress(t, (barEnd + PbMotion.ResultNoteGap).toLong(), PbMotion.Fade, PbMotion.Ease) else 0f
        return ResultFrame(minutes, pushUps, gained.coerceAtLeast(0), fillFrame, bounce, noteAlpha)
    }

    /** Image finale (état posé : « Supprimer les animations », saut au toucher). */
    fun finalFrame(): ResultFrame = frameAt(totalMs.toLong() + 1)
}
