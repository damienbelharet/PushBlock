package com.pushblock.app.ui.screen

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.runtime.LaunchedEffect
import com.pushblock.app.home.StreakRecordRepository
import kotlinx.coroutines.delay
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pushblock.app.home.HomeLogic
import com.pushblock.app.home.UsageLevel
import com.pushblock.app.progress.AppCard
import com.pushblock.app.progress.Period
import com.pushblock.app.progress.ProgressData
import com.pushblock.app.progress.ProgressLogic
import com.pushblock.app.settings.SettingsRepository
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.ui.components.BadgeKind
import com.pushblock.app.ui.components.PbBadge
import com.pushblock.app.ui.components.PbCard
import com.pushblock.app.ui.components.PbProgressBar
import com.pushblock.app.ui.components.UsageBarChart
import com.pushblock.app.ui.components.usageBarColor
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbDims
import com.pushblock.app.ui.theme.PbText
import com.pushblock.app.usage.UsageTracker

/** Ce que l'Accueil veut montrer en ouvrant Progrès : la carte correspondante est amenée à l'écran. */
enum class ProgressFocus { SCREEN_TIME, PUSHUPS_DAY, PUSHUPS_WEEK, STREAK, BEST_STREAK }

/**
 * Onglet Progrès (teinte violette) : phrase-résumé, sélecteur Jour / Semaine / Mois, graphique, cartes. Tout est calculé par [ProgressLogic].
 * [focus] : carte à amener à l'écran à l'ouverture (tap d'une tuile de l'Accueil).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProgressScreen(focus: ProgressFocus? = null) {
    val stats by StatsRepository.data.collectAsStateWithLifecycle()
    val usage by UsageTracker.state.collectAsStateWithLifecycle()
    val settings by SettingsRepository.state.collectAsStateWithLifecycle()
    var period by rememberSaveable { mutableStateOf(Period.WEEK) }
    val today = StatsRepository.todayEpoch()
    val thresholds = usage.usage.mapValues { it.value.thresholdMs }
    val screenLimitMs = settings.active.screenLimitMin * 60_000L
    val data = remember(stats, period, today, usage.weekStart, thresholds, screenLimitMs) {
        ProgressLogic.compute(stats, period, today, usage.weekStart, thresholds, screenLimitMs)
    }
    val storedRecord by StreakRecordRepository.record.collectAsStateWithLifecycle()
    val streak = remember(stats, today, thresholds, usage.anyBlocked) { HomeLogic.streak(stats, today, thresholds, usage.anyBlocked) }
    val best = remember(stats, today, thresholds, usage.anyBlocked, storedRecord, streak) {
        HomeLogic.streakRecord(storedRecord, HomeLogic.bestStreak(stats, today, thresholds, usage.anyBlocked), streak)
    }
    val screenCard = remember { BringIntoViewRequester() }
    val pushUpsCard = remember { BringIntoViewRequester() }
    val streakCard = remember { BringIntoViewRequester() }
    LaunchedEffect(focus) {
        when (focus) {
            ProgressFocus.PUSHUPS_DAY -> period = Period.DAY
            ProgressFocus.PUSHUPS_WEEK -> period = Period.WEEK
            else -> Unit
        }
        delay(80) // laisse la période changée se recomposer avant de viser la carte
        when (focus) {
            ProgressFocus.SCREEN_TIME -> screenCard.bringIntoView()
            ProgressFocus.PUSHUPS_DAY, ProgressFocus.PUSHUPS_WEEK -> pushUpsCard.bringIntoView()
            ProgressFocus.STREAK, ProgressFocus.BEST_STREAK -> streakCard.bringIntoView()
            null -> Unit
        }
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = PbDims.ScreenMargin).padding(top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(PbDims.BlockSpacing),
    ) {
        Text(
            "Progrès", style = MaterialTheme.typography.titleLarge, color = PbColors.TextPrimary,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(data.summary.title, style = MaterialTheme.typography.headlineMedium, color = PbColors.TextPrimary)
            if (data.summary.subtitle.isNotEmpty()) Text(data.summary.subtitle, style = PbText.Subtitle, color = PbColors.TextSecondary)
        }
        PeriodSelector(period) { period = it }
        MainChartCard(data)
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ScreenTotalCard(data, Modifier.weight(1f).fillMaxHeight().bringIntoViewRequester(screenCard))
            PushUpsCard(data, Modifier.weight(1f).fillMaxHeight().bringIntoViewRequester(pushUpsCard))
        }
        StreakCard(streak, best, Modifier.bringIntoViewRequester(streakCard))
        data.apps.forEach { AppProgressCard(it, data.period) }
    }
}

/** Sélecteur segmenté Jour / Semaine / Mois : fond #2B2930, segment actif #4A4458 / texte #E8DEF8. */
@Composable
private fun PeriodSelector(selected: Period, onSelect: (Period) -> Unit) {
    val labels = listOf(Period.DAY to "Jour", Period.WEEK to "Semaine", Period.MONTH to "Mois")
    Row(
        Modifier.fillMaxWidth().height(PbDims.PillHeight).clip(RoundedCornerShape(PbDims.PillRadius)).background(PbColors.SegmentTrack).padding(4.dp),
    ) {
        labels.forEach { (p, label) ->
            val active = p == selected
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(PbDims.PillRadius))
                    .background(if (active) PbColors.ProgressSegmentActive else PbColors.SegmentTrack)
                    .clickable(role = Role.Tab) { if (!active) onSelect(p) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label, style = PbText.Label, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active) PbColors.OnProgressSegmentActive else PbColors.TextPrimary,
                )
            }
        }
    }
}

/** Carte principale : temps des applis surveillées, badge de limite et graphique. */
@Composable
private fun MainChartCard(data: ProgressData) {
    val m = data.main
    PbCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(m.caption, style = PbText.Label, color = PbColors.TextSecondary)
                Text(HomeLogic.durationLabel(m.valueMs), style = PbText.BigNumber, color = PbColors.TextPrimary)
            }
            when (m.held) {
                true -> PbBadge("Limite tenue", BadgeKind.SUCCESS)
                false -> PbBadge("Limite dépassée", BadgeKind.ERROR)
                null -> Unit
            }
        }
        UsageBarChart(m.bars, Modifier.fillMaxWidth().padding(top = 24.dp), thin = data.period == Period.MONTH)
    }
}

private fun badgeKind(level: UsageLevel) = when (level) {
    UsageLevel.GREEN -> BadgeKind.SUCCESS
    UsageLevel.YELLOW, UsageLevel.ORANGE -> BadgeKind.WARNING
    UsageLevel.RED -> BadgeKind.ERROR
}

/** « Écran total » : temps de toutes les applis, coloré selon la limite indicative (jamais bloquante). */
@Composable
private fun ScreenTotalCard(data: ProgressData, modifier: Modifier) {
    val s = data.screen
    PbCard(modifier) {
        Text("Écran total", style = PbText.Label, color = PbColors.TextSecondary)
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 4.dp)) {
            Text(HomeLogic.durationLabel(s.valueMs), style = PbText.BigNumber, color = usageBarColor(s.level), maxLines = 1, softWrap = false)
            if (s.perDay) Text(" /j", fontSize = 15.sp, color = PbColors.TextSecondary, modifier = Modifier.padding(bottom = 6.dp), maxLines = 1)
        }
        Box(Modifier.padding(top = 12.dp)) { PbBadge(s.badge, badgeKind(s.level)) }
    }
}

/** Petite carte « Série » : série en cours et record, en jours. */
@Composable
private fun StreakCard(streak: Int, best: Int, modifier: Modifier) {
    PbCard(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.LocalFireDepartment, null, Modifier.size(28.dp), tint = if (streak > 0) PbColors.Flame else PbColors.TextSecondary)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Série", style = PbText.Label, color = PbColors.TextSecondary)
                Text(HomeLogic.streakLine(streak), fontSize = 14.sp, color = PbColors.TextSecondary)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("$streak j", style = PbText.BigNumber, color = PbColors.TextPrimary, maxLines = 1, softWrap = false)
                Text("Record : $best j", fontSize = 13.sp, color = PbColors.TextSecondary, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** « Pompes » : total de la période et évolution vs la période précédente. */
@Composable
private fun PushUpsCard(data: ProgressData, modifier: Modifier) {
    val p = data.pushUps
    PbCard(modifier) {
        Text("Pompes", style = PbText.Label, color = PbColors.TextSecondary)
        Text("${p.total}", style = PbText.BigNumber, color = PbColors.TextPrimary, modifier = Modifier.padding(top = 4.dp))
        p.deltaLabel?.let { label ->
            val kind = when {
                (p.delta ?: 0) > 0 -> BadgeKind.SUCCESS
                (p.delta ?: 0) < 0 -> BadgeKind.WARNING
                else -> BadgeKind.NEUTRAL
            }
            Box(Modifier.padding(top = 12.dp)) { PbBadge(label, kind) }
        }
    }
}

/** Carte d'une appli surveillée : temps (moyenne par jour, ou aujourd'hui) et mini-graphique de la période (barre de progression en vue Jour). */
@Composable
private fun AppProgressCard(app: AppCard, period: Period) {
    PbCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(app.label, style = PbText.Label, color = PbColors.TextPrimary, maxLines = 1)
                Text(if (period == Period.DAY) "aujourd'hui" else "moyenne par jour", fontSize = 13.sp, color = PbColors.TextSecondary)
            }
            Text(HomeLogic.durationLabel(app.valueMs), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = PbColors.TextPrimary, maxLines = 1, softWrap = false)
            Text(" / ${HomeLogic.durationLabel(app.limitMs)}", fontSize = 14.sp, color = PbColors.TextSecondary, maxLines = 1, softWrap = false)
        }
        if (period == Period.DAY) {
            val fraction = if (app.limitMs <= 0L) 1f else app.valueMs.toFloat() / app.limitMs
            PbProgressBar(fraction, usageBarColor(app.level), Modifier.padding(top = 12.dp))
        } else {
            UsageBarChart(app.bars, Modifier.fillMaxWidth().padding(top = 12.dp), height = 52.dp, thin = period == Period.MONTH, compact = true)
        }
    }
}
