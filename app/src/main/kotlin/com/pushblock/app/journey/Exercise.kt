package com.pushblock.app.journey

/**
 * Exercices du Parcours. Seule la pompe est implémentée ; la pompe sur les genoux, le squat et le gainage sont prévus (pas de
 * détecteur, pas de défi). Aucun n'est verrouillé par un niveau : tous seront disponibles dès le départ. Barème d'XP : `xp/XpRules.kt`.
 */
enum class Exercise(val label: String, val implemented: Boolean) {
    POMPE("pompe", true),
    KNEE_PUSHUP("pompe sur les genoux", false),
    SQUAT("squat", false),
    GAINAGE("gainage", false),
}
