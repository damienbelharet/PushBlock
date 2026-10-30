package com.pushblock.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.pushblock.app.block.BlockSettings
import com.pushblock.app.usage.UsageTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Au redémarrage (ou après mise à jour de l'appli) : recharge l'état depuis le DataStore et avertit si le service
 * d'accessibilité n'est pas activé. Le service d'accessibilité, lui, est relancé par le système.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Log.i("PushBlockA11y", "BootReceiver : $action")
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                UsageTracker.ensureLoaded(context)
                BlockSettings.ensureLoaded(context)
                ProtectionMonitor.schedulePeriodicCheck(context)
                // Après une mise à jour : contrôle différé de 10 s (le système rebranche le service) ; au démarrage : tout de suite.
                val delay = ProtectionMonitor.checkDelayMs(action)
                if (delay > 0L) ProtectionMonitor.scheduleCheck(context, delay) else ProtectionMonitor.check(context)
            } catch (e: Exception) {
                Log.e("PushBlockA11y", "BootReceiver : échec", e)
            } finally {
                pending.finish()
            }
        }
    }
}
