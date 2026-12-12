package app.luma.music.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Settings shared between the UI thread and the audio thread. Replace the whole object to change them. */
data class EqConfig(
    val enabled: Boolean = false,
    val gainsDb: List<Float> = List(10) { 0f },
    val preampDb: Float = 0f,
    val bassDb: Float = 0f,
    val balance: Float = 0f, // -1 = left only, +1 = right only
    /** Centre of each band (hand-placed points); empty = evenly spaced for gainsDb.size bands. */
    val freqsHz: List<Float> = emptyList(),
    /** Width of each band in octaves; 0 (or missing) = automatic from the neighbouring bands. */
    val widthsOct: List<Float> = emptyList(),
)

object LumaEq {
    @Volatile var config = EqConfig()
    /** The equaliser screen is open: measure the music for the moving bars. */
    @Volatile var meterOn = false
    /** Loudness of each bar (0..1) for the equaliser screen, and when it was measured. */
    @Volatile var levels = FloatArray(METER_BARS)
    @Volatile var levelsAt = 0L
    const val METER_BARS = 36
    /** Frequencies of the moving bars, 30 Hz … 16 kHz. */
    val meterFreqs: List<Float> = (0 until METER_BARS).map { i -> (30.0 * (16000.0 / 30.0).pow(i / (METER_BARS - 1.0))).toFloat() }

    /** Log-spaced centre frequencies, e.g. 10 bands = 31 Hz … 16 kHz (Musicolet offers 3, 5, 10, 15, 31). */
    fun centres(n: Int): List<Float> {
        if (n <= 1) return listOf(1000f)
        val lo = if (n <= 5) 60.0 else if (n <= 10) 31.0 else 25.0
        val hi = if (n <= 5) 12000.0 else 16000.0
        return (0 until n).map { i -> (lo * (hi / lo).pow(i / (n - 1.0))).toFloat() }
    }
}

/**
 * Luma's equaliser (Musicolet 6.1 "number of bands"): a cascade of peaking biquads plus a
 * low-shelf for bass, a pre-amp and left/right balance, on 16-bit PCM inside ExoPlayer.
 * Works the same on every phone, unlike the system equaliser whose bands vary by device.
 */
@OptIn(UnstableApi::class)
class LumaEqProcessor : BaseAudioProcessor() {
    private var rate = 44100
    private var channels = 2
    private var built: EqConfig? = null
    private var builtRate = 0
    // per filter: b0 b1 b2 a1 a2 ; per channel per filter state: x1 x2 y1 y2
    private var coef = DoubleArray(0)
    private var state = DoubleArray(0)
    private var filters = 0
    private var gainL = 1.0
    private var gainR = 1.0
    // Smooth changes: for one buffer after a slider moves, the filters glide from the old settings to the new
    // ones instead of jumping (a jump is the click or "zipper" sound while adjusting).
    private var prevCoef: DoubleArray? = null
    private var prevGainL = 1.0
    private var prevGainR = 1.0
    private var dither = 0x2545F491

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        rate = inputAudioFormat.sampleRate; channels = inputAudioFormat.channelCount
        built = null
        return inputAudioFormat
    }

    private fun rebuild(c: EqConfig) {
        val nyq = rate / 2.0 * 0.95
        val cs = if (c.freqsHz.size == c.gainsDb.size) c.freqsHz else LumaEq.centres(c.gainsDb.size)
        val list = ArrayList<DoubleArray>()
        // Every band is always in the chain (0 dB = no change), so moving a slider never restarts the filters:
        // restarting them is what caused clicks and a rougher sound while adjusting.
        cs.forEachIndexed { i, f ->
            // Width from the distance to the nearest neighbouring point (hand-placed points can be close or far apart)
            val left = if (i > 0) Math.log(f.toDouble() / cs[i - 1]) / Math.log(2.0) else Double.MAX_VALUE
            val right = if (i < cs.lastIndex) Math.log(cs[i + 1].toDouble() / f) / Math.log(2.0) else Double.MAX_VALUE
            val set = c.widthsOct.getOrNull(i) ?: 0f
            val oct = if (set > 0f) set.toDouble().coerceIn(0.1, 4.0) else minOf(left, right).let { if (it == Double.MAX_VALUE) 1.0 else it }.coerceIn(0.2, 3.0)
            val q = sqrt(2.0.pow(oct)) / (2.0.pow(oct) - 1.0)
            list += if (f < nyq) peaking(f.toDouble(), q, c.gainsDb[i].toDouble()) else doubleArrayOf(1.0, 0.0, 0.0, 0.0, 0.0)
        }
        list += lowShelf(100.0, c.bassDb.toDouble())
        val keepState = list.size == filters && state.size == list.size * channels * 4
        prevCoef = if (keepState && built != null && builtRate == rate) coef else null
        prevGainL = gainL; prevGainR = gainR
        filters = list.size
        coef = DoubleArray(filters * 5).also { a -> list.forEachIndexed { i, k -> k.copyInto(a, i * 5) } }
        if (!keepState) state = DoubleArray(filters * channels * 4)
        // Automatic headroom: turn the whole signal down by the biggest boost, so boosted bands don't push
        // the music past full scale and distort (the main cause of a harsh, crackly equaliser).
        val maxBoost = maxOf(0f, c.gainsDb.maxOrNull() ?: 0f, c.bassDb)
        val pre = 10.0.pow((c.preampDb - maxBoost) / 20.0)
        gainL = pre * (if (c.balance > 0) 1.0 - c.balance else 1.0)
        gainR = pre * (if (c.balance < 0) 1.0 + c.balance else 1.0)
        if (prevCoef == null) { prevGainL = gainL; prevGainR = gainR }
        built = c; builtRate = rate
    }

    private fun peaking(f: Double, q: Double, db: Double): DoubleArray {
        val a = 10.0.pow(db / 40); val w = 2 * PI * f / rate; val al = sin(w) / (2 * q)
        val a0 = 1 + al / a
        return doubleArrayOf((1 + al * a) / a0, (-2 * cos(w)) / a0, (1 - al * a) / a0, (-2 * cos(w)) / a0, (1 - al / a) / a0)
    }

    private fun lowShelf(f: Double, db: Double): DoubleArray {
        val a = 10.0.pow(db / 40); val w = 2 * PI * f / rate; val al = sin(w) / 2 * sqrt(2.0); val cw = cos(w); val sa = 2 * sqrt(a) * al
        val a0 = (a + 1) + (a - 1) * cw + sa
        return doubleArrayOf(
            a * ((a + 1) - (a - 1) * cw + sa) / a0, 2 * a * ((a - 1) - (a + 1) * cw) / a0, a * ((a + 1) - (a - 1) * cw - sa) / a0,
            -2 * ((a - 1) + (a + 1) * cw) / a0, ((a + 1) + (a - 1) * cw - sa) / a0,
        )
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val c = LumaEq.config
        val size = inputBuffer.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size)
        val passThrough = !c.enabled || (c.gainsDb.all { it == 0f } && c.bassDb == 0f && c.preampDb == 0f && c.balance == 0f)
        if (passThrough) { out.put(inputBuffer); out.flip(); if (LumaEq.meterOn) meter(out); return }
        if (built != c || builtRate != rate) rebuild(c)
        val inp = inputBuffer.order(ByteOrder.nativeOrder())
        out.order(ByteOrder.nativeOrder())
        // Just changed: glide from the old filters to the new ones across this buffer
        val from = prevCoef
        val totalFrames = (size / 2 / channels).coerceAtLeast(1)
        val cur = if (from != null) DoubleArray(coef.size) else coef
        var ch = 0
        var frame = 0
        while (inp.remaining() >= 2) {
            if (from != null && ch == 0) {
                val t = frame.toDouble() / totalFrames
                for (i in cur.indices) cur[i] = from[i] + (coef[i] - from[i]) * t
            }
            var x = inp.short.toDouble()
            for (f in 0 until filters) {
                val k = f * 5; val s = (f * channels + ch) * 4
                val y = cur[k] * x + cur[k + 1] * state[s] + cur[k + 2] * state[s + 1] - cur[k + 3] * state[s + 2] - cur[k + 4] * state[s + 3]
                state[s + 1] = state[s]; state[s] = x; state[s + 3] = state[s + 2]; state[s + 2] = y
                x = y
            }
            val t = if (from != null) frame.toDouble() / totalFrames else 1.0
            val gl = prevGainL + (gainL - prevGainL) * t; val gr = prevGainR + (gainR - prevGainR) * t
            x *= if (channels >= 2 && ch == 0) gl else if (channels >= 2 && ch == 1) gr else (gl + gr) / 2
            out.putShort(softClip(x + tpdf()))
            ch = (ch + 1) % channels
            if (ch == 0) frame++
        }
        prevCoef = null; prevGainL = gainL; prevGainR = gainR
        out.flip()
        if (LumaEq.meterOn) meter(out)
    }

    /**
     * Boosted bands can push the sound past the loudest a 16-bit sample can be. Cutting it off hard ("clipping")
     * is the crackly, harsh sound; this rounds the peaks off smoothly instead, and only near the top.
     */
    private fun softClip(x: Double): Short {
        // Only the very top is rounded off (before, anything above 82% of full scale was squeezed, which
        // coloured loud songs even with the equaliser flat-ish)
        val t = 31000.0; val max = 32767.0
        val a = kotlin.math.abs(x)
        val y = if (a <= t) a else t + (max - t) * kotlin.math.tanh((a - t) / (max - t))
        return Math.round(if (x < 0) -y else y).toInt().coerceIn(-32768, 32767).toShort()
    }

    /** A tiny random "dither" (under one step of 16-bit sound) that turns rounding grit in quiet parts into soft, even hiss nobody hears. */
    private fun tpdf(): Double {
        dither = dither xor (dither shl 13); dither = dither xor (dither ushr 17); dither = dither xor (dither shl 5)
        val a = (dither and 0xFFFF) / 65536.0
        dither = dither xor (dither shl 13); dither = dither xor (dither ushr 17); dither = dither xor (dither shl 5)
        val b = (dither and 0xFFFF) / 65536.0
        return a - b
    }

    // ---------- moving bars on the equaliser screen (only while it's open)
    private val mono = DoubleArray(METER_N)
    private val window = DoubleArray(METER_N) { i -> 0.5 - 0.5 * cos(2 * PI * i / (METER_N - 1)) }
    private var meterRate = 0
    private var goertzel = DoubleArray(0)

    private fun meter(buf: ByteBuffer) {
        val frames = buf.limit() / 2 / channels
        if (frames < 256) return
        val n = minOf(frames, METER_N)
        if (meterRate != rate) { meterRate = rate; goertzel = DoubleArray(LumaEq.METER_BARS) { b -> 2 * cos(2 * PI * LumaEq.meterFreqs[b] / rate) } }
        for (i in 0 until n) {
            var sum = 0.0
            for (c in 0 until channels) sum += buf.getShort((i * channels + c) * 2)
            mono[i] = sum / channels / 32768.0 * window[i]
        }
        val out = FloatArray(LumaEq.METER_BARS)
        for (b in 0 until LumaEq.METER_BARS) {
            val k = goertzel[b]; var s1 = 0.0; var s2 = 0.0
            for (i in 0 until n) { val s0 = mono[i] + k * s1 - s2; s2 = s1; s1 = s0 }
            val mag = sqrt((s1 * s1 + s2 * s2 - k * s1 * s2).coerceAtLeast(0.0)) / (n / 4.0)
            val db = 20 * kotlin.math.log10(mag + 1e-9)
            out[b] = ((db + 60) / 60).toFloat().coerceIn(0f, 1f)
        }
        LumaEq.levels = out; LumaEq.levelsAt = System.currentTimeMillis()
    }

    private companion object { const val METER_N = 1024 }

    override fun onReset() { built = null; prevCoef = null }
}
