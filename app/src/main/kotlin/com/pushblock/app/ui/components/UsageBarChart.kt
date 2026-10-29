package com.pushblock.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pushblock.app.home.UsageLevel
import com.pushblock.app.progress.ProgressBar
import com.pushblock.app.ui.theme.PbColors
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Couleur d'usage d'une barre de temps. */
fun usageBarColor(level: UsageLevel) = when (level) {
    UsageLevel.GREEN -> PbColors.UsageGreen
    UsageLevel.YELLOW -> PbColors.UsageYellow
    UsageLevel.ORANGE -> PbColors.UsageOrange
    UsageLevel.RED -> PbColors.UsageRed
}

/**
 * Graphique en barres arrondies aux couleurs d'usage ([ProgressBar.level]), ligne pointillée de la limite, jour courant
 * entouré d'un rond clair sous la barre. Appui long (puis glissement) : bulle avec la valeur exacte ([ProgressBar.detail]).
 * [thin] : barres fines (30 jours) ; [compact] : mini-graphique sans libellés ni ligne de limite.
 */
@Composable
fun UsageBarChart(bars: List<ProgressBar>, modifier: Modifier = Modifier, height: Dp = 150.dp, thin: Boolean = false, compact: Boolean = false) {
    if (bars.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var selected by remember { mutableIntStateOf(-1) }
    var holding by remember { mutableStateOf(false) }
    var boxW by remember { mutableIntStateOf(0) }
    var bubbleW by remember { mutableIntStateOf(0) }
    var bubbleH by remember { mutableIntStateOf(0) }
    val maxMs = (bars.maxOf { max(it.valueMs, it.limitMs) }.coerceAtLeast(MIN_SCALE_MS) * 1.12f)

    Column(modifier) {
        Box(Modifier.fillMaxWidth().height(height).onSizeChanged { boxW = it.width }) {
            Canvas(
                Modifier.fillMaxSize().pointerInput(bars) {
                    fun indexAt(x: Float) = (x / (size.width.toFloat() / bars.size)).toInt().coerceIn(0, bars.lastIndex)
                    fun release() {
                        holding = false
                        scope.launch { delay(1500); if (!holding) selected = -1 }
                    }
                    detectDragGesturesAfterLongPress(
                        onDragStart = { o ->
                            val i = indexAt(o.x)
                            if (bars[i].detail.isNotEmpty()) {
                                selected = i
                                holding = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val i = indexAt(change.position.x)
                            if (holding && bars[i].detail.isNotEmpty() && i != selected) selected = i
                        },
                        onDragEnd = { release() },
                        onDragCancel = { release() },
                    )
                },
            ) {
                val slot = size.width / bars.size
                val barW = slot * if (thin) 0.62f else 0.72f
                val radius = CornerRadius(min(barW / 2f, 9.dp.toPx()))
                // Ligne pointillée de la limite, derrière les barres : continue si la limite est commune, par barre sinon (vue Jour).
                if (!compact) {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                    val limits = bars.map { it.limitMs }.distinct()
                    if (limits.size == 1 && limits[0] > 0L) {
                        val y = size.height - size.height * (limits[0] / maxMs)
                        drawLine(PbColors.ChartLimitLine, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(), pathEffect = dash)
                    } else bars.forEachIndexed { i, b ->
                        if (b.limitMs <= 0L) return@forEachIndexed
                        val y = size.height - size.height * (b.limitMs / maxMs)
                        drawLine(PbColors.ChartLimitLine, Offset(i * slot, y), Offset((i + 1) * slot, y), 1.5.dp.toPx(), pathEffect = dash)
                    }
                }
                bars.forEachIndexed { i, b ->
                    if (!b.hasData) return@forEachIndexed
                    // Minimum = un rond : un jour à zéro reste visible (piste), un petit temps reste arrondi.
                    val h = (size.height * (b.valueMs / maxMs)).coerceAtLeast(barW)
                    drawRoundRect(
                        if (b.valueMs > 0L) usageBarColor(b.level) else PbColors.Track,
                        topLeft = Offset(i * slot + (slot - barW) / 2f, size.height - h),
                        size = Size(barW, h), cornerRadius = radius,
                    )
                }
            }
            val sel = selected
            if (sel in bars.indices) {
                val slot = boxW.toFloat() / bars.size
                val b = bars[sel]
                Text(
                    b.detail, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = PbColors.OnTodayRing, maxLines = 1, softWrap = false,
                    modifier = Modifier
                        .onSizeChanged { bubbleW = it.width; bubbleH = it.height }
                        .offset {
                            val cx = (sel + 0.5f) * slot
                            val top = (height.roundToPx() * (1f - (b.valueMs / maxMs)) - bubbleH - 6.dp.roundToPx()).toInt()
                            IntOffset((cx - bubbleW / 2f).toInt().coerceIn(0, max(0, boxW - bubbleW)), top.coerceAtLeast(0))
                        }
                        .clip(RoundedCornerShape(10.dp)).background(PbColors.TodayRing).padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
        if (!compact) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(28.dp), verticalAlignment = Alignment.CenterVertically) {
                bars.forEach { b -> BarLabel(b, thin, Modifier.weight(1f)) }
            }
        }
    }
}

/** Libellé sous une barre ; le jour courant est entouré d'un rond clair (point seul en vue 30 jours). */
@Composable
private fun BarLabel(b: ProgressBar, thin: Boolean, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        when {
            b.current && thin -> Box(Modifier.size(8.dp).clip(CircleShape).background(PbColors.TodayRing))
            b.current -> Box(Modifier.size(28.dp).clip(CircleShape).background(PbColors.TodayRing), contentAlignment = Alignment.Center) {
                Text(b.label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = PbColors.OnTodayRing, maxLines = 1)
            }
            thin -> Text(b.label, fontSize = 11.sp, color = PbColors.TextSecondary, maxLines = 1, softWrap = false, modifier = Modifier.wrapContentWidth(unbounded = true))
            else -> Text(
                b.label, fontSize = if (b.label.length > 1) 12.sp else 14.sp, color = PbColors.TextSecondary, maxLines = 1, textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp).alpha(if (b.hasData) 1f else 0.5f),
            )
        }
    }
}

/** Échelle minimale (5 min) : un graphique presque vide ne doit pas gonfler une petite valeur. */
private const val MIN_SCALE_MS = 5 * 60_000L
