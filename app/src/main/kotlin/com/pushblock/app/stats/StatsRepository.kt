package com.pushblock.app.stats

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pushblock.app.home.HomeLogic
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.statsDataStore by preferencesDataStore(name = "stats")

/** Statistiques en mémoire (StateFlow) + persistance DataStore ; la logique est dans [StatsData]. */
object StatsRepository {
    private val KEY = stringPreferencesKey("days")
    private val _data = MutableStateFlow(StatsData())
    val data: StateFlow<StatsData> = _data.asStateFlow()

    private val dirty = AtomicBoolean(false)
    @Volatile private var loaded = false
    private val loadLock = Mutex()

    fun todayEpoch(): Long = LocalDate.now().toEpochDay()

    /** Tests : repart d'un dépôt vide, non chargé (le dépôt est un singleton de processus). */
    @androidx.annotation.VisibleForTesting
    internal fun resetForTest() {
        _data.value = StatsData()
        dirty.set(false)
        loaded = false
    }

    /**
     * Charge le disque (idempotent, un seul chargement à la fois). P4 : ce qui a été compté en mémoire avant la fin du chargement
     * (événements du service reçus pendant la lecture) est FUSIONNÉ jour par jour avec le disque, jamais à sa place.
     */
    suspend fun ensureLoaded(context: Context) {
        if (loaded) return
        loadLock.withLock {
            if (loaded) return
            val text = context.applicationContext.statsDataStore.data.first()[KEY].orEmpty()
            val disk = StatsData.decode(text)
            _data.update { mem -> disk.mergedWith(mem).purge(todayEpoch()) }
            loaded = true
        }
    }

    fun addUsage(day: Long, pkg: String, ms: Long, endMs: Long = System.currentTimeMillis()) {
        _data.update { it.addUsage(day, pkg, ms, endMs) }
        dirty.set(true)
    }

    fun addScreenTime(day: Long, pkg: String, ms: Long, endMs: Long = System.currentTimeMillis()) {
        _data.update { it.addScreenTime(day, pkg, ms, endMs) }
        dirty.set(true)
    }

    /** Renvoie l'instant enregistré du défi (clé d'XP `pushups:<instant>`). */
    fun addChallenge(pushUps: Int): Long {
        val atMs = System.currentTimeMillis()
        _data.update { it.addChallenge(todayEpoch(), pushUps, atMs = atMs) }
        dirty.set(true)
        return atMs
    }

    /** Renvoie l'instant enregistré du défi libre (clé d'XP `pushups:<instant>`). */
    fun addFreeChallenge(pushUps: Int, minutes: Int): Long {
        val atMs = System.currentTimeMillis()
        _data.update { it.addFreeChallenge(todayEpoch(), pushUps, minutes, atMs) }
        dirty.set(true)
        return atMs
    }

    /** Clôture les jours passés non encore figés avec les limites en vigueur (voir [StatsData.freezeBefore]). */
    fun freezeBefore(today: Long, screenLimitMs: Long, appLimits: Map<String, Long>, pushGoal: Int, eligibleApps: Set<String>? = null) {
        var changed = false
        _data.update {
            val next = it.freezeBefore(today, screenLimitMs, appLimits, pushGoal, eligibleApps, HomeLogic::dayValid)
            changed = next !== it
            next
        }
        if (changed) dirty.set(true)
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
