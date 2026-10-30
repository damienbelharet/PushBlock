package com.pushblock.app.home

/** Contexte de la semaine pour le coaching : jours restants après aujourd'hui (0..6) et jokers utilisés cette semaine. */
data class GoalContext(val daysLeft: Int, val jokersUsedThisWeek: Int)

/**
 * Textes de l'écran de détail d'un objectif : phrases préécrites, choisies par règles selon les données (pas d'IA).
 * Chaque objectif a 3 à 5 variantes ; le lien avec les défis suggérés est expliqué dans le texte.
 */
object GoalCoaching {
    /** Peut-on encore atteindre l'objectif : en comptant aujourd'hui comme réussi, les jours restants suffisent-ils ? */
    fun reachable(goal: WeeklyGoal, ctx: GoalContext): Boolean = goal.done + ctx.daysLeft + 1 >= goal.target ||
        goal.kind == GoalKind.FREE_CHALLENGES

    fun coaching(goal: WeeklyGoal, ctx: GoalContext): String = when (goal.kind) {
        GoalKind.FREE_CHALLENGES -> when {
            goal.reached -> "Objectif atteint : tes ${goal.target} défis libres de la semaine sont faits. Chaque défi de plus reste compté dans ton Parcours."
            goal.done == 0 -> "Aucun défi libre pour l'instant cette semaine. Un défi rapide de 10 pompes prend moins de deux minutes et te rend 5 minutes de temps d'écran."
            goal.remaining == 1 -> "Plus qu'un défi libre pour finir l'objectif. Un défi rapide suffit."
            goal.remaining > ctx.daysLeft + 1 -> "Il reste ${goal.remaining} défis pour ${ctx.daysLeft + 1} ${plural(ctx.daysLeft + 1, "jour")} : vise un défi par jour pour finir à temps."
            else -> "Encore ${goal.remaining} défis. Chaque défi libre échange des pompes contre du temps d'écran, dans la limite de 30 minutes par jour."
        }
        GoalKind.DAYS_UNDER_LIMITS -> when {
            goal.reached -> "Sept jours sous tes limites : tes applis sont restées sous contrôle toute la semaine."
            !reachable(goal, ctx) -> "Un jour a dépassé une limite, un défi de blocage ou un joker : les ${goal.target} jours ne sont plus atteignables cette semaine. La prochaine semaine repart de zéro."
            goal.done == 0 -> "Reste sous la limite de chaque appli, sans défi de blocage ni joker. Un défi libre te rend du temps sur une appli proche de sa limite, ce qui évite d'être bloqué."
            goal.done >= goal.target - 2 -> "Presque : ${goal.done} jours sur ${goal.target}. Garde de la marge sur chaque appli, et n'hésite pas à lancer un défi libre avant d'atteindre une limite."
            else -> "${goal.done} jours sous tes limites sur ${goal.target}. Plus tu gardes de marge sur chaque appli, plus la série tient."
        }
        GoalKind.DAYS_WITHOUT_JOKER -> when {
            goal.reached -> "Trois jours de suite sans joker : bien joué, tes défis ont fait le travail."
            goal.done == 0 && ctx.jokersUsedThisWeek > 0 -> "Un joker a été utilisé aujourd'hui : le compteur repart de zéro. Un défi libre rend du temps d'écran sans passer par un joker."
            goal.done == 0 -> "Compte les jours d'affilée sans joker. Si tu approches d'une limite, un défi libre te redonne du temps à la place."
            goal.remaining == 1 -> "Encore un jour sans joker pour finir l'objectif."
            else -> "${goal.done} ${plural(goal.done, "jour")} sans joker. Pour tenir, préfère un défi libre quand tu manques de temps."
        }
    }

    /** « Ta progression » : une phrase selon l'avancement. */
    fun progress(goal: WeeklyGoal): String {
        val unit = when (goal.kind) {
            GoalKind.FREE_CHALLENGES -> "défi libre" to "défis libres"
            GoalKind.DAYS_UNDER_LIMITS -> "jour sous tes limites" to "jours sous tes limites"
            GoalKind.DAYS_WITHOUT_JOKER -> "jour sans joker" to "jours sans joker"
        }
        fun u(n: Int) = if (n > 1) unit.second else unit.first
        return when {
            goal.reached -> "Objectif atteint cette semaine : ${goal.done} sur ${goal.target} ${u(goal.done)}."
            goal.done == 0 -> "Tu n'as encore validé aucun ${unit.first} cette semaine. Lance un défi ci-dessus pour commencer !"
            else -> "Tu en es à ${goal.done} ${u(goal.done)} sur ${goal.target}. Encore ${goal.remaining} pour atteindre l'objectif."
        }
    }

    private fun plural(n: Int, word: String) = if (n > 1) "${word}s" else word
}
