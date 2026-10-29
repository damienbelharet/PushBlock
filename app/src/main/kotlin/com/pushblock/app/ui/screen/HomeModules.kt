package com.pushblock.app.ui.screen

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pushblock.app.home.AppRow
import com.pushblock.app.home.GoalKind
import com.pushblock.app.home.HomeLogic
import com.pushblock.app.home.LevelProgress
import com.pushblock.app.home.WeeklyGoal
import com.pushblock.app.ui.components.CookieShape
import com.pushblock.app.ui.components.ModuleDims
import com.pushblock.app.ui.components.ModuleTile
import com.pushblock.app.ui.components.PageIndicator
import com.pushblock.app.ui.components.PushUpRing
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbDims
import com.pushblock.app.ui.theme.PbTiles

/** Chiffres affichés par les modules de l'Accueil (tout est calculé par de la logique pure avant l'affichage). */
data class ModulesData(
    val pushUpsToday: Int,
    val dailyGoal: Int,
    val screenTodayMs: Long,
    /** Appli surveillée la plus proche de sa limite (null = aucune appli). */
    val closestApp: AppRow?,
    val jokersLeft: Int,
    val streak: Int,
    val level: LevelProgress,
    val challengesToday: Int,
    val weekPushUps: Int,
    val weekAverageScreenMs: Long,
    val bestStreak: Int,
)

/** Module principal : carrousel de 2 pages (anneau + 3 tuiles, puis grille 2 × 3) et indicateur de pages. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeModules(d: ModulesData) {
    val pager = rememberPagerState { 2 }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(pager, Modifier.fillMaxWidth().height(ModuleDims.ModuleHeight), verticalAlignment = Alignment.CenterVertically) { page ->
            if (page == 0) MainPage(d) else GridPage(d)
        }
        PageIndicator(2, pager.currentPage)
    }
}

@Composable
private fun MainPage(d: ModulesData) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PushUpRing(d.pushUpsToday, d.dailyGoal)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ModuleDims.TileGap)) {
            ModuleTile(PbTiles.Purple, Icons.Filled.PhoneAndroid, HomeLogic.durationLabel(d.screenTodayMs), "Écran du jour", valueFirst = true, cookieBadge = true)
            d.closestApp?.let { app ->
                val t = HomeLogic.appTile(app)
                ModuleTile(PbTiles.Teal, Icons.Filled.HourglassTop, t.value, t.label, gauge = t.gauge)
            }
            ModuleTile(PbTiles.Gray, Icons.Filled.Style, HomeLogic.jokersLabel(d.jokersLeft), "Jokers")
        }
    }
}

/** Page 2 : grille de 2 colonnes × 3 lignes (voisines de couleurs différentes). */
@Composable
private fun GridPage(d: ModulesData) {
    val weekGoal = d.dailyGoal * 7
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ModuleDims.TileGap)) {
        Row(horizontalArrangement = Arrangement.spacedBy(ModuleDims.TileGap)) {
            ModuleTile(PbTiles.Amber, Icons.Filled.LocalFireDepartment, "${d.streak} j", "Série", Modifier.weight(1f))
            ModuleTile(
                PbTiles.Teal, Icons.Filled.Flag, "${d.level.total} / ${d.level.to}", "Niveau ${d.level.level}",
                Modifier.weight(1f), gauge = d.level.fraction,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(ModuleDims.TileGap)) {
            ModuleTile(PbTiles.Gray, Icons.Filled.Bolt, "${d.challengesToday}", "Défis du jour", Modifier.weight(1f))
            ModuleTile(
                PbTiles.Blue, Icons.Filled.FitnessCenter, "${d.weekPushUps}", "Pompes semaine", Modifier.weight(1f),
                gauge = if (weekGoal <= 0) null else d.weekPushUps.toFloat() / weekGoal,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(ModuleDims.TileGap)) {
            ModuleTile(PbTiles.Teal, Icons.Filled.BarChart, HomeLogic.durationLabel(d.weekAverageScreenMs), "Écran moy./jour", Modifier.weight(1f))
            ModuleTile(PbTiles.Amber, Icons.Filled.EmojiEvents, "${d.bestStreak} j", "Meilleure série", Modifier.weight(1f))
        }
    }
}

/** Section « Objectifs » : titre 22 sp puis une carte par objectif de la semaine. */
@Composable
fun GoalsSection(goals: List<WeeklyGoal>) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Objectifs", fontSize = 22.sp, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary, modifier = Modifier.padding(start = 4.dp))
        goals.forEach { GoalCard(it) }
    }
}

/** Carte d'objectif : fond #1E1F20, rayon 28 dp, padding 22 dp ; texte à gauche, visuel à droite (sceau vert si atteint). */
@Composable
private fun GoalCard(goal: WeeklyGoal) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(PbDims.CardRadius)).background(PbColors.Card).padding(22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(goal.title, fontSize = 17.sp, lineHeight = 22.sp, color = PbColors.TextPrimary)
            goal.subtitle?.let { Text(it, fontSize = 14.sp, color = PbColors.TextSecondary) }
        }
        when {
            goal.reached -> GoalSeal()
            goal.kind == GoalKind.DAYS_UNDER_LIMITS -> DayBars(goal.days)
            else -> CountCircles(goal.done)
        }
    }
}

/** Sceau vert de Google : cookie à 12 crans #34A853 et coche sombre. */
@Composable
private fun GoalSeal() {
    Box(Modifier.size(52.dp).clip(CookieShape(12, 0.07f)).background(PbColors.GoalSeal), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Check, "Objectif atteint", Modifier.size(30.dp), tint = PbColors.OnGoalSeal)
    }
}

/** Cercles « 3 · 2 · 1 » : les [done] premiers sont remplis. */
@Composable
private fun CountCircles(done: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(3, 2, 1).forEachIndexed { i, n ->
            val filled = i < done
            Box(
                Modifier.size(38.dp).clip(CircleShape).background(if (filled) PbColors.AccentBlue else PbColors.Track),
                contentAlignment = Alignment.Center,
            ) { Text("$n", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = if (filled) PbColors.OnAccentBlue else PbColors.Outline) }
        }
    }
}

/** Sept barres verticales arrondies (12 × 38 dp), pleines en bleu pour les jours réussis. */
@Composable
private fun DayBars(days: List<Boolean>) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        days.forEach { ok ->
            Box(Modifier.size(12.dp, 38.dp).clip(RoundedCornerShape(6.dp)).background(if (ok) PbColors.AccentBlue else PbColors.Track))
        }
    }
}
