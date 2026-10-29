package com.pushblock.app.settings

import com.pushblock.app.pushup.ViewMode
import com.pushblock.app.util.Constants

/** Réglages de l'utilisateur (valeurs en unités d'affichage : minutes, pompes…). */
data class AppSettings(
    val thresholdMin: Int = DEFAULT_THRESHOLD_MIN,
    val pushUps: Int = DEFAULT_PUSHUPS,
    val packages: Set<String> = Constants.DEFAULT_MONITORED_PACKAGES,
    val emergencyPerDay: Int = DEFAULT_EMERGENCY_PER_DAY,
    val emergencyMin: Int = DEFAULT_EMERGENCY_MIN,
    val defaultMode: ViewMode = ViewMode.FRONT,
    /** +5 pompes par défi réussi aujourd'hui, max 30 (voir ChallengeProgression). */
    val progressive: Boolean = false,
    /** Bip à chaque pompe comptée pendant le défi. */
    val beep: Boolean = false,
) {
    /** Même réglages avec les valeurs ramenées dans leurs bornes. */
    fun clamped() = copy(
        thresholdMin = thresholdMin.coerceIn(THRESHOLD_RANGE),
        pushUps = pushUps.coerceIn(PUSHUPS_RANGE),
        emergencyPerDay = emergencyPerDay.coerceIn(EMERGENCY_PER_DAY_RANGE),
        emergencyMin = emergencyMin.coerceIn(EMERGENCY_MIN_RANGE),
    )

    fun timerSettings() = TimerSettings(thresholdMin * 60_000L, packages, emergencyPerDay)

    companion object {
        const val DEFAULT_THRESHOLD_MIN = 15
        const val DEFAULT_PUSHUPS = 10
        const val DEFAULT_EMERGENCY_PER_DAY = 2
        const val DEFAULT_EMERGENCY_MIN = 5
        val THRESHOLD_RANGE = 5..120
        val PUSHUPS_RANGE = 5..50
        val EMERGENCY_PER_DAY_RANGE = 0..5
        val EMERGENCY_MIN_RANGE = 1..15
    }
}

/** La part des réglages que lit le minuteur. */
data class TimerSettings(val thresholdMs: Long, val packages: Set<String>, val emergencyPerDay: Int)

/** Réglage en attente pour demain, prêt à afficher ("15 → 30 min demain"). */
data class PendingChange(val label: String, val from: String, val to: String) {
    fun text() = "$from → $to demain"
}

/**
 * Réglages actifs ([active], appliqués maintenant) et réglages demandés ([requested]). Ils diffèrent seulement
 * pour les assouplissements en attente du prochain vrai minuit. Logique pure, sans Android.
 *
 * Règle : un changement qui DURCIT s'applique tout de suite ; un changement qui ASSOUPLIT est mémorisé dans
 * [requested] et n'atteint [active] qu'à [applyMidnight].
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
            thresholdMin = minOf(a.thresholdMin, d.thresholdMin),
            pushUps = maxOf(a.pushUps, d.pushUps),
            // Une appli ajoutée est surveillée tout de suite ; une appli retirée reste surveillée jusqu'à minuit.
            packages = a.packages + d.packages,
            emergencyPerDay = minOf(a.emergencyPerDay, d.emergencyPerDay),
            emergencyMin = minOf(a.emergencyMin, d.emergencyMin),
            progressive = a.progressive || d.progressive,
            // Sans effet de durcissement : immédiats.
            defaultMode = d.defaultMode,
            beep = d.beep,
        )
        return SettingsState(newActive, d)
    }

    /** Retire silencieusement les packages [forbidden] des réglages actifs ET demandés. */
    fun withoutPackages(forbidden: Set<String>) = SettingsState(
        active.copy(packages = active.packages - forbidden),
        requested.copy(packages = requested.packages - forbidden),
    )

    /** Vrai minuit : les assouplissements en attente deviennent actifs. */
    fun applyMidnight() = SettingsState(requested, requested)

    /** Assouplissements en attente, pour l'affichage. */
    fun pending(): List<PendingChange> = buildList {
        if (requested.thresholdMin != active.thresholdMin) add(PendingChange("Seuil quotidien", "${active.thresholdMin}", "${requested.thresholdMin} min"))
        if (requested.pushUps != active.pushUps) add(PendingChange("Pompes par défi", "${active.pushUps}", "${requested.pushUps}"))
        if (requested.emergencyPerDay != active.emergencyPerDay) add(PendingChange("Urgences par jour", "${active.emergencyPerDay}", "${requested.emergencyPerDay}"))
        if (requested.emergencyMin != active.emergencyMin) add(PendingChange("Durée d'une urgence", "${active.emergencyMin}", "${requested.emergencyMin} min"))
        if (requested.progressive != active.progressive) add(PendingChange("Difficulté progressive", "activée", "désactivée"))
        val removed = active.packages - requested.packages
        if (removed.isNotEmpty()) add(PendingChange("Applis surveillées", "${active.packages.size}", "${requested.packages.size} (${removed.size} retirée(s))"))
    }

    fun pendingFor(label: String) = pending().firstOrNull { it.label == label }

    /** Packages retirés par l'utilisateur mais encore surveillés jusqu'à minuit. */
    fun packagesPendingRemoval(): Set<String> = active.packages - requested.packages
}
