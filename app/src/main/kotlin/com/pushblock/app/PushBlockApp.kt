package com.pushblock.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.pushblock.app.service.ProtectionMonitor
import com.pushblock.app.util.Constants

/**
 * Classe Application personnalisée.
 * Crée le canal de notification nécessaire au foreground service.
 */
class PushBlockApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        ProtectionMonitor.schedulePeriodicCheck(this)
    }

    /**
     * Crée le canal de notification pour le service de monitoring.
     * Requis depuis Android 8.0 (API 26) pour les notifications.
     */
    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            Constants.NOTIFICATION_CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW  // Pas de son ni vibration
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
        }

        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.createNotificationChannel(channel)
        notificationManager.createNotificationChannel(
            NotificationChannel(Constants.ALERT_CHANNEL_ID, getString(R.string.alert_channel_name), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = getString(R.string.alert_channel_description) },
        )
    }
}
