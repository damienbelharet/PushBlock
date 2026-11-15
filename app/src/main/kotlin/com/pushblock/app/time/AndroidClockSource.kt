package com.pushblock.app.time

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import java.time.DateTimeException
import java.time.ZoneId

/** SEUL lecteur des horloges du système (§15.1). Seul fichier Android de `time/`. */
class AndroidClockSource(context: Context) : ClockSource {
    private val resolver = context.applicationContext.contentResolver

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
        val bootCount = try {
            Settings.Global.getInt(resolver, Settings.Global.BOOT_COUNT)
        } catch (e: Settings.SettingNotFoundException) {
            null // repli R8 : baisse d'elapsedRealtime
        }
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
}
