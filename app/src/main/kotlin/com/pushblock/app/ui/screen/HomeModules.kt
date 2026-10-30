package com.pushblock.app.ui.screen

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pushblock.app.home.GoalKind
import com.pushblock.app.home.HomeRing
import com.pushblock.app.home.HomeTileId
import com.pushblock.app.home.PageType
import com.pushblock.app.home.RingUiState
import com.pushblock.app.home.TileUiState
import com.pushblock.app.home.WeeklyGoal
import com.pushblock.app.ui.components.CookieShape
import com.pushblock.app.ui.components.EmptyRing
import com.pushblock.app.ui.components.EmptyTile
import com.pushblock.app.ui.components.HomeTile
import com.pushblock.app.ui.components.ModuleDims
import com.pushblock.app.ui.components.PageIndicator
import com.pushblock.app.ui.components.PbSheet
import com.pushblock.app.ui.components.RingGauge
import com.pushblock.app.ui.components.RingStyle
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbDims

/**
 * Module principal : carrousel de 2 pages de même gabarit (anneau à gauche, 3 tuiles empilées à droite ; colonnes de même largeur,
 * colonne de tuiles plus haute que l'anneau, qui est centré dessus) et indicateur de pages. [disabled] : tout en gris (protection coupée).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeModules(state: HomeUiState, disabled: Boolean = false, onOpenProgress: () -> Unit = {}, onEdit: () -> Unit = {}) {
    var sheet by remember { mutableStateOf<ModuleSheet?>(null) }
    sheet?.let { ModuleDetailSheet(it, onDismiss = { sheet = null }) }
    val pager = rememberPagerState { state.pages.size }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Un Canvas n'a pas de taille intrinsèque : le diamètre de l'anneau est calculé ici (= largeur d'une des deux colonnes).
        val ring = (maxWidth - ModuleDims.Gap) / 2
        val tileH = ring * ModuleDims.TileHeightRatio
        val column = tileH * 3 + ModuleDims.TileGap * 2
        val tapOf: (HomeTileId, TileUiState) -> (() -> Unit)? = { id, t ->
            when (id) {
                HomeTileId.SCREEN_TODAY -> onOpenProgress
                HomeTileId.BLOCKED_APP -> ({ sheet = ModuleSheet.App(t.label) })
                HomeTileId.JOKERS -> ({ sheet = ModuleSheet.Jokers })
                else -> null
            }
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            HorizontalPager(pager, Modifier.fillMaxWidth().height(column)) { index ->
                val page = state.pages[index]
                Row(Modifier.fillMaxWidth().height(column), horizontalArrangement = Arrangement.spacedBy(ModuleDims.Gap)) {
                    if (page.type == PageType.GRID) {
                        // 6 emplacements : 2 colonnes × 3 lignes, même gabarit de tuile que la colonne des pages à anneau.
                        for (c in 0..1) {
                            Column(Modifier.weight(1f).height(column), verticalArrangement = Arrangement.spacedBy(ModuleDims.TileGap)) {
                                for (r in 0..2) Slot(page.tiles[r * 2 + c], tileH, disabled, onEdit, tapOf)
                            }
                        }
                    } else {
                        Box(Modifier.weight(1f).height(column), contentAlignment = Alignment.Center) {
                            val r = page.ring
                            val kind = page.ringKind
                            if (r == null || kind == null) EmptyRing(ring, disabled, onEdit)
                            else RingGauge(r, ring, disabled = disabled, style = if (kind == HomeRing.DAILY) RingStyle.DAILY else RingStyle.WEEKLY, onClick = onOpenProgress)
                        }
                        Column(Modifier.weight(1f).height(column), verticalArrangement = Arrangement.spacedBy(ModuleDims.TileGap)) {
                            page.tiles.forEach { Slot(it, tileH, disabled, onEdit, tapOf) }
                        }
                    }
                }
            }
            PageIndicator(state.pages.size, pager.currentPage)
        }
    }
}

/** Un emplacement : la tuile, ou une tuile grise vide avec « + » qui ouvre l'édition. */
@Composable
private fun Slot(
    slot: Pair<HomeTileId, TileUiState>?, height: androidx.compose.ui.unit.Dp, disabled: Boolean, onEdit: () -> Unit,
    tapOf: (HomeTileId, TileUiState) -> (() -> Unit)?,
) {
    val m = Modifier.fillMaxWidth().height(height)
    if (slot == null) EmptyTile(m, onEdit) else HomeTile(slot.second, m, disabled, tapOf(slot.first, slot.second))
}

/** Feuille ouverte par une tuile de la page 1. */
private sealed interface ModuleSheet {
    data class App(val name: String) : ModuleSheet
    data object Jokers : ModuleSheet
}

/** Feuille de base (le détail et l'édition viendront plus tard). */
@Composable
private fun ModuleDetailSheet(sheet: ModuleSheet, onDismiss: () -> Unit) {
    PbSheet(onDismiss) {
        when (sheet) {
            is ModuleSheet.App -> Text("Détails de ${sheet.name} et raccourci pour changer la limite", fontSize = 16.sp, color = PbColors.TextPrimary)
            ModuleSheet.Jokers -> Text("Historique des jokers", fontSize = 20.sp, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary)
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

/** Cercles « 1 · 2 · 3 » : les [done] premiers (de gauche à droite) sont remplis. */
@Composable
private fun CountCircles(done: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(1, 2, 3).forEachIndexed { i, n ->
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
