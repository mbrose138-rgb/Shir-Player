package app.luma.music.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/**
 * Music-quality speed and pitch (native, Signalsmith Stretch, MIT licence).
 *
 * Changing the speed while keeping the pitch means cutting the sound into short pieces and joining them
 * again. Media3's built-in way (Sonic) was made for speech and smears music. This one works on the
 * frequencies of the music instead, which keeps chords, cymbals and beats much cleaner.
 */
object HqStretch {
    /** The native library loaded (it's in every APK; this is just a safety net). */
    val available: Boolean = runCatching { System.loadLibrary("lumastretch"); true }.getOrDefault(false)
    /** Settings → developer option; off = Media3's own (Sonic) for everything. */
    @Volatile var enabled = true
    /** 0 Fuller, 1 Balanced, 2 Sharper (Settings → Speed sound). Used from the next speed change. */
    @Volatile var sound = 0

    @JvmStatic external fun nCreate(channels: Int, sampleRate: Int, sound: Int): Long
    @JvmStatic external fun nDestroy(handle: Long)
    @JvmStatic external fun nReset(handle: Long)
    @JvmStatic external fun nSetTranspose(handle: Long, factor: Float)
    @JvmStatic external fun nSeekLength(handle: Long, rate: Float): Int
    @JvmStatic external fun nTailLength(handle: Long, rate: Float): Int
    @JvmStatic external fun nOutputSeek(handle: Long, input: ShortArray, frames: Int)
    @JvmStatic external fun nProcess(handle: Long, input: ShortArray, inFrames: Int, output: ShortArray, outFrames: Int)
    @JvmStatic external fun nFlush(handle: Long, output: ShortArray, outFrames: Int, rate: Float)
}

/**
 * Streams 16-bit PCM through the native stretcher: the first moments are used to line the output up with
 * the start of the music (so nothing is cut off and the position stays right), then every piece of input
 * gives exactly input ÷ speed frames of output, and the end of the stream gives back what's still inside.
 */
class HqStream(private val channels: Int, sampleRate: Int, val sound: Int) {
    private val handle = HqStretch.nCreate(channels, sampleRate, sound)
    private var speed = 1f
    private var primed = false
    private var prime = ShortArray(0)
    private var primeFrames = 0
    private var carry = 0.0
    private var inArr = ShortArray(0)
    private var outArr = ShortArray(0)

    fun start(speed: Float, pitch: Float) {
        this.speed = speed
        HqStretch.nReset(handle)
        HqStretch.nSetTranspose(handle, pitch)
        primed = false; primeFrames = 0; carry = 0.0
    }

    /** [frames] interleaved frames in [input] → output frames written via [sink] (array, frame count). */
    fun process(input: ShortArray, frames: Int, sink: (ShortArray, Int) -> Unit) {
        var src = input
        var n = frames
        if (!primed) {
            val need = HqStretch.nSeekLength(handle, speed)
            if (prime.size < (primeFrames + n) * channels) prime = prime.copyOf(maxOf((primeFrames + n) * channels, need * channels))
            System.arraycopy(input, 0, prime, primeFrames * channels, n * channels)
            primeFrames += n
            if (primeFrames < need) return
            HqStretch.nOutputSeek(handle, prime, need)
            primed = true
            n = primeFrames - need
            src = prime.copyOfRange(need * channels, primeFrames * channels)
            primeFrames = 0
            if (n == 0) return
        }
        val want = carry + n / speed
        val outN = want.toInt()
        carry = want - outN
        if (outArr.size < outN * channels) outArr = ShortArray(outN * channels)
        HqStretch.nProcess(handle, src, n, outArr, outN)
        if (outN > 0) sink(outArr, outN)
    }

    /** End of the stream: what is still inside the stretcher. */
    fun finish(sink: (ShortArray, Int) -> Unit) {
        var tail = HqStretch.nTailLength(handle, speed)
        if (!primed) {
            if (primeFrames == 0) return
            // A very short stream: line up with what there is (padded with silence), then empty it out
            val need = HqStretch.nSeekLength(handle, speed)
            val padded = prime.copyOf(maxOf(need, primeFrames) * channels)
            for (i in primeFrames * channels until padded.size) padded[i] = 0
            HqStretch.nOutputSeek(handle, padded, need)
            primed = true
            tail = (primeFrames / speed).toInt()
        }
        if (tail <= 0) return
        if (outArr.size < tail * channels) outArr = ShortArray(tail * channels)
        HqStretch.nFlush(handle, outArr, tail, speed)
        sink(outArr, tail)
    }

    fun inputArray(frames: Int): ShortArray {
        if (inArr.size < frames * channels) inArr = ShortArray(frames * channels)
        return inArr
    }

    fun release() = HqStretch.nDestroy(handle)
}

/** Media3 audio processor around [HqStream]. Works like Media3's own speed processor (Sonic) from the outside. */
@OptIn(UnstableApi::class)
class HqStretchProcessor : AudioProcessor {
    private var speed = 1f
    private var pitch = 1f
    private var pendingFormat = AudioProcessor.AudioFormat.NOT_SET
    private var format = AudioProcessor.AudioFormat.NOT_SET
    private var stream: HqStream? = null
    private var output: ByteBuffer = AudioProcessor.EMPTY_BUFFER
    private var buffer: ByteBuffer = AudioProcessor.EMPTY_BUFFER
    private var inputEnded = false

    /** Takes effect at the next flush, which the audio output does right after changing the speed. */
    fun setParameters(speed: Float, pitch: Float) { this.speed = speed; this.pitch = pitch }

    /** Position in the music for a stretch of time played out. */
    fun getMediaDuration(playoutDuration: Long): Long = (playoutDuration * speed.toDouble()).toLong()

    override fun getDurationAfterProcessorApplied(durationUs: Long): Long = (durationUs / speed.toDouble()).toLong()

    override fun configure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        pendingFormat = inputAudioFormat
        return inputAudioFormat
    }

    override fun isActive(): Boolean =
        pendingFormat.sampleRate != Format.NO_VALUE && HqStretch.available && (abs(speed - 1f) >= 0.001f || abs(pitch - 1f) >= 0.001f)

    override fun queueInput(inputBuffer: ByteBuffer) {
        val s = stream ?: return
        val ch = format.channelCount
        val frames = inputBuffer.remaining() / (2 * ch)
        if (frames == 0) return
        val arr = s.inputArray(frames)
        inputBuffer.asShortBuffer().get(arr, 0, frames * ch)
        inputBuffer.position(inputBuffer.position() + frames * ch * 2)
        s.process(arr, frames) { out, n -> append(out, n * ch) }
    }

    override fun queueEndOfStream() {
        if (!inputEnded) stream?.finish { out, n -> append(out, n * format.channelCount) }
        inputEnded = true
    }

    /** Adds samples to the pending output (keeping anything not read yet). */
    private fun append(samples: ShortArray, count: Int) {
        val pending = output.remaining()
        val need = pending + count * 2
        if (buffer.capacity() < need) {
            val bigger = ByteBuffer.allocateDirect(need * 2).order(ByteOrder.nativeOrder())
            bigger.put(output); buffer = bigger
        } else if (pending > 0) {
            val keep = ByteArray(pending); output.get(keep); buffer.clear(); buffer.put(keep)
        } else buffer.clear()
        buffer.asShortBuffer().put(samples, 0, count)
        buffer.position(buffer.position() + count * 2)
        buffer.flip()
        output = buffer
    }

    override fun getOutput(): ByteBuffer {
        val out = output
        output = AudioProcessor.EMPTY_BUFFER
        return out
    }

    override fun isEnded(): Boolean = inputEnded && !output.hasRemaining()

    @Deprecated("Media3 calls flush(StreamMetadata)")
    override fun flush() = restart()

    override fun flush(streamMetadata: AudioProcessor.StreamMetadata) = restart()

    private fun restart() {
        if (isActive()) {
            val f = pendingFormat
            if (stream == null || f != format || stream?.sound != HqStretch.sound) {
                stream?.release()
                stream = HqStream(f.channelCount, f.sampleRate, HqStretch.sound)
            }
            format = f
            stream?.start(speed, pitch)
        }
        output = AudioProcessor.EMPTY_BUFFER
        inputEnded = false
    }

    override fun reset() {
        stream?.release(); stream = null
        speed = 1f; pitch = 1f
        pendingFormat = AudioProcessor.AudioFormat.NOT_SET
        format = AudioProcessor.AudioFormat.NOT_SET
        output = AudioProcessor.EMPTY_BUFFER
        buffer = AudioProcessor.EMPTY_BUFFER
        inputEnded = false
    }
}

/**
 * The audio chain for the player: equaliser → silence skipping → speed/pitch.
 * Speed with the pitch kept (or pitch on its own) goes through the music-quality stretcher; "pitch follows
 * speed" is a plain faster/slower playback, which Media3's Sonic does cleanly by itself.
 */
@OptIn(UnstableApi::class)
class LumaAudioChain(vararg first: AudioProcessor) : AudioProcessorChain {
    private val silence = SilenceSkippingAudioProcessor()
    private val hq = HqStretchProcessor()
    private val sonic = SonicAudioProcessor()
    private val processors: Array<AudioProcessor> = arrayOf(*first, silence, hq, sonic)

    override fun getAudioProcessors(): Array<AudioProcessor> = processors

    override fun applyPlaybackParameters(playbackParameters: PlaybackParameters): PlaybackParameters {
        val sp = playbackParameters.speed
        val pi = playbackParameters.pitch
        val useHq = HqStretch.available && HqStretch.enabled && abs(sp - pi) > 0.001f
        if (useHq) { hq.setParameters(sp, pi); sonic.setSpeed(1f); sonic.setPitch(1f) }
        else { hq.setParameters(1f, 1f); sonic.setSpeed(sp); sonic.setPitch(pi) }
        return playbackParameters
    }

    override fun applySkipSilenceEnabled(skipSilenceEnabled: Boolean): Boolean {
        silence.setEnabled(skipSilenceEnabled)
        return skipSilenceEnabled
    }

    override fun getMediaDuration(playoutDuration: Long): Long = when {
        hq.isActive() -> hq.getMediaDuration(playoutDuration)
        sonic.isActive() -> sonic.getMediaDuration(playoutDuration)
        else -> playoutDuration
    }

    override fun getSkippedOutputFrameCount(): Long = silence.skippedFrames
}
