package com.pushblock.app.time

import java.time.LocalDate
import java.time.ZoneId

/**
 * Un avancement de l'horloge de confiance, tel que le minuteur, le temps d'écran et les stats le reçoivent (PLAN_horloge_serie.md §15.3).
 * Personne d'autre ne lit l'heure pour décider d'un jour ou d'une durée. Pur.
 */
data class Moment(
    /** Heure de confiance (ms epoch) : sert seulement à couper un intervalle au changement de jour. */
    val nowMs: Long,
    /** elapsedRealtime : mesure toutes les durées (comptage, grâce, joker). */
    val elapsedMs: Long,
    /** Jour de confiance (epoch day). */
    val day: Long,
    /** Fuseau de l'avancement (celui du téléphone, lu à chaque lecture). */
    val zone: ZoneId,
    /** Non nul seulement à l'avancement où le jour de confiance change. */
    val dayChange: DayChange? = null,
    /** Voir [TrustedTime.correctionMs]. */
    val correctionMs: Long? = null,
    /** Un redémarrage du téléphone vient d'être reconnu à cet avancement. */
    val rebooted: Boolean = false,
    /** Jour provisoire d'une installation neuve (jusqu'à la confirmation) : aucune clôture ni purge des stats (§15.4). */
    val provisional: Boolean = false,
) {
    /** Début du jour [day] dans [zone] (ms epoch). */
    fun startOfDay(): Long = LocalDate.ofEpochDay(day).atStartOfDay(zone).toInstant().toEpochMilli()

    companion object {
        fun of(t: TrustedTime, r: ClockReading) = Moment(t.nowMs, r.elapsedMs, t.day, r.zone, t.dayChange, t.correctionMs, t.rebooted, t.provisional)
    }
}

/**
 * Coupe d'un intervalle compté au changement de jour (§15.4) : le nouveau jour reçoit `min(durée, max(0, nowMs − début du jour))`,
 * l'ancien le reste. La somme vaut toujours [durationMs] : aucun temps créé ni perdu, même si l'heure de confiance a sauté ou stagne.
 * Renvoie (part de l'ancien jour, part du nouveau jour).
 */
fun splitAtDayStart(durationMs: Long, m: Moment): Pair<Long, Long> {
    val d = durationMs.coerceAtLeast(0L)
    val newPart = minOf(d, (m.nowMs - m.startOfDay()).coerceAtLeast(0L))
    return (d - newPart) to newPart
}
