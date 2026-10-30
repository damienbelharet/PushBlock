package com.pushblock.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.ui.graphics.vector.ImageVector
import com.pushblock.app.progress.MetricPalette

/** Icône de la jauge d'une métrique (vue J). */
object MetricIcons {
    fun of(p: MetricPalette): ImageVector = when (p) {
        MetricPalette.SCREEN -> Icons.Filled.PhoneAndroid
        MetricPalette.APP -> Icons.Filled.Apps
        MetricPalette.PUSHUPS -> Icons.Filled.FitnessCenter
        MetricPalette.STREAK -> Icons.Filled.LocalFireDepartment
    }
}
