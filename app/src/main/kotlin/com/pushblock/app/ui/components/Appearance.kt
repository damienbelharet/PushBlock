package com.pushblock.app.ui.components

import androidx.compose.animation.core.Easing
import androidx.compose.runtime.mutableFloatStateOf
import com.pushblock.app.mouvement.FloatGlide
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.pushblock.app.mouvement.AppearanceGate
import com.pushblock.app.mouvement.GaugeFollow
import com.pushblock.app.mouvement.HomeCascade
import com.pushblock.app.mouvement.RevealTracker
import com.pushblock.app.ui.theme.PbMotion

/**
 * L'apparition de l'Accueil PORTÉE PAR LA SESSION (docs/PLAN_mouvement.md §21) : horloge unique [now] (ms ; −1 = pas encore parti) et suiveur des cartes
 * et pages démarrées ([tracker]). Un seul exemplaire par session (dans `HomeSessionViewModel`) : revenir sur l'Accueil retrouve les cartes déjà parties.
 * [settled] : tout est posé à l'état final (animations coupées, aperçus, écran d'édition).
 */
@Stable
class Appearance internal constructor(val settled: Boolean) {
    val tracker = RevealTracker()
    var now by mutableLongStateOf(-1L)
    /** Zone défilante de l'Accueil (px fenêtre), posée par l'écran ; sert à mesurer la part visible d'une carte. */
    var viewport by mutableStateOf(Rect.Zero)

    fun reveal(slot: Int, offsetMs: Int = 0) = Reveal(this, slot, offsetMs)

    /**
     * On revient sur l'Accueil : ce qui était parti est posé à sa valeur finale (on ne reprend pas une cascade interrompue) ; ce qui n'est jamais parti
     * (jamais visible) jouera à sa première apparition.
     */
    fun finishInProgress() {
        if (now >= 0L) now = maxOf(now, tracker.endMs())
    }

    companion object {
        val Settled = Appearance(true)

        /** Apparition de session (non posée), état de départ. */
        fun session() = Appearance(false)

        /** Apparition figée à l'instant [nowMs] avec toutes les cartes [cards] (et pages [pages]) parties à leur retard de cascade : captures et tests à horloge figée. */
        fun frozen(nowMs: Long, cards: IntRange = 0..9, pages: IntRange = 1..3): Appearance = Appearance(false).also { a ->
            a.now = nowMs
            for (c in cards) a.tracker.reportCard(c, c, true, 0L)
            for (p in pages) a.tracker.reportPage(p, 0L)
        }
    }
}

val LocalAppearance = staticCompositionLocalOf { Appearance.Settled }

/** Retenue de « LEVEL UP ! » : vraie au début d'une apparition où une montée est en attente, tant que le voile n'est pas fermé (jamais ensuite). */
val LocalHeld = staticCompositionLocalOf { false }

/** Dernières valeurs AFFICHÉES par élément, portées par la session (ViewModel de l'activité). null (aperçus, tests) : pas de mémoire, tout part de l'état final. */
interface GaugeMemory {
    fun last(key: String): GaugeShown?
    fun put(key: String, value: GaugeShown)
}

val LocalGaugeMemory = staticCompositionLocalOf<GaugeMemory?> { null }

/**
 * Mémoire de session du supplément VU par appli (5b bis) : fournie MÊME animations coupées (contrairement à [LocalGaugeMemory]), pour qu'un supplément
 * arrivé pendant « Supprimer les animations » soit noté vu et ne soit pas rejoué quand les animations reviennent dans la même session.
 */
val LocalBonusMemory = staticCompositionLocalOf<GaugeMemory?> { null }

/**
 * Opacité de la pastille « +20 min » par appli (clé `bonus:<pkg>`), publiée par la barre de la carte « Temps restant » PENDANT l'arrivée du supplément et lue
 * par la tuile d'appli du carrousel (5b bis, décision du 09/12) : pas d'entrée = pas de pastille.
 */
@Stable
class BonusPills {
    private val alphas = androidx.compose.runtime.mutableStateMapOf<String, Float>()
    fun alpha(key: String): Float = alphas[key] ?: 0f
    internal fun set(key: String, alpha: Float) { if (alpha > 0f) alphas[key] = alpha else alphas.remove(key) }
}

val LocalBonusPills = staticCompositionLocalOf<BonusPills?> { null }

/** Un élément dans une carte : [slot] de sa carte + décalage [offsetMs] dans la carte. Sans apparition ([Settled]) : toujours à l'état final. */
@Stable
class Reveal(private val appearance: Appearance?, val slot: Int, val offsetMs: Int) {
    fun at(extraMs: Int) = Reveal(appearance, slot, offsetMs + extraMs)

    /** Avancement 0..1 (courbe [easing]) de [durationMs] ms, après [delayMs] de plus ; lit l'horloge (l'appelant se recompose à chaque image). */
    @Composable
    fun p(durationMs: Int, easing: Easing = PbMotion.Decelerate, delayMs: Int = 0): Float {
        val a = appearance
        if (a == null || a.settled) return 1f
        return HomeCascade.progress(a.now, a.tracker.startOf(slot), offsetMs + delayMs, durationMs, easing)
    }

    companion object { val Settled = Reveal(null, 0, 0) }
}

/**
 * Fournit l'apparition de session à l'Accueil. À CHAQUE entrée dans la composition (ouverture, onglet, retour d'un sous-écran) : la cascade interrompue est
 * posée à son état final ([Appearance.finishInProgress]) ; si une montée de niveau est en attente ([hold]), tout ce qui va s'animer (la cascade, ou les
 * glissements de valeurs changées) attend la fermeture du voile ([AppearanceGate] : la retenue ne vaut qu'au DÉBUT de l'entrée, une valeur qui change pendant
 * que l'Accueil est déjà visible n'est jamais figée). Pas de rejeu sur `ON_START`. Animations coupées : tout est posé.
 */
@Composable
fun ProvideAppearance(session: Appearance, memory: GaugeMemory, hold: Boolean, content: @Composable (Appearance) -> Unit) {
    val motion = LocalMotionEnabled.current
    val pills = remember { BonusPills() }
    if (!motion) {
        CompositionLocalProvider(
            LocalAppearance provides Appearance.Settled, LocalHeld provides false, LocalGaugeMemory provides null, LocalBonusMemory provides memory,
            LocalBonusPills provides pills,
        ) { content(Appearance.Settled) }
        return
    }
    remember(session) { session.finishInProgress() }
    var released by remember { mutableStateOf(!hold) }
    LaunchedEffect(hold) { released = AppearanceGate.started(released, hold) }
    val startedCount = session.tracker.startedCount
    LaunchedEffect(session, released, startedCount) {
        if (!released) return@LaunchedEffect
        if (session.now < 0L) session.now = 0L
        var base = Long.MIN_VALUE
        while (session.now < session.tracker.endMs()) {
            val frame = withFrameMillis { it }
            if (base == Long.MIN_VALUE) base = frame - session.now
            session.now = frame - base
        }
    }
    CompositionLocalProvider(
        LocalAppearance provides session, LocalHeld provides !released, LocalGaugeMemory provides memory, LocalBonusMemory provides memory, LocalBonusPills provides pills,
    ) { content(session) }
}

/** Relève la part visible de la carte [slot] (rang de cascade [index]) dans la zone défilante et prévient le suiveur. Sans effet quand tout est posé. */
fun Modifier.revealCard(slot: Int, index: Int): Modifier = composed {
    val a = LocalAppearance.current
    if (a.settled) return@composed this
    var bounds by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(a) {
        snapshotFlow { bounds to a.viewport }.collect { (b, v) ->
            if (b != null && v.height > 0f) a.tracker.reportCard(slot, index, HomeCascade.enoughVisible(b.top, b.bottom, v.top, v.bottom), a.now)
        }
    }
    // Cadre COMPLET de la carte (position + taille) : `boundsInWindow()` est rogné par la zone défilante et ferait croire qu'une carte à moitié visible l'est entièrement.
    this.onGloballyPositioned { c -> val p = c.positionInWindow(); bounds = Rect(p.x, p.y, p.x + c.size.width, p.y + c.size.height) }
}

/** Valeur affichée d'un couple barre + chiffre : [fraction] (0..1, barre plafonnée) et [number] (chiffre, jusqu'à la vraie valeur). */
data class GaugeShown(val fraction: Float, val number: Float) {
    fun lerp(to: GaugeShown, q: Float) = GaugeShown(PbMotion.lerp(fraction, to.fraction, q), PbMotion.lerp(number, to.number, q))
}

/**
 * Barre + chiffre d'un élément, pilotés par UN SEUL avancement [p] à la cascade de la session (même durée, même courbe, même image : de 0 — ou, avec
 * [cascadeFromMemory], de la dernière valeur vue si elle est plus BASSE : la flamme — jusqu'à la valeur). Ensuite, aux apparitions suivantes et quand la valeur
 * change écran visible : inchangée = posée ; changée = CET élément seul glisse de la dernière valeur affichée (mémoire de la session, clé [key]) à la nouvelle,
 * en [glideMs] ms, sans cascade ; variation de barre sous 2 % = suivi direct. Retenue de « LEVEL UP ! » ([LocalHeld]) : l'ancienne valeur reste affichée, le
 * glissement part à la fermeture du voile. Sans [key] ou sans mémoire : pas de mémoire (aperçus), tout part de l'état final.
 * [followDirect] faux : jamais de suivi direct sous 2 % (un chiffre seul, sans barre : sa « fraction » est toujours 0, tout changement doit glisser).
 */
@Composable
fun rememberGauge(
    key: String?, fraction: Float, number: Float, p: Float, glideMs: Int = PbMotion.GaugeFill, cascadeFromMemory: Boolean = false,
    followDirect: Boolean = true,
): GaugeShown {
    val motion = LocalMotionEnabled.current
    val memory = LocalGaugeMemory.current
    val held = LocalHeld.current
    val target = GaugeShown(fraction, number)
    val last = if (key != null) memory?.last(key) else null
    val settled = p >= 1f
    // Glissement = FONCTION PURE DU TEMPS ([GaugeGlide] : départ, arrivée, instant de début, durée) ; seul l'instant courant `t` (images) est un état.
    var rest by remember { mutableStateOf(if (settled && last != null) last else target) }
    var glide by remember { mutableStateOf<GaugeGlide?>(null) }
    var t by remember { mutableLongStateOf(0L) }
    LaunchedEffect(fraction, number, settled, held) {
        if (!settled) { rest = target; glide = null; return@LaunchedEffect }
        if (held) return@LaunchedEffect
        val current = glide?.at(t) ?: rest
        if (current == target || !motion || (followDirect && GaugeFollow.direct(current.fraction, fraction))) {
            rest = target
            glide = null
        } else {
            if (key != null) memory?.put(key, target)
            val t0 = withFrameMillis { it }
            val g = GaugeGlide(current, target, t0, glideMs)
            t = t0
            glide = g
            while (!g.done(t)) t = withFrameMillis { it }
            rest = target
            glide = null
        }
        if (key != null) memory?.put(key, target)
    }
    if (!settled) {
        val base = if (cascadeFromMemory && last != null && last.number < number) GaugeShown(0f, last.number) else if (cascadeFromMemory) target else GaugeShown(0f, 0f)
        return base.lerp(target, p)
    }
    return glide?.at(t) ?: rest
}

/**
 * Arrivée d'un supplément du défi libre sur la barre d'une appli (horloge + série, §17.6) : renvoie l'image à dessiner pendant l'animation, null sinon (la barre
 * normale de [rememberGauge] s'affiche). Joue quand le supplément [bonusMs] a AUGMENTÉ depuis le dernier affichage (mémoire de la session, clé [key] : même règle
 * qu'une valeur changée qui glisse seule, donc UNE fois : la mémoire est mise à jour au départ). Jamais pendant la cascade (la première apparition de la session
 * part de 0 sur la limite du jour et retient le supplément vu), retenue sous « LEVEL UP ! » ([LocalHeld] : la barre d'avant reste affichée, départ à la fermeture
 * du voile), rien sans mémoire (« Supprimer les animations », aperçus : état final directement). [shown] = la barre affichée à cette image (la valeur d'avant
 * au moment où le supplément change) ; [dayLimitMs] = limite du jour ; [fraction] / [number] = barre et minutes finales.
 * 5b bis : [animate] faux (appli bloquée ou sous joker) = aucune animation ; la mémoire ([LocalBonusMemory]) note le supplément vu dans TOUS les cas, même
 * animations coupées (pas de rejeu quand elles reviennent dans la session). Pendant l'animation, l'opacité de la pastille est publiée dans [LocalBonusPills]
 * (clé [key]) pour la tuile d'appli ; retirée à la fin ou si la ligne quitte la composition.
 */
@Composable
fun rememberBonusGrowth(
    key: String, bonusMs: Long, dayLimitMs: Long, fraction: Float, number: Float, settled: Boolean, shown: GaugeShown, animate: Boolean = true,
): com.pushblock.app.mouvement.BonusBarFrame? {
    val motion = LocalMotionEnabled.current
    val memory = LocalBonusMemory.current
    val pills = LocalBonusPills.current
    val held = LocalHeld.current
    val play = motion && animate
    // Départ capté À LA COMPOSITION où le supplément change (barre affichée + supplément vu) : affiché tel quel jusqu'au départ de l'animation (image suivante,
    // ou fermeture du voile). Sans cela, la jauge normale pouvait montrer une image la valeur finale (suivi direct quand la barre ne bouge pas, usage nul :
    // « 20 → 25 → 20 → 23… min » vu sur le téléphone le 21/11).
    val seen = memory?.last(key)?.number?.toLong()
    val from = remember(key, bonusMs) { if (play && memory != null && settled && seen != null && bonusMs > seen) shown to seen else null }
    var done by remember(key, bonusMs) { mutableStateOf(false) }
    var growth by remember(key) { mutableStateOf<com.pushblock.app.mouvement.BonusGrowth?>(null) }
    var t by remember(key) { mutableLongStateOf(0L) }
    LaunchedEffect(key, bonusMs, settled, held, play) {
        if (memory == null) return@LaunchedEffect
        if (!play) { memory.put(key, GaugeShown(0f, bonusMs.toFloat())); growth = null; return@LaunchedEffect }
        if (!settled || held) return@LaunchedEffect
        memory.put(key, GaugeShown(0f, bonusMs.toFloat())) // vu : jamais rejoué (même si l'Accueil est quitté pendant l'animation)
        val (start, last) = from ?: run { growth = null; return@LaunchedEffect }
        if (done) return@LaunchedEffect
        try {
            val t0 = withFrameMillis { it }
            val g = com.pushblock.app.mouvement.BonusGrowth(
                start.fraction, start.number, fraction, number, com.pushblock.app.mouvement.BonusGrowth.baseRatio(dayLimitMs, bonusMs - last), t0,
            )
            t = t0
            growth = g
            pills?.set(key, g.at(t0).pill)
            while (!g.done(t)) {
                t = withFrameMillis { it }
                pills?.set(key, g.at(t).pill)
            }
            growth = null
            done = true
        } finally {
            pills?.set(key, 0f)
        }
    }
    if (!play) return null
    growth?.let { return it.at(t) }
    // En attente du départ : la barre d'avant (base pleine, part gagnée nulle).
    return from?.takeIf { !done }?.let { (start, _) -> com.pushblock.app.mouvement.BonusBarFrame(start.fraction, 1f, com.pushblock.app.ui.theme.PbColors.Bonus, start.number) }
}

/** Glissement pur d'un couple barre + chiffre (même fonction [Fill.at] pour les deux : même durée, même courbe, même image). */
class GaugeGlide(val from: GaugeShown, val to: GaugeShown, val start: Long, val durationMs: Int) {
    private val bar = FloatGlide(from.fraction, to.fraction, start, durationMs)
    private val digits = FloatGlide(from.number, to.number, start, durationMs)
    fun at(t: Long) = GaugeShown(bar.at(t), digits.at(t))
    fun done(t: Long) = bar.done(t)
}

/**
 * Avancement du sceau (0 = pilule, 1 = sceau, avec dépassement de la courbe `Pop`) : à la cascade, `Pop` à la FIN du remplissage ([PbMotion.GaugeFill] après le
 * départ) ; ensuite posé, sauf s'il vient d'être atteint depuis le dernier affichage (clé [key]) ou pendant que l'écran est ouvert : même `Pop`, après la retenue de
 * « LEVEL UP ! » éventuelle.
 */
@Composable
fun rememberSeal(key: String?, rewarded: Boolean, reveal: Reveal, afterMs: Int = PbMotion.GaugeFill): Float {
    // [afterMs] : durée du remplissage qui précède le pop (GaugeFill pour une tuile ou un anneau, BarRise pour une barre de graphique).
    val raw = reveal.p(PbMotion.PopBadge, PbMotion.Linear, afterMs)
    val memory = LocalGaugeMemory.current
    val held = LocalHeld.current
    val target = if (rewarded) 1f else 0f
    val live = raw >= 1f
    val last = if (key != null) memory?.last(key)?.fraction else null
    var rest by remember { mutableFloatStateOf(if (live && last != null) last else target) }
    var glide by remember { mutableStateOf<FloatGlide?>(null) }
    var t by remember { mutableLongStateOf(0L) }
    LaunchedEffect(target, live, held) {
        if (!live) { rest = target; glide = null; return@LaunchedEffect }
        if (held) return@LaunchedEffect
        if (key != null) memory?.put(key, GaugeShown(target, 0f))
        val current = glide?.at(t) ?: rest
        if (current == target) {
            rest = target
            glide = null
        } else {
            val t0 = withFrameMillis { it }
            val g = FloatGlide(current, target, t0, PbMotion.PopBadge, PbMotion.Pop)
            t = t0
            glide = g
            while (!g.done(t)) t = withFrameMillis { it }
            rest = target
            glide = null
        }
    }
    return if (!live) (if (rewarded) PbMotion.Pop.transform(raw) else 0f) else glide?.at(t) ?: rest
}
