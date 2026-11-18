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

    /** Phase 4a (§16.2) : décalage du champ `day` + marqueur en une transaction ; rejoué, rien ne bouge deux fois. */
    @Test fun shiftDaysMovesEveryDayOnceAndAddsTheMarker() = runBlocking {
        val db = dao()
        val ledger = RoomXpLedger(db.dao())
        ledger.credit(listOf(entry("a", 1), entry("b", 2, amount = 7)))
        val marker = XpEntry("correction:100>97", 97, 3, XpSource.CORRECTION, 0)
        ledger.shiftDays(-3, marker)
        ledger.shiftDays(-3, XpEntry("correction:100>97", 97, 4, XpSource.CORRECTION, 0)) // rejoué
        val all = ledger.load().associateBy { it.key }
        assertEquals(97L, all.getValue("a").day)
        assertEquals(97L, all.getValue("b").day)
        assertEquals("montants intacts", 7, all.getValue("b").amount)
        assertEquals("marqueur jamais décalé", 97L, all.getValue("correction:100>97").day)
        assertEquals(3, all.size)
        assertEquals(17L, db.dao().totalXp())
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
    /**
     * La persistance est asynchrone : on attend explicitement la fin de TOUTES les écritures lancées par le dépôt ([XpRepository.flush]),
     * puis on vérifie la valeur (échec franc, pas de délai ni de sondage).
     */
    private suspend fun awaitPref(context: Context, key: androidx.datastore.preferences.core.Preferences.Key<String>, expected: String) {
        XpRepository.flush()
        assertEquals(expected, context.journeyDataStore.data.first()[key] ?: "")
    }

    /** Ne rien laisser au DataStore partagé (plus haut total publié, repère d'horloge) : les tests suivants du JVM repartiraient d'un plancher. */
    @org.junit.After fun leaveNoTrace() = runBlocking {
        XpRepository.flush()
        ApplicationProvider.getApplicationContext<Context>().journeyDataStore.edit { it.clear() }
        XpRepository.resetForTest()
    }

    /** L'XP est publiée après son écriture (phase 1, P9) : on attend les écritures avant de lire l'état. */
    private suspend fun total(): Int {
        XpRepository.flush()
        return XpRepository.state.value.totalXp
    }

    @Test fun cleanStartThenCreditsSurviveARestartWithoutBeingCreditedTwice() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Le DataStore « journey » est un singleton de processus partagé par tous les tests d'un même JVM : on repart d'un stockage vide,
        // sinon le jour de départ écrit par un autre test (ex. LevelUpRebuildTest, 103) fait échouer « départ propre = 500 ».
        context.journeyDataStore.edit { it.clear() }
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
        assertEquals(85, total())
        assertEquals(XpGain(60), XpRepository.lastGain.value)
        // le même défi rejoué ne crédite rien de plus
        assertNull(XpRepository.recordChallenge(context, free = true, reps = 30, atMs = 7_000, inputs = inputs))
        XpRepository.evaluate(context, inputs)
        assertEquals(85, total())

        // la persistance est asynchrone : on attend qu'elle ait écrit
        XpRepository.flush()
        assertEquals(2, ledger.load().size)

        // redémarrage : mémoire vidée, même stockage -> même XP, rien de re-crédité, jour de départ conservé
        XpRepository.resetForTest()
        XpRepository.ensureLoaded(context, today = 600, ledger = ledger)
        assertEquals(85, XpRepository.state.value.totalXp)
        assertTrue(TierId("defis_libres", 1) in XpRepository.state.value.tierDays)
        assertEquals(500L, context.journeyDataStore.data.first()[longPreferencesKey("xp_start_day")])
        assertNotNull(XpRepository.state.value.tierDays[TierId("defis_libres", 1)])
        assertFalse(XpRepository.recordChallenge(context, true, 30, 7_000, inputs.copy(today = 600)) != null)
        assertEquals(85, total())

        // Badge obtenu : sa snackbar est en attente (et le reste après un redémarrage tant qu'elle n'a pas été montrée)
        assertEquals(listOf(TierId("defis_libres", 1)), XpRepository.pendingBadges.value)
        awaitPref(context, stringPreferencesKey("xp_badges_pending"), "defis_libres:1")
        XpRepository.resetForTest()
        XpRepository.ensureLoaded(context, today = 600, ledger = ledger)
        assertEquals(listOf(TierId("defis_libres", 1)), XpRepository.pendingBadges.value)
        // plusieurs badges d'un coup : dans l'ordre de crédit, un par un
        XpRepository.recordChallenge(context, false, 600, 9_000, inputs.copy(today = 600))
        XpRepository.flush()
        assertEquals(listOf(TierId("defis_libres", 1), TierId("pompes", 1), TierId("pompes", 2)), XpRepository.pendingBadges.value)
        XpRepository.dismissBadgeNotice(context)
        assertEquals(listOf(TierId("pompes", 1), TierId("pompes", 2)), XpRepository.pendingBadges.value)
        awaitPref(context, stringPreferencesKey("xp_badges_pending"), "pompes:1,pompes:2")
        XpRepository.resetForTest()
        XpRepository.ensureLoaded(context, today = 600, ledger = ledger)
        assertEquals(listOf(TierId("pompes", 1), TierId("pompes", 2)), XpRepository.pendingBadges.value)
        XpRepository.dismissBadgeNotice(context)
        XpRepository.dismissBadgeNotice(context)
        XpRepository.dismissBadgeNotice(context) // file vide : sans effet
        assertTrue(XpRepository.pendingBadges.value.isEmpty())
        awaitPref(context, stringPreferencesKey("xp_badges_pending"), "")
        XpRepository.resetForTest()
        XpRepository.ensureLoaded(context, today = 600, ledger = ledger)
        assertTrue(XpRepository.pendingBadges.value.isEmpty())

        // Phase 4a (§16.6, inversé) : plus aucune garde d'horloge. Défi d'instant ancien, défi d'instant « futur », évaluation et
        // debugAddXp créditent tous, sur inputs.today ; après redémarrage, crédit normal et clé xp_high_water_ms absente.
        val t = 1_800_000_000_000L
        val before = total()
        assertNotNull(XpRepository.recordChallenge(context, true, 10, t - 3_600_000L, inputs.copy(today = 601)))
        val afterOld = total()
        assertTrue(afterOld > before)
        assertNotNull(XpRepository.recordChallenge(context, true, 10, t + 3_600_000L, inputs.copy(today = 601)))
        val afterFuture = total()
        assertTrue(afterFuture > afterOld)
        XpRepository.debugAddXp(context, 100, 601, t)
        assertEquals(afterFuture + 100, total())
        XpRepository.flush()
        assertTrue("entrées sur inputs.today", XpRepository.entriesOfDay(601).count { it.key.startsWith("pushups:") } == 2)
        XpRepository.resetForTest()
        XpRepository.ensureLoaded(context, today = 601, ledger = ledger)
        assertNotNull(XpRepository.recordChallenge(context, true, 10, t - 7_200_000L, inputs.copy(today = 601)))
        assertTrue(total() > afterFuture + 100)
        XpRepository.flush()
        assertNull("repère d'horloge effacé", context.journeyDataStore.data.first()[longPreferencesKey("xp_high_water_ms")])
    }
}
