package com.pushblock.app.xp

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.Preferences
import com.pushblock.app.mouvement.XpPos
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Surfaces qui montrent une barre d'XP animée depuis « la dernière valeur vue » (une mémoire par surface). */
enum class XpSurface(val key: String) { HOME("home"), PARCOURS("parcours") }

/**
 * Dernière valeur d'XP VUE sur chaque surface (niveau + XP dans le niveau), dans le DataStore « journey » (clés `shown_<surface>_level` et
 * `_into`). [state] vaut null tant que rien n'est chargé. Même garantie que [LevelSeenRepository] : toute écriture est suspend et attendue,
 * puis seulement alors publiée, dans l'ordre (verrou).
 */
object XpShownRepository {
    private fun levelKey(s: XpSurface) = intPreferencesKey("shown_${s.key}_level")
    private fun intoKey(s: XpSurface) = intPreferencesKey("shown_${s.key}_into")

    private val _state = MutableStateFlow<Map<XpSurface, XpPos>?>(null)
    val state: StateFlow<Map<XpSurface, XpPos>?> = _state.asStateFlow()
    private val writeLock = Mutex()

    suspend fun ensureLoaded(context: Context) {
        if (_state.value != null) return
        val prefs = context.applicationContext.journeyDataStore.data.first()
        if (_state.value == null) _state.value = read(prefs)
    }

    private fun read(prefs: Preferences): Map<XpSurface, XpPos> = buildMap {
        XpSurface.entries.forEach { s ->
            val level = prefs[levelKey(s)]
            val into = prefs[intoKey(s)]
            if (level != null && into != null && level >= 1 && into >= 0) put(s, XpPos(level, into))
        }
    }

    /** Dernière valeur vue sur [surface] (null : rien d'enregistré, ou pas encore chargé). */
    fun entry(surface: XpSurface): XpPos? = _state.value?.get(surface)

    /** [pos] a été vue sur [surface] : écrite, puis publiée. Renvoie une fois écrit. */
    suspend fun acknowledge(context: Context, surface: XpSurface, pos: XpPos) {
        writeLock.withLock {
            val current = _state.value ?: emptyMap()
            if (current[surface] == pos) return
            context.applicationContext.journeyDataStore.edit {
                it[levelKey(surface)] = pos.level
                it[intoKey(surface)] = pos.into
            }
            _state.value = current + (surface to pos)
        }
    }

    /** XP remise à zéro (outil développeur) : la dernière valeur vue de TOUTES les surfaces repart de [pos]. Renvoie une fois écrit, avant la publication de l'XP. */
    suspend fun reset(context: Context, pos: XpPos) {
        writeLock.withLock {
            context.applicationContext.journeyDataStore.edit {
                XpSurface.entries.forEach { s -> it[levelKey(s)] = pos.level; it[intoKey(s)] = pos.into }
            }
            _state.value = XpSurface.entries.associateWith { pos }
        }
    }

    /** Tests : attend la fin des écritures en cours. */
    internal suspend fun flush() { writeLock.withLock { } }

    /** Tests : simule un nouveau démarrage du processus. */
    @androidx.annotation.VisibleForTesting
    internal fun resetForTest() { _state.value = null }
}
