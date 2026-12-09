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
import com.pushblock.app.block.BlockActivity
import com.pushblock.app.block.BlockController
import com.pushblock.app.block.BlockSettings
import com.pushblock.app.block.ChallengeProgression
import com.pushblock.app.block.BlockUiState
import com.pushblock.app.settings.AppLabels
import com.pushblock.app.time.ClockState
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
    private var lastLaunchMs = 0L
    private var fallbackJob: Job? = null
    private var overlay: BlockOverlay? = null
    private var overlayShownAtMs = 0L
    private var overlayForeground: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        ServiceJournal.record(applicationContext, "onServiceConnected")
        UsageTracker.setServiceConnected(true)
        scope.launch { OverlayPreview.requests.collect { showPreviewOverlay() } }
        refreshImePackages()
        refreshHomePackages()
        UsageTracker.foregroundCandidate = ::isForegroundCandidate
        // Temps d'écran total : ni le lanceur ni PushBlock (exclu par UsageTracker) ne comptent.
        UsageTracker.screenTimeExcluded = { it in homePackages }
        UsageTracker.activeWindowProvider = ::activeAppWindowPackage
        registerScreenReceiver()
        // Si le démarrage est refusé, MainActivity.onResume réessaie quand l'appli passe au premier plan.
        MonitorForegroundService.start(applicationContext)
        scope.launch { ProtectionMonitor.check(applicationContext) } // efface l'alerte « Protection désactivée »
        scope.launch {
            UsageTracker.ensureLoaded(applicationContext)
            BlockSettings.ensureLoaded(applicationContext)
            refreshSystemState()
            checkBlock()
        }
        // Pas de boucle permanente : la boucle d'une seconde est annulée dès que le comptage s'arrête.
        scope.launch {
            UsageTracker.state.map { it.counting }.distinctUntilChanged().collect { counting ->
                if (counting) tickJob = launch {
                    while (true) {
                        delay(1000)
                        ClockProbe.begin("tick") // Q31 (DEV) : lectures d'horloge d'un tick
                        try {
                            // Q31 : état écran / keyguard et seconde comptée sous un seul avancement (un seul read()).
                            UsageTracker.serviceTick(getSystemService(PowerManager::class.java).isInteractive, isKeyguardLocked())
                        } finally {
                            ClockProbe.end()
                        }
                        checkBlock()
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
        ClockProbe.begin("événement") // Q31 (DEV) : lectures d'horloge d'un événement, quel que soit son type
        try {
            // L'état écran/keyguard est relu à chaque événement reçu : garantit la reprise après un déverrouillage manqué.
            refreshSystemState()
            if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
            val pkg = event.packageName?.toString() ?: return
            // Les claviers installés changent rarement : rafraîchis au plus toutes les 30 s.
            if (SystemClock.elapsedRealtime() - lastImeRefresh > 30_000) refreshImePackages()
            UsageTracker.onForegroundChanged(pkg, event.className?.toString())
        } finally {
            ClockProbe.end()
        }
        checkBlock()
    }

    /** Lance le blocage si nécessaire : appelé à chaque événement de fenêtre et à chaque tick (pas seulement au franchissement du seuil). */
    private fun checkBlock() {
        val s = UsageTracker.state.value
        // elapsedRealtime : grâce, joker, anti-rebond et délai de la surcouche (Q25 : jamais l'heure murale).
        val now = ClockState.elapsedNow()
        overlay?.let { o ->
            // La surcouche disparaît si le blocage n'est plus requis, ou si l'utilisateur a quitté l'écran (Accueil...).
            if (o.isShown && (s.blockTarget(now) == null || (now - overlayShownAtMs > OVERLAY_SETTLE_MS && s.foregroundPackage != overlayForeground))) {
                o.hide()
            }
        }
        if (!s.screenOn || s.keyguardLocked) return
        val fg = s.foregroundPackage
        if (!BlockController.shouldLaunch(fg, s.blocked, if (fg == null) 0L else s.graceEndElapsed(fg), now, BlockUiState.isShown(), lastLaunchMs)) return
        lastLaunchMs = now
        launchBlockActivity()
    }

    /** Chemin principal : startActivity depuis le service. Plan B si le lancement échoue ou n'aboutit pas en 1,5 s. */
    private fun launchBlockActivity() {
        Log.i(TAG, "Blocage requis (premier plan ${UsageTracker.state.value.foregroundPackage}) : lancement de l'activité")
        try {
            startActivity(Intent(this, BlockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        } catch (e: Exception) {
            fallbackToOverlay("startActivity a échoué : ${e.javaClass.simpleName} ${e.message}")
            return
        }
        fallbackJob?.cancel()
        fallbackJob = scope.launch {
            delay(LAUNCH_CHECK_MS)
            val active = activeAppWindowPackage()
            when {
                BlockController.launchSucceeded(active, packageName) || BlockUiState.activityVisible ->
                    Log.i(TAG, "Chemin utilisé : ACTIVITÉ (fenêtre active = $active)")
                UsageTracker.state.value.blockTarget(ClockState.elapsedNow()) == null ->Log.i(TAG, "Blocage plus requis, plan B inutile")
                else -> fallbackToOverlay("fenêtre active = $active 1,5 s après startActivity")
            }
        }
    }

    /** Plan B : Accueil puis surcouche d'accessibilité plein écran. */
    private fun fallbackToOverlay(reason: String) {
        Log.w(TAG, "Chemin utilisé : SURCOUCHE (plan B) — $reason")
        performGlobalAction(GLOBAL_ACTION_HOME)
        fallbackJob?.cancel()
        fallbackJob = scope.launch {
            delay(OVERLAY_DELAY_MS)
            val o = overlay ?: BlockOverlay(this@PushBlockAccessibilityService, { startChallengeFromOverlay() }, { emergencyFromOverlay() }).also { overlay = it }
            overlayShownAtMs = ClockState.elapsedNow() // comparé au même `now` (elapsed) dans checkBlock
            overlayForeground = UsageTracker.state.value.foregroundPackage
            showOverlay(o)
        }
    }

    private var previewOverlay: BlockOverlay? = null

    /** Aperçu du panneau développeur : surcouche 5 s ou jusqu'à un appui, sans rien bloquer ni toucher au minuteur. */
    private fun showPreviewOverlay() {
        previewOverlay?.hide()
        val p = BlockOverlay(this, { previewOverlay?.hide() }, { previewOverlay?.hide() }).also { previewOverlay = it }
        p.show(10, "Défi 1 sur 4", "Instagram", preview = true)
        scope.launch { delay(5_000L); if (previewOverlay === p) p.hide() }
    }

    /** Affiche la surcouche avec le nombre exact de pompes requis (difficulté progressive comprise). */
    private fun showOverlay(o: BlockOverlay) {
        val config = BlockSettings.config.value
        val s = UsageTracker.state.value
        val done = s.challengesToday
        val app = s.blockTarget(ClockState.elapsedNow())?.let { AppLabels.of(it) }
        o.show(config.requiredFor(done), ChallengeProgression.label(done, config.progressive), app)
    }

    /** Bouton de la surcouche : ouvre le défi (la surcouche est une fenêtre visible de l'appli). */
    private fun startChallengeFromOverlay() {
        overlay?.hide()
        try {
            startActivity(Intent(this, BlockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
            Log.i(TAG, "Surcouche : défi ouvert depuis le bouton")
        } catch (e: Exception) {
            Log.e(TAG, "Surcouche : impossible d'ouvrir le défi", e)
            overlay?.let { showOverlay(it) }
        }
    }

    /** Déblocage d'urgence confirmé sur la surcouche : grâce de l'appli bloquée seulement, sans remise à zéro de son cumul. */
    private fun emergencyFromOverlay() {
        val pkg = UsageTracker.state.value.blockTarget(ClockState.elapsedNow())
        scope.launch {
            // Attend la fin du chargement du minuteur (jamais ignoré).
            val ok = pkg != null && UsageTracker.useEmergency(pkg, BlockSettings.config.value.emergencyMs)
            Log.i(TAG, "Déblocage d'urgence (surcouche) : ${if (ok) "accordé" else "refusé, plus d'urgence"}")
            if (ok) overlay?.hide()
        }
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

    override fun onInterrupt() {
        ServiceJournal.record(applicationContext, "onInterrupt")
    }

    private companion object {
        const val TAG = "PushBlockA11y"
        const val LAUNCH_CHECK_MS = 1_500L
        const val OVERLAY_DELAY_MS = 300L
        const val OVERLAY_SETTLE_MS = 1_500L
    }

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
                    Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED ->
                        UsageTracker.onClockEvent("${intent.action} : heure ou fuseau modifié")
                    Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> refreshSystemState()
                    Intent.ACTION_SCREEN_OFF -> {
                        UsageTracker.onSystemState(false, isKeyguardLocked())
                        overlay?.hide()
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        screenReceiver = receiver
    }

    override fun onUnbind(intent: Intent?): Boolean {
        ServiceJournal.record(applicationContext, "onUnbind")
        shutdown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        ServiceJournal.record(applicationContext, "onDestroy")
        shutdown()
        super.onDestroy()
    }

    private fun shutdown() {
        overlay?.hide()
        overlay = null
        previewOverlay?.hide()
        previewOverlay = null
        screenReceiver?.let { unregisterReceiver(it) }
        screenReceiver = null
        scope.cancel()
        UsageTracker.setServiceConnected(false)
        MonitorForegroundService.stop(applicationContext)
    }
}
