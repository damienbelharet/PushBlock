package com.pushblock.app.xp

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase

/** Stockage durable du journal d'XP. L'idempotence est garantie ici : une clé déjà présente n'est jamais réécrite. */
interface XpLedgerStore {
    suspend fun load(): List<XpEntry>

    /** Insère les entrées dont la clé est nouvelle et renvoie celles qui l'ont réellement été. */
    suspend fun credit(entries: List<XpEntry>): List<XpEntry>

    suspend fun clear()
}

/** Pour les tests du moteur et de l'état : même contrat que Room (clé unique), sans base. */
class InMemoryXpLedger : XpLedgerStore {
    private val rows = LinkedHashMap<String, XpEntry>()

    override suspend fun load(): List<XpEntry> = rows.values.toList()

    override suspend fun credit(entries: List<XpEntry>): List<XpEntry> = entries.filter { rows.putIfAbsent(it.key, it) == null }

    override suspend fun clear() = rows.clear()
}

@Dao
interface XpDao {
    /** Renvoie l'identifiant de ligne de chaque entrée, -1 pour celles ignorées (clé déjà présente). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(entries: List<XpEntry>): List<Long>

    @Query("SELECT * FROM xp_entries ORDER BY atMs, `key`")
    suspend fun all(): List<XpEntry>

    @Query("SELECT COALESCE(SUM(amount), 0) FROM xp_entries")
    suspend fun totalXp(): Long

    @Query("DELETE FROM xp_entries")
    suspend fun clear()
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
}
