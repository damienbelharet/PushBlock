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

/**
 * Persistance de [LevelSeen] dans le DataStore « journey » (clé `level_seen`). [state] vaut null tant que rien n'est chargé (aucun écran
 * d'ici là). Les mises à jour de l'état en mémoire sont immédiates, l'écriture suit.
 */
object LevelSeenRepository {
    private val KEY = intPreferencesKey("level_seen")

    private val _state = MutableStateFlow<LevelSeen?>(null)
    val state: StateFlow<LevelSeen?> = _state.asStateFlow()

    /**
     * Toute écriture est **suspend et attendue** : l'appelant ne continue qu'une fois la valeur écrite dans le DataStore, puis seulement alors
     * l'état en mémoire est publié (« publié » implique « durable » : tuer l'appli juste après ne peut plus rejouer une montée déjà vue).
     * Le verrou sérialise les écritures dans l'ordre ; aucune n'est lancée en arrière-plan par ce dépôt.
     */
    private val writeLock = Mutex()

    suspend fun ensureLoaded(context: Context) {
        if (_state.value != null) return
        val prefs = context.applicationContext.journeyDataStore.data.first()
        if (_state.value == null) _state.value = LevelSeen(prefs[KEY])
    }

    /** Premier lancement (rien d'enregistré) ou niveau sous le dernier vu (XP remise à zéro) : mise en cohérence sans écran. */
    suspend fun reconcile(context: Context, level: Int) {
        writeLock.withLock {
            val current = _state.value ?: return
            val next = current.reconciled(level)
            if (next != current) persist(context, next)
        }
    }

    /** Le niveau [level] est vu (écran arrivé à son état final, « Continuer », ou reconstruction de l'XP sans écran). Renvoie une fois écrit. */
    suspend fun acknowledge(context: Context, level: Int) {
        writeLock.withLock {
            val current = _state.value ?: LevelSeen(null)
            val next = current.acknowledged(level)
            if (next != _state.value) persist(context, next)
        }
    }

    /** XP remise à zéro (outil développeur) : le dernier vu redescend à [level], la remontée suivante sera montrée. Renvoie une fois écrit. */
    suspend fun reset(context: Context, level: Int) {
        writeLock.withLock { persist(context, LevelSeen(level)) }
    }

    /** Écrit puis publie (appelé sous [writeLock]). */
    private suspend fun persist(context: Context, next: LevelSeen) {
        val v = next.lastSeen
        if (v != null) context.applicationContext.journeyDataStore.edit { it[KEY] = v }
        _state.value = next
    }

    /** Tests : attend la fin des écritures en cours (même rôle que [XpRepository.flush]). */
    internal suspend fun flush() { writeLock.withLock { } }

    /** Tests : simule un nouveau démarrage du processus. */
    @androidx.annotation.VisibleForTesting
    internal fun resetForTest() { _state.value = null }
}
