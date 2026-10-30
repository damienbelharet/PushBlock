package com.pushblock.app.service

import android.content.Context
import android.util.Log
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Une ligne du journal : heure (ms epoch), événement du service, détail libre. */
data class JournalEntry(val timeMs: Long, val event: String, val detail: String = "") {
    /** « 16:49:43 onUnbind (détail) » — pour l'affichage et les logs. */
    fun format(zone: ZoneId = ZoneId.systemDefault()): String {
        val t = TIME.format(Instant.ofEpochMilli(timeMs).atZone(zone))
        return if (detail.isEmpty()) "$t $event" else "$t $event ($detail)"
    }

    private companion object {
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    }
}

/** Logique pure du journal : ajout borné et stockage en texte (une ligne `temps|événement|détail` par entrée, la plus récente en dernier). */
object JournalLog {
    const val MAX_ENTRIES = 50

    /** Ajoute [entry] et ne garde que les [max] dernières. */
    fun append(entries: List<JournalEntry>, entry: JournalEntry, max: Int = MAX_ENTRIES): List<JournalEntry> =
        (entries + entry).takeLast(max)

    /** Les `|` et retours à la ligne du détail sont remplacés pour garder le format sur une ligne. */
    fun encode(entries: List<JournalEntry>): String =
        entries.joinToString("\n") { "${it.timeMs}|${clean(it.event)}|${clean(it.detail)}" }

    /** Relit le stockage ; les lignes illisibles sont ignorées, jamais d'exception. */
    fun decode(raw: String?): List<JournalEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val f = line.split('|', limit = 3)
            val t = f.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            val e = f.getOrNull(1)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            JournalEntry(t, e, f.getOrElse(2) { "" })
        }.toList().takeLast(MAX_ENTRIES)
    }

    private fun clean(s: String) = s.replace('|', '/').replace('\n', ' ').replace('\r', ' ')
}

/**
 * Journal persistant du service d'accessibilité (dernières [JournalLog.MAX_ENTRIES] entrées, SharedPreferences) en plus du logcat :
 * permet de comprendre après coup une coupure du service (connexion, débranchement, destruction, interruption).
 */
object ServiceJournal {
    private const val TAG = "PushBlockA11y"
    private const val PREFS = "service_journal"
    private const val KEY = "entries"
    private val lock = Any()

    /** Ajoute une entrée (log + stockage). Ne lève jamais : le journal ne doit pas faire planter le service. */
    fun record(context: Context, event: String, detail: String = "", nowMs: Long = System.currentTimeMillis()) {
        val entry = JournalEntry(nowMs, event, detail)
        Log.i(TAG, "Journal : ${entry.format()}")
        runCatching {
            synchronized(lock) {
                val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val next = JournalLog.append(JournalLog.decode(prefs.getString(KEY, null)), entry)
                prefs.edit().putString(KEY, JournalLog.encode(next)).apply()
            }
        }.onFailure { Log.e(TAG, "Journal : écriture impossible", it) }
    }

    /** Entrées enregistrées, de la plus ancienne à la plus récente. */
    fun read(context: Context): List<JournalEntry> = runCatching {
        synchronized(lock) { JournalLog.decode(context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)) }
    }.getOrDefault(emptyList())
}
