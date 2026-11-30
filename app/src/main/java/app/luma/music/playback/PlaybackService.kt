package app.luma.music.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import app.luma.music.AppContainer
import app.luma.music.LumaApp
import app.luma.music.MainActivity
import app.luma.music.data.db.TrackEntity
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private const val CMD_FAV = "shir.FAVOURITE"
private const val CMD_RW = "shir.REWIND"
private const val CMD_FF = "shir.FORWARD"

/**
 * Foreground media service: notification (with favourite / rewind / forward buttons), lock screen,
 * Bluetooth and car controls, Android Auto browsing, and playback resumption from a cold start.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {
    private var session: MediaLibrarySession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val c: AppContainer get() = (application as LumaApp).container

    override fun onCreate() {
        super.onCreate()
        val engine = c.engine
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaLibrarySession.Builder(this, engine.player, LibraryCallback(engine)).setSessionActivity(open).build()
        // Keep the notification buttons in step with favourite state and settings
        scope.launch {
            val favKey = engine.state.map { it.track?.key }.distinctUntilChanged()
            combine(favKey, c.db.stats().observeFavourites(), c.settings.flow) { key, favs, s ->
                Triple(key != null && favs.any { it.key == key }, s.notifFavouriteButton, s.notifSeekButtons)
            }.distinctUntilChanged().collect { (isFav, showFav, showSeek) -> updateButtons(isFav, showFav, showSeek) }
        }
    }

    private fun updateButtons(isFav: Boolean, showFav: Boolean, showSeek: Boolean) {
        val list = buildList {
            if (showSeek) add(CommandButton.Builder(CommandButton.ICON_REWIND).setDisplayName("Rewind")
                .setSessionCommand(SessionCommand(CMD_RW, Bundle.EMPTY)).build())
            if (showSeek) add(CommandButton.Builder(CommandButton.ICON_FAST_FORWARD).setDisplayName("Fast-forward")
                .setSessionCommand(SessionCommand(CMD_FF, Bundle.EMPTY)).build())
            if (showFav) add(CommandButton.Builder(if (isFav) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED)
                .setDisplayName(if (isFav) "Remove from favourites" else "Add to favourites")
                .setSessionCommand(SessionCommand(CMD_FAV, Bundle.EMPTY)).build())
        }
        session?.setMediaButtonPreferences(list)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val engine = c.engine
        engine.saveProgressNow()
        if (engine.currentSettings().stopOnTaskRemoved) { engine.pause(); stopSelf(); return }
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        c.engine.saveProgressNow()
        scope.cancel()
        session?.release() // the engine owns and keeps the player
        session = null
        super.onDestroy()
    }

    // ------------------------------------------------------------------ callback

    private inner class LibraryCallback(private val engine: PlaybackEngine) : MediaLibrarySession.Callback {
        private val buttons = MediaButtons(engine)

        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val r = super.onConnect(session, controller)
            val cmds = r.availableSessionCommands.buildUpon()
                .add(SessionCommand(CMD_FAV, Bundle.EMPTY)).add(SessionCommand(CMD_RW, Bundle.EMPTY)).add(SessionCommand(CMD_FF, Bundle.EMPTY)).build()
            return MediaSession.ConnectionResult.accept(cmds, r.availablePlayerCommands)
        }

        override fun onCustomCommand(session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                CMD_RW -> engine.rewind()
                CMD_FF -> engine.forward()
                CMD_FAV -> engine.state.value.track?.key?.let { key ->
                    scope.launch {
                        val fav = c.db.stats().get(key)?.favourite == true
                        c.repo.setFavourite(listOf(key), !fav)
                    }
                }
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onMediaButtonEvent(session: MediaSession, controllerInfo: MediaSession.ControllerInfo, intent: Intent): Boolean =
            buttons.handle(intent)

        // ---- Android Auto browse tree
        override fun onGetLibraryRoot(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(folder(ROOT, "Shir Player"), params))

        override fun onGetItem(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String): ListenableFuture<LibraryResult<MediaItem>> =
            future { LibraryResult.ofItem(resolve(listOf(mediaId)).firstOrNull() ?: folder(mediaId, mediaId), null) }

        override fun onGetChildren(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String, page: Int, pageSize: Int,
                                   params: LibraryParams?): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
            future { LibraryResult.ofItemList(ImmutableList.copyOf(children(parentId).drop(page * pageSize).take(pageSize)), params) }

        /** Auto picked a song: play its whole list from that song (same rule as tapping in the app). */
        override fun onSetMediaItems(mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>,
                                     startIndex: Int, startPositionMs: Long): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = future {
            val id = mediaItems.getOrNull(startIndex)?.mediaId ?: mediaItems.firstOrNull()?.mediaId.orEmpty()
            val parent = id.substringAfter('|', "")
            val list = if (parent.isNotEmpty()) childTracks(parent) else resolveTracks(mediaItems.map { it.mediaId })
            val key = id.substringBefore('|').removePrefix(SONG)
            val start = list.indexOfFirst { it.key == key }.coerceAtLeast(0)
            engine.rememberTracks(list)
            MediaSession.MediaItemsWithStartPosition(list.map { it.toMediaItem() }, start, androidx.media3.common.C.TIME_UNSET)
        }

        override fun onAddMediaItems(mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>): ListenableFuture<MutableList<MediaItem>> =
            future { resolveTracks(mediaItems.map { it.mediaId }).also { engine.rememberTracks(it) }.map { it.toMediaItem() }.toMutableList() }

        /** Bluetooth "play" with the app closed: continue the active queue where it stopped. */
        @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
        override fun onPlaybackResumption(mediaSession: MediaSession, controller: MediaSession.ControllerInfo): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = future {
            val qid = c.settings.flowFirst().activeQueueId
            val q = c.db.queues().queue(qid) ?: c.repo.ensureDefaultQueue()
            val keys = c.repo.queueKeys(q.id)
            val found = keys.chunked(500).flatMap { c.db.tracks().byKeys(it) }.filter { it.present }.associateBy { it.key }
            val list = keys.mapNotNull { found[it] }
            engine.rememberTracks(list)
            val start = list.indexOfFirst { it.key == keys.getOrNull(q.currentIndex) }.coerceAtLeast(0)
            MediaSession.MediaItemsWithStartPosition(list.map { it.toMediaItem() }, start, q.currentPositionMs)
        }
    }

    private fun <T> future(block: suspend () -> T): ListenableFuture<T> {
        val f = SettableFuture.create<T>()
        scope.launch { runCatching { block() }.onSuccess { f.set(it) }.onFailure { f.setException(it) } }
        return f
    }

    private fun folder(id: String, title: String) = MediaItem.Builder().setMediaId(id).setMediaMetadata(
        MediaMetadata.Builder().setTitle(title).setIsBrowsable(true).setIsPlayable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED).build()).build()

    private fun song(t: TrackEntity, parent: String) = t.toMediaItem().buildUpon().setMediaId("$SONG${t.key}|$parent").setMediaMetadata(
        t.toMediaItem().mediaMetadata.buildUpon().setIsBrowsable(false).setIsPlayable(true).setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC).build()).build()

    private suspend fun children(parent: String): List<MediaItem> = when (parent) {
        ROOT -> listOf(folder(QUEUES, "Queues"), folder(FAVS, "Favourites"), folder(RECENT, "Recently played"),
            folder(PLAYLISTS, "Playlists"), folder(ALBUMS, "Albums"), folder(ARTISTS, "Artists"))
        QUEUES -> c.db.queues().queues().map { folder("q:${it.id}", it.name) }
        PLAYLISTS -> c.db.playlists().all().map { folder("p:${it.id}", it.name) }
        ALBUMS -> allTracks().groupBy { it.album }.keys.sortedBy { it.lowercase() }.map { folder("al:$it", it.ifEmpty { "Unknown album" }) }
        ARTISTS -> allTracks().groupBy { it.artist }.keys.sortedBy { it.lowercase() }.map { folder("ar:$it", it.ifEmpty { "Unknown artist" }) }
        else -> childTracks(parent).map { song(it, parent) }
    }

    private suspend fun allTracks(): List<TrackEntity> = c.db.tracks().allPresent().filter { !it.hidden }

    private suspend fun childTracks(parent: String): List<TrackEntity> = when {
        parent == FAVS -> { val favs = c.db.stats().all().filter { it.favourite }.map { it.key }.toSet(); allTracks().filter { it.key in favs } }
        parent == RECENT -> { val st = c.db.stats().all().filter { it.lastPlayedAt > 0 }.sortedByDescending { it.lastPlayedAt }.take(100)
            resolveTracks(st.map { SONG + it.key }) }
        parent.startsWith("q:") -> resolveTracks(c.repo.queueKeys(parent.removePrefix("q:").toLong()).map { SONG + it })
        parent.startsWith("p:") -> resolveTracks(c.db.playlists().items(parent.removePrefix("p:").toLong()).map { SONG + it.trackKey })
        parent.startsWith("al:") -> allTracks().filter { it.album == parent.removePrefix("al:") }.sortedWith(compareBy({ it.discNo }, { it.trackNo }))
        parent.startsWith("ar:") -> allTracks().filter { it.artist == parent.removePrefix("ar:") }.sortedBy { it.title.lowercase() }
        else -> emptyList()
    }

    private suspend fun resolveTracks(ids: List<String>): List<TrackEntity> {
        val keys = ids.map { it.substringBefore('|').removePrefix(SONG) }
        val found = keys.distinct().chunked(500).flatMap { c.db.tracks().byKeys(it) }.filter { it.present }.associateBy { it.key }
        return keys.mapNotNull { found[it] }
    }

    private suspend fun resolve(ids: List<String>): List<MediaItem> = resolveTracks(ids).map { song(it, "") }

    private companion object {
        const val ROOT = "root"; const val QUEUES = "queues"; const val FAVS = "favs"; const val RECENT = "recent"
        const val PLAYLISTS = "playlists"; const val ALBUMS = "albums"; const val ARTISTS = "artists"; const val SONG = "s:"
    }
}

private suspend fun app.luma.music.data.SettingsRepository.flowFirst() = flow.first()

/**
 * Headset / Bluetooth / car buttons: counts clicks of the play/pause (hook) button within a short
 * window — 1 = play/pause, 2 and 3 = the user's chosen actions — and optionally turns Next/Previous
 * into fast-forward/rewind (Musicolet 6.14).
 */
@OptIn(UnstableApi::class)
private class MediaButtons(private val engine: PlaybackEngine) {
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var clicks = 0
    private val fire = Runnable {
        val n = clicks; clicks = 0
        val s = engine.currentSettings()
        when (n) { 1 -> engine.togglePlay(); 2 -> run(s.headsetDoubleClick); else -> run(s.headsetTripleClick) }
    }

    private fun run(a: app.luma.music.data.HeadsetAction) = when (a) {
        app.luma.music.data.HeadsetAction.NONE -> Unit
        app.luma.music.data.HeadsetAction.PLAY_PAUSE -> engine.togglePlay()
        app.luma.music.data.HeadsetAction.NEXT -> engine.skipNext()
        app.luma.music.data.HeadsetAction.PREVIOUS -> engine.skipPrevious()
        app.luma.music.data.HeadsetAction.FORWARD -> engine.forward()
        app.luma.music.data.HeadsetAction.REWIND -> engine.rewind()
    }

    fun handle(intent: Intent): Boolean {
        @Suppress("DEPRECATION")
        val ev = intent.getParcelableExtra<android.view.KeyEvent>(Intent.EXTRA_KEY_EVENT) ?: return false
        if (ev.action != android.view.KeyEvent.ACTION_DOWN || ev.repeatCount > 0) return ev.keyCode in HANDLED
        val s = engine.currentSettings()
        val seekMode = s.nextPrevMode != app.luma.music.data.NextPrevMode.SKIP &&
            !intent.getBooleanExtra(app.luma.music.widget.ShirWidgets.EXTRA_FROM_WIDGET, false)
        return when (ev.keyCode) {
            android.view.KeyEvent.KEYCODE_HEADSETHOOK, android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                clicks++; handler.removeCallbacks(fire)
                if (clicks >= 3) fire.run() else handler.postDelayed(fire, s.headsetClickWindowMs); true
            }
            android.view.KeyEvent.KEYCODE_MEDIA_NEXT -> { if (seekMode) engine.forward() else engine.skipNext(); true }
            android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { if (seekMode) engine.rewind() else engine.skipPrevious(); true }
            else -> false
        }
    }

    companion object {
        val HANDLED = setOf(android.view.KeyEvent.KEYCODE_HEADSETHOOK, android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            android.view.KeyEvent.KEYCODE_MEDIA_NEXT, android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    }
}
