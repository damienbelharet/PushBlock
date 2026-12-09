package com.pushblock.app.ui.screen

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import com.pushblock.app.settings.AppLabels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.pushblock.app.block.BlockConfig
import com.pushblock.app.block.BlockSettings
import com.pushblock.app.block.FreeChallenge
import com.pushblock.app.levelup.LevelUpController
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.time.ClockState
import com.pushblock.app.xp.AppEligibility
import com.pushblock.app.xp.BadgeFamilies
import com.pushblock.app.xp.XpCurve
import com.pushblock.app.xp.XpRepository
import com.pushblock.app.xp.XpRules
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
    val debugScope = rememberCoroutineScope()
    val state by UsageTracker.state.collectAsStateWithLifecycle()
    val events by UsageTracker.events.collectAsStateWithLifecycle()
    var showEvents by remember { mutableStateOf(false) }
    val block by BlockSettings.config.collectAsStateWithLifecycle()
    val xp by XpRepository.state.collectAsStateWithLifecycle()
    // elapsedRealtime : base de la grâce affichée.
    var nowMs by remember { mutableStateOf(ClockState.elapsedNow()) }
    val trustedDay by ClockState.today.collectAsStateWithLifecycle()
    val disableCount by remember { UsageStore.disableCount(context) }.collectAsStateWithLifecycle(0)
    // Bloc « Horloge » (§18.1) : état publié par l'horloge de confiance, jamais lu directement sur le téléphone.
    val clock by ClockState.status.collectAsStateWithLifecycle()
    val stats by StatsRepository.data.collectAsStateWithLifecycle()
    var choosingBlock by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        UsageTracker.ensureLoaded(context)
        BlockSettings.ensureLoaded(context)
    }
    // Horloge locale de l'écran, seulement tant qu'une grâce est en cours.
    val lastGrace = state.graceUntilElapsed.values.maxOrNull() ?: 0L
    LaunchedEffect(lastGrace) {
        while (ClockState.elapsedNow() < lastGrace) {
            nowMs = ClockState.elapsedNow()
            delay(500)
        }
        nowMs = ClockState.elapsedNow()
    }

    if (choosingBlock) {
        AlertDialog(
            onDismissRequest = { choosingBlock = false },
            title = { Text("Forcer le blocage de quelle appli ?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    state.usage.keys.forEach { pkg ->
                        OutlinedButton(onClick = { UsageTracker.forceBlock(pkg); choosingBlock = false }, modifier = Modifier.fillMaxWidth()) {
                            Text(AppLabels.of(pkg))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { choosingBlock = false }) { Text("Annuler") } },
        )
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ClockStatusBlock(clock, trustedDay?.let { stats.days[it]?.unmonitoredMs ?: 0L }, Modifier.padding(bottom = 12.dp))
        Text("Minuteur d'usage (debug)", style = MaterialTheme.typography.titleMedium)
        Text("Service d'accessibilité : ${if (state.serviceConnected) "ACTIF" else "inactif"}")
        OutlinedButton(
            onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
        ) { Text("Ouvrir les réglages d'accessibilité") }
        Text("Appli au premier plan : ${state.foregroundPackage ?: "—"}")
        Text("Écran : ${if (state.screenOn) "allumé" else "éteint"} · comptage : ${if (state.counting) "en cours" else "arrêté"}")
        Text("Verrouillage : ${if (state.keyguardLocked) "verrouillé" else "déverrouillé"}")
        state.usage.forEach { (pkg, u) ->
            val graceLeft = state.graceEndElapsed(pkg) - nowMs
            Text(
                "${AppLabels.of(pkg)} : cumul ${mmss(u.usedMs)} / seuil ${mmss(u.thresholdMs)}" +
                    (if (u.bonusMs > 0) " + défi libre ${mmss(u.bonusMs)} = ${mmss(u.dayLimitMs)}" else "") +
                    " · catégorie ${AppEligibility.categoryOf(pkg)} (${if (AppEligibility.isEligible(pkg)) "éligible" else "non éligible"})" +
                    (if (state.isBlocked(pkg)) " · BLOQUÉE" else "") +
                    (if (graceLeft > 0) " · grâce ${mmss(graceLeft)}" else ""),
            )
        }
        Text("Jokers restants : ${state.emergencyLeft} / ${state.emergencyPerDay} (durée ${block.emergencyMs / 1000} s)")
        Text("Désactivations de l'accessibilité : $disableCount")
        Text("Défis réussis aujourd'hui : ${state.challengesToday}")
        Text("Défi : ${block.requiredPushUps} pompes · grâce ${block.graceMs / 1000} s · mode ${block.lastMode.name}")
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { UsageTracker.resetAll() }) { Text("Remise à zéro (toutes)") }
            Button(onClick = { UsageTracker.simulateMidnight() }) { Text("Simuler minuit") }
        }
        Button(onClick = { UsageTracker.setAllThresholds(60_000L) }) { Text("Seuil = 1 min (toutes, test)") }
        Button(onClick = { BlockSettings.update(context) { it.copy(requiredPushUps = 3) } }) { Text("N pompes = 3 (test)") }
        Button(onClick = { BlockSettings.update(context) { it.copy(graceMs = 30_000L) } }) { Text("Grâce = 30 s (test)") }
        OutlinedButton(
            onClick = {
                BlockSettings.update(context) {
                    it.copy(requiredPushUps = BlockConfig.DEFAULT_PUSHUPS, graceMs = BlockConfig.DEFAULT_GRACE_MS)
                }
            },
        ) { Text("Défi par défaut (10 pompes, grâce 0)") }
        Button(onClick = { BlockSettings.update(context) { it.copy(emergencyMs = 30_000L) } }) { Text("Durée de joker = 30 s (test)") }
        OutlinedButton(onClick = { BlockSettings.update(context) { it.copy(emergencyMs = BlockConfig.DEFAULT_EMERGENCY_MS) } }) {
            Text("Durée de joker par défaut (5 min)")
        }
        Button(onClick = { UsageTracker.reloadEmergencies() }) { Text("Recharger les jokers") }
        Button(onClick = { choosingBlock = true }, enabled = state.usage.isNotEmpty()) { Text("Forcer le blocage…") }
        Text("Parcours et défi libre (debug)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
        Text("XP : ${xp.totalXp} · niveau ${xp.level} (${xp.progress.xpInto} / ${xp.progress.xpSpan}) · pompes ${xp.pushUps} · paliers ${xp.tiersObtained}/${BadgeFamilies.totalTiers}")
        Text("Défi libre : ${state.freeCreditMs / 60_000L} / ${FreeChallenge.DAILY_CAP_MS / 60_000L} min gagnées aujourd'hui" +
            (if (state.freePendingMs > 0) " · ${mmss(state.freePendingMs)} en attente d'une appli" else ""))
        // Écritures d'XP : jour de confiance seulement, boutons inactifs avant le premier avancement de l'horloge.
        val day = trustedDay
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { day?.let { XpRepository.debugAddXp(context, 50, it, debugNowMs()) } }, enabled = day != null) { Text("+50 XP") }
            Button(onClick = { day?.let { XpRepository.debugAddXp(context, 500, it, debugNowMs()) } }, enabled = day != null) { Text("+500 XP") }
        }
        Button(onClick = {
            val p = xp.progress
            day?.let { XpRepository.debugAddXp(context, (p.remaining - 5).coerceAtLeast(1), it, debugNowMs()) }
        }, enabled = day != null) { Text("XP = niveau suivant − 5 (puis un défi libre)") }
        Button(
            onClick = { day?.let { XpRepository.debugAddXp(context, XpCurve.xpForLevel(XpRules.LAST_PATH_LEVEL) - xp.totalXp, it, debugNowMs()) } },
            enabled = day != null && xp.level < XpRules.LAST_PATH_LEVEL,
        ) { Text("Aller au niveau 50") }
        Button(onClick = { day?.let { XpRepository.debugUnlockNextBadge(context, it, debugNowMs()) } }, enabled = day != null && xp.tiersObtained < BadgeFamilies.totalTiers) {
            Text("Débloquer le prochain palier")
        }
        OutlinedButton(onClick = { day?.let { d -> debugScope.launch { XpRepository.debugReset(context, d) } } }, enabled = day != null) {
            Text("Réinitialiser l'XP (journal vidé, départ aujourd'hui)")
        }
        Button(onClick = { UsageTracker.resetFreeCredit() }) { Text("Remettre à 0 le temps gagné aujourd'hui (plafond)") }
        Text("Montée de niveau (debug)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
        Text("Joue l'écran par-dessus celui-ci, sans toucher à l'XP réelle ni au dernier niveau vu.", style = MaterialTheme.typography.bodySmall)
        LevelUpScenarios.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { s ->
                    Button(onClick = { LevelUpController.play(s.from, s.to) }, modifier = Modifier.weight(1f)) { Text("${s.from} → ${s.to}") }
                }
            }
        }
        Text("7→8 niveau normal · 6→9 plusieurs · 9→10 changement de rang · 8→11 plusieurs + rang · 1→50 gros saut · 49→50 Gigachad", style = MaterialTheme.typography.bodySmall)
        Text("Écran de fin du défi libre (debug)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
        Text("Ouvre l'écran avec des valeurs fabriquées, sans toucher à l'XP réelle, au dernier niveau vu ni à la mémoire d'XP vue.", style = MaterialTheme.typography.bodySmall)
        com.pushblock.app.mouvement.ResultPreviewController.cases.forEach { c ->
            Button(onClick = { com.pushblock.app.mouvement.ResultPreviewController.play(c) }, modifier = Modifier.fillMaxWidth()) { Text(c.label) }
        }
        Text("Surcouche du plan B (debug)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
        Text("Affiche la surcouche 5 s (ou jusqu'à un appui), sans rien bloquer. Exige le service d'accessibilité actif.", style = MaterialTheme.typography.bodySmall)
        Button(onClick = { com.pushblock.app.service.OverlayPreview.request() }, enabled = state.serviceConnected, modifier = Modifier.fillMaxWidth()) { Text("Afficher la surcouche") }
        OutlinedButton(onClick = { showEvents = !showEvents }) {
            Text("${if (showEvents) "Masquer" else "Afficher"} le journal (${events.size} événements)")
        }
        if (showEvents) events.forEach { Text(it.line(), style = MaterialTheme.typography.bodySmall) }
    }
}

/** Les six scénarios de la maquette de montée de niveau. */
data class LevelUpScenario(val from: Int, val to: Int)

val LevelUpScenarios = listOf(7 to 8, 6 to 9, 9 to 10, 8 to 11, 1 to 50, 49 to 50).map { LevelUpScenario(it.first, it.second) }

private fun mmss(ms: Long): String {
    val s = ms / 1000
    return "%02d:%02d".format(s / 60, s % 60)
}

private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.FRANCE)

/** Instant des entrées d'XP du panneau développeur : heure de confiance estimée (phase 4a), jamais l'horloge du téléphone. */
private fun debugNowMs(): Long = ClockState.estimateNowMs() ?: Long.MIN_VALUE

private fun EventLogEntry.line(): String {
    val cls = className?.substringAfterLast('.') ?: "—"
    return "${timeFormat.format(Date(timeMs))} ${if (accepted) "✔" else "✘"} ${packageName ?: "—"} / $cls — $reason"
}
