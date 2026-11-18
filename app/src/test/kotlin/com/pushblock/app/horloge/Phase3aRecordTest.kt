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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Le record de série n'est JAMAIS monté sur un autre jour que le jour de confiance. Téléphone avancé de 5 jours : sur son jour, la série
 * vaudrait 8 ; sur le jour de confiance, 3. Phase 3b (fin du repli d'affichage) : avant le premier avancement, l'état de l'Accueil est
 * null (rien d'affiché, rien à sauvegarder) ; l'Accueil appelle `StreakRecordRepository.raise(context, ui.bestStreak)` (HomeScreen.kt).
 * L'écran réel (record ET flamme) : `AccueilAvantLePremierAvancementTest`.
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

    /** Accueil affiché : état calculé par le ViewModel, puis l'appel de l'Accueil (seulement s'il y a un état). */
    private fun showHome(): HomeUiState? {
        val store = ViewModelStore().also { stores += it }
        val ui = ViewModelProvider(store, ViewModelProvider.NewInstanceFactory()).get(HomeViewModel::class.java).state.value
        ui?.let { StreakRecordRepository.raise(ctx, it.bestStreak) }
        return ui
    }

    @Test fun telephone_avance_record_inchange_avant_l_avancement_puis_calcule_sur_le_jour_de_confiance() = runBlocking {
        saved = ClockState.source
        ClockState.resetForTest()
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
        StatsRepository.addUsage(trusted - 2, "com.instagram.android", 60_000L)

        assertNull("avant le premier avancement : rien à afficher ni à sauvegarder", showHome())
        assertEquals("record inchangé", 0, StreakRecordRepository.record.value)

        fake.installAndPublish() // premier avancement : jour de confiance publié
        assertEquals(trusted, ClockState.today.value)
        val after = showHome()
        assertNotNull(after)
        // Phase 4b (§16.3, Q35) : la veille du jour de confiance, sans ligne, est sautée : série 2 (avant : 3).
        assertEquals("série du jour de confiance", 2, after!!.bestStreak)
        assertEquals("record calculé sur le jour de confiance", 2, StreakRecordRepository.record.value)
    }
}
