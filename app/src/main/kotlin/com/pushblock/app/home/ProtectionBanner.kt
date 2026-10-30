package com.pushblock.app.home

import com.pushblock.app.permissions.PermissionStatus

/** Carte d'alerte de l'Accueil. Une seule à la fois ; l'accessibilité coupée est prioritaire. */
enum class ProtectionBanner {
    /** Le service d'accessibilité est coupé : PushBlock ne bloque plus rien (carte rouge, Accueil grisé). */
    ACCESSIBILITY_OFF,

    /** Notifications refusées : on ne serait pas prévenu d'une coupure (carte ambre, sans grisage). */
    NOTIFICATIONS_OFF;

    /** L'Accueil passe en gris désaturé. */
    val greysOut: Boolean get() = this == ACCESSIBILITY_OFF

    companion object {
        fun of(status: PermissionStatus): ProtectionBanner? = when {
            !status.accessibility -> ACCESSIBILITY_OFF
            !status.notifications -> NOTIFICATIONS_OFF
            else -> null
        }
    }
}
