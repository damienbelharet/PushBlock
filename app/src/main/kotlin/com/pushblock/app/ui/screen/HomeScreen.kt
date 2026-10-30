package com.pushblock.app.ui.screen

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.ui.text.style.TextOverflow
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
import androidx.compose.ui.semantics.Role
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
import com.pushblock.app.block.FreeOption
import com.pushblock.app.journey.JourneyRepository
import com.pushblock.app.home.AppRow
import com.pushblock.app.home.ChallengeAction
import com.pushblock.app.home.HomeLogic
import com.pushblock.app.home.JourneyLevels
import com.pushblock.app.home.UsageLevel
import com.pushblock.app.home.WeeklyGoals
import com.pushblock.app.permissions.PermissionChecker
import com.pushblock.app.settings.AppLabels
import com.pushblock.app.stats.StatsData
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.ui.components.BadgeKind
import com.pushblock.app.ui.components.PbBadge
import com.pushblock.app.ui.components.PbCard
import com.pushblock.app.ui.components.PbPillButton
import com.pushblock.app.ui.components.PbProgressBar
import com.pushblock.app.ui.components.usageBarColor
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbDims
import com.pushblock.app.ui.theme.PbText
import com.pushblock.app.usage.UsageTracker

/** Appuis sur le titre pour ouvrir les outils développeur (comme les options développeur Android). */
const val DEV_TAPS = 7

/** Couleur d'usage d'une barre de temps. */
fun usageColor(level: UsageLevel): Color = usageBarColor(level)

@Composable
fun HomeScreen(
    onPermissions: () -> Unit,
    onDevTools: () -> Unit,
    onFreeChallenge: (FreeOption) -> Unit,
    onBlockedChallenge: (String) -> Unit,
) {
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
    val todayEpoch = StatsRepository.todayEpoch()
    val today = stats.today(todayEpoch)
    val thresholds = usage.usage.mapValues { it.value.thresholdMs }
    // Semaine des objectifs : le lundi mémorisé par le minuteur (n'avance qu'au vrai minuit) ; inconnu = lundi d'aujourd'hui.
    val weekStart = if (usage.weekStart == Long.MIN_VALUE) WeeklyGoals.mondayOf(todayEpoch) else usage.weekStart
    val week = WeeklyGoals.weekTotals(stats, weekStart, todayEpoch)
    val goals = WeeklyGoals.compute(stats, weekStart, todayEpoch, thresholds, usage.anyBlocked, freeChallengesThisWeek = week.freeChallenges)
    // Total de pompes à vie (compteur persistant) ; tant que le Parcours n'est pas chargé, total des statistiques conservées.
    val journey by JourneyRepository.state.collectAsStateWithLifecycle()
    val lifetime = if (journey.ready) journey.pushUps else stats.totals(todayEpoch, StatsData.KEEP_DAYS).pushUps
    val modules = ModulesData(
        pushUpsToday = today.pushUps, dailyGoal = config.dailyGoal,
        screenTodayMs = today.screenMs, closestApp = HomeLogic.closestApp(apps), jokersLeft = usage.emergencyLeft,
        streak = streak,
        level = JourneyLevels.progress(lifetime),
        challengesToday = usage.challengesToday,
        weekPushUps = week.pushUps,
        weekAverageScreenMs = WeeklyGoals.averageScreenMs(stats, weekStart, todayEpoch),
        bestStreak = HomeLogic.bestStreak(stats, todayEpoch, thresholds, usage.anyBlocked),
    )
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
    // Une appli bloquée : le bouton devient « Défi » (défi normal de cette appli, sans crédit de temps) ; sinon « Défi libre ».
    val blockedPkg = (HomeLogic.challengeAction(usage.blocked, usage.blockTarget(nowMs)) as? ChallengeAction.Blocked)?.pkg
    var showFreeSheet by remember { mutableStateOf(false) }
    if (showFreeSheet) {
        FreeChallengeSheet(
            usage.freeCreditMs,
            onPick = { showFreeSheet = false; onFreeChallenge(it) },
            onDismiss = { showFreeSheet = false },
        )
    }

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

            HomeModules(modules)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                PbPillButton(
                    if (blockedPkg != null) "Défi" else "Défi libre",
                    onClick = { if (blockedPkg != null) onBlockedChallenge(blockedPkg) else showFreeSheet = true },
                    modifier = Modifier.weight(1f), icon = Icons.Filled.Add,
                )
                val jokerReady = jokerTarget != null && usage.emergencyLeft > 0
                PbPillButton(
                    "Joker (${usage.emergencyLeft})",
                    onClick = { haptic.performHapticFeedback(HapticFeedbackType.ContextClick); confirmingJoker = true },
                    modifier = Modifier.weight(1f), filled = jokerReady,
                    enabled = jokerReady,
                    icon = Icons.Filled.Style,
                )
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(PbColors.SurfaceHigh)
                        .clickable(role = Role.Button) { Toast.makeText(context, "Bientôt : personnalise tes modules", Toast.LENGTH_SHORT).show() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Edit, "Personnaliser les modules", Modifier.size(20.dp), tint = PbColors.TextPrimary) }
            }

            if (apps.isNotEmpty()) TimeLeftCard(apps)

            GoalsSection(goals)
        }
    }
}

/** Ligne du haut : pastille série, « PushBlock » au centre (7 appuis = outils développeur en debug), état de la protection. */
@Composable
private fun TopRow(streak: Int, protectedOk: Boolean, onPermissions: () -> Unit, onDevTools: () -> Unit) {
    val context = LocalContext.current
    var taps by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableLongStateOf(0L) }
    Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PbBadge(
            "Série $streak j", if (streak > 0) BadgeKind.SUCCESS else BadgeKind.NEUTRAL, Modifier,
            Icons.Filled.LocalFireDepartment, if (streak > 0) PbColors.Flame else PbColors.TextSecondary,
        )
        // Le titre prend la place restante entre les deux pastilles : rien ne déborde ni ne le recouvre.
        Text(
            "PushBlock", style = MaterialTheme.typography.titleLarge, color = PbColors.TextPrimary, textAlign = TextAlign.Center,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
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
            PbBadge("Actif", BadgeKind.SUCCESS, Modifier, Icons.Filled.Security)
        } else {
            PbBadge(
                "Protection coupée", BadgeKind.ERROR,
                Modifier.clip(RoundedCornerShape(PbDims.BadgeRadius)).clickable(onClick = onPermissions),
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
