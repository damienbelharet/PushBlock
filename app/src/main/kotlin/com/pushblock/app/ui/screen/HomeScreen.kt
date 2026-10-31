package com.pushblock.app.ui.screen

import android.content.Intent
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.DisposableEffect
import com.pushblock.app.home.ProtectionBanner
import com.pushblock.app.ui.components.AlertCard
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.ripple
import com.pushblock.app.ui.components.DebugSnackbar
import com.pushblock.app.ui.components.LocalPbSnackbar
import com.pushblock.app.ui.components.PbMessages
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pushblock.app.BuildConfig
import com.pushblock.app.block.BlockSettings
import com.pushblock.app.block.EmergencyDialog
import com.pushblock.app.block.FreeOption
import com.pushblock.app.home.AppRow
import com.pushblock.app.home.ChallengeAction
import com.pushblock.app.home.GoalKind
import com.pushblock.app.home.HomeLogic
import com.pushblock.app.home.HomeRing
import com.pushblock.app.home.HomeTileId
import com.pushblock.app.progress.ProgressMetricKey
import com.pushblock.app.progress.Span
import com.pushblock.app.home.StreakRecordRepository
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
fun HomeScreen(
    onPermissions: () -> Unit,
    onDevTools: () -> Unit,
    onFreeChallenge: (FreeOption) -> Unit,
    onBlockedChallenge: (String) -> Unit,
    onOpenProgressDetail: (String, Span) -> Unit = { _, _ -> },
    onOpenJourney: () -> Unit = {},
    onEditHome: () -> Unit = {},
    onOpenGoal: (GoalKind) -> Unit = {},
    vm: HomeViewModel = viewModel(),
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val snackbar = LocalPbSnackbar.current
    if (BuildConfig.DEBUG) {
        val pending by DebugSnackbar.pending.collectAsStateWithLifecycle()
        LaunchedEffect(pending) { pending?.let { snackbar?.show(it); DebugSnackbar.pending.value = null } }
    }
    val usage by UsageTracker.state.collectAsStateWithLifecycle()
    val ui by vm.state.collectAsStateWithLifecycle()
    var perms by remember { mutableStateOf(PermissionChecker.read(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { perms = PermissionChecker.read(context) }
    // L'état du service d'accessibilité est aussi suivi en direct (retour des réglages, coupure pendant que l'Accueil est ouvert).
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { perms = PermissionChecker.read(context) }
        }
        context.contentResolver.registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES), false, observer)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    // Le record monte dès que la série le dépasse ; il est alors sauvegardé (les statistiques ne gardent que 90 jours).
    LaunchedEffect(ui.bestStreak) { StreakRecordRepository.raise(context, ui.bestStreak) }
    val banner = ProtectionBanner.of(perms)
    val nowMs = ui.nowMs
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
    // Même action que le bouton principal : défi de l'appli bloquée, sinon feuille du défi libre.
    val startChallenge = { if (blockedPkg != null) onBlockedChallenge(blockedPkg) else showFreeSheet = true }
    // Joker : seulement sur une appli bloquée et s'il en reste (même flux que le bouton Joker).
    val askJoker = {
        when {
            jokerTarget == null -> snackbar?.show(PbMessages.NO_BLOCKED_APP)
            usage.emergencyLeft <= 0 -> snackbar?.show(PbMessages.NO_JOKER_LEFT)
            else -> { haptic.performHapticFeedback(HapticFeedbackType.ContextClick); confirmingJoker = true }
        }
    }
    val onTile: (HomeTileId) -> Unit = { id ->
        when (id) {
            HomeTileId.SCREEN_TODAY -> onOpenProgressDetail(ProgressMetricKey.SCREEN, Span.DAY)
            HomeTileId.AVERAGE_SCREEN -> onOpenProgressDetail(ProgressMetricKey.SCREEN, Span.WEEK)
            HomeTileId.WEEK_PUSHUPS -> onOpenProgressDetail(ProgressMetricKey.PUSHUPS, Span.WEEK)
            HomeTileId.STREAK, HomeTileId.BEST_STREAK -> onOpenProgressDetail(ProgressMetricKey.STREAK, Span.WEEK)
            HomeTileId.LEVEL -> onOpenJourney()
            HomeTileId.JOKERS -> askJoker()
            HomeTileId.CHALLENGES_TODAY -> startChallenge()
            HomeTileId.BLOCKED_APP -> {
                val app = HomeLogic.closestApp(ui.apps)
                when {
                    app == null -> snackbar?.show(PbMessages.NO_MONITORED_APP)
                    app.blocked -> onBlockedChallenge(app.pkg)
                    else -> onOpenProgressDetail(ProgressMetricKey.app(app.pkg), Span.DAY)
                }
            }
        }
    }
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
                .padding(horizontal = PbDims.ScreenMargin).padding(top = 6.dp, bottom = 96.dp),
        ) {
            TopRow(ui.streak, onDevTools = onDevTools, onStreak = { onOpenProgressDetail(ProgressMetricKey.STREAK, Span.DAY) })
            // La rangée du haut fait 48 dp (zone tactile du chip) au lieu de 40 : l'écart sous elle perd 4 dp, le reste ne bouge pas.
            Column(Modifier.padding(top = PbDims.BlockSpacing - 4.dp), verticalArrangement = Arrangement.spacedBy(PbDims.BlockSpacing)) {

            banner?.let { b ->
                AlertCard(b, onAction = {
                    val intent = when (b) {
                        ProtectionBanner.ACCESSIBILITY_OFF -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        ProtectionBanner.NOTIFICATIONS_OFF -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    }
                    runCatching { context.startActivity(intent) }
                })
            }

            HomeModules(
                ui, disabled = banner?.greysOut == true, onTile = onTile, onEdit = onEditHome,
                onRing = { onOpenProgressDetail(ProgressMetricKey.PUSHUPS, if (it == HomeRing.DAILY) Span.DAY else Span.WEEK) },
            )

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                PbPillButton(
                    if (blockedPkg != null) "Défi" else "Défi libre",
                    onClick = { startChallenge() },
                    modifier = Modifier.weight(1f), icon = Icons.Filled.Add,
                )
                val jokerReady = jokerTarget != null && usage.emergencyLeft > 0
                PbPillButton(
                    "Joker (${usage.emergencyLeft})",
                    onClick = { askJoker() },
                    modifier = Modifier.weight(1f), filled = jokerReady,
                    dimmed = !jokerReady,
                    icon = Icons.Filled.Style,
                )
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(PbColors.SurfaceHigh)
                        .clickable(role = Role.Button, onClick = onEditHome),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Edit, "Personnaliser les modules", Modifier.size(20.dp), tint = PbColors.TextPrimary) }
            }

            if (ui.apps.isNotEmpty()) TimeLeftCard(ui.apps)

            GoalsSection(ui.goals, onOpenGoal)
            }
        }
    }
}

/**
 * Ligne du haut : pastille série à gauche, « PushBlock » au centre (7 appuis = outils développeur en debug). Le coin haut-droit
 * reste vide : il est réservé au futur avatar du compte.
 */
@Composable
internal fun TopRow(streak: Int, onDevTools: () -> Unit, onStreak: () -> Unit, level: (@Composable () -> Unit)? = null) {
    val context = LocalContext.current
    var taps by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableLongStateOf(0L) }
    // À partir de ×1,5 avec le badge de niveau, le titre cède la place : il passe à gauche de l'espace restant (et s'abrège) au lieu de chevaucher.
    val wide = level != null && LocalDensity.current.fontScale >= 1.5f
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        // Deux côtés de même poids : le titre reste centré sans que la pastille puisse le recouvrir.
        Row(if (wide) Modifier else Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            // Zone tactile de 48 dp mini autour du chip (taille visuelle inchangée) ; l'ondulation suit la forme du chip.
            val source = remember { MutableInteractionSource() }
            Box(
                Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onStreak)
                    .semantics(mergeDescendants = true) { contentDescription = HomeLogic.streakChipDescription(streak) },
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(Modifier.clip(RoundedCornerShape(PbDims.BadgeRadius)).indication(source, ripple())) {
                    PbBadge(
                        "$streak", if (streak > 0) BadgeKind.SUCCESS else BadgeKind.NEUTRAL, Modifier,
                        Icons.Filled.LocalFireDepartment, if (streak > 0) PbColors.Flame else PbColors.TextSecondary,
                    )
                }
            }
            level?.invoke() // badge de niveau (phase 3), à droite de la chip flamme
        }
        Text(
            "PushBlock", style = MaterialTheme.typography.titleLarge, color = PbColors.TextPrimary, textAlign = if (wide) TextAlign.Start else TextAlign.Center,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = (if (wide) Modifier.weight(1f).padding(start = 8.dp) else Modifier).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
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
        if (!wide) Spacer(Modifier.weight(1f))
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
