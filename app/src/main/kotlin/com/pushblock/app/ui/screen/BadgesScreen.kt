package com.pushblock.app.ui.screen

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pushblock.app.journey.BadgeText
import com.pushblock.app.ui.components.Appearance
import com.pushblock.app.ui.components.LocalGaugeMemory
import com.pushblock.app.ui.components.ProvideAppearance
import com.pushblock.app.ui.components.Reveal
import com.pushblock.app.ui.components.StableCountText
import com.pushblock.app.ui.components.rememberGauge
import com.pushblock.app.ui.components.revealCard
import com.pushblock.app.ui.theme.PbMotion
import kotlin.math.roundToInt
import com.pushblock.app.ui.components.BadgeDots
import com.pushblock.app.ui.components.BadgeMedal
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.XpBar
import com.pushblock.app.ui.components.PbSheet
import com.pushblock.app.ui.components.SheetBody
import com.pushblock.app.ui.components.badgeColors
import com.pushblock.app.ui.theme.HealthBody
import com.pushblock.app.ui.theme.HealthListValue
import com.pushblock.app.ui.theme.HealthPeriod
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.xp.BadgeFamilies
import com.pushblock.app.xp.BadgeProgress
import com.pushblock.app.xp.BadgeSeen
import com.pushblock.app.xp.BadgeSeenRepository
import com.pushblock.app.xp.XpRepository
import com.pushblock.app.xp.XpState

/** Nombre de colonnes de la grille : 3, et 2 quand l'échelle de police est ≥ 1,5 (aucun libellé ne se coupe). */
fun badgeColumns(fontScale: Float): Int = if (fontScale >= 1.5f) 2 else 3

/** Écran « Badges » branché sur l'XP et les paliers déjà vus. */
@Composable
fun BadgesScreen(onBack: () -> Unit, session: HomeSessionViewModel = viewModel()) {
    val xp by XpRepository.state.collectAsStateWithLifecycle()
    val seen by BadgeSeenRepository.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Rebond à l'ouverture : calculé une fois (les familles qui avaient un palier jamais vu), puis marquées vues.
    val bounce = remember { seen?.familiesToBounce(xp.tierDays.keys).orEmpty() }
    // Apparition (docs/PLAN_mouvement.md §25) : UNE cascade par session (comme l'Accueil et le hub) ; revenir d'une feuille ou de l'onglet Parcours ne la rejoue pas.
    // Pas de retenue « LEVEL UP ! » ici : le voile ne s'affiche que sur l'Accueil, il n'y a donc rien à attendre sur cet écran.
    ProvideAppearance(session.badgesAppearance, session, hold = false) { appearance ->
        BadgesScreenContent(
            xp, bounce, onBounced = { BadgeSeenRepository.markFamilySeen(context, it, xp.tierDays.keys) }, onBack = onBack,
            modifier = Modifier.fillMaxSize().statusBarsPadding(), appearance = appearance, sheetAppearance = session::badgeSheetAppearance,
        )
    }
}

/** Contenu de l'écran, sans singleton (captures et tests JVM). [bounce] : familles dont une tuile fait un léger rebond une seule fois. */
@Composable
fun BadgesScreenContent(
    xp: XpState, bounce: Set<String>, onBounced: (String) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier,
    selectedFamily: String? = null, appearance: Appearance = Appearance.Settled, sheetAppearance: (String) -> Appearance = { Appearance.Settled },
) {
    var selected by remember { mutableStateOf(selectedFamily) }
    val fontScale = LocalDensity.current.fontScale
    val progress = remember(xp) { xp.badgeProgress() }
    Column(modifier.background(PbColors.Background).onGloballyPositioned { appearance.viewport = it.boundsInWindow() }) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack).testTag("badges_back"),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour", Modifier.size(24.dp), tint = PbColors.TextPrimary) }
            Text("Badges", Modifier.padding(start = 8.dp).testTag("badges_title"), fontFamily = HealthListValue, fontSize = 22.sp, color = PbColors.TextPrimary, maxLines = 1)
        }
        BadgesHeader(xp, appearance.reveal(0), Modifier.revealCard(0, 0))
        LazyVerticalGrid(
            GridCells.Fixed(badgeColumns(fontScale)), Modifier.fillMaxSize().testTag("badges_grid"),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(32.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(progress, key = { _, p -> p.family.id }) { i, p ->
                BadgeTile(p, p.family.id in bounce, onBounced, appearance.reveal(i + 1), Modifier.revealCard(i + 1, i + 1)) { selected = p.family.id }
            }
        }
    }
    selected?.let { id -> progress.firstOrNull { it.family.id == id }?.let { BadgeFamilySheet(it, onDismiss = { selected = null }, appearance = sheetAppearance(id)) } }
}

/**
 * En-tête : « N paliers sur 23 » (de 0, [PbMotion.CountUp]) et « +N XP gagnés avec les badges » (de 0, [PbMotion.CountXp]) ; mise en page sur le texte final, TalkBack
 * lit la valeur finale. Une valeur qui change écran visible (palier gagné pendant la session) glisse de l'ancienne à la nouvelle.
 */
@Composable
private fun BadgesHeader(xp: XpState, reveal: Reveal, modifier: Modifier) {
    val tiers = rememberGauge("${HomeSessionViewModel.BADGES}tiers", 0f, xp.tiersObtained.toFloat(), reveal.p(PbMotion.CountUp, PbMotion.Decelerate), PbMotion.CountUp, followDirect = false)
    val gained = rememberGauge("${HomeSessionViewModel.BADGES}xp", 0f, xp.badgeXp.toFloat(), reveal.p(PbMotion.CountXp, PbMotion.Decelerate), PbMotion.CountXp, followDirect = false)
    Column(modifier.padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        StableCountText(
            tiers.number.roundToInt(), xp.tiersObtained, { BadgeText.summary(it) }, Modifier.testTag("badges_summary"),
            fontFamily = HealthListValue, fontSize = 18.sp, color = PbColors.TextPrimary, maxLines = 2,
        )
        StableCountText(
            gained.number.roundToInt(), xp.badgeXp, { BadgeText.xpEarned(it) }, Modifier.testTag("badges_xp"),
            fontFamily = HealthBody, fontSize = 14.sp, color = PbColors.ParcoursTextMuted, maxLines = 2,
        )
    }
}

/** Une tuile : hexagone + pastille, points, nom, progression ; sans fond ; un seul élément TalkBack. */
@Composable
private fun BadgeTile(p: BadgeProgress, bounce: Boolean, onBounced: (String) -> Unit, reveal: Reveal, modifier: Modifier, onClick: () -> Unit) {
    val f = p.family
    val motion = LocalMotionEnabled.current
    val scale = remember { Animatable(1f) }
    LaunchedEffect(bounce, motion) {
        if (!bounce) return@LaunchedEffect
        if (motion) {
            scale.snapTo(PbMotion.BadgeBounceFrom)
            scale.animateTo(1f, PbMotion.BadgeBounceSpring)
        }
        onBounced(f.id)
    }
    // « N / seuil » : de 0 au compteur (une fois par session, clé « badges/<famille>/count ») ; la barre de palier est dans la feuille.
    val counter = rememberGauge("${HomeSessionViewModel.BADGES}${f.id}/count", 0f, BadgeText.finalCounter(p).toFloat(), reveal.p(PbMotion.CountUp, PbMotion.Decelerate), PbMotion.CountUp, followDirect = false)
    Column(
        modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
            .testTag("badge_tile:${f.id}")
            .clearAndSetSemantics {
                contentDescription = BadgeText.tileSentence(p)
                role = Role.Button
                onClick(label = null) { onClick(); true }
            }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BadgeMedal(f, 72.dp, p.highest, Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }.testTag("badge_shape:${f.id}"))
        BadgeDots(f, p.obtained.keys, 8.dp, Modifier.testTag("badge_dots:${f.id}"))
        Text(
            f.title, Modifier.fillMaxWidth().testTag("badge_name:${f.id}"), fontFamily = HealthPeriod, fontSize = 15.sp, color = PbColors.TextPrimary,
            textAlign = TextAlign.Center, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis, // 2 lignes réservées : la progression s'aligne sur la rangée
        )
        StableCountText(
            counter.number.roundToInt(), BadgeText.finalCounter(p), { BadgeText.progressLine(p, it) }, Modifier.fillMaxWidth().testTag("badge_progress:${f.id}"),
            fontFamily = HealthBody, fontSize = 13.sp, color = PbColors.ParcoursTextMuted, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Feuille d'une famille : forme et nom, puis la liste des paliers, puis « Fermer » ([SheetBody]). [appearance] : celle de la famille dans la session (la première
 * ouverture anime la barre du palier en cours et les compteurs de 0, les suivantes sont posées : « retour de la feuille posé »).
 */
@Composable
fun BadgeFamilySheet(p: BadgeProgress, onDismiss: () -> Unit, appearance: Appearance = Appearance.Settled) {
    PbSheet(onDismiss) { BadgeFamilySheetBody(p, onDismiss, appearance) }
}

/** Contenu de la feuille avec son apparition de session (sans la fenêtre : tests JVM). Sans mémoire de session ou apparition posée : tout est posé. */
@Composable
internal fun BadgeFamilySheetBody(p: BadgeProgress, onClose: () -> Unit, appearance: Appearance) {
    val memory = LocalGaugeMemory.current
    if (memory == null || appearance.settled) BadgeFamilySheetContent(p, onClose)
    else ProvideAppearance(appearance, memory, hold = false) { a -> BadgeFamilySheetContent(p, onClose, a.reveal(0)) }
}

/** Contenu de la feuille d'une famille (sans la fenêtre : captures et tests JVM). [reveal] : avancement de l'apparition ([Reveal.Settled] = tout posé). */
@Composable
fun BadgeFamilySheetContent(p: BadgeProgress, onClose: () -> Unit, reveal: Reveal = Reveal.Settled) {
    val f = p.family
    val colors = badgeColors(f)
    val key = "${HomeSessionViewModel.BADGES}${f.id}/sheet"
    val tiers = rememberGauge("$key:count", 0f, p.count.toFloat(), reveal.p(PbMotion.CountUp, PbMotion.Decelerate), PbMotion.CountUp, followDirect = false)
    // Barre du palier en cours + « N / seuil » : UN avancement (la barre et le chiffre partent et arrivent ensemble).
    val nextThreshold = p.next?.threshold ?: 1
    val bar = rememberGauge("$key:bar", (p.counter.toFloat() / nextThreshold).coerceIn(0f, 1f), BadgeText.finalCounter(p).toFloat(), reveal.p(PbMotion.GaugeFill, PbMotion.Decelerate), PbMotion.GaugeFill)
    SheetBody(onClose) {
        Row(Modifier.fillMaxWidth().testTag("badge_sheet"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            BadgeMedal(f, 64.dp, p.highest, Modifier.testTag("badge_sheet_medal"))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(f.title, Modifier.testTag("badge_sheet_title"), fontFamily = HealthListValue, fontSize = 22.sp, color = PbColors.TextPrimary, maxLines = 2)
                StableCountText(
                    tiers.number.roundToInt(), p.count, { BadgeText.sheetCount(p, it) }, fontFamily = HealthBody, fontSize = 14.sp,
                    color = PbColors.ParcoursTextMuted, maxLines = 2,
                )
            }
        }
        Spacer(Modifier.height(16.dp)) // en-tête → liste
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { // entre deux paliers
            f.tiers.indices.forEach { i ->
                val n = i + 1
                val tier = f.tiers[i]
                val obtained = n in p.obtained
                val next = n == p.nextN
                Column(
                    Modifier.fillMaxWidth().testTag("badge_tier:${f.id}:$n").alpha(if (obtained || next) 1f else 0.5f)
                        .clearAndSetSemantics { contentDescription = BadgeText.tierRowSentence(p, n) },
                ) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(BadgeFamilies.roman(n), Modifier.width(36.dp), fontFamily = HealthListValue, fontSize = 18.sp, color = if (obtained) colors.light else PbColors.ParcoursTextMuted, maxLines = 1)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(BadgeText.tierThreshold(f, n), Modifier.testTag("badge_tier_threshold:${f.id}:$n"), fontFamily = HealthPeriod, fontSize = 16.sp, color = PbColors.TextPrimary, maxLines = 2)
                            Text(BadgeText.tierXp(tier.xp), fontFamily = HealthBody, fontSize = 14.sp, color = PbColors.ParcoursTextMuted, maxLines = 1)
                        }
                        when {
                            obtained -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.Check, null, Modifier.size(16.dp), tint = PbColors.CheckGreen)
                                BadgeText.tierDate(p.obtained[n])?.let { Text(it, Modifier.testTag("badge_tier_date:${f.id}:$n"), fontFamily = HealthBody, fontSize = 14.sp, color = PbColors.ParcoursTextMuted, maxLines = 1) }
                            }
                            next -> StableCountText(
                                bar.number.roundToInt(), BadgeText.finalCounter(p), { BadgeText.progressLine(p, it) }, Modifier.testTag("badge_tier_progress:${f.id}:$n"),
                                fontFamily = HealthBody, fontSize = 14.sp, color = PbColors.TextPrimary, textAlign = TextAlign.End, maxLines = 2,
                            )
                            else -> Unit
                        }
                    }
                    // Palier en cours : la barre en PLEINE largeur juste sous la ligne.
                    if (next) XpBar(bar.fraction, 6.dp, PbColors.RailTrack, colors.light, Modifier.padding(top = 4.dp).testTag("badge_tier_bar:${f.id}:$n"))
                }
            }
        }
    }
}
