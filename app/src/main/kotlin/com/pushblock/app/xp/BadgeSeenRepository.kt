package com.pushblock.app.xp

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Persistance de [BadgeSeen] (DataStore « journey ») ; `null` tant que rien n'est chargé (aucun rebond d'ici là). */
object BadgeSeenRepository {
    private val SEEN = stringSetPreferencesKey("badge_tiers_seen")
    private val INIT = booleanPreferencesKey("badge_tiers_seen_init")

    private val _state = MutableStateFlow<BadgeSeen?>(null)
    val state: StateFlow<BadgeSeen?> = _state.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    suspend fun ensureLoaded(context: Context) {
        if (_state.value != null) return
        val prefs = context.applicationContext.journeyDataStore.data.first()
        _state.value = BadgeSeen(prefs[SEEN].orEmpty().mapNotNull { BadgeFamilies.parse("badge:$it") }.toSet(), prefs[INIT] == true)
    }

    /** Premier lancement de cette version : les paliers déjà obtenus sont marqués vus. */
    fun reconcile(context: Context, obtained: Set<TierId>) {
        val current = _state.value ?: return
        if (current.initialized) return
        persist(context, current.reconciled(obtained))
    }

    fun markFamilySeen(context: Context, family: String, obtained: Set<TierId>) {
        val current = _state.value ?: return
        persist(context, current.withFamilySeen(family, obtained))
    }

    private fun persist(context: Context, next: BadgeSeen) {
        if (next == _state.value) return
        _state.value = next
        val ctx = context.applicationContext
        ioScope.launch { ctx.journeyDataStore.edit { it[SEEN] = next.seen.map { t -> "${t.family}:${t.n}" }.toSet(); it[INIT] = next.initialized } }
    }
}
