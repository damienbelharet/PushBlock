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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pushblock.app.progress.HubPart
import com.pushblock.app.progress.HubStyle
import com.pushblock.app.progress.HubValue
import com.pushblock.app.ui.components.Appearance
import com.pushblock.app.ui.components.ProvideAppearance
import com.pushblock.app.ui.components.Reveal
import com.pushblock.app.ui.components.StableText
import com.pushblock.app.ui.components.rememberGauge
import com.pushblock.app.ui.components.revealCard
import com.pushblock.app.ui.theme.PbMotion
import com.pushblock.app.ui.theme.TNUM
import kotlin.math.roundToInt
import com.pushblock.app.progress.DaySource
import com.pushblock.app.progress.FakeLimits
import com.pushblock.app.progress.DurationText
import com.pushblock.app.text.pompes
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
import com.pushblock.app.time.ClockState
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
fun ProgressHubScreen(onOpen: (String, Span) -> Unit, onDevTools: () -> Unit, session: HomeSessionViewModel = viewModel()) {
    val stats by StatsRepository.data.collectAsStateWithLifecycle()
    val usage by UsageTracker.state.collectAsStateWithLifecycle()
    val settings by SettingsRepository.state.collectAsStateWithLifecycle()
    val fake by ProgressDebug.enabled.collectAsStateWithLifecycle()
    val storedRecord by StreakRecordRepository.record.collectAsStateWithLifecycle()
    // Jour de confiance, en flux ; avant le premier avancement de l'horloge, rien à afficher (l'apparition attend).
    val today = ClockState.today.collectAsStateWithLifecycle().value ?: return
    val zone = ClockState.zone() ?: return
    val thresholds = UsageTracker.effectiveThresholds(usage, today)
    val inputs = remember(stats, fake, today, zone, settings.active.screenLimitMin, settings.active.dailyGoal, thresholds, usage.anyBlocked, storedRecord) {
        MetricInputs(
            ProgressDebug.effective(stats, today, fake, FakeLimits(settings.active.screenLimitMin * 60_000L, thresholds, settings.active.dailyGoal)), today, settings.active.screenLimitMin * 60_000L, settings.active.dailyGoal,
            thresholds, usage.anyBlocked, storedRecord, zone,
        )
    }
    // Apparition du hub (docs/PLAN_mouvement.md §23) : UNE cascade par session (même mécanisme que l'Accueil, exemplaire distinct dans le même ViewModel de session) ;
    // onglet aller-retour et retour d'un détail ne la rejouent pas. « LEVEL UP ! » retient tout ce qui va s'animer au début de l'entrée.
    ProvideAppearance(session.progressAppearance, session, rememberLevelUpHold()) { appearance ->
        ProgressHubBody(inputs, appearance, onOpen, onDevTools)
    }
}

/** Contenu du hub (sans état d'écran : les captures et les tests l'appellent avec une apparition donnée). */
@Composable
internal fun ProgressHubBody(inputs: MetricInputs, appearance: Appearance, onOpen: (String, Span) -> Unit, onDevTools: () -> Unit) {
    Box(Modifier.fillMaxSize().onGloballyPositioned { appearance.viewport = it.boundsInWindow() }) {
        Column(
            Modifier.fillMaxSize().background(PbColors.Background).statusBarsPadding().verticalScroll(rememberScrollState())
                .padding(top = 6.dp, bottom = 24.dp),
        ) {
            Box(Modifier.padding(horizontal = 16.dp)) { TopRow(onDevTools) }
            SectionTitle("Temps d'écran", first = true)
            val screenKeys = ProgressMetrics.screenKeys(inputs)
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                screenKeys.forEachIndexed { i, key -> HubCard(key, inputs, Span.DAY, onOpen, appearance, i) }
            }
            SectionTitle("Activité")
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ProgressMetrics.activityKeys.forEachIndexed { i, key ->
                    HubCard(key, inputs, if (key == ProgressMetricKey.STREAK) Span.WEEK else Span.DAY, onOpen, appearance, screenKeys.size + i)
                }
            }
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
private fun HubCard(key: String, inputs: MetricInputs, span: Span, onOpen: (String, Span) -> Unit, appearance: Appearance, index: Int) {
    val metric = remember(key, inputs) { ProgressMetrics.resolve(key, inputs) }
    // Cascade de cartes (retard [HomeCascade.cardDelay] par rang) ; la carte part quand elle est visible à ≥ 50 % de la zone défilante, une seule fois par session.
    val reveal = appearance.reveal(index)
    val memoryKey = "${HomeSessionViewModel.PROGRESS}${metric.key}"
    val model = remember(metric, inputs.today) { ProgressModel.build(metric.source, Span.WEEK, 0, inputs.today) }
    val colors = MetricColors.of(metric.palette)
    val src = metric.source
    val today = inputs.today
    val hasData = src.firstDay != null && src.firstDay!! <= today
    val value = src.value(today)
    Box(
        // Hauteur de la maquette au minimum ; elle suit le contenu si la phrase du bas passe sur 2 lignes (marge basse de 18 dp comme les cartes à 1 ligne).
        Modifier.fillMaxWidth().revealCard(index, index).heightIn(min = 153.7.dp).clip(RoundedCornerShape(16.dp)).background(PbColors.Card)
            .clickable(role = Role.Button) { onOpen(key, span) },
    ) {
        Text(metric.title, Modifier.padding(start = 16.dp, end = 16.dp + 154.dp + 24.dp).paddingFromBaseline(top = 35.7.dp), style = TextStyle(fontFamily = HealthBody, fontSize = 14.6.sp, color = Primary), maxLines = 1)
        HubValueText(HubValue.of(src, value, hasData, inputs.streak), reveal, "$memoryKey/value", Modifier.padding(start = 16.dp).paddingFromBaseline(top = 91.3.dp))
        // Le texte reste à gauche du mini-graphique (le graphique commence à 230 dp du bord gauche de la carte) : retour à la ligne si trop long.
        Text(
            contextLine(src, value, hasData, inputs), Modifier.padding(start = 16.dp, end = 16.dp + 154.dp + 24.dp).paddingFromBaseline(top = 130.3.dp).padding(bottom = 18.dp),
            style = TextStyle(fontFamily = HealthBody, fontSize = 14.6.sp, lineHeight = 19.sp, color = Secondary), maxLines = 2,
        )
        if (hasData) MiniBars(model, colors, Modifier.align(Alignment.TopEnd).padding(top = 69.dp, end = 16.dp).testTag("hub_minibars"), reveal = reveal, memoryKey = memoryKey)
    }
}

/**
 * Valeur de la carte : chiffres en grand, unités en petit (durées « 1 h 33 min » : format unique de `HomeLogic.durationLabel` ; pompes « 70 pompes » ; série « 3 j »).
 * Elle défile de 0 à la valeur ([PbMotion.CountUp], même avancement que les barres de la carte) ; une valeur qui change écran visible glisse de l'ancienne à la nouvelle.
 * La mise en page est calculée sur le texte FINAL ([StableText]) : aucune largeur ne bouge pendant le défilement. Chiffres en `tnum`.
 */
@Composable
private fun HubValueText(value: HubValue, reveal: Reveal, key: String, modifier: Modifier) {
    val shown = rememberGauge(key, 0f, value.number.toFloat(), reveal.p(PbMotion.CountUp, PbMotion.Decelerate), PbMotion.CountUp, followDirect = false)
    StableText(hubText(value.parts(shown.number.roundToInt())), hubText(value.parts()), modifier)
}

private val HubDigit = SpanStyle(fontFamily = HealthBig, fontSize = 36.sp, color = Primary, fontFeatureSettings = TNUM)
private val HubSmall = SpanStyle(fontFamily = HealthBig, fontSize = 25.4.sp, color = Primary, fontFeatureSettings = TNUM)
private val HubUnit = SpanStyle(fontFamily = HealthUnit, fontSize = 16.sp, color = Primary)

private fun hubText(parts: List<HubPart>) = buildAnnotatedString {
    parts.forEach { withStyle(when (it.style) { HubStyle.DIGIT -> HubDigit; HubStyle.SMALL -> HubSmall; HubStyle.UNIT -> HubUnit }) { append(it.text) } }
}

/** « Aujourd'hui · 45 min restantes », « … limite dépassée de 12 min », « … encore 120 pompes », « Record : 5 j ». */
private fun contextLine(src: DaySource, value: Long, hasData: Boolean, inputs: MetricInputs): String {
    if (src.kind == MetricKind.YES_NO) return "Record : ${inputs.record} j"
    if (!hasData) return "Aujourd'hui"
    val goal = src.goal(inputs.today)
    if (goal <= 0) return "Aujourd'hui"
    return when (src.kind) {
        MetricKind.DURATION ->
            if (value < goal) "Aujourd'hui · ${DurationText.plain(goal - value)} restantes" else "Aujourd'hui · ${DurationText.overLimit(value - goal).replaceFirstChar { it.lowercase() }}"
        else ->
            if (value >= goal) "Aujourd'hui · objectif atteint" else "Aujourd'hui · encore ${fmt(goal - value)} ${pompes(goal - value)}"
    }
}
