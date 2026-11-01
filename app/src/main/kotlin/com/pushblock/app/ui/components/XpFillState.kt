package com.pushblock.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.platform.LocalContext
import com.pushblock.app.mouvement.XpFillFrame
import com.pushblock.app.mouvement.XpFillTimeline
import com.pushblock.app.mouvement.XpPos
import com.pushblock.app.xp.XpShownRepository
import com.pushblock.app.xp.XpState
import com.pushblock.app.ui.theme.PbMotion
import com.pushblock.app.xp.XpSurface
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Image courante du remplissage d'XP d'une surface (docs/PLAN_mouvement.md §3.3). La chronologie est pure ([XpFillTimeline]) ; ici une seule
 * horloge d'images la fait avancer.
 *
 * - [surface] non nulle : départ = DERNIÈRE valeur vue sur cette surface (persistée) ; fin de l'animation (ou sortie de l'écran, ou nouveau
 *   gain en cours de route) = valeur vue, écrite et attendue avant d'être publiée. Rien d'enregistré, ou valeur enregistrée au-dessus de
 *   l'actuelle (XP remise à zéro) : valeur posée sans animation.
 * - [surface] nulle (feuille de détail) : départ à 0 dans le niveau actuel à chaque apparition ; rien n'est mémorisé.
 * - [railOf] : position du rail (en lignes) d'un niveau ; sert à faire avancer le rail avec la barre quand le niveau change.
 * « Supprimer les animations » ([LocalMotionEnabled] faux) : valeur finale dès la première composition, mémorisée tout de suite.
 */
@Composable
fun rememberXpFill(surface: XpSurface?, xp: XpState, railOf: (Int) -> Float = { 0f }, hold: Boolean = false): XpFillFrame =
    rememberXpFillAt(surface, XpPos.of(xp), xp.ready, railOf, hold)

/** Avancement 0..1 (courbe [easing]) d'un chiffre ou d'une barre de [durationMs] ms depuis l'apparition ; 1 tout de suite sans animations. */
@Composable
fun rememberTimedProgress(durationMs: Int, easing: androidx.compose.animation.core.Easing = PbMotion.Decelerate, key: Any? = Unit): Float {
    val motion = LocalMotionEnabled.current
    var p by remember(key) { mutableStateOf(if (motion) 0f else 1f) }
    LaunchedEffect(key, motion, durationMs) {
        if (!motion) { p = 1f; return@LaunchedEffect }
        var t0 = -1L
        while (true) {
            val now = withFrameMillis { it }
            if (t0 < 0) t0 = now
            p = PbMotion.progress(now - t0, 0, durationMs, easing)
            if (now - t0 >= durationMs) break
        }
    }
    return p
}

/** Même chose pour une position d'XP donnée (feuilles de détail : [surface] nulle). */
@Composable
fun rememberXpFillAt(surface: XpSurface?, target: XpPos, ready: Boolean, railOf: (Int) -> Float = { 0f }, hold: Boolean = false): XpFillFrame {
    val context = LocalContext.current.applicationContext
    val motion = LocalMotionEnabled.current
    val railTo = railOf(target.level)
    var frame by remember {
        val start = if (surface == null) XpPos(target.level, 0) else XpShownRepository.entry(surface)
        mutableStateOf(
            if (motion && ready) XpFillTimeline(start, target, railOf(start?.level ?: target.level), railTo).frameAt(0) else XpFillFrame.posed(target, railTo),
        )
    }
    var shown by remember { mutableStateOf<XpPos?>(null) }
    var held by remember { mutableStateOf(false) }
    LaunchedEffect(target, railTo, motion, ready, hold) {
        if (!ready) return@LaunchedEffect
        var start = shown ?: if (surface == null) XpPos(target.level, 0) else {
            XpShownRepository.ensureLoaded(context)
            XpShownRepository.entry(surface)
        }
        if (hold) {
            // Un écran (« LEVEL UP ! ») recouvre cette surface : la barre reste FIGÉE à l'ancienne valeur, rien n'est animé ni mémorisé.
            held = true
            frame = XpFillTimeline(start, target, railOf(start?.level ?: target.level), railTo).frameAt(0)
            return@LaunchedEffect
        }
        // L'écran de montée de niveau vient de se fermer : le niveau a déjà été raconté, la barre repart de 0 dans le nouveau rang.
        if (held && start != null && start.level < target.level) start = XpPos(target.level, 0)
        val timeline = XpFillTimeline(start, target, railOf(start?.level ?: target.level), railTo)
        try {
            if (!motion || timeline.totalMs == 0) {
                frame = timeline.frameAt(timeline.totalMs.toLong())
            } else {
                var t0 = -1L
                while (true) {
                    val now = withFrameMillis { it }
                    if (t0 < 0) t0 = now
                    val t = now - t0
                    frame = timeline.frameAt(t)
                    if (t >= timeline.totalMs) break
                }
            }
        } finally {
            val seen = XpPos(frame.level, frame.into)
            shown = seen
            if (surface != null) withContext(NonCancellable) { XpShownRepository.acknowledge(context, surface, seen) }
        }
        held = false
    }
    return frame
}
