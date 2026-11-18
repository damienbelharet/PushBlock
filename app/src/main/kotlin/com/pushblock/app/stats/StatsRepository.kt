package com.pushblock.app.stats

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pushblock.app.home.HomeLogic
import com.pushblock.app.time.DayCause
import com.pushblock.app.time.Moment
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.statsDataStore by preferencesDataStore(name = "stats")

/**
 * Statistiques en mémoire (StateFlow) + persistance DataStore ; la logique est dans [StatsBook] / [StatsData].
 * Phase 3b (PLAN_horloge_serie.md §15.4) : tout passe par le [Moment] de l'horloge de confiance ([onMoment], appelé par `UsageTracker`
 * après chaque avancement) : jour, instants de défi strictement croissants, fuseau des heures. Pendant le jour provisoire : jours notés,
 * ni purge ni clôture ; à la confirmation, `CORRECTION` (décalage) puis clôture de chaque jour avec ses limites. Lignes, jours et
 * limites provisoires, clé de correction et plages enjambées sont écrits dans le MÊME `edit`.
 */
object StatsRepository {
    private const val TAG = "PushBlockStats"
    private val KEY = stringPreferencesKey("days")
    private val PROVISIONAL_DAYS = stringPreferencesKey("provisional_days")
    private val PROVISIONAL_LIMITS = stringPreferencesKey("provisional_limits")
    private val CORRECTION_DONE = stringPreferencesKey("correction_done")
    private val CROSSED = stringPreferencesKey("crossed")
    private val CONFIRMED_FROM = stringPreferencesKey("confirmed_from")

    private val lock = Any()
    private var book = StatsBook()
    /** Dernier moment reçu ([onMoment]) : jour provisoire ou non, heure et fuseau des heures des stats. */
    private var current: Moment? = null

    private val _data = MutableStateFlow(StatsData())
    val data: StateFlow<StatsData> = _data.asStateFlow()

    private val dirty = AtomicBoolean(false)
    @Volatile private var loaded = false
    private val loadLock = Mutex()

    /** Tests : repart d'un dépôt vide, non chargé (le dépôt est un singleton de processus). */
    @androidx.annotation.VisibleForTesting
    internal fun resetForTest() {
        synchronized(lock) {
            book = StatsBook()
            current = null
            _data.value = StatsData()
        }
        dirty.set(false)
        loaded = false
    }

    /** Tests : vide aussi le disque (DataStore singleton de processus). */
    @androidx.annotation.VisibleForTesting
    internal suspend fun clearDiskForTest(context: Context) {
        context.applicationContext.statsDataStore.edit { it.clear() }
        resetForTest()
    }

    /** Ce que les stats savent de l'horloge (tests et panneau développeur). */
    fun meta(): StatsMeta = synchronized(lock) { book.meta }

    private fun commit(next: StatsBook) {
        if (next === book) return
        book = next
        _data.value = next.data
        dirty.set(true)
    }

    /**
     * Charge le disque (une seule fois), puis applique [m], le moment du premier avancement (sa `CORRECTION` ou sa plage enjambée
     * éventuelle). P4 : ce qui a été compté en mémoire avant la fin du chargement est FUSIONNÉ jour par jour avec le disque.
     * P17 : plus aucune purge au chargement (seulement à l'écriture, sous le jour de confiance, jamais pendant le jour provisoire).
     */
    suspend fun ensureLoaded(context: Context, m: Moment) {
        if (!loaded) loadLock.withLock {
            if (loaded) return@withLock
            val p = context.applicationContext.statsDataStore.data.first()
            val disk = StatsBook(
                StatsData.decode(p[KEY].orEmpty()),
                StatsMeta.decode(p[PROVISIONAL_DAYS], p[PROVISIONAL_LIMITS], p[CORRECTION_DONE], p[CROSSED], p[CONFIRMED_FROM]),
            )
            synchronized(lock) { commitLoaded(disk.mergedWith(book)) }
            loaded = true
        }
        onMoment(m)
    }

    private fun commitLoaded(b: StatsBook) {
        book = b
        _data.value = b.data
    }

    /**
     * Après chaque avancement de l'horloge (sous le verrou de `UsageTracker`, avant tout traitement) : plage enjambée notée ; fin du
     * jour provisoire au premier moment confirmé (`CORRECTION` : décalage depuis une copie, clé d'idempotence).
     */
    fun onMoment(m: Moment) = synchronized(lock) {
        current = m
        var b = book
        m.dayChange?.let { b = b.noteCrossed(it) }
        if (m.provisional) b = b.markProvisional(m.day)
        if (!m.provisional && (b.meta.provisionalDays.isNotEmpty() || m.dayChange?.cause == DayCause.CORRECTION)) {
            b = b.endProvisional(m.dayChange, m.day) { d -> Log.w(TAG, "correction : jour clos $d laissé en place (cas impossible)") }
        }
        commit(b)
    }

    private fun write(day: Long, f: (StatsData) -> StatsData) = synchronized(lock) {
        commit(book.write(day, current?.provisional == true, f))
    }

    /** Fin de l'intervalle compté = heure de confiance du moment ; sans moment (tests), pas de détail horaire. */
    fun addUsage(day: Long, pkg: String, ms: Long) = synchronized(lock) {
        val m = current
        write(day) { it.addUsage(day, pkg, ms, m?.nowMs ?: Long.MIN_VALUE, m?.zone) }
    }

    fun addScreenTime(day: Long, pkg: String, ms: Long) = synchronized(lock) {
        val m = current
        write(day) { it.addScreenTime(day, pkg, ms, m?.nowMs ?: Long.MIN_VALUE, m?.zone) }
    }

    /**
     * Défi du jour de confiance de [m]. Renvoie l'instant enregistré (clé d'XP `pushups:<instant>`) : `max(heure de confiance,
     * dernier instant + 1)`, strictement croissant même quand l'heure de confiance stagne et après un redémarrage du processus
     * (dernier instant relu dans les stats chargées, §15.9).
     */
    fun addChallenge(m: Moment, pushUps: Int): Long = synchronized(lock) {
        val atMs = book.nextChallengeAtMs(m.nowMs)
        write(m.day) { it.addChallenge(m.day, pushUps, atMs = atMs) }
        atMs
    }

    /** Défi libre du jour de confiance de [m]. Même instant strictement croissant que [addChallenge]. */
    fun addFreeChallenge(m: Moment, pushUps: Int, minutes: Int): Long = synchronized(lock) {
        val atMs = book.nextChallengeAtMs(m.nowMs)
        write(m.day) { it.addFreeChallenge(m.day, pushUps, minutes, atMs) }
        atMs
    }

    /** Joker du jour de confiance [day]. */
    fun addEmergency(day: Long) = write(day) { it.addEmergency(day) }

    /** Limites de début de journée d'un jour provisoire (`day_limits` n'est pas touché pendant ce temps). */
    fun noteProvisionalLimits(day: Long, limits: Map<String, Long>) = synchronized(lock) {
        commit(book.noteProvisionalLimits(day, limits))
    }

    /** Limites de début de journée notées pendant le jour provisoire pour [day] (décalées par une correction), ou null. */
    fun provisionalLimitsFor(day: Long): Map<String, Long>? = synchronized(lock) { book.meta.provisionalLimits[day] }

    /**
     * Clôture les jours passés non encore figés, chacun avec ses limites ([appLimitsFor], voir [StatsBook.freezeBefore]).
     * Sans effet pendant le jour provisoire (aucune clôture, donc ni jour validé ni XP de jour).
     */
    fun freezeBefore(
        today: Long, screenLimitMs: Long, appLimitsFor: (Long) -> Map<String, Long>, pushGoal: Int, eligibleApps: Set<String>? = null,
    ) = synchronized(lock) {
        if (current?.provisional == true) return@synchronized
        commit(book.freezeBefore(today, screenLimitMs, appLimitsFor, pushGoal, eligibleApps, HomeLogic::dayValid))
    }

    /** Écrit sur disque si quelque chose a changé depuis la dernière écriture (à appeler hors thread principal) : UN seul `edit`. */
    suspend fun flush(context: Context) {
        if (!loaded || !dirty.getAndSet(false)) return
        val b = synchronized(lock) { book }
        val text = b.data.encode()
        context.applicationContext.statsDataStore.edit {
            it[KEY] = text
            put(it, PROVISIONAL_DAYS, b.meta.encodeProvisionalDays())
            put(it, PROVISIONAL_LIMITS, b.meta.encodeProvisionalLimits())
            put(it, CORRECTION_DONE, b.meta.correctionDone.orEmpty())
            put(it, CROSSED, b.meta.encodeCrossed())
            put(it, CONFIRMED_FROM, b.meta.confirmedFrom?.toString().orEmpty())
        }
    }

    private fun put(p: androidx.datastore.preferences.core.MutablePreferences, k: androidx.datastore.preferences.core.Preferences.Key<String>, v: String) {
        if (v.isEmpty()) p.remove(k) else p[k] = v
    }
}
