package com.pushblock.app.home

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
 * Record de série (jours) sauvegardé dans le DataStore « home » : les statistiques ne gardent que [com.pushblock.app.stats.StatsData.KEEP_DAYS]
 * jours, un record plus ancien serait perdu. Il ne fait que monter ; au premier lancement il reçoit le maximum calculable sur l'historique.
 */
object StreakRecordRepository {
    private val BEST = intPreferencesKey("best_streak")

    private val _record = MutableStateFlow(0)
    val record: StateFlow<Int> = _record.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    suspend fun ensureLoaded(context: Context) {
        val stored = context.applicationContext.homeDataStore.data.first()[BEST] ?: return
        if (stored > _record.value) _record.value = stored
    }

    /** Monte le record à [value] s'il est plus grand, et le sauvegarde. */
    fun raise(context: Context, value: Int) {
        if (value <= _record.value) return
        _record.value = value
        val ctx = context.applicationContext
        ioScope.launch { ctx.homeDataStore.edit { it[BEST] = value } }
    }
}
