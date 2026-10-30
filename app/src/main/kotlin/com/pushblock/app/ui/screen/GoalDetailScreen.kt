package com.pushblock.app.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pushblock.app.block.FreeChallenge
import com.pushblock.app.home.GoalCoaching
import com.pushblock.app.home.GoalKind
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbDims
import com.pushblock.app.usage.UsageTracker

/** Retrait du texte courant par rapport à la carte : le texte est à 24 dp du bord, la carte à 16 dp (docs/ref/health_goal_detail.jpeg). */
private val TEXT_INSET = 8.dp

/**
 * Détail d'un objectif (clone de l'écran Health) : carte de l'objectif, coaching préécrit, « Défis suggérés » (Défi rapide, Séries)
 * puis « Ta progression ». Les défis se lancent comme un défi libre.
 */
@Composable
fun GoalDetailScreen(kind: GoalKind, onBack: () -> Unit, onQuick: () -> Unit, onSeries: () -> Unit, vm: HomeViewModel = viewModel()) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val usage by UsageTracker.state.collectAsStateWithLifecycle()
    val goal = ui.goals.firstOrNull { it.kind == kind }
    val quick = FreeChallenge.OPTIONS.first()
    val quickGain = FreeChallenge.gainMs(quick, usage.freeCreditMs)
    val seriesGain = minOf(FreeChallenge.SERIES_REWARD_MIN * 60_000L, FreeChallenge.remainingMs(usage.freeCreditMs))

    Column(Modifier.fillMaxSize().background(PbColors.Background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour", Modifier.size(24.dp), tint = PbColors.TextPrimary) }
        }
        if (goal == null) return@Column
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(horizontal = PbDims.ScreenMargin).padding(top = 8.dp, bottom = 32.dp),
        ) {
            GoalCard(goal)
            Text(
                GoalCoaching.coaching(goal, ui.goalContext), fontSize = 18.sp, lineHeight = 27.sp, color = PbColors.TextPrimary,
                modifier = Modifier.padding(top = 24.dp, start = TEXT_INSET, end = TEXT_INSET),
            )

            SectionTitle("Défis suggérés", Modifier.padding(top = 32.dp))
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Suggestion(
                    Icons.Filled.Bolt, "Défi rapide", "${quick.pushUps} pompes · ${FreeChallenge.gainLabel(quickGain)}", onQuick,
                    RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
                )
                Suggestion(
                    Icons.Filled.Repeat, "Séries",
                    "${FreeChallenge.SERIES_SETS} × ${FreeChallenge.SERIES_PUSHUPS} pompes · ${FreeChallenge.gainLabel(seriesGain)}", onSeries,
                    RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 28.dp, bottomEnd = 28.dp),
                )
            }

            SectionTitle("Ta progression", Modifier.padding(top = 32.dp))
            Text(
                GoalCoaching.progress(goal), fontSize = 18.sp, lineHeight = 27.sp, color = PbColors.TextPrimary,
                modifier = Modifier.padding(top = 12.dp, start = TEXT_INSET, end = TEXT_INSET),
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, fontSize = 20.sp, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary, modifier = modifier.padding(start = TEXT_INSET).semantics { heading() })
}

/** Ligne de défi suggéré : icône dans un rond teal, titre et sous-titre (style « Workout suggestions »). */
@Composable
private fun Suggestion(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit, shape: RoundedCornerShape) {
    Row(
        Modifier.fillMaxWidth().clip(shape).background(PbColors.Card).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(PbColors.SuggestionCircle), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(26.dp), tint = PbColors.SuggestionIcon)
        }
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(title, fontSize = 19.sp, lineHeight = 26.sp, color = PbColors.TextPrimary)
            Text(subtitle, fontSize = 14.sp, color = PbColors.TextSecondary)
        }
    }
}
