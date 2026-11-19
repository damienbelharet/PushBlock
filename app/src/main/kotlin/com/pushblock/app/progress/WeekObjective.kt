package com.pushblock.app.progress

import com.pushblock.app.home.DayFailure
import com.pushblock.app.home.DayVerdict
import com.pushblock.app.home.HomeLogic
import com.pushblock.app.home.VerdictKind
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
    /** Jour sans ligne de statistiques (avant le premier jour de données, ou aucun usage enregistré) : ni validé ni raté, et sans bonus de jour. */
    NO_DATA,
}

enum class ObjectiveStatus {
    /** Aucun jour raté, semaine pas finie. */
    IN_PROGRESS,
    /** Au moins un jour raté (aujourd'hui compris). */
    MISSED,
    /** Semaine finie, aucune défaillance et au moins [WeekObjectives.MIN_DATA_DAYS] jours validés. */
    REACHED,
    /** Semaine finie sans défaillance mais avec moins de [WeekObjectives.MIN_DATA_DAYS] jours avec données. */
    NOT_ENOUGH_DATA,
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

    /** Tous les jours sont clos (ni aujourd'hui ni à venir). */
    val closed: Boolean get() = days.none { it.state == ObjectiveDayState.TODAY || it.state == ObjectiveDayState.FUTURE }

    /**
     * Une seule fonction de vérité (Accueil, détail, journal d'XP). Un jour sans ligne de statistiques ne fait pas échouer la semaine mais
     * ne compte pas : ATTEINT exige une semaine close, aucune défaillance et au moins [WeekObjectives.MIN_DATA_DAYS] jours validés.
     */
    val status: ObjectiveStatus get() = when {
        hasFailure -> ObjectiveStatus.MISSED
        !closed -> ObjectiveStatus.IN_PROGRESS
        validatedCount >= WeekObjectives.MIN_DATA_DAYS -> ObjectiveStatus.REACHED
        else -> ObjectiveStatus.NOT_ENOUGH_DATA
    }

    /** Encore atteignable : aucun jour raté et assez de jours restants (aujourd'hui compris) pour arriver à [WeekObjectives.MIN_DATA_DAYS] validés. */
    val reachable: Boolean get() = status == ObjectiveStatus.REACHED ||
        (status == ObjectiveStatus.IN_PROGRESS && validatedCount + daysLeft >= WeekObjectives.MIN_DATA_DAYS)

    /** M : jours restants, aujourd'hui compris (0 pour une semaine finie). */
    val daysLeft: Int get() = if (finishedWeek) 0 else (weekStart + 6 - today + 1).toInt().coerceIn(0, 7)

    /** Premier jour raté de la semaine (chronologique). */
    val firstFailed: ObjectiveDay? get() = days.firstOrNull { it.state == ObjectiveDayState.FAILED }

    /** « N jours sur 7 » pour [n] jours (le N défile à l'apparition de l'Accueil : même texte à chaque image). */
    fun inProgressSubtitle(n: Int): String = "$n ${if (n > 1) "jours" else "jour"} sur ${days.size}"

    /** Sous-titre de la carte (Accueil et tête de l'écran détail). */
    val subtitle: String get() = when (status) {
        ObjectiveStatus.IN_PROGRESS -> inProgressSubtitle(validatedCount)
        ObjectiveStatus.MISSED -> if (finishedWeek) "Semaine manquée" else "Manqué cette semaine"
        ObjectiveStatus.REACHED -> "Semaine réussie"
        ObjectiveStatus.NOT_ENOUGH_DATA -> "Pas assez de données"
    }

    /** Phrase principale de l'écran détail. */
    val headline: String get() {
        val n = validatedCount
        val validated = when (n) { 0 -> "Aucun jour validé"; 1 -> "1 jour validé"; else -> "$n jours validés" }
        return when (status) {
            ObjectiveStatus.IN_PROGRESS -> "$validated${if (n == 0) " pour l'instant" else ""}. Reste sous tes limites jusqu'à dimanche pour l'atteindre."
            ObjectiveStatus.NOT_ENOUGH_DATA ->
                "Pas assez de jours avec des données pour valider la semaine : $n sur ${WeekObjectives.MIN_DATA_DAYS} au minimum. ${if (finishedWeek) "Nouvel essai aujourd'hui." else "Nouvel essai lundi."}"
            ObjectiveStatus.MISSED -> {
                val d = firstFailed!!
                val whenText = if (d.day == today) "aujourd'hui" else WEEKDAYS[Math.floorMod(d.day + 3, 7L).toInt()]
                "Objectif manqué : $whenText, ${joinAnd(d.failures.map { sentence(it) }.ifEmpty { listOf("une limite a été atteinte") })}. " +
                    if (finishedWeek) "Nouvel essai aujourd'hui." else "Nouvel essai lundi."
            }
            ObjectiveStatus.REACHED -> "Bravo, aucune limite dépassée ${if (finishedWeek) "la semaine dernière" else "cette semaine"} ($n jours validés)."
        }
    }

    companion object {
        /** Espace insécable entre un nombre et son mot (la même que les durées, [HomeLogic.NBSP]). */
        private const val NB = HomeLogic.NBSP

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
            is DayFailure.AppOverLimit -> "${AppLabels.of(f.pkg)} ${DurationText.overLimitShort(f.usedMs - f.limitMs)}"
            is DayFailure.TotalOverLimit -> "Limite atteinte"
            // Espace insécable entre le nombre et le mot : « 1 joker » jamais coupé en fin de rangée.
            is DayFailure.Emergencies -> if (f.count > 1) "${f.count}${NB}jokers" else "1${NB}joker"
            is DayFailure.BlockChallenges -> if (f.count > 1) "${f.count}${NB}défis de blocage" else "1${NB}défi de blocage"
            DayFailure.AppBlockedNow -> "Appli bloquée"
            DayFailure.NotMonitored -> "PushBlock désactivé"
        }

        /** Cause en proposition de la phrase principale : « Instagram a dépassé sa limite », « un joker a été utilisé ». */
        fun sentence(f: DayFailure): String = when (f) {
            is DayFailure.AppOverLimit -> "${AppLabels.of(f.pkg)} a ${if (DurationText.isOver(f.usedMs - f.limitMs)) "dépassé" else "atteint"} sa limite"
            is DayFailure.TotalOverLimit -> "une limite a été atteinte"
            is DayFailure.Emergencies -> if (f.count > 1) "${f.count}${NB}jokers ont été utilisés" else "un joker a été utilisé"
            is DayFailure.BlockChallenges -> if (f.count > 1) "${f.count}${NB}défis de blocage ont été lancés" else "un défi de blocage a été lancé"
            DayFailure.AppBlockedNow -> "une appli est bloquée"
            DayFailure.NotMonitored -> "PushBlock était désactivé"
        }
    }
}

object WeekObjectives {
    const val DAYS = 7

    /** Jours validés (avec données) à partir desquels une semaine sans défaillance est atteinte. */
    const val MIN_DATA_DAYS = 5

    /**
     * Construit l'objectif. [currentWeekStart] : lundi de la semaine en cours ; si [today] est ce lundi, la semaine affichée est la précédente
     * (résultat final), sinon la semaine en cours.
     *
     * Règles pour chaque jour :
     * - après [today] : à venir ;
     * - [today] : jamais validé ; raté dès qu'il a une cause d'échec ([HomeLogic.failures] avec les limites actuelles, ou [blockedNow]) ;
     * - jour clos : verdict du jour ([DayVerdict], §16.3) : validé ; raté avec ses causes (limites figées de ce jour, ou « PushBlock
     *   désactivé ») ; sauté ou hors série → sans données (ni validé ni raté : il ne fait pas échouer la semaine, ne compte pas et ne
     *   rapporte pas de bonus).
     */
    fun build(stats: StatsData, currentWeekStart: Long, today: Long, thresholdsMs: Map<String, Long>, blockedNow: Boolean): WeekObjective {
        val finished = today == currentWeekStart
        val start = if (finished) currentWeekStart - 7 else currentWeekStart
        val first = stats.days.keys.minOrNull() ?: today
        val days = (0L until DAYS).map { i ->
            val day = start + i
            when {
                day > today -> ObjectiveDay(day, ObjectiveDayState.FUTURE)
                day == today -> if (day < first) ObjectiveDay(day, ObjectiveDayState.NO_DATA)
                else todayOf(stats.days[day] ?: DayStats(), day, thresholdsMs, blockedNow)
                else -> closedDay(DayVerdict.of(stats, day, today, thresholdsMs, blockedNow), day)
            }
        }
        return WeekObjective(start, today, days, finished)
    }

    private fun todayOf(d: DayStats, day: Long, thresholdsMs: Map<String, Long>, blockedNow: Boolean): ObjectiveDay {
        val failures = HomeLogic.failures(d, thresholdsMs).ifEmpty { if (blockedNow) listOf(DayFailure.AppBlockedNow) else emptyList() }
        if (failures.isNotEmpty()) return ObjectiveDay(day, ObjectiveDayState.FAILED, failures)
        // Même seuil que la Série J : une appli au-delà de 80 % de sa limite sans l'atteindre.
        // Limite du jour = limite + supplément du défi libre (§17.3), comme la Série.
        val warn = d.perApp.any { (pkg, ms) ->
            thresholdsMs[pkg]?.let { val l = it + (d.freeBonus[pkg] ?: 0L); l > 0 && ms > l * 8 / 10 } == true
        }
        return ObjectiveDay(day, ObjectiveDayState.TODAY, warn = warn)
    }

    private fun closedDay(v: DayVerdict, day: Long): ObjectiveDay = when (v.kind) {
        VerdictKind.VALIDE -> ObjectiveDay(day, ObjectiveDayState.VALID)
        VerdictKind.RATE -> ObjectiveDay(day, ObjectiveDayState.FAILED, v.failures)
        else -> ObjectiveDay(day, ObjectiveDayState.NO_DATA)
    }
}
