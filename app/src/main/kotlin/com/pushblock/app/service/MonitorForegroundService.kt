package com.pushblock.app.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.pushblock.app.MainActivity
import com.pushblock.app.R
import com.pushblock.app.time.ClockState
import com.pushblock.app.usage.UsageTracker
import com.pushblock.app.util.Constants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Notification permanente discrète. Le décompte visible tourne grâce au chronomètre système (aucune mise à jour par
 * seconde) ; elle n'est republiée qu'aux changements d'état ([MonitorNotificationModel]) et une fois par minute pour
 * corriger la dérive. Ne doit jamais faire planter l'appli : tout échec est journalisé.
 */
class MonitorForegroundService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            startForeground(NOTIFICATION_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } catch (e: Exception) {
            Log.e(TAG, "ForegroundService : startForeground refusé", e)
            running = false
            stopSelf()
            return START_NOT_STICKY
        }
        if (!running) {
            running = true
            scope.launch {
                while (true) {
                    delay(UPDATE_EVERY_MS)
                    // Enregistre l'intervalle de temps d'écran en cours (au plus une minute perdue si le processus est tué).
                    UsageTracker.heartbeat()
                    update()
                }
            }
            scope.launch {
                // Mise à jour aux changements d'état seulement (comptage, blocage, urgence/grâce, remise à zéro).
                UsageTracker.state
                    .map { MonitorNotificationModel.from(it, ClockState.elapsedNow(), System.currentTimeMillis()).stateKey }
                    .distinctUntilChanged()
                    .collect { update() }
            }
        }
        return START_NOT_STICKY
    }

    private fun update() {
        runCatching { getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification()) }
            .onFailure { Log.w(TAG, "ForegroundService : mise à jour impossible", it) }
    }

    private fun buildNotification(): Notification {
        // Heure murale : seulement pour le chronomètre système (affichage) ; la grâce est comparée en elapsed.
        val now = System.currentTimeMillis()
        val m = MonitorNotificationModel.from(UsageTracker.state.value, ClockState.elapsedNow(), now)
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, Constants.NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(m.text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(m.usesChronometer)
            .setUsesChronometer(m.usesChronometer)
            .setChronometerCountDown(m.usesChronometer)
            .apply { if (m.usesChronometer) setWhen(m.endMs) }
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .build()
    }

    override fun onDestroy() {
        running = false
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "PushBlockA11y"
        private const val NOTIFICATION_ID = 1
        private const val UPDATE_EVERY_MS = 60_000L

        @Volatile var running = false

        /** Démarre le service ; renvoie faux (et journalise) si le système refuse. */
        fun start(context: Context): Boolean = try {
            ContextCompat.startForegroundService(context, Intent(context, MonitorForegroundService::class.java))
            true
        } catch (e: Exception) { // ForegroundServiceStartNotAllowedException, SecurityException…
            Log.w(TAG, "ForegroundService : démarrage refusé (${e.javaClass.simpleName}), nouvel essai au retour de l'appli", e)
            false
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, MonitorForegroundService::class.java)) }
        }
    }
}
