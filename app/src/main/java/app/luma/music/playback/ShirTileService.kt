package app.luma.music.playback

import android.content.ComponentName
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.luma.music.LumaApp

/**
 * Quick Settings tile (pull down the notification shade, edit, drag "Shir Player" in).
 * Tap: play / pause. It shows the song that's playing.
 */
class ShirTileService : TileService() {

    override fun onStartListening() { refresh() }

    override fun onClick() {
        // Go through the playback service like the notification does, so playback keeps running in the background
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        future.addListener({
            runCatching {
                val c = future.get()
                if (c.isPlaying) c.pause() else { c.prepare(); c.play() }
            }
            Handler(Looper.getMainLooper()).postDelayed({ MediaController.releaseFuture(future); refresh() }, 600)
        }, ContextCompat.getMainExecutor(this))
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val s = runCatching { (application as LumaApp).container.engine.state.value }.getOrNull()
        tile.state = if (s?.isPlaying == true) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Shir Player"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = s?.track?.title ?: "Play"
        tile.updateTile()
    }
}
