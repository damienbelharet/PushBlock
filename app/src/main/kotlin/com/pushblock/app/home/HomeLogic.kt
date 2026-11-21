package com.pushblock.app.home

import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.StatsData

/** Couleur d'usage d'une barre de temps, par rapport à la limite. */
enum class UsageLevel { GREEN, YELLOW, ORANGE, RED }

/** Une appli surveillée telle que l'Accueil l'affiche. */
data class AppRow(
    val pkg: String,
    val label: String,
    val usedMs: Long,
    val thresholdMs: Long,
    val blocked: Boolean,
    /** Temps de joker restant (ms) ; 0 hors joker. */
    val jokerLeftMs: Long = 0L,
    /** Durée totale du joker en cours (ms), pour la barre qui se vide. */
    val jokerTotalMs: Long = 0L,
    /** Supplément du jour gagné au défi libre (ms, déjà compris dans [thresholdMs], qui est la limite du jour) : pastille « +20 min » (§17.6). */
    val bonusMs: Long = 0L,
) {
    /** Un joker est en cours sur cette appli (elle reste « bloquée » pour le minuteur, mais utilisable). */
    val jokerActive: Boolean get() = blocked && jokerLeftMs > 0L
    /** Part du joker restante, bornée à 0..1. */
    val jokerFraction: Float get() = if (jokerTotalMs <= 0L) 0f else (jokerLeftMs.toFloat() / jokerTotalMs).coerceIn(0f, 1f)

    val remainingMs: Long get() = (thresholdMs - usedMs).coerceAtLeast(0L)
    /** Part de la limite consommée, bornée à 0..1 (pour la longueur de la barre). */
    val fraction: Float get() = if (thresholdMs <= 0L) 1f else (usedMs.toFloat() / thresholdMs).coerceIn(0f, 1f)
    val level: UsageLevel get() = if (blocked) UsageLevel.RED else HomeLogic.usageLevel(usedMs, thresholdMs)
}

data class HomeSummary(val title: String, val subtitle: String)

/** Ce que lance le bouton de défi de l'Accueil. */
sealed interface ChallengeAction {
    /** Aucune appli bloquée : « Défi libre » (feuille de choix, crédit de temps). */
    data object Free : ChallengeAction

    /** Une appli est bloquée : « Défi » = défi normal de cette appli, sans crédit de temps. */
    data class Blocked(val pkg: String) : ChallengeAction
}

/** Cause d'échec d'un jour (règle de la série, voir [HomeLogic.failures]). */
sealed interface DayFailure {
    /** Appli surveillée à sa limite ([usedMs] ≥ [limitMs]) : bloquée. */
    data class AppOverLimit(val pkg: String, val usedMs: Long, val limitMs: Long) : DayFailure
    /** Ancienne ligne sans détail par appli : total ≥ plus petite limite. */
    data class TotalOverLimit(val usedMs: Long, val limitMs: Long) : DayFailure
    data class Emergencies(val count: Int) : DayFailure
    data class BlockChallenges(val count: Int) : DayFailure
    /** Aujourd'hui seulement : une appli est bloquée en ce moment sans que les statistiques le montrent encore. */
    data object AppBlockedNow : DayFailure
    /** PushBlock n'a pas surveillé ce jour : service coupé plus de 15 min, ou jour sans ligne téléphone allumé (Q4, Q34, Q41). */
    data object NotMonitored : DayFailure
}

/** Logique pure de l'Accueil : couleur d'usage, série de jours, phrase-résumé. */
object HomeLogic {
    /** Vert < 70 % · jaune 70-90 % · orange 90-100 % · rouge dès 100 % (limite atteinte ou dépassée). */
    fun usageLevel(usedMs: Long, thresholdMs: Long): UsageLevel = when {
        thresholdMs <= 0L || usedMs >= thresholdMs -> UsageLevel.RED
        usedMs * 100 >= thresholdMs * 90 -> UsageLevel.ORANGE
        usedMs * 100 >= thresholdMs * 70 -> UsageLevel.YELLOW
        else -> UsageLevel.GREEN
    }

    /**
     * Nombre de jours d'affilée sous les limites, aujourd'hui compris, d'après le verdict de chaque jour ([DayVerdict], §16.3) : un jour
     * validé compte, un jour sauté est passé sans compter ni casser (Q1), un jour raté ou hors série arrête. Si une appli est bloquée en
     * ce moment, aujourd'hui échoue : série à 0.
     */
    fun streak(stats: StatsData, today: Long, thresholdsMs: Map<String, Long>, blockedNow: Boolean): Int {
        if (blockedNow) return 0
        val start = DayVerdict.startOf(stats, today)
        var n = 0
        var day = today
        while (day >= start) {
            val v = DayVerdict.of(stats, day, today, thresholdsMs, blockedNow)
            when {
                v.counts -> n++
                v.kind == VerdictKind.SAUTE -> Unit
                else -> return n
            }
            day--
        }
        return n
    }

    /** Plus longue série de jours sous les limites (même règle que [streak], aujourd'hui compris ; aujourd'hui échoue si une appli est bloquée). */
    fun bestStreak(stats: StatsData, today: Long, thresholdsMs: Map<String, Long>, blockedNow: Boolean): Int {
        if (stats.days.isEmpty()) return if (blockedNow) 0 else 1
        var best = 0
        var run = 0
        for (day in DayVerdict.startOf(stats, today)..today) {
            val v = DayVerdict.of(stats, day, today, thresholdsMs, blockedNow)
            when {
                v.counts -> run++
                v.kind == VerdictKind.SAUTE -> Unit
                else -> run = 0
            }
            best = maxOf(best, run)
        }
        return best
    }

    /** Record de série : le plus grand du record sauvegardé, du maximum calculable sur l'historique conservé et de la série en cours. */
    fun streakRecord(stored: Int, computedBest: Int, current: Int): Int = maxOf(stored, computedBest, current)

    /** Appli de la tuile « la plus proche de sa limite » : plus grande part consommée ; à égalité, celle qui n'est pas sous joker. */
    fun closestApp(apps: List<AppRow>): AppRow? =
        apps.withIndex().sortedWith(compareByDescending<IndexedValue<AppRow>> { it.value.fraction }
            .thenBy { it.value.jokerActive }.thenBy { it.index }).firstOrNull()?.value

    /** Texte de la tuile d'appli : nom, valeur (« 6 min », « Bloquée », « Joker m:ss ») et jauge (part claire, 0..1). */
    data class AppTile(val label: String, val value: String, val gauge: Float)

    fun appTile(app: AppRow): AppTile = when {
        app.jokerActive -> AppTile(app.label, "Joker ${clock(app.jokerLeftMs)}", app.jokerFraction)
        app.blocked -> AppTile(app.label, "Bloquée", 0f)
        else -> AppTile(app.label, durationLabel(minutesCeil(app.remainingMs) * 60_000L), 1f - app.fraction)
    }

    /**
     * « 1 h 12 min », « 1 h » ou « 45 min » (arrondi à la minute inférieure), avec des ESPACES INSÉCABLES (jamais de coupure de ligne au milieu d'une
     * durée). **Seule fonction de format des durées de l'appli** (Accueil, Réglages, Progrès : hub, détail, phrases, listes, descriptions) : les chiffres
     * qui défilent la rappellent à chaque image.
     */
    fun durationLabel(ms: Long): String {
        val m = ms.coerceAtLeast(0L) / 60_000L
        return when {
            m < 60 -> "$m${NBSP}min"
            m % 60 == 0L -> "${m / 60}${NBSP}h"
            else -> "${m / 60}${NBSP}h$NBSP${"%02d".format(m % 60)}${NBSP}min"
        }
    }

    /** Espace insécable des durées (la même que [com.pushblock.app.xp.FrNumber]). */
    const val NBSP = ' '

    fun jokersLabel(n: Int): String = if (n > 1) "$n restants" else "$n restant"

    /**
     * Règle d'un jour « validé » pour la série : aucun défi ni joker, aucune appli surveillée à sa limite ([thresholdsMs]), pas plus de
     * 15 min sans surveillance (Q41).
     */
    fun dayValid(d: DayStats, thresholdsMs: Map<String, Long>): Boolean = failures(d, thresholdsMs).isEmpty()

    /**
     * Causes pour lesquelles un jour n'est pas validé : source unique de la règle ([dayValid] = aucune cause). Ordre : PushBlock désactivé
     * (coupure de plus de 15 min, Q41), applis (plus gros dépassement d'abord), jokers, défis de blocage. Un jour d'une ancienne ligne
     * sans détail par appli compare le total à la plus petite limite.
     */
    fun failures(d: DayStats, thresholdsMs: Map<String, Long>): List<DayFailure> {
        val out = mutableListOf<DayFailure>()
        if (d.unmonitoredMs > DayVerdict.MAX_UNMONITORED_MS) out += DayFailure.NotMonitored
        if (d.perApp.isEmpty()) {
            val min = thresholdsMs.values.minOrNull()
            if (min != null && d.usageMs >= min) out += DayFailure.TotalOverLimit(d.usageMs, min)
        } else {
            val apps = mutableListOf<DayFailure.AppOverLimit>()
            // P12 (option A, §17.2) : limite du jour = limite retenue + supplément du défi libre de CE jour (ligne de stats).
            d.perApp.forEach { (pkg, ms) ->
                thresholdsMs[pkg]?.let { base ->
                    val limit = base + (d.freeBonus[pkg] ?: 0L)
                    if (ms >= limit) apps += DayFailure.AppOverLimit(pkg, ms, limit)
                }
            }
            out += apps.sortedByDescending { it.usedMs - it.limitMs }
        }
        if (d.emergencies > 0) out += DayFailure.Emergencies(d.emergencies)
        if (d.challenges > 0) out += DayFailure.BlockChallenges(d.challenges)
        return out
    }

    /** Description d'accessibilité du chip flamme : « Série : 0 jour. Voir le détail », « … 1 jour … », « … N jours … ». */
    /** TalkBack de la flamme de l'Accueil : « Série de 1 jour, ouvrir le détail ». */
    fun streakFlameDescription(streak: Int): String =
        if (streak <= 0) "Aucune série, ouvrir le détail" else "Série de $streak ${if (streak > 1) "jours" else "jour"}, ouvrir le détail"

    fun streakChipDescription(streak: Int): String = "Série : $streak ${if (streak > 1) "jours" else "jour"}. Voir le détail"

    /** « N jours d'affilée sous tes limites. » (ou invitation à lancer la série). */
    fun streakLine(streak: Int): String = when {
        streak <= 0 -> "Reste sous tes limites pour lancer ta série."
        streak == 1 -> "1 jour d'affilée sous tes limites."
        else -> "$streak jours d'affilée sous tes limites."
    }

    /**
     * Phrase-résumé : « X bloquée » si une appli est bloquée ; « Tout est sous contrôle » s'il reste de la marge
     * partout (toutes les applis en vert) ; sinon « Plus que N min sur X aujourd'hui » pour l'appli la plus proche
     * de sa limite.
     */
    fun summary(apps: List<AppRow>, streak: Int): HomeSummary {
        val line = streakLine(streak)
        val jokers = apps.filter { it.jokerActive }
        val blocked = apps.filter { it.blocked && !it.jokerActive }
        val title = when {
            apps.isEmpty() -> "Aucune appli surveillée"
            blocked.isEmpty() && jokers.isNotEmpty() -> "Joker actif sur ${jokers[0].label} · ${clock(jokers[0].jokerLeftMs)}"
            blocked.size == 1 -> "${blocked[0].label} bloquée"
            blocked.size > 1 -> "${blocked.size} applis bloquées"
            else -> {
                val closest = apps.maxBy { if (it.thresholdMs <= 0L) 1.0 else it.usedMs.toDouble() / it.thresholdMs }
                if (closest.level == UsageLevel.GREEN) "Tout est sous contrôle"
                else "Plus que ${durationLabel(minutesCeil(closest.remainingMs) * 60_000L)} sur ${closest.label} aujourd'hui"
            }
        }
        return HomeSummary(title, line)
    }

    /**
     * Bouton de défi : « Défi libre » sans blocage ; sinon « Défi » pour l'appli à débloquer ([target], la cible de l'écran
     * de blocage) ou, si toutes les applis bloquées sont sous joker, la première.
     */
    fun challengeAction(blocked: Set<String>, target: String?): ChallengeAction =
        if (blocked.isEmpty()) ChallengeAction.Free else ChallengeAction.Blocked(target?.takeIf { it in blocked } ?: blocked.first())

    /** Objectif quotidien atteint : les pompes du jour (tous défis) égalent ou dépassent l'objectif. */
    fun goalReached(pushUpsToday: Int, goal: Int): Boolean = pushUpsToday > 0 && pushUpsToday >= goal

    /** Décompte « m:ss », à la seconde (arrondi au-dessus : jamais 0:00 tant qu'il reste du temps). */
    fun clock(ms: Long): String {
        val s = (ms.coerceAtLeast(0L) + 999L) / 1000L
        return "%d:%02d".format(s / 60, s % 60)
    }

    /** Minutes entières arrondies au-dessus (jamais 0 tant qu'il reste du temps). */
    fun minutesCeil(ms: Long): Long = (ms + 59_999L) / 60_000L

    /** Pastille du supplément de la carte « Temps restant » : « +20 min » (format unique [durationLabel]). */
    fun bonusLabel(bonusMs: Long): String = "+${durationLabel(bonusMs)}"

    /** Pastille du supplément de la tuile d'appli (plus petite) : « +20 » (minutes). */
    fun bonusShortLabel(bonusMs: Long): String = "+${bonusMs.coerceAtLeast(0L) / 60_000L}"

    /** Lecture TalkBack du supplément : « 20 minutes gagnées », « 1 minute gagnée », « 1 heure 5 minutes gagnées ». */
    fun bonusSpoken(bonusMs: Long): String {
        val m = bonusMs.coerceAtLeast(0L) / 60_000L
        val h = m / 60; val r = m % 60
        val hours = if (h == 0L) "" else "$h ${if (h > 1) "heures" else "heure"}"
        val minutes = if (r == 0L && h > 0L) "" else "$r ${if (r > 1) "minutes" else "minute"}"
        val plural = (if (r == 0L && h > 0L) h else r) > 1 || (h > 0L && r > 0L)
        return listOf(hours, minutes).filter { it.isNotEmpty() }.joinToString(" ") + if (plural) " gagnées" else " gagnée"
    }
}
