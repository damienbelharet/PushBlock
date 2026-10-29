package com.pushblock.app.stats

/** Statistiques d'une journée. */
data class DayStats(
    val usageMs: Long = 0L,
    val challenges: Int = 0,
    val pushUps: Int = 0,
    val emergencies: Int = 0,
) {
    operator fun plus(o: DayStats) = DayStats(usageMs + o.usageMs, challenges + o.challenges, pushUps + o.pushUps, emergencies + o.emergencies)
}

/**
 * Statistiques par jour (clé = jour local en epoch day), 90 jours conservés. Immuable et pur : chaque ajout
 * renvoie une nouvelle instance et purge ce qui dépasse 90 jours avant le jour de l'ajout.
 */
data class StatsData(val days: Map<Long, DayStats> = emptyMap()) {
    fun addUsage(day: Long, ms: Long) = update(day) { it.copy(usageMs = it.usageMs + ms) }

    fun addChallenge(day: Long, pushUps: Int) = update(day) { it.copy(challenges = it.challenges + 1, pushUps = it.pushUps + pushUps) }

    fun addEmergency(day: Long) = update(day) { it.copy(emergencies = it.emergencies + 1) }

    private fun update(day: Long, f: (DayStats) -> DayStats): StatsData =
        StatsData(days + (day to f(days[day] ?: DayStats()))).purge(day)

    /** Garde les [KEEP_DAYS] derniers jours jusqu'à [today] inclus. */
    fun purge(today: Long): StatsData {
        val oldest = today - KEEP_DAYS + 1
        return if (days.keys.all { it >= oldest }) this else StatsData(days.filterKeys { it >= oldest })
    }

    /** Les [n] derniers jours jusqu'à [today] inclus, du plus ancien au plus récent, jours vides compris. */
    fun lastDays(today: Long, n: Int): List<Pair<Long, DayStats>> =
        (today - n + 1..today).map { it to (days[it] ?: DayStats()) }

    fun totals(today: Long, n: Int): DayStats = lastDays(today, n).fold(DayStats()) { acc, (_, s) -> acc + s }

    fun today(today: Long): DayStats = days[today] ?: DayStats()

    /** Une ligne par jour : jour;usage;défis;pompes;urgences. */
    fun encode(): String = days.entries.sortedBy { it.key }
        .joinToString("\n") { (d, s) -> "$d;${s.usageMs};${s.challenges};${s.pushUps};${s.emergencies}" }

    companion object {
        const val KEEP_DAYS = 90

        /** Lignes illisibles ignorées. */
        fun decode(text: String): StatsData = StatsData(
            text.lineSequence().mapNotNull { line ->
                val p = line.trim().split(';')
                if (p.size != 5) return@mapNotNull null
                val n = p.map { it.toLongOrNull() ?: return@mapNotNull null }
                n[0] to DayStats(n[1], n[2].toInt(), n[3].toInt(), n[4].toInt())
            }.toMap(),
        )
    }
}
