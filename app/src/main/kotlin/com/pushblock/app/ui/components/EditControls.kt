package com.pushblock.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pushblock.app.ui.theme.PbColors

/**
 * Proportions des boutons « − » / « + » de « Modifier l'accueil », mesurées sur docs/ref/health_edit_1.jpeg et health_edit_2.jpeg
 * (919 px de large, tuile de 421 px) : elles ne dépendent pas de la hauteur de la tuile mais de sa largeur W.
 * Disque bleu 0,152 W, contour sombre 0,0105 W (donc 0,173 W en tout), centre à 0,0606 W du bord haut et du bord droit de la
 * colonne : le bouton DÉBORDE donc de la tuile. Signe : 0,87 du disque (Material : barre de 14/24 → 0,51 du disque, épaisseur 0,06).
 */
private const val DISC = 0.152f
private const val OUTLINE = 0.0105f
private const val CENTER_INSET = 0.0606f
private const val SIGN = 0.87f
/** Zone d'appui minimale (accessibilité) ; le dessin reste centré au même endroit. */
private val MinTouch = 48.dp

/**
 * Rond bleu foncé cerclé de la couleur du fond. [tileWidth] = largeur de la tuile (ou de la colonne de l'anneau) : tout en
 * découle. À placer avec `Modifier.align(Alignment.TopEnd)` dans la tuile, sans rogner le conteneur.
 */
@Composable
private fun RoundEditButton(icon: ImageVector, description: String, tileWidth: Dp, modifier: Modifier, onClick: () -> Unit) {
    val disc = tileWidth * DISC
    val total = disc + tileWidth * OUTLINE * 2
    val box = maxOf(total, MinTouch)
    val inset = tileWidth * CENTER_INSET
    Box(
        // Le centre du dessin reste à [inset] du bord haut et du bord droit, quelle que soit la taille de la zone d'appui.
        modifier.offset(x = box / 2 - inset, y = -(box / 2 - inset)).size(box)
            .semantics { contentDescription = description }
            .clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(total).clip(CircleShape).background(PbColors.Background), contentAlignment = Alignment.Center) {
            Box(Modifier.size(disc).clip(CircleShape).background(PbColors.EditButton), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(disc * SIGN), tint = PbColors.OnEditButton)
            }
        }
    }
}

/** « − » : retire l'élément de la page. */
@Composable
fun RemoveButton(description: String, tileWidth: Dp, modifier: Modifier = Modifier, onClick: () -> Unit) =
    RoundEditButton(Icons.Filled.Remove, description, tileWidth, modifier, onClick)

/** « + » : place l'élément sur la page affichée. */
@Composable
fun AddButton(description: String, tileWidth: Dp, modifier: Modifier = Modifier, onClick: () -> Unit) =
    RoundEditButton(Icons.Filled.Add, description, tileWidth, modifier, onClick)
