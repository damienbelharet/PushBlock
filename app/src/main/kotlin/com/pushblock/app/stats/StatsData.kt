package com.pushblock.app.stats

import com.pushblock.app.journey.Exercise
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Un défi de pompes réussi : horodatage (ms epoch) et répétitions. */
data class ChallengeEntry(val atMs: Long, val reps: Int)

/**
 * Limites et objectif en vigueur à la clôture d'un jour, figés pour que sceaux et série du passé ne changent plus quand on modifie les réglages.
 * [validated] = jour « sous les limites » pour la série (règle de [com.pushblock.app.home.HomeLogic.dayValid] avec [appLimits]).
 */
data class FrozenDay(
    val screenLimitMs: Long, val appLimits: Map<String, Long>, val pushGoal: Int, val validated: Boolean,
    /** Applis surveillées ÉLIGIBLES (catégorie, voir xp/AppEligibility) ce jour-là ; null = inconnu (jour figé avant ce champ) : non éligible. */
    val eligibleApps: Set<String>? = null,
) {
    /** Au moins une appli surveillée éligible ce jour-là : condition des récompenses d'XP liées aux limites. */
    val hasEligibleApp: Boolean get() = !eligibleApps.isNullOrEmpty()
}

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
    /** Temps d'écran total par heure locale (0..23, ms) ; vide avant les compteurs horaires. */
    val screenHours: Map<Int, Long> = emptyMap(),
    /** Temps des applis surveillées par heure locale, par package. */
    val appHours: Map<String, Map<Int, Long>> = emptyMap(),
    /** Chaque défi de pompes réussi (blocage ou libre) avec son heure ; vide avant le journal. */
    val challengeLog: List<ChallengeEntry> = emptyList(),
    /** Limites figées à la clôture du jour ; null tant que le jour n'est pas clos. */
    val frozen: FrozenDay? = null,
    /**
     * Durée sans surveillance de ce jour (service d'accessibilité coupé, mesurée sur elapsedRealtime dans un même démarrage, Q41).
     * Au-delà de [com.pushblock.app.home.DayVerdict.MAX_UNMONITORED_MS], le jour est raté.
     */
    val unmonitoredMs: Long = 0L,
    /**
     * Supplément de limite du jour gagné au défi libre et ATTRIBUÉ à chaque appli (ms, option A, PLAN_horloge_serie.md §17.3) : limite
     * du jour = limite + supplément. Source unique du supplément (le minuteur en garde une copie relue d'ici). 15ᵉ champ.
     */
    val freeBonus: Map<String, Long> = emptyMap(),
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
        mergeHours(screenHours, o.screenHours),
        (appHours.keys + o.appHours.keys).associateWith { mergeHours(appHours[it].orEmpty(), o.appHours[it].orEmpty()) },
        challengeLog + o.challengeLog, null, unmonitoredMs + o.unmonitoredMs, merge(freeBonus, o.freeBonus),
    )

    private fun mergeHours(a: Map<Int, Long>, b: Map<Int, Long>) = (a.keys + b.keys).associateWith { (a[it] ?: 0L) + (b[it] ?: 0L) }

    private fun merge(a: Map<String, Long>, b: Map<String, Long>) =
        (a.keys + b.keys).associateWith { (a[it] ?: 0L) + (b[it] ?: 0L) }
}

/**
 * Statistiques par jour (clé = jour local en epoch day), 90 jours conservés. Immuable et pur : chaque ajout
 * renvoie une nouvelle instance et purge ce qui dépasse 90 jours avant le jour de l'ajout.
 * [calendar] : ce que l'horloge de confiance sait des jours (plages enjambées, premier jour confirmé, `gaps_known_from`), attaché à
 * chaque publication par `StatsRepository`, jamais encodé ; gardé par toutes les opérations.
 */
data class StatsData(val days: Map<Long, DayStats> = emptyMap(), val calendar: DayCalendar = DayCalendar()) {
    /**
     * [endMs] : instant (ms epoch) où se termine ce temps, pour le répartir par heure ; [Long.MIN_VALUE] = pas de détail horaire.
     * [zone] : fuseau de ces heures (celui du `Moment`), obligatoire dès qu'il y a un [endMs] (jamais le fuseau du processus).
     */
    fun addUsage(day: Long, pkg: String, ms: Long, endMs: Long = Long.MIN_VALUE, zone: ZoneId? = null) =
        update(day) {
            it.copy(
                usageMs = it.usageMs + ms, perApp = it.perApp + (pkg to (it.perApp[pkg] ?: 0L) + ms),
                appHours = if (endMs == Long.MIN_VALUE) it.appHours
                else it.appHours + (pkg to addHours(it.appHours[pkg].orEmpty(), day, ms, endMs, zoneFor(zone))),
            )
        }

    /** Temps d'écran (toutes applis) : séparé du temps des applis surveillées, qui alimente le blocage. */
    fun addScreenTime(day: Long, pkg: String, ms: Long, endMs: Long = Long.MIN_VALUE, zone: ZoneId? = null) =
        update(day) {
            it.copy(
                screenPerApp = it.screenPerApp + (pkg to (it.screenPerApp[pkg] ?: 0L) + ms),
                screenHours = if (endMs == Long.MIN_VALUE) it.screenHours else addHours(it.screenHours, day, ms, endMs, zoneFor(zone)),
            )
        }

    private fun zoneFor(zone: ZoneId?): ZoneId = zone ?: error("fuseau obligatoire avec un instant de fin (heures des stats)")

    /** Défi réussi de [reps] répétitions de [exercise] (la pompe par défaut : les données existantes sont des pompes). */
    fun addChallenge(day: Long, reps: Int, exercise: Exercise = Exercise.POMPE, atMs: Long = Long.MIN_VALUE) = update(day) {
        if (exercise == Exercise.POMPE) it.copy(
            challenges = it.challenges + 1, pushUps = it.pushUps + reps,
            challengeLog = if (atMs == Long.MIN_VALUE) it.challengeLog else it.challengeLog + ChallengeEntry(atMs, reps),
        )
        else it.copy(challenges = it.challenges + 1, otherReps = it.otherReps + (exercise to it.reps(exercise) + reps))
    }

    /** Défi libre réussi : [pushUps] pompes (comptées dans le total du jour) et [minutes] gagnées, sans compter comme défi de blocage. */
    fun addFreeChallenge(day: Long, pushUps: Int, minutes: Int, atMs: Long = Long.MIN_VALUE) = update(day) {
        it.copy(
            freeChallenges = it.freeChallenges + 1, freePushUps = it.freePushUps + pushUps, freeMinutes = it.freeMinutes + minutes,
            pushUps = it.pushUps + pushUps,
            challengeLog = if (atMs == Long.MIN_VALUE) it.challengeLog else it.challengeLog + ChallengeEntry(atMs, pushUps),
        )
    }

    /**
     * Crédit du défi libre ATTRIBUÉ à [pkg] le jour [day] (option A, §17.2) : supplément de limite du jour et minutes gagnées
     * (`freeMinutes` = gain réel, écrit à l'attribution) ; le défi lui-même (pompes, journal) est déjà noté par [addFreeChallenge].
     */
    fun addFreeBonus(day: Long, pkg: String, ms: Long) = if (ms <= 0L) this else update(day) {
        it.copy(freeBonus = it.freeBonus + (pkg to (it.freeBonus[pkg] ?: 0L) + ms), freeMinutes = it.freeMinutes + (ms / 60_000L).toInt())
    }

    fun addEmergency(day: Long) = update(day) { it.copy(emergencies = it.emergencies + 1) }

    /** Ligne vide du jour [day] si elle n'existe pas (jour surveillé sans usage, Q34) ; sans effet sinon. */
    fun touch(day: Long): StatsData = if (day in days) this else update(day) { it }

    /** [ms] sans surveillance sur le jour [day] (Q41). */
    fun addUnmonitored(day: Long, ms: Long): StatsData =
        if (ms <= 0L) this else update(day) { it.copy(unmonitoredMs = it.unmonitoredMs + ms) }

    private fun update(day: Long, f: (DayStats) -> DayStats): StatsData =
        copy(days = days + (day to f(days[day] ?: DayStats()))).purge(day)

    /**
     * Fige les jours passés (avant [today]) qui ont des données et ne sont pas encore clos : [screenLimitMs], limites par appli et objectif
     * de pompes en vigueur, et [validate] (règle de série) calculée avec ces limites. Le jour en cours n'est jamais figé.
     */
    fun freezeBefore(
        today: Long, screenLimitMs: Long, appLimits: Map<String, Long>, pushGoal: Int, eligibleApps: Set<String>? = null,
        validate: (DayStats, Map<String, Long>) -> Boolean,
    ): StatsData = freezeBefore(today, screenLimitMs, { appLimits }, pushGoal, eligibleApps, validate)

    /** Comme ci-dessus, avec les limites propres à chaque jour clos ([appLimitsFor], jours provisoires de la phase 3b). */
    fun freezeBefore(
        today: Long, screenLimitMs: Long, appLimitsFor: (Long) -> Map<String, Long>, pushGoal: Int, eligibleApps: Set<String>?,
        validate: (DayStats, Map<String, Long>) -> Boolean,
    ): StatsData = freezeBeforeEach(today, screenLimitMs, appLimitsFor, pushGoal, { eligibleApps }, validate)

    /** Comme ci-dessus, avec les applis éligibles propres à chaque jour clos ([eligibleFor], P16). */
    fun freezeBeforeEach(
        today: Long, screenLimitMs: Long, appLimitsFor: (Long) -> Map<String, Long>, pushGoal: Int, eligibleFor: (Long) -> Set<String>?,
        validate: (DayStats, Map<String, Long>) -> Boolean,
    ): StatsData {
        if (days.none { (d, s) -> d < today && s.frozen == null }) return this
        return copy(days = days.mapValues { (d, s) ->
            if (d < today && s.frozen == null) {
                val limits = appLimitsFor(d)
                s.copy(frozen = FrozenDay(screenLimitMs, limits, pushGoal, validate(s, limits), eligibleFor(d)))
            } else s
        })
    }

    /**
     * Fusion jour par jour avec [other] (P4 : ce qui a été compté en mémoire pendant le chargement du disque) : champs additionnés,
     * journaux des défis réunis (triés par instant), clôture du jour gardée (celle de ce côté-ci d'abord).
     */
    fun mergedWith(other: StatsData): StatsData {
        if (other.days.isEmpty()) return this
        if (days.isEmpty()) return other
        return copy(days = (days.keys + other.days.keys).associateWith { d ->
            val a = days[d]
            val b = other.days[d]
            when {
                a == null -> b!!
                b == null -> a
                else -> (a + b).copy(challengeLog = (a.challengeLog + b.challengeLog).sortedBy { it.atMs }, frozen = a.frozen ?: b.frozen)
            }
        })
    }

    /** Garde les [KEEP_DAYS] derniers jours jusqu'à [today] inclus. */
    fun purge(today: Long): StatsData {
        val oldest = today - KEEP_DAYS + 1
        return if (days.keys.all { it >= oldest }) this else copy(days = days.filterKeys { it >= oldest })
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
            s.screenHours.entries.sortedBy { it.key }.joinToString(",") { "${it.key}=${it.value}" },
            s.appHours.entries.sortedBy { it.key }.joinToString(",") { (pkg, h) -> h.entries.sortedBy { it.key }.joinToString(",") { "$pkg@${it.key}=${it.value}" } },
            s.challengeLog.joinToString(",") { "${it.atMs}:${it.reps}" },
            s.frozen?.let { f ->
                "${f.screenLimitMs}|${f.pushGoal}|${if (f.validated) 1 else 0}|${encodeApps(f.appLimits)}" +
                    (f.eligibleApps?.let { "|" + it.sorted().joinToString(",") } ?: "")
            }.orEmpty(),
            // 14ᵉ champ (Q41) : seulement s'il est non nul ; `frozen` vide garde alors sa place.
            if (s.unmonitoredMs != 0L) "${s.unmonitoredMs}" else "",
            // 15ᵉ champ (phase 5a, §17.3) : supplément du défi libre par appli, seulement s'il n'est pas vide.
            encodeApps(s.freeBonus),
        ).dropLastWhile { it.isEmpty() }
        (listOf("$d", "${s.usageMs}", "${s.challenges}", "${s.pushUps}", "${s.emergencies}") + fields).joinToString(";")
    }

    companion object {
        const val KEEP_DAYS = 400

        private fun encodeApps(m: Map<String, Long>) = m.entries.joinToString(",") { "${it.key}=${it.value}" }

        private fun decodeApps(text: String): Map<String, Long> = text.split(',').mapNotNull { e ->
            val i = e.lastIndexOf('=')
            val v = e.substring(i + 1).toLongOrNull()
            if (i <= 0 || v == null) null else e.substring(0, i) to v
        }.toMap()

        /** « pkg@heure=ms,… » : les packages ne contiennent ni « @ » ni « = ». */
        private fun decodeAppHours(text: String): Map<String, Map<Int, Long>> {
            val out = LinkedHashMap<String, MutableMap<Int, Long>>()
            text.split(',').forEach { e ->
                val at = e.lastIndexOf('@'); val eq = e.lastIndexOf('=')
                if (at <= 0 || eq < at) return@forEach
                val h = e.substring(at + 1, eq).toIntOrNull() ?: return@forEach
                val v = e.substring(eq + 1).toLongOrNull() ?: return@forEach
                out.getOrPut(e.substring(0, at)) { mutableMapOf() }[h] = v
            }
            return out
        }

        private fun decodeFrozen(text: String): FrozenDay? {
            val f = text.split('|', limit = 5)
            if (f.size < 3) return null
            return FrozenDay(
                f[0].toLongOrNull() ?: return null, if (f.size >= 4) decodeApps(f[3]) else emptyMap(),
                f[1].toIntOrNull() ?: return null, f[2] == "1",
                if (f.size == 5) f[4].split(',').filter { it.isNotEmpty() }.toSet() else null,
            )
        }

        private fun startOfDayMs(day: Long, zone: ZoneId) = LocalDate.ofEpochDay(day).atStartOfDay(zone).toInstant().toEpochMilli()

        /**
         * Répartit [ms] se terminant à [endMs] sur les heures locales de [day] (le segment est borné au jour : ce qui dépasse minuit ou
         * précède 0 h n'est pas compté ici). Les heures qui changent d'offset (heure d'été) restent indexées par l'heure murale.
         */
        fun addHours(hours: Map<Int, Long>, day: Long, ms: Long, endMs: Long, zone: ZoneId): Map<Int, Long> {
            val dayStart = startOfDayMs(day, zone)
            val dayEnd = startOfDayMs(day + 1, zone)
            val end = minOf(endMs, dayEnd)
            var cursor = maxOf(endMs - ms, dayStart)
            if (end <= cursor) return hours
            val out = hours.toMutableMap()
            while (cursor < end) {
                val z = Instant.ofEpochMilli(cursor).atZone(zone)
                val next = minOf(z.truncatedTo(java.time.temporal.ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli(), end)
                out[z.hour] = (out[z.hour] ?: 0L) + (next - cursor)
                cursor = next
            }
            return out
        }

        /** Lignes illisibles ignorées. */
        fun decode(text: String): StatsData = StatsData(
            text.lineSequence().mapNotNull { line ->
                val p = line.trim().split(';')
                if (p.size !in 5..15) return@mapNotNull null
                val n = p.take(5).map { it.toLongOrNull() ?: return@mapNotNull null }
                val perApp = if (p.size >= 6) decodeApps(p[5]) else emptyMap()
                val screen = if (p.size >= 7) decodeApps(p[6]) else emptyMap()
                val free = if (p.size >= 8) p[7].split(',').mapNotNull { it.toIntOrNull() } else emptyList()
                val others = if (p.size >= 9) decodeApps(p[8]).mapNotNull { (k, v) -> Exercise.entries.firstOrNull { it.name == k }?.let { it to v.toInt() } }.toMap() else emptyMap()
                val sHours = if (p.size >= 10) decodeApps(p[9]).mapNotNull { (k, v) -> k.toIntOrNull()?.let { it to v } }.toMap() else emptyMap()
                val aHours = if (p.size >= 11) decodeAppHours(p[10]) else emptyMap()
                val log = if (p.size >= 12) p[11].split(',').mapNotNull { e ->
                    val i = e.indexOf(':'); val t = e.substring(0, maxOf(i, 0)).toLongOrNull(); val r = e.substring(i + 1).toIntOrNull()
                    if (i <= 0 || t == null || r == null) null else ChallengeEntry(t, r)
                } else emptyList()
                val frozen = if (p.size >= 13) decodeFrozen(p[12]) else null
                val unmonitored = if (p.size >= 14) p[13].toLongOrNull() ?: 0L else 0L
                val freeBonus = if (p.size >= 15) decodeApps(p[14]).filterValues { it > 0L } else emptyMap()
                n[0] to DayStats(
                    n[1], n[2].toInt(), n[3].toInt(), n[4].toInt(), perApp, screen,
                    free.getOrElse(0) { 0 }, free.getOrElse(1) { 0 }, free.getOrElse(2) { 0 }, others,
                    sHours, aHours, log, frozen, unmonitored, freeBonus,
                )
            }.toMap(),
        )
    }
}
