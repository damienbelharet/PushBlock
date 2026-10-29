package com.pushblock.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.pushblock.app.service.MonitorForegroundService
import com.pushblock.app.service.ProtectionMonitor
import com.pushblock.app.usage.UsageTracker
import kotlinx.coroutines.launch
import com.pushblock.app.ui.screen.DetectorTestScreen
import com.pushblock.app.ui.screen.SessionHistoryScreen
import com.pushblock.app.ui.screen.UsageDebugPanel
import com.pushblock.app.ui.theme.PushBlockTheme

class MainActivity : ComponentActivity() {
    /** Retour au premier plan : relance le service de premier plan si besoin et revérifie la protection. */
    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            UsageTracker.ensureLoaded(applicationContext)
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
                    var showTest by rememberSaveable { mutableStateOf(false) }
                    var showHistory by rememberSaveable { mutableStateOf(false) }
                    if (showTest && showHistory) {
                        BackHandler { showHistory = false }
                        SessionHistoryScreen(onBack = { showHistory = false })
                    } else if (showTest) {
                        BackHandler { showTest = false }
                        DetectorTestScreen(onBack = { showTest = false }, onHistory = { showHistory = true })
                    } else {
                        HomePlaceholder(onOpenDetectorTest = { showTest = true })
                    }
                }
            }
        }
    }
}

/** Accueil provisoire : remplacé par l'écran de permissions à l'étape 7. */
@Composable
private fun HomePlaceholder(onOpenDetectorTest: () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("PushBlock", style = MaterialTheme.typography.headlineMedium)
        Text("Étape 3 : test du détecteur de pompes", Modifier.padding(vertical = 12.dp))
        Button(onClick = onOpenDetectorTest) { Text("Tester le détecteur") }
        NotificationPermissionButton()
        UsageDebugPanel(Modifier.padding(top = 24.dp))
    }
}

/** Demande POST_NOTIFICATIONS (Android 13+) tant qu'elle n'est pas accordée. */
@Composable
private fun NotificationPermissionButton() {
    val context = LocalContext.current
    fun granted() = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    var ok by remember { mutableStateOf(granted()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok = it }
    if (!ok) {
        Button(onClick = { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }, modifier = Modifier.padding(top = 8.dp)) {
            Text("Autoriser les notifications")
        }
    }
}
