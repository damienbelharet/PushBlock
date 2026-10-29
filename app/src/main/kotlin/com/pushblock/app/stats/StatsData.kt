package com.pushblock.app.stats

/** Statistiques d'une journée. */
data class DayStats(
    /** Temps total sur les applis surveillées (somme de [perApp] pour les jours enregistrés par appli). */
    val usageMs: Long = 0L,
    val challenges: Int = 0,
    val pushUps: Int = 0,
    val emergencies: Int = 0,
    /** Détail du temps par appli (vide pour les jours enregistrés avant les compteurs par appli). */
    val perApp: Map<String, Long> = emptyMap(),
    /** Temps d'écran de TOUTE appli lançable au premier plan (ScreenTimeTracker), par package ; vide avant son existence. */
    val screenPerApp: Map<String, Long> = emptyMap(),
) {
    /** Temps d'écran total du jour (toutes applis, hors lanceur et PushBlock). */
    val screenMs: Long get() = screenPerApp.values.sum()

    operator fun plus(o: DayStats) = DayStats(
        usageMs + o.usageMs, challenges + o.challenges, pushUps + o.pushUps, emergencies + o.emergencies,
        merge(perApp, o.perApp), merge(screenPerApp, o.screenPerApp),
    )

    private fun merge(a: Map<String, Long>, b: Map<String, Long>) =
        (a.keys + b.keys).associateWith { (a[it] ?: 0L) + (b[it] ?: 0L) }
}

/**
 * Statistiques par jour (clé = jour local en epoch day), 90 jours conservés. Immuable et pur : chaque ajout
 * renvoie une nouvelle instance et purge ce qui dépasse 90 jours avant le jour de l'ajout.
 */
data class StatsData(val days: Map<Long, DayStats> = emptyMap()) {
    fun addUsage(day: Long, pkg: String, ms: Long) =
        update(day) { it.copy(usageMs = it.usageMs + ms, perApp = it.perApp + (pkg to (it.perApp[pkg] ?: 0L) + ms)) }

    /** Temps d'écran (toutes applis) : séparé du temps des applis surveillées, qui alimente le blocage. */
    fun addScreenTime(day: Long, pkg: String, ms: Long) =
        update(day) { it.copy(screenPerApp = it.screenPerApp + (pkg to (it.screenPerApp[pkg] ?: 0L) + ms)) }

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

    /**
     * Une ligne par jour : jour;usage;défis;pompes;urgences[;package=ms,…[;package=ms,…]] : détail par appli surveillée
     * (absent des anciennes lignes), puis temps d'écran par appli (absent avant le suivi du temps d'écran total).
     */
    fun encode(): String = days.entries.sortedBy { it.key }.joinToString("\n") { (d, s) ->
        val base = "$d;${s.usageMs};${s.challenges};${s.pushUps};${s.emergencies}"
        when {
            s.screenPerApp.isNotEmpty() -> "$base;${encodeApps(s.perApp)};${encodeApps(s.screenPerApp)}"
            s.perApp.isNotEmpty() -> "$base;${encodeApps(s.perApp)}"
            else -> base
        }
    }

    companion object {
        const val KEEP_DAYS = 90

        private fun encodeApps(m: Map<String, Long>) = m.entries.joinToString(",") { "${it.key}=${it.value}" }

        private fun decodeApps(text: String): Map<String, Long> = text.split(',').mapNotNull { e ->
            val i = e.lastIndexOf('=')
            val v = e.substring(i + 1).toLongOrNull()
            if (i <= 0 || v == null) null else e.substring(0, i) to v
        }.toMap()

        /** Lignes illisibles ignorées. */
        fun decode(text: String): StatsData = StatsData(
            text.lineSequence().mapNotNull { line ->
                val p = line.trim().split(';')
                if (p.size !in 5..7) return@mapNotNull null
                val n = p.take(5).map { it.toLongOrNull() ?: return@mapNotNull null }
                val perApp = if (p.size >= 6) decodeApps(p[5]) else emptyMap()
                val screen = if (p.size == 7) decodeApps(p[6]) else emptyMap()
                n[0] to DayStats(n[1], n[2].toInt(), n[3].toInt(), n[4].toInt(), perApp, screen)
            }.toMap(),
        )
    }
}
