package com.pushblock.app.usage

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Context.dayLimitsDataStore by preferencesDataStore(name = "day_limits")

/**
 * Limite retenue d'une journée (anti-triche) : par appli, la plus basse entre la limite en vigueur au début de la journée et la limite
 * actuelle. Relever une limite (ou retirer une appli) en cours de journée n'annule donc jamais un échec. **Une seule fonction de vérité** :
 * série, objectif « 7 jours sous tes limites », XP et écrans Accueil / Progrès l'utilisent tous pour juger le jour courant.
 */
object DayLimits {
    /**
     * [start] : limites au début de la journée ; [current] : limites actuelles. Une appli présente seulement au début (retirée depuis)
     * garde sa limite de début ; une appli ajoutée depuis garde sa limite actuelle.
     */
    fun effective(start: Map<String, Long>, current: Map<String, Long>): Map<String, Long> {
        val out = LinkedHashMap<String, Long>(current)
        start.forEach { (pkg, ms) -> out[pkg] = minOf(ms, current[pkg] ?: ms) }
        return out
    }

    fun encode(m: Map<String, Long>): String = m.entries.sortedBy { it.key }.joinToString(",") { "${it.key}=${it.value}" }

    fun decode(text: String): Map<String, Long> = text.split(',').mapNotNull { e ->
        val i = e.lastIndexOf('=')
        val v = e.substring(i + 1).toLongOrNull()
        if (i <= 0 || v == null) null else e.substring(0, i) to v
    }.toMap()
}

/**
 * Limites de début de journée, mémorisées avec leur jour (elles survivent à la mort du processus). Enregistrées au premier passage du jour,
 * APRÈS le traitement du minuit (les assouplissements en attente sont alors actifs : ils valent pour toute la journée).
 */
object DayLimitsRepository {
    private val DAY = longPreferencesKey("day")
    private val START = stringPreferencesKey("start")

    private val lock = Any()
    private var appContext: Context? = null
    private var day = Long.MIN_VALUE
    private var start: Map<String, Long> = emptyMap()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    suspend fun ensureLoaded(context: Context) {
        val ctx = context.applicationContext
        val p = ctx.dayLimitsDataStore.data.first()
        synchronized(lock) {
            appContext = ctx
            day = p[DAY] ?: Long.MIN_VALUE
            start = DayLimits.decode(p[START].orEmpty())
        }
    }

    /** Tests : attend les écritures, vide le disque si [clearDisk], puis repart d'un dépôt non chargé (singleton de processus). */
    @androidx.annotation.VisibleForTesting
    internal suspend fun resetForTest(context: Context, clearDisk: Boolean) {
        ioScope.launch { }.join()
        if (clearDisk) context.applicationContext.dayLimitsDataStore.edit { it.clear() }
        synchronized(lock) { appContext = null; day = Long.MIN_VALUE; start = emptyMap() }
    }

    /** Premier passage de [today] : [current] devient la limite de début de journée. Sans effet si le jour est déjà connu. */
    fun ensureDay(today: Long, current: Map<String, Long>) {
        val ctx: Context
        synchronized(lock) {
            if (day == today || current.isEmpty()) return
            day = today
            start = current
            ctx = appContext ?: return
        }
        val d = today
        val s = DayLimits.encode(current)
        ioScope.launch { ctx.dayLimitsDataStore.edit { it[DAY] = d; it[START] = s } }
    }

    /** Limites au début du jour [today] (celles de la veille ne sont jamais servies pour aujourd'hui) ; vide si inconnues. */
    fun startFor(today: Long): Map<String, Long> = synchronized(lock) { if (day == today) start else emptyMap() }

    /** Limite retenue pour [today] d'après les limites actuelles [current]. */
    fun effective(today: Long, current: Map<String, Long>): Map<String, Long> = DayLimits.effective(startFor(today), current)

    /**
     * Limite retenue des jours qu'on clôt (le dernier jour vu avant minuit) : leurs limites de début mémorisées, quel que soit le jour
     * mémorisé (les jours plus anciens n'ont plus de ligne : l'appli ne tournait pas), et les limites en vigueur à la clôture.
     */
    fun effectiveForPastDays(currentAtClose: Map<String, Long>): Map<String, Long> =
        DayLimits.effective(synchronized(lock) { start }, currentAtClose)
}
