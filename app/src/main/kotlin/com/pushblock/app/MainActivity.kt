package com.pushblock.app

import android.os.Bundle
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
import com.pushblock.app.ui.screen.DetectorTestScreen
import com.pushblock.app.ui.screen.SessionHistoryScreen
import com.pushblock.app.ui.screen.UsageDebugPanel
import com.pushblock.app.ui.theme.PushBlockTheme

class MainActivity : ComponentActivity() {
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
        UsageDebugPanel(Modifier.padding(top = 24.dp))
    }
}
