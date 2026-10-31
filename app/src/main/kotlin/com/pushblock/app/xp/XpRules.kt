package com.pushblock.app.xp

/** Barème d'XP (docs/PLAN_parcours.md §1.2) : seule source des valeurs. */
object XpRules {
    const val PUSHUP_XP = 2
    /** Exercices prévus : constantes seules, pas encore implémentés ni crédités. */
    const val SQUAT_XP = 1
    const val KNEE_PUSHUP_XP = 1

    const val DAY_GOAL_XP = 20
    const val DAY_VALID_XP = 15
    const val WEEK_UNDER_LIMITS_XP = 75

    /** Défi libre : pompes 1..[FREE_TIER1_REPS] à 2 XP, jusqu'à [FREE_TIER2_REPS] à 1 XP, ensuite 0,5 XP ; plafond par jour. */
    const val FREE_TIER1_REPS = 50
    const val FREE_TIER2_REPS = 100
    const val FREE_DAILY_CAP_XP = 200

    /** Dernier niveau dessiné sur le chemin ; la formule continue au-delà. */
    const val LAST_PATH_LEVEL = 50
}

/** Sources d'une entrée du journal (colonne `source`). */
object XpSource {
    const val PUSHUPS_BLOCK = "pushups_block"
    const val PUSHUPS_FREE = "pushups_free"
    const val DAY_GOAL = "day_goal"
    const val DAY_VALID = "day_valid"
    const val WEEK_UNDER_LIMITS = "week_under_limits"
    const val BADGE = "badge"
}
