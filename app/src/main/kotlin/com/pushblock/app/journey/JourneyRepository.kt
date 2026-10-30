package com.pushblock.app.journey

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pushblock.app.stats.StatsData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Context.journeyDataStore by preferencesDataStore(name = "journey")

/**
 * État du Parcours en mémoire (StateFlow) + persistance DataStore « journey » ; toute la logique est dans [Journey].
 * Le total de pompes à vie est un compteur persistant à part (les statistiques ne gardent que 90 jours).
 */
object JourneyRepository {
    private val LIFETIME = stringPreferencesKey("lifetime")
    private val FREE_CHALLENGES = intPreferencesKey("free_challenges")
    private val LEVELS = stringPreferencesKey("level_dates")
    private val BADGES = stringPreferencesKey("badge_dates")
    private val PENDING = stringPreferencesKey("pending")
    private val SEEDED = booleanPreferencesKey("badges_seeded")

    private val _state = MutableStateFlow(JourneyState())
    val state: StateFlow<JourneyState> = _state.asStateFlow()

    private val lock = Any()
    @Volatile private var loaded = false

    @OptIn(ExperimentalCoroutinesApi::class)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    /**
     * Charge le Parcours (idempotent). Premier lancement (aucun total à vie sauvegardé) : le total démarre à la somme des
     * statistiques existantes, et les badges déjà mérités sont acquis en silence ([Journey.initial], [Journey.evaluate]).
     */
    suspend fun ensureLoaded(context: Context, stats: StatsData, today: Long, inputs: BadgeInputs) {
        if (loaded) return
        val ctx = context.applicationContext
        val p = ctx.journeyDataStore.data.first()
        var saveNow = false
        synchronized(lock) {
            if (loaded) return
            val lifetime = p[LIFETIME]
            var s = if (lifetime == null) {
                saveNow = true
                Journey.initial(stats)
            } else {
                JourneyState(
                    ready = true,
                    lifetime = Journey.decodeLifetime(lifetime),
                    freeChallenges = p[FREE_CHALLENGES] ?: 0,
                    levelDates = Journey.decodeInts(p[LEVELS].orEmpty()),
                    badgeDates = Journey.decodeBadges(p[BADGES].orEmpty()),
                    pending = Journey.decodePending(p[PENDING].orEmpty()),
                    badgesSeeded = p[SEEDED] ?: false,
                )
            }
            if (!s.badgesSeeded) {
                s = Journey.evaluate(s, inputs, today)
                saveNow = true
            }
            _state.value = s
            loaded = true
        }
        if (saveNow) persist(ctx)
    }

    /** Une série de [reps] répétitions réussie (défi de blocage ou défi libre) : total à vie, niveaux franchis, badges. */
    fun record(context: Context, exercise: Exercise, reps: Int, free: Boolean, today: Long, inputs: BadgeInputs) {
        if (!loaded) return
        change(context) { s ->
            var n = Journey.addReps(s, exercise, reps, today)
            if (free) n = Journey.addFreeChallenge(n)
            Journey.evaluate(n, inputs, today)
        }
    }

    /** Recalcule les badges (série, semaine sans joker…) : appelé quand l'appli s'ouvre ou que les données changent. */
    fun evaluate(context: Context, today: Long, inputs: BadgeInputs) {
        if (!loaded) return
        val before = _state.value
        val after = Journey.evaluate(before, inputs, today)
        if (after != before) change(context) { Journey.evaluate(it, inputs, today) }
    }

    /** La célébration affichée est fermée. */
    fun dismissCelebration(context: Context) {
        if (!loaded || _state.value.pending.isEmpty()) return
        change(context) { Journey.dismiss(it) }
    }

    // --- Outils développeur (debug) ---

    /** Remet le Parcours à zéro : tout se célèbre à nouveau (badges évalués au prochain passage). */
    fun debugReset(context: Context) = change(context, force = true) { Journey.empty() }

    /** Fixe le total de pompes à vie sans célébration. */
    fun debugSetPushUps(context: Context, total: Int, today: Long) = change(context, force = true) { Journey.setPushUps(it, total, today) }

    /** Débloque le prochain badge pas encore acquis, avec sa célébration. */
    fun debugUnlockNextBadge(context: Context, today: Long) = change(context, force = true) { s ->
        val next = Badge.entries.firstOrNull { !s.isUnlocked(it) } ?: return@change s
        s.copy(badgeDates = s.badgeDates + (next to today), pending = s.pending + Celebration.BadgeUnlocked(next))
    }

    private fun change(context: Context, force: Boolean = false, f: (JourneyState) -> JourneyState) {
        if (!loaded && !force) return
        synchronized(lock) { _state.value = f(_state.value) }
        persist(context.applicationContext)
    }

    private fun persist(ctx: Context) {
        val s = _state.value
        ioScope.launch {
            ctx.journeyDataStore.edit {
                it[LIFETIME] = Journey.encodeLifetime(s.lifetime)
                it[FREE_CHALLENGES] = s.freeChallenges
                it[LEVELS] = Journey.encodeInts(s.levelDates)
                it[BADGES] = Journey.encodeBadges(s.badgeDates)
                it[PENDING] = Journey.encodePending(s.pending)
                it[SEEDED] = s.badgesSeeded
            }
        }
    }
}
