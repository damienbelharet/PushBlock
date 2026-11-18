package com.pushblock.app.xp

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction

/** Stockage durable du journal d'XP. L'idempotence est garantie ici : une clé déjà présente n'est jamais réécrite. */
interface XpLedgerStore {
    suspend fun load(): List<XpEntry>

    /** Insère les entrées dont la clé est nouvelle et renvoie celles qui l'ont réellement été. */
    suspend fun credit(entries: List<XpEntry>): List<XpEntry>

    suspend fun clear()

    /**
     * Fin d'un jour provisoire corrigé (PLAN_horloge_serie.md §16.2), en UNE transaction : le champ `day` de toutes les entrées (sauf
     * les marqueurs [XpSource.CORRECTION]) avance de [delta], puis le marqueur [marker] (montant 0) est inséré. Seule exception
     * documentée au « journal en ajout seul » : aucune ligne supprimée, clés, instants et montants intacts. Sans effet si le journal
     * contient déjà un marqueur (une seule correction par installation) : rejouer ne décale jamais deux fois.
     */
    suspend fun shiftDays(delta: Long, marker: XpEntry)
}

/** Pour les tests du moteur et de l'état : même contrat que Room (clé unique), sans base. */
class InMemoryXpLedger : XpLedgerStore {
    private val rows = LinkedHashMap<String, XpEntry>()

    override suspend fun load(): List<XpEntry> = rows.values.toList()

    override suspend fun credit(entries: List<XpEntry>): List<XpEntry> = entries.filter { rows.putIfAbsent(it.key, it) == null }

    override suspend fun clear() = rows.clear()

    override suspend fun shiftDays(delta: Long, marker: XpEntry) {
        if (rows.values.any { it.source == XpSource.CORRECTION }) return
        rows.replaceAll { _, e -> if (e.source == XpSource.CORRECTION) e else e.copy(day = e.day + delta) }
        rows[marker.key] = marker
    }
}

@Dao
abstract class XpDao {
    /** Renvoie l'identifiant de ligne de chaque entrée, -1 pour celles ignorées (clé déjà présente). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertAll(entries: List<XpEntry>): List<Long>

    @Query("SELECT * FROM xp_entries ORDER BY atMs, `key`")
    abstract suspend fun all(): List<XpEntry>

    @Query("SELECT COALESCE(SUM(amount), 0) FROM xp_entries")
    abstract suspend fun totalXp(): Long

    @Query("DELETE FROM xp_entries")
    abstract suspend fun clear()

    @Query("SELECT COUNT(*) FROM xp_entries WHERE source = 'correction'")
    abstract suspend fun corrections(): Int

    @Query("UPDATE xp_entries SET day = day + :delta WHERE source != 'correction'")
    protected abstract suspend fun addToDays(delta: Long)

    /** Voir [XpLedgerStore.shiftDays] : décalage et marqueur dans la même transaction. */
    @Transaction
    open suspend fun shiftDays(delta: Long, marker: XpEntry) {
        if (corrections() > 0) return
        addToDays(delta)
        insertAll(listOf(marker))
    }
}

@Database(entities = [XpEntry::class], version = 1, exportSchema = true)
abstract class XpDatabase : RoomDatabase() {
    abstract fun dao(): XpDao
}

class RoomXpLedger(private val dao: XpDao) : XpLedgerStore {
    override suspend fun load(): List<XpEntry> = dao.all()

    override suspend fun credit(entries: List<XpEntry>): List<XpEntry> {
        if (entries.isEmpty()) return emptyList()
        val ids = dao.insertAll(entries)
        return entries.filterIndexed { i, _ -> ids[i] != -1L }
    }

    override suspend fun clear() = dao.clear()

    override suspend fun shiftDays(delta: Long, marker: XpEntry) = dao.shiftDays(delta, marker)
}
