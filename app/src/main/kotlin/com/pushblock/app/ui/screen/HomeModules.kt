package com.pushblock.app.ui.screen

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.testTag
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.withFrameMillis
import com.pushblock.app.mouvement.FloatGlide
import androidx.compose.runtime.LaunchedEffect
import com.pushblock.app.ui.components.GaugeShown
import com.pushblock.app.ui.components.LocalGaugeMemory
import com.pushblock.app.ui.components.LocalHeld
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import com.pushblock.app.mouvement.HomeCascade
import com.pushblock.app.progress.ObjectiveStatus
import com.pushblock.app.ui.components.LocalAppearance
import com.pushblock.app.ui.components.Reveal
import com.pushblock.app.ui.components.rememberGauge
import com.pushblock.app.ui.components.revealCard
import com.pushblock.app.ui.theme.PbMotion
import kotlin.math.roundToInt
import com.pushblock.app.ui.components.ObjectiveBars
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
    cardIndex: Int = 1,
) {
    val pager = rememberPagerState { state.pages.size }
    val appearance = LocalAppearance.current
    // Une page du carrousel (au-delà de la première) part la première fois qu'elle s'affiche dans l'apparition ; la revoir ne la rejoue pas.
    // Le pager précompose la page suivante hors écran : on suit la page la plus proche du centre, pas la composition.
    LaunchedEffect(appearance, pager) {
        if (appearance.settled) return@LaunchedEffect
        snapshotFlow { (pager.currentPage + pager.currentPageOffsetFraction).roundToInt() }.collect { appearance.tracker.reportPage(it, appearance.now) }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().revealCard(cardIndex, cardIndex)) {
        val dims = PageDims.of(maxWidth)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            HorizontalPager(pager, Modifier.fillMaxWidth().height(dims.column)) { index ->
                HomePageView(
                    state.pages[index], dims, disabled, onTile, onRing, onEdit, edit = null,
                    reveal = appearance.reveal(if (index == 0) cardIndex else HomeCascade.pageSlot(index)),
                )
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
    edit: PageEditHooks?, reveal: Reveal = Reveal.Settled,
) {
    // Ordre de lecture dans la carte (Stagger) : anneau d'abord (page à anneau), puis les tuiles de haut en bas (grille : ligne par ligne).
    val ringPage = page.type != PageType.GRID
    val slot: @Composable (Int, Int) -> Unit = { i, order ->
        val entry = page.tiles[i]
        Box(Modifier.fillMaxWidth().height(dims.tile)) {
            if (entry == null) EmptyTile(Modifier.fillMaxSize(), onClick = if (edit == null) onEdit else ({}))
            else {
                HomeTile(entry.second, Modifier.fillMaxSize(), disabled, if (edit == null) ({ onTile(entry.first) }) else null, reveal.at(HomeCascade.staggerOffset(order)), memoryKey = "tile:${entry.first}")
                if (edit != null) RemoveButton("Retirer ${entry.second.label}", dims.ring, Modifier.align(Alignment.TopEnd)) { edit.onRemoveTile(i) }
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(dims.column), horizontalArrangement = Arrangement.spacedBy(ModuleDims.Gap)) {
        if (page.type == PageType.GRID) {
            // 6 emplacements : 2 colonnes × 3 lignes, même gabarit de tuile que la colonne des pages à anneau.
            for (c in 0..1) {
                Column(Modifier.weight(1f).height(dims.column), verticalArrangement = Arrangement.spacedBy(ModuleDims.TileGap)) {
                    for (r in 0..2) slot(r * 2 + c, r * 2 + c)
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
                        onClick = if (edit == null) ({ onRing(kind) }) else null, reveal = reveal, memoryKey = "ring:$kind",
                    )
                    // « − » en haut à droite de la colonne (à la hauteur de celui des tuiles), pas du cercle (docs/ref/health_edit_1.jpeg).
                    if (edit != null) RemoveButton("Retirer l'anneau ${r.topLabel}", dims.ring, Modifier.align(Alignment.TopEnd)) { edit.onRemoveRing() }
                }
            }
            Column(Modifier.weight(1f).height(dims.column), verticalArrangement = Arrangement.spacedBy(ModuleDims.TileGap)) {
                for (i in 0..2) slot(i, if (ringPage) i + 1 else i)
            }
        }
    }
}

/** Section « Objectifs » : titre 22 sp puis une carte par objectif de la semaine. */
@Composable
fun GoalsSection(goals: List<WeeklyGoal>, onGoal: (GoalKind) -> Unit = {}, firstCardIndex: Int = 3) {
    val appearance = LocalAppearance.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Objectifs", fontSize = 22.sp, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary, modifier = Modifier.padding(start = 4.dp))
        // Une carte par objectif dans la cascade : chacune part à son rang, ou quand elle devient visible à ≥ 50 % si elle est hors écran.
        goals.forEachIndexed { i, g ->
            val index = firstCardIndex + i
            GoalCard(g, Modifier.revealCard(index, index), onClick = { onGoal(g.kind) }, reveal = appearance.reveal(index))
        }
    }
}

/**
 * Carte d'objectif : fond #1E1F20, rayon 28 dp, padding 22 dp ; texte à gauche, visuel à droite (sceau vert si atteint, sept barres d'état
 * pour « sous tes limites », avec [letters] L M M J V S D). [onClick] null = non cliquable.
 */
@Composable
fun GoalCard(goal: WeeklyGoal, modifier: Modifier = Modifier, letters: Boolean = false, onClick: (() -> Unit)? = null, reveal: Reveal = Reveal.Settled) {
    // « N jours sur 7 » : seul le N défile (chiffre seul : CountUp), le texte final est la description lue par TalkBack.
    val obj = goal.objective
    val counting = goal.kind == GoalKind.DAYS_UNDER_LIMITS && obj != null && obj.status == ObjectiveStatus.IN_PROGRESS
    val validated = (obj?.validatedCount ?: 0).toFloat()
    val count = rememberGauge("goal:${goal.kind}:count", validated / (obj?.days?.size ?: 7), validated, reveal.p(PbMotion.CountUp, PbMotion.Decelerate), PbMotion.CountUp)
    // Sceau « atteint » : Pop seulement s'il vient d'être atteint (depuis le dernier affichage, ou écran ouvert) ; sinon posé.
    val memory = LocalGaugeMemory.current
    val held = LocalHeld.current
    val reachedKey = "goal:${goal.kind}:reached"
    var sawUnreached by remember { mutableStateOf(memory?.last(reachedKey)?.let { it.fraction == 0f } == true) }
    LaunchedEffect(goal.reached, held) {
        if (held) return@LaunchedEffect
        if (!goal.reached) sawUnreached = true
        memory?.put(reachedKey, GaugeShown(if (goal.reached) 1f else 0f, 0f))
    }
    val subtitle = if (counting && obj != null) obj.inProgressSubtitle(count.number.roundToInt()) else goal.subtitle
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(PbDims.CardRadius)).background(PbColors.Card)
            .let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }.padding(22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(goal.title, fontSize = 17.sp, lineHeight = 22.sp, color = PbColors.TextPrimary)
            subtitle?.let {
                Text(
                    it, Modifier.testTag("goal_subtitle").semantics { if (counting) contentDescription = goal.subtitle ?: it },
                    fontSize = 14.sp, color = PbColors.TextSecondary,
                )
            }
        }
        when {
            goal.reached -> GoalSeal(reveal, popOnEnter = sawUnreached)
            goal.objective != null -> ObjectiveBars(goal.objective, letters, reveal = reveal, memoryKey = "goal:${goal.kind}:bar")
            else -> CountCircles(goal.done, reveal, "goal:${goal.kind}:circle")
        }
    }
}

/** Sceau vert de Google #34A853 : même forme (12 pétales) et même coche que les sceaux de Progrès ([SealBadge]). Pop au départ de la carte (rien à remplir avant). */
@Composable
private fun GoalSeal(reveal: Reveal, popOnEnter: Boolean) {
    // Cascade de la session : Pop au départ de la carte. Ensuite posé, sauf [popOnEnter] (atteint depuis le dernier affichage ou écran ouvert) : Pop une fois,
    // après la retenue de « LEVEL UP ! » éventuelle (caché tant qu'elle dure).
    val raw = reveal.p(PbMotion.PopBadge, PbMotion.Linear)
    val held = LocalHeld.current
    // Pop = fonction pure du temps ([FloatGlide]) ; seul l'instant courant des images est un état.
    var rest by remember { mutableFloatStateOf(if (popOnEnter) 0f else 1f) }
    var glide by remember { mutableStateOf<FloatGlide?>(null) }
    var t by remember { mutableLongStateOf(0L) }
    LaunchedEffect(popOnEnter, held, raw >= 1f) {
        if (raw >= 1f && popOnEnter && !held && rest < 1f) {
            val t0 = withFrameMillis { it }
            val g = FloatGlide(0f, 1f, t0, PbMotion.PopBadge, PbMotion.Pop)
            t = t0
            glide = g
            while (!g.done(t)) t = withFrameMillis { it }
            rest = 1f
            glide = null
        }
    }
    val pop = if (raw < 1f) PbMotion.Pop.transform(raw) else glide?.at(t) ?: rest
    SealBadge(
        52.dp, PbColors.GoalSeal, PbColors.OnGoalSeal,
        Modifier.graphicsLayer { scaleX = pop; scaleY = pop }.semantics { contentDescription = "Objectif atteint" },
    )
}

/** Cercles « 1 · 2 · 3 » : les [done] premiers (de gauche à droite) sont remplis, un par un ([PbMotion.CircleStep] entre deux cercles). */
@Composable
private fun CountCircles(done: Int, reveal: Reveal, memoryKey: String?) {
    Row(Modifier.testTag("goal_circles"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(1, 2, 3).forEachIndexed { i, n ->
            val p = reveal.at(i * PbMotion.CircleStep).p(PbMotion.Color, PbMotion.Decelerate)
            val fill = rememberGauge(memoryKey?.let { "$it:$i" }, if (i < done) 1f else 0f, 0f, p, PbMotion.Color).fraction
            Box(
                Modifier.size(38.dp).clip(CircleShape).background(lerp(PbColors.Track, PbColors.AccentBlue, fill)),
                contentAlignment = Alignment.Center,
            ) { Text("$n", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = lerp(PbColors.Outline, PbColors.OnAccentBlue, fill)) }
        }
    }
}
