package com.pushblock.app.time

/** Tout ce que le reste du code voit des horloges du téléphone (§15.1). Pur ; l'adaptateur Android est [AndroidClockSource]. */
fun interface ClockSource {
    fun read(): ClockReading

    /** elapsedRealtime seul (grâce, joker, anti-rebond) : sans lire l'heure réseau. */
    fun elapsedMs(): Long = read().elapsedMs
}
