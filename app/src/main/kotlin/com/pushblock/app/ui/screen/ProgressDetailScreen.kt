package com.pushblock.app.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.paddingFromBaseline
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pushblock.app.home.StreakRecordRepository
import com.pushblock.app.progress.FakeLimits
import com.pushblock.app.progress.MetricInputs
import com.pushblock.app.progress.ProgressMetricKey
import com.pushblock.app.progress.ProgressRoute
import com.pushblock.app.progress.ProgressMetrics
import com.pushblock.app.ui.components.MetricIcons
import com.pushblock.app.usage.UsageTracker
import com.pushblock.app.xp.AppEligibility
import com.pushblock.app.progress.ConditionModel
import com.pushblock.app.progress.ConditionState
import com.pushblock.app.progress.DetailModel
import com.pushblock.app.progress.ProgressDebug
import com.pushblock.app.progress.ProgressModel
import com.pushblock.app.progress.RowModel
import com.pushblock.app.progress.Span
import com.pushblock.app.progress.TextPart
import com.pushblock.app.settings.SettingsRepository
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.time.ClockState
import com.pushblock.app.ui.components.AppIcon
import com.pushblock.app.ui.components.GaugeDims
import com.pushblock.app.ui.components.MetricColors
import com.pushblock.app.ui.components.ProgressChart
import com.pushblock.app.ui.components.ProgressGauge
import com.pushblock.app.ui.theme.HealthBody
import com.pushblock.app.ui.theme.HealthBig
import com.pushblock.app.ui.theme.HealthListValue
import com.pushblock.app.ui.theme.HealthPeriod
import com.pushblock.app.ui.theme.HealthUnit
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.ui.theme.PbMotion
import com.pushblock.app.ui.theme.TNUM
import com.pushblock.app.ui.components.DetailMotion
import com.pushblock.app.ui.components.StableText
import com.pushblock.app.ui.components.rememberDetailAppearance
import com.pushblock.app.ui.components.rememberGauge
import androidx.compose.runtime.key
import kotlin.math.roundToLong

/**
 * Écran détail d'une métrique (clone d'Energy Burned) : sélecteur J S M 3M A, ligne période, chiffre + phrase (+ jauge en J),
 * graphique et liste. Tout le calcul est dans [ProgressModel] ; ici, mise en page à positions mesurées sur docs/ref/progress.
 */
@Composable
fun ProgressDetailScreen(
    metricKey: String, initialSpan: Span, initialOffset: Int, onBack: () -> Unit,
    /** Ouvre un autre détail : (cible, état courant à conserver pour le retour). */
    onOpenMetric: (ProgressRoute, ProgressRoute) -> Unit = { _, _ -> },
    /** Retour sur un détail déjà ouvert (depuis un autre détail de la pile) : tout est posé, rien ne rejoue. Faux à chaque OUVERTURE : tout part de 0. */
    settled: Boolean = false,
) {
    val stats by StatsRepository.data.collectAsStateWithLifecycle()
    val settings by SettingsRepository.state.collectAsStateWithLifecycle()
    val fake by ProgressDebug.enabled.collectAsStateWithLifecycle()
    var span by rememberSaveable { mutableStateOf(initialSpan) }
    var offset by rememberSaveable { mutableIntStateOf(initialOffset) }
    // Jour de confiance, en flux ; avant le premier avancement de l'horloge, rien à afficher.
    val today = ClockState.today.collectAsStateWithLifecycle().value ?: return
    val zone = ClockState.zone() ?: return
    val limitMs = settings.active.screenLimitMin * 60_000L
    val usage by UsageTracker.state.collectAsStateWithLifecycle()
    val storedRecord by StreakRecordRepository.record.collectAsStateWithLifecycle()
    val thresholds = UsageTracker.effectiveThresholds(usage, today)
    val goal = settings.active.dailyGoal
    val data = remember(stats, today, fake, limitMs, thresholds, goal) { ProgressDebug.effective(stats, today, fake, FakeLimits(limitMs, thresholds, goal)) }
    val metric = remember(data, today, zone, limitMs, metricKey, thresholds, usage.anyBlocked, storedRecord, goal) {
        ProgressMetrics.resolve(metricKey, MetricInputs(data, today, limitMs, goal, thresholds, usage.anyBlocked, storedRecord, zone))
    }
    val title = metric.title
    val source = metric.source
    val colors = MetricColors.of(metric.palette)
    val icon: @Composable (Color) -> Unit = if (metric.key.startsWith(ProgressMetricKey.APP_PREFIX)) {
        { tint -> AppIcon(metric.key.removePrefix(ProgressMetricKey.APP_PREFIX), tint) }
    } else {
        { tint -> Icon(MetricIcons.of(metric.palette), null, Modifier.size(GaugeDims.Icon), tint = tint) }
    }
    val model = remember(source, span, offset, today) { ProgressModel.build(source, span, offset, today) }
    // Série visible mais sans XP : aucune appli surveillée n'est éligible (docs/PLAN_parcours.md §1bis-B). Discret, jamais moralisateur.
    val note = if (metricKey == ProgressMetricKey.STREAK && AppEligibility.eligibleAmong(usage.usage.keys).isEmpty()) {
        "Aucune appli surveillée ne rapporte d'XP de jour validé."
    } else null
    // Mouvement (docs/PLAN_mouvement.md §24) : l'ouverture part de 0 (sauf retour sur un détail déjà ouvert : posé) ; le graphique REPART de 0 à chaque changement de période
    // (J S M 3M A, ‹ ›, retour au présent) : [epoch] compte les changements, chaque appui relance sans file d'attente ; l'arc et le grand nombre, eux, glissent.
    var epoch by remember { mutableIntStateOf(0) }
    val motion = DetailMotion(
        open = rememberDetailAppearance(Unit, play = !settled).reveal(0),
        chart = rememberDetailAppearance(epoch, play = !settled || epoch > 0).reveal(0),
        epoch = epoch,
    )
    ProgressDetailContent(
        title, model, colors, icon, span, note = note,
        onSpan = { if (it != span) { span = it; offset = 0; epoch++ } },
        onPrev = { if (model.canPrev) { offset += 1; epoch++ } }, onNext = { if (model.canNext) { offset -= 1; epoch++ } },
        onReset = { if (offset != 0) { offset = 0; epoch++ } },
        onBack = onBack,
        onOpenCondition = { key -> onOpenMetric(ProgressRoute(key, Span.DAY, offset), ProgressRoute(metricKey, span, offset, played = true)) },
        motion = motion,
    )
}

private val Primary = PbColors.TextPrimary
private val Secondary = PbColors.HealthTextSecondary
private fun body(size: Float, color: Color = Secondary) = TextStyle(fontFamily = HealthBody, fontSize = size.sp, color = color)
private fun period(size: Float) = TextStyle(fontFamily = HealthPeriod, fontSize = size.sp, color = Primary)
private fun body(size: Int, color: Color = Secondary) = body(size.toFloat(), color)

/** Partie sans état de l'écran (aperçus et tests visuels). */
@Composable
fun ProgressDetailContent(
    title: String, model: DetailModel, colors: MetricColors, icon: @Composable (Color) -> Unit, span: Span,
    onSpan: (Span) -> Unit, onPrev: () -> Unit, onNext: () -> Unit, onReset: () -> Unit, onBack: () -> Unit,
    onOpenCondition: (String) -> Unit = {},
    /** Ligne secondaire sous la phrase d'accompagnement (null = rien). */
    note: String? = null,
    /** Mouvement : par défaut tout est posé à l'état final (aperçus, tests). */
    motion: DetailMotion = DetailMotion.Settled,
) {
    Column(Modifier.fillMaxSize().background(PbColors.Background).statusBarsPadding()) {
        // En-tête : flèche (glyphe à x = 20 dp) + titre à 56,5 dp ; ligne de base du titre à 40 dp du haut de la barre de 64 dp.
        Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 4.dp), verticalAlignment = Alignment.Top) {
            Box(
                Modifier.padding(top = 8.dp).size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour", Modifier.size(24.dp), tint = Primary) }
            Text(title, Modifier.padding(start = 4.5.dp).paddingFromBaseline(top = 40.dp), style = body(19.4f, Primary), maxLines = 1)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Spacer(Modifier.height(4.dp))
            SpanSelector(span, onSpan, Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(12.dp))
            PeriodRow(model, onPrev, onNext, onReset)

            // Arc et grand nombre : UN seul avancement (0 → valeur à l'ouverture ; de l'ancienne à la nouvelle valeur quand la période change ou que la donnée change). Le texte
            // final fixe la mise en page ([StableText]) et la lecture TalkBack : jamais l'image courante.
            val arcTarget = model.gauge?.coerceIn(0f, 1f) ?: 0f
            val shown = rememberGauge(
                null, arcTarget, model.bigNumber.toFloat(),
                motion.open.p(if (model.gauge != null) PbMotion.GaugeFill else PbMotion.CountUp, PbMotion.Decelerate),
                if (model.gauge != null) PbMotion.GaugeFill else PbMotion.CountUp, followDirect = false,
            )
            Box(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth()) {
                    if (model.hasData) {
                        StableText(
                            bigNumber(model.bigPartsAt(shown.number.roundToLong()), model.unitText), bigNumber(model.bigParts, model.unitText),
                            Modifier.padding(horizontal = 24.dp).paddingFromBaseline(top = 68.dp, bottom = 12.dp).testTag("progress_big"),
                        )
                    } else {
                        Text(noData(), Modifier.padding(horizontal = 24.dp).paddingFromBaseline(top = 68.dp, bottom = 12.dp), maxLines = 1)
                    }
                    Text(
                        model.coaching, style = body(14.6f).copy(lineHeight = 21.sp),
                        modifier = Modifier.padding(start = 24.dp, end = if (model.gauge != null) 24.dp + GaugeDims.Diameter + 18.dp else 24.dp)
                            .paddingFromBaseline(top = 24.6.dp, bottom = 13.3.dp),
                    )
                    note?.let {
                        Text(
                            it, style = body(13.5f).copy(lineHeight = 19.sp), modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp).testTag("progress_note"),
                        )
                    }
                }
                if (model.gauge != null) {
                    ProgressGauge(shown.fraction, colors, Modifier.align(Alignment.TopEnd).padding(top = 41.dp, end = 18.3.dp).testTag("progress_gauge"), icon)
                }
            }

            if (model.conditions.isNotEmpty()) {
                // Jours oui/non, vue J : pas de graphique, « Ce qui compte aujourd'hui » et une demi-carte par condition (health_sleep_j).
                Text(
                    model.conditionsTitle.orEmpty(), Modifier.padding(horizontal = 24.dp).paddingFromBaseline(top = 27.7.dp, bottom = 21.dp),
                    style = TextStyle(fontFamily = HealthPeriod, fontSize = 16.6.sp, color = Primary), maxLines = 1,
                )
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    model.conditions.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            pair.forEach { c -> ConditionCard(c, Modifier.weight(1f).fillMaxHeight(), onOpenCondition) }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            } else if (model.hourlyMissing) {
                Box(Modifier.fillMaxWidth().height(com.pushblock.app.ui.components.ChartDims.TotalHeight), contentAlignment = Alignment.Center) {
                    Text("Pas de détail horaire pour ce jour", style = body(16))
                }
            } else {
                // Un nouvel exemplaire à chaque changement de période : les barres repartent de 0 (clé = compteur de périodes).
                key(motion.epoch) { ProgressChart(model, colors, Modifier.testTag("progress_chart"), reveal = motion.chart) }
            }

            if (model.rows.isNotEmpty()) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                    Text(model.listTitle.orEmpty(), Modifier.align(Alignment.TopStart).paddingFromBaseline(top = 62.3.dp, bottom = 22.dp), style = period(22f), maxLines = 1)
                    model.listHeader?.let {
                        Text(it, Modifier.align(Alignment.TopEnd).paddingFromBaseline(top = 62.3.dp, bottom = 22.dp), style = TextStyle(fontFamily = HealthUnit, fontSize = 16.sp, color = Primary), maxLines = 1)
                    }
                }
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    model.rows.forEachIndexed { i, r -> ListRow(r, i == 0, i == model.rows.lastIndex) }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Sélecteur J S M 3M A : 40 dp, segments de 81,5 dp, écart de 2 dp ; actif en pilule pleine, inactifs à coins de 8 dp (20 dp aux extrémités). */
@Composable
private fun SpanSelector(selected: Span, onSelect: (Span) -> Unit, modifier: Modifier = Modifier) {
    val items = listOf(Span.DAY to "J", Span.WEEK to "S", Span.MONTH to "M", Span.QUARTER to "3M", Span.YEAR to "A")
    Row(modifier.fillMaxWidth().height(40.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        items.forEachIndexed { i, (s, label) ->
            val active = s == selected
            val outer = 20.dp; val inner = 8.dp
            val shape = if (active) RoundedCornerShape(outer) else RoundedCornerShape(
                topStart = if (i == 0) outer else inner, bottomStart = if (i == 0) outer else inner,
                topEnd = if (i == items.lastIndex) outer else inner, bottomEnd = if (i == items.lastIndex) outer else inner,
            )
            Box(
                Modifier.weight(1f).height(40.dp).clip(shape).background(if (active) PbColors.HealthTabActive else PbColors.Card)
                    .clickable(role = Role.Tab) { onSelect(s) },
                contentAlignment = Alignment.Center,
            ) { Text(label, style = body(14, if (active) PbColors.OnHealthTabActive else Secondary)) }
        }
    }
}

/** Ligne période (40 dp, ligne de base du texte à 28,3 dp) + boutons ‹ › ↺ de 32 × 40 dp espacés de 16 dp, bord droit à 24 dp. */
@Composable
private fun PeriodRow(model: DetailModel, onPrev: () -> Unit, onNext: () -> Unit, onReset: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.Top) {
        Text(model.periodLabel, Modifier.weight(1f).paddingFromBaseline(top = 28.3.dp), style = period(22f), maxLines = 1)
        NavButton(Icons.Filled.ChevronLeft, "Période précédente", model.canPrev, onPrev)
        Spacer(Modifier.width(16.dp))
        NavButton(Icons.Filled.ChevronRight, "Période suivante", model.canNext, onNext)
        Spacer(Modifier.width(16.dp))
        NavButton(Icons.Filled.History, "Revenir à la période en cours", model.offset != 0, onReset)
    }
}

@Composable
private fun NavButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(32.dp, 40.dp).clip(RoundedCornerShape(16.dp)).background(PbColors.Card)
            .then(if (enabled) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(24.dp), tint = if (enabled) Secondary else PbColors.HealthIconDisabled) }
}

/** « 7h 45min » : chiffres 45 sp, unités h / min de la même police à 70 % (Sleep de Health), suivi de [unitText] (« sur 3h », « par jour (moy.) ») en gras 16 sp. */
@Composable
private fun bigNumber(parts: List<TextPart>, unitText: String) = buildAnnotatedString {
    // Chiffres en `tnum` : la largeur ne change pas pendant le défilement.
    val digit = SpanStyle(fontFamily = HealthBig, fontSize = 45.sp, color = Primary, fontFeatureSettings = TNUM)
    val small = SpanStyle(fontFamily = HealthBig, fontSize = 31.5.sp, color = Primary, fontFeatureSettings = TNUM)
    val unit = SpanStyle(fontFamily = HealthUnit, fontSize = 16.sp, color = Primary)
    parts.forEach { withStyle(if (it.big) digit else small) { append(it.text) } }
    if (unitText.isNotEmpty()) withStyle(unit) { append(unitText) }
}

@Composable
private fun noData() = buildAnnotatedString {
    withStyle(SpanStyle(fontFamily = HealthBig, fontSize = 45.sp, color = Primary)) { append("Pas de données") }
}

/**
 * Rangée de liste : 77,7 dp (108,7 dp avec seconde ligne, comme Sleep de Health : ligne de base de la valeur à 48,7 dp, de la seconde
 * ligne à 86,7 dp) ; 1re rangée coins hauts de 28 dp, dernière coins bas de 28 dp, autres coins de 4 dp ; sceau vert de 17 dp.
 */
@Composable
private fun ListRow(row: RowModel, first: Boolean, last: Boolean) {
    val big = 28.dp; val small = 4.dp
    val shape = RoundedCornerShape(topStart = if (first) big else small, topEnd = if (first) big else small, bottomStart = if (last) big else small, bottomEnd = if (last) big else small)
    val value = if (!row.hasData) buildAnnotatedString { withStyle(SpanStyle(fontFamily = HealthBody, fontSize = 16.sp, color = Secondary)) { append("Pas de données") } }
    else buildAnnotatedString {
        row.parts.forEach {
            withStyle(if (it.big) SpanStyle(fontFamily = HealthListValue, fontSize = 27.sp, color = Primary) else SpanStyle(fontFamily = HealthListValue, fontSize = 19.sp, color = Primary)) { append(it.text) }
        }
    }
    val seal: @Composable () -> Unit = {
        if (row.reached) {
            com.pushblock.app.ui.components.SealBadge(17.dp, PbColors.ListSeal, PbColors.ListSealCheck)
            Spacer(Modifier.width(8.dp))
        }
    }
    if (row.subtitle == null) {
        Row(
            Modifier.fillMaxWidth().height(77.7.dp).clip(shape).background(PbColors.Card).padding(start = 24.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(row.label, Modifier.weight(1f), style = body(16, Primary), maxLines = 1)
            seal()
            Text(value, maxLines = 1)
        }
    } else {
        Box(Modifier.fillMaxWidth().height(108.7.dp).clip(shape).background(PbColors.Card).padding(start = 24.dp, end = 16.dp)) {
            Text(row.label, Modifier.align(Alignment.TopStart).paddingFromBaseline(top = 48.7.dp), style = body(16, Primary), maxLines = 1)
            Row(Modifier.align(Alignment.TopEnd), verticalAlignment = Alignment.Top) {
                if (row.reached) {
                    com.pushblock.app.ui.components.SealBadge(17.dp, PbColors.ListSeal, PbColors.ListSealCheck, Modifier.padding(top = 30.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(value, Modifier.paddingFromBaseline(top = 48.7.dp), maxLines = 1)
            }
            Text(row.subtitle, Modifier.align(Alignment.TopEnd).paddingFromBaseline(top = 85.4.dp), style = body(16), maxLines = 1)
        }
    }
}

/** Icône d'une condition : disque plein (vert OK, ambre à plus de 80 % de la limite, rouge raté) et symbole découpé (coche, horloge, croix). */
@Composable
internal fun ConditionIcon(state: ConditionState, modifier: Modifier = Modifier) {
    val fill = when (state) {
        ConditionState.OK -> PbColors.ListSeal; ConditionState.WARN -> Color(0xFFFED68E); ConditionState.FAIL -> PbColors.UsageRed
        ConditionState.PENDING -> PbColors.HealthTextSecondary
    }
    Canvas(modifier.size(20.dp)) {
        drawCircle(fill)
        val c = size.width / 2f; val u = size.width
        val st = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val p = Path()
        when (state) {
            ConditionState.OK -> { p.moveTo(c - 0.25f * u, c + 0.0f * u); p.lineTo(c - 0.07f * u, c + 0.19f * u); p.lineTo(c + 0.26f * u, c - 0.18f * u) }
            ConditionState.WARN, ConditionState.PENDING -> { p.moveTo(c, c - 0.28f * u); p.lineTo(c, c); p.lineTo(c + 0.2f * u, c + 0.12f * u) }
            ConditionState.FAIL -> { p.moveTo(c - 0.2f * u, c - 0.2f * u); p.lineTo(c + 0.2f * u, c + 0.2f * u); p.moveTo(c + 0.2f * u, c - 0.2f * u); p.lineTo(c - 0.2f * u, c + 0.2f * u) }
        }
        drawPath(p, PbColors.Card, style = st)
    }
}

/**
 * Demi-carte de condition (clone de « What impacted your score? », health_sleep_j) : 202 dp de large, 107 dp de haut au moins, rayon 19,3 dp,
 * icône de 20 dp à 18 dp du bord, texte à 52 dp ; titre 16 sp, statut 13 sp gris.
 */
@Composable
private fun ConditionCard(c: ConditionModel, modifier: Modifier, onOpen: (String) -> Unit) {
    Row(
        modifier.heightIn(min = 107.dp).clip(RoundedCornerShape(19.3.dp)).background(PbColors.Card).clickable(role = Role.Button) { onOpen(c.metricKey) }
            .padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ConditionIcon(c.state)
        Column(Modifier.padding(start = 13.dp, top = 2.6.dp)) {
            Text(c.name, style = TextStyle(fontFamily = HealthPeriod, fontSize = 15.sp, lineHeight = 21.sp, color = Primary))
            Text(c.status, Modifier.offset(y = (-2.7).dp), style = TextStyle(fontFamily = HealthBody, fontSize = 12.3.sp, lineHeight = 17.sp, color = Secondary))
        }
    }
}

// --- Aperçus : @Preview(fontScale) à 1,0 seulement pour vérifier que rien ne casse ; la référence de vérité est la capture du téléphone à 1,3.
@Composable
private fun PreviewScreen(span: Span) {
    val today = 20_400L // jour fixe (aperçu)
    val data = ProgressDebug.fake(today, FakeLimits(3 * 3_600_000L, emptyMap(), 150))
    val model = ProgressModel.build(com.pushblock.app.progress.ScreenTotalSource(data, today, 3 * 3_600_000L), span, 0, today)
    PushBlockTheme { ProgressDetailContent("Temps d'écran total", model, MetricColors.Screen, { Icon(Icons.Filled.PhoneAndroid, null, tint = it) }, span, {}, {}, {}, {}, {}) }
}

@Preview(widthDp = 448, heightDp = 997, fontScale = 1f) @Composable private fun PreviewDay10() = PreviewScreen(Span.DAY)
@Preview(widthDp = 448, heightDp = 997, fontScale = 1.3f) @Composable private fun PreviewDay13() = PreviewScreen(Span.DAY)
@Preview(widthDp = 448, heightDp = 997, fontScale = 1f) @Composable private fun PreviewWeek10() = PreviewScreen(Span.WEEK)
@Preview(widthDp = 448, heightDp = 997, fontScale = 1.3f) @Composable private fun PreviewWeek13() = PreviewScreen(Span.WEEK)
@Preview(widthDp = 448, heightDp = 997, fontScale = 1.3f) @Composable private fun PreviewMonth13() = PreviewScreen(Span.MONTH)
@Preview(widthDp = 448, heightDp = 997, fontScale = 1.3f) @Composable private fun PreviewQuarter13() = PreviewScreen(Span.QUARTER)
@Preview(widthDp = 448, heightDp = 997, fontScale = 1.3f) @Composable private fun PreviewYear13() = PreviewScreen(Span.YEAR)
