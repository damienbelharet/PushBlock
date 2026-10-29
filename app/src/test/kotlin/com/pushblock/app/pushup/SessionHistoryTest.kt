package com.pushblock.app.pushup

import com.pushblock.app.recording.SessionHistory
import com.pushblock.app.recording.SessionRecorder
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionHistoryTest {
    private fun tmpDir() = File(System.getProperty("java.io.tmpdir"), "pushblock_hist_${System.nanoTime()}").also { it.mkdirs() }

    @Test fun summary_reads_mode_count_duration_fps() {
        val dir = tmpDir()
        val f = File(dir, "a.csv")
        f.writeText("timestamp_ms,count,view_mode\n1000,0,FACE\n1500,1,FACE\n3000,2,FACE\n")
        val s = SessionHistory.summarize(f)
        assertEquals("FACE", s.mode)
        assertEquals(2, s.finalCount)
        assertEquals(2000L, s.durationMs)
        assertEquals(1.5, s.avgFps!!, 1e-9)
        dir.deleteRecursively()
    }

    @Test fun summary_of_empty_file_does_not_crash() {
        val dir = tmpDir()
        val f = File(dir, "e.csv")
        f.writeText("timestamp_ms,count,view_mode\n")
        val s = SessionHistory.summarize(f)
        assertNull(s.finalCount); assertNull(s.durationMs); assertNull(s.avgFps)
        dir.deleteRecursively()
    }

    @Test fun name_validation_keeps_csv_and_refuses_forbidden_chars() {
        assertEquals("test.csv", SessionHistory.validateName("test"))
        assertEquals("test.csv", SessionHistory.validateName(" test.csv "))
        assertNull(SessionHistory.validateName(""))
        assertNull(SessionHistory.validateName("a/b"))
        assertNull(SessionHistory.validateName("a:b"))
        assertNull(SessionHistory.validateName(".caché"))
    }

    @Test fun rename_never_overwrites() {
        val dir = tmpDir()
        val a = File(dir, "a.csv").also { it.writeText("A") }
        File(dir, "b.csv").writeText("B")
        assertNull(SessionHistory.rename(a, "b"))
        assertEquals("A", a.readText())
        assertEquals("c.csv", SessionHistory.rename(a, "c")!!.name)
        dir.deleteRecursively()
    }

    @Test fun same_second_sessions_get_distinct_files() {
        val dir = tmpDir()
        val f1 = SessionRecorder.newSessionFile(dir, "FACE", 1_700_000_000_000)
        f1.writeText("x")
        val f2 = SessionRecorder.newSessionFile(dir, "FACE", 1_700_000_000_000)
        assertNotEquals(f1, f2)
        assertEquals("x", f1.readText())
        dir.deleteRecursively()
    }

    @Test fun list_is_newest_first() {
        val dir = tmpDir()
        val old = File(dir, "old.csv").also { it.writeText("x"); it.setLastModified(1_000_000) }
        val new = File(dir, "new.csv").also { it.writeText("x"); it.setLastModified(2_000_000) }
        File(dir, "note.txt").writeText("x")
        assertEquals(listOf(new, old), SessionHistory.listFiles(dir))
        assertTrue(true)
        dir.deleteRecursively()
    }
}
