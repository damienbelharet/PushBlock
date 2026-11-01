package com.pushblock.app.xp

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Persistance de [LevelSeen] dans le DataStore « journey » (clé `level_seen`). [state] vaut null tant que rien n'est chargé (aucun écran
 * d'ici là). Les mises à jour de l'état en mémoire sont immédiates, l'écriture suit.
 */
object LevelSeenRepository {
    private val KEY = intPreferencesKey("level_seen")

    private val _state = MutableStateFlow<LevelSeen?>(null)
    val state: StateFlow<LevelSeen?> = _state.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    suspend fun ensureLoaded(context: Context) {
        if (_state.value != null) return
        val prefs = context.applicationContext.journeyDataStore.data.first()
        if (_state.value == null) _state.value = LevelSeen(prefs[KEY])
    }

    /** Premier lancement (rien d'enregistré) ou niveau sous le dernier vu (XP remise à zéro) : mise en cohérence sans écran. */
    fun reconcile(context: Context, level: Int) {
        val current = _state.value ?: return
        val next = current.reconciled(level)
        if (next != current) persist(context, next)
    }

    /** Le niveau [level] est vu (écran arrivé à son état final, « Continuer », ou reconstruction de l'XP sans écran). */
    fun acknowledge(context: Context, level: Int) {
        val current = _state.value ?: LevelSeen(null)
        val next = current.acknowledged(level)
        if (next != _state.value) persist(context, next)
    }

    /** XP remise à zéro (outil développeur) : le dernier vu redescend à [level], la remontée suivante sera montrée. */
    fun reset(context: Context, level: Int) = persist(context, LevelSeen(level))

    private fun persist(context: Context, next: LevelSeen) {
        _state.value = next
        val ctx = context.applicationContext
        val v = next.lastSeen ?: return
        ioScope.launch { ctx.journeyDataStore.edit { it[KEY] = v } }
    }

    /** Tests : simule un nouveau démarrage du processus. */
    internal fun resetForTest() { _state.value = null }
}
