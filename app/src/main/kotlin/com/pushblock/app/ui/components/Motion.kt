package com.pushblock.app.ui.components

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch

/**
 * Animations autorisées ? Faux quand « Supprimer les animations » est activé (`ANIMATOR_DURATION_SCALE` = 0) : plus aucune animation,
 * les valeurs sont posées directement. Injectable : l'application fournit la valeur du système (voir [rememberSystemMotionEnabled]), les tests
 * fournissent la leur.
 */
val LocalMotionEnabled = compositionLocalOf { true }

object MotionSettings {
    /** Échelle de durée 0 = animations supprimées. */
    fun enabled(durationScale: Float): Boolean = durationScale > 0f

    /** Échelle de durée des animations du système (1 par défaut si le réglage est illisible). */
    fun durationScale(context: Context): Float =
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f)
}

/** Valeur du système, relue à chaque retour au premier plan (le réglage se change hors de l'appli). */
@Composable
fun rememberSystemMotionEnabled(): Boolean {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(MotionSettings.enabled(MotionSettings.durationScale(context))) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) enabled = MotionSettings.enabled(MotionSettings.durationScale(context))
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return enabled
}

/** Courbe emphasized decelerate de M3 (entrée d'un remplissage). */
val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
const val XP_FILL_MILLIS = 900

/** Dernière valeur affichée d'une barre d'XP (durée de vie du processus) : le remplissage part de là, pas de zéro, quand le niveau n'a pas changé. */
class ShownXpMemory {
    var level = 0
    var fraction = 0f
}

val ProcessShownXp = ShownXpMemory()

/** Idem pour la barre du badge de niveau de l'Accueil. */
val ProcessShownHomeXp = ShownXpMemory()

/**
 * Part de barre d'XP à dessiner : anime depuis la valeur précédemment affichée vers [target] (depuis 0 la première fois ou après un changement de
 * niveau), ou la pose directement quand les animations sont coupées. Une seule valeur pour l'en-tête et l'anneau du niveau courant.
 */
@Composable
fun rememberShownFraction(target: Float, level: Int, memory: ShownXpMemory = ProcessShownXp): Float {
    val motion = LocalMotionEnabled.current
    val anim = remember { Animatable(if (motion) (if (memory.level == level) memory.fraction else 0f) else target) }
    LaunchedEffect(target, level, motion) {
        if (!motion) {
            anim.snapTo(target)
        } else {
            if (target < anim.value) anim.snapTo(0f)
            anim.animateTo(target, tween(XP_FILL_MILLIS, easing = EmphasizedDecelerate))
        }
        memory.level = level
        memory.fraction = target
    }
    return anim.value
}

/** Dernière position affichée du remplissage du rail (durée de vie du processus). */
val ProcessShownRail = ShownXpMemory()

/**
 * Échelle du repère du joueur : arrivée avec un léger rebond (ressort, 0,6 → 1), puis respiration lente en boucle (1 ↔ 1,05). Posée à 1 quand les
 * animations sont coupées (aucune boucle ne tourne alors).
 */
@Composable
fun rememberMarkerScale(motion: Boolean = LocalMotionEnabled.current): Float {
    val arrival = remember { Animatable(if (motion) 0.6f else 1f) }
    LaunchedEffect(motion) {
        if (motion) {
            arrival.snapTo(0.6f)
            arrival.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessLow))
        } else {
            arrival.snapTo(1f)
        }
    }
    val breath = if (motion) {
        rememberInfiniteTransition(label = "marker").animateFloat(
            1f, 1.05f, infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breath",
        ).value
    } else 1f
    return arrival.value * breath
}

/** Valeurs de départ / d'arrivée du mouvement des arènes (pur, testé). */
object ArenaMotion {
    const val ZOOM_FROM = 0.9f
    const val DIM = 0.38f
    const val ZOOM_MILLIS = 300
    const val HALO_MILLIS = 400
    const val REVEAL_MILLIS = 700

    fun zoomStart(motion: Boolean) = if (motion) ZOOM_FROM else 1f
    fun haloStart(motion: Boolean) = if (motion) 0f else 1f

    /** Opacité de départ de la forme d'une arène atteinte : atténuée si elle n'a jamais été vue pleine (et animations permises), sinon pleine. */
    fun revealStart(unseen: Boolean, motion: Boolean) = if (unseen && motion) DIM else 1f
}

/** État animé d'une arène : zoom de la forme, opacité du halo, opacité de la forme atteinte (atténuée → pleine, une seule fois). */
class ArenaAnim(val zoom: Float, val halo: Float, val reveal: Float)

/**
 * Entrée d'une arène à l'écran : la forme zoome (0,9 → 1) et le halo apparaît en fondu ; si l'arène atteinte n'a jamais été vue pleine
 * ([unseen]), la forme passe d'atténuée à pleine, avec [onRevealed] (haptique, marquage « vue ») à la fin. Sans animations : états finaux posés,
 * [onRevealed] appelé tout de suite.
 */
@Composable
fun rememberArenaAnim(unseen: Boolean, onRevealed: () -> Unit, motion: Boolean = LocalMotionEnabled.current): ArenaAnim {
    val zoom = remember { Animatable(ArenaMotion.zoomStart(motion)) }
    val halo = remember { Animatable(ArenaMotion.haloStart(motion)) }
    val reveal = remember { Animatable(ArenaMotion.revealStart(unseen, motion)) }
    LaunchedEffect(motion) {
        if (!motion) {
            zoom.snapTo(1f)
            halo.snapTo(1f)
        } else {
            launch { zoom.animateTo(1f, tween(ArenaMotion.ZOOM_MILLIS, easing = EmphasizedDecelerate)) }
            halo.animateTo(1f, tween(ArenaMotion.HALO_MILLIS))
        }
    }
    LaunchedEffect(unseen, motion) {
        if (!unseen) return@LaunchedEffect
        if (motion) {
            reveal.snapTo(ArenaMotion.DIM)
            reveal.animateTo(1f, tween(ArenaMotion.REVEAL_MILLIS, delayMillis = 250, easing = FastOutSlowInEasing))
        } else {
            reveal.snapTo(1f)
        }
        onRevealed()
    }
    return ArenaAnim(zoom.value, halo.value, reveal.value)
}

/** Tremblement horizontal d'une ligne verrouillée touchée : 3 oscillations qui s'amortissent en ~300 ms (pur, testé). */
object ShakeMotion {
    const val MILLIS = 300
    const val OSCILLATIONS = 3
    const val AMPLITUDE_DP = 6f

    /** Décalage (dp) à l'avancement [t] (0..1) : nul au début et à la fin. */
    fun offsetDp(t: Float): Float =
        if (t <= 0f || t >= 1f) 0f else AMPLITUDE_DP * kotlin.math.sin(2.0 * Math.PI * OSCILLATIONS * t).toFloat() * (1f - t)
}

/** Joue le tremblement sur [anim] (0 → 1) ; ne fait rien (état final) quand les animations sont coupées. */
suspend fun Animatable<Float, androidx.compose.animation.core.AnimationVector1D>.shake(motion: Boolean) {
    if (!motion) {
        snapTo(0f)
        return
    }
    snapTo(0f)
    animateTo(1f, tween(ShakeMotion.MILLIS, easing = androidx.compose.animation.core.LinearEasing))
    snapTo(0f)
}
