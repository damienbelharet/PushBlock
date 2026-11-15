package com.pushblock.app.ui.screen

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.isSpecified
import androidx.compose.material.icons.outlined.Info
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import com.pushblock.app.home.HomeLogic
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.pushblock.app.ui.components.PbCard
import com.pushblock.app.ui.components.holdRepeatClickable
import com.pushblock.app.ui.components.PbPillButton
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbDims
import com.pushblock.app.ui.theme.PbText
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Icon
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
import com.pushblock.app.xp.AppEligibility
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
    var showInfo by remember { mutableStateOf(false) }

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

    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text("Réglages en brouillon") },
            text = { Text("Tes changements ne s'appliquent qu'après « Valider ». Ce qui te rend plus strict s'applique tout de suite ; ce qui assouplit attend minuit.") },
            confirmButton = { TextButton(onClick = { showInfo = false }) { Text("Compris") } },
        )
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

    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = PbDims.ScreenMargin).padding(top = 10.dp, bottom = if (dirty) 88.dp else 24.dp),
        verticalArrangement = Arrangement.spacedBy(PbDims.BlockSpacing),
    ) {
        Box(Modifier.fillMaxWidth().height(40.dp)) {
            Text(
                "Réglages", style = MaterialTheme.typography.titleLarge, color = PbColors.TextPrimary,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().align(Alignment.Center),
            )
            Box(
                Modifier.size(40.dp).align(Alignment.CenterEnd).clip(CircleShape).clickable(role = Role.Button) { showInfo = true },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Info, "Comment fonctionnent les réglages", Modifier.size(22.dp), tint = PbColors.TextSecondary) }
        }
        if (usage.anyBlocked) {
            Text("Blocage en cours : les réglages sont consultables, mais rien ne peut lever le blocage.", color = StatusRed, style = PbText.Badge)
        }

        val pending = state.pending()
        if (pending.isNotEmpty()) {
            SettingsSection("En attente pour demain") {
                pending.forEach { PendingText("${it.label} : ${it.text()}", PbText.Badge) }
                PbPillButton("Annuler les changements en attente", onClick = { change { state.cancelPendingIn(it) } }, filled = false, modifier = Modifier.fillMaxWidth())
            }
        }

        SettingsSection("Applis et limites") {
            // Un seuil quotidien propre à chaque appli cochée.
            draft.apps.keys.sortedBy { AppLabels.of(it).lowercase() }.forEach { pkg ->
                val pend = state.pendingThresholdFor(pkg)?.let { "${HomeLogic.durationLabel((state.active.apps[pkg] ?: 0) * 60_000L)} → ${HomeLogic.durationLabel(it * 60_000L)} demain" }
                StepperRow(
                    AppLabels.of(pkg), HomeLogic.durationLabel(draft.apps.getValue(pkg) * 60_000L), pend,
                    canMinus = draft.apps.getValue(pkg) > AppSettings.THRESHOLD_RANGE.first,
                    canPlus = draft.apps.getValue(pkg) < AppSettings.THRESHOLD_RANGE.last,
                    onMinus = { change { it.copy(apps = it.apps + (pkg to AppSettings.stepThreshold(it.apps.getValue(pkg), -1))) } },
                    onPlus = { change { it.copy(apps = it.apps + (pkg to AppSettings.stepThreshold(it.apps.getValue(pkg), 1))) } },
                )
            }
            PbPillButton("Choisir les applis (${draft.apps.size})", onClick = { picking = true }, filled = false, modifier = Modifier.fillMaxWidth())
            // Limite indicative : colore l'onglet Progrès, ne bloque jamais ; hors règle durcir/assouplir, donc jamais « demain ».
            Column {
                StepperRow(
                    "Limite d'écran indicative", HomeLogic.durationLabel(draft.screenLimitMin * 60_000L), null,
                    canMinus = draft.screenLimitMin > AppSettings.SCREEN_LIMIT_RANGE.first,
                    canPlus = draft.screenLimitMin < AppSettings.SCREEN_LIMIT_RANGE.last,
                    onMinus = { change { it.copy(screenLimitMin = (it.screenLimitMin - AppSettings.SCREEN_LIMIT_STEP).coerceIn(AppSettings.SCREEN_LIMIT_RANGE)) } },
                    onPlus = { change { it.copy(screenLimitMin = (it.screenLimitMin + AppSettings.SCREEN_LIMIT_STEP).coerceIn(AppSettings.SCREEN_LIMIT_RANGE)) } },
                )
                Text("Sert seulement à colorer le temps d'écran total, ne bloque jamais.", style = PbText.Badge, fontWeight = FontWeight.Normal, color = PbColors.TextSecondary, modifier = Modifier.padding(top = 2.dp))
            }
        }

        SettingsSection("Défi") {
            IntStepperRow("Pompes par défi", draft.pushUps, AppSettings.PUSHUPS_RANGE, 1, { "$it" }, state.pendingFor("Pompes par défi")?.text()) { v ->
                change { it.copy(pushUps = v) }
            }
            IntStepperRow("Objectif quotidien", draft.dailyGoal, AppSettings.DAILY_GOAL_RANGE, AppSettings.DAILY_GOAL_STEP, { com.pushblock.app.text.pompesCount(it) }, state.pendingFor("Objectif quotidien")?.text()) { v ->
                change { it.copy(dailyGoal = v) }
            }
            Column {
                StepperRow(
                    "Objectif hebdomadaire",
                    if (draft.weeklyGoal <= AppSettings.WEEKLY_GOAL_AUTO) "Auto · ${draft.effectiveWeeklyGoal}" else com.pushblock.app.text.pompesCount(draft.weeklyGoal), null,
                    canMinus = draft.effectiveWeeklyGoal > AppSettings.WEEKLY_GOAL_RANGE.first,
                    canPlus = draft.effectiveWeeklyGoal < AppSettings.WEEKLY_GOAL_RANGE.last,
                    onMinus = { change { it.copy(weeklyGoal = (it.effectiveWeeklyGoal - AppSettings.WEEKLY_GOAL_STEP).coerceIn(AppSettings.WEEKLY_GOAL_RANGE)) } },
                    onPlus = { change { it.copy(weeklyGoal = (it.effectiveWeeklyGoal + AppSettings.WEEKLY_GOAL_STEP).coerceIn(AppSettings.WEEKLY_GOAL_RANGE)) } },
                )
                if (draft.weeklyGoal > AppSettings.WEEKLY_GOAL_AUTO) {
                    PbPillButton(
                        "Auto (quotidien × 7)", onClick = { change { it.copy(weeklyGoal = AppSettings.WEEKLY_GOAL_AUTO) } },
                        filled = false, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    )
                }
                Text("Sert seulement à l'anneau de la semaine, ne bloque jamais.", style = PbText.Badge, fontWeight = FontWeight.Normal, color = PbColors.TextSecondary, modifier = Modifier.padding(top = 2.dp))
            }
            SwitchRow("Difficulté progressive (+${com.pushblock.app.text.pompesCount(5)} par défi, max 30)", draft.progressive, state.pendingFor("Difficulté progressive")?.text()) { v ->
                change { it.copy(progressive = v) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Mode caméra par défaut", style = PbText.Label, color = PbColors.TextPrimary)
                ModeSelector(draft.defaultMode) { m -> change { it.copy(defaultMode = m) } }
            }
        }

        SettingsSection("Jokers") {
            IntStepperRow("Nombre par jour", draft.emergencyPerDay, AppSettings.EMERGENCY_PER_DAY_RANGE, 1, { "$it" }, state.pendingFor("Jokers par jour")?.text()) { v ->
                change { it.copy(emergencyPerDay = v) }
            }
            IntStepperRow("Durée", draft.emergencyMin, AppSettings.EMERGENCY_MIN_RANGE, 1, { HomeLogic.durationLabel(it * 60_000L) }, state.pendingFor("Durée d'un joker")?.text()) { v ->
                change { it.copy(emergencyMin = v) }
            }
        }

        SettingsSection("Son") {
            SwitchRow("Bip à chaque pompe", draft.beep, null) { v -> change { it.copy(beep = v) } }
        }

    }
    if (dirty) UnsavedBanner(onCancel = { vm.reset() }, onValidate = { confirming = true }, modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = PbDims.ScreenMargin, vertical = 12.dp))
    }
}

/** Bandeau discret « Modifications non validées », épinglé en bas tant que le brouillon diffère des réglages actifs. */
@Composable
private fun UnsavedBanner(onCancel: () -> Unit, onValidate: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(PbDims.PillRadius)).background(PbColors.SurfaceHigh).padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Modifications non validées", style = PbText.Label, color = PbColors.TextSecondary, modifier = Modifier.weight(1f), maxLines = 2)
        PbPillButton("Annuler", onClick = onCancel, filled = false, modifier = Modifier.height(40.dp))
        Spacer(Modifier.width(6.dp))
        PbPillButton("Valider", onClick = onValidate, modifier = Modifier.height(40.dp))
    }
}

/** Carte groupée (rayon 28 dp) : titre de section puis une ligne par réglage. */
@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    PbCard(Modifier.fillMaxWidth()) {
        Text(title, style = PbText.Label, fontWeight = FontWeight.Medium, color = PbColors.AccentBlue)
        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { content() }
    }
}

/** Bouton rond tonal 40 dp (« − » / « + ») : un appui = un pas ; maintenu, répétition qui accélère après ~0,5 s. */
@Composable
private fun RoundStepButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).alpha(if (enabled) 1f else 0.38f).clip(CircleShape).background(PbColors.SurfaceHigh)
            .holdRepeatClickable(enabled, description, onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(20.dp), tint = PbColors.TextPrimary) }
}

/** Ligne : libellé à gauche, valeur à droite, boutons « − » / « + » ; [pending] = assouplissement déjà prévu pour demain. */
@Composable
private fun StepperRow(
    label: String, value: String, pending: String?, canMinus: Boolean, canPlus: Boolean, onMinus: () -> Unit, onPlus: () -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = PbText.Label, color = PbColors.TextPrimary, modifier = Modifier.weight(1f).padding(end = 8.dp))
            Text(value, style = PbText.Label, color = PbColors.TextSecondary, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.padding(end = 10.dp))
            RoundStepButton(Icons.Filled.Remove, "Moins", canMinus, onMinus)
            Spacer(Modifier.width(8.dp))
            RoundStepButton(Icons.Filled.Add, "Plus", canPlus, onPlus)
        }
        pending?.let { PendingText(it, PbText.Badge, Modifier.padding(top = 2.dp)) }
    }
}

/**
 * Changement en attente pour demain : texte en [PbColors.PendingText] précédé d'une icône horloge (Material, même famille que les autres icônes) dont la taille
 * est celle du texte (en sp : elle suit l'échelle de police). Le rouge reste réservé à « Blocage en cours… ». L'icône est décorative (le texte dit tout à TalkBack).
 */
@Composable
internal fun PendingText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val iconSize = with(density) { style.fontSize.toDp() }
    val lineHeight = with(density) { style.lineHeight.takeIf { it.isSpecified }?.toDp() ?: iconSize }
    Row(modifier, verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(Icons.Filled.Schedule, null, Modifier.padding(top = (lineHeight - iconSize).coerceAtLeast(0.dp) / 2).size(iconSize).testTag("pending_icon"), tint = PbColors.PendingText)
        Text(text, color = PbColors.PendingText, style = style, modifier = Modifier.weight(1f, fill = false))
    }
}

@Composable
private fun IntStepperRow(label: String, value: Int, range: IntRange, step: Int, format: (Int) -> String, pending: String?, onChange: (Int) -> Unit) {
    StepperRow(
        label, format(value), pending,
        canMinus = value > range.first, canPlus = value < range.last,
        onMinus = { onChange((value - step).coerceIn(range)) },
        onPlus = { onChange((value + step).coerceIn(range)) },
    )
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, pending: String?, onChange: (Boolean) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = PbText.Label, color = PbColors.TextPrimary, modifier = Modifier.weight(1f).padding(end = 12.dp))
            Switch(
                checked = checked, onCheckedChange = onChange,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = PbColors.ButtonFill, checkedThumbColor = PbColors.OnButtonFill, checkedBorderColor = PbColors.ButtonFill,
                    uncheckedTrackColor = PbColors.SurfaceHigh, uncheckedThumbColor = PbColors.Outline, uncheckedBorderColor = PbColors.Outline,
                ),
            )
        }
        pending?.let { PendingText(it, PbText.Badge) }
    }
}

/** Bouton segmenté M3 FACE / PROFIL. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModeSelector(mode: ViewMode, onChange: (ViewMode) -> Unit) {
    val options = listOf(ViewMode.FRONT to "FACE", ViewMode.PROFILE to "PROFIL")
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (m, label) ->
            SegmentedButton(
                selected = mode == m, onClick = { onChange(m) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = PbColors.SegmentActive, activeContentColor = PbColors.OnSegmentActive, activeBorderColor = PbColors.SegmentActive,
                    inactiveContainerColor = Color.Transparent, inactiveContentColor = PbColors.TextSecondary, inactiveBorderColor = PbColors.Outline,
                ),
            ) { Text(label) }
        }
    }
}

private data class AppEntry(val pkg: String, val label: String, val installed: Boolean = true)

@Composable
internal fun AppPickerScreen(state: SettingsState, checked: Set<String>, onToggle: (String, Boolean) -> Unit, onBack: () -> Unit) {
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
        Text("Une appli ajoutée est surveillée tout de suite (${HomeLogic.durationLabel(AppSettings.DEFAULT_THRESHOLD_MIN * 60_000L)} par défaut) ; une appli retirée l'est encore jusqu'à minuit. Les choix restent dans le brouillon jusqu'à « Valider ».", style = MaterialTheme.typography.bodySmall)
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
                        if (app.pkg in removing) PendingText("retrait demain (après validation)", MaterialTheme.typography.bodySmall)
                        else Text(app.pkg, style = MaterialTheme.typography.bodySmall)
                        // Appli dont la catégorie ne rapporte pas d'XP de jour validé : indication discrète, sans morale (docs/PLAN_parcours.md §1bis-B).
                        if (app.pkg !in removing && !AppEligibility.isEligible(app.pkg)) {
                            Text("Ne rapporte pas d'XP de jour validé", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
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
