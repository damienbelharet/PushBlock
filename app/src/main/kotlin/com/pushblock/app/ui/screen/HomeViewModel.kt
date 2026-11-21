package com.pushblock.app.ui.screen

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pushblock.app.block.BlockConfig
import com.pushblock.app.block.BlockSettings
import com.pushblock.app.home.AppRow
import com.pushblock.app.home.HomeLogic
import com.pushblock.app.home.HomeTiles
import com.pushblock.app.home.HomeTilesInput
import com.pushblock.app.home.RingUiState
import com.pushblock.app.home.GoalContext
import com.pushblock.app.home.HomeLayout
import com.pushblock.app.home.HomeLayoutRepository
import com.pushblock.app.home.HomeRing
import com.pushblock.app.home.HomeTileId
import com.pushblock.app.home.PageType
import com.pushblock.app.home.StreakRecordRepository
import com.pushblock.app.home.TileUiState
import com.pushblock.app.home.WeeklyGoal
import com.pushblock.app.home.WeeklyGoals
import com.pushblock.app.progress.ObjectiveDebug
import com.pushblock.app.xp.XpRepository
import com.pushblock.app.xp.XpState
import com.pushblock.app.settings.AppLabels
import com.pushblock.app.settings.SettingsRepository
import com.pushblock.app.stats.StatsData
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.time.ClockState
import com.pushblock.app.usage.UsageState
import com.pushblock.app.usage.UsageTracker
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Tout ce que l'Accueil affiche, déjà calculé : les composables ne font qu'afficher. */
data class HomeUiState(
    /** elapsedRealtime de l'horloge de l'Accueil (joker, appli à bloquer) : jamais une heure murale. */
    val nowMs: Long,
    val streak: Int,
    /** Record de série (jours), toujours >= [streak]. */
    val bestStreak: Int,
    val apps: List<AppRow>,
    val goals: List<WeeklyGoal>,
    /** Contexte de la semaine pour le coaching des objectifs. */
    val goalContext: GoalContext,
    val dailyRing: RingUiState,
    val weeklyRing: RingUiState,
    val pages: List<HomePageUi>,
    /** Toutes les tuiles du catalogue avec leurs vraies données (écran d'édition). */
    val tiles: Map<HomeTileId, TileUiState>,
)

/** Une page prête à afficher : anneau et emplacements (tuile avec son identifiant, pour le tap). */
data class HomePageUi(
    val type: PageType,
    /** null = anneau retiré (emplacement vide) ou page GRID. */
    val ringKind: HomeRing?,
    val ring: RingUiState?,
    /** Un élément par emplacement ; null = emplacement vide. */
    val tiles: List<Pair<HomeTileId, TileUiState>?>,
)

class HomeViewModel : ViewModel() {
    /**
     * Horloge de l'Accueil, en elapsedRealtime (décompte du joker, appli à bloquer) : 250 ms tant qu'un joker tourne, sinon 30 s
     * (passage de 21 h, minuit).
     */
    private val now = MutableStateFlow(ClockState.elapsedNow())

    init {
        viewModelScope.launch {
            while (true) {
                val t = ClockState.elapsedNow()
                now.value = t
                val u = UsageTracker.state.value
                delay(if (u.blocked.any { u.graceEndElapsed(it) > t }) 250L else 30_000L)
            }
        }
    }

    /**
     * État de l'Accueil ; **null avant le premier avancement de l'horloge** (phase 3b : plus de repli sur le jour du téléphone). Les
     * écrans attendent alors, comme avant le chargement des stats : rien n'est affiché ni écrit (record, flamme vue).
     */
    val state: StateFlow<HomeUiState?> = combine(
        UsageTracker.state, StatsRepository.data, BlockSettings.config, XpRepository.state, SettingsRepository.state,
        HomeLayoutRepository.layout, StreakRecordRepository.record, ClockState.today,
    ) { a -> a }
        .combine(now) { a, nowMs ->
            @Suppress("UNCHECKED_CAST")
            (a[7] as Long?)?.let { day ->
                build(
                    a[0] as UsageState, a[1] as StatsData, a[2] as BlockConfig, a[3] as XpState,
                    (a[4] as com.pushblock.app.settings.SettingsState).active.screenLimitMin, a[5] as HomeLayout, a[6] as Int, nowMs, day,
                )
            }
        }
        // Debug : scénario factice de l'objectif « sous tes limites » (sans effet en release).
        .combine(ObjectiveDebug.scenario) { ui, sc ->
            val day = ClockState.today.value
            if (ui == null || sc == null || day == null) ui else ui.copy(goals = ObjectiveDebug.apply(ui.goals, day, sc))
        }
        .stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5_000),
            ClockState.today.value?.let { day ->
                build(
                    UsageTracker.state.value, StatsRepository.data.value, BlockSettings.config.value, XpRepository.state.value,
                    SettingsRepository.state.value.active.screenLimitMin, HomeLayoutRepository.layout.value, StreakRecordRepository.record.value, now.value,
                    day,
                )
            },
        )

    /** [trustedDay] : jour de confiance publié ([ClockState.today]). */
    private fun build(
        usage: UsageState, stats: StatsData, config: BlockConfig, xp: XpState, screenLimitMin: Int, layout: HomeLayout, storedRecord: Int, nowMs: Long,
        trustedDay: Long,
    ): HomeUiState {
        val thresholds = UsageTracker.effectiveThresholds(usage, trustedDay)
        val apps = usage.usage.map { (pkg, u) ->
            val blocked = usage.isBlocked(pkg)
            AppRow(
                pkg, AppLabels.of(pkg), u.usedMs, u.dayLimitMs, blocked, // limite du jour (supplément du défi libre compris, §17.6)
                jokerLeftMs = if (blocked) (usage.graceEndElapsed(pkg) - nowMs).coerceAtLeast(0L) else 0L,
                jokerTotalMs = config.emergencyMs,
                bonusMs = u.bonusMs,
            )
        }
        val streak = HomeLogic.streak(stats, trustedDay, thresholds, blockedNow = usage.anyBlocked)
        val best = HomeLogic.streakRecord(
            storedRecord, HomeLogic.bestStreak(stats, trustedDay, thresholds, blockedNow = usage.anyBlocked), streak,
        )
        val today = stats.today(trustedDay)
        // Semaine des objectifs : le lundi mémorisé par le minuteur (n'avance qu'au vrai minuit) ; inconnu = lundi d'aujourd'hui.
        val weekStart = if (usage.weekStart == Long.MIN_VALUE) WeeklyGoals.mondayOf(trustedDay) else usage.weekStart
        val week = WeeklyGoals.weekTotals(stats, weekStart, trustedDay)
        val goals = WeeklyGoals.compute(stats, weekStart, trustedDay, thresholds, usage.anyBlocked, freeChallengesThisWeek = week.freeChallenges)
        // Heure du jour (tuile de 21 h) : heure de confiance estimée dans le fuseau du dernier avancement (publiés avec le jour).
        val zoned = Instant.ofEpochMilli(ClockState.estimateNowMs() ?: error("heure de confiance absente après le premier avancement"))
            .atZone(ClockState.zone() ?: error("fuseau absent après le premier avancement"))
        val input = HomeTilesInput(
            screenTodayMs = today.screenMs, screenLimitMs = screenLimitMin * 60_000L,
            minuteOfDay = zoned.hour * 60 + zoned.minute,
            apps = apps, challengesToday = usage.challengesToday,
            jokersLeft = usage.emergencyLeft, jokersTotal = usage.emergencyPerDay, weekJokersUsed = week.emergencies,
            weekAverageScreenMs = WeeklyGoals.averageScreenMs(stats, weekStart, trustedDay),
            weekPushUps = week.pushUps, weekGoal = config.weeklyGoal, streak = streak, bestStreak = best,
        )
        val dailyRing = RingUiState(today.pushUps, config.dailyGoal, "Pompes")
        val weeklyRing = RingUiState(week.pushUps, config.weeklyGoal, "Pompes semaine")
        val allTiles = HomeTileId.entries.associateWith { HomeTiles.of(it, input) }
        val pages = layout.pages.map { p ->
            HomePageUi(
                p.type, p.ring, p.ring?.let { if (it == HomeRing.DAILY) dailyRing else weeklyRing },
                p.tiles.map { t -> t?.let { it to allTiles.getValue(it) } },
            )
        }
        return HomeUiState(
            nowMs = nowMs, streak = streak, bestStreak = best, apps = apps, goals = goals, goalContext = GoalContext(
                daysLeft = (weekStart + 6 - trustedDay).toInt().coerceIn(0, 6), jokersUsedThisWeek = week.emergencies,
            ),
            dailyRing = dailyRing, weeklyRing = weeklyRing, pages = pages, tiles = allTiles,
        )
    }
}
