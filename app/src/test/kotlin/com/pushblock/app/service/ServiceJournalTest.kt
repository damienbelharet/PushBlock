package com.pushblock.app.service

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

/** Journal du service d'accessibilité (logique pure) et délai de contrôle après mise à jour. */
class ServiceJournalTest {
    private fun e(t: Long, ev: String = "onUnbind", d: String = "") = JournalEntry(t, ev, d)

    @Test fun appendKeepsOnlyTheLastFifty() {
        var l = emptyList<JournalEntry>()
        repeat(80) { l = JournalLog.append(l, e(it.toLong())) }
        assertEquals(JournalLog.MAX_ENTRIES, l.size)
        assertEquals(30L, l.first().timeMs)
        assertEquals(79L, l.last().timeMs)
    }

    @Test fun encodeDecodeRoundTrip() {
        val l = listOf(e(1, "onServiceConnected"), e(2, "onUnbind", "après mise à jour"), e(3, "onDestroy"))
        assertEquals(l, JournalLog.decode(JournalLog.encode(l)))
    }

    @Test fun detailWithSeparatorsStaysOnOneLine() {
        val l = JournalLog.decode(JournalLog.encode(listOf(e(1, "x", "a|b\nc"))))
        assertEquals(1, l.size)
        assertEquals("a/b c", l[0].detail)
    }

    @Test fun decodeIgnoresGarbageAndEmpty() {
        assertTrue(JournalLog.decode(null).isEmpty())
        assertTrue(JournalLog.decode("").isEmpty())
        assertEquals(listOf(e(5, "onDestroy")), JournalLog.decode("pas une ligne\n|vide\nabc|x|y\n5|onDestroy|"))
    }

    @Test fun decodeCapsAtFifty() {
        val raw = (1..70).joinToString("\n") { "$it|ev|" }
        val l = JournalLog.decode(raw)
        assertEquals(50, l.size)
        assertEquals(21L, l.first().timeMs)
    }

    @Test fun formatIsReadable() {
        assertEquals("1970-01-01 00:00:01 onUnbind", e(1000).format(ZoneOffset.UTC))
        assertEquals("1970-01-01 00:00:01 onUnbind (raison)", e(1000, d = "raison").format(ZoneOffset.UTC))
    }

    @Test fun checkIsDelayedOnlyAfterAnUpdate() {
        assertEquals(10_000L, ProtectionMonitor.checkDelayMs(Intent.ACTION_MY_PACKAGE_REPLACED))
        assertEquals(0L, ProtectionMonitor.checkDelayMs(Intent.ACTION_BOOT_COMPLETED))
        assertEquals(0L, ProtectionMonitor.checkDelayMs(null))
    }
}
