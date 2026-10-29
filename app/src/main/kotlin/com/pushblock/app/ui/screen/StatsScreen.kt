package com.pushblock.app.ui.screen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pushblock.app.settings.AppLabels
import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.StatsRepository
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun StatsScreen(onBack: () -> Unit) {
    val data by StatsRepository.data.collectAsStateWithLifecycle()
    val today = StatsRepository.todayEpoch()
    val week = data.lastDays(today, 7)
    val barColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val max = (week.maxOf { it.second.usageMs }).coerceAtLeast(5 * 60_000L)

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Stats", style = MaterialTheme.typography.headlineMedium)
        Text("Temps passé sur les applis surveillées (7 derniers jours)", style = MaterialTheme.typography.titleMedium)

        Canvas(Modifier.fillMaxWidth().height(160.dp)) {
            val slot = size.width / week.size
            val barW = slot * 0.6f
            drawLine(gridColor, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 2f)
            week.forEachIndexed { i, (_, s) ->
                val h = size.height * (s.usageMs.toFloat() / max)
                drawRoundRect(
                    barColor,
                    topLeft = Offset(i * slot + (slot - barW) / 2f, size.height - h),
                    size = Size(barW, h.coerceAtLeast(if (s.usageMs > 0) 3f else 0f)),
                    cornerRadius = CornerRadius(6f, 6f),
                )
            }
        }
        // Étiquettes alignées sous les barres (même largeur de colonne).
        Row(Modifier.fillMaxWidth()) {
            week.forEach { (day, s) ->
                Column(Modifier.weight(1f)) {
                    Text(minutes(s.usageMs), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall)
                    Text(dayName(day), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        HorizontalDivider()
        TableRow("Jour", "Temps", "Défis", "Pompes", "Urgences", header = true)
        week.reversed().forEach { (day, s) -> TableRow(dayLabel(day), minutes(s.usageMs), "${s.challenges}", "${s.pushUps}", "${s.emergencies}") }
        // Détail du jour : le temps par appli (la colonne « Temps » du tableau reste le total).
        val perApp = data.today(today).perApp.entries.sortedByDescending { it.value }
        if (perApp.isNotEmpty()) {
            Text("Aujourd'hui, par appli", style = MaterialTheme.typography.titleMedium)
            perApp.forEach { (pkg, ms) ->
                Row(Modifier.fillMaxWidth()) {
                    Text(AppLabels.of(pkg), Modifier.weight(2f))
                    Text(minutes(ms), Modifier.weight(1.2f), textAlign = TextAlign.End)
                }
            }
        }

        HorizontalDivider()
        Totals("Total 7 jours", data.totals(today, 7))
        Totals("Total 30 jours", data.totals(today, 30))

        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Retour") }
    }
}

@Composable
private fun Totals(title: String, s: DayStats) =
    TableRow(title, minutes(s.usageMs), "${s.challenges}", "${s.pushUps}", "${s.emergencies}", header = true)

@Composable
private fun TableRow(a: String, b: String, c: String, d: String, e: String, header: Boolean = false) {
    val style = if (header) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium
    Row(Modifier.fillMaxWidth()) {
        Text(a, Modifier.weight(2f), style = style)
        listOf(b, c, d, e).forEach { Text(it, Modifier.weight(1.2f), style = style, textAlign = TextAlign.End) }
    }
}

private fun minutes(ms: Long) = if (ms < 60_000L) "${ms / 1000} s" else "${ms / 60_000L} min"

private fun dayName(epochDay: Long) =
    LocalDate.ofEpochDay(epochDay).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.FRANCE)

private fun dayLabel(epochDay: Long): String {
    val d = LocalDate.ofEpochDay(epochDay)
    return "${dayName(epochDay)} ${d.dayOfMonth}/${d.monthValue}"
}
