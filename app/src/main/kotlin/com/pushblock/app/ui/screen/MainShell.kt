package com.pushblock.app.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.togetherWith
import com.pushblock.app.ui.theme.PbMotion
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.pushblock.app.block.FreeOption
import com.pushblock.app.home.GoalKind
import com.pushblock.app.xp.BadgeFamilies
import com.pushblock.app.xp.XpRepository
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.usage.UsageTracker
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.CompositionLocalProvider
import com.pushblock.app.ui.components.LocalPbSnackbar
import com.pushblock.app.ui.components.PbMessages
import com.pushblock.app.ui.components.PbSnackbarHost
import com.pushblock.app.ui.components.TintedBackground
import com.pushblock.app.ui.components.rememberPbSnackbarState
import com.pushblock.app.progress.Span
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbDims

/** Onglets de la barre du bas ; [tint] = teinte de fond de l'écran (null = aucune). */
enum class Tab(val label: String, val icon: ImageVector, val iconOutlined: ImageVector, val tint: Color?) {
    HOME("Accueil", Icons.Filled.Home, Icons.Outlined.Home, null),
    PROGRESS("Progrès", Icons.Filled.BarChart, Icons.Outlined.BarChart, null),
    JOURNEY("Parcours", Icons.Filled.Flag, Icons.Outlined.Flag, null),
    SETTINGS("Réglages", Icons.Filled.Settings, Icons.Outlined.Settings, null),
}

/** Coque de l'appli : contenu de l'onglet (transition animée) au-dessus de la barre de navigation. */
@Composable
fun MainShell(
    tab: Tab,
    onTab: (Tab) -> Unit,
    settingsVm: SettingsViewModel,
    onPermissions: () -> Unit,
    onDevTools: () -> Unit,
    onFreeChallenge: (FreeOption) -> Unit,
    onBlockedChallenge: (String) -> Unit,
    onEditHome: () -> Unit,
    onOpenGoal: (GoalKind) -> Unit,
    onOpenBadges: () -> Unit = {},
    onOpenProgressDetail: (String, Span) -> Unit = { _, _ -> },
) {
    // XP (jours clos, objectif du jour, badges) : recalculée à l'ouverture et quand les données changent.
    val usage by UsageTracker.state.collectAsStateWithLifecycle()
    val stats by StatsRepository.data.collectAsStateWithLifecycle()
    val xp by XpRepository.state.collectAsStateWithLifecycle()
    LaunchedEffect(stats, usage.anyBlocked, usage.usage.mapValues { it.value.thresholdMs }, xp.ready, xp.totalXp) {
        UsageTracker.evaluateXp()
    }
    val selectTab: (Tab) -> Unit = onTab
    // Retour depuis un autre onglet : retour à l'Accueil (Réglages gère lui-même son brouillon puis appelle onBack).
    BackHandler(enabled = tab != Tab.HOME) { selectTab(Tab.HOME) }
    val snackbar = rememberPbSnackbarState()
    // Badges crédités : une snackbar chacun, l'une après l'autre, quand l'appli est au premier plan (sinon à la prochaine ouverture).
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val pendingBadges by XpRepository.pendingBadges.collectAsStateWithLifecycle()
    LaunchedEffect(pendingBadges.firstOrNull()) {
        val badge = pendingBadges.firstOrNull() ?: return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            snackbar.showAndAwait(PbMessages.badgeUnlocked(BadgeFamilies.label(badge), BadgeFamilies.tier(badge).xp))
            XpRepository.dismissBadgeNotice(context)
        }
    }
    Column(Modifier.fillMaxSize().background(PbColors.Background)) {
        Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.navigationBars)) {
            CompositionLocalProvider(LocalPbSnackbar provides snackbar) { AnimatedContent(
                targetState = tab,
                transitionSpec = { tabTransition() },
                label = "tab",
            ) { t ->
                TintedBackground(t.tint) {
                    when (t) {
                        Tab.HOME -> HomeScreen(onPermissions = onPermissions, onDevTools = onDevTools, onFreeChallenge = onFreeChallenge, onBlockedChallenge = onBlockedChallenge, onOpenProgressDetail = onOpenProgressDetail, onOpenJourney = { onTab(Tab.JOURNEY) }, onEditHome = onEditHome, onOpenGoal = onOpenGoal)
                        Tab.PROGRESS -> ProgressHubScreen(onOpen = onOpenProgressDetail, onDevTools = onDevTools)
                        Tab.JOURNEY -> JourneyScreen(onOpenBadges = onOpenBadges)
                        Tab.SETTINGS -> SettingsScreen(settingsVm, onBack = { selectTab(Tab.HOME) })
                    }
                }
            } }
            PbSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
        PbNavigationBar(tab, selectTab)
    }
}

/** Transition entre onglets : glissement de 1/6 de la largeur dans le sens de l'onglet, avec fondu. */
internal fun AnimatedContentTransitionScope<Tab>.tabTransition(): ContentTransform {
    val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
    return (slideInHorizontally(PbMotion.SlideSpring) { dir * it / 6 } + fadeIn(PbMotion.FadeSpring)) togetherWith
        (slideOutHorizontally(PbMotion.SlideSpring) { -dir * it / 6 } + fadeOut(PbMotion.FadeSpring)) using PbSizeTransform
}

/** Transition de taille de l'`AnimatedContent` (rognage actif) : ressort [PbMotion.SizeSpring]. */
internal val PbSizeTransform = SizeTransform(clip = true) { _, _ -> PbMotion.SizeSpring }

/** Plafond de l'échelle de police des libellés de la barre du bas (mesuré : docs/ref/typographie/barre_du_bas_largeurs.tsv). */
internal const val NAV_LABEL_MAX_FONT_SCALE = 1.85f

/** Barre du bas : ~80 dp, fond carte ; onglet actif = icône dans une pilule 60×32 dp + libellé bleu semi-gras. */
@Composable
private fun PbNavigationBar(selected: Tab, onSelect: (Tab) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Column(Modifier.fillMaxWidth().background(PbColors.Card).navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(PbDims.NavBarHeight)) {
            Tab.entries.forEach { t ->
                val active = t == selected
                Column(
                    Modifier.weight(1f).fillMaxSize().clickable(
                        interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab,
                    ) {
                        if (!active) {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onSelect(t)
                        }
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier.width(60.dp).height(32.dp).clip(RoundedCornerShape(16.dp))
                            .background(if (active) PbColors.ButtonFill else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(if (active) t.icon else t.iconOutlined, null, Modifier.size(24.dp), tint = if (active) PbColors.OnButtonFill else PbColors.TextSecondary)
                    }
                    // Échelle de police plafonnée (même mécanisme que l'anneau et les tuiles) : un onglet ne fait que 1/4 de la largeur.
                    val density = LocalDensity.current
                    CompositionLocalProvider(LocalDensity provides Density(density.density, minOf(density.fontScale, NAV_LABEL_MAX_FONT_SCALE))) {
                        Text(
                            t.label,
                            modifier = Modifier.padding(top = 4.dp),
                            fontSize = 12.sp,
                            maxLines = 1,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) PbColors.AccentBlue else PbColors.TextSecondary,
                        )
                    }
                }
            }
        }
    }
}
