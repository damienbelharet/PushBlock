package com.pushblock.app.service

import android.os.Looper
import android.util.Log
import com.pushblock.app.BuildConfig
import com.pushblock.app.time.ClockReading
import com.pushblock.app.time.ClockSource
import com.pushblock.app.time.ClockState
import com.pushblock.app.time.ReadCost

/**
 * Repères DEV de l'horloge et mesure Q31 (PLAN_horloge_serie.md §18.1), version DEV seulement, dans le journal
 * (`adb logcat -s PushBlockHorloge`). Aucun changement de comportement : la source mesurée rend la lecture telle quelle.
 */
internal object ClockProbe {
    private const val TAG = "PushBlockHorloge"
    private val cost = ReadCost()

    /** Appelé une fois au démarrage du processus : repères de [ClockState] branchés sur le journal, source enveloppée par la mesure. */
    fun install(source: ClockSource): ClockSource {
        if (!BuildConfig.DEBUG) return source
        ClockState.marker = { Log.i(TAG, it) }
        return Timed(source)
    }

    /** Début d'un groupe de lectures (« tick », « événement ») sur le thread courant. */
    fun begin(kind: String) {
        if (BuildConfig.DEBUG) cost.begin(kind, Thread.currentThread().id)
    }

    fun end() {
        if (BuildConfig.DEBUG) cost.end(Thread.currentThread().id)
    }

    /** Mesure de durée (une durée, jamais une heure ni un jour). */
    private class Timed(private val inner: ClockSource) : ClockSource {
        override fun read(): ClockReading {
            val t0 = System.nanoTime()
            val r = inner.read()
            val ns = System.nanoTime() - t0
            cost.onRead(ns, Thread.currentThread().id, Looper.getMainLooper().isCurrentThread, r.elapsedMs).forEach { Log.i(TAG, it) }
            return r
        }

        override fun elapsedMs(): Long = inner.elapsedMs()

        override fun lastDeathElapsedMs(): Long? = inner.lastDeathElapsedMs()
    }
}
