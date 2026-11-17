package com.pushblock.app.home

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.pushblock.app.time.ClockState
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

    /**
     * Monte le record à [value] s'il est plus grand, et le sauvegarde. [value] doit être calculé sur le jour de confiance
     * (`HomeUiState.recordToSave`) : null, ou horloge pas encore avancée, = rien (option C : jamais d'écriture sur le repli d'affichage).
     */
    fun raise(context: Context, value: Int?) {
        if (value == null || ClockState.today.value == null) return
        if (value <= _record.value) return
        _record.value = value
        val ctx = context.applicationContext
        ioScope.launch { ctx.homeDataStore.edit { it[BEST] = value } }
    }

    /** Tests : attend la fin des écritures en cours, puis repart d'un record à 0 (singleton de processus). */
    @androidx.annotation.VisibleForTesting
    internal suspend fun resetForTest(context: Context) {
        ioScope.launch { }.join()
        context.applicationContext.homeDataStore.edit { it.remove(BEST) }
        _record.value = 0
    }
}
