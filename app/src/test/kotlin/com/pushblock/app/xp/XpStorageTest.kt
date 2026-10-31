package com.pushblock.app.xp

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pushblock.app.stats.StatsData
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Room (Robolectric, en mémoire) : l'idempotence est garantie par la clé primaire, pas par le code appelant. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class XpRoomLedgerTest {
    private fun entry(key: String, at: Long, amount: Int = 10) = XpEntry(key, 100, at, XpSource.PUSHUPS_BLOCK, amount, "POMPE", 5)

    private fun dao() = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), XpDatabase::class.java)
        .allowMainThreadQueries().build()

    @Test fun aKeyAlreadyInTheLedgerIsIgnored() = runBlocking {
        val db = dao()
        val ledger = RoomXpLedger(db.dao())
        assertEquals(listOf("a", "b"), ledger.credit(listOf(entry("a", 1), entry("b", 2))).map { it.key })
        // « a » existe déjà (même avec un autre montant) : seul « c » entre
        assertEquals(listOf("c"), ledger.credit(listOf(entry("a", 9, amount = 999), entry("c", 3))).map { it.key })
        val all = ledger.load()
        assertEquals(listOf("a", "b", "c"), all.map { it.key })
        assertEquals(10, all.first { it.key == "a" }.amount)
        assertEquals(30L, db.dao().totalXp())
        db.close()
    }

    @Test fun theSameKeyTwiceInOneBatchEntersOnce() = runBlocking {
        val db = dao()
        val ledger = RoomXpLedger(db.dao())
        assertEquals(1, ledger.credit(listOf(entry("a", 1), entry("a", 2))).size)
        assertEquals(1, ledger.load().size)
        db.close()
    }

    @Test fun loadIsOrderedByInstantAndClearEmpties() = runBlocking {
        val db = dao()
        val ledger = RoomXpLedger(db.dao())
        ledger.credit(listOf(entry("late", 30), entry("early", 10), entry("mid", 20)))
        assertEquals(listOf("early", "mid", "late"), ledger.load().map { it.key })
        ledger.clear()
        assertTrue(ledger.load().isEmpty())
        db.close()
    }

    @Test fun emptyCreditDoesNothing() = runBlocking {
        val db = dao()
        assertTrue(RoomXpLedger(db.dao()).credit(emptyList()).isEmpty())
        db.close()
    }
}

/** Migration et cycle de vie du dépôt : un seul test (le DataStore est un singleton de processus). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class XpRepositoryMigrationTest {
    @Test fun cleanStartThenCreditsSurviveARestartWithoutBeingCreditedTwice() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Un ancien Parcours est présent : compteur à vie, niveaux, badges.
        context.journeyDataStore.edit {
            it[stringPreferencesKey("lifetime")] = "POMPE=300"
            it[stringPreferencesKey("level_dates")] = "1=-1,2=-1"
            it[stringPreferencesKey("badge_dates")] = "serie3=-1"
            it[stringPreferencesKey("pending")] = "L:3"
            it[intPreferencesKey("free_challenges")] = 4
            it[booleanPreferencesKey("badges_seeded")] = true
        }
        val ledger = InMemoryXpLedger()
        XpRepository.resetForTest()
        XpRepository.ensureLoaded(context, today = 500, ledger = ledger)

        // départ propre : niveau 1, 0 XP, anciennes clés effacées, jour de départ enregistré
        assertTrue(XpRepository.state.value.ready)
        assertEquals(0, XpRepository.state.value.totalXp)
        assertEquals(1, XpRepository.state.value.level)
        val prefs = context.journeyDataStore.data.first()
        assertEquals(500L, prefs[longPreferencesKey("xp_start_day")])
        assertNull(prefs[stringPreferencesKey("lifetime")])
        assertNull(prefs[stringPreferencesKey("level_dates")])
        assertNull(prefs[stringPreferencesKey("badge_dates")])
        assertNull(prefs[stringPreferencesKey("pending")])
        assertNull(prefs[intPreferencesKey("free_challenges")])
        assertNull(prefs[booleanPreferencesKey("badges_seeded")])

        // un défi libre de 30 pompes : 60 XP + badge « Premier défi libre » (25)
        val inputs = XpInputs(StatsData(), 500, emptyMap(), false, 50)
        val gain = XpRepository.recordChallenge(context, free = true, reps = 30, atMs = 7_000, inputs = inputs)
        assertEquals(XpGain(60), gain)
        assertEquals(85, XpRepository.state.value.totalXp)
        assertEquals(XpGain(60), XpRepository.lastGain.value)
        // le même défi rejoué ne crédite rien de plus
        assertNull(XpRepository.recordChallenge(context, free = true, reps = 30, atMs = 7_000, inputs = inputs))
        XpRepository.evaluate(context, inputs)
        assertEquals(85, XpRepository.state.value.totalXp)

        // la persistance est asynchrone : on attend qu'elle ait écrit
        var rows = ledger.load()
        repeat(100) { if (rows.size < 2) { delay(20); rows = ledger.load() } }
        assertEquals(2, rows.size)

        // redémarrage : mémoire vidée, même stockage -> même XP, rien de re-crédité, jour de départ conservé
        XpRepository.resetForTest()
        XpRepository.ensureLoaded(context, today = 600, ledger = ledger)
        assertEquals(85, XpRepository.state.value.totalXp)
        assertTrue(XpBadge.FIRST_FREE in XpRepository.state.value.badgeDays)
        assertEquals(500L, context.journeyDataStore.data.first()[longPreferencesKey("xp_start_day")])
        assertNotNull(XpRepository.state.value.badgeDays[XpBadge.FIRST_FREE])
        assertFalse(XpRepository.recordChallenge(context, true, 30, 7_000, inputs.copy(today = 600)) != null)
        assertEquals(85, XpRepository.state.value.totalXp)
    }
}
