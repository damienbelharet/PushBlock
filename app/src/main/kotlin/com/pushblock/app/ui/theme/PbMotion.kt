package com.pushblock.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.animation.core.VisibilityThreshold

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

    /** Courbe standard de Material (FastOutSlowIn) : cubic-bezier(0.4, 0, 0.2, 1). Celle que Compose applique par défaut à un `tween`. */
    val Standard: Easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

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

    // ——— Chantier Mouvement : remplissages, chiffres, barres (docs/PLAN_mouvement.md §6, valeurs validées le 01/11/2026) ———

    /** Remplissage d'une barre ou d'un rail : cubic-bezier(0.05, 0.7, 0.1, 1) (« emphasized decelerate » de M3). */
    val Decelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /** Barre d'XP : de la dernière valeur vue à la nouvelle. */
    const val XpFill = 900

    /** Durée minimale de la première partie d'un remplissage qui change de niveau (barre presque pleine au départ). */
    const val XpFillMin = 300

    /** Pause barre pleine entre la fin d'un niveau et le départ du suivant à 0. */
    const val XpWrap = 450

    /**
     * Un tour de niveau intermédiaire de l'écran de fin (barre pleine d'un niveau) et la pause barre pleine qui suit chaque bascule intermédiaire.
     * Plusieurs niveaux : chaque tour dure min(durée normale, [XpTurnsBudget] / nombre de tours) ; le dernier tour garde sa durée normale.
     */
    const val XpLevelTurn = 620
    const val XpTurnPause = 150

    /** Budget (ms) partagé par tous les tours qui précèdent le dernier : la durée totale croît avec le nombre de niveaux puis se plafonne. */
    const val XpTurnsBudget = 3000

    /** Écran de fin du défi libre : délai avant les « +5 min », départ des pompes / de la barre / des XP, délai avant les mentions (fondu [Fade]). */
    const val ResultLead = 200
    const val ResultStart = 400
    const val ResultNoteGap = 100

    /** Anneaux, jauges et barres de métrique (départ à 0). */
    const val GaugeFill = 800

    /** Chiffres qui défilent : XP, et autres compteurs. */
    const val CountXp = 900
    const val CountUp = 700

    /** Barres de graphiques et d'objectifs : montée, puis décalage entre barres (plafonné à [StaggerMax] au total). */
    const val BarRise = 500
    const val Stagger = 30
    const val StaggerMax = 300

    /** Rail du Parcours : par ligne parcourue, borné entre un minimum et un maximum. */
    const val RailFillPerRow = 40
    const val RailFillMin = 600
    const val RailFillMax = 1400

    /** Cascade de l'Accueil : décalage entre cartes (cumul plafonné) ; part visible d'une carte hors écran pour qu'elle parte ; pas entre les cercles 1-2-3. */
    const val CardStagger = 60
    const val CardStaggerMax = 360
    const val RevealVisible = 0.5f
    const val CircleStep = 120

    /** Variation de barre (part de 0..1) en dessous de laquelle une valeur qui change écran visible est suivie directement, sans animation. */
    const val FollowDirect = 0.02f

    /**
     * Barre d'une appli dont le supplément du défi libre vient d'augmenter (horloge + série, §17.6) : la base se resserre en [GaugeFill] ([Decelerate]) pendant
     * que la part gagnée apparaît en teal à droite, le teal reste [BonusHold] ms, puis fondu teal → piste en [BonusFade] ms ([Standard]).
     */
    const val BonusHold = 400
    const val BonusFade = 600

    /** Anneau du défi en direct : 250 ms, courbe [Standard] (FastOutSlowIn : la courbe d'origine du code, pas le `Out` du plan §6, décision Q4 du 11/11/2026). */
    const val RingStep = 250
    val RingSpec: TweenSpec<Float> = tween(RingStep, easing = Standard)

    // ——— Migration de la phase 5b (docs/PLAN_mouvement.md §25.3) : valeurs INCHANGÉES, reprises du code d'origine ———

    /** Repère du joueur : arrivée en ressort (amortissement 0,4, raideur basse, départ à [MarkerFrom]) puis respiration 1 ↔ [MarkerBreathTo] (1 200 ms, [Standard], aller-retour). */
    val MarkerSpring: SpringSpec<Float> = spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessLow)
    const val MarkerFrom = 0.6f
    const val MarkerBreathTo = 1.05f
    const val MarkerBreath = 1200
    val MarkerBreathSpec: InfiniteRepeatableSpec<Float> = infiniteRepeatable(tween(MarkerBreath, easing = Standard), RepeatMode.Reverse)

    /** Arène : zoom de la forme ([Decelerate]), halo ([Standard]), révélation de la forme atteinte (délai [ArenaRevealDelay], [Standard]). */
    const val ArenaZoom = 300
    const val ArenaHalo = 400
    const val ArenaReveal = 700
    const val ArenaRevealDelay = 250
    val ArenaZoomSpec: TweenSpec<Float> = tween(ArenaZoom, easing = Decelerate)
    val ArenaHaloSpec: TweenSpec<Float> = tween(ArenaHalo, easing = Standard)
    val ArenaRevealSpec: TweenSpec<Float> = tween(ArenaReveal, delayMillis = ArenaRevealDelay, easing = Standard)

    /** Tremblement d'une ligne verrouillée touchée (linéaire) ; autre usage que [Shake], le cadenas de LEVEL UP. */
    const val RowShake = 300
    val RowShakeSpec: TweenSpec<Float> = tween(RowShake, easing = Linear)

    /**
     * Ressorts par défaut de Compose, nommés et passés explicitement (valeur identique au défaut ; un test les compare à leur valeur littérale pour que
     * tout changement d'une montée de version de Compose casse bruyamment) : couleurs de la tuile, point de pagination (remplace l'ancien jeton `Dot`, Q5).
     */
    val ColorSpring: SpringSpec<androidx.compose.ui.graphics.Color> = spring()
    val DpSpring: SpringSpec<Dp> = spring(visibilityThreshold = Dp.VisibilityThreshold)

    /**
     * Transitions d'écran (onglets, onboarding) : ressorts `StiffnessMediumLow` (défauts de Compose pour glissement, fondu, taille). Défilement animé d'une page :
     * `spring()` de Compose (raideur `StiffnessMedium`) : la preuve pixel du 14/11/2026 a montré que le défaut de `animateScrollToPage` n'est PAS `StiffnessMediumLow`.
     */
    val SlideSpring: SpringSpec<IntOffset> = spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset.VisibilityThreshold)
    val FadeSpring: SpringSpec<Float> = spring(stiffness = Spring.StiffnessMediumLow)
    val SizeSpring: SpringSpec<IntSize> = spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntSize.VisibilityThreshold)
    val PageScroll: SpringSpec<Float> = spring()

    /** Rebond d'une médaille de badge (un palier jamais vu) : ressort, amortissement 0,35, raideur basse ; départ à [BadgeBounceFrom]. */
    val BadgeBounceSpring: SpringSpec<Float> = spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessLow)
    const val BadgeBounceFrom = 0.82f

    // ——— Évaluation (pure) ———

    /** Avancement 0..1 d'un segment commencé en [start] et long de [duration] ms, à l'instant [t], passé dans [easing] (courbes à dépassement permises). */
    fun progress(t: Long, start: Long, duration: Int, easing: Easing = Linear): Float {
        val p = ((t - start).toFloat() / duration).coerceIn(0f, 1f)
        return easing.transform(p)
    }

    fun lerp(a: Float, b: Float, p: Float): Float = a + (b - a) * p
}
