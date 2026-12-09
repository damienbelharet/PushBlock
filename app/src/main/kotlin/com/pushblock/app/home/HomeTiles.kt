package com.pushblock.app.home

/** Famille de couleur d'une tuile ; la palette réelle est choisie par l'interface. */
enum class TileTone { PURPLE, GREEN, AMBER, RED, BLUE, TEAL, GRAY, SKY, ORANGE, AMBER_DARK }

/** Icône d'une tuile (choisie par l'interface). */
enum class TileIcon { SCREEN, APP, JOKER, AVERAGE, CHALLENGES, PUSHUPS, FLAME, TROPHY }

/**
 * État d'une tuile tel que l'interface l'affiche, sans autre calcul.
 * [fill] : part claire de la barre de fond (0..1). [rewarded] : le sceau est actif (la tuile apparaît pleine).
 * [noData] : tuile grise sans donnée.
 */
data class TileUiState(
    val tone: TileTone,
    val icon: TileIcon,
    val value: String,
    val label: String,
    val fill: Float,
    val rewarded: Boolean = false,
    val noData: Boolean = false,
    /** Valeur structurée (nombre qui défile) ; null = texte fixe [value]. Toujours cohérente : `shown.text() == value`. */
    val shown: TileValue? = null,
    /**
     * Pastille du supplément du défi libre après la valeur (« +20 », tuile d'appli seulement, §17.6) et sa lecture TalkBack ; null = aucune. 5b bis (09/12) :
     * affichée SEULEMENT pendant l'arrivée du supplément sur la barre de la carte « Temps restant » (opacité lue sous la clé [bonusKey]).
     */
    val bonus: String? = null,
    val bonusSpoken: String? = null,
    val bonusKey: String? = null,
) {
    companion object {
        fun of(tone: TileTone, icon: TileIcon, v: TileValue, label: String, fill: Float, rewarded: Boolean = false, noData: Boolean = false) =
            TileUiState(tone, icon, v.text(), label, fill, rewarded, noData, v)
    }
}

/** État d'un anneau : [value] pompes sur [goal]. */
data class RingUiState(val value: Int, val goal: Int, val topLabel: String) {
    /** Progression bornée à 0..1 (anneau plein au-delà de l'objectif). */
    val fraction: Float get() = if (goal <= 0) 0f else (value.toFloat() / goal).coerceIn(0f, 1f)
    val description: String get() = "$value ${com.pushblock.app.text.pompes(value)} sur $goal"
}

/** Données brutes dont dépendent les tuiles ; tout le reste est calculé par [HomeTiles]. */
data class HomeTilesInput(
    val screenTodayMs: Long,
    val screenLimitMs: Long,
    /** Heure locale en minutes depuis minuit (sceau de l'écran du jour). */
    val minuteOfDay: Int,
    val apps: List<AppRow>,
    val challengesToday: Int,
    val jokersLeft: Int,
    val jokersTotal: Int,
    /** Jokers utilisés depuis le lundi de la semaine (statistiques). */
    val weekJokersUsed: Int,
    val weekAverageScreenMs: Long,
    /** Pompes de la semaine (lundi → aujourd'hui) et objectif hebdomadaire. */
    val weekPushUps: Int = 0,
    val weekGoal: Int = 0,
    /** Série en cours et record (le record est toujours >= la série en cours), en jours. */
    val streak: Int = 0,
    val bestStreak: Int = 0,
)

/** Règles de couleur, de remplissage et de sceau des tuiles de l'Accueil : logique pure. */
object HomeTiles {
    /** Heure (locale) à partir de laquelle l'écran du jour peut recevoir son sceau. */
    const val SCREEN_SEAL_HOUR = 21
    /** Une appli passe à l'ambre quand il lui reste 33 % de sa limite ou moins. */
    const val AMBER_REMAINING = 0.33f

    private fun budgetLeft(usedMs: Long, limitMs: Long): Float =
        if (limitMs <= 0L) 0f else (1f - usedMs.toFloat() / limitMs).coerceIn(0f, 1f)

    private fun minutesOf(ms: Long): Int = (ms.coerceAtLeast(0L) / 60_000L).toInt()

    fun screenToday(i: HomeTilesInput): TileUiState = TileUiState.of(
        TileTone.PURPLE, TileIcon.SCREEN, TileValue.Duration(minutesOf(i.screenTodayMs)), "Écran du jour",
        fill = budgetLeft(i.screenTodayMs, i.screenLimitMs),
        rewarded = i.minuteOfDay >= SCREEN_SEAL_HOUR * 60 && i.screenLimitMs > 0L && i.screenTodayMs < i.screenLimitMs,
    )

    /**
     * Appli la plus critique. Rouge si bloquée, ambre sous 33 % du temps restant (ou sous joker), vert sinon.
     * Sceau : un défi a été réussi aujourd'hui et l'appli est repassée sous sa limite, sans joker (hypothèse : le moteur
     * ne distingue pas un déblocage par défi d'un déblocage par joker).
     */
    fun blockedApp(i: HomeTilesInput): TileUiState {
        val app = HomeLogic.closestApp(i.apps)
            ?: return TileUiState(TileTone.GRAY, TileIcon.APP, "—", "Appli", fill = 0f, noData = true)
        val t = HomeLogic.appTile(app)
        return when {
            app.jokerActive -> TileUiState.of(TileTone.AMBER, TileIcon.APP, TileValue.Fixed(t.value), t.label, fill = t.gauge)
            app.blocked -> TileUiState.of(TileTone.RED, TileIcon.APP, TileValue.Fixed(t.value), t.label, fill = 0f)
            else -> {
                val left = 1f - app.fraction
                TileUiState.of(
                    if (left > AMBER_REMAINING) TileTone.GREEN else TileTone.AMBER, TileIcon.APP,
                    TileValue.Minutes(HomeLogic.minutesCeil(app.remainingMs).toInt()), t.label,
                    fill = left, rewarded = i.challengesToday > 0,
                ).let { tile ->
                    // Valeur = restant sur la limite du jour ; pastille « +20 » quand un supplément du défi libre est compris dedans (§17.6).
                    if (app.bonusMs >= 60_000L) tile.copy(bonus = HomeLogic.bonusShortLabel(app.bonusMs), bonusSpoken = HomeLogic.bonusSpoken(app.bonusMs), bonusKey = "bonus:${app.pkg}") else tile
                }
            }
        }
    }

    fun jokers(i: HomeTilesInput): TileUiState {
        val label = "Jokers"
        if (i.jokersTotal <= 0) return TileUiState(TileTone.GRAY, TileIcon.JOKER, "0", label, fill = 0f, noData = true)
        val value = TileValue.Jokers(i.jokersLeft)
        if (i.jokersLeft <= 0) return TileUiState.of(TileTone.GRAY, TileIcon.JOKER, value, label, fill = 0f)
        return TileUiState.of(
            TileTone.BLUE, TileIcon.JOKER, value, label,
            fill = (i.jokersLeft.toFloat() / i.jokersTotal).coerceIn(0f, 1f), rewarded = i.weekJokersUsed == 0,
        )
    }

    fun averageScreen(i: HomeTilesInput): TileUiState {
        val label = "Écran moy./jour"
        if (i.weekAverageScreenMs <= 0L) return TileUiState(TileTone.GRAY, TileIcon.AVERAGE, "—", label, fill = 0f, noData = true)
        return TileUiState.of(
            TileTone.PURPLE, TileIcon.AVERAGE, TileValue.Duration(minutesOf(i.weekAverageScreenMs)), label,
            fill = budgetLeft(i.weekAverageScreenMs, i.screenLimitMs),
            rewarded = i.screenLimitMs > 0L && i.weekAverageScreenMs < i.screenLimitMs,
        )
    }

    fun challengesToday(i: HomeTilesInput): TileUiState =
        TileUiState.of(TileTone.TEAL, TileIcon.CHALLENGES, TileValue.Count(i.challengesToday), "Défis du jour", fill = 1f)

    fun weekPushUps(i: HomeTilesInput): TileUiState {
        val label = "Pompes semaine"
        if (i.weekGoal <= 0) return TileUiState.of(TileTone.GRAY, TileIcon.PUSHUPS, TileValue.Count(i.weekPushUps), label, fill = 0f, noData = true)
        return TileUiState.of(
            TileTone.SKY, TileIcon.PUSHUPS, TileValue.CountOf(i.weekPushUps, i.weekGoal), label,
            fill = (i.weekPushUps.toFloat() / i.weekGoal).coerceIn(0f, 1f), rewarded = i.weekPushUps >= i.weekGoal,
        )
    }

    /** Fond plein ; sceau quand la série en cours égale ou bat le record (et n'est pas nulle). */
    fun streak(i: HomeTilesInput): TileUiState = TileUiState.of(
        TileTone.ORANGE, TileIcon.FLAME, TileValue.Count(i.streak, " j"), "Série", fill = 1f,
        rewarded = i.streak > 0 && i.streak >= i.bestStreak,
    )

    /** Fond plein, jamais de sceau ; record à 0 = sans donnée. */
    fun bestStreak(i: HomeTilesInput): TileUiState =
        if (i.bestStreak <= 0) TileUiState(TileTone.GRAY, TileIcon.TROPHY, "—", "Meilleure série", fill = 0f, noData = true)
        else TileUiState.of(TileTone.AMBER_DARK, TileIcon.TROPHY, TileValue.Count(i.bestStreak, " j"), "Meilleure série", fill = 1f)

    fun of(id: HomeTileId, i: HomeTilesInput): TileUiState = when (id) {
        HomeTileId.SCREEN_TODAY -> screenToday(i)
        HomeTileId.BLOCKED_APP -> blockedApp(i)
        HomeTileId.JOKERS -> jokers(i)
        HomeTileId.AVERAGE_SCREEN -> averageScreen(i)
        HomeTileId.CHALLENGES_TODAY -> challengesToday(i)
        HomeTileId.WEEK_PUSHUPS -> weekPushUps(i)
        HomeTileId.STREAK -> streak(i)
        HomeTileId.BEST_STREAK -> bestStreak(i)
    }
}
