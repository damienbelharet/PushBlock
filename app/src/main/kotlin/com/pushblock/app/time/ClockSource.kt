package com.pushblock.app.time

/** Tout ce que le reste du code voit des horloges du téléphone (§15.1). Pur ; l'adaptateur Android est [AndroidClockSource]. */
fun interface ClockSource {
    fun read(): ClockReading

    /** elapsedRealtime seul (grâce, joker, anti-rebond) : sans lire l'heure réseau. */
    fun elapsedMs(): Long = read().elapsedMs

    /**
     * Instant de la dernière mort du processus principal (`ApplicationExitInfo`), converti en elapsedRealtime ; null si inconnu (Q41).
     * Lu une fois au chargement, pour borner la coupure du service mesurée après un redémarrage du processus.
     */
    fun lastDeathElapsedMs(): Long? = null
}
