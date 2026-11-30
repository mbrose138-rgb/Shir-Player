package app.luma.music.policy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackPolicyTest {

    private val resume = ResumePolicy(minTrackDurationMs = 600_000, nearEndClearMs = 15_000, minSavedPositionMs = 5_000)

    // ---------- resume ----------

    @Test fun shortTrackNeverQualifies() {
        assertFalse(ResumeRules.qualifies(resume, 599_999))
        assertTrue(ResumeRules.qualifies(resume, 600_000))
        assertEquals(0L, ResumeRules.positionToStore(resume, 100_000, 599_999))
    }

    @Test fun disabledNeverQualifies() {
        assertFalse(ResumeRules.qualifies(resume.copy(enabled = false), 3_600_000))
    }

    @Test fun nearEndClears() {
        val d = 1_000_000L
        assertEquals(0L, ResumeRules.positionToStore(resume, d - 15_000, d))
        assertEquals(d - 15_001, ResumeRules.positionToStore(resume, d - 15_001, d))
    }

    @Test fun tinyPositionNotStored() {
        assertEquals(0L, ResumeRules.positionToStore(resume, 4_999, 1_000_000))
        assertEquals(5_000L, ResumeRules.positionToStore(resume, 5_000, 1_000_000))
    }

    @Test fun askVersusAuto() {
        assertEquals(ResumeDecision.Auto(300_000), ResumeRules.decide(resume, 300_000, 1_000_000))
        assertEquals(ResumeDecision.Ask(300_000), ResumeRules.decide(resume.copy(resumeWithoutAsking = false), 300_000, 1_000_000))
        assertEquals(ResumeDecision.None, ResumeRules.decide(resume, 0, 1_000_000))
        assertEquals(ResumeDecision.None, ResumeRules.decide(resume, 990_000, 1_000_000))
    }

    @Test fun backupMaxPositionStillResumes() {
        // From the user's Musicolet backup: 35,067,867 ms saved on a 35,737,078 ms track.
        assertEquals(ResumeDecision.Auto(35_067_867), ResumeRules.decide(resume, 35_067_867, 35_737_078))
    }

    // ---------- play counting ----------

    private fun play(s: ListeningSession, fromPos: Long, toPos: Long, startWall: Long, step: Long = 500): Long {
        var pos = fromPos; var wall = startWall
        while (pos < toPos) {
            pos = minOf(pos + step, toPos); wall += step
            s.sample(pos, wall)
        }
        return wall
    }

    @Test fun percentThreshold() {
        val p = PlayCountPolicy(mode = PlayCountMode.PERCENT, percent = 50)
        val s = ListeningSession("t", 200_000, 0, 0)
        s.setPlaying(true, 0, 0)
        play(s, 0, 99_000, 0)
        assertFalse(s.checkCount(p))
        play(s, 99_000, 100_000, 99_000)
        assertTrue(s.checkCount(p))
        assertFalse("only once per session", s.checkCount(p))
    }

    @Test fun seekJumpEarnsNothing() {
        val p = PlayCountPolicy(mode = PlayCountMode.PERCENT, percent = 50)
        val s = ListeningSession("t", 200_000, 0, 0)
        s.setPlaying(true, 0, 0)
        play(s, 0, 10_000, 0)
        // Undeclared jump to near the end in one sample
        s.sample(195_000, 10_500)
        assertEquals(10_000L, s.listenedMs)
        assertFalse(s.checkCount(p))
        // Declared seek
        s.seeked(100_000, 11_000)
        play(s, 100_000, 110_000, 11_000)
        assertEquals(20_000L, s.listenedMs)
    }

    @Test fun seekToEndAndEndDoesNotCount() {
        val p = PlayCountPolicy(mode = PlayCountMode.PERCENT, percent = 50)
        val s = ListeningSession("t", 200_000, 0, 0)
        s.setPlaying(true, 0, 0)
        s.seeked(199_000, 100)
        s.ended(1_100)
        assertTrue(s.listenedMs <= 1_000)
        assertFalse(s.checkCount(p, reachedEnd = true))
    }

    @Test fun pausedTimeDoesNotCount() {
        val s = ListeningSession("t", 200_000, 0, 0)
        s.setPlaying(true, 0, 0)
        play(s, 0, 5_000, 0)
        s.setPlaying(false, 5_000, 5_000)
        // An hour passes paused; position unchanged
        s.sample(5_000, 3_605_000)
        s.setPlaying(true, 5_000, 3_605_000)
        assertEquals(5_000L, s.listenedMs)
    }

    @Test fun bufferingDoesNotCount() {
        val s = ListeningSession("t", 200_000, 0, 0)
        s.setPlaying(true, 0, 0)
        play(s, 0, 5_000, 0)
        s.setPlaying(false, 5_000, 5_000) // buffering
        s.sample(5_000, 25_000)
        assertEquals(5_000L, s.listenedMs)
    }

    @Test fun fixedTimeMode() {
        val p = PlayCountPolicy(mode = PlayCountMode.FIXED_TIME, fixedTimeMs = 30_000)
        val s = ListeningSession("t", 300_000, 0, 0)
        s.setPlaying(true, 0, 0)
        play(s, 0, 29_500, 0)
        assertFalse(s.checkCount(p))
        play(s, 29_500, 30_000, 29_500)
        assertTrue(s.checkCount(p))
    }

    @Test fun fixedTimeCappedForShortTracks() {
        val p = PlayCountPolicy(mode = PlayCountMode.FIXED_TIME, fixedTimeMs = 60_000, completionToleranceMs = 3_000)
        val s = ListeningSession("t", 20_000, 0, 0)
        assertEquals(17_000L, s.requiredMs(p))
    }

    @Test fun fullCompletionNeedsEnd() {
        val p = PlayCountPolicy(mode = PlayCountMode.FULL_COMPLETION, completionToleranceMs = 3_000)
        val s = ListeningSession("t", 100_000, 0, 0)
        s.setPlaying(true, 0, 0)
        val wall = play(s, 0, 99_500, 0)
        assertFalse(s.checkCount(p, reachedEnd = false))
        s.ended(wall + 500)
        assertTrue(s.checkCount(p, reachedEnd = true))
    }

    @Test fun fullCompletionFailsIfMiddleSkipped() {
        val p = PlayCountPolicy(mode = PlayCountMode.FULL_COMPLETION, completionToleranceMs = 3_000)
        val s = ListeningSession("t", 100_000, 0, 0)
        s.setPlaying(true, 0, 0)
        play(s, 0, 40_000, 0)
        s.seeked(60_000, 40_000)
        val wall = play(s, 60_000, 100_000, 40_000)
        s.ended(wall)
        assertFalse(s.checkCount(p, reachedEnd = true))
    }

    @Test fun fasterSpeedStillCountsHeardContent() {
        val p = PlayCountPolicy(mode = PlayCountMode.PERCENT, percent = 50)
        val s = ListeningSession("t", 100_000, 0, 0)
        s.setPlaying(true, 0, 0)
        var pos = 0L; var wall = 0L
        while (pos < 50_000) { pos += 1_000; wall += 500; s.sample(pos, wall, speed = 2f) }
        assertTrue(s.checkCount(p))
    }

    @Test fun repeatIsNewSession() {
        val p = PlayCountPolicy(mode = PlayCountMode.PERCENT, percent = 50)
        val first = ListeningSession("t", 10_000, 0, 0)
        first.setPlaying(true, 0, 0); play(first, 0, 10_000, 0); first.ended(10_000)
        assertTrue(first.checkCount(p, true))
        val second = ListeningSession("t", 10_000, 0, 10_000)
        second.setPlaying(true, 0, 10_000); play(second, 0, 6_000, 10_000)
        assertTrue(second.checkCount(p))
    }

    @Test fun checkpointClock() {
        val c = CheckpointClock { 5_000 }
        assertTrue(c.due(0)); assertFalse(c.due(4_999)); assertTrue(c.due(5_000))
    }
}
