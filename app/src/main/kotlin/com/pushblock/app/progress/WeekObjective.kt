package com.pushblock.app.progress

import com.pushblock.app.home.DayFailure
import com.pushblock.app.home.HomeLogic
import com.pushblock.app.settings.AppLabels
import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.StatsData

/** État d'un jour de la semaine de l'objectif « 7 jours sous tes limites ». */
enum class ObjectiveDayState {
    /** Jour clos validé (règle de la série). */
    VALID,
    /** Jour clos raté, ou aujourd'hui déjà raté (jamais validé avant minuit, mais peut être raté en cours de journée). */
    FAILED,
    /** Aujourd'hui, pas encore raté : en cours, jamais validé avant minuit. */
    TODAY,
    FUTURE,
    /** Jour d'avant le premier jour de statistiques : ni validé ni raté. */
    NO_DATA,
}

enum class ObjectiveStatus {
    /** Aucun jour raté ; 7/7 encore possible. */
    IN_PROGRESS,
    /** Au moins un jour sans données (installation en cours de semaine) et aucun jour raté : 7/7 impossible cette semaine-là. */
    FIRST_WEEK,
    /** Au moins un jour raté (aujourd'hui compris) : prime sur [FIRST_WEEK]. */
    MISSED,
    REACHED,
}

/** Un jour de la liste : [failures] = causes (même liste que [HomeLogic.dayValid]) ; [warn] : aujourd'hui, une appli dépasse 80 % de sa limite. */
data class ObjectiveDay(val day: Long, val state: ObjectiveDayState, val failures: List<DayFailure> = emptyList(), val warn: Boolean = false) {
    /** Jours passés et aujourd'hui ouvrent la Série J de ce jour ; « à venir » et « pas de données » non. */
    val tappable: Boolean get() = state == ObjectiveDayState.VALID || state == ObjectiveDayState.FAILED || state == ObjectiveDayState.TODAY

    val label: String get() = WeekObjective.dayLabel(day)

    /** Seconde ligne d'une rangée : « Sous tes limites », « Instagram +12min · 1 joker », « En cours », « À venir », « Pas de données ». */
    val reason: String get() = when (state) {
        ObjectiveDayState.VALID -> "Sous tes limites"
        ObjectiveDayState.FAILED -> if (failures.isEmpty()) "Limite atteinte" else failures.joinToString(" · ") { WeekObjective.short(it) }
        ObjectiveDayState.TODAY -> "En cours"
        ObjectiveDayState.FUTURE -> "À venir"
        ObjectiveDayState.NO_DATA -> "Pas de données"
    }
}

/**
 * Objectif « 7 jours sous tes limites » : sept jours, du lundi au dimanche, validés avec la règle de la série ([HomeLogic.failures] /
 * [HomeLogic.dayValid], figée à la clôture du jour avec les limites de ce jour). Voir [WeekObjectives.build].
 * Le lundi, la semaine affichée est celle qui vient de finir ([finishedWeek]) avec son résultat final, jusqu'à la fin du lundi.
 */
data class WeekObjective(val weekStart: Long, val today: Long, val days: List<ObjectiveDay>, val finishedWeek: Boolean) {
    /** N : jours clos validés (aujourd'hui n'est jamais compté). */
    val validatedCount: Int get() = days.count { it.state == ObjectiveDayState.VALID }

    private val hasFailure get() = days.any { it.state == ObjectiveDayState.FAILED }
    private val hasNoData get() = days.any { it.state == ObjectiveDayState.NO_DATA }

    val status: ObjectiveStatus get() = when {
        hasFailure -> ObjectiveStatus.MISSED
        validatedCount == days.size -> ObjectiveStatus.REACHED
        hasNoData -> ObjectiveStatus.FIRST_WEEK
        else -> ObjectiveStatus.IN_PROGRESS
    }

    /** 7/7 encore possible : aucun jour raté et aucun jour sans données (un jour sans données ne se rattrape pas). */
    val reachable: Boolean get() = status == ObjectiveStatus.IN_PROGRESS || status == ObjectiveStatus.REACHED

    /** M : jours restants, aujourd'hui compris (0 pour une semaine finie). */
    val daysLeft: Int get() = if (finishedWeek) 0 else (weekStart + 6 - today + 1).toInt().coerceIn(0, 7)

    /** Premier jour raté de la semaine (chronologique). */
    val firstFailed: ObjectiveDay? get() = days.firstOrNull { it.state == ObjectiveDayState.FAILED }

    /** Sous-titre de la carte (Accueil et tête de l'écran détail). */
    val subtitle: String get() = when (status) {
        ObjectiveStatus.IN_PROGRESS -> "$validatedCount sur ${days.size} · encore $daysLeft ${if (daysLeft > 1) "jours" else "jour"}"
        ObjectiveStatus.FIRST_WEEK -> "Première semaine · $validatedCount ${if (validatedCount > 1) "validés" else "validé"}"
        ObjectiveStatus.MISSED -> if (finishedWeek) "Manqué la semaine dernière" else "Manqué cette semaine"
        ObjectiveStatus.REACHED -> "Atteint"
    }

    /** Phrase principale de l'écran détail. */
    val headline: String get() {
        val n = validatedCount
        val validated = when (n) { 0 -> "Aucun jour validé"; 1 -> "1 jour validé"; else -> "$n jours validés" }
        return when (status) {
            ObjectiveStatus.IN_PROGRESS -> "$validated${if (n == 0) " pour l'instant" else ""}. Reste sous tes limites jusqu'à dimanche pour l'atteindre."
            ObjectiveStatus.FIRST_WEEK ->
                if (finishedWeek) "Ta première semaine complète commence aujourd'hui. $validated pour l'instant."
                else "Ta première semaine complète commence lundi. $validated pour l'instant."
            ObjectiveStatus.MISSED -> {
                val d = firstFailed!!
                val whenText = if (d.day == today) "aujourd'hui" else WEEKDAYS[Math.floorMod(d.day + 3, 7L).toInt()]
                "Objectif manqué : $whenText, ${joinAnd(d.failures.map { sentence(it) }.ifEmpty { listOf("une limite a été atteinte") })}. " +
                    if (finishedWeek) "Nouvel essai aujourd'hui." else "Nouvel essai lundi."
            }
            ObjectiveStatus.REACHED -> "Bravo, ${days.size} jours sur ${days.size} sous tes limites ${if (finishedWeek) "la semaine dernière" else "cette semaine"}."
        }
    }

    companion object {
        val WEEKDAYS = listOf("lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche")

        private val MONTHS = listOf("janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc.")

        /** Libellé d'une rangée : « Lundi 26 oct. ». */
        fun dayLabel(day: Long): String {
            val date = java.time.LocalDate.ofEpochDay(day)
            return "${WEEKDAYS[Math.floorMod(day + 3, 7L).toInt()].replaceFirstChar { it.uppercase() }} ${date.dayOfMonth} ${MONTHS[date.monthValue - 1]}"
        }

        /** « a », « a et b », « a, b et c ». */
        fun joinAnd(parts: List<String>): String = when (parts.size) {
            0 -> ""
            1 -> parts[0]
            else -> parts.dropLast(1).joinToString(", ") + " et " + parts.last()
        }

        /** Texte court d'une cause (liste) : « Instagram +12min », « 1 joker », « 2 défis de blocage ». */
        fun short(f: DayFailure): String = when (f) {
            is DayFailure.AppOverLimit -> {
                val over = f.usedMs - f.limitMs
                if (over > 0) "${AppLabels.of(f.pkg)} +${DurationText.plain((over + 59_999L) / 60_000L * 60_000L)}" else "${AppLabels.of(f.pkg)} limite atteinte"
            }
            is DayFailure.TotalOverLimit -> "Limite atteinte"
            is DayFailure.Emergencies -> if (f.count > 1) "${f.count} jokers" else "1 joker"
            is DayFailure.BlockChallenges -> if (f.count > 1) "${f.count} défis de blocage" else "1 défi de blocage"
            DayFailure.AppBlockedNow -> "Appli bloquée"
        }

        /** Cause en proposition de la phrase principale : « Instagram a dépassé sa limite », « un joker a été utilisé ». */
        fun sentence(f: DayFailure): String = when (f) {
            is DayFailure.AppOverLimit -> "${AppLabels.of(f.pkg)} a ${if (f.usedMs > f.limitMs) "dépassé" else "atteint"} sa limite"
            is DayFailure.TotalOverLimit -> "une limite a été atteinte"
            is DayFailure.Emergencies -> if (f.count > 1) "${f.count} jokers ont été utilisés" else "un joker a été utilisé"
            is DayFailure.BlockChallenges -> if (f.count > 1) "${f.count} défis de blocage ont été lancés" else "un défi de blocage a été lancé"
            DayFailure.AppBlockedNow -> "une appli est bloquée"
        }
    }
}

object WeekObjectives {
    const val DAYS = 7

    /**
     * Construit l'objectif. [currentWeekStart] : lundi de la semaine en cours ; si [today] est ce lundi, la semaine affichée est la précédente
     * (résultat final), sinon la semaine en cours.
     *
     * Règles pour chaque jour :
     * - après [today] : à venir ; avant le premier jour de statistiques : sans données (jamais raté) ;
     * - [today] : jamais validé ; raté dès qu'il a une cause d'échec ([HomeLogic.failures] avec les limites actuelles, ou [blockedNow]) ;
     * - jour clos avec ligne : valeur figée (`frozen.validated`) et causes calculées avec les limites figées de ce jour ; sans figeage
     *   (pas encore clos par le minuteur) : limites actuelles, comme la série ;
     * - jour clos sans ligne après le premier jour de statistiques : aucun usage, validé (comme la série).
     */
    fun build(stats: StatsData, currentWeekStart: Long, today: Long, thresholdsMs: Map<String, Long>, blockedNow: Boolean): WeekObjective {
        val finished = today == currentWeekStart
        val start = if (finished) currentWeekStart - 7 else currentWeekStart
        val first = stats.days.keys.minOrNull() ?: today
        val days = (0L until DAYS).map { i ->
            val day = start + i
            when {
                day > today -> ObjectiveDay(day, ObjectiveDayState.FUTURE)
                day < first -> ObjectiveDay(day, ObjectiveDayState.NO_DATA)
                day == today -> todayOf(stats.days[day] ?: DayStats(), day, thresholdsMs, blockedNow)
                else -> closedDay(stats.days[day], day, thresholdsMs)
            }
        }
        return WeekObjective(start, today, days, finished)
    }

    private fun todayOf(d: DayStats, day: Long, thresholdsMs: Map<String, Long>, blockedNow: Boolean): ObjectiveDay {
        val failures = HomeLogic.failures(d, thresholdsMs).ifEmpty { if (blockedNow) listOf(DayFailure.AppBlockedNow) else emptyList() }
        if (failures.isNotEmpty()) return ObjectiveDay(day, ObjectiveDayState.FAILED, failures)
        // Même seuil que la Série J : une appli au-delà de 80 % de sa limite sans l'atteindre.
        val warn = d.perApp.any { (pkg, ms) -> thresholdsMs[pkg]?.let { it > 0 && ms > it * 8 / 10 } == true }
        return ObjectiveDay(day, ObjectiveDayState.TODAY, warn = warn)
    }

    private fun closedDay(d: DayStats?, day: Long, thresholdsMs: Map<String, Long>): ObjectiveDay {
        if (d == null) return ObjectiveDay(day, ObjectiveDayState.VALID)
        val limits = d.frozen?.appLimits ?: thresholdsMs
        val ok = d.frozen?.validated ?: HomeLogic.dayValid(d, thresholdsMs)
        return if (ok) ObjectiveDay(day, ObjectiveDayState.VALID) else ObjectiveDay(day, ObjectiveDayState.FAILED, HomeLogic.failures(d, limits))
    }
}
