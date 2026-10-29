package com.pushblock.app.permissions

/** État des éléments nécessaires à la protection. La batterie est recommandée mais pas obligatoire. */
data class PermissionStatus(
    val camera: Boolean = false,
    val notifications: Boolean = false,
    val accessibility: Boolean = false,
    val batteryExempt: Boolean = false,
) {
    /** Le bouton « Terminé » est actif quand caméra + notifications + accessibilité sont accordées. */
    val canFinish: Boolean get() = camera && notifications && accessibility

    /** Éléments obligatoires manquants. */
    val missing: List<String>
        get() = buildList {
            if (!camera) add("Caméra")
            if (!notifications) add("Notifications")
            if (!accessibility) add("Service d'accessibilité")
        }
}
