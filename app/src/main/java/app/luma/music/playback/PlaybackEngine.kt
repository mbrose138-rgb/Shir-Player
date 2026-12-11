package app.luma.music.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import app.luma.music.data.AppSettings
import app.luma.music.data.RepeatSetting
import app.luma.music.data.Repository
import app.luma.music.data.SettingsRepository
import app.luma.music.data.db.TrackEntity
import app.luma.music.policy.CheckpointClock
import app.luma.music.policy.ListeningSession
import app.luma.music.policy.PlayCountMode
import app.luma.music.policy.ResumeDecision
import app.luma.music.policy.ResumeRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

data class NowPlaying(
    val track: TrackEntity? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val queueId: Long = 0,
    val index: Int = 0,
    val count: Int = 0,
    val repeat: RepeatSetting = RepeatSetting.QUEUE,
    val shuffled: Boolean = false,
    val speed: Float = 1f,
    val pitch: Float = 1f,
    val stopAfterCurrent: Boolean = false,
    val sleepEndsAt: Long = 0,
    val sleepSongsLeft: Int = 0,
)

data class ResumePrompt(val trackKey: String, val title: String, val positionMs: Long)

fun TrackEntity.artUri(): Uri = Uri.parse("content://media/external/audio/albumart/$albumId")

/**
 * Owns the ExoPlayer instance (created once, on the main thread) and every rule around it:
 * multiple persistent queues, per-track resume, play counting, sleep timer, per-track speed.
 * PlaybackService wraps [player] in a MediaSession for notification/lock screen/Bluetooth.
 */
@OptIn(UnstableApi::class)
class PlaybackEngine(
    private val context: Context,
    private val repo: Repository,
    private val settingsRepo: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var settings = AppSettings()

    /** Renderers: FFmpeg fallback decoders + Shir Player's own equaliser in the audio path. */
    private val renderers = object : androidx.media3.exoplayer.DefaultRenderersFactory(context) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean): androidx.media3.exoplayer.audio.AudioSink =
            androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(false) // the equaliser works on 16-bit PCM
                // "Android's built-in" speed engine: the phone's own audio system changes the speed (read at start-up)
                .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams ||
                    context.getSharedPreferences("audio", Context.MODE_PRIVATE).getBoolean("androidSpeed", false))
                // Equaliser, then silence skipping, then speed/pitch (music-quality stretcher, see HqStretch.kt)
                .setAudioProcessorChain(LumaAudioChain(LumaEqProcessor()))
                .build()
    }.setExtensionRendererMode(androidx.media3.exoplayer.DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)

    val player: ExoPlayer = ExoPlayer.Builder(context, renderers)
        .setAudioAttributes(musicAttrs(), true)
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .build()

    private val _state = MutableStateFlow(NowPlaying())
    val state: StateFlow<NowPlaying> = _state.asStateFlow()

    private val _queueKeys = MutableStateFlow<List<String>>(emptyList())
    val queueKeys: StateFlow<List<String>> = _queueKeys.asStateFlow()

    private val _resumePrompt = MutableStateFlow<ResumePrompt?>(null)
    val resumePrompt: StateFlow<ResumePrompt?> = _resumePrompt.asStateFlow()

    private val tracks = HashMap<String, TrackEntity>()
    private var queueId = 0L
    private var shuffled = false

    // listening/resume tracking
    private var session: ListeningSession? = null
    private var lastKnownPos = 0L
    private var suppressResumeOnce = false
    private val checkpoint = CheckpointClock { settings.resume.checkpointIntervalMs }
    private var ticker: Job? = null

    // song-to-song fade (Transitions). Multiplies with the sleep-timer fade.
    private var fadeInFrom = 0L
    private var sleepVolume = 1f
    private fun curve(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return if (settings.fadeCurve == app.luma.music.data.FadeCurve.SMOOTH) c * c * (3 - 2 * c) else c
    }
    private fun transitionVolume(pos: Long): Float {
        if (!settings.fadeEnabled) return 1f
        val f = settings.fadeMs.coerceAtLeast(1)
        val dur = player.duration
        val out = if (dur > 0 && player.hasNextMediaItem()) curve((dur - pos) / f.toFloat()) else 1f
        val inn = if (fadeInFrom > 0) curve((System.currentTimeMillis() - fadeInFrom) / f.toFloat()) else 1f
        if (inn >= 1f) fadeInFrom = 0
        return minOf(out, inn)
    }
    private var rgVolume = 1f
    private var loudness: android.media.audiofx.LoudnessEnhancer? = null
    private fun applyVolume(pos: Long = player.currentPosition) { player.volume = (transitionVolume(pos) * sleepVolume * rgVolume * ppVolumeSafe() * fineGain).coerceIn(0f, 1f) }
    /** Finer volume steps (Settings → Volume steps). */
    @Volatile private var fineGain = 1f
    val fineVolume by lazy { FineVolume(context) { g -> fineGain = g; scope.launch { applyVolume() } } }
    private fun ppVolumeSafe() = runCatching { ppVolume }.getOrDefault(1f)

    /** ReplayGain (Musicolet 6.3): tag or calculated values; boosts use LoudnessEnhancer, cuts use volume. */
    private fun applyReplayGain(key: String) {
        val mode = settings.replayGain
        if (mode == app.luma.music.data.ReplayGainMode.OFF) { rgVolume = 1f; setBoost(0f); applyVolume(); return }
        val t = tracks[key] ?: return
        scope.launch {
            var ex = repo.db.extras().extras(key)
            if (ex == null || (ex.rgTrackDb.isNaN() && ex.rgAlbumDb.isNaN())) {
                val tags = app.luma.music.data.AudioFiles.readTags(t.path)
                ex = (ex ?: app.luma.music.data.db.TrackExtrasEntity(key)).copy(rgTrackDb = tags?.rgTrackDb ?: Float.NaN, rgAlbumDb = tags?.rgAlbumDb ?: Float.NaN)
                if (tags?.rgTrackDb != null || tags?.rgAlbumDb != null) repo.db.extras().upsertExtras(ex)
            }
            if (player.currentMediaItem?.mediaId != key) return@launch
            val base = if (mode == app.luma.music.data.ReplayGainMode.ALBUM && !ex.rgAlbumDb.isNaN()) ex.rgAlbumDb else ex.rgTrackDb
            var g = if (base.isNaN()) 0f else base + settings.replayGainPreampDb
            if (settings.replayGainPreventClipping && !ex.rgPeak.isNaN() && ex.rgPeak > 0f) {
                g = minOf(g, (-20 * kotlin.math.log10(ex.rgPeak.toDouble())).toFloat())
            }
            if (g <= 0f) { rgVolume = Math.pow(10.0, g / 20.0).toFloat(); setBoost(0f) } else { rgVolume = 1f; setBoost(g) }
            applyVolume()
        }
    }
    private fun setBoost(db: Float) {
        runCatching {
            if (db <= 0f) { loudness?.setEnabled(false); return }
            val le = loudness ?: android.media.audiofx.LoudnessEnhancer(player.audioSessionId).also { loudness = it }
            le.setTargetGain((db * 100).toInt()); le.setEnabled(true)
        }
    }

    // A-B repeat (Musicolet 6.9: on selected lyric lines, or any two points)
    var abRepeat: Pair<Long, Long>? = null
        private set
    fun setAbRepeat(start: Long, end: Long) { abRepeat = if (end > start + 500) start to end else null; if (abRepeat != null) player.seekTo(start); publish() }
    fun clearAbRepeat() { abRepeat = null; publish() }
    private fun fading(): Boolean = settings.fadeEnabled && (fadeInFrom > 0 ||
        (player.duration > 0 && player.duration - player.currentPosition <= settings.fadeMs + 600))

    // sleep timer
    private var sleepJob: Job? = null
    private var sleepSongsLeft = 0
    private var stopAfterCurrent = false

    val eq = EqualizerController(context, repo.db, scope)


    private fun musicAttrs() = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()

    private fun applySettings(s: AppSettings) {
        val old = settings
        settings = s
        if (old.handleAudioFocus != s.handleAudioFocus) player.setAudioAttributes(musicAttrs(), s.handleAudioFocus)
        player.setHandleAudioBecomingNoisy(s.pauseOnNoisy)
        refreshSkipSilence()
        player.repeatMode = when (s.repeat) {
            RepeatSetting.OFF -> Player.REPEAT_MODE_OFF
            RepeatSetting.QUEUE -> Player.REPEAT_MODE_ALL
            RepeatSetting.ONE -> Player.REPEAT_MODE_ONE
        }
        if (old.speed != s.speed || old.pitch != s.pitch) applySpeedFor(player.currentMediaItem?.mediaId)
        if (old.replayGain != s.replayGain || old.replayGainPreampDb != s.replayGainPreampDb || old.replayGainPreventClipping != s.replayGainPreventClipping)
            player.currentMediaItem?.mediaId?.let { applyReplayGain(it) }
        if (old.eqPerDevice != s.eqPerDevice) eq.reload()
        eq.configure(s.eqEngine, s.eqBands, s.balance)
        player.pauseAtEndOfMediaItems = s.pauseAfterEachSong
        fineVolume.setSteps(s.volumeSteps)
        HqStretch.enabled = s.hqSpeed && s.speedEngine == 0
        HqStretch.sound = s.speedSound.coerceIn(0, 2)
        context.getSharedPreferences("audio", Context.MODE_PRIVATE).edit().putBoolean("androidSpeed", s.speedEngine == 1).apply()
        shareArtwork = s.shareArtworkWithSystem
        applyVolume()
        publish()
    }

    // ------------------------------------------------------------------ restore / queues

    private suspend fun restore() {
        val q = repo.db.queues().queue(settings.activeQueueId) ?: repo.ensureDefaultQueue()
        loadQueue(q.id, playWhenReady = settings.playOnLaunch)
    }

    /** Loads a stored queue into the player at its saved song and position. */
    suspend fun loadQueue(id: Long, playWhenReady: Boolean) {
        val q = repo.db.queues().queue(id) ?: return
        val keys = repo.queueKeys(id)
        val found = keys.distinct().chunked(500).flatMap { repo.db.tracks().byKeys(it) }.filter { it.present }.associateBy { it.key }
        tracks.putAll(found)
        val present = keys.filter { it in found }
        val savedKey = keys.getOrNull(q.currentIndex)
        var start = present.indexOf(savedKey)
        var startPos = q.currentPositionMs
        if (start < 0) { start = 0; startPos = 0 }

        queueId = id
        shuffled = q.shuffled
        _queueKeys.value = present
        // A saved queue position wins over the track's own resume point; at 0 the track rule applies.
        suppressResumeOnce = startPos > 0
        session = null
        if (present.isEmpty()) {
            player.clearMediaItems()
        } else {
            player.setMediaItems(present.map { found.getValue(it).toMediaItem() }, start, startPos)
            player.prepare()
        }
        player.playWhenReady = playWhenReady
        if (settings.activeQueueId != id) settingsRepo.update { it.copy(activeQueueId = id) }
        publish()
    }

    suspend fun switchQueue(id: Long) {
        if (id == queueId) return
        saveProgressNow()
        val wasPlaying = player.isPlaying
        loadQueue(id, playWhenReady = wasPlaying)
    }

    /**
     * Main entry point for "play this song from this list".
     * Each source (folder, album, artist, playlist...) gets its own queue named after it, so playing
     * the "Audio" folder while "TYH Boys" was playing leaves the TYH Boys queue intact; switching back
     * on the Queues tab resumes it at its own song and position. Re-playing the same source reuses
     * (and refreshes) that source's queue instead of making duplicates.
     */
    /** A "same name" decision the UI must ask about (setting: Ask). */
    data class QueueConflict(val source: String, val list: List<TrackEntity>, val startIndex: Int, val shuffle: Boolean)
    private val _conflict = MutableStateFlow<QueueConflict?>(null)
    val conflict: StateFlow<QueueConflict?> = _conflict.asStateFlow()

    fun playFrom(source: String, list: List<TrackEntity>, startIndex: Int, shuffle: Boolean = false) {
        if (list.isEmpty()) return
        list.forEach { tracks[it.key] = it }
        scope.launch {
            val current = repo.db.queues().queue(queueId)
            val existing = repo.db.queues().queues().firstOrNull { it.name == source }
            when {
                // "One queue" mode, an empty player, or replaying the queue that's already active
                !settings.multipleQueues || !settings.newQueuePerSource || current == null || player.mediaItemCount == 0 || current.name == source -> {
                    if (current != null && current.name != source) repo.db.queues().rename(current.id, source)
                    playTracks(list, startIndex, shuffle)
                }
                existing == null -> resolveConflict(QueueConflict(source, list, startIndex, shuffle), app.luma.music.data.QueueNameConflict.NEW_QUEUE)
                settings.queueNameConflict == app.luma.music.data.QueueNameConflict.ASK -> _conflict.value = QueueConflict(source, list, startIndex, shuffle)
                else -> resolveConflict(QueueConflict(source, list, startIndex, shuffle), settings.queueNameConflict)
            }
        }
    }

    /** Applies the user's choice for a same-named queue: replace its songs, merge into it, or make a new one. */
    fun resolveConflict(c: QueueConflict, how: app.luma.music.data.QueueNameConflict) {
        _conflict.value = null
        scope.launch {
            saveProgressNow()
            val existing = repo.db.queues().queues().firstOrNull { it.name == c.source }
            when {
                how == app.luma.music.data.QueueNameConflict.REPLACE && existing != null -> {
                    loadQueue(existing.id, playWhenReady = false); playTracks(c.list, c.startIndex, c.shuffle)
                }
                how == app.luma.music.data.QueueNameConflict.MERGE && existing != null -> {
                    loadQueue(existing.id, playWhenReady = false)
                    val have = currentKeys().toHashSet()
                    val add = c.list.filter { it.key !in have }
                    if (add.isNotEmpty()) player.addMediaItems(add.map { it.toMediaItem() })
                    if (player.mediaItemCount > 0 && player.playbackState == Player.STATE_IDLE) player.prepare()
                    val target = currentKeys().indexOf(c.list[c.startIndex.coerceIn(0, c.list.lastIndex)].key)
                    if (target >= 0) player.seekTo(target, C.TIME_UNSET)
                    player.play(); persistQueue()
                }
                else -> {
                    var name = c.source; var n = 2
                    val names = repo.db.queues().queues().map { it.name }.toSet()
                    while (name in names) { name = "${c.source} ($n)"; n++ }
                    val ordered = if (c.shuffle) c.list.shuffled() else c.list
                    val id = repo.createQueue(name, ordered.map { it.key }, if (c.shuffle) 0 else c.startIndex, 0)
                    repo.db.queues().setShuffled(id, c.shuffle)
                    trimQueues(keep = id)
                    loadQueue(id, playWhenReady = true)
                }
            }
        }
    }
    fun dismissConflict() { _conflict.value = null }

    /** Re-reads the active queue after a restore. */
    fun reloadActiveQueue() { scope.launch { loadQueue(queueId.takeIf { it != 0L } ?: repo.ensureDefaultQueue().id, playWhenReady = false) } }

    /** Switch to the queue before/after the current one (Musicolet 4.3: optionally from its last position). */
    fun adjacentQueue(delta: Int) {
        scope.launch {
            val qs = repo.db.queues().queues(); if (qs.size < 2) return@launch
            val i = qs.indexOfFirst { it.id == queueId }
            val target = qs[((i + delta) % qs.size + qs.size) % qs.size]
            if (!settings.resumeQueueFromLastPosition) repo.db.queues().setProgress(target.id, 0, 0)
            switchQueue(target.id)
        }
    }

    // ---- Preview: listen to a song without adding it to any queue (Musicolet 4.2)
    private var previewPlayer: ExoPlayer? = null
    private val _preview = MutableStateFlow<TrackEntity?>(null)
    val preview: StateFlow<TrackEntity?> = _preview.asStateFlow()
    private var resumeAfterPreview = false
    fun startPreview(t: TrackEntity) {
        resumeAfterPreview = player.isPlaying; player.pause()
        val p = previewPlayer ?: ExoPlayer.Builder(context).setAudioAttributes(musicAttrs(), false).build().also { previewPlayer = it }
        p.setMediaItem(MediaItem.fromUri(t.uri)); p.prepare(); p.play()
        _preview.value = t
    }
    fun previewPlayer(): Player? = previewPlayer
    fun stopPreview() {
        previewPlayer?.release(); previewPlayer = null; _preview.value = null
        if (resumeAfterPreview) player.play()
    }

    /** Musicolet keeps a bounded number of queues; the oldest inactive ones are dropped first. */
    private suspend fun trimQueues(keep: Long, max: Int = settings.maxQueues) {
        val all = repo.db.queues().queues()
        if (all.size <= max) return
        all.filter { it.id != keep }.sortedBy { it.createdAt }.take(all.size - max)
            .forEach { repo.db.queues().deleteQueue(it.id) }
    }

    /**
     * Tapping a song in a queue that isn't playing: that queue becomes the active one and starts at this song.
     * (Opening a queue on its own never starts it.)
     */
    fun startQueueAt(id: Long, key: String) {
        scope.launch {
            if (id != queueId) { saveProgressNow(); loadQueue(id, playWhenReady = false) }
            val idx = currentKeys().indexOf(key)
            if (idx < 0) return@launch
            // The queue's own song carries on where it was; any other song starts (or resumes its own saved place)
            if (idx != player.currentMediaItemIndex) { suppressResumeOnce = false; player.seekTo(idx, 0) }
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }

    /** Saves the order of the queue cards (drag to reorder on the Queues page). */
    fun setQueueOrder(ids: List<Long>) { scope.launch { queueOrderLock.withLock { ids.forEachIndexed { i, id -> repo.db.queues().setOrder(id, i) } } } }
    /** Saves of the queue order happen one after another, in the order they were made. */
    private val queueOrderLock = kotlinx.coroutines.sync.Mutex()

    fun renameQueue(id: Long, name: String) { scope.launch { repo.db.queues().rename(id, name) } }

    fun deleteQueue(id: Long) {
        scope.launch {
            val all = repo.db.queues().queues()
            if (all.size <= 1) { if (id == queueId) clearQueue(); return@launch }
            repo.db.queues().deleteQueue(id)
            if (id == queueId) loadQueue(all.first { it.id != id }.id, playWhenReady = false)
        }
    }

    /** Copies the active queue into a new queue (Musicolet "duplicate queue"). */
    fun duplicateQueue() {
        val keys = currentKeys()
        scope.launch {
            val name = (repo.db.queues().queue(queueId)?.name ?: "Queue") + " (copy)"
            repo.createQueue(name, keys, player.currentMediaItemIndex, player.currentPosition)
        }
    }

    /** Replaces the current queue's contents (used when the user explicitly chooses "replace queue"). */
    fun playTracks(list: List<TrackEntity>, startIndex: Int, shuffle: Boolean = false) {
        if (list.isEmpty()) return
        list.forEach { tracks[it.key] = it }
        var ordered = list
        var start = startIndex.coerceIn(0, list.lastIndex)
        if (shuffle) { ordered = list.shuffled(); start = 0 }
        finishSession(reachedEnd = false)
        shuffled = shuffle
        player.setMediaItems(ordered.map { it.toMediaItem() }, start, C.TIME_UNSET)
        player.prepare()
        player.play()
        persistQueue(original = if (shuffle) ordered.map { list.indexOf(it) } else null)
    }

    /** Creates a new named queue from [list] and switches to it (keeps the old queue intact). */
    fun playInNewQueue(name: String, list: List<TrackEntity>, startIndex: Int = 0) {
        scope.launch {
            saveProgressNow()
            list.forEach { tracks[it.key] = it }
            val id = repo.createQueue(name, list.map { it.key }, startIndex, 0)
            loadQueue(id, playWhenReady = true)
        }
    }

    fun playNext(list: List<TrackEntity>) = insertAt(
        if (player.mediaItemCount == 0) 0 else player.currentMediaItemIndex + 1, list
    )

    fun addToQueue(list: List<TrackEntity>) = insertAt(player.mediaItemCount, list)

    private fun insertAt(at: Int, list0: List<TrackEntity>) {
        val list = if (settings.allowDuplicatesInQueue) list0 else currentKeys().toHashSet().let { have -> list0.filter { it.key !in have }.distinctBy { it.key } }
        if (list.isEmpty()) return
        list.forEach { tracks[it.key] = it }
        val wasEmpty = player.mediaItemCount == 0
        player.addMediaItems(at, list.map { it.toMediaItem() })
        if (wasEmpty) player.prepare()
        persistQueue()
    }

    /** Removes a song; returns it and where it was, so the Undo bar can put it back. */
    fun removeFromQueue(index: Int): Pair<TrackEntity, Int>? {
        if (index !in 0 until player.mediaItemCount) return null
        val gone = tracks[player.getMediaItemAt(index).mediaId]
        if (index == player.currentMediaItemIndex) finishSession(false)
        player.removeMediaItem(index); persistQueue()
        return gone?.let { it to index }
    }

    /** Puts a removed song back at its old place (Undo). */
    fun restoreToQueue(t: TrackEntity, at: Int) = insertAt(at.coerceIn(0, player.mediaItemCount), listOf(t))

    fun moveInQueue(from: Int, to: Int) {
        val n = player.mediaItemCount
        if (from !in 0 until n || to !in 0 until n || from == to) return
        player.moveMediaItem(from, to); persistQueue()
    }

    fun jumpTo(index: Int) {
        if (index !in 0 until player.mediaItemCount) return
        player.seekTo(index, C.TIME_UNSET); player.play()
    }

    fun clearQueue() { finishSession(false); player.clearMediaItems(); persistQueue() }

    /** Shuffle in place: current song moves to the top, the rest is shuffled; the prior order is kept for un-shuffle. */
    /**
     * Shuffle in place; the current song stays put and the prior order is kept for un-shuffle.
     * Advance Shuffle (Musicolet 4.0.2): shuffle whole albums/artists/folders, keeping each one's song order,
     * and optionally only the songs below the current one.
     */
    fun toggleShuffle() {
        val n = player.mediaItemCount
        if (n < 2) { shuffled = !shuffled; publish(); return }
        val keys = currentKeys()
        val cur = player.currentMediaItemIndex
        if (!shuffled) {
            originalOrder = keys
            val onlyBelow = settings.shuffleOnlyBelowCurrent
            val before = if (onlyBelow) keys.subList(0, cur) else emptyList()
            val pool = if (onlyBelow) keys.subList(cur + 1, keys.size) else keys.filterIndexed { i, _ -> i != cur }
            val groupOf: (String) -> String = { k -> tracks[k]?.let { t -> when (settings.shuffleMode) {
                app.luma.music.data.ShuffleMode.SONGS -> k
                app.luma.music.data.ShuffleMode.ALBUMS -> t.album + "\u0000" + t.albumArtist.ifEmpty { t.artist }
                app.luma.music.data.ShuffleMode.ARTISTS -> t.artist
                app.luma.music.data.ShuffleMode.FOLDERS -> t.folder
            } } ?: k }
            val rest = pool.groupBy(groupOf).values.shuffled().flatMap { g ->
                if (settings.shuffleMode == app.luma.music.data.ShuffleMode.SONGS) g
                else g.sortedWith(compareBy({ tracks[it]?.discNo ?: 0 }, { tracks[it]?.trackNo ?: 0 }, { keys.indexOf(it) }))
            }
            replaceAround(cur, before = if (onlyBelow) before else emptyList(), after = rest)
            shuffled = true
        } else {
            val orig = originalOrder?.takeIf { it.toSet() == keys.toSet() } ?: keys
            val curKey = keys[cur]
            val k = orig.indexOf(curKey)
            replaceAround(cur, before = orig.subList(0, k), after = orig.subList(k + 1, orig.size))
            shuffled = false
            originalOrder = null
        }
        persistQueue()
    }
    private var originalOrder: List<String>? = null

    private fun replaceAround(cur: Int, before: List<String>, after: List<String>) {
        val n = player.mediaItemCount
        if (cur + 1 < n) player.removeMediaItems(cur + 1, n)
        if (cur > 0) player.removeMediaItems(0, cur)
        if (after.isNotEmpty()) player.addMediaItems(1, after.mapNotNull { tracks[it]?.toMediaItem() })
        if (before.isNotEmpty()) player.addMediaItems(0, before.mapNotNull { tracks[it]?.toMediaItem() })
    }

    private fun currentKeys(): List<String> = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }

    private fun persistQueue(original: List<Int>? = null) {
        val keys = currentKeys()
        _queueKeys.value = keys
        val id = queueId
        val idx = player.currentMediaItemIndex
        val pos = player.currentPosition
        val sh = shuffled
        scope.launch {
            val qid = if (id == 0L) repo.ensureDefaultQueue().id.also { queueId = it } else id
            repo.saveQueueItems(qid, keys, original)
            repo.db.queues().setProgress(qid, idx, pos)
            repo.db.queues().setShuffled(qid, sh)
        }
        publish()
    }

    // ------------------------------------------------------------------ transport

    private val audioManager = context.getSystemService(android.media.AudioManager::class.java)
    private fun volumeIsZero() = audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) == 0
    private val _notice = MutableStateFlow<String?>(null)
    /** One-off messages for the UI (e.g. "volume is zero"). */
    val notice: StateFlow<String?> = _notice.asStateFlow()
    fun clearNotice() { _notice.value = null }

    private var ppVolume = 1f
    private var ppJob: Job? = null

    fun togglePlay() { if (player.isPlaying) pauseFaded() else playFaded() }

    /** Play, fading in over 300 ms when "Fade on play/pause" is on (Musicolet 3.4.2). */
    fun playFaded() {
        if (settings.preventPlayAtZeroVolume && volumeIsZero()) { _notice.value = "Volume is zero, so playback didn't start"; return }
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0, 0)
        ppJob?.cancel()
        if (!settings.fadeOnPlayPause) { ppVolume = 1f; applyVolume(); player.play(); return }
        ppVolume = 0f; applyVolume(); player.play()
        ppJob = scope.launch { for (i in 1..10) { delay(30); ppVolume = i / 10f; applyVolume() } }
    }

    fun pauseFaded() {
        ppJob?.cancel()
        if (!settings.fadeOnPlayPause || !player.isPlaying) { player.pause(); ppVolume = 1f; applyVolume(); return }
        ppJob = scope.launch { for (i in 9 downTo 0) { ppVolume = i / 10f; applyVolume(); delay(25) }; player.pause(); ppVolume = 1f; applyVolume() }
    }

    // Pause when muted / resume when un-muted (Musicolet 5.1)
    private var pausedByMute = false
    private val volumeObserver = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            val zero = volumeIsZero()
            if (zero && settings.pauseWhenMuted && player.isPlaying) { player.pause(); pausedByMute = true }
            else if (!zero && pausedByMute) { pausedByMute = false; if (settings.resumeWhenUnmuted) player.play() }
        }
    }
    fun pause() = player.pause()

    fun next() {
        if (settings.nextPrevMode == app.luma.music.data.NextPrevMode.SEEK_ALWAYS) { forward(); return }
        skipNext()
    }
    fun skipNext() { if (player.hasNextMediaItem()) player.seekToNextMediaItem() else if (player.mediaItemCount > 0) player.seekTo(0, 0) }

    fun previous() {
        if (settings.nextPrevMode == app.luma.music.data.NextPrevMode.SEEK_ALWAYS) { rewind(); return }
        skipPrevious()
    }
    fun skipPrevious() {
        if (player.currentPosition > settings.previousRestartsAfterMs || !player.hasPreviousMediaItem()) player.seekTo(0)
        else player.seekToPreviousMediaItem()
    }

    fun seekTo(ms: Long) = player.seekTo(ms.coerceAtLeast(0))
    fun forward() = seekTo(player.currentPosition + settings.seekForwardMs)
    fun rewind() = seekTo(player.currentPosition - settings.seekBackMs)

    fun cycleRepeat() {
        val next = when (settings.repeat) { RepeatSetting.QUEUE -> RepeatSetting.ONE; RepeatSetting.ONE -> RepeatSetting.OFF; RepeatSetting.OFF -> RepeatSetting.QUEUE }
        scope.launch { settingsRepo.update { it.copy(repeat = next) } }
    }

    /** Musicolet 6.11 queue option: stop after a particular song in the queue. */
    var stopAfterKey: String? = null
        private set
    fun setStopAfterSong(key: String?) { stopAfterKey = key; publish() }

    fun setRepeat(r: RepeatSetting) { scope.launch { settingsRepo.update { it.copy(repeat = r) } } }

    fun setStopAfterCurrent(on: Boolean) { stopAfterCurrent = on; publish() }

    /** Speed/pitch for the current track only (persisted per track, Musicolet COL_EIJ equivalent). 0 = use global. */
    fun setTrackSpeed(speed: Float, pitch: Float) {
        val key = player.currentMediaItem?.mediaId ?: return
        scope.launch { repo.setSpeedPitch(key, speed, pitch); applySpeedFor(key) }
    }

    private fun applySpeedFor(key: String?) {
        scope.launch {
            val st = key?.let { repo.stats(it) }
            val sp = st?.speed?.takeIf { it > 0f } ?: settings.speed
            val pi = st?.pitch?.takeIf { it > 0f } ?: settings.pitch
            // Round to 0.01 and snap "almost 1×" to exactly 1×: a speed like 1.0000001 (from − / + steps or the slider)
            // keeps the time-stretcher running and quietly lowers the sound quality at what looks like normal speed.
            fun clean(v: Float) = (Math.round(v * 100f) / 100f).let { if (kotlin.math.abs(it - 1f) < 0.005f) 1f else it }
            player.playbackParameters = PlaybackParameters(clean(sp), clean(pi))
            publish()
        }
    }

    // ------------------------------------------------------------------ sleep timer

    fun startSleepTimer(minutes: Int) {
        cancelSleepTimer()
        val endsAt = System.currentTimeMillis() + minutes * 60_000L
        _state.update { it.copy(sleepEndsAt = endsAt) }
        sleepJob = scope.launch {
            val fadeMs = if (settings.sleepFadeOut) 15_000L else 0L
            delay((endsAt - System.currentTimeMillis() - fadeMs).coerceAtLeast(0))
            if (settings.sleepFinishLastSong) {
                stopAfterCurrent = true; _state.update { it.copy(sleepEndsAt = 0) }; publish(); return@launch
            }
            if (fadeMs > 0) fadeOut(fadeMs)
            player.pause(); sleepVolume = 1f; applyVolume()
            _state.update { it.copy(sleepEndsAt = 0) }
        }
        scope.launch { settingsRepo.update { it.copy(sleepLastMinutes = minutes, recentSleepMinutes = (listOf(minutes) + it.recentSleepMinutes).distinct().take(3)) } }
    }

    fun startSleepAfterSongs(n: Int) { cancelSleepTimer(); sleepSongsLeft = n; publish() }

    fun cancelSleepTimer() {
        sleepJob?.cancel(); sleepJob = null; sleepSongsLeft = 0; sleepVolume = 1f; applyVolume()
        _state.update { it.copy(sleepEndsAt = 0, sleepSongsLeft = 0) }
    }

    private suspend fun fadeOut(ms: Long) {
        val steps = 30
        for (i in steps downTo 0) { sleepVolume = i / steps.toFloat(); applyVolume(); delay(ms / steps) }
    }

    // ------------------------------------------------------------------ resume prompt

    fun acceptResume() {
        val p = _resumePrompt.value ?: return
        if (player.currentMediaItem?.mediaId == p.trackKey) { player.seekTo(p.positionMs); session?.seeked(p.positionMs, now()) }
        _resumePrompt.value = null
    }
    fun dismissResume() { _resumePrompt.value = null }

    // ------------------------------------------------------------------ listening policy plumbing

    private fun now() = System.currentTimeMillis()

    private fun startSession(item: MediaItem?) {
        val key = item?.mediaId ?: run { session = null; return }
        val t = tracks[key]
        val dur = t?.durationMs?.takeIf { it > 0 } ?: player.duration.takeIf { it > 0 } ?: 0L
        val pos = player.currentPosition
        session = ListeningSession(key, dur, pos, now()).also { it.setPlaying(player.isPlaying, pos, now()) }
        lastKnownPos = pos
        checkpoint.reset()
        applySpeedFor(key)
        applyReplayGain(key)
        abRepeat = null

        if (suppressResumeOnce) { suppressResumeOnce = false; return }
        _resumePrompt.value = null
        scope.launch {
            val saved = repo.stats(key)?.lastPositionMs ?: 0L
            when (val d = ResumeRules.decide(settings.resume, saved, dur)) {
                is ResumeDecision.Auto -> if (player.currentMediaItem?.mediaId == key && player.currentPosition < 2_000) {
                    player.seekTo(d.positionMs); session?.seeked(d.positionMs, now())
                }
                is ResumeDecision.Ask -> _resumePrompt.value = ResumePrompt(key, t?.title ?: "", d.positionMs)
                ResumeDecision.None -> Unit
            }
        }
    }

    /** Closes the current listening session: counts it if it qualifies and stores/clears its resume position. */
    /** Within the last few seconds of the song: its saved place is cleared rather than kept. */
    private fun nearEnd(pos: Long, dur: Long) = dur > 0 && dur - pos <= settings.resume.nearEndClearMs

    private fun finishSession(reachedEnd: Boolean) {
        val s = session ?: return
        session = null
        if (reachedEnd) s.ended(now()) else s.setPlaying(false, lastKnownPos, now())
        val counts = s.checkCount(settings.playCount, reachedEnd)
        val key = s.trackKey
        val pos = if (reachedEnd) 0L else ResumeRules.positionToStore(settings.resume, lastKnownPos, s.durationMs)
        // A saved place is only cleared when the song really finished (or nearly). Skipping a song in its first
        // seconds (before it could jump to its saved place) used to wipe the place: that's why positions got lost.
        val write = reachedEnd || pos > 0L || nearEnd(lastKnownPos, s.durationMs)
        val listened = s.listenedMs
        // A play counted part-way through gets the whole time actually listened once the song stops
        val evId = if (countedEventFor === s) countedEventId else -1L
        scope.launch {
            if (counts) repo.recordPlay(key, listened)
            else if (evId > 0 && listened > 0) repo.db.stats().setEventListened(evId, listened)
            if (write && (ResumeRules.qualifies(settings.resume, s.durationMs) || pos == 0L)) repo.savePosition(key, pos)
        }
    }

    /** The play event written when this session's song counted, so its listening time can be completed later. */
    @Volatile private var countedEventFor: ListeningSession? = null
    @Volatile private var countedEventId: Long = -1L

    private fun tick() {
        val s = session ?: return
        val pos = player.currentPosition
        lastKnownPos = pos
        abRepeat?.let { (a, b) -> if (pos >= b) { player.seekTo(a); s.seeked(a, now()) } }
        s.sample(pos, now(), player.playbackParameters.speed)
        if (settings.playCount.mode != PlayCountMode.FULL_COMPLETION && s.checkCount(settings.playCount)) {
            val key = s.trackKey; val l = s.listenedMs
            scope.launch { val id = repo.recordPlay(key, l); countedEventId = id; countedEventFor = s }
        }
        if (checkpoint.due(now())) saveProgressNow()
        applyVolume(pos)
        maybeCrossfade(pos)
        if (screenOn()) _state.update { it.copy(positionMs = pos, durationMs = player.duration.coerceAtLeast(0)) }
    }

    // ---------- true crossfade: the ending song keeps playing on a second player while it fades out,
    // and the next song starts (fading in) on the main player at the same time.
    private var tail: ExoPlayer? = null
    private var crossJob: Job? = null
    /** The next song transition was started by a crossfade, so it counts as the song ending normally. */
    private var crossNatural = false

    private fun maybeCrossfade(pos: Long) {
        if (!settings.fadeEnabled || !settings.crossfade || crossJob?.isActive == true || !player.isPlaying) return
        val dur = player.duration
        val f = settings.fadeMs.coerceAtLeast(200)
        if (dur <= 0 || dur < f * 3 || dur - pos > f || !player.hasNextMediaItem() || player.repeatMode == Player.REPEAT_MODE_ONE) return
        // Anything that should stop the music at the end of this song wins over crossfading
        if (stopAfterCurrent || sleepSongsLeft > 0 || settings.pauseAfterEachSong || stopAfterKey != null || abRepeat != null) return
        val item = player.currentMediaItem ?: return
        val t = tail ?: ExoPlayer.Builder(context, renderers).setAudioAttributes(musicAttrs(), false).build().also { tail = it }
        runCatching {
            t.setMediaItem(item); t.prepare(); t.seekTo(pos)
            t.playbackParameters = player.playbackParameters
            t.volume = player.volume; t.play()
        }.onFailure { return }
        val startVol = t.volume
        crossNatural = true
        player.seekToNextMediaItem()
        val start = System.currentTimeMillis()
        crossJob = scope.launch {
            while (isActive) {
                val x = (System.currentTimeMillis() - start) / f.toFloat()
                if (x >= 1f) break
                t.volume = startVol * (1f - curve(x))
                delay(40)
            }
            t.stop(); t.clearMediaItems()
        }
    }

    private fun stopTail() { crossJob?.cancel(); tail?.let { it.stop(); it.clearMediaItems() } }

    private val power = context.getSystemService(android.os.PowerManager::class.java)
    private fun screenOn() = power?.isInteractive != false

    /** Checkpoint: per-track resume position + queue progress. */
    fun saveProgressNow() {
        val s = session
        val idx = player.currentMediaItemIndex
        val pos = player.currentPosition
        val qid = queueId
        scope.launch {
            if (s != null && ResumeRules.qualifies(settings.resume, s.durationMs)) {
                val p = ResumeRules.positionToStore(settings.resume, pos, s.durationMs)
                if (p > 0L || nearEnd(pos, s.durationMs)) repo.savePosition(s.trackKey, p)
            }
            if (qid != 0L) repo.db.queues().setProgress(qid, idx, pos)
        }
    }

    private fun startTicker() {
        if (ticker?.isActive == true) return
        // Screen off: nobody sees the seek bar, so check less often (play counting and resume still work)
        ticker = scope.launch { while (isActive) { tick(); delay(when { fading() -> 40L; abRepeat != null || screenOn() -> 500L; else -> 2_000L }) } }
    }

    private var lastIndex = 0

    /** New random order for a shuffled queue, current song first (Musicolet 4.3 "reshuffle when it ends"). */
    private fun reshuffleKeepingCurrent() {
        val keys = currentKeys(); val cur = player.currentMediaItemIndex
        if (keys.size < 2 || cur < 0) return
        replaceAround(cur, emptyList(), keys.filterIndexed { i, _ -> i != cur }.shuffled())
        persistQueue()
    }

    /** True when the last pause was the automatic one caused by a headset or Bluetooth device disconnecting. */
    @Volatile private var pausedByDisconnect = false

    /** Skip silence is on if the global switch is on, or this song is in the "this audio file only" list. */
    private fun refreshSkipSilence() {
        val key = player.currentMediaItem?.mediaId
        player.skipSilenceEnabled = settings.skipSilence || (key != null && key in settings.skipSilenceFiles)
    }

    fun toggleSkipSilenceForCurrent() {
        val key = player.currentMediaItem?.mediaId ?: return
        scope.launch { settingsRepo.update { it.copy(skipSilenceFiles = if (key in it.skipSilenceFiles) it.skipSilenceFiles - key else it.skipSilenceFiles + key) } }
    }

    fun skipSilenceForCurrent(): Boolean = player.currentMediaItem?.mediaId?.let { it in settings.skipSilenceFiles } == true

    private var failedInARow = 0
    private val listener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            pausedByDisconnect = !playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY
            if (!playWhenReady) stopTail()
        }
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            refreshSkipSilence()
            val natural = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT || crossNatural
            crossNatural = false
            val prevKey = session?.trackKey
            if (natural && prevKey != null && prevKey == stopAfterKey) { player.pause(); stopAfterKey = null }
            val wrapped = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && player.currentMediaItemIndex == 0 && lastIndex == player.mediaItemCount - 1 && player.mediaItemCount > 1
            lastIndex = player.currentMediaItemIndex
            if (wrapped && shuffled && settings.reshuffleOnQueueEnd) scope.launch { reshuffleKeepingCurrent() }
            finishSession(reachedEnd = natural)
            fadeInFrom = if (natural && settings.fadeEnabled) System.currentTimeMillis() else 0L
            applyVolume(0)
            if (natural) {
                if (stopAfterCurrent) { player.pause(); stopAfterCurrent = false }
                if (sleepSongsLeft > 0) { sleepSongsLeft--; if (sleepSongsLeft == 0) player.pause() }
            }
            startSession(mediaItem)
            persistQueueProgressOnly()
            publish()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            session?.setPlaying(isPlaying, player.currentPosition, now())
            if (isPlaying) { fineVolume.syncFromPhone(); startTicker() } else { ticker?.cancel(); lastKnownPos = player.currentPosition; saveProgressNow() }
            publish()
        }

        override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
            if ((reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) &&
                old.mediaItemIndex == new.mediaItemIndex) {
                session?.seeked(new.positionMs, now()); lastKnownPos = new.positionMs
                // Moved the position while paused: remember it straight away
                if (!player.isPlaying) saveProgressNow()
            }
            publish()
        }

        /**
         * A song that can't be played (damaged, unsupported or deleted) is skipped with a short message instead
         * of stopping the music. Deleted files leave the library; damaged ones get a warning mark in lists.
         */
        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            val key = player.currentMediaItem?.mediaId
            val t = key?.let { tracks[it] }
            val missing = t != null && t.path.isNotEmpty() && !java.io.File(t.path).exists()
            _notice.value = (t?.title ?: "A song") + if (missing) " is missing from the phone, so it was skipped" else " can't be played, so it was skipped"
            if (key != null) scope.launch {
                if (missing) repo.db.tracks().markAbsent(listOf(key))
                else settingsRepo.update { it.copy(brokenKeys = it.brokenKeys + key) }
            }
            failedInARow++
            // Stop trying after a few failures in a row (e.g. the memory card was removed)
            if (failedInARow < 5 && player.hasNextMediaItem()) {
                player.seekToNextMediaItem(); player.prepare(); player.play()
            } else failedInARow = 0
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_READY) {
                failedInARow = 0
                // Plays again (e.g. the file was replaced): drop its warning mark
                player.currentMediaItem?.mediaId?.let { k -> if (k in settings.brokenKeys) scope.launch { settingsRepo.update { it.copy(brokenKeys = it.brokenKeys - k) } } }
            }
            if (state == Player.STATE_ENDED) {
                finishSession(reachedEnd = true)
                stopAfterCurrent = false
                // The queue has finished. Normally the music just stops; developer options can move on instead.
                when (settings.queueEndAction) {
                    1, 2 -> scope.launch {
                        val qs = repo.db.queues().queues()
                        if (qs.size > 1) {
                            val i = qs.indexOfFirst { it.id == queueId }
                            val target = qs[(i + 1) % qs.size]
                            repo.db.queues().setProgress(queueId, 0, 0)   // the finished queue starts from the top next time
                            loadQueue(target.id, playWhenReady = settings.queueEndAction == 2)
                        }
                    }
                    3 -> if (player.mediaItemCount > 0) { player.seekTo(0, 0); player.play() }
                    else -> {}
                }
            }
            if (state == Player.STATE_READY && session == null) startSession(player.currentMediaItem)
            publish()
        }
    }

    private fun persistQueueProgressOnly() {
        val qid = queueId; val idx = player.currentMediaItemIndex; val pos = player.currentPosition
        if (qid != 0L) scope.launch { repo.db.queues().setProgress(qid, idx, pos) }
    }

    private fun publish() {
        val key = player.currentMediaItem?.mediaId
        _state.update {
            it.copy(
                track = key?.let { k -> tracks[k] },
                isPlaying = player.isPlaying,
                positionMs = player.currentPosition,
                durationMs = player.duration.coerceAtLeast(0),
                queueId = queueId,
                index = player.currentMediaItemIndex,
                count = player.mediaItemCount,
                repeat = settings.repeat,
                shuffled = shuffled,
                speed = player.playbackParameters.speed,
                pitch = player.playbackParameters.pitch,
                stopAfterCurrent = stopAfterCurrent,
                sleepSongsLeft = sleepSongsLeft,
            )
        }
    }

    init {
        // Runs last, so every field above is initialised before anything can use it.
        player.addListener(listener)
        scope.launch {
            settingsRepo.flow.collect { applySettings(it) }
        }
        scope.launch {
            settings = settingsRepo.flow.first()
            restore()
        }
        eq.attach(player.audioSessionId) { settings.eqPerDevice }
        eq.onHeadsetConnected = { bt, wired ->
            // (A playlist for each device was removed in 0.5: connecting only resumes, if switched on.)
            val wanted = (bt && settings.resumeOnBluetoothConnect) || (wired && (settings.resumeOnAuxConnect || settings.resumeOnHeadsetConnect))
            val allowed = !settings.resumeOnlyIfPausedByDisconnect || pausedByDisconnect
            if (wanted && allowed && player.mediaItemCount > 0 && !player.isPlaying) player.play()
            pausedByDisconnect = false
        }
        context.contentResolver.registerContentObserver(android.provider.Settings.System.CONTENT_URI, true, volumeObserver)
    }

    fun currentSettings(): AppSettings = settings

    /** Set by the app: a device that has its own playlist just connected (its name). */
    var onDeviceConnected: ((String) -> Unit)? = null

    fun trackFor(key: String): TrackEntity? = tracks[key]
    fun rememberTracks(list: Collection<TrackEntity>) = list.forEach { tracks[it.key] = it }
}

/** Off = don't hand album art to the lock screen and other apps (Musicolet 3.1.6). */
@Volatile var shareArtwork = true

fun TrackEntity.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(key)
    .setUri(uri)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist.ifEmpty { null })
            .setAlbumTitle(album.ifEmpty { null })
            .setAlbumArtist(albumArtist.ifEmpty { null })
            .setArtworkUri(if (shareArtwork && art().hasRealAlbum) artUri() else null)
            .build()
    )
    .build()
