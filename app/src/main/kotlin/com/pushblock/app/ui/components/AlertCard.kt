package com.pushblock.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pushblock.app.home.ProtectionBanner
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbTiles

/**
 * Carte d'alerte pleine largeur. Rouge (« Protection désactivée », [onAction] = réglages d'accessibilité) ou ambre, plus
 * discrète (notifications refusées, [onAction] = réglages de notification de l'appli).
 */
@Composable
fun AlertCard(banner: ProtectionBanner, onAction: () -> Unit, modifier: Modifier = Modifier) {
    val red = banner == ProtectionBanner.ACCESSIBILITY_OFF
    val p = if (red) PbTiles.Red else PbTiles.Amber
    val shape = RoundedCornerShape(ModuleDims.TileRadius)
    Column(
        modifier.fillMaxWidth().clip(shape)
            .background(if (red) p.gaugeLight else p.background)
            .let { if (red) it else it.border(BorderStroke(1.dp, p.gaugeLight), shape) }
            .padding(horizontal = 16.dp, vertical = if (red) 14.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (red) Icons.Filled.Warning else Icons.Filled.NotificationsOff, null, Modifier.size(if (red) 28.dp else 22.dp), tint = if (red) p.value else p.icon)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (red) {
                    Text("Protection désactivée", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = p.value)
                    Text("PushBlock ne bloque plus tes applis", fontSize = 14.sp, color = p.label)
                } else {
                    Text("Active les notifications pour être prévenu si la protection se coupe", fontSize = 13.sp, color = p.label)
                }
            }
        }
        Box(
            Modifier.align(Alignment.End).defaultMinSize(minHeight = 40.dp).clip(RoundedCornerShape(20.dp))
                .let { if (red) it.background(p.value) else it.border(BorderStroke(1.dp, p.icon), RoundedCornerShape(20.dp)) }
                .clickable(role = Role.Button, onClick = onAction)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (red) "Réactiver" else "Activer", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = if (red) p.capsule else p.icon,
            )
        }
    }
}

@Preview(widthDp = 360, heightDp = 280)
@Composable
private fun AlertCardsPreview() {
    Column(Modifier.background(PbColors.Background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AlertCard(ProtectionBanner.ACCESSIBILITY_OFF, {})
        AlertCard(ProtectionBanner.NOTIFICATIONS_OFF, {})
    }
}
