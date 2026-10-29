package com.pushblock.app.ui.screen

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import android.widget.Toast
import com.pushblock.app.recording.SessionHistory
import com.pushblock.app.recording.SessionSummary
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SessionHistoryScreen(onBack: () -> Unit, vm: SessionHistoryViewModel = viewModel()) {
    val context = LocalContext.current
    val dir = remember { File(context.filesDir, "sessions") }
    val allSessions by vm.sessions.collectAsStateWithLifecycle()
    val active = ActiveRecording.file?.absolutePath
    val sessions = if (active == null) allSessions else allSessions.filter { it.file.absolutePath != active }
    val loading by vm.loading.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    var toRename by remember { mutableStateOf<SessionSummary?>(null) }
    var toDelete by remember { mutableStateOf<SessionSummary?>(null) }

    LaunchedEffect(Unit) { vm.load(dir) }
    LaunchedEffect(message) {
        message?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show(); vm.messageShown() }
    }

    toRename?.let { s ->
        RenameDialog(s.file.name, onDismiss = { toRename = null }) { name ->
            if (SessionHistory.validateName(name) == null) false
            else { vm.rename(dir, s.file, name); toRename = null; true }
        }
    }
    toDelete?.let { s ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Supprimer ce fichier ?") },
            text = { Text("${s.file.name} sera supprimé définitivement.") },
            confirmButton = { Button(onClick = { vm.delete(dir, s.file); toDelete = null }) { Text("Supprimer") } },
            dismissButton = { OutlinedButton(onClick = { toDelete = null }) { Text("Annuler") } },
        )
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") }
            Text("Historique des enregistrements", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        }
        Button(
            onClick = { shareAll(context, sessions.map { it.file }) },
            enabled = sessions.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        ) { Text("Tout partager (${sessions.size})") }

        if (!loading && sessions.isEmpty()) {
            Text("Aucun enregistrement.", Modifier.padding(16.dp))
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(sessions, key = { it.file.absolutePath }) { s ->
                SessionCard(
                    s,
                    onShare = { shareFiles(context, listOf(s.file)) },
                    onRename = { toRename = s },
                    onDelete = { toDelete = s },
                )
            }
        }
    }
}

@Composable
private fun SessionCard(s: SessionSummary, onShare: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    val date = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.FRANCE).format(Date(s.modifiedMs))
    val duration = s.durationMs?.let { String.format(Locale.US, "%.1f s", it / 1000.0) } ?: "—"
    val fps = s.avgFps?.let { String.format(Locale.US, "%.1f", it) } ?: "—"
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(date, fontWeight = FontWeight.Bold)
            Text(s.file.name, fontSize = 12.sp)
            Text(
                "Mode ${s.mode ?: "—"}   Compté ${s.finalCount ?: "—"}   Durée $duration   FPS moy. $fps",
                fontSize = 13.sp, modifier = Modifier.padding(vertical = 4.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = onShare) { Text("Partager", fontSize = 12.sp) }
                OutlinedButton(onClick = onRename) { Text("Renommer", fontSize = 12.sp) }
                OutlinedButton(onClick = onDelete) { Text("Supprimer", fontSize = 12.sp) }
            }
        }
    }
}

/** [onConfirm] retourne false si le nom est refusé (le dialogue reste ouvert avec une erreur). */
@Composable
private fun RenameDialog(currentName: String, onDismiss: () -> Unit, onConfirm: (String) -> Boolean) {
    var text by remember { mutableStateOf(currentName.removeSuffix(".csv")) }
    var error by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Renommer") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it; error = false },
                singleLine = true,
                isError = error,
                suffix = { Text(".csv") },
                supportingText = { if (error) Text("Nom vide ou caractères interdits ( \\ / : * ? \" < > | )") },
            )
        },
        confirmButton = { Button(onClick = { error = !onConfirm(text) }) { Text("Renommer") } },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

private fun shareAll(context: Context, files: List<File>) = shareFiles(context, files)

/** Même FileProvider que le partage de l'écran de test ; SEND_MULTIPLE dès qu'il y a plusieurs fichiers. */
internal fun shareFiles(context: Context, files: List<File>) {
    if (files.isEmpty()) return
    val uris = ArrayList(files.map { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) })
    val send = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).apply { putExtra(Intent.EXTRA_STREAM, uris[0]) }
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).apply { putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris) }
    }
    send.type = "text/csv"
    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val chooser = Intent.createChooser(send, "Partager les enregistrements")
    // Permission de lecture explicite pour chaque URI (le ClipData seul ne couvre pas toujours tous les choix)
    val pm = context.packageManager
    pm.queryIntentActivities(send, 0).forEach { ri ->
        uris.forEach { context.grantUriPermission(ri.activityInfo.packageName, it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }
    context.startActivity(chooser)
}
