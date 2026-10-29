package com.pushblock.app.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.app.KeyguardManager
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.util.Log
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat
import com.pushblock.app.usage.UsageTracker
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Détecte l'appli au premier plan (TYPE_WINDOW_STATE_CHANGED, filtrage en code) et l'état de l'écran,
 * et les transmet à [UsageTracker]. Seules les applis lançables et le lanceur peuvent devenir le premier plan ;
 * la fenêtre réellement active (getWindows) est revérifiée à chaque tick. Le tick d'une seconde n'existe que pendant le comptage.
 */
class PushBlockAccessibilityService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var screenReceiver: BroadcastReceiver? = null
    private var lastImeRefresh = 0L
    private var tickJob: Job? = null
    private var lockWatchJob: Job? = null
    private val candidateCache = ConcurrentHashMap<String, Boolean>()
    private var homePackages: Set<String> = emptySet()

    override fun onServiceConnected() {
        super.onServiceConnected()
        UsageTracker.setServiceConnected(true)
        refreshImePackages()
        refreshHomePackages()
        UsageTracker.foregroundCandidate = ::isForegroundCandidate
        UsageTracker.activeWindowProvider = ::activeAppWindowPackage
        registerScreenReceiver()
        scope.launch {
            UsageTracker.ensureLoaded(applicationContext)
            refreshSystemState()
        }
        // Pas de boucle permanente : la boucle d'une seconde est annulée dès que le comptage s'arrête.
        scope.launch {
            UsageTracker.state.map { it.counting }.distinctUntilChanged().collect { counting ->
                if (counting) tickJob = launch {
                    while (true) {
                        delay(1000)
                        refreshSystemState()
                        UsageTracker.tick()
                    }
                }
                else tickJob?.cancel()
            }
        }
        // Filet de sécurité : écran allumé, appli surveillée au premier plan mais comptage bloqué par le keyguard.
        scope.launch {
            UsageTracker.state.map { it.screenOn && it.keyguardLocked && it.foregroundPackage in it.packages }
                .distinctUntilChanged().collect { waiting ->
                    if (waiting) lockWatchJob = launch {
                        while (true) {
                            delay(2000)
                            refreshSystemState()
                        }
                    }
                    else lockWatchJob?.cancel()
                }
        }
    }

    /** Relit l'état réel de l'écran et du keyguard (source de vérité : le système, jamais un état mémorisé). */
    private fun refreshSystemState() {
        val interactive = getSystemService(PowerManager::class.java).isInteractive
        UsageTracker.onSystemState(interactive, isKeyguardLocked())
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        // L'état écran/keyguard est relu à chaque événement reçu : garantit la reprise après un déverrouillage manqué.
        refreshSystemState()
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        // Les claviers installés changent rarement : rafraîchis au plus toutes les 30 s.
        if (SystemClock.elapsedRealtime() - lastImeRefresh > 30_000) refreshImePackages()
        UsageTracker.onForegroundChanged(pkg, event.className?.toString())
    }

    private fun isKeyguardLocked() = getSystemService(KeyguardManager::class.java).isKeyguardLocked

    /** Appli lançable ou lanceur par défaut ; résultat mis en cache par package. */
    private fun isForegroundCandidate(pkg: String): Boolean =
        candidateCache.getOrPut(pkg) { pkg in homePackages || packageManager.getLaunchIntentForPackage(pkg) != null }

    private fun refreshHomePackages() {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        homePackages = packageManager.queryIntentActivities(home, 0).map { it.activityInfo.packageName }.toSet()
        candidateCache.clear()
    }

    /** Package de la fenêtre d'application active ou ayant le focus, null si inconnu. */
    @Suppress("DEPRECATION")
    private fun activeAppWindowPackage(): String? {
        val list = windows ?: return null
        var result: String? = null
        for (w in list) {
            if (result == null && w.type == AccessibilityWindowInfo.TYPE_APPLICATION && (w.isActive || w.isFocused)) {
                val root = w.root
                result = root?.packageName?.toString()
                root?.recycle()
            }
            w.recycle()
        }
        return result
    }

    override fun onInterrupt() = Unit

    private fun refreshImePackages() {
        lastImeRefresh = SystemClock.elapsedRealtime()
        val imm = getSystemService(InputMethodManager::class.java) ?: return
        UsageTracker.imePackages = imm.enabledInputMethodList.map { it.packageName }.toSet()
    }

    private fun registerScreenReceiver() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                Log.d("PushBlockA11y", "Broadcast reçu : ${intent.action}")
                when (intent.action) {
                    Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> refreshSystemState()
                    Intent.ACTION_SCREEN_OFF -> UsageTracker.onSystemState(false, isKeyguardLocked())
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        screenReceiver = receiver
    }

    override fun onUnbind(intent: Intent?): Boolean {
        shutdown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        shutdown()
        super.onDestroy()
    }

    private fun shutdown() {
        screenReceiver?.let { unregisterReceiver(it) }
        screenReceiver = null
        scope.cancel()
        UsageTracker.setServiceConnected(false)
    }
}
