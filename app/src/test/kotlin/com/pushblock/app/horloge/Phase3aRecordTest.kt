package com.pushblock.app.horloge

import android.content.Context
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.pushblock.app.home.StreakRecordRepository
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.time.ClockSource
import com.pushblock.app.time.ClockState
import com.pushblock.app.time.FakeClockSource
import com.pushblock.app.ui.screen.HomeUiState
import com.pushblock.app.ui.screen.HomeViewModel
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Option C (§15.8) : le record de série n'est JAMAIS monté sur le repli d'affichage (jour du téléphone avant le premier avancement).
 * Téléphone avancé de 5 jours : sur son jour, la série vaudrait 8 ; sur le jour de confiance, 3.
 * L'Accueil appelle exactement `StreakRecordRepository.raise(context, ui.recordToSave)` (HomeScreen.kt).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RecordAvantLePremierAvancementTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private var saved: ClockSource? = null
    private val stores = mutableListOf<ViewModelStore>()

    @After fun clean() = runBlocking {
        stores.forEach { it.clear() }
        StatsRepository.resetForTest()
        StreakRecordRepository.resetForTest(ctx)
        ClockState.resetForTest()
        ClockState.source = saved
    }

    /** Accueil affiché : état calculé par le ViewModel, puis l'appel de l'Accueil. */
    private fun showHome(): HomeUiState {
        val store = ViewModelStore().also { stores += it }
        val ui = ViewModelProvider(store, ViewModelProvider.NewInstanceFactory()).get(HomeViewModel::class.java).state.value
        StreakRecordRepository.raise(ctx, ui.recordToSave)
        return ui
    }

    @Test fun telephone_avance_record_inchange_avant_l_avancement_puis_calcule_sur_le_jour_de_confiance() = runBlocking {
        saved = ClockState.source
        StatsRepository.resetForTest()
        StreakRecordRepository.resetForTest(ctx)
        val zone = ZoneId.systemDefault()
        val phoneDay = LocalDate.now(zone).toEpochDay()
        val trusted = phoneDay - 5
        // Heure de confiance (réseau) 5 jours avant la date du téléphone ; aucune publication encore.
        val noon = LocalDate.ofEpochDay(trusted).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        val fake = FakeClockSource(wallMs = noon, elapsedMs = 5_000_000L, networkMs = noon, zone = zone)
        ClockState.source = fake
        // Première statistique 2 jours avant le jour de confiance (jour sous les limites).
        StatsRepository.addUsage(trusted - 2, "com.instagram.android", 60_000L, endMs = noon)

        val before = showHome()
        assertEquals("repli d'affichage : série comptée jusqu'au jour du téléphone", 8, before.bestStreak)
        assertNull("rien à sauvegarder avant le premier avancement", before.recordToSave)
        assertEquals("record inchangé", 0, StreakRecordRepository.record.value)

        fake.installAndPublish() // premier avancement : jour de confiance publié
        assertEquals(trusted, ClockState.today.value)
        val after = showHome()
        assertEquals("record calculé sur le jour de confiance", 3, after.recordToSave)
        assertEquals(3, StreakRecordRepository.record.value)
    }
}
