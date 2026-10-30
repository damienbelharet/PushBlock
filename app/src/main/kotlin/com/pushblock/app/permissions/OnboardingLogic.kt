package com.pushblock.app.permissions

/** Étapes de l'onboarding : une page d'explication, une page par permission vitale, une page de fin. */
enum class OnboardingStep { WELCOME, ACCESSIBILITY, CAMERA, NOTIFICATIONS, FINISH }

/** Règles pures de l'onboarding et du routage au démarrage. */
object OnboardingLogic {
    /** L'onboarding s'ouvre au démarrage s'il n'a jamais été terminé OU si une permission vitale manque. */
    fun needsOnboarding(done: Boolean, status: PermissionStatus): Boolean = !done || !status.canFinish

    /** Étapes affichées : l'introduction seulement tant que l'onboarding n'a jamais été terminé. */
    fun steps(done: Boolean): List<OnboardingStep> =
        if (done) OnboardingStep.entries.filter { it != OnboardingStep.WELCOME } else OnboardingStep.entries.toList()

    /** Permission vitale de la page [step] accordée ? Les pages sans permission comptent comme accordées. */
    fun isGranted(step: OnboardingStep, status: PermissionStatus): Boolean = when (step) {
        OnboardingStep.ACCESSIBILITY -> status.accessibility
        OnboardingStep.CAMERA -> status.camera
        OnboardingStep.NOTIFICATIONS -> status.notifications
        OnboardingStep.WELCOME, OnboardingStep.FINISH -> true
    }

    /** Page de départ : la première page en attente (permission manquante) quand l'onboarding a déjà été fait, sinon la première. */
    fun startIndex(done: Boolean, status: PermissionStatus): Int {
        if (!done) return 0
        val steps = steps(done)
        val i = steps.indexOfFirst { !isGranted(it, status) }
        return if (i >= 0) i else steps.lastIndex
    }
}
