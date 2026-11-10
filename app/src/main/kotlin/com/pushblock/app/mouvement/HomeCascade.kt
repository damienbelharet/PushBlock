package com.pushblock.app.mouvement

import androidx.compose.animation.core.Easing
import androidx.compose.runtime.mutableStateMapOf
import com.pushblock.app.ui.theme.PbMotion
import kotlin.math.abs

/**
 * Cascade d'apparition de l'Accueil (docs/PLAN_mouvement.md §19) : règles PURES (aucune horloge ici, `t` est toujours donné).
 * Une « carte » = rangée du haut, module principal, « Temps restant », une carte par objectif. La bannière d'alerte et la rangée de boutons
 * n'ont rien à animer : elles ne comptent pas dans l'ordre.
 */
object HomeCascade {
    /** Retard d'une carte visible à l'apparition : [PbMotion.CardStagger] par rang, cumul plafonné à [PbMotion.CardStaggerMax]. */
    fun cardDelay(index: Int): Int = minOf(index.coerceAtLeast(0) * PbMotion.CardStagger, PbMotion.CardStaggerMax)

    /** Rang de chaque carte, de haut en bas ; « Temps restant » absent (aucune appli) : les rangs se resserrent. */
    class Indices(val topRow: Int, val modules: Int, val timeLeft: Int?, val goals: List<Int>)

    fun indices(hasTimeLeft: Boolean, goalCount: Int): Indices {
        var next = 2
        val time = if (hasTimeLeft) next++ else null
        return Indices(0, 1, time, List(goalCount) { next++ })
    }

    /** Numéro de « slot » d'une page du carrousel au-delà de la première (la première appartient à la carte du module). */
    const val PAGE_SLOT = 100
    fun pageSlot(page: Int) = PAGE_SLOT + page

    /**
     * Durée maximale d'un élément après le départ de sa carte : décalage entre éléments + remplissage + pop du sceau + cercles.
     * Sert à arrêter l'horloge quand plus rien n'est en cours.
     */
    const val SpanMs = PbMotion.StaggerMax + PbMotion.GaugeFill + PbMotion.PopBadge + PbMotion.CircleStep * 3 + PbMotion.Color

    /**
     * Une carte (de [top] à [bottom], en px fenêtre) est « assez visible » dans la zone défilante [viewTop]..[viewBottom] quand au moins
     * [PbMotion.RevealVisible] d'elle est dedans (une carte plus haute que la zone : la moitié de la zone).
     */
    fun enoughVisible(top: Float, bottom: Float, viewTop: Float, viewBottom: Float): Boolean {
        val h = bottom - top
        val vh = viewBottom - viewTop
        if (h <= 0f || vh <= 0f) return false
        val shown = (minOf(bottom, viewBottom) - maxOf(top, viewTop)).coerceAtLeast(0f)
        return shown >= PbMotion.RevealVisible * minOf(h, vh) - 0.5f
    }

    /** Avancement 0..1 d'un élément : 0 tant que sa carte n'est pas partie (ou que l'apparition est retenue), puis [PbMotion.progress]. */
    fun progress(now: Long, cardStart: Long?, offsetMs: Int, duration: Int, easing: Easing): Float =
        if (cardStart == null || now < 0L) 0f else PbMotion.progress(now, cardStart + offsetMs, duration, easing)

    /** Décalage du [i]-ième élément d'une carte (ordre de lecture) : [PbMotion.Stagger] chacun, cumul plafonné à [PbMotion.StaggerMax]. */
    fun staggerOffset(i: Int): Int = minOf(i.coerceAtLeast(0) * PbMotion.Stagger, PbMotion.StaggerMax)
}

/**
 * Qui est parti et quand, pendant UNE apparition (une nouvelle apparition = un nouveau suiveur). Les départs sont donnés en ms de l'horloge de l'apparition.
 * - Carte visible dès son premier relevé : part à son retard de cascade.
 * - Carte hors écran au premier relevé : part à l'instant où elle devient visible à ≥ 50 % pour la première fois, SANS retard de cascade.
 * - Une carte qui est partie ne repart jamais dans la même apparition (un nouveau défilement ne la rejoue pas).
 * - Page du carrousel (au-delà de la première) : part la première fois qu'elle s'affiche, sans cascade ; revenir dessus ne la rejoue pas.
 */
class RevealTracker {
    private val starts = mutableStateMapOf<Int, Long>()
    private val reported = HashSet<Int>()

    fun startOf(slot: Int): Long? = starts[slot]
    val startedCount: Int get() = starts.size

    fun reportCard(slot: Int, index: Int, visible: Boolean, nowMs: Long) {
        if (slot in starts) return
        val first = reported.add(slot)
        if (visible) starts[slot] = if (first) HomeCascade.cardDelay(index).toLong() else nowMs.coerceAtLeast(0L)
    }

    fun reportPage(page: Int, nowMs: Long) {
        if (page <= 0) return
        val slot = HomeCascade.pageSlot(page)
        if (slot !in starts) starts[slot] = nowMs.coerceAtLeast(0L)
    }

    /** Fin de tout ce qui est parti (0 s'il n'est rien parti) : l'horloge peut s'arrêter. */
    fun endMs(): Long = (starts.values.maxOrNull() ?: -HomeCascade.SpanMs.toLong()) + HomeCascade.SpanMs
}

/**
 * Retenue de « LEVEL UP ! » : elle vaut au DÉBUT de TOUTE entrée sur l'Accueil où une montée est en attente, pour tout ce qui va s'animer (la cascade de la
 * session ou les glissements de valeurs changées) ; une fois levée pour cette entrée, une montée qui devient en attente écran visible ne fige jamais une valeur.
 */
object AppearanceGate {
    fun started(alreadyStarted: Boolean, hold: Boolean): Boolean = alreadyStarted || !hold
}

/** Valeur suivie quand elle change écran visible (barre + chiffre ensemble) : variation de barre sous [PbMotion.FollowDirect] = direct, sinon animation. */
object GaugeFollow {
    fun direct(shownFraction: Float, targetFraction: Float): Boolean = abs(targetFraction - shownFraction) < PbMotion.FollowDirect
}
