package com.pushblock.app.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.pushblock.app.levelup.LevelUpFrame
import com.pushblock.app.levelup.LevelUpFrames
import com.pushblock.app.levelup.LevelUpHapticPlan
import com.pushblock.app.levelup.LevelUpHaptics
import com.pushblock.app.levelup.LevelUpLayout
import com.pushblock.app.levelup.LevelUpText
import com.pushblock.app.levelup.LevelUpTimeline
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.RankBadge
import com.pushblock.app.ui.components.RankShapes
import com.pushblock.app.ui.components.rankBrush
import com.pushblock.app.ui.components.rankColor
import com.pushblock.app.xp.Rank
import com.pushblock.app.xp.RankColors

/** Couleurs et polices de l'écran de montée de niveau (valeurs du code de la maquette). */
object LevelUpStyle {
    val ScrimColor = Color(0xFF080809)
    const val SCRIM_ALPHA = 0.82f
    val NumberInk = Color(0xFF141617)
    val OnAccent = Color(0xFF131314)
    val RankName = Color(0xFFE2E2E2)
    val LockTint = Color(0xFFEDEDED)

    /** Couleur « de base » du prisme (anneau, halo, cadenas, texte) : #CDB4FF, comme `base()` de la maquette. */
    val PrismBase = Color(0xFFCDB4FF)
    private val Prism = RankColors.PRISM.map { Color(it) }

    fun base(rank: Rank): Color = if (rank.isPrism) PrismBase else rankColor(rank)
    fun stop(rank: Rank, k: Int): Color = if (rank.isPrism) Prism[k % 4] else rankColor(rank)

    /** Couleur d'accent unie (anneau, phrase…) à l'instant du cadre : fondu de l'ancien vers le nouveau rang. */
    fun accent(f: LevelUpFrame): Color = lerp(base(f.colorFrom), base(f.colorTo), f.colorMix)
    fun halo(f: LevelUpFrame): Color = lerp(base(f.colorFrom), base(f.colorTo), f.haloColorMix)
    fun accentStop(f: LevelUpFrame, k: Int): Color = lerp(stop(f.colorFrom, k), stop(f.colorTo, k), f.colorMix)

    /** Remplissage d'accent : uni, ou dégradé à 4 arrêts régulièrement espacés dès qu'un prisme est en jeu (« UP », bouton). */
    fun accentBrush(f: LevelUpFrame): Brush =
        if (!f.colorFrom.isPrism && !f.colorTo.isPrism) SolidColor(accent(f)) else Brush.horizontalGradient(List(4) { accentStop(f, it) })

    fun rankBrush(rank: Rank): Brush = if (rank.isPrism) Brush.horizontalGradient(Prism) else SolidColor(rankColor(rank))
}

private const val LOCK_PATH =
    "M7 10V7a5 5 0 0 1 10 0v3h1a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1v-9a1 1 0 0 1 1-1h1zm2 0h6V7a3 3 0 0 0-6 0v3zm3 4a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3z"

/**
 * Écran de montée de niveau avec son horloge : joue [from] → [to] par-dessus l'écran en cours. Un appui (ou « Supprimer les animations »)
 * donne directement l'état final ; le geste retour = « Continuer ». Les chevrons continuent de défiler tant que l'écran est affiché.
 */
@Composable
fun LevelUpScreen(
    from: Int, to: Int, onContinue: () -> Unit, modifier: Modifier = Modifier,
    haptics: LevelUpHaptics = rememberLevelUpHaptics(),
    /** Appelé une seule fois quand l'état final est atteint (fin de l'animation, appui, ou sans animations) : l'hôte y marque le niveau « vu ». */
    onFinal: () -> Unit = {},
) {
    val tl = remember(from, to) { LevelUpTimeline(from, to) }
    val motion = LocalMotionEnabled.current
    var t by remember(tl, motion) { mutableLongStateOf(if (motion) 0L else LevelUpFrames.FINAL_MS) }
    var chevronMs by remember(tl, motion) { mutableLongStateOf(0L) }
    val reported = remember(tl, motion) { java.util.concurrent.atomic.AtomicBoolean(false) }
    val currentHaptics by rememberUpdatedState(haptics)
    val currentOnFinal by rememberUpdatedState(onFinal)
    fun reportFinal() { if (reported.compareAndSet(false, true)) currentOnFinal() }
    LaunchedEffect(tl, motion) {
        if (!motion) {
            // Sans animations : état final tout de suite, une seule vibration.
            LevelUpHapticPlan.play(currentHaptics, LevelUpHapticPlan.withoutAnimation(tl))
            reportFinal()
            return@LaunchedEffect
        }
        val start = androidx.compose.runtime.withFrameNanos { it }
        var lastMs = -1L
        while (true) {
            val now = androidx.compose.runtime.withFrameNanos { it }
            val ms = (now - start) / 1_000_000L
            chevronMs = ms
            if (t < tl.endMs) { // pas encore à la fin ni sauté
                LevelUpHapticPlan.due(tl, lastMs, ms).forEach { LevelUpHapticPlan.play(currentHaptics, it) }
                t = ms.coerceAtMost(tl.endMs)
                if (t >= tl.endMs) reportFinal()
            }
            lastMs = ms
        }
    }
    BackHandler { onContinue() }
    LevelUpContent(
        tl, t, onContinue, onSkip = { if (t < tl.endMs) { t = LevelUpFrames.FINAL_MS; reportFinal() } }, modifier,
        chevronShiftDp = if (motion) ({ chevronShift(tl, chevronMs) }) else ({ 0f }),
    )
}

/** Vibrations réelles : légère = `ContextClick`, forte = `LongPress` (elles respectent le réglage système des retours haptiques). */
@Composable
fun rememberLevelUpHaptics(): LevelUpHaptics {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    return remember(haptic) {
        object : LevelUpHaptics {
            override fun light() = haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.ContextClick)
            override fun strong() = haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        }
    }
}

/** Décalage des chevrons à l'instant [ms] (sans coupure : modulo la période du motif). */
private fun chevronShift(tl: LevelUpTimeline, ms: Long): Float {
    if (ms < LevelUpTimeline.TITLE_TOP_AT) return 0f
    val period = LevelUpFrame.chevronPeriodDp(tl.colorRankAt(ms).isPrism)
    return ((ms - LevelUpTimeline.TITLE_TOP_AT) / 1000f * LevelUpFrame.CHEVRON_SPEED_DP_PER_S) % period
}

/**
 * Dessin pur d'un instant [tMs] de la montée (sans horloge) : c'est ce que les captures et les tests figent. [chevronShiftDp] = décalage des
 * chevrons lu au dessin (null : celui du cadre).
 */
@Composable
fun LevelUpContent(
    tl: LevelUpTimeline,
    tMs: Long,
    onContinue: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
    chevronShiftDp: (() -> Float)? = null,
) {
    BoxWithConstraints(
        // Annonce TalkBack à l'apparition (région vivante) : niveau atteint et, si le rang change, nouveau rang et sa rareté.
        modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onSkip() } }
            .semantics { liveRegion = LiveRegionMode.Assertive; contentDescription = LevelUpText.announcement(tl.from, tl.to) }
            .testTag("lu_announce"),
    ) {
        val density = LocalDensity.current
        val frame = LevelUpFrames.at(tl, tMs, maxHeight.value)
        val shift = chevronShiftDp ?: { frame.chevronShiftDp }
        val ctaBrush = LevelUpStyle.accentBrush(frame)
        val textRank = frame.colorTo
        val scrimColor = LevelUpStyle.ScrimColor.copy(alpha = LevelUpStyle.SCRIM_ALPHA * frame.scrimAlpha)

        // Titre : une seule ligne, taille ramenée pour tenir dans la largeur moins 24 dp de chaque côté.
        val measurer = rememberTextMeasurer()
        val baseTitlePx = with(density) { 46.sp.toPx() }
        val titleFamily = com.pushblock.app.ui.theme.LevelUpTitleFont
        val availPx = with(density) { (maxWidth - (LevelUpLayout.SIDE_MARGIN * 2).dp).toPx() }
        val titleFit = remember(availPx, baseTitlePx) {
            val style = TextStyle(fontFamily = titleFamily, fontSize = with(density) { baseTitlePx.toSp() }, letterSpacing = 0.16.em)
            val natural = measurer.measure("LEVEL UP !", style, softWrap = false, maxLines = 1).size.width.toFloat()
            if (natural <= availPx) 1f else availPx / natural
        }
        val titleStyle = TextStyle(fontFamily = titleFamily, fontSize = with(density) { (baseTitlePx * titleFit).toSp() }, letterSpacing = 0.16.em, color = Color.White)

        // « UP » : couleur du rang (fondue), ou dégradé du prisme dès qu'il est en jeu.
        val upStyle = if (frame.colorFrom.isPrism || frame.colorTo.isPrism) titleStyle.copy(brush = LevelUpStyle.accentBrush(frame))
        else titleStyle.copy(color = LevelUpStyle.accent(frame))

        Layout(
            modifier = Modifier.fillMaxSize().background(scrimColor),
            content = {
                Chevrons(Modifier.layoutId("bandTop"), frame, rightward = true, shift)
                Chevrons(Modifier.layoutId("bandBottom"), frame, rightward = false, shift)
                Row(
                    // testTag APRÈS graphicsLayer : les bornes sémantiques incluent l'échelle et la translation du titre.
                    Modifier.layoutId("title").graphicsLayer {
                        alpha = frame.titleAlpha; scaleX = frame.titleScale; scaleY = frame.titleScale
                        // La montée du titre : le repère de la spec (150 dp à l'arrivée) est compressé comme le reste.
                        translationY = (frame.titleTopDp - LevelUpLayout.TITLE_TOP) * density.density
                    }.testTag("lu_title"),
                ) {
                    // maxLines = 1 et une largeur très grande (voir plus bas) : jamais de retour à la ligne, jamais de coupure.
                    Text("LEVEL ", style = titleStyle, maxLines = 1)
                    Text("UP", style = upStyle, maxLines = 1)
                    Text(" !", style = titleStyle, maxLines = 1)
                }
                LevelUpBadge(Modifier.layoutId("badge"), frame)
                if (tl.rankChanged) RankText(Modifier.layoutId("rank"), frame, textRank)
                Box56(Modifier.layoutId("cta"), frame, ctaBrush, onContinue)
            },
        ) { measurables, constraints ->
            val w = constraints.maxWidth
            val h = constraints.maxHeight
            fun px(dp: Float) = (dp * density.density)
            fun find(id: String) = measurables.firstOrNull { it.layoutId == id }
            val rankPlaceable = find("rank")?.measure(Constraints(maxWidth = (w - 2 * px(LevelUpLayout.SIDE_MARGIN)).toInt().coerceAtLeast(0)))
            val place = LevelUpLayout.compute(h / density.density, (rankPlaceable?.height ?: 0) / density.density)
            val band = Constraints.fixed(w, px(LevelUpLayout.BAND_HEIGHT).toInt())
            val bandTop = find("bandTop")!!.measure(band)
            val bandBottom = find("bandBottom")!!.measure(band)
            // Largeur finie mais très grande : une ligne qui ne se replie jamais (une largeur infinie fausserait `hasVisualOverflow`).
            val title = find("title")!!.measure(Constraints(maxWidth = w * 4))
            val badgeSize = px(place.badgeSizeDp).toInt()
            val badge = find("badge")!!.measure(Constraints.fixed(badgeSize, badgeSize))
            val cta = find("cta")!!.measure(Constraints.fixed((w - 2 * px(LevelUpLayout.SIDE_MARGIN)).toInt(), px(LevelUpLayout.CTA_HEIGHT).toInt()))
            layout(w, h) {
                bandTop.place(0, px(place.bandTopDp).toInt())
                bandBottom.place(0, px(place.bandBottomDp).toInt())
                title.place((w - title.width) / 2, px(place.titleTopDp).toInt())
                badge.place((w - badgeSize) / 2, px(place.badgeTopDp).toInt())
                rankPlaceable?.place(((w - rankPlaceable.width) / 2), px(place.rankTextTopDp).toInt())
                cta.place(px(LevelUpLayout.SIDE_MARGIN).toInt(), px(place.ctaTopDp).toInt())
            }
        }
    }
}

/** Une bande de chevrons (26 dp de haut) : défilement vers la droite (haut) ou vers la gauche (bas), sans coupure. */
@Composable
private fun Chevrons(modifier: Modifier, frame: LevelUpFrame, rightward: Boolean, shift: () -> Float) {
    Canvas(modifier.fillMaxSize().testTag(if (rightward) "lu_band_top" else "lu_band_bottom")) {
        val d = density
        val pitch = LevelUpFrame.CHEVRON_PITCH_DP * d
        val s = shift() * d
        val count = (size.width / pitch).toInt() + 10
        for (i in -5 until count) {
            val x = if (rightward) i * pitch + s else i * pitch - s
            val color = LevelUpStyle.accentStop(frame, Math.floorMod(i, 4)).copy(alpha = frame.bandAlpha)
            translate(left = x) {
                val p = Path()
                if (rightward) {
                    p.moveTo(0f, 0f); p.lineTo(15f * d, 0f); p.lineTo(28f * d, 13f * d); p.lineTo(15f * d, 26f * d); p.lineTo(0f, 26f * d); p.lineTo(13f * d, 13f * d)
                } else {
                    p.moveTo(30f * d, 0f); p.lineTo(15f * d, 0f); p.lineTo(2f * d, 13f * d); p.lineTo(15f * d, 26f * d); p.lineTo(30f * d, 26f * d); p.lineTo(17f * d, 13f * d)
                }
                p.close()
                drawPath(p, color, style = Fill)
            }
        }
    }
}

/** Badge : halo, anneaux, puis le bloc forme + chiffre + cadenas (la vraie forme du rang). */
@Composable
internal fun LevelUpBadge(modifier: Modifier, frame: LevelUpFrame) {
    BoxWithConstraints(modifier) {
        val size = maxWidth
        val density = LocalDensity.current
        val k = size.value / LevelUpLayout.BADGE_SIZE
        val rank = frame.shapeRank
        val lockPath = remember { PathParser().parsePathString(LOCK_PATH).toPath() }
        val accent = LevelUpStyle.accent(frame)
        val halo = LevelUpStyle.halo(frame)
        // Halo et anneaux : dessinés ici (ils débordent du badge), avec l'échelle et l'opacité d'entrée du badge.
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(this.size.width / 2, this.size.height / 2)
            scale(frame.badgeScale, pivot = c) {
                val fade = frame.badgeAlpha
                val haloR = LevelUpLayout.haloFadeRadiusDp(size.value) * density.density
                drawCircle(
                    Brush.radialGradient(listOf(halo.copy(alpha = frame.haloAlpha * fade), halo.copy(alpha = 0f)), center = c, radius = haloR),
                    radius = haloR, center = c,
                )
                fun ring(scaleBy: Float, alpha: Float) {
                    if (alpha <= 0f) return
                    val stroke = 3f * density.density * k * scaleBy
                    drawCircle(accent.copy(alpha = alpha * fade), radius = this.size.width / 2 * scaleBy - stroke / 2, center = c, style = Stroke(stroke))
                }
                ring(frame.ringEntryScale, frame.ringEntryAlpha)
                ring(frame.ringFlashScale, frame.ringFlashAlpha)
            }
        }
        val crown = rank == Rank.GIGACHAD
        val digits = frame.numberLevel.toString().length
        val numberFamily = com.pushblock.app.ui.theme.LevelUpNumberFont
        val numberSize = with(density) {
            val wanted = (if (digits >= 3 || crown) 54.sp else 66.sp).toPx()
            // Même règle que le badge de l'Accueil : plafond relatif à la forme (couronne : bande basse ; 3 chiffres : plus serré).
            val cap = size.toPx() * (if (digits >= 3) 0.36f else if (crown) 0.38f else 0.5f)
            minOf(wanted, cap).toSp()
        }
        val group = Modifier.fillMaxSize().graphicsLayer {
            val s = frame.badgeScale * frame.shapeScale
            scaleX = s; scaleY = s; rotationZ = frame.shapeRotationDeg
            alpha = (frame.shapeAlpha * frame.badgeAlpha).coerceIn(0f, 1f)
        }
        // Forme, chiffre, halo, anneaux et cadenas sont décoratifs : l'annonce porte tout (TalkBack ne les lit pas).
        androidx.compose.foundation.layout.Box(group.testTag("lu_badge").semantics { hideFromAccessibility() }, contentAlignment = Alignment.Center) {
            RankBadge(
                rank, size, rankColor(rank), Modifier.testTag("lu_shape"), number = null,
                brush = rankBrush(rank), alpha = frame.fillAlpha,
            ) {
                if (frame.numberVisible) {
                    Text(
                        "${frame.numberLevel}", Modifier.testTag("lu_number").offset(y = size * (RankShapes.numberCenter(rank) - 0.5f)).graphicsLayer {
                            scaleX = frame.numberScale; scaleY = frame.numberScale
                        },
                        style = com.pushblock.app.ui.theme.tnumStyle(), fontFamily = numberFamily, fontSize = numberSize, color = LevelUpStyle.NumberInk, maxLines = 1, softWrap = false,
                    )
                }
            }
            if (frame.lockVisible) {
                val lock = 54.dp * k
                Canvas(
                    Modifier.size(lock).graphicsLayer {
                        translationY = frame.lockOffsetYDp * density.density * k
                        scaleX = frame.lockScale; scaleY = frame.lockScale; rotationZ = frame.lockRotationDeg; alpha = frame.lockAlpha
                    }.testTag("lu_lock"),
                ) {
                    val s = this.size.width / 24f
                    scale(s, pivot = Offset.Zero) { drawPath(lockPath, LevelUpStyle.LockTint, style = Fill) }
                }
            }
        }
    }
}

/** Pile rareté + nom + phrase du nouveau rang (peut passer sur plusieurs lignes, rien n'est coupé). */
@Composable
private fun RankText(modifier: Modifier, frame: LevelUpFrame, rank: Rank) {
    val chipFamily = com.pushblock.app.ui.theme.LevelUpChipFont
    val nameFamily = com.pushblock.app.ui.theme.LevelUpNameFont
    val phraseFamily = com.pushblock.app.ui.theme.LevelUpPhraseFont
    val base = LevelUpStyle.base(rank)
    val chipBg = if (rank.isPrism) LevelUpStyle.rankBrush(rank) else SolidColor(base.copy(alpha = 0.14f))
    Column(
        modifier.graphicsLayer {
            alpha = frame.rankTextAlpha
            translationY = frame.rankTextOffsetYDp * density
        }.testTag("lu_rank"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(LevelUpLayout.RANK_TEXT_GAP.dp),
    ) {
        Text(
            LevelUpText.rarityLabel(rank),
            Modifier.clip(RoundedCornerShape(12.dp)).background(chipBg).padding(horizontal = 16.dp, vertical = 8.dp).testTag("lu_chip"),
            fontFamily = chipFamily, fontSize = 15.sp, letterSpacing = 0.14.em, color = if (rank.isPrism) LevelUpStyle.OnAccent else base, textAlign = TextAlign.Center,
        )
        Text(rank.title, Modifier.testTag("lu_name"), fontFamily = nameFamily, fontSize = 40.sp, color = LevelUpStyle.RankName, textAlign = TextAlign.Center)
        Text(LevelUpText.phrase(rank), Modifier.testTag("lu_phrase"), fontFamily = phraseFamily, fontSize = 19.sp, color = base, textAlign = TextAlign.Center)
    }
}

/** Bouton « Continuer » : pilule de 56 dp dans la couleur du rang (prisme pour Gigachad). */
@Composable
private fun Box56(modifier: Modifier, frame: LevelUpFrame, brush: Brush, onContinue: () -> Unit) {
    val family = com.pushblock.app.ui.theme.LevelUpButtonFont
    // Le bouton prend le focus (donc celui de TalkBack) quand il devient utilisable : à la fin de l'animation, ou tout de suite si on la saute.
    val focus = remember { FocusRequester() }
    LaunchedEffect(frame.ctaActive) {
        if (!frame.ctaActive) return@LaunchedEffect
        // Une image d'attente : le bouton doit être posé (et devenu activable) avant de pouvoir recevoir le focus.
        androidx.compose.runtime.withFrameNanos { }
        runCatching { focus.requestFocus() }
    }
    androidx.compose.foundation.layout.Box(
        modifier
            .graphicsLayer { alpha = frame.ctaAlpha; translationY = frame.ctaOffsetYDp * density }
            .testTag("lu_cta")
            .clip(RoundedCornerShape(28.dp)).background(brush)
            .focusRequester(focus)
            // focusable() explicite : `clickable` seul n'est pas focalisable en mode tactile (TalkBack agit en mode tactile).
            .focusable(enabled = frame.ctaActive)
            .clickable(enabled = frame.ctaActive, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onContinue),
        contentAlignment = Alignment.Center,
    ) {
        Text("Continuer", fontFamily = family, fontSize = 18.sp, color = LevelUpStyle.OnAccent, maxLines = 1)
    }
}
