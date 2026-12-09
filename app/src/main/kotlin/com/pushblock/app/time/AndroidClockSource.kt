package com.pushblock.app.time

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import java.time.DateTimeException
import java.time.ZoneId

/** SEUL lecteur des horloges du système (§15.1). Seul fichier Android de `time/`. */
class AndroidClockSource(context: Context, bootCountReader: (() -> Int?)? = null) : ClockSource {
    private val app = context.applicationContext
    private val resolver = app.contentResolver

    /** Lecture du numéro de démarrage (remplaçable par les tests, Q31). */
    private val readBootCount: () -> Int? = bootCountReader ?: {
        try {
            Settings.Global.getInt(resolver, Settings.Global.BOOT_COUNT)
        } catch (e: Settings.SettingNotFoundException) {
            null // repli R8 : baisse d'elapsedRealtime
        }
    }

    /**
     * Q31 : numéro de démarrage lu UNE fois par processus (un redémarrage du téléphone tue le processus : il ne peut pas changer pendant sa vie ;
     * illisible = null, gardé aussi). L'heure réseau, elle, reste lue à chaque lecture.
     */
    private val bootCountOnce: Int? by lazy { readBootCount() }

    override fun read(): ClockReading {
        val api = Build.VERSION.SDK_INT
        // Heure réseau (API 33+) : appel au système à chaque avancement (Q31, coût mesuré en phase 6).
        val network = if (api >= TrustedClock.NETWORK_TIME_MIN_API) {
            try {
                SystemClock.currentNetworkTimeClock().millis()
            } catch (e: DateTimeException) {
                null
            }
        } else {
            null
        }
        val bootCount = bootCountOnce
        val autoTime = api < TrustedClock.NETWORK_TIME_MIN_API && Settings.Global.getInt(resolver, Settings.Global.AUTO_TIME, 0) == 1
        return ClockReading(
            wallMs = System.currentTimeMillis(),
            elapsedMs = SystemClock.elapsedRealtime(),
            bootCount = bootCount,
            zone = ZoneId.systemDefault(), // lu à chaque lecture (R6)
            networkMs = network,
            autoTimeEnabled = autoTime,
            apiLevel = api,
        )
    }

    override fun elapsedMs(): Long = SystemClock.elapsedRealtime()

    /**
     * Dernière mort du processus principal (minSdk 31 : `getHistoricalProcessExitReasons`), heure murale de l'événement convertie en
     * elapsedRealtime avec UNE lecture des horloges ([read]). Les autres processus du paquet (ML Kit) sont écartés. Échec : null.
     */
    override fun lastDeathElapsedMs(): Long? = try {
        val am = app.getSystemService(ActivityManager::class.java)
        val main = app.applicationInfo.processName
        val info = am?.getHistoricalProcessExitReasons(app.packageName, 0, 8)?.firstOrNull { it.processName == main }
        info?.let { val r = read(); r.elapsedMs - (r.wallMs - it.timestamp) }
    } catch (e: RuntimeException) {
        null
    }
}
