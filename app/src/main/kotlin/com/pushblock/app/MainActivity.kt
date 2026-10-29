package com.pushblock.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.pushblock.app.service.MonitorForegroundService
import com.pushblock.app.service.ProtectionMonitor
import com.pushblock.app.settings.SettingsRepository
import com.pushblock.app.ui.screen.DetectorTestScreen
import com.pushblock.app.ui.screen.DeveloperToolsScreen
import com.pushblock.app.ui.screen.HomeScreen
import com.pushblock.app.ui.screen.PermissionsScreen
import com.pushblock.app.ui.screen.SessionHistoryScreen
import com.pushblock.app.ui.screen.SettingsScreen
import com.pushblock.app.ui.screen.SettingsViewModel
import com.pushblock.app.ui.screen.StatsScreen
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.usage.UsageTracker
import kotlinx.coroutines.launch

/** Écrans de l'appli ; [parent] = destination du bouton retour. */
enum class Screen(val parent: Screen?) {
    HOME(null), PERMISSIONS(HOME), SETTINGS(HOME), STATS(HOME),
    DEV_TOOLS(HOME), DETECTOR_TEST(DEV_TOOLS), HISTORY(DETECTOR_TEST),
}

/** Écrans réservés à la version debug. */
private val DEV_SCREENS = setOf(Screen.DEV_TOOLS, Screen.DETECTOR_TEST, Screen.HISTORY)

class MainActivity : ComponentActivity() {
    private val settingsVm: SettingsViewModel by viewModels()

    /** Retour au premier plan : relance le service de premier plan si besoin et revérifie la protection. */
    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            UsageTracker.ensureLoaded(applicationContext)
            UsageTracker.refresh() // un minuit passé sans événement applique les réglages en attente
            ProtectionMonitor.check(applicationContext)
            if (UsageTracker.state.value.serviceConnected && !MonitorForegroundService.running) {
                MonitorForegroundService.start(applicationContext)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PushBlockTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val onboardingDone by SettingsRepository.onboardingDone.collectAsStateWithLifecycle()
                    var screen by rememberSaveable { mutableStateOf<Screen?>(null) }
                    // Premier lancement : parcours des permissions avant l'accueil.
                    LaunchedEffect(onboardingDone) {
                        if (screen == null && onboardingDone != null) screen = if (onboardingDone == true) Screen.HOME else Screen.PERMISSIONS
                    }
                    // Release : les écrans développeur sont inaccessibles (même si un état sauvegardé les mentionnait).
                    val current = screen?.let { if (!BuildConfig.DEBUG && it in DEV_SCREENS) Screen.HOME else it }
                    if (current != null) {
                        val firstRun = current == Screen.PERMISSIONS && onboardingDone != true
                        current.parent?.let { parent -> BackHandler(enabled = !firstRun) { screen = parent } }
                        when (current) {
                            Screen.HOME -> HomeScreen(
                                onPermissions = { screen = Screen.PERMISSIONS },
                                onSettings = { screen = Screen.SETTINGS },
                                onStats = { screen = Screen.STATS },
                                onDevTools = { screen = Screen.DEV_TOOLS },
                            )
                            Screen.PERMISSIONS -> PermissionsScreen(
                                onDone = {
                                    SettingsRepository.markOnboardingDone(applicationContext)
                                    screen = Screen.HOME
                                },
                                onBack = if (onboardingDone == true) ({ screen = Screen.HOME }) else null,
                            )
                            Screen.SETTINGS -> SettingsScreen(settingsVm, onBack = { screen = Screen.HOME })
                            Screen.STATS -> StatsScreen(onBack = { screen = Screen.HOME })
                            Screen.DEV_TOOLS -> DeveloperToolsScreen(
                                onOpenDetectorTest = { screen = Screen.DETECTOR_TEST },
                                onBack = { screen = Screen.HOME },
                            )
                            Screen.DETECTOR_TEST -> DetectorTestScreen(
                                onBack = { screen = Screen.DEV_TOOLS },
                                onHistory = { screen = Screen.HISTORY },
                            )
                            Screen.HISTORY -> SessionHistoryScreen(onBack = { screen = Screen.DETECTOR_TEST })
                        }
                    }
                }
            }
        }
    }
}
