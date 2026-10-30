package com.pushblock.app.ui.screen

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.unit.Dp
import com.pushblock.app.ui.components.RemoveButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.pushblock.app.ui.components.SealBadge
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

/** Actions de modification d'une page affichée dans l'écran d'édition : bouton « − » sur chaque élément retirable. */
class PageEditHooks(val onRemoveTile: (slot: Int) -> Unit, val onRemoveRing: () -> Unit)

/** Gabarit d'une page : diamètre de l'anneau (= largeur d'une colonne), hauteur d'une tuile et de la colonne de 3 tuiles. */
class PageDims(val ring: Dp, val tile: Dp, val column: Dp) {
    companion object {
        fun of(width: Dp): PageDims {
            val ring = (width - ModuleDims.Gap) / 2
            val tile = ring * ModuleDims.TileHeightRatio
            return PageDims(ring, tile, tile * 3 + ModuleDims.TileGap * 2)
        }
    }
}

/**
 * Module principal : carrousel de pages (anneau à gauche + 3 tuiles à droite, ou grille de 6 tuiles) et indicateur de pages.
 * [disabled] : tout en gris (protection coupée). [onTile] : tap d'une tuile ; [onEdit] : « + » d'un emplacement vide.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeModules(
    state: HomeUiState, disabled: Boolean = false, onTile: (HomeTileId) -> Unit = {}, onRing: (HomeRing) -> Unit = {}, onEdit: () -> Unit = {},
) {
    val pager = rememberPagerState { state.pages.size }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val dims = PageDims.of(maxWidth)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            HorizontalPager(pager, Modifier.fillMaxWidth().height(dims.column)) { index ->
                HomePageView(state.pages[index], dims, disabled, onTile, onRing, onEdit, edit = null)
            }
            PageIndicator(state.pages.size, pager.currentPage)
        }
    }
}

/**
 * Une page, rendue de la même façon sur l'Accueil et dans l'aperçu de l'édition. [edit] != null (édition) : les éléments ne réagissent
 * plus au tap et portent un « − » ; les « + » des emplacements vides n'ont alors pas d'effet.
 */
@Composable
fun HomePageView(
    page: HomePageUi, dims: PageDims, disabled: Boolean, onTile: (HomeTileId) -> Unit, onRing: (HomeRing) -> Unit, onEdit: () -> Unit,
    edit: PageEditHooks?,
) {
    val slot: @Composable (Int) -> Unit = { i ->
        val entry = page.tiles[i]
        Box(Modifier.fillMaxWidth().height(dims.tile)) {
            if (entry == null) EmptyTile(Modifier.fillMaxSize(), onClick = if (edit == null) onEdit else ({}))
            else {
                HomeTile(entry.second, Modifier.fillMaxSize(), disabled, if (edit == null) ({ onTile(entry.first) }) else null)
                if (edit != null) RemoveButton("Retirer ${entry.second.label}", dims.ring, Modifier.align(Alignment.TopEnd)) { edit.onRemoveTile(i) }
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(dims.column), horizontalArrangement = Arrangement.spacedBy(ModuleDims.Gap)) {
        if (page.type == PageType.GRID) {
            // 6 emplacements : 2 colonnes × 3 lignes, même gabarit de tuile que la colonne des pages à anneau.
            for (c in 0..1) {
                Column(Modifier.weight(1f).height(dims.column), verticalArrangement = Arrangement.spacedBy(ModuleDims.TileGap)) {
                    for (r in 0..2) slot(r * 2 + c)
                }
            }
        } else {
            Box(Modifier.weight(1f).height(dims.column), contentAlignment = Alignment.Center) {
                val r = page.ring
                val kind = page.ringKind
                if (r == null || kind == null) EmptyRing(dims.ring, disabled, onClick = if (edit == null) onEdit else ({}))
                else {
                    RingGauge(
                        r, dims.ring, disabled = disabled, style = if (kind == HomeRing.DAILY) RingStyle.DAILY else RingStyle.WEEKLY,
                        onClick = if (edit == null) ({ onRing(kind) }) else null,
                    )
                    // « − » en haut à droite de la colonne (à la hauteur de celui des tuiles), pas du cercle (docs/ref/health_edit_1.jpeg).
                    if (edit != null) RemoveButton("Retirer l'anneau ${r.topLabel}", dims.ring, Modifier.align(Alignment.TopEnd)) { edit.onRemoveRing() }
                }
            }
            Column(Modifier.weight(1f).height(dims.column), verticalArrangement = Arrangement.spacedBy(ModuleDims.TileGap)) {
                for (i in 0..2) slot(i)
            }
        }
    }
}

/** Section « Objectifs » : titre 22 sp puis une carte par objectif de la semaine. */
@Composable
fun GoalsSection(goals: List<WeeklyGoal>, onGoal: (GoalKind) -> Unit = {}) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Objectifs", fontSize = 22.sp, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary, modifier = Modifier.padding(start = 4.dp))
        goals.forEach { g -> GoalCard(g, onClick = { onGoal(g.kind) }) }
    }
}

/** Carte d'objectif : fond #1E1F20, rayon 28 dp, padding 22 dp ; texte à gauche, visuel à droite (sceau vert si atteint). [onClick] null = non cliquable. */
@Composable
fun GoalCard(goal: WeeklyGoal, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(PbDims.CardRadius)).background(PbColors.Card)
            .let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }.padding(22.dp),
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

/** Sceau vert de Google #34A853 : même forme (12 pétales) et même coche que les sceaux de Progrès ([SealBadge]). */
@Composable
private fun GoalSeal() {
    SealBadge(52.dp, PbColors.GoalSeal, PbColors.OnGoalSeal, Modifier.semantics { contentDescription = "Objectif atteint" })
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
