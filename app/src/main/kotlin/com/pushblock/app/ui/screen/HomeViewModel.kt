package com.pushblock.app.ui.screen

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pushblock.app.block.BlockConfig
import com.pushblock.app.block.BlockSettings
import com.pushblock.app.home.AppRow
import com.pushblock.app.home.HomeLogic
import com.pushblock.app.home.HomeTiles
import com.pushblock.app.home.HomeTilesInput
import com.pushblock.app.home.JourneyLevels
import com.pushblock.app.home.RingUiState
import com.pushblock.app.home.TileUiState
import com.pushblock.app.home.WeeklyGoal
import com.pushblock.app.home.WeeklyGoals
import com.pushblock.app.journey.JourneyRepository
import com.pushblock.app.journey.JourneyState
import com.pushblock.app.settings.AppLabels
import com.pushblock.app.settings.SettingsRepository
import com.pushblock.app.stats.StatsData
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.usage.UsageState
import com.pushblock.app.usage.UsageTracker
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Tout ce que l'Accueil affiche, déjà calculé : les composables ne font qu'afficher. */
data class HomeUiState(
    val nowMs: Long,
    val streak: Int,
    val apps: List<AppRow>,
    val goals: List<WeeklyGoal>,
    val dailyRing: RingUiState,
    val weeklyRing: RingUiState,
    val page1: List<TileUiState>,
    val page2: List<TileUiState>,
)

class HomeViewModel : ViewModel() {
    /** Horloge de l'Accueil : 250 ms tant qu'un joker tourne (décompte), sinon 30 s (passage de 21 h, minuit). */
    private val now = MutableStateFlow(System.currentTimeMillis())

    init {
        viewModelScope.launch {
            while (true) {
                val t = System.currentTimeMillis()
                now.value = t
                val u = UsageTracker.state.value
                delay(if (u.blocked.any { u.graceOf(it) > t }) 250L else 30_000L)
            }
        }
    }

    val state: StateFlow<HomeUiState> = combine(
        UsageTracker.state, StatsRepository.data, BlockSettings.config, JourneyRepository.state, SettingsRepository.state,
    ) { usage, stats, config, journey, settings -> arrayOf(usage, stats, config, journey, settings) }
        .combine(now) { a, nowMs ->
            @Suppress("UNCHECKED_CAST")
            build(
                a[0] as UsageState, a[1] as StatsData, a[2] as BlockConfig, a[3] as JourneyState,
                (a[4] as com.pushblock.app.settings.SettingsState).active.screenLimitMin, nowMs,
            )
        }
        .stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5_000),
            build(
                UsageTracker.state.value, StatsRepository.data.value, BlockSettings.config.value, JourneyRepository.state.value,
                SettingsRepository.state.value.active.screenLimitMin, now.value,
            ),
        )

    private fun build(
        usage: UsageState, stats: StatsData, config: BlockConfig, journey: JourneyState, screenLimitMin: Int, nowMs: Long,
    ): HomeUiState {
        val todayEpoch = StatsRepository.todayEpoch()
        val thresholds = usage.usage.mapValues { it.value.thresholdMs }
        val apps = usage.usage.map { (pkg, u) ->
            val blocked = usage.isBlocked(pkg)
            AppRow(
                pkg, AppLabels.of(pkg), u.usedMs, u.thresholdMs, blocked,
                jokerLeftMs = if (blocked) (usage.graceOf(pkg) - nowMs).coerceAtLeast(0L) else 0L,
                jokerTotalMs = config.emergencyMs,
            )
        }
        val streak = HomeLogic.streak(stats, todayEpoch, thresholds, blockedNow = usage.anyBlocked)
        val today = stats.today(todayEpoch)
        // Semaine des objectifs : le lundi mémorisé par le minuteur (n'avance qu'au vrai minuit) ; inconnu = lundi d'aujourd'hui.
        val weekStart = if (usage.weekStart == Long.MIN_VALUE) WeeklyGoals.mondayOf(todayEpoch) else usage.weekStart
        val week = WeeklyGoals.weekTotals(stats, weekStart, todayEpoch)
        val goals = WeeklyGoals.compute(stats, weekStart, todayEpoch, thresholds, usage.anyBlocked, freeChallengesThisWeek = week.freeChallenges)
        // Total de pompes à vie ; tant que le Parcours n'est pas chargé, total des statistiques conservées.
        val lifetime = if (journey.ready) journey.pushUps else stats.totals(todayEpoch, StatsData.KEEP_DAYS).pushUps
        val level = JourneyLevels.progress(lifetime)
        val zoned = Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault())
        val input = HomeTilesInput(
            screenTodayMs = today.screenMs, screenLimitMs = screenLimitMin * 60_000L,
            minuteOfDay = zoned.hour * 60 + zoned.minute,
            apps = apps, challengesToday = usage.challengesToday,
            jokersLeft = usage.emergencyLeft, jokersTotal = usage.emergencyPerDay, weekJokersUsed = week.emergencies,
            level = level, levelReachedToday = level.level > 1 && journey.levelDates[level.level - 1] == todayEpoch,
            weekAverageScreenMs = WeeklyGoals.averageScreenMs(stats, weekStart, todayEpoch),
        )
        return HomeUiState(
            nowMs = nowMs, streak = streak, apps = apps, goals = goals,
            dailyRing = RingUiState(today.pushUps, config.dailyGoal, "Pompes"),
            weeklyRing = RingUiState(week.pushUps, config.weeklyGoal, "Pompes semaine"),
            page1 = HomeTiles.page1(input), page2 = HomeTiles.page2(input),
        )
    }
}
