package com.pushblock.app.util

/** Constantes globales. Les seuils de pompes et la liste de packages sont configurables (étapes suivantes). */
object Constants {
    const val DEFAULT_MONITORED_PACKAGE = "com.instagram.android"
    const val DEFAULT_MONITORED_PACKAGE_LITE = "com.instagram.lite"
    val DEFAULT_MONITORED_PACKAGES = setOf(DEFAULT_MONITORED_PACKAGE, DEFAULT_MONITORED_PACKAGE_LITE)
    const val NOTIFICATION_CHANNEL_ID = "pushblock_monitor"
    const val ALERT_CHANNEL_ID = "pushblock_alert"
}
