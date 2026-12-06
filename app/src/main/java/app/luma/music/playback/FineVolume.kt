package app.luma.music.playback

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.DeviceInfo
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.ceil
import kotlin.math.pow

/**
 * More volume steps than the phone's own 15 (Settings → Volume steps: 30, 45 or 60).
 * The phone's media volume moves to the step just above, and Shir Player turns its own volume down by the
 * right amount in between, so each press of the volume button is a smaller change.
 */
class FineVolume(context: Context, private val onGain: (Float) -> Unit) {
    private val audio = context.getSystemService(AudioManager::class.java)
    /** Number of steps (15 = off: the phone's own volume as normal). */
    var steps = 15
        private set
    /** Current step, 0..steps. */
    var level = 0
        private set
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    /** The phone volume step we last set (-1 = none yet). */
    private var lastIdx = -1

    val on get() = steps > 15

    fun addListener(l: () -> Unit) { listeners += l }

    fun setSteps(n: Int) {
        if (n == steps) return
        steps = n.coerceIn(15, 100)
        lastIdx = -1
        if (!on) { onGain(1f) } else syncFromPhone()
        listeners.forEach { it() }
    }

    /** Picks up the phone's volume (e.g. it was changed while paused) without changing the sound. */
    fun syncFromPhone() {
        if (!on) return
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (cur == lastIdx) return   // still where we left it: keep the fine step
        lastIdx = cur
        level = Math.round(cur.toFloat() / max * steps)
        onGain(1f)
        listeners.forEach { it() }
    }

    fun set(newLevel: Int) {
        if (!on) return
        val lv = newLevel.coerceIn(0, steps)
        level = lv
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        if (lv == 0) {
            runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0) }
            lastIdx = 0
            onGain(1f); listeners.forEach { it() }; return
        }
        val exact = lv.toDouble() / steps * max
        val idx = ceil(exact - 1e-6).toInt().coerceIn(1, max)
        runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, idx, 0) }
        lastIdx = idx
        // How far between the phone's step below and this one, in dB
        val frac = (exact - (idx - 1)).coerceIn(0.0, 1.0)
        val hi = dbAt(idx, max); val lo = if (idx > 1) dbAt(idx - 1, max) else hi - 8f
        val target = lo + (hi - lo) * frac
        onGain(10.0.pow((target - hi) / 20.0).toFloat().coerceIn(0f, 1f))
        listeners.forEach { it() }
    }

    private fun dbAt(i: Int, max: Int): Float =
        if (Build.VERSION.SDK_INT >= 28) runCatching { audio.getStreamVolumeDb(AudioManager.STREAM_MUSIC, i, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) }
            .getOrNull()?.takeIf { !it.isNaN() && !it.isInfinite() } ?: (-(max - i) * 3f)
        else -(max - i) * 3f
}

/**
 * The player as the media session sees it. With extra volume steps on, the phone's volume buttons and
 * volume panel talk to Shir Player's own volume (with that many steps) instead of the phone's 15.
 */
@OptIn(UnstableApi::class)
class FineVolumePlayer(player: Player, private val fine: FineVolume) : ForwardingPlayer(player) {
    private val mine = CopyOnWriteArrayList<Player.Listener>()

    init {
        fine.addListener {
            val info = deviceInfo; val v = deviceVolume
            mine.forEach { l -> l.onDeviceInfoChanged(info); l.onDeviceVolumeChanged(v, false) }
        }
    }

    override fun addListener(listener: Player.Listener) { super.addListener(listener); mine += listener }
    override fun removeListener(listener: Player.Listener) { super.removeListener(listener); mine -= listener }

    override fun getDeviceInfo(): DeviceInfo =
        if (fine.on) DeviceInfo.Builder(DeviceInfo.PLAYBACK_TYPE_REMOTE).setMinVolume(0).setMaxVolume(fine.steps).build()
        else super.getDeviceInfo()

    override fun getDeviceVolume(): Int = if (fine.on) fine.level else super.getDeviceVolume()
    override fun isDeviceMuted(): Boolean = if (fine.on) fine.level == 0 else super.isDeviceMuted()

    override fun setDeviceVolume(volume: Int, flags: Int) { if (fine.on) fine.set(volume) else super.setDeviceVolume(volume, flags) }
    override fun increaseDeviceVolume(flags: Int) { if (fine.on) fine.set(fine.level + 1) else super.increaseDeviceVolume(flags) }
    override fun decreaseDeviceVolume(flags: Int) { if (fine.on) fine.set(fine.level - 1) else super.decreaseDeviceVolume(flags) }

    override fun getAvailableCommands(): Player.Commands =
        if (!fine.on) super.getAvailableCommands()
        else super.getAvailableCommands().buildUpon()
            .addAll(Player.COMMAND_GET_DEVICE_VOLUME, Player.COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS, Player.COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS).build()

    override fun isCommandAvailable(command: Int): Boolean =
        if (fine.on && command in setOf(Player.COMMAND_GET_DEVICE_VOLUME, Player.COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS, Player.COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS)) true
        else super.isCommandAvailable(command)
}
