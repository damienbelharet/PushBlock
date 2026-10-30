package com.pushblock.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.unit.dp
import com.pushblock.app.ui.theme.PbColors

/** Rond bleu foncé cerclé de la couleur du fond (« − » et « + » de l'écran « Modifier l'accueil », mesurés sur docs/ref/health_edit_1.jpeg). */
@Composable
private fun RoundEditButton(icon: ImageVector, description: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(34.dp)
            .semantics { contentDescription = description }
            .clip(CircleShape).background(PbColors.Background).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(30.dp).clip(CircleShape).background(PbColors.EditButton).border(1.dp, PbColors.Background, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(20.dp), tint = PbColors.OnEditButton) }
    }
}

/** « − » : retire l'élément de la page. */
@Composable
fun RemoveButton(description: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    RoundEditButton(Icons.Filled.Remove, description, modifier, onClick)

/** « + » : place l'élément sur la page affichée. */
@Composable
fun AddButton(description: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    RoundEditButton(Icons.Filled.Add, description, modifier, onClick)
