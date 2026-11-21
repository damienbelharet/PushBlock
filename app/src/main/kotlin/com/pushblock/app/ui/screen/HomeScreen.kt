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
import com.pushblock.app.ui.components.StableText
import com.pushblock.app.ui.components.LevelBadge
import com.pushblock.app.mouvement.XpFillFrame
import com.pushblock.app.ui.components.rememberXpFill
import com.pushblock.app.xp.XpSurface
import com.pushblock.app.xp.XpRepository
import com.pushblock.app.xp.XpState
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import com.pushblock.app.ui.components.LevelBadgeDims
import com.pushblock.app.ui.components.shapeScale
import androidx.compose.ui.unit.Dp
import kotlin.math.roundToInt
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.width
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.pushblock.app.ui.components.ProvideAppearance
import com.pushblock.app.ui.components.GaugeShown
import androidx.compose.runtime.rememberUpdatedState
import com.pushblock.app.mouvement.HomeCascade
import com.pushblock.app.ui.components.LocalAppearance
import com.pushblock.app.ui.components.Reveal
import com.pushblock.app.ui.components.rememberGauge
import com.pushblock.app.ui.components.rememberBonusGrowth
import com.pushblock.app.ui.components.BonusPill
import com.pushblock.app.ui.components.revealCard
import com.pushblock.app.ui.theme.PbMotion
import com.pushblock.app.xp.FrNumber
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
import com.pushblock.app.ui.theme.tnumStyle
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
    session: HomeSessionViewModel = viewModel(),
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val snackbar = LocalPbSnackbar.current
    if (BuildConfig.DEBUG) {
        val pending by DebugSnackbar.pending.collectAsStateWithLifecycle()
        LaunchedEffect(pending) { pending?.let { snackbar?.show(it); DebugSnackbar.pending.value = null } }
    }
    val usage by UsageTracker.state.collectAsStateWithLifecycle()
    // Avant le premier avancement de l'horloge, rien à afficher (comme avant le chargement des stats) : aucune écriture persistée
    // (record, flamme vue) ne peut partir d'un autre jour que le jour de confiance (phase 3b, fin du repli d'affichage).
    val ui = vm.state.collectAsStateWithLifecycle().value ?: return
    val xp by XpRepository.state.collectAsStateWithLifecycle()
    // La barre part de la dernière valeur vue sur l'Accueil (mémoire persistée, distincte de celle du Parcours), en couleur du rang.
    // Tant qu'un « LEVEL UP ! » est à jouer ou affiché par-dessus (niveau actuel au-dessus du dernier niveau vu, ou chargement du « vu » en cours), la
    // barre reste FIGÉE à l'ancienne valeur ; à la fermeture elle repart de 0 dans la couleur du nouveau rang. Mémoire écrite après cette animation.
    val holdForLevelUp = rememberLevelUpHold()
    val shownXp = rememberXpFill(XpSurface.HOME, xp, hold = holdForLevelUp)
    // Apparition des éléments G (docs/PLAN_mouvement.md §21) : la cascade ne joue qu'UNE fois par session (ViewModel de l'activité) ; onglet, sous-écran et retour
    // du fond ne la rejouent pas. « LEVEL UP ! » (ou chargement de la dernière série vue) retient tout ce qui va s'animer au début de chaque entrée sur l'Accueil.
    val holdAppearance = holdForLevelUp || !session.streakLoaded
    // Quitter l'Accueil avant la fin de la flamme : la série vue est tout de même mémorisée (sauf si la retenue n'était pas levée : rien n'a été montré).
    val latestStreak by rememberUpdatedState(ui.streak)
    val latestHold by rememberUpdatedState(holdAppearance)
    DisposableEffect(session) { onDispose { if (!latestHold) session.put(HomeSessionViewModel.FLAME, GaugeShown(0f, latestStreak.toFloat())) } }
    val cards = HomeCascade.indices(hasTimeLeft = ui.apps.isNotEmpty(), goalCount = ui.goals.size)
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
    // Jamais avant le premier avancement de l'horloge : l'Accueil n'est alors pas composé (état null).
    LaunchedEffect(ui.bestStreak) { StreakRecordRepository.raise(context, ui.bestStreak) }
    val banner = ProtectionBanner.of(perms)
    val nowMs = ui.nowMs
    // Le joker ne s'utilise que sur une appli bloquée (même flux que l'écran de blocage).
    val jokerTarget = usage.blockTarget(nowMs)
    var confirmingJoker by remember { mutableStateOf(false) }
    val jokerScope = rememberCoroutineScope()
    if (confirmingJoker) {
        EmergencyDialog(
            onConfirm = {
                confirmingJoker = false
                // Attend la fin du chargement du minuteur (jamais ignoré).
                jokerTarget?.let { pkg -> jokerScope.launch { UsageTracker.useEmergency(pkg, BlockSettings.config.value.emergencyMs) } }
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

    ProvideAppearance(session.appearance, session, holdAppearance) { appearance ->
    Box(Modifier.fillMaxSize().onGloballyPositioned { appearance.viewport = it.boundsInWindow() }) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = PbDims.ScreenMargin).padding(top = 6.dp, bottom = 96.dp),
        ) {
            HomeTopRow(
                ui.streak, xp, shownXp, onDevTools = onDevTools,
                onStreak = { onOpenProgressDetail(ProgressMetricKey.STREAK, Span.DAY) },
                onLevel = { haptic.performHapticFeedback(HapticFeedbackType.ContextClick); onOpenJourney() },
                reveal = appearance.reveal(cards.topRow),
            )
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
                ui, disabled = banner?.greysOut == true, onTile = onTile, onEdit = onEditHome, cardIndex = cards.modules,
                onRing = { onOpenProgressDetail(ProgressMetricKey.PUSHUPS, if (it == HomeRing.DAILY) Span.DAY else Span.WEEK) },
            )

            // Hauteur intrinsèque : si un libellé passe sur 2 lignes, les deux boutons grandissent ensemble.
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                PbPillButton(
                    if (blockedPkg != null) "Défi" else "Défi libre",
                    onClick = { startChallenge() },
                    modifier = Modifier.weight(1f).fillMaxHeight(), icon = Icons.Filled.Add,
                )
                val jokerReady = jokerTarget != null && usage.emergencyLeft > 0
                PbPillButton(
                    "Joker (${usage.emergencyLeft})",
                    onClick = { askJoker() },
                    modifier = Modifier.weight(1f).fillMaxHeight(), filled = jokerReady,
                    dimmed = !jokerReady,
                    icon = Icons.Filled.Style,
                )
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(PbColors.SurfaceHigh)
                        .clickable(role = Role.Button, onClick = onEditHome),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Edit, "Personnaliser les modules", Modifier.size(20.dp), tint = PbColors.TextPrimary) }
            }

            cards.timeLeft?.let { TimeLeftCard(ui.apps, it) }

            GoalsSection(ui.goals, onOpenGoal, firstCardIndex = cards.goals.firstOrNull() ?: 0)
            }
        }
    }
    }
}

/**
 * Ligne du haut de l'écran Progrès : « PushBlock » centré (7 appuis = outils développeur en debug), rien d'autre. La chip flamme a été
 * retirée (la série reste accessible depuis l'Accueil et les cartes de l'écran). L'Accueil a sa propre rangée : [HomeTopRow].
 */
@Composable
internal fun TopRow(onDevTools: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) { AppTitle(onDevTools) }
}

/**
 * Rangée du haut de l'Accueil, sans fond (façon Liftoff) : à gauche le badge de niveau (tap = Parcours), « PushBlock » centré sur l'écran,
 * le côté droit VIDE (futur avatar du compte), et la flamme de la série (tap = détail) comme élément INDÉPENDANT du badge.
 *
 * Règle de design (décision du 31/10/2026) : la flamme (flamme + nombre) est centrée horizontalement dans l'espace libre entre le bord droit
 * du badge (forme et barre) et le bord gauche du titre, avec le MÊME espace des deux côtés, à toutes les échelles. Le titre reste centré sur
 * l'écran ; si l'espace entre la fin du nombre et le titre tombe sous [HomeTopRowDims.MinFlameToTitle] (×2,0), le titre se décale vers la
 * droite jusqu'à retrouver cette marge, et seulement si il ne tient alors plus en entier il s'abrège avec « … ». Rien ne se chevauche.
 */
@Composable
internal fun HomeTopRow(
    streak: Int, xp: XpState, fill: XpFillFrame, onDevTools: () -> Unit, onStreak: () -> Unit, onLevel: () -> Unit,
    barBelow: Boolean = true, serieScale: Float = HomeTopRowDims.SerieScale, reveal: Reveal = Reveal.Settled,
) {
    val fontScale = LocalDensity.current.fontScale
    val titleSp = MaterialTheme.typography.titleLarge.fontSize.value
    Layout(
        content = {
            LevelBadge(xp, fill, onClick = onLevel, barBelow = barBelow)
            StreakFlameContent(streak, serieScale, reveal)
            StreakFlameTouch(streak, onStreak)
            AppTitle(onDevTools)
        },
        modifier = Modifier.fillMaxWidth().testTag("home_top_row").revealCard(reveal.slot, reveal.slot),
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val h = constraints.maxHeight
        val loose = Constraints(maxWidth = width, maxHeight = h)
        val badge = measurables[0].measure(loose)
        val content = measurables[1].measure(loose)
        val badgeRight = LevelBadgeDims.visualWidth(fontScale, barBelow).roundToPx()
        // Étendue d'encre de la flamme + nombre : le contenu moins la marge interne du dessin de la flamme (gauche) et du chiffre (droite).
        val inkStart = HomeTopRowDims.flameInkInsetStart(fontScale, serieScale).roundToPx()
        // Marges d'encre des textes, proportionnelles à leur taille (mesurées : chiffre « 1 » ≈ 0,16 em à droite, « P » du titre ≈ 0,08 em à gauche).
        // Tailles de police RÉELLES en px : la conversion sp → px d'Android est non linéaire (agrandissement moindre pour les grands textes).
        val numberPx = HomeTopRowDims.NumberSp.sp.toPx() * serieScale
        val numberEnd = (HomeTopRowDims.NumberInkEndEm * numberPx).roundToInt()
        val titleStart = (HomeTopRowDims.TitleInkStartEm * titleSp.sp.toPx()).roundToInt()
        val inkW = (content.width - inkStart - numberEnd).coerceAtLeast(0)
        val minGap = HomeTopRowDims.MinFlameToTitle.roundToPx()
        val natural = measurables[3].maxIntrinsicWidth(Constraints.Infinity)
        // Titre centré sur l'écran ; décalé vers la droite seulement si la marge minimale ne tient pas.
        val centeredX = (width - minOf(natural, width)) / 2
        val neededX = badgeRight + 2 * minGap + inkW - titleStart
        val titleX = maxOf(centeredX, neededX).coerceAtMost(width)
        val title = measurables[3].measure(Constraints(maxWidth = minOf(natural, (width - titleX).coerceAtLeast(0)), maxHeight = h))
        // Flamme : espace égal des deux côtés entre le badge et le titre (encre à encre).
        val gap = (titleX + titleStart - badgeRight - inkW) / 2
        val contentX = badgeRight + gap - inkStart
        val zoneW = maxOf(48.dp.roundToPx(), content.width)
        val zoneH = maxOf(48.dp.roundToPx(), content.height)
        val touch = measurables[2].measure(Constraints.fixed(zoneW, zoneH))
        val height = maxOf(48.dp.roundToPx(), badge.height, zoneH, title.height)
        layout(width, height) {
            badge.placeRelative(0, (height - badge.height) / 2)
            content.placeRelative(contentX, (height - content.height) / 2)
            touch.placeRelative(contentX + (content.width - zoneW) / 2, (height - zoneH) / 2)
            title.placeRelative(titleX, (height - title.height) / 2)
        }
    }
}

/** Cotes de la rangée du haut de l'Accueil (flamme et nombre mesurés sur `docs/ref/liftoff/06_rangee_haut.png`, prise à ×1,3 ; 1 px = 1/3 dp). */
internal object HomeTopRowDims {
    /** Marge minimale entre la fin du nombre et le titre. */
    val MinFlameToTitle = 16.dp
    /**
     * Icône de flamme, marge d'encre à gauche et flamme → nombre : valeurs à l'échelle de police ×1,0, multipliées par `shapeScale(fontScale)`
     * (même loi que la forme du badge) puis par le facteur de taille de la série. Calées pour que ×1,3 donne 33 dp d'icône (encre ≈ 22 × 23 dp,
     * contre 21,3 × 24,3 dp sur Liftoff, prise à ×1,3).
     */
    val FlameIconBase = 28.7.dp
    val FlameInkInsetStartBase = 4.8.dp
    val FlameToNumberBase = 2.6.dp
    fun flameIcon(fontScale: Float, k: Float = SerieScale): Dp = FlameIconBase * shapeScale(fontScale) * k
    fun flameInkInsetStart(fontScale: Float, k: Float = SerieScale): Dp = FlameInkInsetStartBase * shapeScale(fontScale) * k
    fun flameToNumber(fontScale: Float, k: Float = SerieScale): Dp = FlameToNumberBase * shapeScale(fontScale) * k
    /** Facteur de taille de la flamme ET du nombre (proportions inchangées entre eux) : 1,0 = taille de la phase B ; 1,15 retenu par Damien (31/10/2026). */
    const val SerieScale = 1.15f
    /** Marge d'encre à droite du chiffre « 1 » et à gauche du « P » du titre, en em (mesurées sur les captures ×1,0 / 1,3 / 2,0). */
    const val NumberInkEndEm = 0.205f
    const val TitleInkStartEm = 0.08f
    /** Taille du nombre : chiffre de 13,3 dp de haut à ×1,3 sur Liftoff (hauteur du chiffre ≈ 0,7 × taille × échelle de police). */
    val NumberSp = 14.5f
}

/** Titre « PushBlock » (7 appuis = outils développeur en debug seulement). */
@Composable
private fun AppTitle(onDevTools: () -> Unit) {
    val context = LocalContext.current
    var taps by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableLongStateOf(0L) }
    Text(
        "PushBlock", style = MaterialTheme.typography.titleLarge, color = PbColors.TextPrimary, textAlign = TextAlign.Center,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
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
}

/** Flamme de la série, sans fond ni pilule : flamme orange (grise à 0) et nombre seul (dessin seul, sans sémantique). */
@Composable
internal fun StreakFlameContent(streak: Int, serieScale: Float = HomeTopRowDims.SerieScale, reveal: Reveal = Reveal.Settled) {
    val fontScale = LocalDensity.current.fontScale
    // Chiffre seul : CountUp de 0 à N. La largeur est celle du nombre FINAL (texte invisible), le nombre courant est aligné à droite dedans :
    // la flamme, centrée d'après cette largeur, ne bouge pas pendant le défilement.
    // Jamais depuis 0 : de la dernière série vue (persistée) à la série actuelle, UNE fois, si elle a augmenté ; sinon posée (voir HomeSessionViewModel).
    val shown = rememberGauge(HomeSessionViewModel.FLAME, 0f, streak.toFloat(), reveal.p(PbMotion.CountUp, PbMotion.Decelerate), PbMotion.CountUp, cascadeFromMemory = true)
    val numberSize = with(LocalDensity.current) { (HomeTopRowDims.NumberSp.sp.toPx() * serieScale).toSp() }
    Row(Modifier.clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(HomeTopRowDims.flameToNumber(fontScale, serieScale))) {
        Icon(Icons.Filled.LocalFireDepartment, null, Modifier.size(HomeTopRowDims.flameIcon(fontScale, serieScale)).testTag("home_streak_icon"), tint = if (streak > 0) PbColors.StreakFlame else PbColors.StreakFlameOff)
        // Largeur du nombre FINAL mesurée (un seul texte visible : rien d'invisible superposé).
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val numberStyle = tnumStyle().merge(androidx.compose.ui.text.TextStyle(fontSize = numberSize, fontWeight = FontWeight.Medium))
        val finalWidth = with(LocalDensity.current) { measurer.measure(FrNumber.format(streak), numberStyle, maxLines = 1, softWrap = false).size.width.toDp() }
        Box(Modifier.width(finalWidth)) {
            Text(FrNumber.format(shown.number.roundToInt()), Modifier.align(Alignment.TopEnd).testTag("home_streak_count"), style = tnumStyle(), color = PbColors.StreakText, fontSize = numberSize, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
        }
    }
}

/** Zone tactile de la flamme (≥ 48 dp, posée par la rangée autour du dessin) : son propre élément TalkBack, rôle bouton. */
@Composable
internal fun StreakFlameTouch(streak: Int, onClick: () -> Unit) {
    Box(
        Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
            .testTag("home_streak")
            .clearAndSetSemantics {
                contentDescription = HomeLogic.streakFlameDescription(streak)
                role = Role.Button
                onClick(label = null) { onClick(); true }
            },
    )
}

/** Carte « Temps restant » : une ligne par appli surveillée, barre colorée selon la limite ; bloquée = badge rouge. */
@Composable
internal fun TimeLeftCard(apps: List<AppRow>, cardIndex: Int = 2) {
    val appearance = LocalAppearance.current
    PbCard(Modifier.fillMaxWidth().revealCard(cardIndex, cardIndex)) {
        Text("Temps restant", style = PbText.Label, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary)
        // Une ligne après l'autre ([PbMotion.Stagger], ordre de lecture).
        apps.forEachIndexed { i, app -> TimeLeftRow(app, appearance.reveal(cardIndex, HomeCascade.staggerOffset(i))) }
    }
}

/**
 * Ligne d'une appli : barre et « N min » (numérateur seul) pilotés par un seul avancement ; la couleur d'usage finale est posée dès le début (pas de passage
 * vert → rouge). La barre du Joker se remplit à l'apparition puis suit l'horloge directement (variations sous 2 %) ; son chrono ne défile pas.
 */
@Composable
private fun TimeLeftRow(app: AppRow, reveal: Reveal) {
    val remaining = HomeLogic.minutesCeil(app.remainingMs).toInt()
    val p = reveal.p(PbMotion.GaugeFill, PbMotion.Decelerate)
    val shown = rememberGauge(if (app.jokerActive) "joker:${app.pkg}" else "row:${app.pkg}", if (app.jokerActive) app.jokerFraction else app.fraction, remaining.toFloat(), p)
    // Supplément du défi libre arrivé depuis le dernier affichage : la base se resserre, la part gagnée s'allume en teal puis passe au gris (une fois).
    val growth = rememberBonusGrowth("bonus:${app.pkg}", app.bonusMs, app.thresholdMs, app.fraction, remaining.toFloat(), p >= 1f, shown)
    if (app.bonusMs >= 60_000L && !app.jokerActive) {
        BonusTimeLeftRow(app, remaining, growth?.number ?: shown.number, growth?.fill ?: shown.fraction, growth)
        return
    }
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // Nom d'appli : points de suspension acceptés ; le texte sémantique (TalkBack) reste le nom complet.
            Text(app.label, style = PbText.Label, color = PbColors.TextPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (app.jokerActive) {
                Text(
                    "Joker · ${HomeLogic.clock(app.jokerLeftMs)}", style = tnumStyle(), fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    color = PbColors.AccentBlue, maxLines = 1, softWrap = false,
                )
            } else if (app.blocked) {
                PbBadge("Bloquée — défi requis", BadgeKind.ERROR)
            } else {
                // Format unique des durées (durationLabel) ; mise en page sur le texte FINAL (le « / seuil » ne bouge pas) ; TalkBack lit la valeur FINALE.
                val numberStyle = tnumStyle().copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = PbColors.TextPrimary).toSpanStyle()
                fun minutesText(n: Int) = androidx.compose.ui.text.AnnotatedString(HomeLogic.durationLabel(n * 60_000L), numberStyle)
                StableText(minutesText(shown.number.roundToInt()), minutesText(remaining))
                Text(
                    " / ${HomeLogic.durationLabel(app.thresholdMs / 60_000L * 60_000L)}", style = tnumStyle(), fontSize = 14.sp, color = PbColors.TextSecondary,
                    maxLines = 1, softWrap = false,
                )
            }
        }
        if (app.jokerActive) PbProgressBar(shown.fraction, PbColors.AccentBlue, Modifier.padding(top = 6.dp))
        else if (!app.blocked) PbProgressBar(shown.fraction, usageColor(app.level), Modifier.padding(top = 6.dp))
    }
}

/**
 * Ligne d'une appli qui a un supplément du jour (§17.6, maquette du 19/11) : nom, pastille teal « +20 min » juste après, et « 35 min / 40 min » (restant / limite
 * du jour) à droite ; si les trois ne tiennent pas sur une ligne (grandes polices), la valeur passe sur une deuxième ligne, à droite. Barre : [growth] pendant
 * l'arrivée du supplément (base qui se resserre, part gagnée teal puis grise), sinon barre normale sur la limite du jour.
 */
@Composable
private fun BonusTimeLeftRow(app: AppRow, remaining: Int, shownNumber: Float, shownFraction: Float, growth: com.pushblock.app.mouvement.BonusBarFrame?) {
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        val gap = 8.dp
        androidx.compose.ui.layout.Layout(
            content = {
                Text(app.label, style = PbText.Label, color = PbColors.TextPrimary, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                BonusPill(HomeLogic.bonusLabel(app.bonusMs), HomeLogic.bonusSpoken(app.bonusMs), PbText.Label.fontSize)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (app.blocked) {
                        PbBadge("Bloquée — défi requis", BadgeKind.ERROR)
                    } else {
                        val numberStyle = tnumStyle().copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = PbColors.TextPrimary).toSpanStyle()
                        fun minutesText(n: Int) = androidx.compose.ui.text.AnnotatedString(HomeLogic.durationLabel(n * 60_000L), numberStyle)
                        StableText(minutesText(shownNumber.roundToInt()), minutesText(remaining))
                        Text(
                            " / ${HomeLogic.durationLabel(app.thresholdMs / 60_000L * 60_000L)}", style = tnumStyle(), fontSize = 14.sp, color = PbColors.TextSecondary,
                            maxLines = 1, softWrap = false,
                        )
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("time_left_row_bonus"),
        ) { measurables, constraints ->
            val w = constraints.maxWidth
            val gapPx = gap.roundToPx()
            val free = constraints.copy(minWidth = 0, minHeight = 0)
            val value = measurables[2].measure(free)
            val pill = measurables[1].measure(free)
            val oneLine = measurables[0].maxIntrinsicWidth(Int.MAX_VALUE / 2) + gapPx + pill.width + gapPx + value.width <= w
            val nameMax = (if (oneLine) w - value.width - gapPx else w) - pill.width - gapPx
            val name = measurables[0].measure(free.copy(maxWidth = nameMax.coerceAtLeast(0)))
            val firstH = maxOf(name.height, pill.height, if (oneLine) value.height else 0)
            val lineGap = 4.dp.roundToPx()
            val height = if (oneLine) firstH else firstH + lineGap + value.height
            layout(w, height) {
                name.placeRelative(0, (firstH - name.height) / 2)
                pill.placeRelative(name.width + gapPx, (firstH - pill.height) / 2)
                if (oneLine) value.placeRelative(w - value.width, (firstH - value.height) / 2) else value.placeRelative(w - value.width, firstH + lineGap)
            }
        }
        if (!app.blocked) {
            if (growth != null) PbProgressBar(growth.fill, usageColor(app.level), Modifier.padding(top = 6.dp), gainedFrom = growth.base, gained = growth.gained)
            else PbProgressBar(shownFraction, usageColor(app.level), Modifier.padding(top = 6.dp))
        }
    }
}
