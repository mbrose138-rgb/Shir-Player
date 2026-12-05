package app.luma.music.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.luma.music.data.RepeatSetting
import app.luma.music.playback.artUri
import app.luma.music.ui.theme.PlayerColors
import app.luma.music.ui.theme.rememberPlayerColors

@Composable
fun MiniPlayer(vm: MainViewModel, modifier: Modifier = Modifier) {
    val s by vm.engine.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val view = androidx.compose.ui.platform.LocalView.current
    val t = s.track ?: return
    val pc = rememberPlayerColors(t.artUri(), settings.artworkTintedPlayer)
    Surface(
        onClick = { vm.playerOpen = true }, shape = RoundedCornerShape(18.dp), color = pc.background,
        modifier = modifier.fillMaxWidth().height(56.dp),
    ) {
        Box {
            Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Artwork(t.artUri(), size = 40.dp, shape = CircleShape)
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(t.title, color = pc.onBackground, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t.artist.ifEmpty { "Unknown artist" }, color = pc.onBackgroundMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                CircleIconButton(if (s.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play/pause",
                    container = pc.onBackground, tint = pc.background, size = 40.dp) { miniBuzz(view, vm); vm.engine.togglePlay() }
                IconButton(onClick = { miniBuzz(view, vm); vm.engine.next() }, Modifier.size(40.dp)) { Icon(Icons.Rounded.SkipNext, "Next", tint = pc.onBackground) }
            }
            val frac = if (s.durationMs > 0) s.positionMs / s.durationMs.toFloat() else 0f
            Box(Modifier.align(Alignment.BottomStart).padding(horizontal = 18.dp).fillMaxWidth(frac.coerceIn(0f, 1f)).height(2.dp).background(pc.onBackground.copy(alpha = 0.6f)))
        }
    }
}

private fun miniBuzz(view: android.view.View, vm: MainViewModel) { if (vm.settings.value.hapticFeedback) view.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK) }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BigButton(icon: ImageVector, desc: String, bg: Color, fg: Color, modifier: Modifier, shape: RoundedCornerShape = CircleShape,
                      iconSize: Dp = 24.dp, onLong: (() -> Unit)? = null, height: Dp = 58.dp, onClick: () -> Unit) {
    Box(
        modifier.height(height).clip(shape).background(bg).combinedClickable(onClick = onClick, onLongClick = onLong),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, tint = fg, modifier = Modifier.size(iconSize)) }
}

@Composable
fun NowPlayingScreen(vm: MainViewModel) {
    val s by vm.engine.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val queues by vm.queues.collectAsStateWithLifecycle()
    val rows by vm.library.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val t = s.track
    val pc: PlayerColors = rememberPlayerColors(t?.artUri(), settings.artworkTintedPlayer)
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var sleep by remember { mutableStateOf(false) }
    var speed by remember { mutableStateOf(false) }
    var marks by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    val fav = rows.firstOrNull { it.track.key == t?.key }?.favourite == true
    val qName = queues.firstOrNull { it.id == s.queueId }?.name ?: "Queue"

    val view = androidx.compose.ui.platform.LocalView.current
    fun buzz() { if (settings.hapticFeedback) view.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK) }
    var showLyrics by remember { mutableStateOf(false) }
    var zoomArt by remember { mutableStateOf(false) }
    var repeatMenu by remember { mutableStateOf(false) }
    // Hold a skip button to choose how far it jumps.
    val skipSecs = listOf(5, 10, 15, 20, 30, 45, 60, 120, 300)
    var skipFor by remember { mutableStateOf<Boolean?>(null) }
    fun askSkip(forward: Boolean) { skipFor = forward }
    // Short or small screens (e.g. 3-inch devices): tighter spacing and smaller buttons so nothing overlaps.
    val screenH = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    val compact = screenH < 620
    val bgMode = if (vm.lowPower && settings.playerBackground == app.luma.music.data.PlayerBackground.BLURRED_ARTWORK) app.luma.music.data.PlayerBackground.PLAIN else settings.playerBackground
    val fg = if (bgMode == app.luma.music.data.PlayerBackground.PLAIN) MaterialTheme.colorScheme.onSurface else pc.onBackground
    val muted = if (bgMode == app.luma.music.data.PlayerBackground.PLAIN) MaterialTheme.colorScheme.onSurfaceVariant else pc.onBackgroundMuted
    val chip = if (bgMode == app.luma.music.data.PlayerBackground.PLAIN) MaterialTheme.colorScheme.surfaceVariant else pc.container
    val artShape = when (settings.playerArtShape) { app.luma.music.data.ArtShape.ROUNDED -> RoundedCornerShape(22.dp); app.luma.music.data.ArtShape.SQUARE -> RoundedCornerShape(4.dp); app.luma.music.data.ArtShape.CIRCLE -> CircleShape }
    val showFfRw = when (settings.ffRwButtons) {
        app.luma.music.data.FfRwButtons.NEVER -> false; app.luma.music.data.FfRwButtons.ALWAYS -> true
        app.luma.music.data.FfRwButtons.LONG_AUDIO_ONLY -> s.durationMs >= settings.longAudioMinutes * 60_000L
    }

    Box(Modifier.fillMaxSize().background(if (bgMode == app.luma.music.data.PlayerBackground.PLAIN) MaterialTheme.colorScheme.surface else pc.background)
        .pointerInput(settings.swipeDownClosesPlayer) {
            if (!settings.swipeDownClosesPlayer) return@pointerInput
            var total = 0f
            detectVerticalDragGestures(
                onDragStart = { total = 0f },
                onDragEnd = { if (total > 260f) vm.playerOpen = false; total = 0f },
                onDragCancel = { total = 0f },
            ) { _, dy -> total += dy }
        }) {
        // Blurred artwork background (Musicolet 6.11): centre-cropped, blurred, dimmed
        if (bgMode == app.luma.music.data.PlayerBackground.BLURRED_ARTWORK && t != null) {
            coil.compose.AsyncImage(
                coil.request.ImageRequest.Builder(context).data(t.artUri()).size(360).allowHardware(false)
                    .transformations(BlurTransformation(settings.playerBlurDp)).build(),
                null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = settings.playerBlurDim)))
        }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(start = if (compact) 10.dp else 16.dp, end = if (compact) 10.dp else 16.dp, bottom = if (compact) 8.dp else 16.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(vertical = if (compact) 4.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.Rounded.KeyboardArrowDown, "Close", chip, fg) { vm.playerOpen = false }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp).clickable { vm.showQueues = true }) {
                Text("Now Playing", color = fg, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                if (!compact) Text("$qName · ${s.index + 1}/${s.count}", color = muted, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            CircleIconButton(Icons.Rounded.Home, "Home", chip, fg) { vm.selectTab(Tab.HOME) }
            Spacer(Modifier.width(6.dp))
            CircleIconButton(Icons.Rounded.Lyrics, if (showLyrics) "Show artwork" else "Show lyrics", if (showLyrics) fg.copy(alpha = 0.3f) else chip, fg) { showLyrics = !showLyrics }
            Spacer(Modifier.width(6.dp))
            CircleIconButton(Icons.AutoMirrored.Rounded.QueueMusic, "Queues", chip, fg) { vm.showQueues = true }
            if (!settings.playerSecondaryBar) { Spacer(Modifier.width(6.dp)); CircleIconButton(Icons.Rounded.MoreVert, "More", chip, fg) { menu = true } }
        }
        if (zoomArt && t != null) ArtZoomDialog(t) { zoomArt = false }
        if (showLyrics) {
            LyricsPanel(vm, fg, muted, Modifier.weight(1f).fillMaxWidth())
        } else {
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = if (compact) 4.dp else 12.dp), contentAlignment = Alignment.Center) {
                val side = minOf(maxWidth, maxHeight)
                Artwork(t?.artUri(), size = side, shape = artShape, modifier = Modifier.clickable(enabled = t != null) { zoomArt = true }
                    .pointerInput(settings.swipeArtChangesSong) {
                        if (!settings.swipeArtChangesSong) return@pointerInput
                        var total = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { total = 0f },
                            onDragEnd = { if (total > 140f) { buzz(); vm.engine.previous() } else if (total < -140f) { buzz(); vm.engine.next() }; total = 0f },
                            onDragCancel = { total = 0f },
                        ) { _, dx -> total += dx }
                    })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                // Tap the title for its album, the artist for the artist page (Musicolet 5.1)
                Text(t?.title ?: "Nothing playing", color = fg, style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(enabled = t != null && t.album.isNotEmpty()) {
                        t?.let { vm.open(Screen.Detail(ListKind.ALBUM, MainViewModel.albumKey(it), it.album)) }
                    })
                Text(t?.artist?.ifEmpty { "Unknown artist" } ?: "", color = muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(enabled = t != null && t.artist.isNotEmpty()) {
                        t?.let { val a = MainViewModel.splitArtists(it.artist).first(); vm.open(Screen.Detail(ListKind.ARTIST, a, a)) }
                    })
            }
            if (!settings.playerSecondaryBar) CircleIconButton(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favourite", chip, fg, 40.dp) {
                t?.let { vm.toggleFavourite(listOf(it.key), !fav) }
            }
        }
        Spacer(Modifier.height(if (compact) 2.dp else 8.dp))
        val dur = s.durationMs.coerceAtLeast(1)
        PlayerSeekBar(
            fraction = s.positionMs / dur.toFloat(), wavy = settings.wavySeekBar, playing = s.isPlaying, color = fg,
            onScrub = { dragging = it }, onSeek = { vm.engine.seekTo((it * dur).toLong()) },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(formatTime(dragging?.let { (it * dur).toLong() } ?: s.positionMs), color = muted, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.weight(1f))
            Text(listOfNotNull(t?.mimeType?.substringAfter('/')?.uppercase(), formatSpeed(s.speed), if (vm.engine.abRepeat != null) "A-B" else null).joinToString(" · "),
                Modifier.clip(CircleShape).background(chip).clickable { if (vm.engine.abRepeat != null) vm.engine.clearAbRepeat() else speed = true }.padding(horizontal = 8.dp, vertical = 2.dp),
                color = muted, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.weight(1f))
            Text(formatTime(s.durationMs), color = muted, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(if (compact) 6.dp else 14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton(Icons.Rounded.SkipPrevious, "Previous (hold: rewind)", pc.accent, pc.onAccent, Modifier.weight(1f), onLong = { vm.engine.rewind() }, height = if (compact) 46.dp else 58.dp) { buzz(); vm.engine.previous() }
            BigButton(if (s.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play/pause", pc.play, pc.onPlay, Modifier.weight(1.3f),
                RoundedCornerShape(20.dp), 28.dp, height = if (compact) 46.dp else 58.dp) { buzz(); vm.engine.togglePlay() }
            BigButton(Icons.Rounded.SkipNext, "Next (hold: forward)", pc.accent, pc.onAccent, Modifier.weight(1f), onLong = { vm.engine.forward() }, height = if (compact) 46.dp else 58.dp) { buzz(); vm.engine.next() }
        }
        Spacer(Modifier.height(if (compact) 6.dp else 12.dp))
        if (settings.playerSecondaryBar) Row(Modifier.fillMaxWidth().clip(CircleShape).background(chip).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            @Composable fun Seg(icon: ImageVector, desc: String, on: Boolean, onLong: (() -> Unit)? = null, click: () -> Unit) {
                Box(Modifier.weight(1f).height(if (compact) 32.dp else 40.dp).clip(RoundedCornerShape(if (on) 14.dp else 20.dp)).background(if (on) fg.copy(alpha = 0.22f) else Color.Transparent).combinedClickable(onClick = click, onLongClick = onLong),
                    contentAlignment = Alignment.Center) { Icon(icon, desc, tint = fg, modifier = Modifier.size(20.dp)) }
            }
            if (showFfRw) Seg(Icons.Rounded.FastRewind, "Rewind ${settings.seekBackMs / 1000} s (hold to change)", false, { askSkip(false) }) { vm.engine.rewind() }
            Seg(Icons.Rounded.Shuffle, "Shuffle", s.shuffled) { vm.engine.toggleShuffle() }
            Seg(if (s.repeat == RepeatSetting.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, "Repeat: ${s.repeat}", s.repeat != RepeatSetting.OFF) {
                if (settings.repeatUi == app.luma.music.data.ControlsUi.ADVANCED) repeatMenu = true else vm.engine.cycleRepeat()
            }
            Seg(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favourite", fav) { t?.let { vm.toggleFavourite(listOf(it.key), !fav) } }
            if (showFfRw) Seg(Icons.Rounded.FastForward, "Forward ${settings.seekForwardMs / 1000} s (hold to change)", false, { askSkip(true) }) { vm.engine.forward() }
            Seg(Icons.Rounded.MoreVert, "More", false) { menu = true }
        }
        if (settings.nowPlayingVolumeSlider && !compact) VolumeRow(fg, muted, chip)
        if (s.sleepEndsAt > 0 || s.sleepSongsLeft > 0 || s.stopAfterCurrent) {
            Text(
                when {
                    s.sleepEndsAt > 0 -> "Sleep at ${java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(s.sleepEndsAt))}"
                    s.sleepSongsLeft > 0 -> "Stops after ${s.sleepSongsLeft} more songs"
                    else -> "Stops after this song"
                }, Modifier.fillMaxWidth().padding(top = 6.dp), color = muted, style = MaterialTheme.typography.labelSmall,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
    }

    skipFor?.let { forward ->
        val cur = ((if (forward) settings.seekForwardMs else settings.seekBackMs) / 1000).toInt()
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { skipFor = null },
            title = { Text(if (forward) "Fast-forward jumps" else "Rewind jumps") },
            text = {
                LazyColumn {
                    items(skipSecs) { sec ->
                        Row(Modifier.fillMaxWidth().clickable {
                            vm.updateSettings { if (forward) it.copy(seekForwardMs = sec * 1000L) else it.copy(seekBackMs = sec * 1000L) }
                            skipFor = null
                        }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.RadioButton(sec == cur, null)
                            Text(if (sec % 60 == 0) "${sec / 60} min" else "$sec s", Modifier.padding(start = 12.dp))
                        }
                    }
                }
            },
            confirmButton = { androidx.compose.material3.TextButton({ skipFor = null }) { Text("Close") } },
        )
    }
    if (repeatMenu) ActionSheet("Repeat", qName, t?.artUri(), listOf(
        MenuAction((if (s.repeat == RepeatSetting.QUEUE) "✓ " else "") + "Repeat queue", Icons.Rounded.Repeat) { vm.engine.setRepeat(RepeatSetting.QUEUE) },
        MenuAction((if (s.repeat == RepeatSetting.ONE) "✓ " else "") + "Repeat this song", Icons.Rounded.RepeatOne) { vm.engine.setRepeat(RepeatSetting.ONE) },
        MenuAction((if (s.repeat == RepeatSetting.OFF) "✓ " else "") + "Don't repeat (stop at end of queue)", Icons.Rounded.StopCircle) { vm.engine.setRepeat(RepeatSetting.OFF) },
        MenuAction((if (s.stopAfterCurrent) "✓ " else "") + "Load the next song and pause", Icons.Rounded.Pause) { vm.engine.setStopAfterCurrent(!s.stopAfterCurrent) },
        MenuAction((if (settings.pauseAfterEachSong) "✓ " else "") + "Pause after every song", Icons.Rounded.Pause) { vm.updateSettings { it.copy(pauseAfterEachSong = !it.pauseAfterEachSong) } },
        MenuAction((if (s.stopAfterCurrent) "✓ " else "") + "Stop after this song", Icons.Rounded.StopCircle) { vm.engine.setStopAfterCurrent(!s.stopAfterCurrent) },
        MenuAction("A-B repeat: set A here", Icons.Rounded.Repeat) { vm.abStart = vm.engine.player.currentPosition; vm.message = "A set at ${formatTime(vm.abStart)}. Open again to set B." },
        MenuAction("A-B repeat: set B here and start", Icons.Rounded.Repeat) {
            val a = vm.abStart; val b = vm.engine.player.currentPosition
            if (b > a + 500) vm.engine.setAbRepeat(a, b) else vm.message = "Set A first, earlier in the song"
        },
        MenuAction("Stop A-B repeat", Icons.Rounded.Close) { vm.engine.clearAbRepeat() },
    )) { repeatMenu = false }
    if (menu && t != null) ActionSheet(t.title, t.artist, t.artUri(), songActions(vm, listOf(t), fav, context, { pick = true }, extra = listOf(
        MenuAction("Playback speed and pitch", Icons.Rounded.Speed) { speed = true },
        MenuAction((if (vm.engine.skipSilenceForCurrent()) "✓ " else "") + "Skip silence in this audio file only", Icons.Rounded.Speed) { vm.engine.toggleSkipSilenceForCurrent() },
        MenuAction("Sleep timer", Icons.Rounded.Bedtime) { sleep = true },
        MenuAction("Equaliser", Icons.Rounded.Equalizer) { vm.playerOpen = false; vm.open(Screen.Equalizer) },
        MenuAction("Save queue as playlist", Icons.AutoMirrored.Rounded.PlaylistAdd) { vm.queueToPlaylist(qName) },
        MenuAction("Share Now Playing picture", Icons.Rounded.Share) { shareNowPlaying(context, t) },
    ), nowPlaying = true)) { menu = false }
    if (pick && t != null) PlaylistPicker(vm, listOf(t)) { pick = false }
    if (sleep) SleepDialog(vm, settings.sleepLastMinutes) { sleep = false }
    if (speed) SpeedDialog(vm, s.speed, s.pitch) { speed = false }
}

fun formatSpeed(sp: Float): String = (if (sp == sp.toInt().toFloat()) "${sp.toInt()}" else "%.4f".format(sp).trimEnd('0').trimEnd('.')) + "×"

@Composable
private fun SleepDialog(vm: MainViewModel, last: Int, onDismiss: () -> Unit) {
    var minutes by remember { mutableFloatStateOf(last.toFloat()) }
    var songs by remember { mutableFloatStateOf(1f) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Sleep timer") }, text = {
        Column {
            if (settings.recentSleepMinutes.isNotEmpty()) {
                Text("Recent", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                    settings.recentSleepMinutes.forEach { m ->
                        androidx.compose.material3.AssistChip(onClick = { vm.engine.startSleepTimer(m); onDismiss() }, label = { Text("$m min") })
                    }
                }
            }
            Text("After ${minutes.toInt()} minutes", style = MaterialTheme.typography.titleSmall)
            Slider(minutes, { minutes = it }, valueRange = 1f..180f)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(15, 30, 45, 60).forEach { m -> TextButton({ minutes = m.toFloat() }, Modifier.weight(1f)) { Text("$m") } }
            }
            TextButton({ vm.engine.startSleepTimer(minutes.toInt()); onDismiss() }, Modifier.fillMaxWidth()) { Text("Start timer") }
            Text("Or after ${songs.toInt()} songs", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            Slider(songs, { songs = it }, valueRange = 1f..20f, steps = 18)
            TextButton({ vm.engine.startSleepAfterSongs(songs.toInt()); onDismiss() }, Modifier.fillMaxWidth()) { Text("Stop after ${songs.toInt()} songs") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Fade out", Modifier.weight(1f)); Switch(settings.sleepFadeOut, { v -> vm.updateSettings { it.copy(sleepFadeOut = v) } })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Let the last song finish", Modifier.weight(1f)); Switch(settings.sleepFinishLastSong, { v -> vm.updateSettings { it.copy(sleepFinishLastSong = v) } })
            }
        }
    }, confirmButton = { TextButton(onDismiss) { Text("Close") } },
        dismissButton = { TextButton({ vm.engine.cancelSleepTimer(); vm.engine.setStopAfterCurrent(false); onDismiss() }) { Text("Cancel timer") } })
}

@Composable
private fun SpeedDialog(vm: MainViewModel, speed0: Float, pitch0: Float, onDismiss: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val advanced = settings.speedUi == app.luma.music.data.ControlsUi.ADVANCED
    var speed by remember { mutableFloatStateOf(speed0) }
    var pitch by remember { mutableFloatStateOf(pitch0) }
    var speedText by remember { mutableStateOf("%.4f".format(speed0)) }
    var pitchText by remember { mutableStateOf("%.4f".format(pitch0)) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Speed and pitch") }, text = {
        Column {
            if (advanced) {
                // Musicolet 6.9: precise to 4 decimal places
                OutlinedTextField(speedText, { v -> speedText = v; v.toFloatOrNull()?.let { speed = it.coerceIn(0.1f, 4f) } }, label = { Text("Speed (0.1–4)") }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                Slider(speed, { speed = it; speedText = "%.4f".format(it) }, valueRange = 0.25f..3f)
                OutlinedTextField(pitchText, { v -> pitchText = v; v.toFloatOrNull()?.let { pitch = it.coerceIn(0.25f, 4f) } }, label = { Text("Pitch (0.25–4)") }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                Slider(pitch, { pitch = it; pitchText = "%.4f".format(it) }, valueRange = 0.5f..2f)
                TextButton({ speed = 1f; pitch = 1f; speedText = "1.0000"; pitchText = "1.0000" }) { Text("Reset to 1×") }
            } else {
                Text("Speed ${formatSpeed(speed)}")
                Row { listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { v -> TextButton({ speed = v }, Modifier.weight(1f)) { Text(formatSpeed(v)) } } }
                Text("More precise control: Settings → Playback → Speed control", style = MaterialTheme.typography.bodySmall)
            }
        }
    }, confirmButton = {
        Column(horizontalAlignment = Alignment.End) {
            TextButton({ vm.engine.setTrackSpeed(speed, pitch); onDismiss() }) { Text("This song only") }
            TextButton({ vm.engine.setTrackSpeed(0f, 0f); vm.updateSettings { it.copy(speed = speed, pitch = pitch) }; onDismiss() }) { Text("All songs") }
        }
    }, dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookmarksSheet(vm: MainViewModel, onDismiss: () -> Unit) {
    val marks by vm.bookmarks.collectAsStateWithLifecycle()
    var text by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Text("Bookmarks and notes", style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(text, { text = it }, Modifier.weight(1f), placeholder = { Text("Note (optional)") }, singleLine = true)
                IconButton({ vm.addBookmark(text); text = "" }) { Icon(Icons.Rounded.Bookmark, "Add bookmark here") }
            }
            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                items(marks, key = { it.id }) { b ->
                    Row(Modifier.fillMaxWidth().clickable { vm.engine.seekTo(b.positionMs) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(formatTime(b.positionMs), Modifier.width(64.dp), color = MaterialTheme.colorScheme.primary)
                        Text(b.text, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        IconButton({ vm.deleteBookmark(b.id) }) { Icon(Icons.Rounded.Delete, "Delete") }
                    }
                }
            }
            if (marks.isEmpty()) Text("No bookmarks in this song yet.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
        }
    }
}

/** Optional volume slider on Now Playing (Musicolet 5.9); follows the phone's media volume both ways. */
@Composable
private fun VolumeRow(fg: Color, muted: Color, chip: Color) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val am = remember { ctx.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager }
    val max = remember { am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var vol by remember { mutableStateOf(am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)) }
    var touching by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) { if (!touching) vol = am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC); kotlinx.coroutines.delay(500) }
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.VolumeDown, "Volume", tint = muted, modifier = Modifier.size(20.dp))
        androidx.compose.material3.Slider(vol.toFloat(), { v ->
            touching = true; vol = v.toInt(); am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, v.toInt(), 0)
        }, Modifier.weight(1f).padding(horizontal = 6.dp), valueRange = 0f..max.toFloat(), steps = (max - 1).coerceAtLeast(0),
            onValueChangeFinished = { touching = false },
            colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = fg, activeTrackColor = fg, inactiveTrackColor = chip,
                activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent))
        Icon(Icons.Rounded.VolumeUp, null, tint = muted, modifier = Modifier.size(20.dp))
    }
}
