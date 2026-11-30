package app.luma.music.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneOffset

class TrackKeysTest {
    @Test fun musicoletUriAndDevicePathMatch() {
        val a = TrackKeys.fromPath("file:///storage/external_sd/1%20MUZIK/Yagel%20Harush/a+b.mp3")
        val b = TrackKeys.fromPath("/storage/1A2B-3C4D/1 MUZIK/Yagel Harush/a+b.mp3")
        assertEquals("1 muzik/yagel harush/a+b.mp3", a)
        assertEquals(a, b)
    }

    @Test fun logPathForm() {
        assertEquals("record/x.wav", TrackKeys.fromPath("Storage/external_sd/record/x.wav"))
    }

    @Test fun internalStorage() {
        assertEquals("music/x.mp3", TrackKeys.fromPath("/storage/emulated/0/Music/x.mp3"))
    }

    @Test fun hebrewEncoded() {
        assertEquals("1 muzik/שמע.mp3", TrackKeys.fromPath("file:///storage/external_sd/1%20MUZIK/%D7%A9%D7%9E%D7%A2.mp3"))
    }

    @Test fun periods() {
        val t = 1_791_335_233_000L // 2026-10-07T01:07:13Z
        assertEquals(202610, Periods.monthId(t, ZoneOffset.UTC))
        assertEquals(2026, Periods.yearId(t, ZoneOffset.UTC))
        assertEquals(202641, Periods.weekId(t, ZoneOffset.UTC))
    }
}
