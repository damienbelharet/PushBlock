package com.pushblock.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import com.pushblock.app.mouvement.HomeCascade
import com.pushblock.app.ui.theme.PbMotion
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pushblock.app.progress.ConditionState
import com.pushblock.app.progress.ObjectiveDay
import com.pushblock.app.progress.ObjectiveDayState
import com.pushblock.app.progress.WeekObjective
import com.pushblock.app.ui.screen.ConditionIcon
import com.pushblock.app.ui.theme.HealthBody
import com.pushblock.app.ui.theme.PbColors

private val LETTERS = listOf("L", "M", "M", "J", "V", "S", "D")

private fun stateWord(d: ObjectiveDay) = when (d.state) {
    ObjectiveDayState.VALID -> "validé"
    ObjectiveDayState.FAILED -> "raté"
    ObjectiveDayState.TODAY -> "aujourd'hui, en cours"
    ObjectiveDayState.FUTURE -> "à venir"
    ObjectiveDayState.NO_DATA -> "pas de données"
}

/**
 * Sept barres arrondies (12 × 38 dp, écart 5 dp) : validé = bleu de remplissage, raté = rouge, aujourd'hui = contour #333537 (jamais
 * rempli avant minuit), à venir et sans données = gris #333537. [letters] : L M M J V S D dessous, disque #333537 derrière celle du jour.
 */
@Composable
fun ObjectiveBars(objective: WeekObjective, letters: Boolean, modifier: Modifier = Modifier, reveal: Reveal = Reveal.Settled, memoryKey: String? = null) {
    val days = objective.days
    val description = days.mapIndexed { i, d -> "${WeekObjective.WEEKDAYS[i]} : ${stateWord(d)}" }.joinToString(", ")
    Row(modifier.semantics { contentDescription = description }, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        days.forEachIndexed { i, d ->
            Column(Modifier.size(12.dp, if (letters) 38.dp + LetterRow else 38.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val shape = RoundedCornerShape(6.dp)
                val bar = Modifier.size(12.dp, 38.dp).clip(shape)
                // Montée depuis le bas ([PbMotion.BarRise]), une barre après l'autre ([PbMotion.Stagger]) ; « aujourd'hui » (contour), « à venir » et sans données sont posés.
                // Aux apparitions suivantes, seule une barre dont l'état a changé (à venir → validé…) monte ; les autres sont posées.
                val risen = d.state == ObjectiveDayState.VALID || d.state == ObjectiveDayState.FAILED
                val rise = rememberGauge(
                    memoryKey?.let { "$it:$i" }, if (risen) 1f else 0f, 0f,
                    reveal.at(HomeCascade.staggerOffset(i)).p(PbMotion.BarRise, PbMotion.Decelerate), PbMotion.BarRise,
                ).fraction
                when (d.state) {
                    ObjectiveDayState.VALID -> RisingBar(bar, PbColors.AccentBlue, rise)
                    ObjectiveDayState.FAILED -> RisingBar(bar, PbColors.UsageRed, rise)
                    ObjectiveDayState.TODAY -> Box(bar.border(2.dp, PbColors.Track, shape))
                    ObjectiveDayState.FUTURE, ObjectiveDayState.NO_DATA -> Box(bar.background(PbColors.Track))
                }
                if (letters) {
                    val today = !objective.finishedWeek && d.day == objective.today // aujourd'hui, même s'il est déjà raté
                    Box(Modifier.size(12.dp, LetterRow), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.requiredSize(19.dp).then(if (today) Modifier.clip(CircleShape).background(PbColors.Track) else Modifier),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                LETTERS[i], Modifier.wrapContentWidth(unbounded = true), maxLines = 1, softWrap = false,
                                style = TextStyle(
                                    fontFamily = HealthBody, fontSize = 11.3.sp, fontWeight = if (today) FontWeight.Bold else FontWeight.Normal,
                                    color = if (today) PbColors.TextPrimary else PbColors.HealthTextSecondary,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Barre pleine à [rise] (0..1) de sa hauteur, du bas vers le haut ; à 1 : identique au fond plein. */
@Composable
private fun RisingBar(bar: Modifier, color: androidx.compose.ui.graphics.Color, rise: Float) {
    Box(bar) { Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(rise.coerceIn(0f, 1f)).background(color)) }
}

/** Hauteur de la ligne de lettres (celle du disque du jour, 19 dp comme dans le hub). */
private val LetterRow = 19.dp

/** Icône d'état d'une rangée : coche verte / croix rouge / horloge ambre (aujourd'hui > 80 %) ou grise ; anneau terne pour à venir / sans données. */
@Composable
fun ObjectiveDayIcon(d: ObjectiveDay, modifier: Modifier = Modifier) {
    when (d.state) {
        ObjectiveDayState.VALID -> ConditionIcon(ConditionState.OK, modifier)
        ObjectiveDayState.FAILED -> ConditionIcon(ConditionState.FAIL, modifier)
        ObjectiveDayState.TODAY -> ConditionIcon(if (d.warn) ConditionState.WARN else ConditionState.PENDING, modifier)
        ObjectiveDayState.FUTURE, ObjectiveDayState.NO_DATA -> Canvas(modifier.size(20.dp)) {
            drawCircle(PbColors.Track, radius = size.width / 2f - 1.dp.toPx(), center = Offset(size.width / 2f, size.height / 2f), style = Stroke(2.dp.toPx()))
        }
    }
}

/**
 * Rangée d'un jour : même fond (#1E1F20), hauteur (77,7 dp) et coins (28 dp en haut de la première, 28 dp en bas de la dernière, 4 dp
 * ailleurs) que la liste des écrans détail de Progrès ; icône à gauche (20 dp, comme la Série J), libellé 16 sp puis raison 12,3 sp (taille du
 * statut des demi-cartes de la Série J). [onClick] null = non cliquable.
 */
@Composable
fun ObjectiveDayRow(d: ObjectiveDay, first: Boolean, last: Boolean, onClick: (() -> Unit)?) {
    val big = 28.dp; val small = 4.dp
    val shape = RoundedCornerShape(topStart = if (first) big else small, topEnd = if (first) big else small, bottomStart = if (last) big else small, bottomEnd = if (last) big else small)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 77.7.dp).clip(shape).background(PbColors.Card)
            .let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }
            .padding(start = 24.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ObjectiveDayIcon(d)
        Column(Modifier.padding(start = 13.dp)) { // 13 dp entre l'icône et le texte, comme les demi-cartes de la Série J
            Text(d.label, style = TextStyle(fontFamily = HealthBody, fontSize = 16.sp, color = PbColors.TextPrimary), maxLines = 1)
            Text(d.reason, style = TextStyle(fontFamily = HealthBody, fontSize = 12.3.sp, lineHeight = 17.sp, color = PbColors.HealthTextSecondary))
        }
    }
}
