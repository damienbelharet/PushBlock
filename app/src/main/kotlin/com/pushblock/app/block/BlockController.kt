package com.pushblock.app.block

/**
 * Décision pure (sans Android) : faut-il lancer l'écran de blocage maintenant ?
 * Appelée par le service à chaque événement accepté et à chaque tick.
 */
object BlockController {
    /** Délai minimal entre deux lancements (laisse le temps à l'activité de s'afficher, ou au plan B de s'enclencher). */
    const val RELAUNCH_DEBOUNCE_MS = 3_000L

    /**
     * Seule l'appli au premier plan, si elle est bloquée, déclenche le blocage : les autres applis surveillées
     * (même bloquées) ne sont pas concernées tant qu'elles ne sont pas ouvertes.
     *
     * @param blockedPackages applis dont le cumul a atteint le seuil.
     * @param graceUntilMs fin de grâce / d'urgence de l'appli au premier plan.
     * @param challengeShown l'écran de blocage / du défi (activité ou surcouche) est déjà visible.
     * @param lastLaunchMs instant du dernier lancement (0 si jamais).
     */
    fun shouldLaunch(
        foregroundPackage: String?,
        blockedPackages: Set<String>,
        graceUntilMs: Long,
        nowMs: Long,
        challengeShown: Boolean,
        lastLaunchMs: Long = 0L,
    ): Boolean {
        if (foregroundPackage == null || foregroundPackage !in blockedPackages) return false
        if (nowMs < graceUntilMs) return false
        if (challengeShown) return false
        if (lastLaunchMs != 0L && nowMs - lastLaunchMs < RELAUNCH_DEBOUNCE_MS) return false
        return true
    }

    /** Le lancement de l'activité a réussi si la fenêtre active est celle de l'appli (vérifié 1,5 s après). */
    fun launchSucceeded(activeWindowPackage: String?, ownPackage: String): Boolean = activeWindowPackage == ownPackage
}
