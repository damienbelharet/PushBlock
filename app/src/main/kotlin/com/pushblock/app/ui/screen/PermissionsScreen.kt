package com.pushblock.app.ui.screen

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.pushblock.app.permissions.PermissionChecker
import com.pushblock.app.permissions.PermissionStatus

val StatusGreen = com.pushblock.app.ui.theme.PbColors.UsageGreen
val StatusRed = com.pushblock.app.ui.theme.PbColors.UsageRed

/** Parcours des permissions : une ligne par élément, statut revérifié à chaque retour sur l'écran. */
@SuppressLint("BatteryLife")
@Composable
fun PermissionsScreen(onDone: () -> Unit, onBack: (() -> Unit)?) {
    val context = LocalContext.current
    var status by remember { mutableStateOf(PermissionChecker.read(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { status = PermissionChecker.read(context) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        status = PermissionChecker.read(context)
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        status = PermissionChecker.read(context)
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Permissions", style = MaterialTheme.typography.headlineMedium)
        Text("Ces autorisations sont nécessaires pour que PushBlock protège ton temps d'écran.")

        PermissionRow("Caméra", "Compter tes pompes pendant le défi.", status.camera, "Autoriser") {
            cameraLauncher.launch(Manifest.permission.CAMERA)
        }
        PermissionRow("Notifications", "Afficher la notification du minuteur et l'alerte si la protection est coupée.", status.notifications, "Autoriser") {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        PermissionRow(
            "Service d'accessibilité",
            "Détecter l'appli au premier plan pour compter le temps et afficher le blocage.",
            status.accessibility, "Ouvrir les réglages",
        ) { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        if (!status.accessibility) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Option grisée ? « Paramètres restreints »", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Android bloque l'accessibilité des applis installées à la main. À suivre si l'option est grisée : " +
                            "Réglages > Applis > PushBlock > ⋮ (menu en haut à droite) > Autoriser les paramètres restreints. " +
                            "Reviens ensuite activer PushBlock dans l'accessibilité.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedButton(onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                        )
                    }) { Text("Ouvrir les infos de l'appli") }
                }
            }
        }
        PermissionRow(
            "Exemption d'optimisation de batterie",
            "Recommandé : évite que le système arrête la surveillance en arrière-plan. Non obligatoire.",
            status.batteryExempt, "Demander",
        ) {
            context.startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")),
            )
        }

        Button(onClick = onDone, enabled = status.canFinish, modifier = Modifier.fillMaxWidth()) { Text("Terminé") }
        if (!status.canFinish) {
            Text("Manque : ${status.missing.joinToString(", ")}", color = StatusRed, style = MaterialTheme.typography.bodySmall)
        }
        if (onBack != null) OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Retour") }
    }
}

@Composable
private fun PermissionRow(title: String, description: String, ok: Boolean, actionLabel: String, onAction: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(if (ok) StatusGreen else StatusRed))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(description, style = MaterialTheme.typography.bodySmall)
                Text(if (ok) "Accordé" else "Manquant", color = if (ok) StatusGreen else StatusRed, style = MaterialTheme.typography.labelMedium)
            }
            if (!ok) OutlinedButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}
