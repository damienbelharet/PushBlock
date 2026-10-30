package com.pushblock.app.stats

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

private val Context.statsDataStore by preferencesDataStore(name = "stats")

/** Statistiques en mémoire (StateFlow) + persistance DataStore ; la logique est dans [StatsData]. */
object StatsRepository {
    private val KEY = stringPreferencesKey("days")
    private val _data = MutableStateFlow(StatsData())
    val data: StateFlow<StatsData> = _data.asStateFlow()

    private val dirty = AtomicBoolean(false)
    @Volatile private var loaded = false

    fun todayEpoch(): Long = LocalDate.now().toEpochDay()

    suspend fun ensureLoaded(context: Context) {
        if (loaded) return
        val text = context.applicationContext.statsDataStore.data.first()[KEY].orEmpty()
        if (loaded) return
        // Fusion avec ce qui a pu être compté pendant le chargement.
        val disk = StatsData.decode(text)
        _data.update { mem -> if (mem.days.isEmpty()) disk.purge(todayEpoch()) else mem }
        loaded = true
    }

    fun addUsage(day: Long, pkg: String, ms: Long) {
        _data.update { it.addUsage(day, pkg, ms) }
        dirty.set(true)
    }

    fun addScreenTime(day: Long, pkg: String, ms: Long) {
        _data.update { it.addScreenTime(day, pkg, ms) }
        dirty.set(true)
    }

    fun addChallenge(pushUps: Int) {
        _data.update { it.addChallenge(todayEpoch(), pushUps) }
        dirty.set(true)
    }

    fun addFreeChallenge(pushUps: Int, minutes: Int) {
        _data.update { it.addFreeChallenge(todayEpoch(), pushUps, minutes) }
        dirty.set(true)
    }

    fun addEmergency() {
        _data.update { it.addEmergency(todayEpoch()) }
        dirty.set(true)
    }

    /** Écrit sur disque si quelque chose a changé depuis la dernière écriture (à appeler hors thread principal). */
    suspend fun flush(context: Context) {
        if (!loaded || !dirty.getAndSet(false)) return
        val text = _data.value.encode()
        context.applicationContext.statsDataStore.edit { it[KEY] = text }
    }
}
