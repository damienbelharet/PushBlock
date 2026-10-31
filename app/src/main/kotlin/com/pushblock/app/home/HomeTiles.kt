package com.pushblock.app.home

/** Famille de couleur d'une tuile ; la palette réelle est choisie par l'interface. */
enum class TileTone { PURPLE, GREEN, AMBER, RED, BLUE, TEAL, GRAY, SKY, ORANGE, AMBER_DARK }

/** Icône d'une tuile (choisie par l'interface). */
enum class TileIcon { SCREEN, APP, JOKER, LEVEL, AVERAGE, CHALLENGES, PUSHUPS, FLAME, TROPHY }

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
)

/** État d'un anneau : [value] pompes sur [goal]. */
data class RingUiState(val value: Int, val goal: Int, val topLabel: String) {
    /** Progression bornée à 0..1 (anneau plein au-delà de l'objectif). */
    val fraction: Float get() = if (goal <= 0) 0f else (value.toFloat() / goal).coerceIn(0f, 1f)
    val description: String get() = "$value pompes sur $goal"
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
    val level: LevelProgress,
    /** Le niveau en cours vient d'être précédé d'un niveau réussi aujourd'hui. */
    val levelReachedToday: Boolean,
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

    fun screenToday(i: HomeTilesInput): TileUiState = TileUiState(
        TileTone.PURPLE, TileIcon.SCREEN, HomeLogic.durationLabel(i.screenTodayMs), "Écran du jour",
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
            app.jokerActive -> TileUiState(TileTone.AMBER, TileIcon.APP, t.value, t.label, fill = t.gauge)
            app.blocked -> TileUiState(TileTone.RED, TileIcon.APP, t.value, t.label, fill = 0f)
            else -> {
                val left = 1f - app.fraction
                TileUiState(
                    if (left > AMBER_REMAINING) TileTone.GREEN else TileTone.AMBER, TileIcon.APP, t.value, t.label,
                    fill = left, rewarded = i.challengesToday > 0,
                )
            }
        }
    }

    fun jokers(i: HomeTilesInput): TileUiState {
        val label = "Jokers"
        if (i.jokersTotal <= 0) return TileUiState(TileTone.GRAY, TileIcon.JOKER, "0", label, fill = 0f, noData = true)
        val value = HomeLogic.jokersLabel(i.jokersLeft)
        if (i.jokersLeft <= 0) return TileUiState(TileTone.GRAY, TileIcon.JOKER, value, label, fill = 0f)
        return TileUiState(
            TileTone.BLUE, TileIcon.JOKER, value, label,
            fill = (i.jokersLeft.toFloat() / i.jokersTotal).coerceIn(0f, 1f), rewarded = i.weekJokersUsed == 0,
        )
    }

    fun level(i: HomeTilesInput): TileUiState = TileUiState(
        TileTone.BLUE, TileIcon.LEVEL, "${i.level.xpInto} / ${i.level.xpSpan}", "Niveau ${i.level.level} · XP",
        fill = i.level.fraction, rewarded = i.levelReachedToday,
    )

    fun averageScreen(i: HomeTilesInput): TileUiState {
        val label = "Écran moy./jour"
        if (i.weekAverageScreenMs <= 0L) return TileUiState(TileTone.GRAY, TileIcon.AVERAGE, "—", label, fill = 0f, noData = true)
        return TileUiState(
            TileTone.PURPLE, TileIcon.AVERAGE, HomeLogic.durationLabel(i.weekAverageScreenMs), label,
            fill = budgetLeft(i.weekAverageScreenMs, i.screenLimitMs),
            rewarded = i.screenLimitMs > 0L && i.weekAverageScreenMs < i.screenLimitMs,
        )
    }

    fun challengesToday(i: HomeTilesInput): TileUiState =
        TileUiState(TileTone.TEAL, TileIcon.CHALLENGES, "${i.challengesToday}", "Défis du jour", fill = 1f)

    fun weekPushUps(i: HomeTilesInput): TileUiState {
        val label = "Pompes semaine"
        if (i.weekGoal <= 0) return TileUiState(TileTone.GRAY, TileIcon.PUSHUPS, "${i.weekPushUps}", label, fill = 0f, noData = true)
        return TileUiState(
            TileTone.SKY, TileIcon.PUSHUPS, "${i.weekPushUps} / ${i.weekGoal}", label,
            fill = (i.weekPushUps.toFloat() / i.weekGoal).coerceIn(0f, 1f), rewarded = i.weekPushUps >= i.weekGoal,
        )
    }

    /** Fond plein ; sceau quand la série en cours égale ou bat le record (et n'est pas nulle). */
    fun streak(i: HomeTilesInput): TileUiState = TileUiState(
        TileTone.ORANGE, TileIcon.FLAME, "${i.streak} j", "Série", fill = 1f,
        rewarded = i.streak > 0 && i.streak >= i.bestStreak,
    )

    /** Fond plein, jamais de sceau ; record à 0 = sans donnée. */
    fun bestStreak(i: HomeTilesInput): TileUiState =
        if (i.bestStreak <= 0) TileUiState(TileTone.GRAY, TileIcon.TROPHY, "—", "Meilleure série", fill = 0f, noData = true)
        else TileUiState(TileTone.AMBER_DARK, TileIcon.TROPHY, "${i.bestStreak} j", "Meilleure série", fill = 1f)

    fun of(id: HomeTileId, i: HomeTilesInput): TileUiState = when (id) {
        HomeTileId.SCREEN_TODAY -> screenToday(i)
        HomeTileId.BLOCKED_APP -> blockedApp(i)
        HomeTileId.JOKERS -> jokers(i)
        HomeTileId.LEVEL -> level(i)
        HomeTileId.AVERAGE_SCREEN -> averageScreen(i)
        HomeTileId.CHALLENGES_TODAY -> challengesToday(i)
        HomeTileId.WEEK_PUSHUPS -> weekPushUps(i)
        HomeTileId.STREAK -> streak(i)
        HomeTileId.BEST_STREAK -> bestStreak(i)
    }
}
