package com.pushblock.app.usage

import com.pushblock.app.time.DayCause
import com.pushblock.app.time.DayChange
import com.pushblock.app.time.Moment
import java.time.LocalDate
import java.time.ZoneId

/**
 * Repère de surveillance (Q41, PLAN_horloge_serie.md §16.3) : numéro de démarrage, elapsedRealtime et service connecté au dernier
 * avancement. Persisté avec l'ancre (même `edit` que le minuteur) sous la forme `<démarrage>:<elapsedMs>:<0|1>`. Pur.
 */
data class ServiceWatch(val boot: Int?, val elapsedMs: Long, val connected: Boolean) {
    fun encode(): String = "${boot ?: ""}:$elapsedMs:${if (connected) 1 else 0}"

    companion object {
        /** Texte illisible : null (aucune coupure comptée, jamais d'erreur). */
        fun decode(text: String?): ServiceWatch? {
            val p = text?.split(':') ?: return null
            if (p.size != 3) return null
            val elapsed = p[1].toLongOrNull() ?: return null
            if (p[2] != "0" && p[2] != "1") return null
            val boot = if (p[0].isEmpty()) null else p[0].toIntOrNull() ?: return null
            return ServiceWatch(boot, elapsed, p[2] == "1")
        }
    }
}

/** Mesure des durées sans surveillance (Q41). Pur ; appelé par `UsageTracker` à chaque avancement, avant la clôture des jours. */
object Unmonitored {
    /**
     * Repère relu au chargement d'un nouveau processus : s'il disait « connecté », le service l'est resté jusqu'à la mort du processus
     * ([deathElapsedMs], `ApplicationExitInfo` converti en elapsedRealtime), puis ne l'est plus jusqu'au premier avancement connecté.
     * Instant de mort inconnu (ou plus ancien que le repère : information d'un processus précédent) : depuis le repère (prudent).
     */
    fun afterDeath(saved: ServiceWatch?, deathElapsedMs: Long?): ServiceWatch? {
        if (saved == null || !saved.connected) return saved
        val death = deathElapsedMs?.takeIf { it >= saved.elapsedMs } ?: saved.elapsedMs
        return saved.copy(elapsedMs = death, connected = false)
    }

    /**
     * Parts sans surveillance entre le repère [last] et le moment [m] (démarrage [boot]) : (jour, ms). Rien si le service était connecté au
     * repère (un silence entre deux avancements n'est jamais une coupure), ni après un redémarrage du téléphone (sauté, pas raté).
     * [change] : changement de jour depuis le repère (celui de [m], ou du premier avancement d'un chargement). Minuit (`MIDNIGHT`) :
     * l'intervalle est coupé aux minuits de confiance (heure de confiance de [m] moins la durée, dans [Moment.zone]), du plus récent au
     * plus ancien, le reste au jour de départ ; saut (`REANCHOR`, `REBOOT`) : tout au jour de départ ; `CORRECTION` d'un jour
     * provisoire : tout au jour corrigé (l'ancien jour était faux). Somme = durée.
     */
    fun parts(last: ServiceWatch?, boot: Int?, m: Moment, change: DayChange?): List<Pair<Long, Long>> {
        if (last == null || last.connected) return emptyList()
        if (m.rebooted || last.boot != boot || m.elapsedMs < last.elapsedMs) return emptyList()
        val dur = m.elapsedMs - last.elapsedMs
        if (dur <= 0L) return emptyList()
        if (change == null) return listOf(m.day to dur)
        // Correction d'un jour provisoire : l'ancien jour était faux (ses lignes viennent d'être décalées) ; tout va au jour corrigé.
        if (change.cause == DayCause.CORRECTION) return listOf(m.day to dur)
        if (change.cause != DayCause.MIDNIGHT) return listOf(change.from to dur)
        val out = mutableListOf<Pair<Long, Long>>()
        var remaining = dur
        var end = m.nowMs
        var d = change.to
        while (d > change.from && remaining > 0L) {
            val start = startOfDay(d, m.zone)
            val part = minOf(remaining, (end - start).coerceAtLeast(0L))
            if (part > 0L) out += d to part
            remaining -= part
            end = minOf(end, start)
            d--
        }
        if (remaining > 0L) out += change.from to remaining
        return out.reversed()
    }

    private fun startOfDay(day: Long, zone: ZoneId) = LocalDate.ofEpochDay(day).atStartOfDay(zone).toInstant().toEpochMilli()
}
