package com.pushblock.app.usage

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.usageDataStore by preferencesDataStore(name = "usage")

/** Persistance DataStore du minuteur : cumul, seuil et fin de grâce de chaque appli, date, urgences, défis. */
object UsageStore {
    // Ancien format (un cumul, un seuil, une liste de packages, une grâce) : lu seulement pour la migration.
    private val USED_MS = longPreferencesKey("used_ms")
    private val DAY_EPOCH = longPreferencesKey("day_epoch")
    private val THRESHOLD_MS = longPreferencesKey("threshold_ms")
    private val PACKAGES = stringSetPreferencesKey("packages")
    private val GRACE_UNTIL_MS = longPreferencesKey("grace_until_ms")
    private val LAST_WALL_MS = longPreferencesKey("last_wall_ms")
    private val LAST_ELAPSED_MS = longPreferencesKey("last_elapsed_ms")
    // Format par appli : ensembles de "package=valeur".
    private val APPS_USED = stringSetPreferencesKey("apps_used_ms")
    private val APPS_THRESHOLD = stringSetPreferencesKey("apps_threshold_ms")
    private val APPS_GRACE = stringSetPreferencesKey("apps_grace_until_ms") // ancienne grâce en heure murale : migration seulement
    // Horloge de confiance (PLAN_horloge_serie.md §15.2) : ancre et grâce en elapsed, écrites dans le même edit que le minuteur.
    private val TRUSTED_ANCHOR = stringPreferencesKey("trusted_anchor")
    private val APPS_GRACE_ELAPSED = stringSetPreferencesKey("apps_grace_elapsed")
    /** Repère de surveillance (Q41) : avec l'ancre, dans le même `edit`. */
    private val WATCH = stringPreferencesKey("watch")
    private val EMERGENCY_LEFT = intPreferencesKey("emergency_left")
    private val EMERGENCY_PER_DAY = intPreferencesKey("emergency_per_day")
    private val CHALLENGES_TODAY = intPreferencesKey("challenges_today")
    private val WEEK_START = longPreferencesKey("week_start")
    private val FREE_CREDIT_MS = longPreferencesKey("free_credit_ms")
    private val DISABLE_COUNT = intPreferencesKey("disable_count")
    private val PROTECTION_DOWN = booleanPreferencesKey("protection_down")

    /** null si rien n'a encore été sauvegardé (premier lancement). */
    suspend fun load(context: Context): UsageSnapshot? {
        val p: Preferences = context.usageDataStore.data.first()
        val day = p[DAY_EPOCH] ?: return null
        val lastWall = p[LAST_WALL_MS] ?: Long.MIN_VALUE
        val lastElapsed = p[LAST_ELAPSED_MS] ?: Long.MIN_VALUE
        val emergencyLeft = p[EMERGENCY_LEFT] ?: -1
        val perDay = p[EMERGENCY_PER_DAY] ?: UsageTimer.DEFAULT_EMERGENCY_PER_DAY
        val challenges = p[CHALLENGES_TODAY] ?: 0
        val thresholds = p[APPS_THRESHOLD]
            ?: return UsageSnapshot.fromLegacy( // sauvegarde d'avant les compteurs par appli
                usedMs = p[USED_MS] ?: 0L,
                dayEpoch = day,
                thresholdMs = p[THRESHOLD_MS] ?: UsageTimer.DEFAULT_THRESHOLD_MS,
                packages = p[PACKAGES] ?: UsageTimer.defaultThresholds().keys,
                graceUntilMs = p[GRACE_UNTIL_MS] ?: 0L,
                lastWallMs = lastWall, lastElapsedMs = lastElapsed,
                emergencyLeft = emergencyLeft, emergencyPerDay = perDay, challengesToday = challenges,
            )
        return UsageSnapshot(
            used = decode(p[APPS_USED].orEmpty()),
            dayEpoch = day,
            thresholds = decode(thresholds),
            graceUntil = decode(p[APPS_GRACE].orEmpty()),
            lastWallMs = lastWall, lastElapsedMs = lastElapsed,
            emergencyLeft = emergencyLeft, emergencyPerDay = perDay, challengesToday = challenges,
            weekStart = p[WEEK_START] ?: Long.MIN_VALUE,
            freeCreditMs = p[FREE_CREDIT_MS] ?: 0L,
            graceUntilElapsed = decode(p[APPS_GRACE_ELAPSED].orEmpty()),
            anchor = p[TRUSTED_ANCHOR],
            watch = p[WATCH],
        )
    }

    fun encode(m: Map<String, Long>): Set<String> = m.map { "${it.key}=${it.value}" }.toSet()

    fun decode(raw: Set<String>): Map<String, Long> = raw.sorted().mapNotNull { e ->
        val i = e.lastIndexOf('=')
        val v = e.substring(i + 1).toLongOrNull()
        if (i <= 0 || v == null) null else e.substring(0, i) to v
    }.toMap()

    /**
     * Minuteur + ancre en UNE écriture (§15.2) : ils sont toujours cohérents entre eux. Les anciennes clés (heure murale) sont
     * effacées : une seule vérité (Q27).
     */
    suspend fun save(context: Context, s: UsageSnapshot) {
        context.usageDataStore.edit {
            it[APPS_USED] = encode(s.used)
            it[DAY_EPOCH] = s.dayEpoch
            it[APPS_THRESHOLD] = encode(s.thresholds)
            it[APPS_GRACE_ELAPSED] = encode(s.graceUntilElapsed)
            if (s.anchor != null) it[TRUSTED_ANCHOR] = s.anchor else it.remove(TRUSTED_ANCHOR)
            if (s.watch != null) it[WATCH] = s.watch else it.remove(WATCH)
            it.remove(APPS_GRACE)
            it.remove(LAST_WALL_MS)
            it.remove(LAST_ELAPSED_MS)
            it[EMERGENCY_LEFT] = s.emergencyLeft
            it[EMERGENCY_PER_DAY] = s.emergencyPerDay
            it[CHALLENGES_TODAY] = s.challengesToday
            it[WEEK_START] = s.weekStart
            it[FREE_CREDIT_MS] = s.freeCreditMs
        }
    }

    /** Tests : vide le DataStore (singleton de processus : sinon il passe d'un test à l'autre). */
    @androidx.annotation.VisibleForTesting
    internal suspend fun clearForTest(context: Context) {
        context.usageDataStore.edit { it.clear() }
    }

    /** Nombre de désactivations de l'accessibilité détectées. */
    fun disableCount(context: Context): Flow<Int> = context.usageDataStore.data.map { it[DISABLE_COUNT] ?: 0 }

    /**
     * Enregistre l'état de la protection. Le compteur n'augmente qu'à la transition activé -> désactivé
     * (pas à chaque vérification). Renvoie true si le compteur vient d'augmenter.
     */
    suspend fun recordProtection(context: Context, enabled: Boolean): Boolean {
        var incremented = false
        context.usageDataStore.edit {
            val wasDown = it[PROTECTION_DOWN] ?: false
            if (!enabled && !wasDown) {
                it[DISABLE_COUNT] = (it[DISABLE_COUNT] ?: 0) + 1
                incremented = true
            }
            it[PROTECTION_DOWN] = !enabled
        }
        return incremented
    }
}
