package app.luma.music.playback

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.Equalizer
import android.os.Handler
import android.os.Looper
import app.luma.music.data.EqEngine
import app.luma.music.data.db.AudioDeviceEntity
import app.luma.music.data.db.LumaDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** [widthOct]: how wide the bump or dip is, in octaves (0 = automatic, from the distance to the neighbouring points). */
data class EqBand(val centerHz: Int, val levelMb: Int, val widthOct: Float = 0f)

data class EqState(
    val engine: EqEngine = EqEngine.LUMA,
    val available: Boolean = true,
    val enabled: Boolean = false,
    val bands: List<EqBand> = emptyList(),
    val minMb: Int = -1200,
    val maxMb: Int = 1200,
    val presets: List<String> = emptyList(),
    val preset: Int = -1,
    val preampDb: Float = 0f,
    val bassDb: Float = 0f,
    val deviceName: String = "Phone speaker",
    /** The points were placed by hand on the curve (Shir engine), instead of a fixed number of bands. */
    val custom: Boolean = false,
)

/** Presets for Luma's equaliser, defined on 10 bands and resampled to the chosen band count. */
private val LUMA_PRESETS = linkedMapOf(
    "Flat" to listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    "Bass boost" to listOf(6, 5, 4, 2, 0, 0, 0, 0, 0, 0),
    "Treble boost" to listOf(0, 0, 0, 0, 0, 1, 2, 4, 5, 6),
    "Vocal" to listOf(-2, -2, -1, 1, 3, 4, 3, 1, 0, -1),
    "Rock" to listOf(5, 4, 2, -1, -2, -1, 2, 3, 4, 5),
    "Pop" to listOf(-1, 1, 3, 4, 3, 0, -1, -1, 1, 2),
    "Classical" to listOf(4, 3, 2, 1, 0, 0, -1, 1, 2, 3),
    "Spoken word" to listOf(-4, -3, -1, 2, 4, 4, 3, 1, -1, -3),
)

/**
 * Equaliser with one saved profile per output device (Musicolet 4.1 / 6.2).
 * Two engines: Luma's own (3/5/10/15/31 bands, pre-amp, bass, balance — same on every phone)
 * or the phone's system equaliser (whatever bands the device offers).
 */
class EqualizerController(private val context: Context, private val db: LumaDatabase, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(EqState())
    val state: StateFlow<EqState> = _state.asStateFlow()

    private var sys: Equalizer? = null
    private var perDevice: () -> Boolean = { true }
    private var engine = EqEngine.LUMA
    private var lumaBands = 10
    private var balance = 0f
    private var dropPointsOnce = false
    /** Called when an output device connects: (isBluetooth, isWiredOrAux). Not called for devices already present at start-up. */
    var onHeadsetConnected: ((Boolean, Boolean) -> Unit)? = null
    private var firstDeviceCallbackDone = false
    private val audio = context.getSystemService(AudioManager::class.java)

    fun attach(sessionId: Int, perDeviceEnabled: () -> Boolean) {
        perDevice = perDeviceEnabled
        sys = try { Equalizer(0, sessionId) } catch (_: Throwable) { null }
        audio.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
        onOutputChanged()
    }

    /** Called when the engine, band count or balance setting changes. */
    fun configure(e: EqEngine, bands: Int, bal: Float) {
        val changed = e != engine || bands != lumaBands
        // Picking a number of bands replaces hand-placed points
        if (e == engine && bands != lumaBands && _state.value.custom) dropPointsOnce = true
        engine = e; lumaBands = bands; balance = bal
        if (changed) onOutputChanged() else pushLuma(_state.value)
    }

    fun reload() = onOutputChanged()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) {
            onOutputChanged()
            // The first callback lists devices that were already connected; only later ones are real connections.
            if (!firstDeviceCallbackDone) { firstDeviceCallbackDone = true; return }
            val sinks = added.filter { it.isSink }
            val bt = sinks.any { it.type in BLUETOOTH_TYPES }
            val wired = sinks.any { it.type in WIRED_TYPES }
            if (bt || wired) onHeadsetConnected?.invoke(bt, wired)
        }
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = onOutputChanged()
    }

    /** Name of the headphones/speaker in use, as shown under Remembered devices. */
    fun currentOutputName(): String = currentOutput().first

    private fun currentOutput(): Pair<String, Int> {
        val outs = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val pick = outs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP } ?: outs.firstOrNull { it.type in HEADSET_TYPES }
        return if (pick == null) "Phone speaker" to AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        else (pick.productName?.toString()?.takeIf { it.isNotBlank() } ?: typeName(pick.type)) to pick.type
    }

    private fun typeName(t: Int) = when (t) {
        AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired headphones"
        AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> "USB audio"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth"
        else -> "Output $t"
    }

    private fun profileName(): String = if (perDevice()) _state.value.deviceName else GLOBAL

    private fun blank(name: String): EqState = if (engine == EqEngine.LUMA) {
        EqState(EqEngine.LUMA, true, false, LumaEq.centres(lumaBands).map { EqBand(it.toInt(), 0) }, -1200, 1200, LUMA_PRESETS.keys.toList(), -1, 0f, 0f, name)
    } else {
        val e = sys
        if (e == null) EqState(EqEngine.SYSTEM, available = false, deviceName = name)
        else {
            val r = e.bandLevelRange
            EqState(EqEngine.SYSTEM, true, false, (0 until e.numberOfBands).map { EqBand(e.getCenterFreq(it.toShort()) / 1000, 0) },
                r[0].toInt(), r[1].toInt(), (0 until e.numberOfPresets).map { e.getPresetName(it.toShort()) }, -1, 0f, 0f, name)
        }
    }

    private fun onOutputChanged() {
        val (name, type) = currentOutput()
        _state.value = blank(name)
        scope.launch {
            val existing = db.misc().deviceByName(name)
            db.misc().upsertDevice((existing ?: AudioDeviceEntity(name = name, type = type)).copy(lastSeenAt = System.currentTimeMillis()))
            loadProfile()
        }
    }

    private suspend fun loadProfile() {
        val dropPoints = dropPointsOnce
        dropPointsOnce = false
        val base = _state.value
        val json = db.misc().deviceByName(profileName())?.eqJson.orEmpty()
        if (json.isBlank()) { apply(base); return }
        val o = JSONObject(json)
        val key = if (engine == EqEngine.LUMA) "luma$lumaBands" else "bands"
        val levels = o.optJSONArray(key)
        // Hand-placed curve points (Shir engine): [[Hz, level], …]
        val pts = if (engine == EqEngine.LUMA) o.optJSONArray("pts") else null
        if (pts != null && dropPoints) {
            // A number of bands was picked: back to evenly spaced bands (with their own saved levels, if any)
            apply(base.copy(enabled = o.optBoolean("lumaOn"), preampDb = o.optDouble("pre", 0.0).toFloat(), bassDb = o.optDouble("bass", 0.0).toFloat(),
                bands = base.bands.mapIndexed { i, b -> b.copy(levelMb = levels?.optInt(i, 0) ?: 0) }))
            save(); return
        }
        if (pts != null && pts.length() >= 2) {
            apply(base.copy(
                enabled = o.optBoolean("lumaOn"), preset = o.optInt("lumaPreset", -1),
                preampDb = o.optDouble("pre", 0.0).toFloat(), bassDb = o.optDouble("bass", 0.0).toFloat(), custom = true,
                bands = (0 until pts.length()).mapNotNull { i -> pts.optJSONArray(i)?.let { p -> EqBand(p.optInt(0), p.optInt(1), p.optInt(2, 0) / 100f) } }.sortedBy { it.centerHz },
            ))
            return
        }
        apply(base.copy(
            enabled = o.optBoolean(if (engine == EqEngine.LUMA) "lumaOn" else "enabled"),
            preset = if (engine == EqEngine.LUMA) o.optInt("lumaPreset", -1) else o.optInt("preset", -1),
            preampDb = o.optDouble("pre", 0.0).toFloat(), bassDb = o.optDouble("bass", 0.0).toFloat(),
            bands = base.bands.mapIndexed { i, b -> b.copy(levelMb = levels?.optInt(i, 0) ?: 0,
                widthOct = (if (engine == EqEngine.LUMA) o.optJSONArray("w$lumaBands")?.optInt(i, 0) ?: 0 else 0) / 100f) },
        ))
    }

    private fun pushLuma(s: EqState) {
        LumaEq.config = if (engine == EqEngine.LUMA)
            EqConfig(s.enabled, s.bands.map { it.levelMb / 100f }, s.preampDb, s.bassDb, balance, s.bands.map { it.centerHz.toFloat() }, s.bands.map { it.widthOct })
        else EqConfig(balance != 0f, List(1) { 0f }, 0f, 0f, balance) // balance works with either engine
    }

    private fun apply(s: EqState) {
        if (engine == EqEngine.LUMA) {
            runCatching { sys?.setEnabled(false) }
            _state.value = s; pushLuma(s); return
        }
        pushLuma(s)
        val e = sys ?: run { _state.value = s; return }
        try {
            e.setEnabled(s.enabled)
            if (s.preset >= 0 && s.preset < s.presets.size) e.usePreset(s.preset.toShort())
            else s.bands.forEachIndexed { i, b -> e.setBandLevel(i.toShort(), b.levelMb.coerceIn(s.minMb, s.maxMb).toShort()) }
            _state.value = if (s.preset >= 0) s.copy(bands = s.bands.mapIndexed { i, b -> b.copy(levelMb = e.getBandLevel(i.toShort()).toInt()) }) else s
        } catch (_: Throwable) { _state.value = s }
    }

    private fun save() {
        val s = _state.value
        val name = profileName()
        scope.launch {
            val d = db.misc().deviceByName(name) ?: AudioDeviceEntity(name = name, type = -1)
            val o = runCatching { JSONObject(d.eqJson) }.getOrElse { JSONObject() }
            if (engine == EqEngine.LUMA) {
                o.put("lumaOn", s.enabled).put("lumaPreset", s.preset)
                    .put("pre", s.preampDb.toDouble()).put("bass", s.bassDb.toDouble())
                if (s.custom) o.put("pts", JSONArray(s.bands.map { JSONArray(listOf(it.centerHz, it.levelMb, (it.widthOct * 100).toInt())) }))
                else { o.remove("pts"); o.put("luma$lumaBands", JSONArray(s.bands.map { it.levelMb })); o.put("w$lumaBands", JSONArray(s.bands.map { (it.widthOct * 100).toInt() })) }
            } else o.put("enabled", s.enabled).put("preset", s.preset).put("bands", JSONArray(s.bands.map { it.levelMb }))
            db.misc().upsertDevice(d.copy(eqJson = o.toString()))
        }
    }

    fun setEnabled(on: Boolean) { apply(_state.value.copy(enabled = on)); save() }
    fun setBand(i: Int, mb: Int) {
        val s = _state.value
        apply(s.copy(preset = -1, bands = s.bands.mapIndexed { j, b -> if (j == i) b.copy(levelMb = mb) else b })); save()
    }
    fun setPreamp(db: Float) { apply(_state.value.copy(preampDb = db)); save() }
    fun setBass(db: Float) { apply(_state.value.copy(bassDb = db)); save() }

    // ---------- curve points (Shir engine) ----------

    /** Level of the curve at [hz] between the points around it (for a new point, so the sound doesn't jump). */
    private fun levelAt(bands: List<EqBand>, hz: Int): Int {
        if (bands.isEmpty()) return 0
        val lx = Math.log(hz.toDouble())
        val after = bands.indexOfFirst { it.centerHz >= hz }
        if (after <= 0) return if (after == 0) bands.first().levelMb else bands.last().levelMb
        val a = bands[after - 1]; val b = bands[after]
        val t = (lx - Math.log(a.centerHz.toDouble())) / (Math.log(b.centerHz.toDouble()) - Math.log(a.centerHz.toDouble()))
        return (a.levelMb + (b.levelMb - a.levelMb) * t).toInt()
    }

    /** Adds a point to the curve (up to 31). Turns the bands into hand-placed points. */
    fun addPoint(hz: Int, mb: Int? = null) {
        val s = _state.value
        if (engine != EqEngine.LUMA || s.bands.size >= 31) return
        val f = hz.coerceIn(20, 20000)
        if (s.bands.any { kotlin.math.abs(Math.log(it.centerHz.toDouble() / f)) < 0.08 }) return   // too close to another point
        val nb = (s.bands + EqBand(f, (mb ?: levelAt(s.bands, f)).coerceIn(s.minMb, s.maxMb))).sortedBy { it.centerHz }
        apply(s.copy(bands = nb, preset = -1, custom = true, enabled = true)); save()
    }

    /** Removes a point (at least 2 stay). */
    fun removePoint(i: Int) {
        val s = _state.value
        if (engine != EqEngine.LUMA || s.bands.size <= 2 || i !in s.bands.indices) return
        apply(s.copy(bands = s.bands.filterIndexed { j, _ -> j != i }, preset = -1, custom = true)); save()
    }

    /** Moves a point: up/down changes its level, and (hand-placed points) left/right its frequency, staying between its neighbours. */
    fun movePoint(i: Int, hz: Int, mb: Int, persist: Boolean) {
        val s = _state.value
        if (i !in s.bands.indices) return
        val lo = if (i > 0) (s.bands[i - 1].centerHz * 1.09).toInt() else 20
        val hi = if (i < s.bands.lastIndex) (s.bands[i + 1].centerHz / 1.09).toInt() else 20000
        val canSlide = engine == EqEngine.LUMA
        val f = if (canSlide && lo < hi) hz.coerceIn(lo, hi) else s.bands[i].centerHz
        val nb = s.bands.mapIndexed { j, b -> if (j == i) b.copy(centerHz = f, levelMb = mb.coerceIn(s.minMb, s.maxMb)) else b }
        apply(s.copy(bands = nb, preset = -1, custom = s.custom || (canSlide && f != s.bands[i].centerHz)))
        if (persist) save()
    }

    /** How wide point [i]'s bump or dip is, in octaves (0 = automatic). Shir engine only. */
    fun setWidth(i: Int, oct: Float, persist: Boolean = true) {
        val s = _state.value
        if (engine != EqEngine.LUMA || i !in s.bands.indices) return
        apply(s.copy(preset = -1, bands = s.bands.mapIndexed { j, b -> if (j == i) b.copy(widthOct = if (oct <= 0f) 0f else oct.coerceIn(0.1f, 4f)) else b }))
        if (persist) save()
    }

    /** Curve width for every point at once, in octaves (0 = automatic). Shir engine only. */
    fun setWidthAll(oct: Float, persist: Boolean = true) {
        val s = _state.value
        if (engine != EqEngine.LUMA) return
        val w = if (oct <= 0f) 0f else oct.coerceIn(0.1f, 4f)
        apply(s.copy(preset = -1, bands = s.bands.map { it.copy(widthOct = w) }))
        if (persist) save()
    }

    /** Saves after a drag (moving a point only saves when you let go). */
    fun commit() = save()

    /** Back to evenly spaced bands (the chosen number of bands), flat. */
    fun resetPoints() {
        val s = _state.value
        apply(s.copy(custom = false, preset = -1, bands = LumaEq.centres(lumaBands).map { EqBand(it.toInt(), 0) })); save()
    }

    fun usePreset(p: Int) {
        val s = _state.value
        if (engine == EqEngine.LUMA && s.custom) {
            // Hand-placed points: read the preset's curve at each point's frequency
            val src = LUMA_PRESETS.values.toList().getOrNull(p) ?: return
            val ten = LumaEq.centres(10).mapIndexed { i, f -> EqBand(f.toInt(), src[i] * 100) }
            apply(s.copy(preset = p, enabled = true, bands = s.bands.map { b -> b.copy(levelMb = levelAt(ten, b.centerHz)) })); save(); return
        }
        if (engine == EqEngine.LUMA) {
            val src = LUMA_PRESETS.values.toList().getOrNull(p) ?: return
            // resample the 10-band preset onto the chosen band count
            val lv = s.bands.indices.map { i -> val x = if (s.bands.size == 1) 0f else i * 9f / (s.bands.size - 1); val a = x.toInt(); val f = x - a
                ((src[a] * (1 - f) + src[(a + 1).coerceAtMost(9)] * f) * 100).toInt() }
            apply(s.copy(preset = p, enabled = true, bands = s.bands.mapIndexed { i, b -> b.copy(levelMb = lv[i]) }))
        } else apply(s.copy(preset = p))
        save()
    }

    fun reset() { val s = _state.value; apply(s.copy(preset = -1, preampDb = 0f, bassDb = 0f, bands = s.bands.map { it.copy(levelMb = 0, widthOct = 0f) })); save() }

    companion object {
        const val GLOBAL = "__global__"
        val BLUETOOTH_TYPES = setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, 26 /* TYPE_BLE_HEADSET, API 31 */)
        val WIRED_TYPES = setOf(AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_AUX_LINE,
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE)
        val HEADSET_TYPES = setOf(AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
    }
}
