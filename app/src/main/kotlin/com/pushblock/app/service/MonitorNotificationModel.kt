package com.pushblock.app.service

import com.pushblock.app.settings.AppLabels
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
        /**
         * - appli surveillée au premier plan : son compte à rebours (« TikTok — temps restant avant blocage »), ou
         *   « X bloquée — défi requis » si elle est bloquée, ou le temps d'urgence restant ;
         * - sinon : urgence en cours, ou « X bloquée — défi requis », ou le restant de chaque appli
         *   (« Instagram 12:00 · TikTok 25:00 »).
         */
        fun from(s: UsageState, elapsedNow: Long, wallNow: Long): MonitorNotificationModel {
            // La grâce est en elapsedRealtime ; le chronomètre système veut une heure murale : conversion d'affichage seulement.
            fun wallEnd(graceEndElapsed: Long) = wallNow + (graceEndElapsed - elapsedNow)
            val fg = s.foregroundPackage?.takeIf { it in s.usage }
            if (fg != null && s.counting) {
                val label = AppLabels.of(fg)
                return when {
                    s.graceEndElapsed(fg) > elapsedNow ->
                        MonitorNotificationModel(Kind.COUNTDOWN_GRACE, "$label débloquée — temps avant fin du joker", wallEnd(s.graceEndElapsed(fg)))
                    s.isBlocked(fg) -> blockedText(label)
                    else -> MonitorNotificationModel(Kind.COUNTDOWN_BLOCK, "$label — temps restant avant blocage", wallNow + s.remainingMs(fg))
                }
            }
            val graced = s.usage.keys.filter { s.graceEndElapsed(it) > elapsedNow && s.isBlocked(it) }.maxByOrNull { s.graceEndElapsed(it) }
            if (graced != null) {
                return MonitorNotificationModel(
                    Kind.COUNTDOWN_GRACE, "${AppLabels.of(graced)} débloquée — temps avant fin du joker", wallEnd(s.graceEndElapsed(graced)),
                )
            }
            val blocked = s.blocked.firstOrNull { it in s.usage }
            if (blocked != null) return blockedText(AppLabels.of(blocked))
            if (s.usage.isEmpty()) return MonitorNotificationModel(Kind.FIXED, "Aucune appli surveillée", 0L)
            val list = s.usage.entries.joinToString(" · ") { (pkg, u) -> "${AppLabels.of(pkg)} ${mmss(u.remainingMs)}" }
            return MonitorNotificationModel(Kind.FIXED, list, 0L)
        }

        private fun blockedText(label: String) = MonitorNotificationModel(Kind.FIXED, "$label bloquée — défi requis", 0L)

        fun mmss(ms: Long): String {
            val s = ms / 1000
            return "%02d:%02d".format(s / 60, s % 60)
        }
    }
}
