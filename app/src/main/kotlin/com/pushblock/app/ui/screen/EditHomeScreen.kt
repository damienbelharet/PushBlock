package com.pushblock.app.ui.screen

import com.pushblock.app.ui.components.PbSnackbarHost
import com.pushblock.app.ui.components.rememberPbSnackbarState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pushblock.app.home.HomeLayout
import com.pushblock.app.home.HomeLayoutRepository
import com.pushblock.app.home.HomeRing
import com.pushblock.app.home.HomeTileId
import com.pushblock.app.home.PageType
import com.pushblock.app.home.RingUiState
import com.pushblock.app.ui.components.AddButton
import com.pushblock.app.ui.components.HomeTile
import com.pushblock.app.ui.components.ModuleDims
import com.pushblock.app.ui.components.PageIndicator
import com.pushblock.app.ui.components.RingGauge
import com.pushblock.app.ui.components.RingStyle
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbDims
import kotlinx.coroutines.launch

/**
 * « Modifier l'accueil » (clone de « Edit focus » de Google Health) : aperçu de la page courante avec « − » sur chaque élément,
 * puis catalogue « Petites » (tuiles) et « Grandes » (anneaux). Tout changement est appliqué tout de suite ([HomeLayoutRepository]).
 */
@Composable
fun EditHomeScreen(onBack: () -> Unit, vm: HomeViewModel = viewModel()) {
    val context = LocalContext.current
    // Null avant le premier avancement de l'horloge : rien à afficher.
    val ui = vm.state.collectAsStateWithLifecycle().value ?: return
    val layout by HomeLayoutRepository.layout.collectAsStateWithLifecycle()
    val pager = rememberPagerState { ui.pages.size }
    val scope = rememberCoroutineScope()
    var choosingType by remember { mutableStateOf(false) }
    val page = pager.currentPage.coerceIn(0, (ui.pages.size - 1).coerceAtLeast(0))
    val snackbar = rememberPbSnackbarState()
    val toast = { text: String -> snackbar.show(text) }
    val edit = { change: (HomeLayout) -> HomeLayout -> HomeLayoutRepository.update(context, change) }

    // Une page ajoutée s'affiche tout de suite.
    var lastCount by remember { mutableIntStateOf(ui.pages.size) }
    LaunchedEffect(ui.pages.size) {
        if (ui.pages.size > lastCount) pager.scrollToPageAnimated(ui.pages.size - 1)
        lastCount = ui.pages.size
    }

    if (choosingType) PageTypeDialog(
        onPick = { type -> choosingType = false; edit { it.addPage(type) } },
        onDismiss = { choosingType = false },
    )

    Column(Modifier.fillMaxSize().background(PbColors.Background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour", Modifier.size(24.dp), tint = PbColors.TextPrimary) }
            Text("Modifier l'accueil", style = MaterialTheme.typography.titleLarge, color = PbColors.TextPrimary, modifier = Modifier.padding(start = 12.dp))
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val dims = PageDims.of(maxWidth - PbDims.ScreenMargin * 2)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()
                    .padding(horizontal = PbDims.ScreenMargin).padding(top = 8.dp - BLEED, bottom = 32.dp),
            ) {
                // Les boutons « − » débordent de 5 dp en haut et à droite : le pager est élargi de [BLEED] de chaque côté et garde la
                // même marge intérieure (contentPadding), donc les tuiles gardent leur taille et leur place ; l'espacement cache la page voisine.
                HorizontalPager(
                    pager, Modifier.fillMaxWidth().height(dims.column + BLEED).bleed(BLEED),
                    contentPadding = PaddingValues(start = BLEED, end = BLEED, top = BLEED), pageSpacing = BLEED * 2,
                ) { index ->
                    val p = ui.pages.getOrNull(index)
                    if (p != null) HomePageView(
                        p, dims, disabled = false, onTile = {}, onRing = {}, onEdit = {},
                        edit = PageEditHooks(
                            onRemoveTile = { slot -> edit { it.clearTile(index, slot) } },
                            onRemoveRing = { edit { it.setRing(index, null) } },
                        ),
                    )
                }
                Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) { PageIndicator(ui.pages.size, pager.currentPage) }

                // Puces à largeur de contenu : seule celle dont le libellé ne tient pas dans la place restante passe sur 2 lignes (et grandit seule).
                Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlineChip("Ajouter une page", layout.canAddPage) { choosingType = true }
                    OutlineChip("Supprimer la page", layout.canRemovePage && layout.pages.getOrNull(page)?.isBlank == true) {
                        edit { it.removePage(page) }
                    }
                }

                Text("Ajouter des tuiles", fontSize = 24.sp, color = PbColors.TextPrimary, modifier = Modifier.padding(top = 36.dp, start = 4.dp))
                Text("Petites", fontSize = 20.sp, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary, modifier = Modifier.padding(top = 24.dp, start = 4.dp))
                Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(ModuleDims.TileGap)) {
                    HomeTileId.entries.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ModuleDims.Gap)) {
                            row.forEach { id ->
                                val tile = ui.tiles.getValue(id)
                                val placed = id in layout.used
                                Box(Modifier.weight(1f).height(dims.tile)) {
                                    // Déjà placée : gris uni sans jauge ni sceau (réf. : fond ≈ #1F2022, texte ≈ #626365).
                                    HomeTile(
                                        if (placed) tile.copy(fill = 0f, rewarded = false) else tile,
                                        Modifier.fillMaxSize().then(if (placed) Modifier.alpha(PLACED_ALPHA) else Modifier), disabled = placed,
                                    )
                                    if (!placed) AddButton("Ajouter ${tile.label}", dims.ring, Modifier.align(Alignment.TopEnd)) {
                                        val before = layout
                                        edit { it.addTile(page, id) }
                                        if (HomeLayoutRepository.layout.value == before) toast("Plus d'emplacement libre sur cette page")
                                    }
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }

                Text("Grandes", fontSize = 20.sp, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary, modifier = Modifier.padding(top = 32.dp, start = 4.dp))
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(ModuleDims.Gap)) {
                    HomeRing.entries.forEach { kind ->
                        val ring: RingUiState = if (kind == HomeRing.DAILY) ui.dailyRing else ui.weeklyRing
                        val placed = kind in layout.usedRings
                        Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                            Box(Modifier.size(dims.ring)) {
                                RingGauge(
                                    ring, dims.ring, disabled = placed, style = if (kind == HomeRing.DAILY) RingStyle.DAILY else RingStyle.WEEKLY,
                                    modifier = if (placed) Modifier.alpha(PLACED_ALPHA) else Modifier,
                                )
                                if (!placed) AddButton("Ajouter l'anneau ${ring.topLabel}", dims.ring, Modifier.align(Alignment.TopEnd)) {
                                    val before = layout
                                    edit { it.addRing(page, kind) }
                                    if (HomeLayoutRepository.layout.value == before) toast("Pas d'emplacement d'anneau libre sur cette page")
                                }
                            }
                        }
                    }
                }
            }
            PbSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
        }
    }
}

/** Marge visible autour de l'aperçu pour le débordement des boutons « − » (≥ 5 dp de débordement mesuré). */
private val BLEED = 8.dp

/** Défilement animé vers une page (page ajoutée, retour de l'éditeur). */
internal suspend fun androidx.compose.foundation.pager.PagerState.scrollToPageAnimated(page: Int) = animateScrollToPage(page, animationSpec = com.pushblock.app.ui.theme.PbMotion.PageScroll)

/** Élargit la zone de [by] de chaque côté (le contenu déborde dans la marge de l'écran sans changer la mise en page). */
private fun Modifier.bleed(by: Dp): Modifier = layout { measurable, constraints ->
    val px = by.roundToPx()
    val p = measurable.measure(constraints.offset(horizontal = px * 2))
    layout(constraints.maxWidth, p.height) { p.place(-px, 0) }
}

/** Opacité d'un élément déjà placé dans le catalogue (mesurée sur docs/ref/health_edit_2.jpeg). */
private const val PLACED_ALPHA = 0.42f

/** Puce à contour (style « Expanded view » de Health) ; grisée quand elle n'a pas d'effet. */
@Composable
private fun OutlineChip(label: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, PbColors.Outline, RoundedCornerShape(12.dp))
            .alpha(if (enabled) 1f else 0.4f)
            .semantics { if (!enabled) contentDescription = "$label, indisponible" }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Un bouton n'est jamais coupé : le libellé passe sur 2 lignes centrées et le bouton grandit.
        Text(label, fontSize = 15.sp, color = PbColors.TextPrimary, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(vertical = 6.dp))
    }
}

/** Choix du type de la nouvelle page. */
@Composable
internal fun PageTypeDialog(onPick: (PageType) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PbColors.Card,
        title = { Text("Ajouter une page", color = PbColors.TextPrimary) },
        text = {
            Column {
                TextButton(onClick = { onPick(PageType.RING_TILES) }, modifier = Modifier.fillMaxWidth()) { Text("Anneau + 3 tuiles", fontSize = 16.sp) }
                TextButton(onClick = { onPick(PageType.GRID) }, modifier = Modifier.fillMaxWidth()) { Text("Grille de 6 tuiles", fontSize = 16.sp) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}
