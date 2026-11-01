package com.pushblock.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing

/**
 * Jetons de mouvement de PushBlock (docs/DESIGN.md, « Mouvement — jetons »). Une seule source pour les courbes et les durées nommées ;
 * conçus pour être réutilisés par le futur chantier Mouvement. Les valeurs viennent du code de la maquette de montée de niveau
 * (docs/ref/levelup/maquette_levelup.dc.html), qui fait foi sur la spec écrite.
 */
object PbMotion {
    // ——— Courbes ———

    /** Apparitions et rebonds, avec dépassement : cubic-bezier(0.3, 1.6, 0.5, 1). */
    val Pop: Easing = CubicBezierEasing(0.3f, 1.6f, 0.5f, 1f)

    /** Pop plus doux (dépassement moindre) : titre et entrée d'une nouvelle forme : cubic-bezier(0.3, 1.5, 0.5, 1). */
    val PopSoft: Easing = CubicBezierEasing(0.3f, 1.5f, 0.5f, 1f)

    /** Déplacements : cubic-bezier(0.2, 0.8, 0.2, 1). */
    val Glide: Easing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

    /** Sorties (ease-in CSS) : cubic-bezier(0.42, 0, 1, 1). */
    val In: Easing = CubicBezierEasing(0.42f, 0f, 1f, 1f)

    /** Anneaux, disparitions (ease-out CSS) : cubic-bezier(0, 0, 0.58, 1). */
    val Out: Easing = CubicBezierEasing(0f, 0f, 0.58f, 1f)

    /** Défilement continu. */
    val Linear: Easing = LinearEasing

    /** Fondus et translations sans courbe particulière (ease CSS) : cubic-bezier(0.25, 0.1, 0.25, 1). */
    val Ease: Easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

    /** Va-et-vient (ease-in-out CSS) : tremblement du cadenas : cubic-bezier(0.42, 0, 0.58, 1). */
    val InOut: Easing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

    // ——— Durées nommées (ms) ———

    /** Voile qui apparaît. */
    const val Scrim = 220

    /** Fondu d'opacité (titre, badge). */
    const val Fade = 200

    /** Pop du titre (entrée, puis montée). */
    const val PopTitle = 420

    /** Pop du badge (entrée) et de la nouvelle forme d'un rang. */
    const val PopBadge = 480

    /** Pop de la forme au déverrouillage du rang. */
    const val PopUnlock = 520

    /** Rebond du chiffre à chaque niveau. */
    const val Bounce = 380

    /** Sortie de l'ancienne forme. */
    const val Exit = 360

    /** Anneau d'entrée du badge. */
    const val RingEntry = 900

    /** Anneau « flash » du déverrouillage. */
    const val RingFlash = 700

    /** Changement de couleur (titre, chevrons, anneau, texte, bouton). */
    const val Color = 300

    /** Changement du halo. */
    const val Halo = 400

    /** Forme qui s'éclaircit (verrouillée ↔ déverrouillée). */
    const val ShapeFade = 450

    /** Cadenas : un tremblement complet (en boucle) et son envol. */
    const val Shake = 420
    const val LockGone = 420

    /** Texte de rang qui apparaît. */
    const val RankText = 420

    /** Bouton qui apparaît. */
    const val Cta = 300

    /** Durée d'un cycle de défilement des chevrons. */
    const val ChevronCycle = 1400

    // ——— Évaluation (pure) ———

    /** Avancement 0..1 d'un segment commencé en [start] et long de [duration] ms, à l'instant [t], passé dans [easing] (courbes à dépassement permises). */
    fun progress(t: Long, start: Long, duration: Int, easing: Easing = Linear): Float {
        val p = ((t - start).toFloat() / duration).coerceIn(0f, 1f)
        return easing.transform(p)
    }

    fun lerp(a: Float, b: Float, p: Float): Float = a + (b - a) * p
}
