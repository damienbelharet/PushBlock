package com.pushblock.app.ui.screen

import android.os.SystemClock
import android.util.Log
import com.pushblock.app.BuildConfig

/**
 * Mesure du délai avant l'écran de fin du défi libre (PLAN_horloge_serie.md §17.7), version DEV seulement : repères dans le journal
 * (`adb logcat -s PushBlockDelai`), en millisecondes depuis le succès (dernière pompe). Temps de fonctionnement (`uptimeMillis`) :
 * une durée, jamais une heure ni un jour.
 */
internal object FreeChallengeTiming {
    private const val TAG = "PushBlockDelai"
    @Volatile private var startMs = -1L

    fun mark(step: String, end: Boolean = false) {
        if (!BuildConfig.DEBUG) return
        val now = SystemClock.uptimeMillis()
        if (step == "succès") startMs = now
        val since = if (startMs < 0) -1L else now - startMs
        Log.i(TAG, "$step +$since ms")
        if (end) startMs = -1L
    }
}
