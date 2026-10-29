package com.pushblock.app.usage

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.usageDataStore by preferencesDataStore(name = "usage")

/** Persistance DataStore du minuteur : cumul du jour, date, seuil, packages surveillés, fin de grâce. */
object UsageStore {
    private val USED_MS = longPreferencesKey("used_ms")
    private val DAY_EPOCH = longPreferencesKey("day_epoch")
    private val THRESHOLD_MS = longPreferencesKey("threshold_ms")
    private val PACKAGES = stringSetPreferencesKey("packages")
    private val GRACE_UNTIL_MS = longPreferencesKey("grace_until_ms")
    private val LAST_WALL_MS = longPreferencesKey("last_wall_ms")
    private val LAST_ELAPSED_MS = longPreferencesKey("last_elapsed_ms")
    private val EMERGENCY_LEFT = intPreferencesKey("emergency_left")
    private val EMERGENCY_PER_DAY = intPreferencesKey("emergency_per_day")
    private val CHALLENGES_TODAY = intPreferencesKey("challenges_today")
    private val DISABLE_COUNT = intPreferencesKey("disable_count")
    private val PROTECTION_DOWN = booleanPreferencesKey("protection_down")

    /** null si rien n'a encore été sauvegardé (premier lancement). */
    suspend fun load(context: Context): UsageSnapshot? {
        val p: Preferences = context.usageDataStore.data.first()
        val day = p[DAY_EPOCH] ?: return null
        return UsageSnapshot(
            usedMs = p[USED_MS] ?: 0L,
            dayEpoch = day,
            thresholdMs = p[THRESHOLD_MS] ?: UsageTimer.DEFAULT_THRESHOLD_MS,
            packages = p[PACKAGES] ?: UsageTimer().state().packages,
            graceUntilMs = p[GRACE_UNTIL_MS] ?: 0L,
            lastWallMs = p[LAST_WALL_MS] ?: Long.MIN_VALUE,
            lastElapsedMs = p[LAST_ELAPSED_MS] ?: Long.MIN_VALUE,
            emergencyLeft = p[EMERGENCY_LEFT] ?: -1,
            emergencyPerDay = p[EMERGENCY_PER_DAY] ?: UsageTimer.DEFAULT_EMERGENCY_PER_DAY,
            challengesToday = p[CHALLENGES_TODAY] ?: 0,
        )
    }

    suspend fun save(context: Context, s: UsageSnapshot) {
        context.usageDataStore.edit {
            it[USED_MS] = s.usedMs
            it[DAY_EPOCH] = s.dayEpoch
            it[THRESHOLD_MS] = s.thresholdMs
            it[PACKAGES] = s.packages
            it[GRACE_UNTIL_MS] = s.graceUntilMs
            it[LAST_WALL_MS] = s.lastWallMs
            it[LAST_ELAPSED_MS] = s.lastElapsedMs
            it[EMERGENCY_LEFT] = s.emergencyLeft
            it[EMERGENCY_PER_DAY] = s.emergencyPerDay
            it[CHALLENGES_TODAY] = s.challengesToday
        }
    }

    /** Nombre de désactivations de l'accessibilité détectées. */
    fun disableCount(context: Context): Flow<Int> = context.usageDataStore.data.map { it[DISABLE_COUNT] ?: 0 }

    /**
     * Enregistre l'état de la protection. Le compteur n'augmente qu'à la transition activé -> désactivé
     * (pas à chaque vérification). Renvoie true si le compteur vient d'augmenter.
     */
    suspend fun recordProtection(context: Context, enabled: Boolean): Boolean {
        var incremented = false
        context.usageDataStore.edit {
            val wasDown = it[PROTECTION_DOWN] ?: false
            if (!enabled && !wasDown) {
                it[DISABLE_COUNT] = (it[DISABLE_COUNT] ?: 0) + 1
                incremented = true
            }
            it[PROTECTION_DOWN] = !enabled
        }
        return incremented
    }
}
