package com.pushblock.app.ui.screen

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pushblock.app.pushup.ViewMode
import com.pushblock.app.settings.AppSettings
import com.pushblock.app.settings.MonitorableApps
import com.pushblock.app.settings.SettingsRepository
import com.pushblock.app.settings.SettingsState
import com.pushblock.app.usage.UsageTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state by SettingsRepository.state.collectAsStateWithLifecycle()
    val usage by UsageTracker.state.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf(false) }
    val req = state.requested
    fun change(f: (AppSettings) -> AppSettings) = SettingsRepository.request(context, f(SettingsRepository.state.value.requested))

    if (picking) {
        AppPickerScreen(state, onToggle = { pkg, on -> change { it.copy(packages = if (on) it.packages + pkg else it.packages - pkg) } }, onBack = { picking = false })
        return
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Réglages", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Ce qui durcit la règle s'applique tout de suite. Ce qui l'assouplit est enregistré et ne s'applique qu'au prochain minuit.",
            style = MaterialTheme.typography.bodySmall,
        )
        if (usage.blockRequired) {
            Text("Blocage en cours : les réglages sont consultables, mais rien ne peut lever le blocage.", color = StatusRed)
        }

        SliderSetting("Seuil quotidien", state.active.thresholdMin, req.thresholdMin, AppSettings.THRESHOLD_RANGE, "min") { v ->
            change { it.copy(thresholdMin = v) }
        }
        SliderSetting("Pompes par défi", state.active.pushUps, req.pushUps, AppSettings.PUSHUPS_RANGE, "") { v ->
            change { it.copy(pushUps = v) }
        }
        SliderSetting("Urgences par jour", state.active.emergencyPerDay, req.emergencyPerDay, AppSettings.EMERGENCY_PER_DAY_RANGE, "") { v ->
            change { it.copy(emergencyPerDay = v) }
        }
        SliderSetting("Durée d'une urgence", state.active.emergencyMin, req.emergencyMin, AppSettings.EMERGENCY_MIN_RANGE, "min") { v ->
            change { it.copy(emergencyMin = v) }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Applis surveillées : ${state.active.packages.size}", style = MaterialTheme.typography.titleMedium)
            state.pendingFor("Applis surveillées")?.let { Text("${state.packagesPendingRemoval().size} retirée(s) demain", color = StatusRed, style = MaterialTheme.typography.bodySmall) }
            OutlinedButton(onClick = { picking = true }) { Text("Choisir les applis") }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Mode caméra par défaut", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = req.defaultMode == ViewMode.FRONT, onClick = { change { it.copy(defaultMode = ViewMode.FRONT) } }, label = { Text("FACE") })
                FilterChip(selected = req.defaultMode == ViewMode.PROFILE, onClick = { change { it.copy(defaultMode = ViewMode.PROFILE) } }, label = { Text("PROFIL") })
            }
        }

        SwitchSetting("Difficulté progressive (+5 pompes par défi, max 30)", req.progressive, state.pendingFor("Difficulté progressive")?.text()) { v ->
            change { it.copy(progressive = v) }
        }
        SwitchSetting("Bip à chaque pompe", req.beep, null) { v -> change { it.copy(beep = v) } }

        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Retour") }
    }
}

/** Curseur avec brouillon local : le réglage n'est validé qu'au relâchement (un glissement ne durcit pas par accident). */
@Composable
private fun SliderSetting(
    title: String, active: Int, requested: Int, range: IntRange, unit: String,
    onCommit: (Int) -> Unit,
) {
    var draft by remember(requested) { mutableFloatStateOf(requested.toFloat()) }
    val unitText = if (unit.isEmpty()) "" else " $unit"
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Text("$title : ${draft.toInt()}$unitText", style = MaterialTheme.typography.titleMedium)
        Slider(
            value = draft,
            onValueChange = { draft = it },
            onValueChangeFinished = { onCommit(draft.toInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first - 1).coerceAtLeast(0),
        )
        if (active != requested) Text("$active → $requested$unitText demain", color = StatusRed, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SwitchSetting(title: String, checked: Boolean, pending: String?, onChange: (Boolean) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, Modifier.weight(1f).padding(end = 12.dp))
            Switch(checked = checked, onCheckedChange = onChange)
        }
        pending?.let { Text(it, color = StatusRed, style = MaterialTheme.typography.bodySmall) }
    }
}

private data class AppEntry(val pkg: String, val label: String, val installed: Boolean = true)

@Composable
private fun AppPickerScreen(state: SettingsState, onToggle: (String, Boolean) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    var query by remember { mutableStateOf("") }
    // PushBlock, lanceur, Téléphone, SMS, Réglages et systemui : jamais proposés (non cochables).
    var forbidden by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            forbidden = MonitorableApps.forbidden(context)
            apps = launchableApps(context).filter { it.pkg !in forbidden }
        }
    }

    val checked = state.requested.packages
    val removing = state.packagesPendingRemoval()
    // Les applis surveillées mais non installées restent listées pour pouvoir être décochées.
    val all = (apps ?: emptyList()).let { list ->
        val known = list.map { it.pkg }.toSet()
        list + (state.active.packages + checked).filter { it !in known && it !in forbidden }.map { AppEntry(it, it, installed = false) }
    }.sortedWith(compareByDescending<AppEntry> { it.pkg in checked }.thenBy { it.label.lowercase() })
    val shown = all.filter { query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true) }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Applis surveillées", style = MaterialTheme.typography.headlineMedium)
        Text("Une appli ajoutée est surveillée tout de suite ; une appli retirée l'est encore jusqu'à minuit.", style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(query, { query = it }, label = { Text("Rechercher") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        if (apps == null) Text("Chargement…")
        LazyColumn(Modifier.weight(1f)) {
            items(shown, key = { it.pkg }) { app ->
                val on = app.pkg in checked
                Row(
                    Modifier.fillMaxWidth().clickable { onToggle(app.pkg, !on) }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = on, onCheckedChange = { onToggle(app.pkg, it) })
                    Column {
                        Text(app.label + if (!app.installed) " (non installée)" else "")
                        if (app.pkg in removing) Text("retrait demain", color = StatusRed, style = MaterialTheme.typography.bodySmall)
                        else Text(app.pkg, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Retour") }
    }
}

private fun launchableApps(context: Context): List<AppEntry> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        .map { AppEntry(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
        .distinctBy { it.pkg }
}
