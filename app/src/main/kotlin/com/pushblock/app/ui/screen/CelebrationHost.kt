package com.pushblock.app.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pushblock.app.home.JourneyLevels
import com.pushblock.app.journey.Celebration
import com.pushblock.app.journey.JourneyRepository
import com.pushblock.app.ui.components.BadgeNode
import com.pushblock.app.ui.components.CurrentLevelNode
import com.pushblock.app.ui.components.PbPillButton
import com.pushblock.app.ui.components.PbSheet
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbText

/**
 * Petite feuille de célébration sobre pour le premier niveau ou badge débloqué en attente : sa forme en grand, son nom,
 * une ligne, et un retour haptique à l'apparition. Les suivants s'affichent l'un après l'autre.
 */
@Composable
fun CelebrationHost() {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val journey by JourneyRepository.state.collectAsStateWithLifecycle()
    val c = journey.pending.firstOrNull() ?: return
    LaunchedEffect(c) { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    PbSheet(onDismiss = { JourneyRepository.dismissCelebration(context) }) {
        Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (c) {
                is Celebration.Level -> {
                    // Pas d'anneau de progression : le niveau est franchi (anneau plein).
                    CurrentLevelNode(c.level, 1f)
                    Text("Niveau ${c.level}", fontSize = 24.sp, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary)
                    Text(
                        "${JourneyLevels.threshold(c.level)} pompes au total.${JourneyLevels.unlockLine(c.level)?.let { " $it." } ?: ""}",
                        style = PbText.Subtitle, color = PbColors.TextSecondary, textAlign = TextAlign.Center,
                    )
                }
                is Celebration.BadgeUnlocked -> {
                    BadgeNode(c.badge.kind, unlocked = true, size = 120.dp)
                    Text(c.badge.title, fontSize = 24.sp, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary, modifier = Modifier.padding(top = 8.dp))
                    Text(c.badge.description, style = PbText.Subtitle, color = PbColors.TextSecondary, textAlign = TextAlign.Center)
                }
            }
        }
        PbPillButton("Continuer", onClick = { JourneyRepository.dismissCelebration(context) }, modifier = Modifier.fillMaxWidth())
    }
}
