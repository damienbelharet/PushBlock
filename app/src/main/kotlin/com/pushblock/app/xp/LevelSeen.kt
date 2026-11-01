package com.pushblock.app.xp

/** Une montée de niveau à montrer : de [from] (dernier niveau vu) à [to] (niveau actuel). */
data class LevelUpPlan(val from: Int, val to: Int) {
    init { require(to > from && from >= 1) { "montée invalide : $from → $to" } }
}

/**
 * Dernier niveau « vu » (pur, testé). L'écran de montée de niveau se joue quand le niveau actuel dépasse [lastSeen] : robuste aux crédits de
 * minuit, aux plusieurs niveaux d'un coup et aux redémarrages ; une fois le niveau vu, la même montée ne se rejoue jamais.
 * [lastSeen] = null tant que rien n'est enregistré (premier lancement de cette version).
 */
data class LevelSeen(val lastSeen: Int? = null) {
    /** La montée à jouer au niveau [level], ou null (rien d'enregistré, ou niveau déjà vu). */
    fun pending(level: Int): LevelUpPlan? = lastSeen?.takeIf { level > it }?.let { LevelUpPlan(it, level) }

    /**
     * Mise en cohérence avec le niveau actuel, sans écran : premier lancement (null → [level]) ; XP remise à zéro, donc niveau sous le dernier vu
     * (le dernier vu est ramené à [level], pour que la remontée suivante soit bien montrée).
     */
    fun reconciled(level: Int): LevelSeen = when {
        lastSeen == null -> LevelSeen(level)
        lastSeen > level -> LevelSeen(level)
        else -> this
    }

    /** Le niveau [level] est vu : la montée ne se rejoue plus. Jamais vers un niveau plus bas que celui déjà vu (sauf [reconciled]). */
    fun acknowledged(level: Int): LevelSeen = LevelSeen(maxOf(lastSeen ?: level, level))
}

/** Ce que l'hôte de l'écran doit faire à un instant d'entrée sur l'Accueil (pur, testé : le « quand » de la phase 4). */
sealed interface LevelUpDecision {
    data object Nothing : LevelUpDecision

    /** Mettre le dernier niveau vu en cohérence, sans écran. */
    data object Reconcile : LevelUpDecision
    data class Show(val plan: LevelUpPlan) : LevelUpDecision
}

object LevelUpTrigger {
    /**
     * [onHome] : l'Accueil (la coque) est l'écran courant ; [resumed] : l'appli est au premier plan ; [ready] : l'XP est chargée ;
     * [active] : un écran de montée est déjà affiché. Jamais pendant un défi, son écran de fin, l'onboarding ni les écrans développeur
     * (rien n'est évalué hors de l'Accueil), jamais depuis l'activité de blocage (elle n'a pas d'hôte).
     */
    fun decide(onHome: Boolean, resumed: Boolean, ready: Boolean, seen: LevelSeen?, level: Int, active: Boolean): LevelUpDecision {
        if (!onHome || !resumed || !ready || active || seen == null) return LevelUpDecision.Nothing
        val reconciled = seen.reconciled(level)
        if (reconciled != seen) return LevelUpDecision.Reconcile
        return seen.pending(level)?.let { LevelUpDecision.Show(it) } ?: LevelUpDecision.Nothing
    }
}
