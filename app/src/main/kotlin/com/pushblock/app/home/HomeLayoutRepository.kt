package com.pushblock.app.home

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal val Context.homeDataStore by preferencesDataStore(name = "home")

/** Disposition de l'Accueil en mémoire (StateFlow) + persistance DataStore « home » ; la logique est dans [HomeLayout]. */
object HomeLayoutRepository {
    private val LAYOUT = stringPreferencesKey("layout")

    private val _layout = MutableStateFlow(HomeLayout.DEFAULT)
    val layout: StateFlow<HomeLayout> = _layout.asStateFlow()

    @Volatile private var loaded = false

    @OptIn(ExperimentalCoroutinesApi::class)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    /** Charge la disposition sauvegardée (idempotent) ; avant, l'Accueil affiche la disposition d'origine. */
    suspend fun ensureLoaded(context: Context) {
        if (loaded) return
        val raw = context.applicationContext.homeDataStore.data.first()[LAYOUT]
        if (loaded) return
        _layout.value = HomeLayout.decode(raw)
        loaded = true
    }

    /** Applique [change] à la disposition courante et la sauvegarde. */
    fun update(context: Context, change: (HomeLayout) -> HomeLayout) {
        val next = change(_layout.value).normalized()
        _layout.value = next
        loaded = true
        val ctx = context.applicationContext
        ioScope.launch { ctx.homeDataStore.edit { it[LAYOUT] = next.encode() } }
    }

    fun reset(context: Context) = update(context) { HomeLayout.DEFAULT }
}
