package com.pushblock.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.rememberSystemMotionEnabled
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.pushblock.app.block.BlockSettings
import com.pushblock.app.block.ChallengeViewModel
import com.pushblock.app.permissions.OnboardingLogic
import com.pushblock.app.permissions.PermissionChecker
import com.pushblock.app.service.MonitorForegroundService
import com.pushblock.app.service.ProtectionMonitor
import com.pushblock.app.home.HomeLayoutRepository
import com.pushblock.app.home.StreakRecordRepository
import com.pushblock.app.xp.ArenaSeenRepository
import com.pushblock.app.xp.XpShownRepository
import com.pushblock.app.xp.BadgeSeenRepository
import com.pushblock.app.xp.XpRepository
import kotlinx.coroutines.flow.first
import com.pushblock.app.settings.SettingsRepository
import com.pushblock.app.ui.screen.ChallengeFlowScreen
import com.pushblock.app.ui.screen.DetectorTestScreen
import com.pushblock.app.ui.screen.BadgesScreen
import com.pushblock.app.ui.screen.DeveloperToolsScreen
import com.pushblock.app.ui.screen.IconCheckScreen
import com.pushblock.app.ui.screen.LevelUpHost
import com.pushblock.app.levelup.LevelUpController
import com.pushblock.app.home.GoalKind
import com.pushblock.app.block.FreeChallenge
import com.pushblock.app.ui.screen.EditHomeScreen
import com.pushblock.app.ui.screen.GoalDetailScreen
import com.pushblock.app.ui.screen.MainShell
import com.pushblock.app.progress.ProgressMetricKey
import com.pushblock.app.progress.ProgressRoute
import com.pushblock.app.progress.Span
import com.pushblock.app.ui.screen.ProgressDetailScreen
import com.pushblock.app.ui.screen.Tab
import com.pushblock.app.ui.screen.OnboardingScreen
import com.pushblock.app.ui.screen.SessionHistoryScreen
import com.pushblock.app.ui.screen.SettingsViewModel
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.usage.UsageTracker
import kotlinx.coroutines.launch

/** Écrans de l'appli ; [parent] = destination du bouton retour. */
enum class Screen(val parent: Screen?) {
    /** Coque à 4 onglets (Accueil, Progrès, Parcours, Réglages). */
    HOME(null), PERMISSIONS(HOME), DEV_TOOLS(HOME), DETECTOR_TEST(DEV_TOOLS), HISTORY(DETECTOR_TEST), ICON_CHECK(DEV_TOOLS),
    /** Défi lancé depuis l'Accueil (défi libre, ou « Défi » d'une appli bloquée) avec l'écran de défi existant. */
    CHALLENGE(HOME),
    /** Écran « Modifier l'accueil » (bouton crayon et « + » des emplacements vides). */
    EDIT_HOME(HOME),
    /** Détail d'un objectif de la semaine (tap sur sa carte de l'Accueil). */
    GOAL_DETAIL(HOME),
    /** Écran détail d'une métrique de Progrès (clone d'Energy Burned). */
    PROGRESS_DETAIL(HOME),
    /** Collection de badges à paliers (puce « Badges · N / 23 » du Parcours) ; retour = onglet Parcours. */
    BADGES(HOME),
}

/** Écrans réservés à la version debug. */
private val DEV_SCREENS = setOf(Screen.DEV_TOOLS, Screen.DETECTOR_TEST, Screen.HISTORY, Screen.ICON_CHECK)

class MainActivity : ComponentActivity() {
    private val settingsVm: SettingsViewModel by viewModels()
    private val challengeVm: ChallengeViewModel by viewModels()

    /** Retour au premier plan : relance le service de premier plan si besoin et revérifie la protection. */
    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            HomeLayoutRepository.ensureLoaded(applicationContext)
            StreakRecordRepository.ensureLoaded(applicationContext)
            XpShownRepository.ensureLoaded(applicationContext) // dernière valeur d'XP vue (départ des barres animées)
            ArenaSeenRepository.ensureLoaded(applicationContext)
            // Premier lancement de cette version : les arènes déjà atteintes sont marquées vues (pas d'animation en rafale).
            launch { ArenaSeenRepository.reconcile(applicationContext, XpRepository.state.first { it.ready }.level) }
            BadgeSeenRepository.ensureLoaded(applicationContext)
            launch { BadgeSeenRepository.reconcile(applicationContext, XpRepository.state.first { it.ready }.tierDays.keys) }
            UsageTracker.ensureLoaded(applicationContext)
            UsageTracker.refresh() // un minuit passé sans événement applique les réglages en attente
            LevelUpController.entered() // retour au premier plan : instant où une montée de niveau (crédit de minuit, défi de blocage) est évaluée
            ProtectionMonitor.check(applicationContext)
            if (UsageTracker.state.value.serviceConnected && !MonitorForegroundService.running) {
                MonitorForegroundService.start(applicationContext)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Bord à bord, barres système transparentes à icônes claires (thème toujours sombre).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            CompositionLocalProvider(LocalMotionEnabled provides rememberSystemMotionEnabled()) {
            PushBlockTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val onboardingDone by SettingsRepository.onboardingDone.collectAsStateWithLifecycle()
                    var screen by rememberSaveable { mutableStateOf<Screen?>(null) }
                    var goalKind by rememberSaveable { mutableStateOf(GoalKind.FREE_CHALLENGES) }
                    // Détail d'objectif : une OUVERTURE (depuis l'Accueil) repart de 0 ; le retour d'un détail de jour le retrouve posé.
                    var goalSettled by remember { mutableStateOf(false) }
                    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
                    // Pile des écrans détail de Progrès (métrique, étendue, décalage) : un détail peut en ouvrir un autre (cartes de la Série) ; retour = dépile.
                    val progressStack = remember { mutableStateListOf<ProgressRoute>() }
                    // Écran d'où l'on a ouvert le détail Progrès (le retour y revient) : Accueil, ou détail d'un objectif (jours de la semaine).
                    var progressOrigin by rememberSaveable { mutableStateOf(Screen.HOME) }
                    // Démarrage : onboarding si jamais terminé OU si une permission vitale manque, sinon l'Accueil.
                    LaunchedEffect(onboardingDone) {
                        val done = onboardingDone
                        if (screen == null && done != null) {
                            val status = PermissionChecker.read(applicationContext)
                            screen = if (OnboardingLogic.needsOnboarding(done, status)) Screen.PERMISSIONS else Screen.HOME
                        }
                    }
                    // Release : les écrans développeur sont inaccessibles (même si un état sauvegardé les mentionnait).
                    val current = screen?.let { if (!BuildConfig.DEBUG && it in DEV_SCREENS) Screen.HOME else it }
                    // Entrée sur l'Accueil (retour d'un défi, d'un détail…) : instant où une montée de niveau est évaluée.
                    LaunchedEffect(current) { if (current == Screen.HOME) LevelUpController.entered() }
                    // L'écran de montée de niveau se dessine par-dessus tout le contenu (jamais dans BlockActivity).
                    LevelUpHost(onHome = current == Screen.HOME) {
                    if (current != null) {
                        val firstRun = current == Screen.PERMISSIONS && onboardingDone != true
                        if (current != Screen.PROGRESS_DETAIL) current.parent?.let { parent -> BackHandler(enabled = !firstRun) { screen = parent } }
                        when (current) {
                            Screen.HOME -> {
                                MainShell(
                                    tab = tab,
                                    onTab = { tab = it },
                                    settingsVm = settingsVm,
                                    onPermissions = { screen = Screen.PERMISSIONS },
                                    onDevTools = { screen = Screen.DEV_TOOLS },
                                    onEditHome = { screen = Screen.EDIT_HOME },
                                    onOpenGoal = { goalKind = it; goalSettled = false; screen = Screen.GOAL_DETAIL },
                                    onOpenBadges = { screen = Screen.BADGES },
                                    onOpenProgressDetail = { key, span -> progressStack.clear(); progressStack.add(ProgressRoute(key, span, 0)); progressOrigin = Screen.HOME; screen = Screen.PROGRESS_DETAIL },
                                    onFreeChallenge = { option ->
                                        challengeVm.startFreeChallenge(BlockSettings.config.value, option.pushUps, option.minutes)
                                        screen = Screen.CHALLENGE
                                    },
                                    onBlockedChallenge = { pkg ->
                                        // Même nombre de pompes et même effet qu'à l'écran de blocage.
                                        challengeVm.startChallenge(BlockSettings.config.value, UsageTracker.state.value.challengesToday, pkg)
                                        screen = Screen.CHALLENGE
                                    },
                                )
                                // Q44 : crédit du défi libre resté en attente (processus tué, appli quittée sur le choix) → choix réaffiché.
                                com.pushblock.app.ui.screen.PendingFreeCreditSheet()
                            }
                            Screen.CHALLENGE -> {
                                // Après une mort du processus, le défi n'existe plus : retour à l'Accueil.
                                if (challengeVm.active) {
                                    ChallengeFlowScreen(challengeVm, onClose = { challengeVm.active = false; screen = Screen.HOME })
                                } else {
                                    LaunchedEffect(Unit) { screen = Screen.HOME }
                                }
                            }
                            Screen.EDIT_HOME -> EditHomeScreen(onBack = { screen = Screen.HOME })
                            Screen.PROGRESS_DETAIL -> {
                                val back = { if (progressStack.size > 1) progressStack.removeAt(progressStack.lastIndex) else { progressStack.clear(); screen = progressOrigin; progressOrigin = Screen.HOME } }
                                BackHandler { back() }
                                progressStack.lastOrNull()?.let { r ->
                                    key(progressStack.size, r) {
                                        ProgressDetailScreen(r.key, r.span, r.offset, onBack = { back() }, onOpenMetric = { target, current -> progressStack[progressStack.lastIndex] = current; progressStack.add(target) }, settled = r.played)
                                    }
                                } ?: LaunchedEffect(Unit) { screen = Screen.HOME }
                            }
                            Screen.BADGES -> BadgesScreen(onBack = { screen = Screen.HOME })
                            Screen.GOAL_DETAIL -> GoalDetailScreen(
                                goalKind, onBack = { screen = Screen.HOME }, settled = goalSettled,
                                onOpenDay = { offset ->
                                    goalSettled = true
                                    progressStack.clear(); progressStack.add(ProgressRoute(ProgressMetricKey.STREAK, Span.DAY, offset))
                                    progressOrigin = Screen.GOAL_DETAIL; screen = Screen.PROGRESS_DETAIL
                                },
                                onQuick = {
                                    val o = FreeChallenge.OPTIONS.first()
                                    challengeVm.startFreeChallenge(BlockSettings.config.value, o.pushUps, o.minutes)
                                    screen = Screen.CHALLENGE
                                },
                                onSeries = {
                                    challengeVm.startSeries(BlockSettings.config.value, FreeChallenge.SERIES_PUSHUPS, FreeChallenge.SERIES_SETS, FreeChallenge.SERIES_REWARD_MIN)
                                    screen = Screen.CHALLENGE
                                },
                            )
                            Screen.PERMISSIONS -> OnboardingScreen(
                                done = onboardingDone == true,
                                onDone = {
                                    SettingsRepository.markOnboardingDone(applicationContext)
                                    screen = Screen.HOME
                                },
                                onClose = if (onboardingDone == true) ({ screen = Screen.HOME }) else null,
                            )
                            Screen.DEV_TOOLS -> DeveloperToolsScreen(
                                onOpenDetectorTest = { screen = Screen.DETECTOR_TEST },
                                onOpenIconCheck = { screen = Screen.ICON_CHECK },
                                onBack = { screen = Screen.HOME },
                            )
                            Screen.DETECTOR_TEST -> DetectorTestScreen(
                                onBack = { screen = Screen.DEV_TOOLS },
                                onHistory = { screen = Screen.HISTORY },
                            )
                            Screen.HISTORY -> SessionHistoryScreen(onBack = { screen = Screen.DETECTOR_TEST })
                            Screen.ICON_CHECK -> IconCheckScreen(onBack = { screen = Screen.DEV_TOOLS })
                        }
                    }
                    } // LevelUpHost
                    // Scénarios de l'écran de fin du défi libre (panneau développeur, debug seulement) : par-dessus tout, jamais d'écriture.
                    if (BuildConfig.DEBUG) com.pushblock.app.ui.screen.ResultPreviewHost()
                }
            }
            }
        }
    }
}
