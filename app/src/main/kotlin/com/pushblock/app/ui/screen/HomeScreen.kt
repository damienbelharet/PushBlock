package com.pushblock.app.ui.screen

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pushblock.app.BuildConfig
import com.pushblock.app.block.BlockSettings
import com.pushblock.app.block.EmergencyDialog
import com.pushblock.app.home.AppRow
import com.pushblock.app.home.HomeLogic
import com.pushblock.app.home.UsageLevel
import com.pushblock.app.permissions.PermissionChecker
import com.pushblock.app.settings.AppLabels
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.ui.components.BadgeKind
import com.pushblock.app.ui.components.PbBadge
import com.pushblock.app.ui.components.PbCard
import com.pushblock.app.ui.components.PbPillButton
import com.pushblock.app.ui.components.PbProgressBar
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbDims
import com.pushblock.app.ui.theme.PbText
import com.pushblock.app.usage.UsageTracker

/** Appuis sur le titre pour ouvrir les outils développeur (comme les options développeur Android). */
const val DEV_TAPS = 7

/** Couleur d'usage d'une barre de temps. */
fun usageColor(level: UsageLevel): Color = when (level) {
    UsageLevel.GREEN -> PbColors.UsageGreen
    UsageLevel.YELLOW -> PbColors.UsageYellow
    UsageLevel.ORANGE -> PbColors.UsageOrange
    UsageLevel.RED -> PbColors.UsageRed
}

@Composable
fun HomeScreen(onPermissions: () -> Unit, onDevTools: () -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val usage by UsageTracker.state.collectAsStateWithLifecycle()
    val stats by StatsRepository.data.collectAsStateWithLifecycle()
    val config by BlockSettings.config.collectAsStateWithLifecycle()
    var perms by remember { mutableStateOf(PermissionChecker.read(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { perms = PermissionChecker.read(context) }

    // Horloge à la seconde, seulement tant qu'un joker est en cours (décompte de la ligne et de la phrase-résumé).
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val jokerRunning = usage.blocked.any { usage.graceOf(it) > nowMs }
    LaunchedEffect(jokerRunning, usage.graceUntil) {
        nowMs = System.currentTimeMillis()
        while (usage.blocked.any { usage.graceOf(it) > nowMs }) {
            delay(250)
            nowMs = System.currentTimeMillis()
        }
    }
    val apps = usage.usage.map { (pkg, u) ->
        val blocked = usage.isBlocked(pkg)
        AppRow(
            pkg, AppLabels.of(pkg), u.usedMs, u.thresholdMs, blocked,
            jokerLeftMs = if (blocked) (usage.graceOf(pkg) - nowMs).coerceAtLeast(0L) else 0L,
            jokerTotalMs = config.emergencyMs,
        )
    }
    val streak = HomeLogic.streak(
        stats, StatsRepository.todayEpoch(), usage.usage.mapValues { it.value.thresholdMs }, blockedNow = usage.anyBlocked,
    )
    val summary = HomeLogic.summary(apps, streak)
    val today = stats.today(StatsRepository.todayEpoch())
    // Le joker ne s'utilise que sur une appli bloquée (même flux que l'écran de blocage).
    val jokerTarget = usage.blockTarget(nowMs)
    var confirmingJoker by remember { mutableStateOf(false) }
    if (confirmingJoker) {
        EmergencyDialog(
            onConfirm = {
                confirmingJoker = false
                jokerTarget?.let { UsageTracker.useEmergency(it, BlockSettings.config.value.emergencyMs) }
            },
            onDismiss = { confirmingJoker = false },
        )
    }
    val soon = { Toast.makeText(context, "Bientôt disponible", Toast.LENGTH_SHORT).show() }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = PbDims.ScreenMargin).padding(top = 10.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(PbDims.BlockSpacing),
        ) {
            TopRow(streak, protectedOk = perms.canFinish, onPermissions = onPermissions, onDevTools = onDevTools)

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(summary.title, style = MaterialTheme.typography.headlineMedium, color = PbColors.TextPrimary)
                Text(summary.subtitle, style = PbText.Subtitle, color = PbColors.TextSecondary)
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PbPillButton("Défi libre", onClick = soon, modifier = Modifier.weight(1f), icon = Icons.Filled.Add)
                val jokerReady = jokerTarget != null && usage.emergencyLeft > 0
                PbPillButton(
                    "Joker (${usage.emergencyLeft})",
                    onClick = { haptic.performHapticFeedback(HapticFeedbackType.ContextClick); confirmingJoker = true },
                    modifier = Modifier.weight(1f), filled = jokerReady,
                    enabled = jokerReady,
                    icon = Icons.Filled.Style,
                )
            }

            if (apps.isNotEmpty()) TimeLeftCard(apps)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PbCard(Modifier.weight(1f)) {
                    Text("Pompes", style = PbText.Label, color = PbColors.TextSecondary)
                    Row(Modifier.padding(top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
                        Text("${today.pushUps}", style = PbText.BigNumber, color = PbColors.TextPrimary)
                        Text(
                            " / ${config.dailyGoal}", style = PbText.Label, color = PbColors.TextSecondary,
                            modifier = Modifier.padding(bottom = 6.dp), maxLines = 1, softWrap = false,
                        )
                    }
                    if (HomeLogic.goalReached(today.pushUps, config.dailyGoal)) PbBadge("Objectif atteint", BadgeKind.SUCCESS)
                }
                DailyChallengesCard(usage.challengesToday, config.requiredFor(usage.challengesToday), Modifier.weight(1f))
            }
        }
    }
}

/** Ligne du haut : pastille série, « PushBlock » au centre (7 appuis = outils développeur en debug), état de la protection. */
@Composable
private fun TopRow(streak: Int, protectedOk: Boolean, onPermissions: () -> Unit, onDevTools: () -> Unit) {
    val context = LocalContext.current
    var taps by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableLongStateOf(0L) }
    Box(Modifier.fillMaxWidth().height(40.dp)) {
        PbBadge(
            "Série $streak j", if (streak > 0) BadgeKind.SUCCESS else BadgeKind.NEUTRAL, Modifier.align(Alignment.CenterStart),
            Icons.Filled.LocalFireDepartment, if (streak > 0) PbColors.Flame else PbColors.TextSecondary,
        )
        Text(
            "PushBlock", style = MaterialTheme.typography.titleLarge, color = PbColors.TextPrimary, textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.Center).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                if (!BuildConfig.DEBUG) return@clickable // release : pas d'outils développeur
                val now = System.currentTimeMillis()
                taps = if (now - lastTapMs > 2_000L) 1 else taps + 1
                lastTapMs = now
                val left = DEV_TAPS - taps
                when {
                    left <= 0 -> { taps = 0; onDevTools() }
                    left <= 3 -> Toast.makeText(context, "Encore $left appui(s) pour les outils développeur", Toast.LENGTH_SHORT).show()
                }
            },
        )
        if (protectedOk) {
            PbBadge("Actif", BadgeKind.SUCCESS, Modifier.align(Alignment.CenterEnd), Icons.Filled.Security)
        } else {
            PbBadge(
                "Protection coupée", BadgeKind.ERROR,
                Modifier.align(Alignment.CenterEnd).clip(RoundedCornerShape(PbDims.BadgeRadius)).clickable(onClick = onPermissions),
                Icons.Filled.Warning,
            )
        }
    }
}

/** Carte « Temps restant » : une ligne par appli surveillée, barre colorée selon la limite ; bloquée = badge rouge. */
@Composable
private fun TimeLeftCard(apps: List<AppRow>) {
    PbCard(Modifier.fillMaxWidth()) {
        Text("Temps restant", style = PbText.Label, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary)
        apps.forEach { app ->
            Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(app.label, style = PbText.Label, color = PbColors.TextPrimary, modifier = Modifier.weight(1f), maxLines = 1)
                    if (app.jokerActive) {
                        Text(
                            "Joker · ${HomeLogic.clock(app.jokerLeftMs)}", fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                            color = PbColors.AccentBlue, maxLines = 1, softWrap = false,
                        )
                    } else if (app.blocked) {
                        PbBadge("Bloquée — défi requis", BadgeKind.ERROR)
                    } else {
                        Text(
                            "${HomeLogic.minutesCeil(app.remainingMs)} min", fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                            color = PbColors.TextPrimary, maxLines = 1, softWrap = false,
                        )
                        Text(
                            " / ${app.thresholdMs / 60_000L} min", fontSize = 14.sp, color = PbColors.TextSecondary,
                            maxLines = 1, softWrap = false,
                        )
                    }
                }
                if (app.jokerActive) PbProgressBar(app.jokerFraction, PbColors.AccentBlue, Modifier.padding(top = 6.dp))
                else if (!app.blocked) PbProgressBar(app.fraction, usageColor(app.level), Modifier.padding(top = 6.dp))
            }
        }
    }
}

/** Carte « Défis du jour » : coche verte par défi réussi, chiffre gris pour le prochain, puis le nombre de pompes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DailyChallengesCard(done: Int, nextRequired: Int, modifier: Modifier = Modifier) {
    PbCard(modifier) {
        Text("Défis du jour", style = PbText.Label, color = PbColors.TextSecondary)
        FlowRow(
            Modifier.padding(top = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Au-delà de 4 défis réussis on n'affiche que les derniers, pour rester sur une ligne.
            repeat(minOf(done, 4)) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(PbColors.BadgeSuccess), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Check, null, Modifier.size(18.dp), tint = PbColors.UsageGreen)
                }
            }
            Box(Modifier.size(32.dp).clip(CircleShape).background(PbColors.SurfaceHigh), contentAlignment = Alignment.Center) {
                Text("${done + 1}", style = PbText.Badge, color = PbColors.TextSecondary)
            }
        }
        Text("Prochain : $nextRequired pompes", style = PbText.Badge, fontWeight = FontWeight.Normal, color = PbColors.TextSecondary)
    }
}
