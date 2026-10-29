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
import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.TextButton
import com.pushblock.app.settings.AppLabels
import kotlin.math.roundToInt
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
fun SettingsScreen(vm: SettingsViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val state by SettingsRepository.state.collectAsStateWithLifecycle()
    val usage by UsageTracker.state.collectAsStateWithLifecycle()
    val edited by vm.edited.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }

    // Le brouillon : une copie locale. Rien n'est appliqué avant « Confirmer ».
    val draft = edited ?: state.requested
    val dirty = edited?.let { state.isDirty(it) } == true
    fun change(f: (AppSettings) -> AppSettings) = vm.edit(f)
    fun requestBack() = if (dirty) leaving = true else { vm.reset(); onBack() }

    BackHandler { if (picking) picking = false else requestBack() }

    if (picking) {
        AppPickerScreen(
            state, draft.apps.keys,
            onToggle = { pkg, on ->
                change { it.copy(apps = if (on) it.apps + (pkg to (state.active.apps[pkg] ?: AppSettings.DEFAULT_THRESHOLD_MIN)) else it.apps - pkg) }
            },
            onBack = { picking = false },
        )
        return
    }

    if (leaving) {
        AlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text("Abandonner les modifications ?") },
            text = { Text("Les changements du brouillon n'ont pas été validés : rien ne sera appliqué.") },
            confirmButton = { TextButton(onClick = { leaving = false; vm.reset(); onBack() }) { Text("Abandonner") } },
            dismissButton = { TextButton(onClick = { leaving = false }) { Text("Continuer") } },
        )
    }
    if (confirming) {
        val changes = state.changes(draft)
        val now = changes.filter { it.immediate }
        val tomorrow = changes.filterNot { it.immediate }
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Valider les modifications ?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (now.isNotEmpty()) {
                        Text("Appliqué immédiatement", style = MaterialTheme.typography.titleSmall)
                        now.forEach { Text("• ${it.text()}") }
                    }
                    if (tomorrow.isNotEmpty()) {
                        Text("Appliqué demain", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                        tomorrow.forEach { Text("• ${it.text()}") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    SettingsRepository.request(context, draft)
                    vm.reset()
                }) { Text("Confirmer") }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Revenir") } },
        )
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Réglages", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Tes modifications restent dans un brouillon jusqu'à « Valider ». Ce qui durcit la règle s'applique tout de suite. " +
                "Ce qui l'assouplit n'est appliqué qu'au prochain minuit.",
            style = MaterialTheme.typography.bodySmall,
        )
        if (usage.anyBlocked) {
            Text("Blocage en cours : les réglages sont consultables, mais rien ne peut lever le blocage.", color = StatusRed)
        }

        val pending = state.pending()
        if (pending.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("En attente pour demain", style = MaterialTheme.typography.titleMedium)
                pending.forEach { Text("${it.label} : ${it.text()}", color = StatusRed, style = MaterialTheme.typography.bodySmall) }
                OutlinedButton(onClick = { change { state.cancelPendingIn(it) } }) { Text("Annuler les changements en attente") }
            }
        }

        SliderSetting("Pompes par défi", draft.pushUps, AppSettings.PUSHUPS_RANGE, "", state.pendingFor("Pompes par défi")?.text()) { v ->
            change { it.copy(pushUps = v) }
        }
        SliderSetting("Urgences par jour", draft.emergencyPerDay, AppSettings.EMERGENCY_PER_DAY_RANGE, "", state.pendingFor("Urgences par jour")?.text()) { v ->
            change { it.copy(emergencyPerDay = v) }
        }
        SliderSetting("Durée d'une urgence", draft.emergencyMin, AppSettings.EMERGENCY_MIN_RANGE, "min", state.pendingFor("Durée d'une urgence")?.text()) { v ->
            change { it.copy(emergencyMin = v) }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Applis surveillées : ${draft.apps.size}", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = { picking = true }) { Text("Choisir les applis") }
        }
        // Un seuil quotidien propre à chaque appli cochée.
        draft.apps.keys.sortedBy { AppLabels.of(it).lowercase() }.forEach { pkg ->
            val pend = state.pendingThresholdFor(pkg)?.let { "${state.active.apps[pkg]} → $it min demain" }
            SliderSetting("Seuil ${AppLabels.of(pkg)}", draft.apps.getValue(pkg), AppSettings.THRESHOLD_RANGE, "min", pend) { v ->
                change { it.copy(apps = it.apps + (pkg to v)) }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Mode caméra par défaut", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = draft.defaultMode == ViewMode.FRONT, onClick = { change { it.copy(defaultMode = ViewMode.FRONT) } }, label = { Text("FACE") })
                FilterChip(selected = draft.defaultMode == ViewMode.PROFILE, onClick = { change { it.copy(defaultMode = ViewMode.PROFILE) } }, label = { Text("PROFIL") })
            }
        }

        SwitchSetting("Difficulté progressive (+5 pompes par défi, max 30)", draft.progressive, state.pendingFor("Difficulté progressive")?.text()) { v ->
            change { it.copy(progressive = v) }
        }
        SwitchSetting("Bip à chaque pompe", draft.beep, null) { v -> change { it.copy(beep = v) } }

        Button(onClick = { confirming = true }, enabled = dirty, modifier = Modifier.fillMaxWidth()) { Text("Valider") }
        OutlinedButton(onClick = { vm.reset() }, enabled = dirty, modifier = Modifier.fillMaxWidth()) { Text("Annuler les modifications") }
        OutlinedButton(onClick = ::requestBack, modifier = Modifier.fillMaxWidth()) { Text("Retour") }
    }
}

/** Curseur sur le brouillon ; [pending] = assouplissement déjà enregistré pour demain. */
@Composable
private fun SliderSetting(
    title: String, value: Int, range: IntRange, unit: String, pending: String?,
    onChange: (Int) -> Unit,
) {
    val unitText = if (unit.isEmpty()) "" else " $unit"
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Text("$title : $value$unitText", style = MaterialTheme.typography.titleMedium)
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first - 1).coerceAtLeast(0),
        )
        pending?.let { Text(it, color = StatusRed, style = MaterialTheme.typography.bodySmall) }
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
private fun AppPickerScreen(state: SettingsState, checked: Set<String>, onToggle: (String, Boolean) -> Unit, onBack: () -> Unit) {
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

    // Applis actives décochées : elles restent surveillées jusqu'à minuit une fois le brouillon validé.
    val removing = state.active.apps.keys - checked
    // Les applis surveillées mais non installées restent listées pour pouvoir être décochées.
    val all = (apps ?: emptyList()).let { list ->
        val known = list.map { it.pkg }.toSet()
        list + (state.active.apps.keys + checked).filter { it !in known && it !in forbidden }.map { AppEntry(it, it, installed = false) }
    }.sortedWith(compareByDescending<AppEntry> { it.pkg in checked }.thenBy { it.label.lowercase() })
    val shown = all.filter { query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true) }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Applis surveillées", style = MaterialTheme.typography.headlineMedium)
        Text("Une appli ajoutée est surveillée tout de suite (15 min par défaut) ; une appli retirée l'est encore jusqu'à minuit. Les choix restent dans le brouillon jusqu'à « Valider ».", style = MaterialTheme.typography.bodySmall)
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
                        if (app.pkg in removing) Text("retrait demain (après validation)", color = StatusRed, style = MaterialTheme.typography.bodySmall)
                        else Text(app.pkg, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Retour au brouillon") }
    }
}

private fun launchableApps(context: Context): List<AppEntry> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        .map { AppEntry(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
        .distinctBy { it.pkg }
}
