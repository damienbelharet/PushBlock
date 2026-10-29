package com.pushblock.app.block

import android.media.AudioManager
import android.media.ToneGenerator
import android.util.Log

/** Bip court à chaque pompe (ToneGenerator sur le flux musique, volume modéré). À libérer avec [release]. */
class PushUpBeeper {
    private var tone: ToneGenerator? = try {
        ToneGenerator(AudioManager.STREAM_MUSIC, VOLUME)
    } catch (e: RuntimeException) {
        Log.w("PushBlock", "ToneGenerator indisponible", e)
        null
    }

    fun beep() {
        tone?.startTone(ToneGenerator.TONE_PROP_BEEP, BEEP_MS)
    }

    fun release() {
        tone?.release()
        tone = null
    }

    companion object {
        private const val VOLUME = 60 // sur 100
        private const val BEEP_MS = 90
        const val GAP_MS = 180L
    }
}
