package com.pushblock.app.ui.screen

import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pushblock.app.ui.components.AppIcon
import com.pushblock.app.ui.components.AppIcons
import com.pushblock.app.ui.components.MetricColors
import com.pushblock.app.ui.components.ProgressGauge
import com.pushblock.app.ui.theme.PbColors

/**
 * Essai des icônes d'appli (debug) : la jauge de la vue J (même composant, 78 dp) pour chaque appli lançable installée, avec la branche
 * utilisée (icône à thème, silhouette du premier plan ou sablier et pourquoi). Lecture seule : `PackageManager`, aucune appli surveillée modifiée.
 */
@Composable
fun IconCheckScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val apps = remember {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
    }
    LaunchedLog(apps)
    Column(Modifier.fillMaxSize().background(PbColors.Background).statusBarsPadding()) {
        Text("Icônes d'appli : ${apps.size} applis (toucher = retour)", Modifier.fillMaxWidth().clickable(onClick = onBack).padding(16.dp), color = PbColors.TextPrimary, fontSize = 16.sp)
        LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(apps, key = { it.first }) { (pkg, label) ->
                val r = remember(pkg) { AppIcons.resolve(context, pkg) }
                Column(Modifier.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    ProgressGauge(0.62f, MetricColors.App) { tint -> AppIcon(pkg, tint) }
                    Text(label, color = PbColors.TextPrimary, fontSize = 12.sp, maxLines = 1, textAlign = TextAlign.Center)
                    Text(r.branch.label + (r.coverage?.let { " (${(it * 100).toInt()} %)" } ?: ""), color = PbColors.HealthTextSecondary, fontSize = 10.sp, maxLines = 3, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun LaunchedLog(apps: List<Pair<String, String>>) {
    val context = LocalContext.current
    remember(apps) {
        apps.forEach { (pkg, label) ->
            val r = AppIcons.resolve(context, pkg)
            Log.i("IconCheck", "$pkg | $label | ${r.branch.name} | ${r.coverage?.let { "%.2f".format(it) } ?: "-"}")
        }
        true
    }
}
