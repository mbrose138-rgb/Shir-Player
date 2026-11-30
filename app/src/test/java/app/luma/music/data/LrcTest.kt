package app.luma.music.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcTest {
    @Test fun parsesSyncedLinesAndSorts() {
        val (lines, synced) = Lrc.parse("[ar:Someone]\n[00:12.50]Second\n[00:01.00]First\n[01:02.3]Third")
        assertTrue(synced)
        assertEquals(listOf(1000L, 12500L, 62300L), lines.map { it.timeMs })
        assertEquals("First", lines[0].text)
    }

    @Test fun multipleTimeTagsOnOneLine() {
        val (lines, _) = Lrc.parse("[00:10.00][00:30.00]Chorus")
        assertEquals(listOf(10000L, 30000L), lines.map { it.timeMs })
        assertTrue(lines.all { it.text == "Chorus" })
    }

    @Test fun offsetIsApplied() {
        val (lines, _) = Lrc.parse("[offset:500]\n[00:10.00]Line")
        assertEquals(9500L, lines[0].timeMs)
    }

    @Test fun plainTextIsUnsynced() {
        val (lines, synced) = Lrc.parse("\nOne\nTwo\n")
        assertFalse(synced)
        assertEquals(listOf("One", "Two"), lines.map { it.text })
    }

    @Test fun currentIndex() {
        val (lines, _) = Lrc.parse("[00:01.00]a\n[00:05.00]b\n[00:09.00]c")
        assertEquals(-1, Lrc.currentIndex(lines, 500))
        assertEquals(1, Lrc.currentIndex(lines, 5000))
        assertEquals(2, Lrc.currentIndex(lines, 60000))
    }

    @Test fun roundTrip() {
        val (lines, _) = Lrc.parse("[00:01.00]a\n[00:05.20]b")
        assertEquals("[00:01.00]a\n[00:05.20]b", Lrc.toText(lines))
    }
}
