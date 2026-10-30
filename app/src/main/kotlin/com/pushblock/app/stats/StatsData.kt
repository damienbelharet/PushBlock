package com.pushblock.app.stats

import com.pushblock.app.journey.Exercise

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
    /** Défis libres réussis, et leurs pompes (déjà comprises dans [pushUps]) et minutes gagnées. Ils ne comptent pas dans [challenges]. */
    val freeChallenges: Int = 0,
    val freePushUps: Int = 0,
    val freeMinutes: Int = 0,
    /** Répétitions des exercices autres que la pompe (squat, gainage : prévus, pas encore implémentés). */
    val otherReps: Map<Exercise, Int> = emptyMap(),
) {
    /** Répétitions de [e] ce jour-là ([pushUps] pour la pompe). */
    fun reps(e: Exercise): Int = if (e == Exercise.POMPE) pushUps else otherReps[e] ?: 0

    /** Temps d'écran total du jour (toutes applis, hors lanceur et PushBlock). */
    val screenMs: Long get() = screenPerApp.values.sum()

    operator fun plus(o: DayStats) = DayStats(
        usageMs + o.usageMs, challenges + o.challenges, pushUps + o.pushUps, emergencies + o.emergencies,
        merge(perApp, o.perApp), merge(screenPerApp, o.screenPerApp),
        freeChallenges + o.freeChallenges, freePushUps + o.freePushUps, freeMinutes + o.freeMinutes,
        (otherReps.keys + o.otherReps.keys).associateWith { (otherReps[it] ?: 0) + (o.otherReps[it] ?: 0) },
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

    /** Défi réussi de [reps] répétitions de [exercise] (la pompe par défaut : les données existantes sont des pompes). */
    fun addChallenge(day: Long, reps: Int, exercise: Exercise = Exercise.POMPE) = update(day) {
        if (exercise == Exercise.POMPE) it.copy(challenges = it.challenges + 1, pushUps = it.pushUps + reps)
        else it.copy(challenges = it.challenges + 1, otherReps = it.otherReps + (exercise to it.reps(exercise) + reps))
    }

    /** Défi libre réussi : [pushUps] pompes (comptées dans le total du jour) et [minutes] gagnées, sans compter comme défi de blocage. */
    fun addFreeChallenge(day: Long, pushUps: Int, minutes: Int) = update(day) {
        it.copy(
            freeChallenges = it.freeChallenges + 1, freePushUps = it.freePushUps + pushUps, freeMinutes = it.freeMinutes + minutes,
            pushUps = it.pushUps + pushUps,
        )
    }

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
     * Une ligne par jour : jour;usage;défis;pompes;urgences[;détail par appli[;temps d'écran par appli[;défis libres[;autres exercices]]]]
     * (champs absents des anciennes lignes, les derniers champs vides sont omis). Détail par appli : package=ms,… ; défis libres :
     * nombre,pompes,minutes ; autres exercices : EXERCICE=répétitions,…
     */
    fun encode(): String = days.entries.sortedBy { it.key }.joinToString("\n") { (d, s) ->
        val fields = listOf(
            encodeApps(s.perApp), encodeApps(s.screenPerApp),
            if (s.freeChallenges == 0 && s.freePushUps == 0 && s.freeMinutes == 0) "" else "${s.freeChallenges},${s.freePushUps},${s.freeMinutes}",
            s.otherReps.entries.joinToString(",") { "${it.key.name}=${it.value}" },
        ).dropLastWhile { it.isEmpty() }
        (listOf("$d", "${s.usageMs}", "${s.challenges}", "${s.pushUps}", "${s.emergencies}") + fields).joinToString(";")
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
                if (p.size !in 5..9) return@mapNotNull null
                val n = p.take(5).map { it.toLongOrNull() ?: return@mapNotNull null }
                val perApp = if (p.size >= 6) decodeApps(p[5]) else emptyMap()
                val screen = if (p.size >= 7) decodeApps(p[6]) else emptyMap()
                val free = if (p.size >= 8) p[7].split(',').mapNotNull { it.toIntOrNull() } else emptyList()
                val others = if (p.size >= 9) decodeApps(p[8]).mapNotNull { (k, v) -> Exercise.entries.firstOrNull { it.name == k }?.let { it to v.toInt() } }.toMap() else emptyMap()
                n[0] to DayStats(
                    n[1], n[2].toInt(), n[3].toInt(), n[4].toInt(), perApp, screen,
                    free.getOrElse(0) { 0 }, free.getOrElse(1) { 0 }, free.getOrElse(2) { 0 }, others,
                )
            }.toMap(),
        )
    }
}
