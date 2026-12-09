package com.pushblock.app.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pushblock.app.time.ClockMarks
import com.pushblock.app.time.ClockStatus
import com.pushblock.app.time.DayChange
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Bloc « Horloge » du panneau développeur (PLAN_horloge_serie.md §18.1) : tout vient de [ClockStatus] (`ClockState.status`) et de la
 * ligne de stats du jour ([unmonitoredMs]) ; aucune lecture d'horloge ici. [status] null : pas encore d'avancement.
 */
@Composable
fun ClockStatusBlock(status: ClockStatus?, unmonitoredMs: Long?, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Horloge (debug)", style = MaterialTheme.typography.titleMedium)
        clockStatusLines(status, unmonitoredMs).forEach { (line, alert) ->
            Text(line, color = if (alert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** Lignes du bloc (texte, alerte). Pur. */
internal fun clockStatusLines(status: ClockStatus?, unmonitoredMs: Long?): List<Pair<String, Boolean>> {
    if (status == null) return listOf("Pas encore d'avancement de l'horloge" to false)
    val a = status.anchor
    val zone = runCatching { ZoneId.of(a.zoneId) }.getOrDefault(ZoneId.of("UTC"))
    fun at(ms: Long) = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss").format(Instant.ofEpochMilli(ms).atZone(zone))
    fun yn(b: Boolean) = if (b) "oui" else "non"
    val net = status.networkMs
    return listOf(
        (if (status.coherent) "État : cohérente" else "État : INCOHÉRENTE (heure du téléphone ignorée)") to !status.coherent,
        "Non confirmée (unconfirmed) : ${yn(status.unconfirmed)} · jour provisoire : ${yn(status.provisional)}" to
            (status.unconfirmed || status.provisional),
        "Heure de confiance : ${at(status.nowMs)}" to false,
        (if (net == null) "Heure réseau lue : aucune" else "Heure réseau lue : ${at(net)} (écart ${signedSeconds(net - status.nowMs)})") to false,
        "Confirmée par le réseau dans ce démarrage : ${yn(status.networkConfirmed)}" +
            (if (status.rebooted) " · redémarrage reconnu au dernier avancement" else "") to false,
        "Ancre : ${at(a.wallMs)} · démarrage n° ${a.bootCount ?: "?"} · fuseau ${a.zoneId} · jour ${day(a.trustedDay)}" to false,
        "Dernier changement de jour : ${status.lastChange?.let(::change) ?: "aucun depuis le lancement"}" to false,
        "Hors surveillance aujourd'hui : ${unmonitoredMs?.let { "${it / 1000} s" } ?: "—"}" to false,
    )
}

private fun day(epochDay: Long) = DateTimeFormatter.ofPattern("dd/MM/yyyy").format(LocalDate.ofEpochDay(epochDay))

private fun change(c: DayChange): String =
    "${day(c.from)} → ${day(c.to)} (${c.cause}), ${ClockMarks.crossedCount(c)} jour(s) enjambé(s)" +
        (if (ClockMarks.crossedCount(c) > 0) if (c.crossedSkipped) ", sautés" else ", non sautés" else "")

private fun signedSeconds(ms: Long): String = (if (ms >= 0) "+" else "−") + "%.1f s".format(java.util.Locale.FRANCE, kotlin.math.abs(ms) / 1000.0)
