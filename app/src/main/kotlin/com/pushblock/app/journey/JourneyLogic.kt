package com.pushblock.app.journey

import com.pushblock.app.home.JourneyLevels
import com.pushblock.app.stats.StatsData

/** Badges de départ (peu, pas de gadget). [id] est la clé de stockage : ne pas la changer. */
enum class Badge(val id: String, val title: String, val description: String, val kind: BadgeKind) {
    STREAK_3("serie3", "Série de 3 jours", "3 jours d'affilée sous tes limites.", BadgeKind.STREAK),
    STREAK_7("serie7", "Série de 7 jours", "7 jours d'affilée sous tes limites.", BadgeKind.STREAK),
    STREAK_30("serie30", "Série de 30 jours", "30 jours d'affilée sous tes limites.", BadgeKind.STREAK),
    PUSHUPS_100("pompes100", "100 pompes", "100 pompes au total.", BadgeKind.PUSHUPS),
    PUSHUPS_500("pompes500", "500 pompes", "500 pompes au total.", BadgeKind.PUSHUPS),
    PUSHUPS_1000("pompes1000", "1 000 pompes", "1 000 pompes au total.", BadgeKind.PUSHUPS),
    FIRST_FREE("premierlibre", "Premier défi libre", "Réussis ton premier défi libre.", BadgeKind.FREE),
    WEEK_NO_JOKER("semainesansjoker", "Semaine sans joker", "7 jours d'affilée sans utiliser de joker.", BadgeKind.NO_JOKER);

    companion object {
        fun fromId(id: String): Badge? = entries.firstOrNull { it.id == id }
    }
}

/** Famille d'un badge : choisit l'icône et la couleur (écran Parcours). */
enum class BadgeKind { STREAK, PUSHUPS, FREE, NO_JOKER }

/** Ce qui est affiché en feuille de célébration : un niveau ou un badge qui vient d'être débloqué. */
sealed interface Celebration {
    data class Level(val level: Int) : Celebration
    data class BadgeUnlocked(val badge: Badge) : Celebration

    companion object {
        fun encode(c: Celebration): String = when (c) {
            is Level -> "L:${c.level}"
            is BadgeUnlocked -> "B:${c.badge.id}"
        }

        fun decode(s: String): Celebration? = when {
            s.startsWith("L:") -> s.substring(2).toIntOrNull()?.let { Level(it) }
            s.startsWith("B:") -> Badge.fromId(s.substring(2))?.let { BadgeUnlocked(it) }
            else -> null
        }
    }
}

/** Données dont dépend le déblocage des badges (calculées par UsageTracker à partir des statistiques et des limites). */
data class BadgeInputs(
    /** Série de jours d'affilée sous les limites (HomeLogic.streak). */
    val streak: Int = 0,
    /** Jours d'affilée sans joker jusqu'à aujourd'hui (JourneyLogic.daysWithoutJoker). */
    val daysWithoutJoker: Int = 0,
)

/**
 * État persistant du Parcours : total à vie par exercice (pas seulement les 90 jours de stats), défis libres réussis,
 * date de réussite des niveaux et de déblocage des badges (jour local en epoch day, [Journey.UNKNOWN_DAY] si inconnu :
 * acquis avant la création du Parcours), célébrations en attente d'affichage.
 */
data class JourneyState(
    /** false tant que le stockage n'est pas chargé (l'Accueil retombe alors sur le total des stats). */
    val ready: Boolean = false,
    val lifetime: Map<Exercise, Int> = emptyMap(),
    val freeChallenges: Int = 0,
    val levelDates: Map<Int, Long> = emptyMap(),
    val badgeDates: Map<Badge, Long> = emptyMap(),
    val pending: List<Celebration> = emptyList(),
    /** Le premier calcul des badges, fait sur l'historique existant, ne célèbre rien (voir [Journey.evaluate]). */
    val badgesSeeded: Boolean = false,
) {
    fun total(e: Exercise): Int = lifetime[e] ?: 0

    /** Total de pompes à vie (défis + défis libres). */
    val pushUps: Int get() = total(Exercise.POMPE)

    fun isUnlocked(b: Badge): Boolean = b in badgeDates
}

/** Niveaux et badges : transitions pures de [JourneyState] (aucun Android), pour tout tester. */
object Journey {
    /** Date inconnue : niveau ou badge acquis avant l'existence du Parcours. */
    const val UNKNOWN_DAY = -1L

    /** Jours d'affilée sans joker jusqu'à [today], sans remonter avant la première statistique. */
    fun daysWithoutJoker(stats: StatsData, today: Long): Int {
        val first = stats.days.keys.minOrNull() ?: today
        var n = 0
        var day = today
        while (day >= first && (stats.days[day]?.emergencies ?: 0) == 0) {
            n++
            day--
        }
        return n
    }

    /**
     * Première initialisation (rien de persisté) : le total à vie démarre à la somme des statistiques existantes (les
     * données d'avant sont des pompes). Les niveaux déjà atteints sont acquis sans date et sans célébration.
     */
    fun initial(stats: StatsData): JourneyState {
        val total = stats.days.values.sumOf { it.pushUps }
        val reached = JourneyLevels.progress(total).level - 1
        return JourneyState(
            ready = true,
            lifetime = mapOf(Exercise.POMPE to total),
            freeChallenges = stats.days.values.sumOf { it.freeChallenges },
            levelDates = (1..reached).associateWith { UNKNOWN_DAY },
        )
    }

    /** État vide et prêt (outils développeur : tout se célèbre à nouveau). */
    fun empty(): JourneyState = JourneyState(ready = true, badgesSeeded = true)

    /** Ajoute [reps] répétitions de [exercise] au total à vie ; chaque niveau franchi reçoit sa date et une célébration. */
    fun addReps(s: JourneyState, exercise: Exercise, reps: Int, today: Long): JourneyState {
        if (reps <= 0) return s
        val before = s.total(exercise)
        val after = before + reps
        var next = s.copy(lifetime = s.lifetime + (exercise to after))
        if (exercise == Exercise.POMPE) {
            val from = JourneyLevels.progress(before).level
            val to = JourneyLevels.progress(after).level
            for (level in from until to) {
                next = next.copy(levelDates = next.levelDates + (level to today), pending = next.pending + Celebration.Level(level))
            }
        }
        return next
    }

    fun addFreeChallenge(s: JourneyState): JourneyState = s.copy(freeChallenges = s.freeChallenges + 1)

    fun earned(b: Badge, s: JourneyState, i: BadgeInputs): Boolean = when (b) {
        Badge.STREAK_3 -> i.streak >= 3
        Badge.STREAK_7 -> i.streak >= 7
        Badge.STREAK_30 -> i.streak >= 30
        Badge.PUSHUPS_100 -> s.pushUps >= 100
        Badge.PUSHUPS_500 -> s.pushUps >= 500
        Badge.PUSHUPS_1000 -> s.pushUps >= 1_000
        Badge.FIRST_FREE -> s.freeChallenges >= 1
        Badge.WEEK_NO_JOKER -> i.daysWithoutJoker >= 7
    }

    /**
     * Débloque les badges mérités, chacun UNE seule fois (la date reste celle du premier déblocage, même si la condition
     * cesse ensuite d'être vraie). Le tout premier calcul ([JourneyState.badgesSeeded] faux) rattrape l'historique
     * existant en silence : date inconnue, aucune célébration.
     */
    fun evaluate(s: JourneyState, i: BadgeInputs, today: Long): JourneyState {
        val fresh = Badge.entries.filter { !s.isUnlocked(it) && earned(it, s, i) }
        if (!s.badgesSeeded) {
            return s.copy(badgesSeeded = true, badgeDates = s.badgeDates + fresh.associateWith { UNKNOWN_DAY })
        }
        if (fresh.isEmpty()) return s
        return s.copy(
            badgeDates = s.badgeDates + fresh.associateWith { today },
            pending = s.pending + fresh.map { Celebration.BadgeUnlocked(it) },
        )
    }

    /** La célébration affichée est fermée. */
    fun dismiss(s: JourneyState): JourneyState = s.copy(pending = s.pending.drop(1))

    /** Outils développeur : fixe le total de pompes sans rien célébrer (les niveaux au-dessus sont oubliés). */
    fun setPushUps(s: JourneyState, total: Int, today: Long): JourneyState {
        val t = total.coerceAtLeast(0)
        val reached = JourneyLevels.progress(t).level - 1
        return s.copy(
            lifetime = s.lifetime + (Exercise.POMPE to t),
            levelDates = (1..reached).associateWith { s.levelDates[it] ?: UNKNOWN_DAY },
        )
    }

    // --- Stockage : texte simple, tolérant (entrées illisibles ignorées). ---

    fun encodeInts(m: Map<Int, Long>): String = m.entries.joinToString(",") { "${it.key}=${it.value}" }

    fun decodeInts(text: String): Map<Int, Long> = text.split(',').mapNotNull { e ->
        val p = e.split('=')
        val k = p.getOrNull(0)?.toIntOrNull()
        val v = p.getOrNull(1)?.toLongOrNull()
        if (p.size != 2 || k == null || v == null) null else k to v
    }.toMap()

    fun encodeBadges(m: Map<Badge, Long>): String = m.entries.joinToString(",") { "${it.key.id}=${it.value}" }

    fun decodeBadges(text: String): Map<Badge, Long> = text.split(',').mapNotNull { e ->
        val p = e.split('=')
        val b = p.getOrNull(0)?.let { Badge.fromId(it) }
        val v = p.getOrNull(1)?.toLongOrNull()
        if (p.size != 2 || b == null || v == null) null else b to v
    }.toMap()

    fun encodeLifetime(m: Map<Exercise, Int>): String = m.entries.joinToString(",") { "${it.key.name}=${it.value}" }

    fun decodeLifetime(text: String): Map<Exercise, Int> = text.split(',').mapNotNull { e ->
        val p = e.split('=')
        val k = p.getOrNull(0)?.let { n -> Exercise.entries.firstOrNull { it.name == n } }
        val v = p.getOrNull(1)?.toIntOrNull()
        if (p.size != 2 || k == null || v == null) null else k to v
    }.toMap()

    fun encodePending(l: List<Celebration>): String = l.joinToString(",") { Celebration.encode(it) }

    fun decodePending(text: String): List<Celebration> = text.split(',').mapNotNull { Celebration.decode(it) }
}
