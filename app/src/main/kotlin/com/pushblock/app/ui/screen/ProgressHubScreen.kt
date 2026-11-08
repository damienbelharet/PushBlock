package com.pushblock.app.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.paddingFromBaseline
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pushblock.app.home.StreakRecordRepository
import com.pushblock.app.progress.DaySource
import com.pushblock.app.progress.FakeLimits
import com.pushblock.app.progress.DurationText
import com.pushblock.app.progress.MetricInputs
import com.pushblock.app.progress.MetricKind
import com.pushblock.app.progress.ProgressDebug
import com.pushblock.app.progress.ProgressMetricKey
import com.pushblock.app.progress.ProgressMetrics
import com.pushblock.app.progress.ProgressModel
import com.pushblock.app.progress.Span
import com.pushblock.app.progress.StreakSource
import com.pushblock.app.progress.fmt
import com.pushblock.app.settings.SettingsRepository
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.ui.components.MetricColors
import com.pushblock.app.ui.components.MiniBars
import com.pushblock.app.ui.theme.HealthBig
import com.pushblock.app.ui.theme.HealthBody
import com.pushblock.app.ui.theme.HealthPeriod
import com.pushblock.app.ui.theme.HealthUnit
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.usage.UsageTracker

/**
 * Hub Progrès (clone de l'onglet Fitness de Health, fond plat) : en-tête de l'Accueil, puis « Temps d'écran » (écran total et une carte par
 * appli surveillée) et « Activité » (pompes, série). Chaque carte pleine largeur ouvre l'écran détail de sa métrique.
 */
@Composable
fun ProgressHubScreen(onOpen: (String, Span) -> Unit, onDevTools: () -> Unit) {
    val stats by StatsRepository.data.collectAsStateWithLifecycle()
    val usage by UsageTracker.state.collectAsStateWithLifecycle()
    val settings by SettingsRepository.state.collectAsStateWithLifecycle()
    val fake by ProgressDebug.enabled.collectAsStateWithLifecycle()
    val storedRecord by StreakRecordRepository.record.collectAsStateWithLifecycle()
    val today = StatsRepository.todayEpoch()
    val thresholds = UsageTracker.effectiveThresholds(usage)
    val inputs = remember(stats, fake, today, settings.active.screenLimitMin, settings.active.dailyGoal, thresholds, usage.anyBlocked, storedRecord) {
        MetricInputs(
            ProgressDebug.effective(stats, today, fake, FakeLimits(settings.active.screenLimitMin * 60_000L, thresholds, settings.active.dailyGoal)), today, settings.active.screenLimitMin * 60_000L, settings.active.dailyGoal,
            thresholds, usage.anyBlocked, storedRecord,
        )
    }
    Column(
        Modifier.fillMaxSize().background(PbColors.Background).statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(top = 6.dp, bottom = 24.dp),
    ) {
        Box(Modifier.padding(horizontal = 16.dp)) { TopRow(onDevTools) }
        SectionTitle("Temps d'écran", first = true)
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ProgressMetrics.screenKeys(inputs).forEach { key -> HubCard(key, inputs, Span.DAY, onOpen) }
        }
        SectionTitle("Activité")
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ProgressMetrics.activityKeys.forEach { key -> HubCard(key, inputs, if (key == ProgressMetricKey.STREAK) Span.WEEK else Span.DAY, onOpen) }
        }
    }
}

/** Titre de groupe (style « Cardio fitness » / « Daily activity ») : à 24 dp, ligne de base à 21,3 dp au-dessus de la carte suivante. */
@Composable
private fun SectionTitle(text: String, first: Boolean = false) {
    Text(
        text, Modifier.padding(horizontal = 24.dp).paddingFromBaseline(top = if (first) 44.dp else 34.6.dp, bottom = 20.7.dp),
        style = TextStyle(fontFamily = HealthPeriod, fontSize = 16.6.sp, color = PbColors.TextPrimary), maxLines = 1,
    )
}

private val Primary = PbColors.TextPrimary
private val Secondary = PbColors.HealthTextSecondary

@Composable
private fun HubCard(key: String, inputs: MetricInputs, span: Span, onOpen: (String, Span) -> Unit) {
    val metric = remember(key, inputs) { ProgressMetrics.resolve(key, inputs) }
    val model = remember(metric, inputs.today) { ProgressModel.build(metric.source, Span.WEEK, 0, inputs.today) }
    val colors = MetricColors.of(metric.palette)
    val src = metric.source
    val today = inputs.today
    val hasData = src.firstDay != null && src.firstDay!! <= today
    val value = src.value(today)
    Box(
        // Hauteur de la maquette au minimum ; elle suit le contenu si la phrase du bas passe sur 2 lignes (marge basse de 18 dp comme les cartes à 1 ligne).
        Modifier.fillMaxWidth().heightIn(min = 153.7.dp).clip(RoundedCornerShape(16.dp)).background(PbColors.Card)
            .clickable(role = Role.Button) { onOpen(key, span) },
    ) {
        Text(metric.title, Modifier.padding(start = 16.dp, end = 16.dp + 154.dp + 24.dp).paddingFromBaseline(top = 35.7.dp), style = TextStyle(fontFamily = HealthBody, fontSize = 14.6.sp, color = Primary), maxLines = 1)
        Text(valueText(src, metric.key, value, hasData, inputs), Modifier.padding(start = 16.dp).paddingFromBaseline(top = 91.3.dp), maxLines = 1)
        // Le texte reste à gauche du mini-graphique (le graphique commence à 230 dp du bord gauche de la carte) : retour à la ligne si trop long.
        Text(
            contextLine(src, value, hasData, inputs), Modifier.padding(start = 16.dp, end = 16.dp + 154.dp + 24.dp).paddingFromBaseline(top = 130.3.dp).padding(bottom = 18.dp),
            style = TextStyle(fontFamily = HealthBody, fontSize = 14.6.sp, lineHeight = 19.sp, color = Secondary), maxLines = 2,
        )
        if (hasData) MiniBars(model, colors, Modifier.align(Alignment.TopEnd).padding(top = 69.dp, end = 16.dp))
    }
}

/** Chiffres en grand, unités en petit (durées comme Sleep : « 1h 33min » ; pompes : « 70 pompes » ; série : « 3 j »). */
@Composable
private fun valueText(src: DaySource, key: String, value: Long, hasData: Boolean, inputs: MetricInputs) = buildAnnotatedString {
    val digit = SpanStyle(fontFamily = HealthBig, fontSize = 36.sp, color = Primary)
    val small = SpanStyle(fontFamily = HealthBig, fontSize = 25.4.sp, color = Primary)
    val unit = SpanStyle(fontFamily = HealthUnit, fontSize = 16.sp, color = Primary)
    when {
        !hasData -> withStyle(digit) { append("Pas de données") }
        src.kind == MetricKind.DURATION -> src.parts(value).forEach { withStyle(if (it.big) digit else small) { append(it.text) } }
        src.kind == MetricKind.YES_NO -> { withStyle(digit) { append("${inputs.streak}") }; withStyle(unit) { append(" j") } }
        else -> { withStyle(digit) { append(fmt(value)) }; withStyle(unit) { append(" pompes") } }
    }
}

/** « Aujourd'hui · 45 min restantes », « … limite dépassée de 12 min », « … encore 120 pompes », « Record : 5 j ». */
private fun contextLine(src: DaySource, value: Long, hasData: Boolean, inputs: MetricInputs): String {
    if (src.kind == MetricKind.YES_NO) return "Record : ${inputs.record} j"
    if (!hasData) return "Aujourd'hui"
    val goal = src.goal(inputs.today)
    if (goal <= 0) return "Aujourd'hui"
    return when (src.kind) {
        MetricKind.DURATION ->
            if (value < goal) "Aujourd'hui · ${DurationText.plain(goal - value)} restantes" else "Aujourd'hui · limite dépassée de ${DurationText.plain(value - goal)}"
        else ->
            if (value >= goal) "Aujourd'hui · objectif atteint" else "Aujourd'hui · encore ${fmt(goal - value)} pompe${if (goal - value > 1) "s" else ""}"
    }
}
