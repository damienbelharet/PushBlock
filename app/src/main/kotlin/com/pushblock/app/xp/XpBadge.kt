package com.pushblock.app.xp

/** Famille d'un badge : choisit l'icône et la couleur (écran Parcours). */
enum class BadgeKind { STREAK, PUSHUPS, FREE, NO_JOKER }

/**
 * Badges (docs/PLAN_parcours.md §1.6) : débloqués une fois, datés, chacun rapporte [xp] XP.
 * [id] sert de clé du journal (`badge:<id>`) : ne pas le changer.
 */
enum class XpBadge(val id: String, val title: String, val description: String, val xp: Int, val kind: BadgeKind) {
    FIRST_FREE("first_free", "Premier défi libre", "Réussis ton premier défi libre.", 25, BadgeKind.FREE),
    PUSHUPS_100("pushups_100", "100 pompes", "100 pompes au total.", 25, BadgeKind.PUSHUPS),
    PUSHUPS_500("pushups_500", "500 pompes", "500 pompes au total.", 75, BadgeKind.PUSHUPS),
    PUSHUPS_1000("pushups_1000", "1 000 pompes", "1 000 pompes au total.", 150, BadgeKind.PUSHUPS),
    STREAK_7("streak_7", "Série de 7 jours", "7 jours d'affilée sous tes limites.", 50, BadgeKind.STREAK),
    STREAK_30("streak_30", "Série de 30 jours", "30 jours d'affilée sous tes limites.", 200, BadgeKind.STREAK),
    STREAK_100("streak_100", "Série de 100 jours", "100 jours d'affilée sous tes limites.", 500, BadgeKind.STREAK),
    WEEK_NO_JOKER("week_no_joker", "Semaine sans joker", "7 jours d'affilée sans utiliser de joker.", 75, BadgeKind.NO_JOKER);

    val key: String get() = "badge:$id"

    companion object {
        fun fromKey(key: String): XpBadge? = entries.firstOrNull { it.key == key }
    }
}
