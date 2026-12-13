package app.luma.music.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.FilterChip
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
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.foundation.border
import androidx.compose.ui.unit.sp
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.luma.music.data.RepeatSetting
import app.luma.music.playback.art
import app.luma.music.playback.artUri
import app.luma.music.ui.theme.PlayerColors
import app.luma.music.ui.theme.rememberPlayerColors

/** Decode size of the big Now Playing artwork (same every time, so it comes straight from memory). */
const val PLAYER_ART_PX = 1024

@Composable
fun MiniPlayer(vm: MainViewModel, modifier: Modifier = Modifier) {
    val s by vm.engine.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val view = androidx.compose.ui.platform.LocalView.current
    val t = s.track ?: return
    val pc = rememberPlayerColors(t.art(), settings.artworkTintedPlayer)
    // Get the big player artwork (and the blurred background) ready in memory as soon as the song changes,
    // so opening Now Playing shows them straight away.
    val prefetchCtx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(t.key, settings.playerBackground, settings.playerBlurDp) {
        val loader = coil.Coil.imageLoader(prefetchCtx)
        loader.enqueue(coil.request.ImageRequest.Builder(prefetchCtx).data(t.art()).size(PLAYER_ART_PX).build())
        if (settings.playerBackground == app.luma.music.data.PlayerBackground.BLURRED_ARTWORK)
            loader.enqueue(coil.request.ImageRequest.Builder(prefetchCtx).data(t.art()).size(360).allowHardware(false)
                .transformations(BlurTransformation(settings.playerBlurDp)).build())
    }
    // Swipe left / right to change song, swipe up to open Now Playing
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    var dx by remember { mutableFloatStateOf(0f) }
    var dy by remember { mutableFloatStateOf(0f) }
    val slide by androidx.compose.animation.core.animateFloatAsState(dx, label = "miniSlide")
    val limit = with(androidx.compose.ui.platform.LocalDensity.current) { 64.dp.toPx() }
    Surface(
        onClick = { vm.playerOpen = true }, shape = RoundedCornerShape(18.dp), color = pc.background,
        modifier = modifier.fillMaxWidth().height(56.dp).pointerInput(rtl) {
            detectDragGestures(
                onDragStart = { dx = 0f; dy = 0f },
                onDragCancel = { dx = 0f; dy = 0f },
                onDragEnd = {
                    val forward = if (rtl) dx > 0 else dx < 0
                    when {
                        -dy > limit && -dy > kotlin.math.abs(dx) -> vm.playerOpen = true
                        kotlin.math.abs(dx) > limit -> { miniBuzz(view, vm); if (forward) vm.engine.next() else vm.engine.previous() }
                    }
                    dx = 0f; dy = 0f
                },
            ) { change, drag -> change.consume(); dx += drag.x; dy += drag.y }
        },
    ) {
        Box(Modifier.graphicsLayer { translationX = slide * 0.5f; alpha = 1f - (kotlin.math.abs(slide) / (limit * 4)).coerceIn(0f, 0.5f) }) {
            Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Artwork(t.art(), size = 40.dp, shape = CircleShape)
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(t.title, color = pc.onBackground, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t.artist.ifEmpty { "Unknown artist" }, color = pc.onBackgroundMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                CircleIconButton(if (s.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play/pause",
                    container = pc.onBackground, tint = pc.background, size = 40.dp) { miniBuzz(view, vm); vm.engine.togglePlay() }
                LabeledIconButton(Icons.Rounded.SkipNext, "Next", pc.onBackground, size = 40.dp) { miniBuzz(view, vm); vm.engine.next() }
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
fun NowPlayingScreen(
    vm: MainViewModel,
    /** Swiping up on the player drags the queues page up with the finger: each move, then the release. */
    onSheetDrag: (Float) -> Unit = {},
    onSheetRelease: () -> Unit = {},
) {
    val sheetDrag by androidx.compose.runtime.rememberUpdatedState(onSheetDrag)
    val sheetRelease by androidx.compose.runtime.rememberUpdatedState(onSheetRelease)
    val s by vm.engine.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val queues by vm.queues.collectAsStateWithLifecycle()
    val rows by vm.library.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val t = s.track
    val pc: PlayerColors = rememberPlayerColors(t?.art(), settings.artworkTintedPlayer)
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
    var artTapMenu by remember { mutableStateOf(false) }
    // Hold a skip button to choose how far it jumps.
    var skipFor by remember { mutableStateOf<Boolean?>(null) }
    fun askSkip(forward: Boolean) { skipFor = forward }
    // Short or small screens (e.g. 3-inch devices): tighter spacing and smaller buttons so nothing overlaps.
    val screenH = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    val compact = screenH < 620
    val lipH = if (compact) 34.dp else 40.dp
    val queueKeys by vm.engine.queueKeys.collectAsStateWithLifecycle()
    val bgMode = if (vm.lowPower && settings.playerBackground == app.luma.music.data.PlayerBackground.BLURRED_ARTWORK) app.luma.music.data.PlayerBackground.PLAIN else settings.playerBackground
    val fg = if (bgMode == app.luma.music.data.PlayerBackground.PLAIN) MaterialTheme.colorScheme.onSurface else pc.onBackground
    val muted = if (bgMode == app.luma.music.data.PlayerBackground.PLAIN) MaterialTheme.colorScheme.onSurfaceVariant else pc.onBackgroundMuted
    val chip = if (bgMode == app.luma.music.data.PlayerBackground.PLAIN) MaterialTheme.colorScheme.surfaceVariant else pc.container
    val artShape = when (settings.playerArtShape) { app.luma.music.data.ArtShape.ROUNDED -> RoundedCornerShape(22.dp); app.luma.music.data.ArtShape.SQUARE -> RoundedCornerShape(4.dp); app.luma.music.data.ArtShape.CIRCLE -> CircleShape }
    val showFfRw = when (settings.ffRwButtons) {
        app.luma.music.data.FfRwButtons.NEVER -> false
        // 0.6: only on songs longer than the time in Settings → Now Playing → Skip buttons
        else -> s.durationMs >= settings.longAudioMinutes * 60_000L
    }

    // Swipe down: the player follows your finger, and is gone the moment you let go past the line
    // (The touch handling sits outside the moving layer, so the finger and the player stay in step.)
    var dragY by remember { mutableFloatStateOf(0f) }
    val dragScope = rememberCoroutineScope()
    val closeAt = with(androidx.compose.ui.platform.LocalDensity.current) { 110.dp.toPx() }
    Box(Modifier.fillMaxSize()
        .pointerInput(settings.swipeDownClosesPlayer) {
            // Swipe up anywhere on the player: the queues page comes up under your finger.
            // Swipe down closes the player (when that's switched on).
            var mode = 0   // 0 not decided yet, 1 queues page, 2 player
            detectVerticalDragGestures(
                onDragStart = { mode = 0 },
                onDragEnd = {
                    if (mode == 1) sheetRelease()
                    else if (dragY > closeAt) { vm.playerClosedBySwipe = true; vm.playerOpen = false }
                    else dragScope.launch { androidx.compose.animation.core.animate(dragY, 0f, animationSpec = androidx.compose.animation.core.tween(150)) { v, _ -> dragY = v } }
                },
                onDragCancel = { if (mode == 1) sheetRelease() else dragY = 0f },
            ) { change, dy ->
                change.consume()
                if (mode == 0) mode = if (dy < 0f && dragY == 0f) 1 else 2
                if (mode == 1) sheetDrag(dy)
                else if (settings.swipeDownClosesPlayer) dragY = (dragY + dy).coerceAtLeast(0f)
            }
        }
        .graphicsLayer { translationY = dragY }
        .background(if (bgMode == app.luma.music.data.PlayerBackground.PLAIN) MaterialTheme.colorScheme.surface else pc.background)) {
        // Blurred artwork background (Musicolet 6.11): centre-cropped, blurred, dimmed
        if (bgMode == app.luma.music.data.PlayerBackground.BLURRED_ARTWORK && t != null) {
            coil.compose.AsyncImage(
                coil.request.ImageRequest.Builder(context).data(t.art()).size(360).allowHardware(false)
                    .transformations(BlurTransformation(settings.playerBlurDp)).build(),
                null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = settings.playerBlurDim)))
        }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(start = if (compact) 10.dp else 18.dp, end = if (compact) 10.dp else 18.dp, bottom = lipH + 6.dp),
    ) {
        // Top: close, where it's playing from (tap for queues), more
        Row(Modifier.fillMaxWidth().padding(vertical = if (compact) 2.dp else 6.dp), verticalAlignment = Alignment.CenterVertically) {
            LabeledIconButton(Icons.Rounded.KeyboardArrowDown, "Close", fg, iconSize = 28.dp) { vm.playerOpen = false }
            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { vm.showQueues = true }.padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tr("PLAYING FROM"), color = muted, style = MaterialTheme.typography.labelSmall, letterSpacing = 0.8.sp)
                Text("$qName · ${s.index + 1}/${s.count}", color = fg, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            LabeledIconButton(Icons.Rounded.MoreVert, "More options", fg) { menu = true }
        }
        if (t != null) OneTimeTip(vm, listOfNotNull(
            "art_hold" to "Hold the artwork to see it full size. Swipe up for your queues",
            if (showFfRw) "skip_hold" to "Hold −10 or +10 to change how far they jump, or turn them off" else null,
        ))
        if (zoomArt && t != null) ArtZoomDialog(t) { zoomArt = false }
        if (showLyrics) {
            LyricsPanel(vm, fg, muted, Modifier.weight(1f).fillMaxWidth())
        } else {
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = if (compact) 4.dp else 12.dp), contentAlignment = Alignment.Center) {
                val side = minOf(maxWidth, maxHeight)
                Artwork(t?.art(), size = side, shape = artShape, requestPx = PLAYER_ART_PX, modifier = Modifier
                    .combinedClickable(enabled = t != null, onClick = {
                        when (settings.artTapAction) {
                            1 -> { buzz(); vm.engine.togglePlay() }
                            2 -> { zoomArt = true }
                            3 -> { t?.let { vm.editTags(listOf(it.key)) } }
                            else -> {}
                        }
                    }, onLongClick = { buzz(); zoomArt = true })   // (the "when I tap the artwork" chooser was removed in 0.5)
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
        // Title and artist (tap for the album / artist), favourite beside them
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t?.title ?: tr("Nothing playing"), color = fg, style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(enabled = t != null && t.album.isNotEmpty()) {
                        t?.let { vm.open(Screen.Detail(ListKind.ALBUM, MainViewModel.albumKey(it), it.album)) }
                    })
                // Nothing playing: the line under the title offers to shuffle everything
                Text(t?.artist?.ifEmpty { tr("Unknown artist") } ?: tr("Tap here to shuffle all your songs"), color = if (t == null) pc.play else muted,
                    style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(enabled = t == null || t.artist.isNotEmpty()) {
                        if (t == null) vm.shuffleAll()
                        else { val a = MainViewModel.splitArtists(t.artist).first(); vm.open(Screen.Detail(ListKind.ARTIST, a, a)) }
                    })
            }
            CircleIconButton(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (fav) "Remove from favourites" else "Add to favourites",
                chip, if (fav) pc.play else fg, if (compact) 40.dp else 48.dp) {
                buzz(); t?.let { vm.toggleFavourite(listOf(it.key), !fav) }
            }
        }
        Spacer(Modifier.height(if (compact) 2.dp else 10.dp))
        val dur = s.durationMs.coerceAtLeast(1)
        PlayerSeekBar(
            fraction = s.positionMs / dur.toFloat(), wavy = settings.wavySeekBar, playing = s.isPlaying, color = fg, dragOnly = settings.seekDragOnly,
            onScrub = { dragging = it }, onSeek = { vm.engine.seekTo((it * dur).toLong()) },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(formatTime(dragging?.let { (it * dur).toLong() } ?: s.positionMs), color = muted, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.weight(1f))
            // Speed pill: tap to change speed (A-B shows here too while it's on; tap to stop it)
            Text(listOfNotNull(formatSpeed(s.speed), if (vm.engine.abRepeat != null) "A-B" else null).joinToString(" · "),
                Modifier.clip(CircleShape).background(chip).clickable { if (vm.engine.abRepeat != null) vm.engine.clearAbRepeat() else speed = true }
                    .padding(horizontal = 12.dp, vertical = 3.dp),
                color = fg, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.weight(1f))
            Text(formatTime(s.durationMs), color = muted, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(if (compact) 6.dp else 14.dp))
        // Controls: −10 · previous · play/pause · next · +10 (skip buttons: hold to change or turn off)
        val bh = if (compact) 48.dp else 60.dp
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showFfRw) SkipCircle(false, (settings.seekBackMs / 1000).toInt(), fg, muted, if (compact) 40.dp else 46.dp, { buzz(); askSkip(false) }) { buzz(); vm.engine.rewind() }
            BigButton(Icons.Rounded.SkipPrevious, if (settings.holdToSeek) "Previous (hold: rewind)" else "Previous", pc.accent, pc.onAccent, Modifier.weight(1f),
                RoundedCornerShape(20.dp), 26.dp, onLong = if (settings.holdToSeek) ({ vm.engine.rewind() }) else null, height = bh) { buzz(); vm.engine.previous() }
            BigButton(if (s.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (s.isPlaying) "Pause" else "Play", pc.play, pc.onPlay, Modifier.weight(1.6f),
                CircleShape, 34.dp, height = bh + 10.dp) { buzz(); vm.engine.togglePlay() }
            BigButton(Icons.Rounded.SkipNext, if (settings.holdToSeek) "Next (hold: fast-forward)" else "Next", pc.accent, pc.onAccent, Modifier.weight(1f),
                RoundedCornerShape(20.dp), 26.dp, onLong = if (settings.holdToSeek) ({ vm.engine.forward() }) else null, height = bh) { buzz(); vm.engine.next() }
            if (showFfRw) SkipCircle(true, (settings.seekForwardMs / 1000).toInt(), fg, muted, if (compact) 40.dp else 46.dp, { buzz(); askSkip(true) }) { buzz(); vm.engine.forward() }
        }
        // One quiet row: shuffle, repeat, lyrics, queue
        if (settings.playerSecondaryBar) {
            Spacer(Modifier.height(if (compact) 6.dp else 18.dp))
            Row(Modifier.fillMaxWidth().clip(CircleShape).background(chip).padding(horizontal = 6.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                @Composable fun Quiet(icon: ImageVector, desc: String, on: Boolean, onLong: (() -> Unit)? = null, click: () -> Unit) {
                    Box(Modifier.size(if (compact) 40.dp else 48.dp).clip(CircleShape).background(if (on) fg.copy(alpha = 0.16f) else Color.Transparent)
                        .combinedClickable(onClick = click, onLongClick = onLong), contentAlignment = Alignment.Center) {
                        Icon(icon, desc, tint = if (on) pc.play else muted, modifier = Modifier.size(24.dp))
                    }
                }
                Quiet(Icons.Rounded.Shuffle, if (s.shuffled) "Shuffle on" else "Shuffle off", s.shuffled) { buzz(); vm.engine.toggleShuffle() }
                Quiet(if (s.repeat == RepeatSetting.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, "Repeat: ${s.repeat}", s.repeat != RepeatSetting.OFF, { repeatMenu = true }) {
                    buzz(); if (settings.repeatUi == app.luma.music.data.ControlsUi.ADVANCED) repeatMenu = true else vm.engine.cycleRepeat()
                }
                Quiet(Icons.Rounded.Lyrics, if (showLyrics) "Show artwork" else tr("Lyrics"), showLyrics) { showLyrics = !showLyrics }
            }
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
    // The queue lip: a bar along the very bottom of the screen showing what's next. Swipe up (anywhere on the
    // player) or tap it and the queues slide up over the player.
    val nextKey = queueKeys.getOrNull(s.index + 1)
    val next = remember(nextKey, rows) { nextKey?.let { k -> rows.firstOrNull { it.track.key == k }?.track } }
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
        .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(chip)
        .clickable { vm.showQueues = true }
        .navigationBarsPadding().height(lipH), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.padding(top = 7.dp).size(width = 36.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(muted.copy(alpha = 0.6f)))
        Text(next?.let { tr("Up next") + " · " + it.title + (if (it.artist.isNotBlank()) " — " + it.artist else "") } ?: tr("Queues"),
            Modifier.padding(start = 20.dp, end = 20.dp, top = 5.dp), color = muted, style = MaterialTheme.typography.labelMedium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    }

    if (artTapMenu) {
        val opts = listOf("Do nothing", "Play / pause", "Show it full size", "Change the artwork")
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { artTapMenu = false },
            title = { Text("When I tap the artwork…") },
            text = {
                Column {
                    opts.forEachIndexed { i, label ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                            vm.updateSettings { it.copy(artTapAction = i) }; artTapMenu = false
                        }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.RadioButton(settings.artTapAction == i, null)
                            Text(label, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = { androidx.compose.material3.TextButton({ artTapMenu = false }) { Text("Close") } },
        )
    }

    skipFor?.let { forward ->
        // Hold a skip button: slide to set how far it jumps, or turn the skip buttons off
        val steps = listOf(5, 10, 15, 20, 30, 45, 60, 90, 120, 300)
        val cur = ((if (forward) settings.seekForwardMs else settings.seekBackMs) / 1000).toInt()
        var pos by remember(forward) { mutableStateOf(steps.indexOfFirst { it >= cur }.let { if (it < 0) steps.lastIndex else it }.toFloat()) }
        val secs = steps[pos.toInt().coerceIn(0, steps.lastIndex)]
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { skipFor = null },
            title = { Text(if (forward) "Skip forward" else "Skip back") },
            text = {
                Column {
                    Text(if (secs % 60 == 0) "${secs / 60} min" else "$secs seconds", Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.headlineMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    StepSlider(pos, { pos = it }, 0f..steps.lastIndex.toFloat(), 1f, "jump")
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Show skip buttons", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        androidx.compose.material3.Switch(settings.ffRwButtons != app.luma.music.data.FfRwButtons.NEVER, { on ->
                            vm.updateSettings { it.copy(ffRwButtons = if (on) app.luma.music.data.FfRwButtons.LONG_AUDIO_ONLY else app.luma.music.data.FfRwButtons.NEVER) }
                            if (!on) skipFor = null
                        })
                    }
                }
            },
            confirmButton = { androidx.compose.material3.TextButton({
                vm.updateSettings { if (forward) it.copy(seekForwardMs = secs * 1000L) else it.copy(seekBackMs = secs * 1000L) }; skipFor = null
            }) { Text("Done") } },
            dismissButton = { androidx.compose.material3.TextButton({ skipFor = null }) { Text("Cancel") } },
        )
    }
    if (repeatMenu) ActionSheet("Repeat", qName, t?.art(), listOf(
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
    if (menu && t != null) ActionSheet(t.title, t.artist, t.art(), songActions(vm, listOf(t), fav, context, { pick = true }, extra = (if (settings.developerMode) listOf(
        // Developer mode only
        MenuAction("Skip buttons", Icons.Rounded.FastForward) { skipFor = true },
        MenuAction("Home", Icons.Rounded.Home) { vm.selectTab(Tab.HOME) },
        MenuAction((if (vm.engine.skipSilenceForCurrent()) "✓ " else "") + "Skip silence in this audio file only", Icons.Rounded.Speed) { vm.engine.toggleSkipSilenceForCurrent() },
    ) else emptyList<MenuAction>()) + listOf(
        MenuAction("Sleep timer", Icons.Rounded.Bedtime) { sleep = true },
        MenuAction("Equaliser", Icons.Rounded.Equalizer) { vm.playerOpen = false; vm.open(Screen.Equalizer) },
    ) + (if (settings.developerMode && settings.saveQueueInMenu) listOf(
        MenuAction("Save queue as playlist", Icons.AutoMirrored.Rounded.PlaylistAdd) { vm.queueToPlaylist(qName) },
    ) else emptyList()), nowPlaying = true)) { menu = false }
    if (pick && t != null) PlaylistPicker(vm, listOf(t)) { pick = false }
    if (sleep) SleepDialog(vm, settings.sleepLastMinutes) { sleep = false }
    if (speed) SpeedDialog(vm, s.speed, s.pitch) { speed = false }
}

fun formatSpeed(sp: Float): String = (if (sp == sp.toInt().toFloat()) "${sp.toInt()}" else "%.4f".format(sp).trimEnd('0').trimEnd('.')) + "×"

/** The sleep timer's times, in order. */
private val SLEEP_TIMES = listOf(15, 30, 60)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SleepDialog(vm: MainViewModel, last: Int, onDismiss: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val st by vm.engine.state.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme
    // First choose how it ends: after a time, or after a number of songs
    var bySongs by remember { mutableStateOf(false) }
    // Times: 15 min, 30 min or 1 hour
    var minutes by remember { mutableFloatStateOf((if (last in SLEEP_TIMES) last else 30).toFloat()) }
    var songs by remember { mutableFloatStateOf(1f) }
    val active = st.sleepEndsAt > 0 || st.sleepSongsLeft > 0
    val timeFmt = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 22.dp).padding(bottom = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(cs.secondaryContainer), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Bedtime, null, tint = cs.onSecondaryContainer)
                }
                Text(tr("Sleep timer"), Modifier.padding(start = 14.dp), style = MaterialTheme.typography.headlineSmall)
            }
            // A timer that's already running
            if (active) {
                Surface(shape = RoundedCornerShape(20.dp), color = cs.primaryContainer, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                    Row(Modifier.padding(start = 18.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (st.sleepEndsAt > 0) "Stops at ${timeFmt.format(java.util.Date(st.sleepEndsAt))}"
                            else "Stops after ${st.sleepSongsLeft} more ${if (st.sleepSongsLeft == 1) "song" else "songs"}",
                            Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = cs.onPrimaryContainer)
                        TextButton({ vm.engine.cancelSleepTimer(); vm.engine.setStopAfterCurrent(false); onDismiss() }) { Text(tr("Turn off")) }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            androidx.compose.material3.SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(!bySongs, { bySongs = false }, androidx.compose.material3.SegmentedButtonDefaults.itemShape(0, 2),
                    icon = {}) { Text(tr("After a time")) }
                SegmentedButton(bySongs, { bySongs = true }, androidx.compose.material3.SegmentedButtonDefaults.itemShape(1, 2),
                    icon = {}) { Text(tr("After songs")) }
            }
            Spacer(Modifier.height(22.dp))
            // Big readout in a soft pill
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                val big = if (bySongs) "${songs.toInt()} ${if (songs.toInt() == 1) "song" else "songs"}"
                    else minutes.toInt().let { m -> if (m >= 60) "${m / 60} h${if (m % 60 > 0) " ${m % 60} min" else ""}" else "$m min" }
                Text(big, Modifier.clip(CircleShape).background(cs.secondaryContainer).padding(horizontal = 26.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.displaySmall, color = cs.onSecondaryContainer)
                Text(if (bySongs) (if (songs.toInt() == 1) "When this song ends" else "This song and ${songs.toInt() - 1} more")
                    else "Ends at ${timeFmt.format(java.util.Date(System.currentTimeMillis() + minutes.toInt() * 60_000L))}",
                    Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            }
            Spacer(Modifier.height(10.dp))
            if (bySongs) StepSlider(songs, { songs = it }, 1f..20f, 1f, "songs")
            else {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SLEEP_TIMES.forEach { m ->
                        val on = minutes.toInt() == m
                        Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(16.dp))
                            .background(if (on) cs.primary else cs.surfaceContainerHigh).clickable { minutes = m.toFloat() },
                            contentAlignment = Alignment.Center) {
                            Text(if (m >= 60) "1 h" else "$m min", style = MaterialTheme.typography.titleMedium, color = if (on) cs.onPrimary else cs.onSurface)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { vm.updateSettings { it.copy(sleepFadeOut = !it.sleepFadeOut) } }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Fade out"), style = MaterialTheme.typography.bodyLarge)
                    Text("Lower the volume gently at the end", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                Switch(settings.sleepFadeOut, { v -> vm.updateSettings { it.copy(sleepFadeOut = v) } })
            }
            if (!bySongs) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { vm.updateSettings { it.copy(sleepFinishLastSong = !it.sleepFinishLastSong) } }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Let the last song finish"), style = MaterialTheme.typography.bodyLarge)
                    Text("Stop at the end of the song that's playing when time runs out", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                Switch(settings.sleepFinishLastSong, { v -> vm.updateSettings { it.copy(sleepFinishLastSong = v) } })
            }
            Spacer(Modifier.height(16.dp))
            androidx.compose.material3.Button({
                if (bySongs) vm.engine.startSleepAfterSongs(songs.toInt()) else vm.engine.startSleepTimer(minutes.toInt())
                onDismiss()
            }, Modifier.fillMaxWidth().height(56.dp)) {
                Text(tr(if (active) "Restart timer" else "Start timer"), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun SpeedDialog(vm: MainViewModel, speed0: Float, pitch0: Float, onDismiss: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val advanced = settings.speedUi == app.luma.music.data.ControlsUi.ADVANCED
    val cs = MaterialTheme.colorScheme
    var speed by remember { mutableFloatStateOf(speed0) }
    var pitch by remember { mutableFloatStateOf(pitch0) }
    var speedText by remember { mutableStateOf("%.4f".format(speed0)) }
    var pitchText by remember { mutableStateOf("%.4f".format(pitch0)) }
    var thisFileOnly by remember { mutableStateOf(false) }
    // Pitch follows the speed: the sound is just played faster/slower (like a record), with no time-stretching,
    // which is the clearest sound at speeds other than 1×
    var linked by remember { mutableStateOf(speed0 != 1f && kotlin.math.abs(pitch0 - speed0) < 0.001f) }
    AlertDialog(onDismissRequest = onDismiss, icon = { Icon(Icons.Rounded.Speed, null) }, title = { Text(tr("Playback speed")) }, text = {
        Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
            // Big readout in a soft pill, then the slider with − and +
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(formatSpeed(speed), Modifier.clip(CircleShape).background(cs.secondaryContainer).padding(horizontal = 22.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.headlineMedium, color = cs.onSecondaryContainer)
            }
            Spacer(Modifier.height(10.dp))
            StepSlider(speed, { speed = it; speedText = "%.4f".format(it); if (linked) { pitch = it; pitchText = "%.4f".format(it) } }, 0.25f..3f, 0.05f, "speed")
            // Pitch, under the speed
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Pitch"), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Text(formatSpeed(pitch), Modifier.clip(CircleShape).background(cs.surfaceContainerHigh).padding(horizontal = 12.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelLarge)
            }
            StepSlider(pitch, { pitch = it; pitchText = "%.4f".format(it); linked = false }, 0.5f..2f, 0.05f, "pitch")
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                linked = !linked; if (linked) { pitch = speed; pitchText = "%.4f".format(speed) }
            }, verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Checkbox(linked, { v -> linked = v; if (v) { pitch = speed; pitchText = "%.4f".format(speed) } })
                Column {
                    Text(tr("Pitch follows speed"), style = MaterialTheme.typography.bodyLarge)
                    Text(tr("Clearest sound when faster or slower, but voices go higher or lower"), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
            if (advanced) {
                // Musicolet 6.9: precise to 4 decimal places
                OutlinedTextField(speedText, { v -> speedText = v; v.toFloatOrNull()?.let { speed = it.coerceIn(0.1f, 4f) } }, Modifier.fillMaxWidth(),
                    label = { Text("Exact speed (0.1–4)") }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                OutlinedTextField(pitchText, { v -> pitchText = v; v.toFloatOrNull()?.let { pitch = it.coerceIn(0.25f, 4f); linked = false } }, Modifier.fillMaxWidth(),
                    label = { Text("Exact pitch (0.25–4)") }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).clickable { thisFileOnly = !thisFileOnly },
                verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Checkbox(thisFileOnly, { thisFileOnly = it })
                Text(tr("For this file only"), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }, confirmButton = {
        TextButton({
            if (thisFileOnly) vm.engine.setTrackSpeed(speed, pitch)
            else { vm.engine.setTrackSpeed(0f, 0f); vm.updateSettings { it.copy(speed = speed, pitch = pitch) } }
            onDismiss()
        }) { Text(tr("Apply")) }
    }, dismissButton = {
        Row {
            TextButton({ speed = 1f; pitch = 1f; speedText = "1.0000"; pitchText = "1.0000"; linked = false }) { Text(tr("Reset")) }
            TextButton(onDismiss) { Text(tr("Cancel")) }
        }
    })
}


/** Round −10 / +10 button beside the controls. Tap to jump, hold to change the length or turn it off. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SkipCircle(forward: Boolean, secs: Int, fg: Color, line: Color, size: Dp, onLong: () -> Unit, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).border(1.5.dp, line.copy(alpha = 0.6f), CircleShape).combinedClickable(onClick = onClick, onLongClick = onLong),
        contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(if (forward) Icons.Rounded.Forward10 else Icons.Rounded.Replay10, if (forward) "Forward $secs seconds (hold to change)" else "Back $secs seconds (hold to change)",
                tint = fg, modifier = Modifier.size(size * 0.5f))
            if (secs != 10) Text(if (secs % 60 == 0) "${secs / 60}m" else "$secs", color = fg, style = MaterialTheme.typography.labelSmall, fontSize = 9.sp)
        }
    }
}

/** Slider with − and + buttons on either side (each tap moves one [step]). */
@Composable
private fun StepSlider(value: Float, onChange: (Float) -> Unit, range: ClosedFloatingPointRange<Float>, step: Float, what: String) {
    fun snap(v: Float) = (kotlin.math.round(v / step) * step).coerceIn(range.start, range.endInclusive)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.FilledTonalIconButton({ onChange(snap(value - step)) }, enabled = value > range.start + 0.0001f) {
            Icon(Icons.Rounded.Remove, "Lower $what")
        }
        Slider(value, { onChange(snap(it)) }, Modifier.weight(1f).padding(horizontal = 6.dp), valueRange = range)
        androidx.compose.material3.FilledTonalIconButton({ onChange(snap(value + step)) }, enabled = value < range.endInclusive - 0.0001f) {
            Icon(Icons.Rounded.Add, "Raise $what")
        }
    }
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
