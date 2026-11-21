package com.pushblock.app.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pushblock.app.mouvement.ResultText
import com.pushblock.app.mouvement.ResultTimeline
import com.pushblock.app.mouvement.ResultView
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.PbPillButton
import com.pushblock.app.ui.components.RankBadge
import com.pushblock.app.ui.components.RankXpBar
import com.pushblock.app.ui.components.rankBrush
import com.pushblock.app.ui.components.rankColor
import com.pushblock.app.ui.components.rankOnColor
import com.pushblock.app.ui.components.shapeScale
import com.pushblock.app.ui.theme.HealthListValue
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbText
import com.pushblock.app.ui.theme.TNUM
import com.pushblock.app.ui.theme.tnumStyle

/**
 * Écran de fin du défi libre (docs/PLAN_mouvement.md §16) : « +5 min sur Instagram », « 10 pompes · +20 XP », bloc XP (forme du rang 40 dp, nom, « Niveau N · x / y XP »,
 * barre à la couleur du rang), mention éventuelle (fondu), « Terminer ». Une seule horloge d'images fait avancer `t` de [ResultTimeline] ; un appui ailleurs que sur
 * « Terminer » saute à l'état final ; « Supprimer les animations » ([LocalMotionEnabled] faux) pose l'état final dès la première composition. Aucune vibration.
 * Toute la police est Google Sans Flex (mêmes familles que l'Accueil et le Parcours). TalkBack lit les valeurs FINALES (jamais une valeur intermédiaire).
 * N'utilise pas la mémoire « dernière valeur vue » de l'Accueil.
 */
@Composable
fun FreeChallengeResultScreen(view: ResultView, onDone: () -> Unit, modifier: Modifier = Modifier) {
    // Décision du 14/11/2026 : 0 pompe n'existe pas en vrai (un abandon ne crédite rien et n'affiche rien) → on referme tout de suite, sans écran.
    if (view.params.pushUps <= 0) {
        LaunchedEffect(view) { onDone() }
        return
    }
    val motion = LocalMotionEnabled.current
    val timeline = remember(view) { ResultTimeline(view.params) }
    val final = remember(timeline) { timeline.finalFrame() }
    var t by remember(timeline, motion) { mutableLongStateOf(if (motion) 0L else timeline.totalMs.toLong()) }
    LaunchedEffect(timeline, motion) {
        if (!motion) { t = timeline.totalMs.toLong(); return@LaunchedEffect }
        var t0 = -1L
        while (t < timeline.totalMs) {
            val now = withFrameMillis { it }
            if (t0 < 0) t0 = now
            if (t >= timeline.totalMs) break // sauté au toucher entre-temps
            t = (now - t0).coerceAtMost(timeline.totalMs.toLong())
        }
    }
    val f = timeline.frameAt(t)
    val rank = f.fill.shownRank
    val finalHeadline = ResultText.headline(view, final.minutes)
    val finalSummary = ResultText.summary(final.pushUps, final.xpGained)
    val finalLevelLine = ResultText.levelLine(final.fill.level, final.fill.into, final.fill.span)
    Column(
        modifier.fillMaxSize().background(PbColors.Background).safeDrawingPadding().padding(horizontal = 24.dp)
            .pointerInput(timeline) { detectTapGestures { t = timeline.totalMs.toLong() } }
            .testTag("result_root"),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            ResultText.headline(view, f.minutes), Modifier.testTag("result_headline").semantics { contentDescription = finalHeadline },
            style = tnumStyle(), fontFamily = HealthListValue, fontSize = 32.sp, lineHeight = 38.sp, color = PbColors.TextPrimary, textAlign = TextAlign.Center,
        )
        ResultText.destination(view)?.let { destination ->
            Text(destination, Modifier.padding(top = 4.dp).testTag("result_destination"), style = PbText.Label, color = PbColors.TextSecondary, textAlign = TextAlign.Center)
        }
        Text(
            ResultText.summary(f.pushUps, f.xpGained), Modifier.padding(top = 12.dp).testTag("result_summary").semantics { contentDescription = finalSummary },
            style = PbText.Subtitle.copy(fontFeatureSettings = TNUM), color = PbColors.TextSecondary, textAlign = TextAlign.Center,
        )
        view.reduced?.let { reduced ->
            // La place est réservée dès le départ (aucun saut de mise en page) ; la mention apparaît en fondu après le défilement des XP.
            Text(
                ResultText.note(reduced), Modifier.testTag("result_note").graphicsLayer { alpha = f.noteAlpha },
                style = PbText.Label, color = PbColors.TextSecondary, textAlign = TextAlign.Center,
            )
        }
        Column(Modifier.fillMaxWidth().padding(top = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val density = LocalDensity.current
                val shape = 40.dp * shapeScale(density.fontScale)
                val numberSize = with(density) { minOf(16.sp.toDp(), shape * 0.5f).toPx().toSp() }
                RankBadge(
                    rank, shape, rankColor(rank), Modifier.testTag("result_shape").graphicsLayer { scaleX = f.levelScale; scaleY = f.levelScale },
                    number = "${f.fill.level}", numberSize = numberSize, numberColor = rankOnColor(rank), brush = rankBrush(rank),
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(rank.title, Modifier.testTag("result_rank"), fontFamily = HealthListValue, fontSize = 20.sp, color = PbColors.TextPrimary)
                    Text(
                        ResultText.levelLine(f.fill.level, f.fill.into, f.fill.span),
                        Modifier.testTag("result_level").graphicsLayer {
                            scaleX = f.levelScale; scaleY = f.levelScale; transformOrigin = TransformOrigin(0f, 0.5f)
                        }.semantics { contentDescription = finalLevelLine },
                        style = PbText.Label.copy(fontFeatureSettings = TNUM), color = PbColors.TextSecondary,
                    )
                }
            }
            RankXpBar(
                f.fill, 8.dp, PbColors.Track,
                Modifier.testTag("result_bar").semantics { progressBarRangeInfo = ProgressBarRangeInfo(final.fill.into.toFloat(), 0f..final.fill.span.toFloat()) },
            )
        }
        PbPillButton("Terminer", onClick = onDone, modifier = Modifier.fillMaxWidth().padding(top = 40.dp).testTag("result_done"))
    }
}
