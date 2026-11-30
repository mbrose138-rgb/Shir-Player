package app.luma.music.playback

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Loudness analysis for ReplayGain (Musicolet 6.3 "calculate ReplayGain").
 * Decodes with the phone's codecs, measures 50 ms RMS blocks, takes the 95th percentile
 * (ReplayGain 1 style, without the equal-loudness filter) and targets -18 dBFS.
 * Results are approximate and stored in Luma's database, not written into files.
 */
object ReplayGainCalc {
    data class Result(val gainDb: Float, val peak: Float, val loudnessDb: Float, val durationMs: Long)

    suspend fun analyse(path: String): Result? = withContext(Dispatchers.IO) {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(path)
            val track = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return@withContext null
            ex.selectTrack(track)
            val fmt = ex.getTrackFormat(track)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: return@withContext null
            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(fmt, null, null, 0); codec.start()
            val info = MediaCodec.BufferInfo()
            var channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var isFloat = false
            val blocks = ArrayList<Float>(4096)
            var blockLen = rate / 20; var acc = 0.0; var n = 0; var peak = 0f; var frames = 0L
            var inDone = false; var outDone = false
            while (!outDone) {
                ensureActive()
                if (!inDone) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val buf = codec.getInputBuffer(i)!!
                        val size = ex.readSampleData(buf, 0)
                        if (size < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                        else { codec.queueInputBuffer(i, 0, size, ex.sampleTime, 0); ex.advance() }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val of = codec.outputFormat
                    channels = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT); rate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE); blockLen = rate / 20
                    isFloat = of.containsKey(MediaFormat.KEY_PCM_ENCODING) && of.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                } else if (o >= 0) {
                    val buf = codec.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder())
                    buf.position(info.offset); buf.limit(info.offset + info.size)
                    if (isFloat) {
                        val fb = buf.asFloatBuffer()
                        while (fb.remaining() >= channels) {
                            var sum = 0.0
                            repeat(channels) { val v = fb.get(); val a = abs(v); if (a > peak) peak = a; sum += v.toDouble() * v }
                            acc += sum / channels; n++; frames++
                            if (n >= blockLen) { blocks += (acc / n).toFloat(); acc = 0.0; n = 0 }
                        }
                    } else {
                        val sb = buf.asShortBuffer()
                        while (sb.remaining() >= channels) {
                            var sum = 0.0
                            repeat(channels) { val v = sb.get() / 32768f; val a = abs(v); if (a > peak) peak = a; sum += v.toDouble() * v }
                            acc += sum / channels; n++; frames++
                            if (n >= blockLen) { blocks += (acc / n).toFloat(); acc = 0.0; n = 0 }
                        }
                    }
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
                }
            }
            codec.stop(); codec.release()
            if (blocks.isEmpty()) return@withContext null
            blocks.sort()
            val ms = blocks[((blocks.size - 1) * 0.95).toInt()].coerceAtLeast(1e-10f)
            val loud = (10 * log10(ms.toDouble())).toFloat()
            Result((-18f - loud).coerceIn(-24f, 24f), peak, loud, frames * 1000 / rate.coerceAtLeast(1))
        } catch (_: Throwable) { null } finally { ex.release() }
    }

    /** Album loudness from track loudness, energy-weighted by duration. */
    fun albumGain(tracks: List<Result>): Float {
        val total = tracks.sumOf { it.durationMs }.coerceAtLeast(1)
        val energy = tracks.sumOf { Math.pow(10.0, it.loudnessDb / 10.0) * it.durationMs } / total
        return (-18f - (10 * log10(energy)).toFloat()).coerceIn(-24f, 24f)
    }

    @Suppress("unused") private fun rms(x: Double) = sqrt(x)
}
