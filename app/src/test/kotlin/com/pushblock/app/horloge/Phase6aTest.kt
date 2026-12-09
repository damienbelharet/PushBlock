package com.pushblock.app.horloge

import com.pushblock.app.time.ClockMarks
import com.pushblock.app.time.ClockReading
import com.pushblock.app.time.ClockState
import com.pushblock.app.time.ClockStatus
import com.pushblock.app.time.DayCause
import com.pushblock.app.time.FakeClockSource
import com.pushblock.app.time.Moment
import com.pushblock.app.time.ReadCost
import com.pushblock.app.time.TrustedAnchor
import com.pushblock.app.time.TrustedClock
import com.pushblock.app.time.TrustedTime
import com.pushblock.app.ui.screen.clockStatusLines
import java.time.LocalDate
import java.time.ZoneId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 6a (PLAN_horloge_serie.md §18.1) : `ClockStatus` enrichi, repères DEV `PushBlockHorloge` ([ClockMarks]), mesure Q31 ([ReadCost]),
 * lignes du bloc « Horloge » du panneau. Purs (JVM sans Robolectric).
 */
class Phase6aTest {
    private val paris = ZoneId.of("Europe/Paris")
    /** 09/12/2026 23:58:00 à Paris. */
    private val w0 = LocalDate.of(2026, 12, 9).atTime(23, 58).atZone(paris).toInstant().toEpochMilli()
    private val fake = FakeClockSource(wallMs = w0, elapsedMs = 1_000_000L, bootCount = 5, zone = paris, networkMs = w0, apiLevel = 35)
    private var anchor: TrustedAnchor? = null
    private val lines = mutableListOf<String>()
    private val savedMarker = ClockState.marker

    @After fun clean() {
        ClockState.resetForTest()
        ClockState.marker = savedMarker
    }

    /** Un avancement comme `UsageTracker.advanceClock` : lecture, horloge pure, publication. */
    private fun advance(): TrustedTime {
        val r = fake.read()
        val t = TrustedClock.advance(anchor, r)
        anchor = t.anchor
        ClockState.publish(t, Moment.of(t, r), r)
        return t
    }

    private fun step(ms: Long, network: Boolean = true) {
        fake.wallMs += ms
        fake.elapsedMs += ms
        fake.networkMs = if (network) fake.wallMs else null
    }

    @Test fun statut_enrichi_et_dernier_changement_garde() {
        ClockState.marker = { lines += it }
        advance()
        val s0 = ClockState.status.value!!
        assertEquals(w0, s0.nowMs)
        assertEquals(w0, s0.networkMs)
        assertTrue(s0.networkConfirmed)
        assertFalse(s0.rebooted)
        assertNull("aucun changement de jour au premier avancement", s0.lastChange)
        step(3 * 60_000L) // minuit passé
        advance()
        val change = ClockState.status.value!!.lastChange!!
        assertEquals(DayCause.MIDNIGHT, change.cause)
        assertEquals(LocalDate.of(2026, 12, 10).toEpochDay(), change.to)
        step(1_000L, network = false)
        advance()
        val s2 = ClockState.status.value!!
        assertEquals("le dernier changement reste affiché", change, s2.lastChange)
        assertNull("heure réseau absente à cette lecture", s2.networkMs)
        assertTrue(lines.any { it.startsWith("premier avancement du processus") })
        assertTrue(lines.any { it.startsWith("première heure réseau lue") })
        assertEquals(1, lines.count { it.startsWith("première heure réseau lue") })
        assertTrue(lines.toString(), lines.any { it == "changement de jour 2026-12-09 → 2026-12-10, cause MIDNIGHT, jours enjambés 0, sautés non" })
    }

    @Test fun redemarrage_confirme_par_le_reseau_au_meme_avancement() {
        ClockState.marker = { lines += it }
        advance()
        lines.clear()
        // Redémarrage (S6) : nouveau numéro, elapsed reparti de 40 s ; heure réseau déjà là au premier avancement.
        fake.bootCount = 6
        fake.elapsedMs = 40_000L
        fake.wallMs += 90_000L
        fake.networkMs = fake.wallMs
        val t = advance()
        assertTrue(t.rebooted)
        assertFalse("unconfirmed jamais vrai en sortie (§18.2 S6)", t.unconfirmed)
        assertTrue(ClockState.status.value!!.rebooted)
        assertTrue(lines.toString(), lines.any { it.startsWith("redémarrage reconnu : unconfirmed=false") })
        assertTrue(lines.toString(), lines.any { it == "heure confirmée par l'heure réseau (dès l'avancement du redémarrage)" })
        assertTrue("première heure réseau du nouveau démarrage", lines.any { it.startsWith("première heure réseau lue") })
        assertFalse("même jour : aucun changement", lines.any { it.startsWith("changement de jour") })
    }

    @Test fun redemarrage_hors_ligne_puis_confirmation_par_le_telephone() {
        ClockState.marker = { lines += it }
        advance()
        lines.clear()
        fake.bootCount = 6
        fake.elapsedMs = 40_000L
        fake.wallMs += 10 * 60_000L // 10 min plus tard : hors des ±2 min de la borne basse (30 s de temps de ce démarrage)
        fake.networkMs = null
        val t = advance()
        assertTrue(t.rebooted)
        assertTrue(t.unconfirmed)
        assertTrue(lines.toString(), lines.any { it.startsWith("redémarrage reconnu : unconfirmed=true, networkMs=aucune") })
        assertFalse(lines.any { it.startsWith("heure confirmée") })
        // La borne basse rejoint l'heure du téléphone : confirmation à ±2 min.
        step(9 * 60_000L, network = false)
        fake.wallMs -= 9 * 60_000L // téléphone figé pendant que le temps réel passe
        val t2 = advance()
        assertFalse(t2.unconfirmed)
        assertTrue(lines.toString(), lines.any { it == "heure confirmée par l'heure du téléphone (dans la tolérance de la borne basse)" })
    }

    @Test fun passage_coherente_incoherente_et_retour() {
        ClockState.marker = { lines += it }
        advance()
        fake.wallMs += 86_400_000L // heure avancée de +1 j, heure auto coupée : le réseau reste juste
        step(1_000L, network = false)
        fake.networkMs = fake.wallMs - 86_400_000L
        assertFalse(advance().coherent)
        fake.wallMs -= 86_400_000L
        step(1_000L)
        assertTrue(advance().coherent)
        assertEquals(listOf("horloge incohérente : heure du téléphone ignorée", "horloge de nouveau cohérente"), lines.filter { it.startsWith("horloge") })
    }

    @Test fun aucun_repere_sans_marqueur() {
        ClockState.marker = null
        advance()
        assertTrue(lines.isEmpty())
        assertTrue(ClockState.status.value != null)
    }

    @Test fun mesure_q31_rangs_groupes_et_lots() {
        assertEquals(5L, ReadCost.rank(listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 10L), 0.5))
        assertEquals(10L, ReadCost.rank((1L..10L).toList(), 0.99))
        assertEquals(99L, ReadCost.rank((1L..100L).toList(), 0.99))
        assertEquals(1L, ReadCost.rank(listOf(1L), 0.99))
        val c = ReadCost(batch = 4)
        // Un tick (2 lectures sur le thread 1), une lecture hors groupe sur le thread 2, un événement (1 lecture) sur le thread 1.
        c.begin("tick", 1)
        assertTrue(c.onRead(200_000, 1, true, 10_000).isEmpty())
        c.onRead(300_000, 2, false, 10_100) // autre thread : hors du tick
        assertTrue(c.onRead(400_000, 1, true, 10_200).isEmpty())
        c.end(1)
        c.begin("événement", 1)
        val out = c.onRead(1_500_000, 1, true, 11_000)
        c.end(1)
        assertEquals(2, out.size)
        assertEquals("Q31 lot : 4 read() en 1.0 s (3.00 /s), principal 3, autres 1 ; read() médiane 0.300, 99e c. 1.500, max 1.500 ms", out[0])
        // Le tick vaut 0,6 ms (2 lectures du thread 1) ; l'événement n'est pas encore fermé au moment du résumé.
        assertTrue(out[1], out[1].endsWith(" ; tick (n=1, ≤ 2 read()) médiane 0.600, 99e c. 0.600, max 0.600 ms"))
        // Lot suivant : repart de zéro ; le cumul garde tout.
        listOf(100_000L, 100_000L, 100_000L).forEach { c.onRead(it, 1, true, 12_000) }
        val next = c.onRead(100_000, 1, true, 13_000)
        assertEquals("Q31 lot : 4 read() en 1.0 s (3.00 /s), principal 4, autres 0 ; read() médiane 0.100, 99e c. 0.100, max 0.100 ms", next[0])
        assertTrue(next[1], next[1].startsWith("Q31 cumul : 8 read() en 3.0 s"))
        assertTrue(next[1], next[1].contains(" ; événement (n=1, ≤ 1 read()) médiane 1.500"))
    }

    @Test fun lignes_du_bloc_horloge() {
        val a = TrustedAnchor(w0, 1_000L, 7, "Europe/Paris", LocalDate.of(2026, 12, 9).toEpochDay(), 1_000L, w0, networkConfirmed = true)
        val change = com.pushblock.app.time.DayChange(LocalDate.of(2026, 12, 6).toEpochDay(), LocalDate.of(2026, 12, 9).toEpochDay(), DayCause.REBOOT)
        val s = ClockStatus(false, true, false, a, nowMs = w0, networkMs = w0 + 1_500L, rebooted = true, lastChange = change)
        val l = clockStatusLines(s, 61_000L)
        val texts = l.map { it.first }
        assertEquals("État : INCOHÉRENTE (heure du téléphone ignorée)" to true, l[0])
        assertTrue(texts.toString(), "Heure de confiance : 09/12/2026 23:58:00" in texts)
        assertTrue(texts.toString(), "Heure réseau lue : 09/12/2026 23:58:01 (écart +1,5 s)" in texts)
        assertTrue(texts.toString(), "Ancre : 09/12/2026 23:58:00 · démarrage n° 7 · fuseau Europe/Paris · jour 09/12/2026" in texts)
        assertTrue(texts.toString(), "Dernier changement de jour : 06/12/2026 → 09/12/2026 (REBOOT), 2 jour(s) enjambé(s), sautés" in texts)
        assertTrue(texts.toString(), "Hors surveillance aujourd'hui : 61 s" in texts)
        assertTrue(texts.toString(), texts.any { it.endsWith("redémarrage reconnu au dernier avancement") })
        assertEquals(listOf("Pas encore d'avancement de l'horloge" to false), clockStatusLines(null, null))
        val calm = clockStatusLines(s.copy(coherent = true, unconfirmed = false, networkMs = null, lastChange = null), 0L).map { it.first }
        assertTrue(calm.toString(), "Heure réseau lue : aucune" in calm && "Dernier changement de jour : aucun depuis le lancement" in calm)
        assertEquals(2L, ClockMarks.crossedCount(change))
    }

    @Test fun lecture_brute_conservee() {
        // ClockReading inchangé : la mesure ne touche pas à la lecture (aucun changement de comportement).
        val r: ClockReading = fake.read()
        assertEquals(w0, r.wallMs)
    }
}
