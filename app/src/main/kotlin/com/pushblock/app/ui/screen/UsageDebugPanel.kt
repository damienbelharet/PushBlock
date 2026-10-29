package com.pushblock.app.ui.screen

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.pushblock.app.block.BlockConfig
import com.pushblock.app.block.BlockSettings
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pushblock.app.usage.EventLogEntry
import com.pushblock.app.usage.UsageStore
import com.pushblock.app.usage.UsageTracker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Écran de debug de l'étape 4 : état du service et du minuteur d'usage. */
@Composable
fun UsageDebugPanel(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val state by UsageTracker.state.collectAsStateWithLifecycle()
    val events by UsageTracker.events.collectAsStateWithLifecycle()
    var showEvents by remember { mutableStateOf(false) }
    val block by BlockSettings.config.collectAsStateWithLifecycle()
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    val disableCount by remember { UsageStore.disableCount(context) }.collectAsStateWithLifecycle(0)
    var autoTime by remember { mutableStateOf(true) }
    LaunchedEffect(state.usedMs / 5000) {
        autoTime = Settings.Global.getInt(context.contentResolver, Settings.Global.AUTO_TIME, 1) != 0
    }
    LaunchedEffect(Unit) {
        UsageTracker.ensureLoaded(context)
        BlockSettings.ensureLoaded(context)
    }
    // Horloge locale de l'écran, seulement tant qu'une grâce est en cours.
    LaunchedEffect(state.graceUntilMs) {
        while (System.currentTimeMillis() < state.graceUntilMs) {
            nowMs = System.currentTimeMillis()
            delay(500)
        }
        nowMs = System.currentTimeMillis()
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Minuteur d'usage (debug)", style = MaterialTheme.typography.titleMedium)
        Text("Service d'accessibilité : ${if (state.serviceConnected) "ACTIF" else "inactif"}")
        OutlinedButton(
            onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
        ) { Text("Ouvrir les réglages d'accessibilité") }
        Text("Appli au premier plan : ${state.foregroundPackage ?: "—"}")
        Text("Écran : ${if (state.screenOn) "allumé" else "éteint"} · comptage : ${if (state.counting) "en cours" else "arrêté"}")
        Text("Verrouillage : ${if (state.keyguardLocked) "verrouillé" else "déverrouillé"}")
        Text("Cumul du jour : ${mmss(state.usedMs)}")
        Text("Seuil : ${mmss(state.thresholdMs)}")
        Text("blockRequired : ${state.blockRequired}")
        val graceLeft = state.graceUntilMs - nowMs
        Text(if (graceLeft > 0) "Grâce : ${mmss(graceLeft)} restantes" else "Grâce : aucune")
        if (state.graceUntilMs > nowMs && state.blockRequired) Text("Urgence : ${mmss(state.graceUntilMs - nowMs)} restantes")
        Text("Urgences restantes : ${state.emergencyLeft} / ${state.emergencyPerDay} (durée ${block.emergencyMs / 1000} s)")
        Text("Désactivations de l'accessibilité : $disableCount")
        if (!autoTime) Text("⚠ Heure automatique désactivée : l'horloge peut être modifiée à la main", color = MaterialTheme.colorScheme.error)
        Text("Défi : ${block.requiredPushUps} pompes · grâce ${block.graceMs / 1000} s · mode ${block.lastMode.name}")
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { UsageTracker.resetAfterChallenge() }) { Text("Remise à zéro") }
            Button(onClick = { UsageTracker.simulateMidnight() }) { Text("Simuler minuit") }
        }
        Button(onClick = { UsageTracker.setThreshold(60_000L) }) { Text("Seuil = 1 min (test)") }
        Button(onClick = { BlockSettings.update(context) { it.copy(requiredPushUps = 3) } }) { Text("N pompes = 3 (test)") }
        Button(onClick = { BlockSettings.update(context) { it.copy(graceMs = 30_000L) } }) { Text("Grâce = 30 s (test)") }
        OutlinedButton(
            onClick = {
                BlockSettings.update(context) {
                    it.copy(requiredPushUps = BlockConfig.DEFAULT_PUSHUPS, graceMs = BlockConfig.DEFAULT_GRACE_MS)
                }
            },
        ) { Text("Défi par défaut (10 pompes, grâce 0)") }
        Button(onClick = { BlockSettings.update(context) { it.copy(emergencyMs = 30_000L) } }) { Text("Durée d'urgence = 30 s (test)") }
        OutlinedButton(onClick = { BlockSettings.update(context) { it.copy(emergencyMs = BlockConfig.DEFAULT_EMERGENCY_MS) } }) {
            Text("Durée d'urgence par défaut (5 min)")
        }
        Button(onClick = { UsageTracker.reloadEmergencies() }) { Text("Recharger les urgences") }
        Button(onClick = { UsageTracker.forceBlock() }) { Text("Forcer le blocage") }
        OutlinedButton(onClick = { showEvents = !showEvents }) {
            Text("${if (showEvents) "Masquer" else "Afficher"} le journal (${events.size} événements)")
        }
        if (showEvents) events.forEach { Text(it.line(), style = MaterialTheme.typography.bodySmall) }
    }
}

private fun mmss(ms: Long): String {
    val s = ms / 1000
    return "%02d:%02d".format(s / 60, s % 60)
}

private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.FRANCE)

private fun EventLogEntry.line(): String {
    val cls = className?.substringAfterLast('.') ?: "—"
    return "${timeFormat.format(Date(timeMs))} ${if (accepted) "✔" else "✘"} ${packageName ?: "—"} / $cls — $reason"
}
