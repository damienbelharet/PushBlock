package com.pushblock.app.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.pushblock.app.R
import com.pushblock.app.usage.UsageStore
import com.pushblock.app.util.Constants
import java.util.concurrent.TimeUnit

/** Vérifie que le service d'accessibilité est activé ; sinon notification « Protection désactivée » et compteur. */
object ProtectionMonitor {
    private const val TAG = "PushBlockA11y"
    private const val ALERT_ID = 2
    private const val WORK_NAME = "protection_check"

    /**
     * Délai avant la vérification déclenchée par [action] : après une mise à jour de l'appli, le système débranche puis rebranche
     * le service d'accessibilité (≈ 1 s) ; contrôler tout de suite donnerait une fausse alerte.
     */
    const val AFTER_UPDATE_DELAY_MS = 10_000L
    fun checkDelayMs(action: String?): Long = if (action == Intent.ACTION_MY_PACKAGE_REPLACED) AFTER_UPDATE_DELAY_MS else 0L

    /** Planifie une vérification unique dans [delayMs] (WorkManager : survit à la fin du récepteur de diffusion). */
    fun scheduleCheck(context: Context, delayMs: Long) {
        runCatching {
            WorkManager.getInstance(context).enqueueUniqueWork(
                "protection_check_once", ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<ProtectionWorker>().setInitialDelay(delayMs, TimeUnit.MILLISECONDS).build(),
            )
        }.onFailure { Log.e(TAG, "WorkManager indisponible", it) }
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val self = ComponentName(context, PushBlockAccessibilityService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == self }
    }

    /** Vérification unique : notification + compteur (une seule incrémentation par désactivation). Ne lève jamais. */
    suspend fun check(context: Context): Boolean {
        val ctx = context.applicationContext
        return try {
            val enabled = isAccessibilityEnabled(ctx)
            val incremented = UsageStore.recordProtection(ctx, enabled)
            // Une seule notification par désactivation (pas de rappel toutes les 15 min).
            if (enabled) cancelAlert(ctx) else if (incremented) showAlert(ctx)
            if (incremented) Log.w(TAG, "Protection désactivée détectée (compteur incrémenté)")
            enabled
        } catch (e: Exception) {
            Log.e(TAG, "Vérification de la protection impossible", e)
            true
        }
    }

    private fun showAlert(context: Context) {
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, Constants.ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("PushBlock ne te protège plus")
            .setContentText("Touche pour réactiver la protection")
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        runCatching { context.getSystemService(NotificationManager::class.java).notify(ALERT_ID, n) }
    }

    private fun cancelAlert(context: Context) {
        runCatching { context.getSystemService(NotificationManager::class.java).cancel(ALERT_ID) }
    }

    /** Vérification toutes les 15 min (minimum de WorkManager), conservée entre les lancements. */
    fun schedulePeriodicCheck(context: Context) {
        runCatching {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<ProtectionWorker>(15, TimeUnit.MINUTES).build(),
            )
        }.onFailure { Log.e(TAG, "WorkManager indisponible", it) }
    }
}

class ProtectionWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        ProtectionMonitor.check(applicationContext)
        return Result.success()
    }
}
