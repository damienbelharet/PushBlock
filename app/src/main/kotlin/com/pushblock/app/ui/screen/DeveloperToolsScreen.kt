package com.pushblock.app.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Outils développeur (7 appuis sur le titre de l'accueil) : test du détecteur et panneau de debug. */
@Composable
fun DeveloperToolsScreen(onOpenDetectorTest: () -> Unit, onOpenStats: () -> Unit, onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Outils développeur", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Les boutons de test modifient directement le minuteur et le défi, sans la règle durcir/assouplir ; " +
                "au prochain démarrage, les réglages de l'écran Réglages reprennent le dessus.",
            style = MaterialTheme.typography.bodySmall,
        )
        Button(onClick = onOpenDetectorTest) { Text("Tester le détecteur") }
        // Provisoire : l'ancien écran Stats revient dans l'onglet Progrès (UI-2).
        OutlinedButton(onClick = onOpenStats) { Text("Stats (ancien écran)") }
        UsageDebugPanel(Modifier.padding(top = 16.dp))
        OutlinedButton(onClick = onBack) { Text("Retour") }
    }
}
