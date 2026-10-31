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

/** Persistance de [ArenaSeen] dans le DataStore « journey » ; `null` tant que rien n'est chargé (aucune animation d'ici là). */
object ArenaSeenRepository {
    private val SEEN = stringSetPreferencesKey("arenas_seen")
    private val INIT = booleanPreferencesKey("arenas_seen_init")

    private val _state = MutableStateFlow<ArenaSeen?>(null)
    val state: StateFlow<ArenaSeen?> = _state.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    suspend fun ensureLoaded(context: Context) {
        if (_state.value != null) return
        val prefs = context.applicationContext.journeyDataStore.data.first()
        _state.value = ArenaSeen(prefs[SEEN].orEmpty().mapNotNull { n -> Rank.entries.firstOrNull { it.name == n } }.toSet(), prefs[INIT] == true)
    }

    /** Premier lancement de cette version : toutes les arènes déjà atteintes au niveau [level] sont marquées vues (aucune animation en rafale). */
    fun reconcile(context: Context, level: Int) {
        val current = _state.value ?: return
        if (current.initialized) return
        persist(context, current.reconciled(ArenaSeen.reachedRanks(level)))
    }

    fun markSeen(context: Context, rank: Rank) {
        val current = _state.value ?: return
        if (rank in current.seen) return
        persist(context, current.withSeen(rank))
    }

    private fun persist(context: Context, next: ArenaSeen) {
        _state.value = next
        val ctx = context.applicationContext
        ioScope.launch { ctx.journeyDataStore.edit { it[SEEN] = next.seen.map(Rank::name).toSet(); it[INIT] = next.initialized } }
    }
}
