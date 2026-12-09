package com.pushblock.app.horloge

import com.pushblock.app.xp.XpRepository
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Course de `XpRepository.flush` (vue le 21/11 dans `CorrectionTueAvantJourneyTest`, suite de référence de 447aa67) : une écriture qui se termine PENDANT la
 * copie de la liste des écritures en cours. `toList()` lit la taille (1) PUIS l'élément 0 ; si l'écriture se termine entre les deux (retirée par
 * `invokeOnCompletion`), la liste est vide → `ArrayIndexOutOfBoundsException`, et l'écran de fin du défi libre (qui attend `flush`) plante.
 *
 * Le test place une liste instrumentée à la place de `XpRepository.writes` (`@VisibleForTesting internal var`, plus de réflexion) : à la PREMIÈRE lecture
 * (taille, ou copie du tableau), l'écriture en attente se termine et se retire, exactement comme `invokeOnCompletion` le ferait à cet instant. Entrelacement
 * forcé, donc déterministe. Attendu : `flush` rend la main sans exception, après la fin de l'écriture.
 *
 * 5b bis (relecture Antigravity du 09/12) : `io` lance en LAZY ; une écriture est suivie AVANT de pouvoir s'exécuter.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class XpFlushCourseTest {
    /** Liste dont la première lecture termine et retire l'écriture en attente, juste APRÈS avoir rendu sa valeur. */
    private class FinishesDuringCopy(private val pending: CompletableJob) : CopyOnWriteArrayList<Job>() {
        @Volatile var armed = false
        var reads = 0
        private fun finishNow() {
            if (!armed) return
            armed = false
            pending.complete()
            remove(pending)
        }
        override val size: Int get() { reads++; val s = super.size; finishNow(); return s }
        override fun toArray(): Array<Any?> { reads++; val a = super.toArray(); finishNow(); return a }
    }

    private lateinit var original: CopyOnWriteArrayList<Job>

    @Before fun keep() { original = XpRepository.writes }

    @After fun restore() { XpRepository.writes = original }

    @Test fun une_ecriture_qui_se_termine_pendant_la_copie_ne_fait_pas_planter_flush() = runBlocking {
        val pending = Job()
        val racy = FinishesDuringCopy(pending).apply { add(pending); armed = true }
        XpRepository.writes = racy
        withTimeout(5_000) { XpRepository.flush() }
        assertTrue("flush rend la main APRÈS la fin de l'écriture en attente", pending.isCompleted)
        assertTrue("la course a bien eu lieu pendant la copie", !racy.armed && racy.reads >= 1)
        assertEquals(0, racy.size)
    }

    /** Écriture qui se termine APRÈS la copie : `flush` l'attend (elle n'est ni perdue ni comptée deux fois), puis rend la main. */
    @Test fun une_ecriture_encore_en_cours_est_attendue() = runBlocking {
        val pending = Job()
        val list = CopyOnWriteArrayList<Job>().apply { add(pending) }
        XpRepository.writes = list
        val done = CompletableDeferred<Unit>()
        val waiter = CoroutineScope(Dispatchers.Default).launch { XpRepository.flush(); done.complete(Unit) }
        try {
            delay(100)
            assertTrue("flush attend l'écriture en cours", !done.isCompleted)
            pending.complete(); list.remove(pending)
            withTimeout(5_000) { done.await() }
            waiter.join()
        } finally {
            // Assertion en échec : le waiter (qui boucle dans flush sur une liste jamais vidée) ne survit pas au test.
            waiter.cancel()
            pending.complete()
        }
    }

    /**
     * LAZY : le bloc d'une écriture ne s'exécute qu'une fois la tâche inscrite dans `writes`. Liste instrumentée dont l'ajout prend 300 ms : lancée tout de
     * suite (avant la correction), l'écriture tournait PENDANT l'ajout, sans être suivie par `flush`.
     */
    @Test fun une_ecriture_est_suivie_avant_de_s_executer() = runBlocking {
        val slow = object : CopyOnWriteArrayList<Job>() {
            override fun add(element: Job): Boolean { Thread.sleep(300); return super.add(element) }
        }
        XpRepository.writes = slow
        val tracked = CompletableDeferred<Boolean>()
        val job = XpRepository.io { tracked.complete(currentCoroutineContext()[Job].let { it != null && slow.contains(it) }) }
        assertTrue("le bloc s'exécute alors que l'écriture n'est pas encore suivie par flush", withTimeout(5_000) { tracked.await() })
        withTimeout(5_000) { job.join() }
        withTimeout(5_000) { XpRepository.flush() }
        assertEquals("retirée une fois terminée", 0, slow.size)
    }
}
