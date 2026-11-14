package com.pushblock.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.pushblock.app.home.RingUiState
import com.pushblock.app.home.TileIcon
import com.pushblock.app.home.TileTone
import com.pushblock.app.home.TileUiState
import com.pushblock.app.ui.theme.PbColors

@Composable
private fun Surface(content: @Composable () -> Unit) {
    Column(Modifier.background(PbColors.Background).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

/** Progressions 0, 7, 61 et 100 % ; « sur 50 » / « Pompes » (jour) et « sur 150 » / « Semaine » (semaine). */
@Preview(widthDp = 360, heightDp = 420)
@Composable
private fun RingStatesPreview() = Surface {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RingGauge(RingUiState(0, 50, "Pompes"), 80.dp)
        RingGauge(RingUiState(4, 50, "Pompes"), 80.dp)
        RingGauge(RingUiState(30, 50, "Pompes"), 80.dp)
        RingGauge(RingUiState(50, 50, "Pompes"), 80.dp)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RingGauge(RingUiState(0, 150, "Semaine"), 80.dp, style = RingStyle.WEEKLY)
        RingGauge(RingUiState(10, 150, "Semaine"), 80.dp, style = RingStyle.WEEKLY)
        RingGauge(RingUiState(92, 150, "Semaine"), 80.dp, style = RingStyle.WEEKLY)
        RingGauge(RingUiState(150, 150, "Semaine"), 80.dp, style = RingStyle.WEEKLY)
    }
}

@Preview(widthDp = 360, heightDp = 190)
@Composable
private fun RingBigPreview() = Surface {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RingGauge(RingUiState(4, 50, "Pompes"), 160.dp)
        RingGauge(RingUiState(92, 150, "Semaine"), 160.dp, style = RingStyle.WEEKLY)
    }
}

@Preview(widthDp = 360, heightDp = 190)
@Composable
private fun RingDisabledPreview() = Surface {
    RingGauge(RingUiState(20, 50, "Pompes"), 160.dp, disabled = true)
}

/** Durée d'aperçu au format unique des durées (`HomeLogic.durationLabel`). */
private fun dur(minutes: Int) = com.pushblock.app.home.HomeLogic.durationLabel(minutes * 60_000L)

private fun tile(tone: TileTone, icon: TileIcon, value: String, label: String, fill: Float, rewarded: Boolean = false, noData: Boolean = false) =
    TileUiState(tone, icon, value, label, fill, rewarded, noData)

@Composable
private fun TileRow(vararg tiles: TileUiState, disabled: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.forEach { HomeTile(it, Modifier.fillMaxWidth().height(64.dp), disabled) }
    }
}

@Preview(widthDp = 360, heightDp = 640)
@Composable
private fun TilesNormalPreview() = Surface {
    TileRow(
        tile(TileTone.PURPLE, TileIcon.SCREEN, dur(72), "Écran du jour", 0.6f),
        tile(TileTone.GREEN, TileIcon.APP, dur(10), "Instagram", 0.66f),
        tile(TileTone.AMBER, TileIcon.APP, dur(4), "Instagram", 0.27f),
        tile(TileTone.RED, TileIcon.APP, "Bloquée", "Instagram", 0f),
        tile(TileTone.BLUE, TileIcon.JOKER, "1 restant", "Jokers", 0.5f),
        tile(TileTone.GRAY, TileIcon.JOKER, "0 restant", "Jokers", 0f),
        tile(TileTone.PURPLE, TileIcon.AVERAGE, dur(125), "Écran moy./jour", 0.3f),
        tile(TileTone.TEAL, TileIcon.CHALLENGES, "3", "Défis du jour", 1f),
    )
}

@Preview(widthDp = 360, heightDp = 560)
@Composable
private fun TilesRewardPreview() = Surface {
    TileRow(
        tile(TileTone.PURPLE, TileIcon.SCREEN, dur(72), "Écran du jour", 0.6f, rewarded = true),
        tile(TileTone.GREEN, TileIcon.APP, dur(10), "Instagram", 0.66f, rewarded = true),
        tile(TileTone.BLUE, TileIcon.JOKER, "2 restants", "Jokers", 1f, rewarded = true),
        tile(TileTone.PURPLE, TileIcon.AVERAGE, dur(100), "Écran moy./jour", 0.4f, rewarded = true),
    )
}

@Preview(widthDp = 360, heightDp = 300)
@Composable
private fun TilesNoDataAndDisabledPreview() = Surface {
    TileRow(
        tile(TileTone.GRAY, TileIcon.APP, "—", "Appli", 0f, noData = true),
        tile(TileTone.PURPLE, TileIcon.AVERAGE, "—", "Écran moy./jour", 0f, noData = true),
        tile(TileTone.GREEN, TileIcon.APP, dur(10), "Instagram", 0.66f),
    )
    TileRow(tile(TileTone.PURPLE, TileIcon.SCREEN, dur(72), "Écran du jour", 0.6f), disabled = true)
}
