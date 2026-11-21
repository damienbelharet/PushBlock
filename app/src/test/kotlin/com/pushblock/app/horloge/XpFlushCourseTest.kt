package com.pushblock.app.horloge

import com.pushblock.app.xp.XpRepository
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.Job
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
 * Le test place une liste instrumentée à la place de `writes` (même classe, `CopyOnWriteArrayList`) : à la PREMIÈRE lecture (taille, ou copie du tableau),
 * l'écriture en attente se termine et se retire, exactement comme `invokeOnCompletion` le ferait à cet instant. Entrelacement forcé, donc déterministe.
 * Attendu : `flush` rend la main sans exception, après la fin de l'écriture.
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

    private val field = XpRepository::class.java.getDeclaredField("writes")
    private val unsafe = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").also { it.isAccessible = true }.get(null) as sun.misc.Unsafe
    private lateinit var original: Any

    private fun swap(value: Any) {
        @Suppress("DEPRECATION") unsafe.putObject(unsafe.staticFieldBase(field), unsafe.staticFieldOffset(field), value)
    }

    @Before fun keep() {
        field.isAccessible = true
        original = field.get(null)
    }

    @After fun restore() = swap(original)

    @Test fun une_ecriture_qui_se_termine_pendant_la_copie_ne_fait_pas_planter_flush() = runBlocking {
        val pending = Job()
        val racy = FinishesDuringCopy(pending).apply { add(pending); armed = true }
        swap(racy)
        assertTrue("liste instrumentée en place", field.get(null) === racy)
        withTimeout(5_000) { XpRepository.flush() }
        assertTrue("flush rend la main APRÈS la fin de l'écriture en attente", pending.isCompleted)
        assertTrue("la course a bien eu lieu pendant la copie", !racy.armed && racy.reads >= 1)
        assertEquals(0, racy.size)
    }

    /** Écriture qui se termine APRÈS la copie : `flush` l'attend (elle n'est ni perdue ni comptée deux fois), puis rend la main. */
    @Test fun une_ecriture_encore_en_cours_est_attendue() = runBlocking {
        val pending = Job()
        val list = CopyOnWriteArrayList<Job>().apply { add(pending) }
        swap(list)
        val done = kotlinx.coroutines.CompletableDeferred<Unit>()
        val waiter = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch { XpRepository.flush(); done.complete(Unit) }
        kotlinx.coroutines.delay(100)
        assertTrue("flush attend l'écriture en cours", !done.isCompleted)
        pending.complete(); list.remove(pending)
        withTimeout(5_000) { done.await() }
        waiter.join()
    }
}
