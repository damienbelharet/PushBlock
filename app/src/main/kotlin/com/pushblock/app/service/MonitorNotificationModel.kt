package com.pushblock.app.service

import com.pushblock.app.usage.UsageState

/** Ce que la notification permanente doit afficher ; pur pour être testable. */
data class MonitorNotificationModel(
    val kind: Kind,
    val text: String,
    /** Heure murale de fin du compte à rebours (chronomètre système), 0 pour une notification fixe. */
    val endMs: Long,
) {
    enum class Kind { COUNTDOWN_BLOCK, COUNTDOWN_GRACE, FIXED }

    val usesChronometer: Boolean get() = kind != Kind.FIXED

    /** Clé de changement d'état : exclut [endMs] du comptage (il glisse de quelques ms à chaque seconde). */
    val stateKey: Pair<Kind, String> get() = kind to text

    companion object {
        fun from(s: UsageState, nowMs: Long): MonitorNotificationModel {
            val app = appLabel(s)
            val remaining = (s.thresholdMs - s.usedMs).coerceAtLeast(0L)
            return when {
                s.graceUntilMs > nowMs ->
                    MonitorNotificationModel(Kind.COUNTDOWN_GRACE, "$app débloqué — temps avant fin de l'urgence", s.graceUntilMs)
                s.blockRequired || remaining == 0L ->
                    MonitorNotificationModel(Kind.FIXED, "$app bloqué — défi requis", 0L)
                s.counting ->
                    MonitorNotificationModel(Kind.COUNTDOWN_BLOCK, "$app — temps restant avant blocage", nowMs + remaining)
                else ->
                    MonitorNotificationModel(Kind.FIXED, "${mmss(remaining)} restantes aujourd'hui", 0L)
            }
        }

        private fun appLabel(s: UsageState): String {
            val pkg = s.foregroundPackage?.takeIf { it in s.packages } ?: s.packages.firstOrNull() ?: return "Instagram"
            return if (pkg.contains("instagram")) "Instagram" else pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }

        fun mmss(ms: Long): String {
            val s = ms / 1000
            return "%02d:%02d".format(s / 60, s % 60)
        }
    }
}
