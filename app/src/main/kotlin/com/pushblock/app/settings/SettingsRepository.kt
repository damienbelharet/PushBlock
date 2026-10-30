package com.pushblock.app.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pushblock.app.block.BlockSettings
import com.pushblock.app.pushup.ViewMode
import com.pushblock.app.usage.UsageTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

/**
 * Réglages actifs / demandés (voir [SettingsState]) persistés dans DataStore "settings". Les réglages actifs sont
 * poussés vers le minuteur ([UsageTracker]) et vers [BlockSettings] ; ils font foi au rechargement.
 */
object SettingsRepository {
    private val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
    private val HAS_DATA = booleanPreferencesKey("has_data")

    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    private val _onboardingDone = MutableStateFlow<Boolean?>(null)
    /** null tant que non chargé. */
    val onboardingDone: StateFlow<Boolean?> = _onboardingDone.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    private var raw: Preferences? = null

    /** Lit le disque (hors verrou du minuteur). Idempotent. */
    suspend fun readDisk(context: Context) {
        if (raw != null) return
        raw = context.applicationContext.settingsDataStore.data.first()
    }

    /**
     * Installe l'état de départ : réglages sauvegardés, sinon reprise des valeurs existantes ([legacy]).
     * Appelé par [UsageTracker] sous son verrou, AVANT la restauration du minuteur (le minuit peut appliquer l'attente).
     */
    fun install(context: Context, legacy: AppSettings, forbidden: Set<String> = emptySet()) {
        val p = raw
        _onboardingDone.value = p?.get(ONBOARDING_DONE) ?: false
        val loaded = if (p != null && p[HAS_DATA] == true) SettingsState(read(p, "a_"), read(p, "r_")) else SettingsState(legacy.clamped())
        // Applis interdites déjà cochées en stockage : retirées silencieusement (et le stockage corrigé).
        val clean = loaded.withoutPackages(forbidden)
        _state.value = clean
        if (clean != loaded) persist(context, clean)
    }

    /** Appelé au vrai minuit par le minuteur : l'attente devient active. Renvoie les réglages du minuteur. */
    fun applyMidnight(context: Context?): TimerSettings {
        val s = _state.value.applyMidnight()
        _state.value = s
        context?.let { persist(it, s) }
        BlockSettings.applyActive(context, s.active)
        return s.active.timerSettings()
    }

    /** Demande de changement depuis l'écran Réglages : durcissements immédiats, assouplissements en attente. */
    fun request(context: Context, desired: AppSettings) {
        val s = _state.value.request(desired).withoutPackages(MonitorableApps.forbidden(context))
        _state.value = s
        persist(context, s)
        BlockSettings.applyActive(context, s.active)
        UsageTracker.applySettings(s.active.timerSettings())
    }

    fun markOnboardingDone(context: Context) {
        _onboardingDone.value = true
        val ctx = context.applicationContext
        ioScope.launch { ctx.settingsDataStore.edit { it[ONBOARDING_DONE] = true } }
    }

    private fun persist(context: Context, s: SettingsState) {
        val ctx = context.applicationContext
        ioScope.launch {
            ctx.settingsDataStore.edit {
                it[HAS_DATA] = true
                write(it, "a_", s.active)
                write(it, "r_", s.requested)
            }
        }
    }

    private fun write(p: androidx.datastore.preferences.core.MutablePreferences, k: String, a: AppSettings) {
        p[stringSetPreferencesKey(k + "apps")] = encodeApps(a.apps)
        p[intPreferencesKey(k + "pushups")] = a.pushUps
        p[intPreferencesKey(k + "daily_goal")] = a.dailyGoal
        p[intPreferencesKey(k + "weekly_goal")] = a.weeklyGoal
        p[intPreferencesKey(k + "emergency_per_day")] = a.emergencyPerDay
        p[intPreferencesKey(k + "emergency_min")] = a.emergencyMin
        p[stringPreferencesKey(k + "mode")] = a.defaultMode.name
        p[booleanPreferencesKey(k + "progressive")] = a.progressive
        p[booleanPreferencesKey(k + "beep")] = a.beep
        p[intPreferencesKey(k + "screen_limit_min")] = a.screenLimitMin
    }

    private fun read(p: Preferences, k: String): AppSettings {
        val d = AppSettings()
        return AppSettings(
            apps = readApps(p, k) ?: d.apps,
            pushUps = p[intPreferencesKey(k + "pushups")] ?: d.pushUps,
            dailyGoal = p[intPreferencesKey(k + "daily_goal")] ?: d.dailyGoal,
            weeklyGoal = p[intPreferencesKey(k + "weekly_goal")] ?: d.weeklyGoal,
            emergencyPerDay = p[intPreferencesKey(k + "emergency_per_day")] ?: d.emergencyPerDay,
            emergencyMin = p[intPreferencesKey(k + "emergency_min")] ?: d.emergencyMin,
            defaultMode = p[stringPreferencesKey(k + "mode")]?.let { runCatching { ViewMode.valueOf(it) }.getOrNull() } ?: d.defaultMode,
            progressive = p[booleanPreferencesKey(k + "progressive")] ?: d.progressive,
            beep = p[booleanPreferencesKey(k + "beep")] ?: d.beep,
            screenLimitMin = p[intPreferencesKey(k + "screen_limit_min")] ?: d.screenLimitMin,
        ).clamped()
    }

    /** Ancien format (un seuil unique + une liste de packages) : le seuil est attribué à chaque appli déjà surveillée. */
    private fun readApps(p: Preferences, k: String): Map<String, Int>? {
        p[stringSetPreferencesKey(k + "apps")]?.let { return decodeApps(it) }
        val packages = p[stringSetPreferencesKey(k + "packages")] ?: return null
        val threshold = p[intPreferencesKey(k + "threshold_min")] ?: AppSettings.DEFAULT_THRESHOLD_MIN
        return packages.sorted().associateWith { threshold }
    }

    fun encodeApps(apps: Map<String, Int>): Set<String> = apps.map { "${it.key}=${it.value}" }.toSet()

    fun decodeApps(raw: Set<String>): Map<String, Int> = raw.sorted().mapNotNull { e ->
        val i = e.lastIndexOf('=')
        val v = e.substring(i + 1).toIntOrNull()
        if (i <= 0 || v == null) null else e.substring(0, i) to v
    }.toMap()
}
