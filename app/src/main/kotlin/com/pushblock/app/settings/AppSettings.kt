package com.pushblock.app.settings

import com.pushblock.app.home.HomeLogic
import com.pushblock.app.pushup.ViewMode
import com.pushblock.app.util.Constants

/** Réglages de l'utilisateur (valeurs en unités d'affichage : minutes, pompes…). */
data class AppSettings(
    /** Applis surveillées -> seuil quotidien propre à chacune, en minutes. */
    val apps: Map<String, Int> = Constants.DEFAULT_MONITORED_PACKAGES.associateWith { DEFAULT_THRESHOLD_MIN },
    val pushUps: Int = DEFAULT_PUSHUPS,
    /** Objectif quotidien de pompes (toutes pompes du jour confondues). */
    val dailyGoal: Int = DEFAULT_DAILY_GOAL,
    /** Objectif hebdomadaire de pompes ; 0 = auto (objectif quotidien × 7). Affichage seulement : jamais d'effet sur le blocage. */
    val weeklyGoal: Int = WEEKLY_GOAL_AUTO,
    val emergencyPerDay: Int = DEFAULT_EMERGENCY_PER_DAY,
    val emergencyMin: Int = DEFAULT_EMERGENCY_MIN,
    val defaultMode: ViewMode = ViewMode.FRONT,
    /** +5 pompes par défi réussi aujourd'hui (toutes applis confondues), max 30 (voir ChallengeProgression). */
    val progressive: Boolean = false,
    /** Bip à chaque pompe comptée pendant le défi. */
    val beep: Boolean = false,
    /** Limite d'écran indicative (minutes, tous usages) : sert UNIQUEMENT à colorer l'onglet Progrès, ne bloque jamais. */
    val screenLimitMin: Int = DEFAULT_SCREEN_LIMIT_MIN,
) {
    val packages: Set<String> get() = apps.keys

    /** Objectif hebdomadaire réellement appliqué (auto = quotidien × 7). */
    val effectiveWeeklyGoal: Int get() = if (weeklyGoal <= WEEKLY_GOAL_AUTO) dailyGoal * 7 else weeklyGoal

    /** Même réglages avec les valeurs ramenées dans leurs bornes. */
    fun clamped() = copy(
        apps = apps.mapValues { it.value.coerceIn(THRESHOLD_RANGE) },
        pushUps = pushUps.coerceIn(PUSHUPS_RANGE),
        dailyGoal = dailyGoal.coerceIn(DAILY_GOAL_RANGE),
        weeklyGoal = if (weeklyGoal <= WEEKLY_GOAL_AUTO) WEEKLY_GOAL_AUTO else weeklyGoal.coerceIn(WEEKLY_GOAL_RANGE),
        emergencyPerDay = emergencyPerDay.coerceIn(EMERGENCY_PER_DAY_RANGE),
        emergencyMin = emergencyMin.coerceIn(EMERGENCY_MIN_RANGE),
        screenLimitMin = screenLimitMin.coerceIn(SCREEN_LIMIT_RANGE),
    )

    fun timerSettings() = TimerSettings(apps.mapValues { it.value * 60_000L }, emergencyPerDay)

    companion object {
        const val DEFAULT_THRESHOLD_MIN = 15
        const val DEFAULT_PUSHUPS = 10
        const val DEFAULT_DAILY_GOAL = 50
        const val DEFAULT_EMERGENCY_PER_DAY = 2
        const val DEFAULT_EMERGENCY_MIN = 5
        const val DEFAULT_SCREEN_LIMIT_MIN = 180
        /** Limite d'écran indicative : 30 min à 8 h, par pas de 30 min. */
        val SCREEN_LIMIT_RANGE = 30..480
        const val SCREEN_LIMIT_STEP = 30
        val THRESHOLD_RANGE = 5..120
        /** Pas des boutons − / + du seuil d'une appli (5 à 120 min par 5). */
        const val THRESHOLD_STEP = 5

        /**
         * Seuil après un appui sur « + » ([direction] = 1) ou « − » (-1) : le multiple de 5 suivant (ou précédent) dans le
         * sens demandé, même si la valeur actuelle n'en est pas un (ancien réglage à 7 min -> 10 en +, 5 en −), borné à 5..120.
         */
        fun stepThreshold(current: Int, direction: Int): Int {
            val next = if (direction > 0) (current / THRESHOLD_STEP + 1) * THRESHOLD_STEP
            else ((current + THRESHOLD_STEP - 1) / THRESHOLD_STEP - 1) * THRESHOLD_STEP
            return next.coerceIn(THRESHOLD_RANGE)
        }
        val PUSHUPS_RANGE = 5..50
        val DAILY_GOAL_RANGE = 10..300
        const val DAILY_GOAL_STEP = 10
        const val WEEKLY_GOAL_AUTO = 0
        val WEEKLY_GOAL_RANGE = 10..2100
        const val WEEKLY_GOAL_STEP = 10
        val EMERGENCY_PER_DAY_RANGE = 0..5
        val EMERGENCY_MIN_RANGE = 1..15
    }
}

/** La part des réglages que lit le minuteur : seuil de chaque appli (ms) et urgences par jour. */
data class TimerSettings(val thresholds: Map<String, Long>, val emergencyPerDay: Int) {
    val packages: Set<String> get() = thresholds.keys
}

/** Réglage en attente pour demain, prêt à afficher ("15 → 30 min demain"). */
data class PendingChange(val label: String, val from: String, val to: String) {
    fun text() = "$from → $to demain"
}

/** Un changement du brouillon, pour le récapitulatif : [immediate] = appliqué tout de suite, sinon au prochain vrai minuit. */
data class SettingChange(val label: String, val from: String, val to: String, val immediate: Boolean) {
    fun text() = "$label : $from → $to"
}

/**
 * Réglages actifs ([active], appliqués maintenant) et réglages demandés ([requested]). Ils diffèrent seulement
 * pour les assouplissements en attente du prochain vrai minuit. Logique pure, sans Android.
 *
 * Règle, appliquée appli par appli pour les seuils : un changement qui DURCIT s'applique tout de suite ; un changement
 * qui ASSOUPLIT est mémorisé dans [requested] et n'atteint [active] qu'à [applyMidnight].
 */
data class SettingsState(
    val active: AppSettings = AppSettings(),
    val requested: AppSettings = active,
) {
    /** Applique la demande [desired] : durcissements immédiats, assouplissements en attente. */
    fun request(desired: AppSettings): SettingsState {
        val d = desired.clamped()
        val a = active
        val newActive = a.copy(
            // Appli ajoutée : surveillée tout de suite ; seuil baissé : tout de suite ; seuil monté ou appli retirée : minuit.
            apps = (a.apps.keys + d.apps.keys).associateWith { pkg ->
                val old = a.apps[pkg]
                val new = d.apps[pkg]
                if (old != null && new != null) minOf(old, new) else new ?: old!!
            },
            pushUps = maxOf(a.pushUps, d.pushUps),
            // Objectif plus haut = plus dur : immédiat ; plus bas : demain.
            dailyGoal = maxOf(a.dailyGoal, d.dailyGoal),
            emergencyPerDay = minOf(a.emergencyPerDay, d.emergencyPerDay),
            emergencyMin = minOf(a.emergencyMin, d.emergencyMin),
            progressive = a.progressive || d.progressive,
            // Sans effet de durcissement : immédiats.
            defaultMode = d.defaultMode,
            beep = d.beep,
            // Ne bloque jamais (couleur seulement) : appliquée tout de suite dans les deux sens.
            screenLimitMin = d.screenLimitMin,
            weeklyGoal = d.weeklyGoal,
        )
        return SettingsState(newActive, d)
    }

    /** Retire silencieusement les packages [forbidden] des réglages actifs ET demandés. */
    fun withoutPackages(forbidden: Set<String>) = SettingsState(
        active.copy(apps = active.apps - forbidden),
        requested.copy(apps = requested.apps - forbidden),
    )

    /** Vrai minuit : les assouplissements en attente deviennent actifs. */
    fun applyMidnight() = SettingsState(requested, requested)

    /** Assouplissements en attente, pour l'affichage. */
    fun pending(): List<PendingChange> = buildList {
        for ((pkg, req) in requested.apps) {
            val act = active.apps[pkg]
            if (act != null && act != req) add(PendingChange("Seuil ${AppLabels.of(pkg)}", HomeLogic.durationLabel(act * 60_000L), HomeLogic.durationLabel(req * 60_000L)))
        }
        if (requested.pushUps != active.pushUps) add(PendingChange("Pompes par défi", "${active.pushUps}", "${requested.pushUps}"))
        if (requested.dailyGoal != active.dailyGoal) add(PendingChange("Objectif quotidien", "${active.dailyGoal}", "${requested.dailyGoal}"))
        if (requested.emergencyPerDay != active.emergencyPerDay) add(PendingChange("Jokers par jour", "${active.emergencyPerDay}", "${requested.emergencyPerDay}"))
        if (requested.emergencyMin != active.emergencyMin) add(PendingChange("Durée d'un joker", "${active.emergencyMin}", HomeLogic.durationLabel(requested.emergencyMin * 60_000L)))
        if (requested.progressive != active.progressive) add(PendingChange("Difficulté progressive", "activée", "désactivée"))
        val removed = packagesPendingRemoval()
        if (removed.isNotEmpty()) add(PendingChange("Applis surveillées", "${active.apps.size}", "${requested.apps.size} (${removed.size} retirée(s))"))
    }

    fun pendingFor(label: String) = pending().firstOrNull { it.label == label }

    /** Seuil d'une appli en attente (minutes demandées), null s'il n'y en a pas. */
    fun pendingThresholdFor(pkg: String): Int? {
        val act = active.apps[pkg] ?: return null
        return requested.apps[pkg]?.takeIf { it != act }
    }

    /** Packages retirés par l'utilisateur mais encore surveillés jusqu'à minuit. */
    fun packagesPendingRemoval(): Set<String> = active.apps.keys - requested.apps.keys

    // --- Brouillon ---

    /** Le brouillon [draft] diffère-t-il de ce qui est demandé actuellement ? */
    fun isDirty(draft: AppSettings) = draft.clamped() != requested

    /**
     * Changements du brouillon par rapport aux réglages demandés. Un changement est « immédiat » si le brouillon
     * est aussi strict ou plus strict que le réglage ACTIF (y compris annuler une attente), sinon il attend minuit.
     */
    fun changes(draft: AppSettings): List<SettingChange> {
        val d = draft.clamped()
        val r = requested
        val a = active
        return buildList {
            for (pkg in d.apps.keys - r.apps.keys) {
                add(SettingChange("Appli ajoutée", AppLabels.of(pkg), HomeLogic.durationLabel(d.apps.getValue(pkg) * 60_000L), immediate = true))
            }
            for (pkg in r.apps.keys - d.apps.keys) {
                // Retirer une appli ne prend effet qu'à minuit (elle reste surveillée d'ici là).
                add(SettingChange("Appli retirée", AppLabels.of(pkg), "plus surveillée", immediate = pkg !in a.apps))
            }
            for (pkg in d.apps.keys.intersect(r.apps.keys)) {
                val from = r.apps.getValue(pkg)
                val to = d.apps.getValue(pkg)
                if (from != to) add(SettingChange("Seuil ${AppLabels.of(pkg)}", HomeLogic.durationLabel(from * 60_000L), HomeLogic.durationLabel(to * 60_000L), immediate = to <= (a.apps[pkg] ?: Int.MAX_VALUE)))
            }
            if (d.pushUps != r.pushUps) add(SettingChange("Pompes par défi", "${r.pushUps}", "${d.pushUps}", d.pushUps >= a.pushUps))
            if (d.dailyGoal != r.dailyGoal) add(SettingChange("Objectif quotidien", "${r.dailyGoal}", "${d.dailyGoal}", d.dailyGoal >= a.dailyGoal))
            if (d.emergencyPerDay != r.emergencyPerDay) add(SettingChange("Jokers par jour", "${r.emergencyPerDay}", "${d.emergencyPerDay}", d.emergencyPerDay <= a.emergencyPerDay))
            if (d.emergencyMin != r.emergencyMin) add(SettingChange("Durée d'un joker", HomeLogic.durationLabel(r.emergencyMin * 60_000L), HomeLogic.durationLabel(d.emergencyMin * 60_000L),d.emergencyMin <= a.emergencyMin))
            if (d.progressive != r.progressive) add(SettingChange("Difficulté progressive", onOff(r.progressive), onOff(d.progressive), d.progressive || !a.progressive))
            if (d.defaultMode != r.defaultMode) add(SettingChange("Mode caméra par défaut", r.defaultMode.name, d.defaultMode.name, true))
            if (d.beep != r.beep) add(SettingChange("Bip à chaque pompe", onOff(r.beep), onOff(d.beep), true))
            if (d.weeklyGoal != r.weeklyGoal) add(SettingChange("Objectif hebdomadaire", weeklyLabel(r.weeklyGoal), weeklyLabel(d.weeklyGoal), true))
            if (d.screenLimitMin != r.screenLimitMin) add(SettingChange("Limite d'écran indicative", HomeLogic.durationLabel(r.screenLimitMin * 60_000L), HomeLogic.durationLabel(d.screenLimitMin * 60_000L), true))
        }
    }

    /**
     * Annule dans le brouillon les assouplissements déjà en attente : chaque réglage en attente retrouve sa valeur active
     * (c'est un durcissement, donc immédiat une fois validé). Les autres modifications du brouillon sont conservées.
     */
    fun cancelPendingIn(draft: AppSettings): AppSettings {
        val r = requested
        val a = active
        var apps = draft.apps
        for (pkg in a.apps.keys) {
            val act = a.apps.getValue(pkg)
            if (pkg !in r.apps) {
                if (pkg !in apps) apps = apps + (pkg to act) // retrait en attente annulé
            } else if (r.apps.getValue(pkg) != act && pkg in apps && apps.getValue(pkg) == r.apps.getValue(pkg)) {
                apps = apps + (pkg to act)
            }
        }
        return draft.copy(
            apps = apps,
            pushUps = if (draft.pushUps == r.pushUps) a.pushUps else draft.pushUps,
            dailyGoal = if (draft.dailyGoal == r.dailyGoal) a.dailyGoal else draft.dailyGoal,
            emergencyPerDay = if (draft.emergencyPerDay == r.emergencyPerDay) a.emergencyPerDay else draft.emergencyPerDay,
            emergencyMin = if (draft.emergencyMin == r.emergencyMin) a.emergencyMin else draft.emergencyMin,
            progressive = if (draft.progressive == r.progressive) a.progressive else draft.progressive,
        )
    }

    private fun weeklyLabel(v: Int) = if (v <= AppSettings.WEEKLY_GOAL_AUTO) "auto" else "$v"

    private fun onOff(b: Boolean) = if (b) "activée" else "désactivée"
}

/**
 * Brouillon des réglages : une copie locale que l'utilisateur modifie librement. Rien n'est appliqué tant que
 * l'appelant n'a pas confirmé (SettingsRepository.request). Pur, donc testable.
 */
class SettingsDraft(private val baseline: () -> AppSettings) {
    /** Le brouillon modifié, null tant que rien n'a été touché. */
    var edited: AppSettings? = null
        private set

    /** Valeurs affichées : le brouillon, ou les réglages demandés s'il n'y a pas de modification. */
    val current: AppSettings get() = edited ?: baseline()

    fun edit(f: (AppSettings) -> AppSettings) {
        edited = f(current)
    }

    /** « Annuler les modifications » / abandon : retour à l'état actuel. */
    fun reset() {
        edited = null
    }

    fun isDirty(state: SettingsState) = edited?.let { state.isDirty(it) } ?: false
}
