package com.pushblock.app.ui.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbDims
import com.pushblock.app.ui.theme.PbText

/** Écran provisoire d'un onglet pas encore refait (Progrès et Parcours) : titre centré puis « Bientôt ». */
@Composable
fun ComingSoonScreen(title: String) {
    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = PbColors.TextPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp, start = PbDims.ScreenMargin, end = PbDims.ScreenMargin),
        )
        Text("Bientôt", style = PbText.Subtitle, color = PbColors.TextSecondary, modifier = Modifier.align(Alignment.Center))
    }
}
