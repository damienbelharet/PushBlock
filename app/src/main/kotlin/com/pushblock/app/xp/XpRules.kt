package com.pushblock.app.xp

/** Barème d'XP (docs/PLAN_parcours.md §1.2 et « Anti-triche ») : seule source des valeurs. */
object XpRules {
    /** XP brute par répétition. Le squat et la pompe sur les genoux sont définis, pas encore implémentés ni crédités. */
    const val PUSHUP_XP = 2
    const val SQUAT_XP = 1
    const val KNEE_PUSHUP_XP = 1

    const val DAY_GOAL_XP = 20
    const val DAY_VALID_XP = 30
    /** Bonus du jour clos validé ET dont l'objectif de pompes est atteint. */
    const val DAY_COMPLETE_XP = 20
    const val WEEK_UNDER_LIMITS_XP = 75

    /** L'objectif de pompes du jour ne rapporte rien en dessous de ce seuil (objectif de début de journée, actuel : le plus haut). */
    const val MIN_GOAL_FOR_BONUS = 10

    /**
     * Dégressif et plafond sur l'XP **brute** de la journée, toutes répétitions confondues (blocage et libre, tous exercices) :
     * brute 0–[TIER1_RAW] à 100 %, jusqu'à [TIER2_RAW] à 50 %, au-delà 25 % ; plafond de [DAILY_CAP_XP] XP nettes par jour
     * (pour les pompes seules : 2 XP jusqu'à 50, 1 XP jusqu'à 100, 0,5 XP au-delà, plafond atteint à 300 pompes).
     */
    const val TIER1_RAW = 100
    const val TIER2_RAW = 200
    const val DAILY_CAP_XP = 250

    /** Objectif « 7 jours sous tes limites » : aucune défaillance et au moins ce nombre de jours avec données. */
    const val MIN_WEEK_DATA_DAYS = 5

    /** Dernier niveau dessiné sur le chemin ; la formule continue au-delà. */
    const val LAST_PATH_LEVEL = 50

    /** XP brute d'une répétition de l'exercice [exercise] (nom de [com.pushblock.app.journey.Exercise]) ; pompe par défaut. */
    fun repXp(exercise: String?): Int = when (exercise) {
        "SQUAT" -> SQUAT_XP
        "KNEE_PUSHUP" -> KNEE_PUSHUP_XP
        else -> PUSHUP_XP
    }
}

/** Sources d'une entrée du journal (colonne `source`). */
object XpSource {
    const val PUSHUPS_BLOCK = "pushups_block"
    const val PUSHUPS_FREE = "pushups_free"
    const val DAY_GOAL = "day_goal"
    const val DAY_VALID = "day_valid"
    const val DAY_COMPLETE = "day_complete"
    const val WEEK_UNDER_LIMITS = "week_under_limits"
    const val BADGE = "badge"

    /** Marqueur sans XP : semaine Lun–Dim close sans aucun joker (compteur de la famille « Sans joker »). */
    const val WEEK_NO_JOKER = "week_no_joker"

    /**
     * Réparation du plancher d'XP (Q9 du chantier horloge + série) : le journal relu est sous le plus haut total déjà publié (écriture
     * perdue, base corrompue ou restaurée) ; l'écart est recrédité pour que l'XP affichée ne baisse jamais. Aucun compteur de badge ; « Correction » dans le détail du jour.
     */
    const val REPAIR = "repair"

    /**
     * Marqueur sans XP (clé `correction:<from>><to>`) : les jours du journal ont été décalés à la fin d'un jour provisoire
     * (PLAN_horloge_serie.md §16.2). Écrit dans la même transaction que le décalage ; jamais décalé lui-même ; un seul par installation.
     */
    const val CORRECTION = "correction"

    /** Entrées qui portent des répétitions (défis de blocage et défis libres). */
    fun isReps(source: String) = source == PUSHUPS_BLOCK || source == PUSHUPS_FREE
}
