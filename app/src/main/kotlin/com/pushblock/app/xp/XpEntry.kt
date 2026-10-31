package com.pushblock.app.xp

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Une ligne du journal d'XP. [key] (clé primaire) est la clé d'idempotence : une même clé n'est créditée qu'une fois.
 * [day] : jour (epoch day) auquel l'XP appartient ; [atMs] : instant du crédit ; [source] : voir [XpSource] ;
 * [amount] : XP créditée (jamais négative : l'XP ne baisse jamais) ; [exercise] et [reps] : répétitions de l'entrée (0 pour un bonus).
 */
@Entity(tableName = "xp_entries", indices = [Index("day")])
data class XpEntry(
    @PrimaryKey val key: String,
    val day: Long,
    val atMs: Long,
    val source: String,
    val amount: Int,
    val exercise: String? = null,
    val reps: Int = 0,
)
