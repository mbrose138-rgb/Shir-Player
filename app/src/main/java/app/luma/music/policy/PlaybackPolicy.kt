package app.luma.music.policy

import kotlinx.serialization.Serializable

/**
 * Pure-Kotlin rules for per-track resume position and play-count qualification.
 * No Android imports: unit-tested in app/src/test.
 */

enum class PlayCountMode { PERCENT, FIXED_TIME, FULL_COMPLETION }

@Serializable
data class ResumePolicy(
    val enabled: Boolean = true,
    /** Tracks shorter than this never remember a position. */
    val minTrackDurationMs: Long = 10 * 60_000L,
    /** true = jump straight to the saved position; false = ask the user first. */
    val resumeWithoutAsking: Boolean = true,
    /** How often a playing track's position is written to storage. */
    val checkpointIntervalMs: Long = 5_000L,
    /** If the saved position is within this distance of the end, the position is cleared instead. */
    val nearEndClearMs: Long = 15_000L,
    /** Positions before this point are not worth remembering. */
    val minSavedPositionMs: Long = 5_000L,
)

@Serializable
data class PlayCountPolicy(
    val mode: PlayCountMode = PlayCountMode.PERCENT,
    /** PERCENT mode: share of the track (1..100) that must be genuinely heard. */
    val percent: Int = 50,
    /** FIXED_TIME mode: listening time required (capped at track length minus tolerance). */
    val fixedTimeMs: Long = 30_000L,
    /** FULL_COMPLETION: how much may be missed and still count as "whole track". */
    val completionToleranceMs: Long = 3_000L,
)

sealed interface ResumeDecision {
    data object None : ResumeDecision
    data class Auto(val positionMs: Long) : ResumeDecision
    data class Ask(val positionMs: Long) : ResumeDecision
}

object ResumeRules {
    fun qualifies(policy: ResumePolicy, durationMs: Long): Boolean =
        policy.enabled && durationMs > 0 && durationMs >= policy.minTrackDurationMs

    /**
     * Value to persist for a track at [positionMs]. 0 means "no saved position".
     * Returns null when the track does not qualify at all (caller should store 0 too).
     */
    fun positionToStore(policy: ResumePolicy, positionMs: Long, durationMs: Long): Long {
        if (!qualifies(policy, durationMs)) return 0L
        if (positionMs < policy.minSavedPositionMs) return 0L
        if (durationMs - positionMs <= policy.nearEndClearMs) return 0L
        return positionMs.coerceAtMost(durationMs)
    }

    fun decide(policy: ResumePolicy, savedPositionMs: Long, durationMs: Long): ResumeDecision {
        if (!qualifies(policy, durationMs)) return ResumeDecision.None
        val pos = positionToStore(policy, savedPositionMs, durationMs)
        if (pos <= 0L) return ResumeDecision.None
        return if (policy.resumeWithoutAsking) ResumeDecision.Auto(pos) else ResumeDecision.Ask(pos)
    }
}

/**
 * Tracks genuine listening time for one playback of one track.
 *
 * Feed it position samples with wall-clock timestamps. Time only accrues while the player
 * reports it is really playing (not paused, not buffering), and only for position advances
 * that are plausible for the elapsed wall time at the current speed. Larger jumps are seeks
 * and earn nothing, so seeking to the end can never earn a play.
 *
 * A session counts at most once. A repeat or a fresh start of the track is a new session;
 * seeking back to 0 within the same playback is not.
 */
class ListeningSession(
    val trackKey: String,
    val durationMs: Long,
    startPositionMs: Long,
    startWallMs: Long,
) {
    var listenedMs: Long = 0L
        private set
    var counted: Boolean = false
        private set

    private var lastPos = startPositionMs
    private var lastWall = startWallMs
    private var playing = false

    /** Call whenever play/pause/buffering state changes, with the position at that moment. */
    fun setPlaying(isPlaying: Boolean, positionMs: Long, wallMs: Long) {
        if (playing) accrue(positionMs, wallMs, speed = lastSpeed)
        playing = isPlaying
        lastPos = positionMs
        lastWall = wallMs
    }

    private var lastSpeed = 1f

    /** Periodic sample while playing. */
    fun sample(positionMs: Long, wallMs: Long, speed: Float = 1f) {
        lastSpeed = speed
        if (playing) accrue(positionMs, wallMs, speed)
        lastPos = positionMs
        lastWall = wallMs
    }

    /** The user (or code) moved the playhead. Nothing between old and new positions is "heard". */
    fun seeked(newPositionMs: Long, wallMs: Long) {
        if (playing) accrue(lastPos, wallMs, lastSpeed) // nothing gained, just reset clocks
        lastPos = newPositionMs
        lastWall = wallMs
    }

    /** Track reached its natural end while playing. */
    fun ended(wallMs: Long) {
        if (playing) accrue(durationMs, wallMs, lastSpeed)
        lastPos = durationMs
        lastWall = wallMs
        playing = false
    }

    private fun accrue(positionMs: Long, wallMs: Long, speed: Float) {
        val posDelta = positionMs - lastPos
        val wallDelta = (wallMs - lastWall).coerceAtLeast(0L)
        if (posDelta <= 0L) return
        val plausible = (wallDelta * speed.coerceIn(0.1f, 8f)).toLong() + SLACK_MS
        if (posDelta > plausible) return // a jump: treat as seek
        listenedMs += posDelta
    }

    fun requiredMs(policy: PlayCountPolicy): Long {
        if (durationMs <= 0L) return Long.MAX_VALUE
        return when (policy.mode) {
            PlayCountMode.PERCENT -> durationMs * policy.percent.coerceIn(1, 100) / 100
            PlayCountMode.FIXED_TIME ->
                policy.fixedTimeMs.coerceAtMost((durationMs - policy.completionToleranceMs).coerceAtLeast(1L))
            PlayCountMode.FULL_COMPLETION -> (durationMs - policy.completionToleranceMs).coerceAtLeast(1L)
        }
    }

    /**
     * Returns true exactly once, the first time the policy is satisfied.
     * FULL_COMPLETION additionally requires [reachedEnd].
     */
    fun checkCount(policy: PlayCountPolicy, reachedEnd: Boolean = false): Boolean {
        if (counted) return false
        if (policy.mode == PlayCountMode.FULL_COMPLETION && !reachedEnd) return false
        if (listenedMs >= requiredMs(policy)) {
            counted = true
            return true
        }
        return false
    }

    companion object {
        /** Tolerance for sampling jitter between wall clock and player clock. */
        const val SLACK_MS = 1_200L
    }
}

/** Throttles checkpoint writes. */
class CheckpointClock(private val intervalMs: () -> Long) {
    private var last = Long.MIN_VALUE
    fun due(nowMs: Long): Boolean {
        if (last == Long.MIN_VALUE || nowMs - last >= intervalMs()) { last = nowMs; return true }
        return false
    }
    fun reset() { last = Long.MIN_VALUE }
}
