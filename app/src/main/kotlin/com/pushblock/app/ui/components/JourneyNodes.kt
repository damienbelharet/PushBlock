package com.pushblock.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pushblock.app.journey.BadgeKind
import com.pushblock.app.ui.theme.PbColors

/** Épaisseur du léger relief des balises : la même forme décalée vers le bas, plus sombre. */
val NodeRelief: Dp = 6.dp

/** Cookie du Parcours : 9 ondulations douces (amplitude 6 %). */
val JourneyCookie: Shape = CookieShape(9, 0.06f)

/** Trèfle des badges : 4 lobes (amplitude 14 %). */
val JourneyClover: Shape = RadialShapeOutline(4, 0.14f)

/** Balise avec relief : [shape] de taille [size] en [face], et la même forme décalée de [NodeRelief] vers le bas en [edge]. */
@Composable
fun ReliefNode(shape: Shape, size: Dp, face: Color, edge: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit = {}) {
    Box(modifier.size(size, size + NodeRelief)) {
        Box(Modifier.align(Alignment.BottomCenter).size(size).clip(shape).background(edge))
        Box(Modifier.align(Alignment.TopCenter).size(size).clip(shape).background(face), contentAlignment = Alignment.Center) { content() }
    }
}

/** Niveau réussi : cookie #2E7D78 et coche claire. */
@Composable
fun DoneLevelNode(size: Dp = 76.dp, modifier: Modifier = Modifier) {
    ReliefNode(JourneyCookie, size, PbColors.JourneyDone, PbColors.JourneyDoneEdge, modifier) {
        Icon(Icons.Filled.Check, "Niveau réussi", Modifier.size(size * 0.42f), tint = PbColors.OnJourneyContainer)
    }
}

/** Niveau en cours : cookie plus grand #80D5D0, numéro sombre, anneau de progression autour (départ en haut, sens horaire). */
@Composable
fun CurrentLevelNode(level: Int, fraction: Float, modifier: Modifier = Modifier, size: Dp = 104.dp) {
    val ring = size + 32.dp
    Box(modifier.size(ring, ring + NodeRelief), contentAlignment = Alignment.TopCenter) {
        Canvas(Modifier.size(ring)) {
            val w = 7.dp.toPx()
            val inset = w / 2f
            val arc = Size(this.size.width - w, this.size.height - w)
            drawArc(PbColors.JourneyLocked, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
            drawArc(PbColors.JourneyAccent, -90f, 360f * fraction.coerceIn(0f, 1f), false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
        }
        ReliefNode(JourneyCookie, size, PbColors.JourneyAccent, JourneyCurrentEdge, Modifier.align(Alignment.Center)) {
            Text("$level", fontSize = 40.sp, fontWeight = FontWeight.Medium, color = PbColors.OnJourneyCurrent)
        }
    }
}

/** Niveau à venir : rond #2A3433 avec son numéro. */
@Composable
fun FutureLevelNode(level: Int, size: Dp = 76.dp, modifier: Modifier = Modifier) {
    ReliefNode(CircleShape, size, PbColors.JourneyLocked, PbColors.JourneyLockedEdge, modifier) {
        Text("$level", fontSize = 28.sp, fontWeight = FontWeight.Medium, color = PbColors.OnJourneyLocked)
    }
}

/** Badge en trèfle : gris si verrouillé, coloré selon sa famille si débloqué. */
@Composable
fun BadgeNode(kind: BadgeKind, unlocked: Boolean, size: Dp = 56.dp, modifier: Modifier = Modifier) {
    val style = badgeStyle(kind)
    ReliefNode(
        JourneyClover, size,
        if (unlocked) style.face else PbColors.JourneyLocked, if (unlocked) style.edge else PbColors.JourneyLockedEdge, modifier,
    ) {
        Icon(style.icon, null, Modifier.size(size * 0.46f), tint = if (unlocked) PbColors.Background else PbColors.OnJourneyLocked)
    }
}

class BadgeStyle(val face: Color, val edge: Color, val icon: ImageVector)

fun badgeStyle(kind: BadgeKind): BadgeStyle = when (kind) {
    BadgeKind.STREAK -> BadgeStyle(Color(0xFFFFB870), Color(0xFFB4743A), Icons.Filled.LocalFireDepartment)
    BadgeKind.PUSHUPS -> BadgeStyle(Color(0xFF80D5D0), Color(0xFF3F8F8A), Icons.Filled.FitnessCenter)
    BadgeKind.FREE -> BadgeStyle(Color(0xFFA8C7FA), Color(0xFF5B7FBF), Icons.Filled.Bolt)
    BadgeKind.NO_JOKER -> BadgeStyle(Color(0xFF6DD58C), Color(0xFF3A8F55), Icons.Filled.Style)
}

/** Ombre du niveau en cours : #80D5D0 assombri. */
val JourneyCurrentEdge = Color(0xFF4E9B96)
