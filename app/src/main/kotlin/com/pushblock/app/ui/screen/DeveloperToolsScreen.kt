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
import androidx.compose.material3.Switch
import com.pushblock.app.BuildConfig
import com.pushblock.app.progress.ObjectiveDebug
import com.pushblock.app.ui.components.DebugSnackbar
import com.pushblock.app.ui.components.PbMessages
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pushblock.app.progress.ProgressDebug
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Outils développeur (7 appuis sur le titre de l'accueil) : test du détecteur et panneau de debug. */
@Composable
fun DeveloperToolsScreen(onOpenDetectorTest: () -> Unit, onOpenIconCheck: () -> Unit, onBack: () -> Unit) {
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
        OutlinedButton(onClick = onOpenIconCheck) { Text("Icônes d'appli (essai)") }
        val fake by ProgressDebug.enabled.collectAsStateWithLifecycle()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Progrès : données factices (mémoire seulement)", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(fake, { ProgressDebug.enabled.value = it })
        }
        // Écran développeur : inaccessible en release (DEV_SCREENS) ; le test explicite garde ces boutons hors du build release.
        if (BuildConfig.DEBUG) {
            OutlinedButton(onClick = { DebugSnackbar.pending.value = PbMessages.NO_JOKER_LEFT; onBack() }) { Text("Essai snackbar : plus de joker") }
            OutlinedButton(onClick = { DebugSnackbar.pending.value = PbMessages.NO_MONITORED_APP; onBack() }) { Text("Essai snackbar : aucune appli surveillée") }
            val sc by ObjectiveDebug.scenario.collectAsStateWithLifecycle()
            OutlinedButton(onClick = { ObjectiveDebug.next() }) { Text("Objectif « sous tes limites » : ${sc?.label ?: "vraies données"} (toucher pour changer)") }
        }
        UsageDebugPanel(Modifier.padding(top = 16.dp))
        OutlinedButton(onClick = onBack) { Text("Retour") }
    }
}
