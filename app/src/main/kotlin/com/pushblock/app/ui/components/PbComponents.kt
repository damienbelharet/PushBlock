package com.pushblock.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbDims
import com.pushblock.app.ui.theme.PbText

/** Fond d'un écran d'onglet : [tint] en dégradé vertical en haut (rejoint le fond vers 520 dp), ou aucune teinte (null). */
@Composable
fun TintedBackground(tint: Color?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .fillMaxSize()
            .background(PbColors.Background)
            .drawBehind {
                if (tint == null) return@drawBehind
                val h = PbDims.TintHeight.toPx()
                drawRect(
                    Brush.verticalGradient(listOf(tint, PbColors.Background), startY = 0f, endY = h),
                    size = Size(size.width, minOf(h, size.height)),
                )
            },
    ) { content() }
}

/** Carte : rayon 28 dp, padding 18 dp. */
@Composable
fun PbCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(PbDims.CardRadius)).background(PbColors.Card).padding(PbDims.CardPadding),
    ) { content() }
}

enum class BadgeKind { SUCCESS, WARNING, ERROR, NEUTRAL }

/** Badge / chip : rayon 10 dp, padding 5×10, texte 13 sp medium. */
@Composable
fun PbBadge(text: String, kind: BadgeKind, modifier: Modifier = Modifier, icon: ImageVector? = null, iconTint: Color? = null) {
    val (bg, fg) = when (kind) {
        BadgeKind.SUCCESS -> PbColors.BadgeSuccess to PbColors.OnBadgeSuccess
        BadgeKind.WARNING -> PbColors.BadgeWarning to PbColors.OnBadgeWarning
        BadgeKind.ERROR -> PbColors.BadgeError to PbColors.OnBadgeError
        BadgeKind.NEUTRAL -> PbColors.SurfaceHigh to PbColors.TextSecondary
    }
    Row(
        modifier.clip(RoundedCornerShape(PbDims.BadgeRadius)).background(bg).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(16.dp), tint = iconTint ?: fg)
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = PbText.Badge, color = fg, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

/** Bouton pilule : 48 dp de haut, rayon 24 dp, plein bleu ([filled]) ou contour 1 dp. */
@Composable
fun PbPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    dimmed: Boolean = false,
) {
    val shape = RoundedCornerShape(PbDims.PillRadius)
    val color = if (filled) PbColors.OnButtonFill else PbColors.TextPrimary
    Box(
        modifier
            // Un bouton n'est jamais coupé : 48 dp au minimum, il grandit si le libellé passe sur 2 lignes.
            .heightIn(min = PbDims.PillHeight)
            .alpha(if (enabled && !dimmed) 1f else 0.38f)
            .clip(shape)
            .then(if (filled) Modifier.background(PbColors.ButtonFill) else Modifier.border(BorderStroke(1.dp, PbColors.Outline), shape))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (icon != null) {
                Icon(icon, null, Modifier.size(18.dp), tint = color)
                Spacer(Modifier.width(8.dp))
            }
            Text(text, style = PbText.Label, color = color, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(vertical = 4.dp))
        }
    }
}

/**
 * Bouton large des écrans d'action (onboarding, blocage) : 56 dp, pilule. [filled] = Filled (action principale, couleurs
 * [container] / [content], bleu clair du FAB par défaut), sinon contour 1 dp.
 */
@Composable
fun PbWideButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    container: Color = PbColors.FabFill,
    content: Color = PbColors.OnFab,
) {
    val shape = RoundedCornerShape(28.dp)
    val fg = if (filled) content else PbColors.TextPrimary
    Box(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .clip(shape)
            .then(if (filled) Modifier.background(container) else Modifier.border(BorderStroke(1.dp, PbColors.Outline), shape))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (icon != null) {
                Icon(icon, null, Modifier.size(22.dp), tint = fg)
                Spacer(Modifier.width(10.dp))
            }
            Text(text, style = PbText.Label.copy(fontSize = 17.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), color = fg, maxLines = 1, softWrap = false)
        }
    }
}

/** Bouton flottant étendu : 56 dp de haut, rayon 18 dp. */
@Composable
fun PbFab(text: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .height(PbDims.FabHeight)
            .clip(RoundedCornerShape(PbDims.FabRadius))
            .background(PbColors.FabFill)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = PbColors.OnFab)
        Spacer(Modifier.width(10.dp))
        Text(text, style = PbText.Label, color = PbColors.OnFab)
    }
}

/**
 * Barre de progression : 8 dp, rayon 4 dp, [fraction] de 0 à 1. [gainedFrom] < 1 : part gagnée (supplément du défi libre qui arrive, §17.6) dessinée de
 * [gainedFrom] à la fin de la piste dans la couleur [gained] (teal qui passe au gris de la piste) ; par défaut rien de plus n'est dessiné.
 */
@Composable
fun PbProgressBar(fraction: Float, color: Color, modifier: Modifier = Modifier, gainedFrom: Float = 1f, gained: Color = PbColors.Track) {
    val shape = RoundedCornerShape(PbDims.BarRadius)
    Box(modifier.fillMaxWidth().height(PbDims.BarHeight).testTag("progress_bar").clip(shape).background(PbColors.Track)) {
        if (gainedFrom < 1f && gained != PbColors.Track) {
            Box(Modifier.align(Alignment.CenterEnd).fillMaxWidth(1f - gainedFrom.coerceIn(0f, 1f)).height(PbDims.BarHeight).testTag("progress_bar_gained").background(gained))
        }
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(PbDims.BarHeight).testTag("progress_bar_fill").clip(shape).background(color))
    }
}

/**
 * Pastille du supplément du défi libre (§17.6) : pilule teal [PbColors.Bonus], texte [PbColors.OnBonus] (« +20 min »), taille de texte [fontSize] (suit l'échelle
 * de police) ; TalkBack lit [spoken] (« 20 minutes gagnées »). [spoken] null : la pastille ne dit rien (son parent la lit déjà, ex. la tuile qui fusionne
 * ses descendants : sinon le supplément était lu deux fois). Le texte garde sa mise en page (mesurable par les tests de typographie).
 */
@Composable
fun BonusPill(text: String, spoken: String?, fontSize: androidx.compose.ui.unit.TextUnit, modifier: Modifier = Modifier) {
    val silent = if (spoken == null) Modifier.clearAndSetSemantics {} else Modifier
    Box(modifier.clip(RoundedCornerShape(percent = 50)).background(PbColors.Bonus).padding(horizontal = 8.dp, vertical = 2.dp).testTag("bonus_pill").then(silent)) {
        Text(
            text, if (spoken != null) Modifier.semantics { contentDescription = spoken } else Modifier,
            color = PbColors.OnBonus, fontSize = fontSize, lineHeight = fontSize * 1.3f,
            fontFamily = PbText.Label.fontFamily, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
            style = com.pushblock.app.ui.theme.tnumStyle(), maxLines = 1, softWrap = false,
        )
    }
}

/**
 * Feuille du bas au style du thème (fond carte, coins hauts 28 dp). [dismissible] faux : ni glissement ni appui à côté
 * ne la ferment (choix obligatoire).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PbSheet(onDismiss: () -> Unit, dismissible: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { dismissible || it != SheetValue.Hidden })
    ModalBottomSheet(
        onDismissRequest = { if (dismissible) onDismiss() },
        sheetState = state,
        containerColor = PbColors.Card,
        contentColor = PbColors.TextPrimary,
        shape = RoundedCornerShape(topStart = PbDims.CardRadius, topEnd = PbDims.CardRadius),
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = dismissible),
        dragHandle = { BottomSheetDefaults.DragHandle(color = PbColors.Outline) },
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}


/**
 * Structure commune des feuilles de détail (Parcours, badges) : le contenu, 24 dp d'espace, puis le bouton « Fermer » (la poignée est celle de
 * [PbSheet]). Jamais de feuille sans bouton, ni de bouton collé au texte.
 */
@Composable
fun SheetBody(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        content()
        Spacer(Modifier.height(24.dp))
        PbPillButton("Fermer", onClick = onClose, filled = false, modifier = Modifier.fillMaxWidth().testTag("sheet_close"))
    }
}
