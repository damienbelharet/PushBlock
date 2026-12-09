package com.pushblock.app.time

import java.util.Locale

/**
 * Mesure Q31 (PLAN_horloge_serie.md §18.1, §18.3), DEV seulement : durée de chaque lecture des horloges ([ClockSource.read]), avec son
 * thread ; durée totale des lectures d'un groupe (un tick de la boucle d'une seconde, un événement d'accessibilité) ; nombre de lectures
 * par seconde. Un résumé toutes les [batch] lectures, plus un cumul depuis le début du processus. Pur ; appelé sous son propre verrou.
 */
internal class ReadCost(private val batch: Int = 300, private val keepMax: Int = 200_000) {
    private class Group(val kind: String) {
        var ns = 0L
        var reads = 0
    }

    private val lock = Any()
    private val batchNs = ArrayList<Long>(batch)
    private val allNs = ArrayList<Long>()
    private var batchMain = 0
    private var allMain = 0
    private var batchFirstMs = -1L
    private var allFirstMs = -1L
    private var lastMs = -1L
    private val open = HashMap<Long, Group>() // un groupe ouvert par thread
    private val groupNs = HashMap<String, ArrayList<Long>>()
    private val groupReads = HashMap<String, Int>() // maximum de lectures dans un groupe

    /** Début d'un groupe ([kind] : « tick », « événement ») sur le thread [thread]. */
    fun begin(kind: String, thread: Long) = synchronized(lock) { open[thread] = Group(kind) }

    /** Fin du groupe ouvert sur [thread] : sa durée totale de lecture est notée (même nulle). */
    fun end(thread: Long) = synchronized(lock) {
        val g = open.remove(thread) ?: return@synchronized
        groupNs.getOrPut(g.kind) { ArrayList() }.add(g.ns)
        groupReads[g.kind] = maxOf(groupReads[g.kind] ?: 0, g.reads)
    }

    /**
     * Une lecture de [ns] nanosecondes sur [thread] ([main] : thread principal), à l'elapsedRealtime [elapsedMs]. Renvoie les lignes de
     * résumé quand le lot de [batch] lectures est complet, sinon une liste vide.
     */
    fun onRead(ns: Long, thread: Long, main: Boolean, elapsedMs: Long): List<String> = synchronized(lock) {
        open[thread]?.let { it.ns += ns; it.reads++ }
        if (batchFirstMs < 0) batchFirstMs = elapsedMs
        if (allFirstMs < 0) allFirstMs = elapsedMs
        lastMs = elapsedMs
        batchNs += ns
        if (allNs.size < keepMax) allNs += ns
        if (main) { batchMain++; allMain++ }
        if (batchNs.size < batch) return@synchronized emptyList()
        val lines = listOf(
            "Q31 lot : " + summary(batchNs, batchMain, elapsedMs - batchFirstMs),
            "Q31 cumul : " + summary(allNs, allMain, elapsedMs - allFirstMs) + groups(),
        )
        batchNs.clear()
        batchMain = 0
        batchFirstMs = -1L
        lines
    }

    private fun summary(ns: List<Long>, main: Int, spanMs: Long): String {
        val s = ns.sorted()
        val perSecond = if (spanMs > 0) (s.size - 1) * 1000.0 / spanMs else 0.0
        return "${s.size} read() en ${fmt(spanMs / 1000.0, 1)} s (${fmt(perSecond, 2)} /s), principal ${main}, autres ${s.size - main} ; " +
            "read() médiane ${ms(rank(s, 0.5))}, 99e c. ${ms(rank(s, 0.99))}, max ${ms(s.last())} ms"
    }

    private fun groups(): String = groupNs.entries.sortedBy { it.key }.joinToString("") { (kind, list) ->
        val s = list.sorted()
        " ; $kind (n=${s.size}, ≤ ${groupReads[kind] ?: 0} read()) médiane ${ms(rank(s, 0.5))}, 99e c. ${ms(rank(s, 0.99))}, max ${ms(s.last())} ms"
    }

    companion object {
        /** Rang le plus proche : la plus petite valeur telle qu'au moins [q] des valeurs lui soient inférieures ou égales. */
        fun rank(sorted: List<Long>, q: Double): Long {
            require(sorted.isNotEmpty())
            val k = kotlin.math.ceil(q * sorted.size).toInt().coerceIn(1, sorted.size)
            return sorted[k - 1]
        }

        private fun ms(ns: Long) = fmt(ns / 1_000_000.0, 3)

        private fun fmt(v: Double, decimals: Int) = String.format(Locale.ROOT, "%.${decimals}f", v)
    }
}
