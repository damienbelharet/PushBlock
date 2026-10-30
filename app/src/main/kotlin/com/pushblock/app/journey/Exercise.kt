package com.pushblock.app.journey

/**
 * Exercices du Parcours. Seule la pompe est implémentée ; le squat et le gainage sont prévus (pas de détecteur, pas de
 * défi). [unlockLevel] : niveau du Parcours qui le débloque (null = pas encore planifié) ; la pompe est disponible d'emblée.
 */
enum class Exercise(val label: String, val unlockLevel: Int?, val implemented: Boolean) {
    POMPE("pompe", null, true),
    SQUAT("squat", 4, false),
    GAINAGE("gainage", null, false);

    companion object {
        /** Exercices que débloque l'atteinte du niveau [level]. */
        fun unlockedBy(level: Int): List<Exercise> = entries.filter { it.unlockLevel == level }

        /** « Débloque le squat » si le niveau [level] débloque un exercice, sinon null (affiché même si l'exercice n'existe pas encore). */
        fun unlockLine(level: Int): String? =
            unlockedBy(level).takeIf { it.isNotEmpty() }?.joinToString(" et ") { "le ${it.label}" }?.let { "Débloque $it" }
    }
}
