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
)

object LumaEq {
    @Volatile var config = EqConfig()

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

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        rate = inputAudioFormat.sampleRate; channels = inputAudioFormat.channelCount
        built = null
        return inputAudioFormat
    }

    private fun rebuild(c: EqConfig) {
        val nyq = rate / 2.0 * 0.95
        val cs = LumaEq.centres(c.gainsDb.size)
        val list = ArrayList<DoubleArray>()
        val oct = if (cs.size > 1) Math.log(cs[1].toDouble() / cs[0]) / Math.log(2.0) else 2.0
        val q = sqrt(2.0.pow(oct)) / (2.0.pow(oct) - 1.0)
        cs.forEachIndexed { i, f -> if (f < nyq && c.gainsDb[i] != 0f) list += peaking(f.toDouble(), q, c.gainsDb[i].toDouble()) }
        if (c.bassDb != 0f) list += lowShelf(100.0, c.bassDb.toDouble())
        filters = list.size
        coef = DoubleArray(filters * 5).also { a -> list.forEachIndexed { i, k -> k.copyInto(a, i * 5) } }
        state = DoubleArray(filters * channels * 4)
        val pre = 10.0.pow(c.preampDb / 20.0)
        gainL = pre * (if (c.balance > 0) 1.0 - c.balance else 1.0)
        gainR = pre * (if (c.balance < 0) 1.0 + c.balance else 1.0)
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
        if (passThrough) { out.put(inputBuffer); out.flip(); return }
        if (built != c || builtRate != rate) rebuild(c)
        val inp = inputBuffer.order(ByteOrder.nativeOrder())
        out.order(ByteOrder.nativeOrder())
        var ch = 0
        while (inp.remaining() >= 2) {
            var x = inp.short.toDouble()
            for (f in 0 until filters) {
                val k = f * 5; val s = (f * channels + ch) * 4
                val y = coef[k] * x + coef[k + 1] * state[s] + coef[k + 2] * state[s + 1] - coef[k + 3] * state[s + 2] - coef[k + 4] * state[s + 3]
                state[s + 1] = state[s]; state[s] = x; state[s + 3] = state[s + 2]; state[s + 2] = y
                x = y
            }
            x *= if (channels >= 2 && ch == 0) gainL else if (channels >= 2 && ch == 1) gainR else (gainL + gainR) / 2
            out.putShort(x.coerceIn(-32768.0, 32767.0).toInt().toShort())
            ch = (ch + 1) % channels
        }
        out.flip()
    }

    override fun onReset() { built = null }
}
