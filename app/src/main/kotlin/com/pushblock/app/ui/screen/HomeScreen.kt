package com.pushblock.app.ui.screen

import com.pushblock.app.BuildConfig
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pushblock.app.permissions.PermissionChecker
import com.pushblock.app.settings.AppLabels
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.usage.UsageTracker

/** Appuis sur le titre pour ouvrir les outils développeur (comme les options développeur Android). */
const val DEV_TAPS = 7

@Composable
fun HomeScreen(
    onPermissions: () -> Unit,
    onSettings: () -> Unit,
    onStats: () -> Unit,
    onDevTools: () -> Unit,
) {
    val context = LocalContext.current
    val usage by UsageTracker.state.collectAsStateWithLifecycle()
    val stats by StatsRepository.data.collectAsStateWithLifecycle()
    var perms by remember { mutableStateOf(PermissionChecker.read(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { perms = PermissionChecker.read(context) }

    var taps by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableLongStateOf(0L) }
    val today = stats.today(StatsRepository.todayEpoch())
    val protectedOk = perms.canFinish

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "PushBlock",
            style = MaterialTheme.typography.headlineMedium,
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

        Card(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = if (protectedOk) Color(0xFFE8F5E9) else Color(0xFFFFEBEE)),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (protectedOk) "Protection active" else "Protection incomplète",
                    style = MaterialTheme.typography.titleLarge,
                    color = if (protectedOk) StatusGreen else StatusRed,
                )
                if (!protectedOk) {
                    Text("Manque : ${perms.missing.joinToString(", ")}", color = Color.Black)
                    Button(onClick = onPermissions) { Text("Corriger") }
                } else if (!perms.batteryExempt) {
                    Text("Conseil : désactive l'optimisation de batterie pour une surveillance fiable.", color = Color.Black, style = MaterialTheme.typography.bodySmall)
                }
                if (usage.usage.isEmpty()) Text("Aucune appli surveillée", color = Color.Black)
                // Une ligne par appli surveillée : temps restant avant son blocage, ou « bloquée ».
                usage.usage.forEach { (pkg, u) ->
                    val blocked = usage.isBlocked(pkg)
                    Text(
                        "${AppLabels.of(pkg)} : ${if (blocked) "bloquée" else duration(u.remainingMs)}",
                        color = if (blocked) StatusRed else Color.Black,
                    )
                }
                Text("Défis réussis aujourd'hui : ${today.challenges}", color = Color.Black)
                Text("Urgences restantes : ${usage.emergencyLeft} / ${usage.emergencyPerDay}", color = Color.Black)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onSettings, modifier = Modifier.weight(1f)) { Text("Réglages") }
            Button(onClick = onStats, modifier = Modifier.weight(1f)) { Text("Stats") }
        }
        OutlinedButton(onClick = onPermissions, modifier = Modifier.fillMaxWidth()) { Text("Permissions") }
    }
}

/** « 12 min 05 s », « 45 s ». */
fun duration(ms: Long): String {
    val s = ms / 1000
    return if (s >= 60) "${s / 60} min %02d s".format(s % 60) else "$s s"
}
