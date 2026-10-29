package com.pushblock.app.usage

import android.content.Context
import androidx.datastore.preferences.core.Preferences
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
        )
    }

    suspend fun save(context: Context, s: UsageSnapshot) {
        context.usageDataStore.edit {
            it[USED_MS] = s.usedMs
            it[DAY_EPOCH] = s.dayEpoch
            it[THRESHOLD_MS] = s.thresholdMs
            it[PACKAGES] = s.packages
            it[GRACE_UNTIL_MS] = s.graceUntilMs
        }
    }
}
