package com.pushblock.app.block

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pushblock.app.pushup.ViewMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val Context.blockDataStore by preferencesDataStore(name = "block")

/** Réglages du blocage : pompes requises, durée de grâce, dernier mode du défi (FACE par défaut). */
data class BlockConfig(
    val requiredPushUps: Int = DEFAULT_PUSHUPS,
    /** Objectif quotidien de pompes (réglage actif, non persisté ici). */
    val dailyGoal: Int = com.pushblock.app.settings.AppSettings.DEFAULT_DAILY_GOAL,
    /** Objectif hebdomadaire de pompes effectif (auto = quotidien × 7). */
    val weeklyGoal: Int = com.pushblock.app.settings.AppSettings.DEFAULT_DAILY_GOAL * 7,
    val graceMs: Long = DEFAULT_GRACE_MS,
    /** Durée de la grâce d'un déblocage d'urgence. */
    val emergencyMs: Long = DEFAULT_EMERGENCY_MS,
    val lastMode: ViewMode = ViewMode.FRONT,
    /** Réglages actifs poussés par SettingsRepository (non persistés ici : le réglage fait foi). */
    val progressive: Boolean = false,
    val beep: Boolean = false,
) {
    /** Pompes exigées pour le prochain défi, selon les défis déjà réussis aujourd'hui. */
    fun requiredFor(challengesToday: Int) = ChallengeProgression.required(requiredPushUps, challengesToday, progressive)

    companion object {
        const val DEFAULT_PUSHUPS = 10
        /** Un défi réussi remet le cumul à 0 (donc 15 min avant le prochain blocage) : pas de grâce par défaut. */
        const val DEFAULT_GRACE_MS = 0L
        const val DEFAULT_EMERGENCY_MS = 5 * 60 * 1000L
    }
}

object BlockSettings {
    private val REQUIRED = intPreferencesKey("required_pushups")
    private val GRACE_MS = longPreferencesKey("grace_ms")
    private val EMERGENCY_MS = longPreferencesKey("emergency_ms")
    private val MODE = stringPreferencesKey("last_mode")

    private val _config = MutableStateFlow(BlockConfig())
    val config: StateFlow<BlockConfig> = _config.asStateFlow()

    private var loaded = false

    @OptIn(ExperimentalCoroutinesApi::class)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    /** Recharge les réglages sauvegardés (idempotent). */
    suspend fun ensureLoaded(context: Context) {
        if (loaded) return
        val p = context.applicationContext.blockDataStore.data.first()
        if (loaded) return
        loaded = true
        _config.value = BlockConfig(
            requiredPushUps = p[REQUIRED] ?: BlockConfig.DEFAULT_PUSHUPS,
            graceMs = p[GRACE_MS] ?: BlockConfig.DEFAULT_GRACE_MS,
            emergencyMs = p[EMERGENCY_MS] ?: BlockConfig.DEFAULT_EMERGENCY_MS,
            lastMode = p[MODE]?.let { runCatching { ViewMode.valueOf(it) }.getOrNull() } ?: ViewMode.FRONT,
        )
    }

    /** Réglages actifs (écran Réglages) : pompes par défi, durée d'urgence, mode de départ du défi. */
    fun applyActive(context: Context?, a: com.pushblock.app.settings.AppSettings) {
        val change: (BlockConfig) -> BlockConfig = {
            it.copy(
                requiredPushUps = a.pushUps, dailyGoal = a.dailyGoal, weeklyGoal = a.effectiveWeeklyGoal, emergencyMs = a.emergencyMin * 60_000L, lastMode = a.defaultMode,
                progressive = a.progressive, beep = a.beep,
            )
        }
        if (context != null) update(context, change) else _config.update(change)
    }

    fun update(context: Context, transform: (BlockConfig) -> BlockConfig) {
        _config.update(transform)
        val ctx = context.applicationContext
        val c = _config.value
        ioScope.launch {
            ctx.blockDataStore.edit {
                it[REQUIRED] = c.requiredPushUps
                it[GRACE_MS] = c.graceMs
                it[EMERGENCY_MS] = c.emergencyMs
                it[MODE] = c.lastMode.name
            }
        }
    }
}
