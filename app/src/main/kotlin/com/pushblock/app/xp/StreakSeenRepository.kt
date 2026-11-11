package com.pushblock.app.xp

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Dernière série (flamme de l'Accueil) VUE : [value] null = rien d'enregistré. */
data class StreakSeen(val value: Int?)

/**
 * Persistance de la dernière série vue dans le DataStore « journey » (clé `streak_seen`). Même garantie que [LevelSeenRepository] / [XpShownRepository] :
 * toute écriture est suspend et attendue, puis seulement alors publiée, dans l'ordre (verrou). [state] vaut null tant que rien n'est chargé.
 * (Cette valeur ne sert qu'à la FLAMME ; l'état « déjà joué » de la session vit dans `HomeSessionViewModel`, pas ici.)
 */
object StreakSeenRepository {
    private val KEY = intPreferencesKey("streak_seen")

    private val _state = MutableStateFlow<StreakSeen?>(null)
    val state: StateFlow<StreakSeen?> = _state.asStateFlow()
    private val writeLock = Mutex()

    suspend fun ensureLoaded(context: Context) {
        if (_state.value != null) return
        val prefs = context.applicationContext.journeyDataStore.data.first()
        if (_state.value == null) _state.value = StreakSeen(prefs[KEY]?.takeIf { it >= 0 })
    }

    /** La série [value] a été vue : écrite, puis publiée. Renvoie une fois écrit. */
    suspend fun acknowledge(context: Context, value: Int) {
        writeLock.withLock {
            if (_state.value?.value == value) return
            context.applicationContext.journeyDataStore.edit { it[KEY] = value }
            _state.value = StreakSeen(value)
        }
    }

    /** Tests : attend la fin des écritures en cours. */
    internal suspend fun flush() { writeLock.withLock { } }

    /** Tests : simule un nouveau démarrage du processus (mémoire seulement). */
    @androidx.annotation.VisibleForTesting
    internal fun resetForTest() { _state.value = null }
}
