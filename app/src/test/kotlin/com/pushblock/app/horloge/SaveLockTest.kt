package com.pushblock.app.horloge

import com.pushblock.app.usage.UsageTracker
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Faux disque : un `edit` peut être ralenti (suspendu jusqu'à [release]), comme un `DataStore.edit` lent.
 * Les écritures de l'ancre sont notées dans l'ordre où elles arrivent sur le disque.
 */
private class FauxDisque {
    @Volatile var anchor: String? = null
    val writes: MutableList<String> = java.util.Collections.synchronizedList(mutableListOf())

    suspend fun edit(gate: CompletableDeferred<Unit>? = null, entered: CompletableDeferred<Unit>? = null, block: FauxDisque.() -> Unit) {
        entered?.complete(Unit)
        gate?.await()
        block()
    }
}

/**
 * Phase 3b, défaut trouvé : deux sauvegardes « stats puis minuteur + ancre » lancées l'une après l'autre. La première est
 * suspendue dans l'`edit` des stats (ralenti) ; sans [UsageTracker] `saveLock`, la seconde passe devant et l'ancre la plus
 * ANCIENNE est écrite en dernier (le disque garde l'ancre 1). Avec le verrou, la seconde attend : l'ancre 2 reste sur le disque.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SaveLockTest {
    @Test fun deux_sauvegardes_entrelacees_l_ancre_la_plus_recente_reste_sur_le_disque() = runBlocking {
        val stats = FauxDisque()
        val usage = FauxDisque()
        val slow = CompletableDeferred<Unit>()
        val entered = CompletableDeferred<Unit>()

        // Sauvegarde 1 (instantané le plus ancien) : son edit des stats est ralenti.
        val s1 = UsageTracker.launchSave(
            { stats.edit(gate = slow, entered = entered) { writes += "stats-1" } },
            { usage.edit { anchor = "ancre-1"; writes += "ancre-1" } },
        )
        withTimeout(5_000) { entered.await() } // la sauvegarde 1 est bien suspendue dans son edit
        // Sauvegarde 2 (instantané le plus récent), lancée pendant que la 1 est suspendue.
        val s2 = UsageTracker.launchSave(
            { stats.edit { writes += "stats-2" } },
            { usage.edit { anchor = "ancre-2"; writes += "ancre-2" } },
        )
        // Laisse à la sauvegarde 2 le temps de passer devant si rien ne l'en empêche.
        withTimeoutOrNull(500) { s2.join() }
        slow.complete(Unit)
        withTimeout(5_000) { joinAll(s1, s2) }

        assertEquals("ordre des écritures de l'ancre", listOf("ancre-1", "ancre-2"), usage.writes.toList())
        assertEquals("ancre finale sur le disque = la plus récente", "ancre-2", usage.anchor)
    }
}
