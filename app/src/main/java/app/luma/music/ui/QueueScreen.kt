package app.luma.music.ui

import androidx.compose.animation.togetherWith
import androidx.compose.ui.text.withStyle
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayCircle
import app.luma.music.ui.theme.rememberPlayerColors
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.luma.music.data.db.QueueEntity
import app.luma.music.data.db.TrackRow
import app.luma.music.playback.art
import app.luma.music.playback.artUri

@Composable
fun PlayingTab(vm: MainViewModel) {
    // Queues sweep in from the side, and sweep back out to Now Playing
    androidx.compose.animation.AnimatedContent(vm.showQueues, label = "queues", transitionSpec = {
        val spec = androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntOffset>(320, easing = androidx.compose.animation.core.FastOutSlowInEasing)
        val fade = androidx.compose.animation.core.tween<Float>(220)
        if (targetState) (androidx.compose.animation.slideInHorizontally(spec) { it } + androidx.compose.animation.fadeIn(fade)) togetherWith
            (androidx.compose.animation.slideOutHorizontally(spec) { -it / 3 } + androidx.compose.animation.fadeOut(fade))
        else (androidx.compose.animation.slideInHorizontally(spec) { -it / 3 } + androidx.compose.animation.fadeIn(fade)) togetherWith
            (androidx.compose.animation.slideOutHorizontally(spec) { it } + androidx.compose.animation.fadeOut(fade))
    }) { queues -> if (queues) QueuesView(vm) else NowPlayingScreen(vm) }
}

/**
 * Queues page: the queues as cards (drag the handle to reorder, ✕ to close, tap to open), and under them the
 * songs of the open queue. Opening a queue doesn't start it: its songs show faded until you tap one.
 * Colours follow the artwork, like Now Playing.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QueuesView(vm: MainViewModel) {
    val s by vm.engine.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val queues by vm.queues.collectAsStateWithLifecycle()
    val keys by vm.engine.queueKeys.collectAsStateWithLifecycle()
    val rows by vm.library.collectAsStateWithLifecycle()
    val byKey = remember(rows) { rows.associateBy { it.track.key } }
    var queueMenu by remember { mutableStateOf<QueueEntity?>(null) }
    var renaming by remember { mutableStateOf<QueueEntity?>(null) }
    var savingAs by remember { mutableStateOf(false) }
    var songMenu by remember { mutableStateOf<Int?>(null) }
    var pick by remember { mutableStateOf<List<app.luma.music.data.db.TrackEntity>?>(null) }
    val listState = rememberLazyListState()
    val cardsState = rememberLazyListState()
    val context = androidx.compose.ui.platform.LocalContext.current

    // Same colours as Now Playing
    val pc = rememberPlayerColors(s.track?.art(), settings.artworkTintedPlayer)
    val plain = settings.playerBackground == app.luma.music.data.PlayerBackground.PLAIN
    val bg = if (plain) MaterialTheme.colorScheme.surface else pc.background
    val fg = if (plain) MaterialTheme.colorScheme.onSurface else pc.onBackground
    val muted = if (plain) MaterialTheme.colorScheme.onSurfaceVariant else pc.onBackgroundMuted
    val card = if (plain) MaterialTheme.colorScheme.surfaceContainer else pc.container
    val accent = if (plain) MaterialTheme.colorScheme.primary else pc.accent
    // Playing song / playing queue number: solid light highlight with dark text
    val playBg = if (plain) MaterialTheme.colorScheme.primaryContainer else pc.play
    val playFg = if (plain) MaterialTheme.colorScheme.onPrimaryContainer else pc.onPlay

    val openedId = vm.openedQueueId?.takeIf { id -> queues.any { it.id == id } } ?: s.queueId
    val openedIsActive = openedId == s.queueId
    val opened = queues.firstOrNull { it.id == openedId }
    // Songs of a queue that isn't playing come from storage
    val otherKeys by androidx.compose.runtime.produceState(emptyList<String>(), openedId, openedIsActive, queues) {
        value = if (openedIsActive) emptyList() else vm.queueKeysOf(openedId)
    }
    val shownKeys = if (openedIsActive) keys else otherKeys
    val qItems: List<TrackRow?> = remember(shownKeys, byKey) { shownKeys.map { byKey[it] } }
    // Each card's picture and "song x of y": read once per change to the queues
    val summaries by androidx.compose.runtime.produceState(emptyMap<Long, Pair<String?, Int>>(), queues, keys) {
        value = queues.associate { q -> val k = vm.queueKeysOf(q.id); q.id to (k.getOrNull(q.currentIndex) to k.size) }
    }
    LaunchedEffect(openedId) { if (openedIsActive && s.index > 2) listState.scrollToItem(s.index - 2) else listState.scrollToItem(0) }

    // Queue cards keep their own order while being dragged, then it's saved
    val cardOrder = remember { androidx.compose.runtime.mutableStateListOf<QueueEntity>().apply { addAll(queues) } }
    val cardsReorder = rememberReorderState()
    // New data from storage replaces the cards, except mid-drag (the saved order arrives once the drag is written)
    LaunchedEffect(queues) { if (cardsReorder.key == null) { cardOrder.clear(); cardOrder.addAll(queues) } }

    // Keys that stay with a song while it is dragged to a new position (duplicates get a running number).
    val stableKeys = remember(qItems) {
        val seen = HashMap<String, Int>()
        qItems.map { r -> val k = r?.track?.key ?: "missing"; val n = (seen[k] ?: 0) + 1; seen[k] = n; "$k#$n" }
    }
    val reorder = rememberReorderState()
    val remaining = if (openedIsActive) qItems.drop(s.index + 1).sumOf { it?.track?.durationMs ?: 0 } + (s.durationMs - s.positionMs).coerceAtLeast(0)
        else qItems.sumOf { it?.track?.durationMs ?: 0 }

    Column(Modifier.fillMaxSize().background(bg).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            LabeledIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back to player", fg) { vm.showQueues = false; vm.openedQueueId = null }
            Text(tr("Queues"), Modifier.weight(1f).padding(start = 6.dp), style = MaterialTheme.typography.headlineSmall, color = fg)
            opened?.let { q -> LabeledIconButton(Icons.Rounded.MoreVert, "Queue options", fg) { queueMenu = q } }
        }
        // ---- the queues: thin numbered rows in a compact block (about four rows; more scroll inside it)
        LazyColumn(Modifier.padding(horizontal = 10.dp).fillMaxWidth().heightIn(max = 168.dp).clip(RoundedCornerShape(16.dp)).background(card),
            state = cardsState, contentPadding = PaddingValues(4.dp)) {
            itemsIndexed(cardOrder, key = { _, q -> q.id }) { i, q ->
                val active = q.id == s.queueId
                val isOpen = q.id == openedId
                val (_, count) = summaries[q.id] ?: (null to 0)
                val sub = when {
                    active && s.isPlaying -> tr("playing") + " · ${s.index + 1} " + tr("of") + " ${s.count}"
                    active -> tr("paused") + " · ${s.index + 1} " + tr("of") + " ${s.count}"
                    q.currentIndex == 0 && q.currentPositionMs == 0L -> tr("ready")
                    else -> tr("song") + " ${q.currentIndex + 1} " + tr("of") + " $count"
                }
                Row(Modifier.reorderItem(this, cardsReorder, q.id).fillMaxWidth().height(40.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (isOpen) fg.copy(alpha = 0.10f) else androidx.compose.ui.graphics.Color.Transparent)
                    .combinedClickable(onClick = { vm.openedQueueId = q.id }, onLongClick = { queueMenu = q }),
                    verticalAlignment = Alignment.CenterVertically) {
                    DragHandle(cardsState, i, cardOrder.lastIndex, { from, to ->
                        if (from in cardOrder.indices && to in cardOrder.indices) {
                            cardOrder.add(to, cardOrder.removeAt(from))
                            vm.engine.setQueueOrder(cardOrder.map { it.id })
                        }
                    }, Modifier.size(32.dp), state = cardsReorder, key = q.id)
                    // The queue's number: filled for the one that's playing
                    Box(Modifier.size(22.dp).clip(CircleShape).background(if (active) playBg else fg.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", style = MaterialTheme.typography.labelSmall, color = if (active) playFg else fg)
                    }
                    Text(androidx.compose.ui.text.buildAnnotatedString {
                        append(q.name)
                        withStyle(androidx.compose.ui.text.SpanStyle(color = muted)) { append("  ·  $sub") }
                    }, Modifier.weight(1f).padding(start = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium, color = fg)
                    LabeledIconButton(Icons.Rounded.Close, "Close queue", muted, iconSize = 16.dp, size = 32.dp) { vm.closeQueue(q) }
                }
            }
        }

        // ---- songs of the open queue
        val openedNo = cardOrder.indexOfFirst { it.id == openedId } + 1
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text((if (openedNo > 0) "$openedNo · " else "") + (opened?.name ?: tr("Queue")) + " · ${qItems.size} " + tr("songs"), Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(formatTime(remaining) + if (openedIsActive) " " + tr("left") else "", style = MaterialTheme.typography.labelMedium, color = muted)
        }
        if (!openedIsActive && qItems.isNotEmpty()) Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(card)
            .padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.PlayCircle, null, tint = accent, modifier = Modifier.size(18.dp))
            Text(tr("Not playing · tap a song to start this queue"), Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodySmall, color = muted)
        }

        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = ListBottomPadding) {
            if (openedIsActive && qItems.size > 1) item(key = "tip") { OneTimeTip(vm, listOf("queue_swipe" to "Swipe a song sideways to remove it, or drag its handle to move it")) }
            if (qItems.isEmpty()) item(key = "empty") {
                EmptyState(Icons.AutoMirrored.Rounded.QueueMusic, "The queue is empty", "Play a song, album or playlist and it lines up here.", button = "Shuffle all") { vm.shuffleAll() }
            }
            if (!openedIsActive) {
                // A queue that isn't playing: faded rows; tapping one starts the queue from that song
                itemsIndexed(qItems, key = { i, _ -> "o" + stableKeys[i] }) { i, r ->
                    Row(Modifier.fillMaxWidth().clickable(enabled = r != null) { r?.let { vm.engine.startQueueAt(openedId, it.track.key); vm.openedQueueId = null } }
                        .padding(start = 14.dp, end = 12.dp, top = 3.dp, bottom = 3.dp).alpha(0.6f), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", Modifier.width(26.dp), style = MaterialTheme.typography.labelSmall, color = muted)
                        Artwork(r?.track?.art(), size = 34.dp, shape = RoundedCornerShape(8.dp))
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(r?.track?.title ?: tr("Missing file"), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, color = fg)
                            Text(r?.track?.artist?.ifEmpty { tr("Unknown artist") } ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = muted)
                        }
                    }
                }
            } else itemsIndexed(qItems, key = { i, _ -> stableKeys[i] }) { i, r ->
                val idx by androidx.compose.runtime.rememberUpdatedState(i)
                val playing = i == s.index
                // Swipe a row away to remove it from the queue (Musicolet 5.9); the playing song is protected.
                val dismiss = androidx.compose.material3.rememberSwipeToDismissBoxState(confirmValueChange = { v ->
                    if (v != androidx.compose.material3.SwipeToDismissBoxValue.Settled && !playing) { vm.removeFromQueueUndoable(i); true } else false
                })
                androidx.compose.material3.SwipeToDismissBox(dismiss, modifier = Modifier.reorderItem(this, reorder, stableKeys[i]),
                    enableDismissFromStartToEnd = !playing && reorder.key == null, enableDismissFromEndToStart = !playing && reorder.key == null,
                    backgroundContent = {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 20.dp), contentAlignment =
                            if (dismiss.dismissDirection == androidx.compose.material3.SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd) {
                            Icon(Icons.Rounded.Delete, "Remove", tint = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }) {
                // The playing song: a solid highlight with dark text (readable on any artwork colour);
                // songs already played are faded
                val rowFg = if (playing) playFg else fg
                val rowMuted = if (playing) playFg.copy(alpha = 0.75f) else muted
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 1.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (playing) playBg else bg)
                        .combinedClickable(onClick = { vm.engine.jumpTo(i) }, onLongClick = { songMenu = i })
                        .padding(start = 6.dp, end = 0.dp, top = 2.dp, bottom = 2.dp)
                        .alpha(if (i < s.index) 0.55f else 1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (playing) PlayingBars(playFg, Modifier.width(18.dp), s.isPlaying)
                    else Text("${i + 1}", Modifier.width(18.dp), style = MaterialTheme.typography.labelSmall, color = muted)
                    Spacer(Modifier.width(8.dp))
                    Artwork(r?.track?.art(), size = 34.dp, shape = RoundedCornerShape(8.dp))
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(r?.track?.title ?: tr("Missing file"), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium, color = rowFg,
                            fontWeight = if (playing) androidx.compose.ui.text.font.FontWeight.Medium else null)
                        Text((if (playing) tr("Playing") + " · ${formatTime(s.positionMs)} / ${formatTime(s.durationMs)}" else r?.track?.artist?.ifEmpty { tr("Unknown artist") } ?: "") +
                            if (r?.track?.key == vm.engine.stopAfterKey || (playing && s.stopAfterCurrent)) " · " + tr("stops after") else "",
                            maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = rowMuted)
                    }
                    val qPlays = r?.playsTotal ?: 0
                    if (LocalListStyle.current.showPlays && qPlays > 0) Text("$qPlays", Modifier.padding(end = 2.dp).clip(RoundedCornerShape(8.dp)).background(if (playing) playFg.copy(alpha = 0.12f) else card).padding(horizontal = 7.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall, color = rowMuted, maxLines = 1)
                    DragHandle(listState, idx, qItems.lastIndex, { from, to -> vm.engine.moveInQueue(from, to) }, Modifier.size(36.dp), state = reorder, key = stableKeys[i])
                    androidx.compose.material3.IconButton({ songMenu = i }, Modifier.size(36.dp)) { Icon(Icons.Rounded.MoreVert, "More", tint = rowMuted) }
                }
                }
            }
        }
    }

    queueMenu?.let { q ->
        val active = q.id == s.queueId
        ActionSheet(q.name, if (active) "Current queue" else "Saved queue", null, buildList {
            if (!active) add(MenuAction("Play this queue", Icons.Rounded.VerticalAlignTop) { vm.switchQueue(q.id); vm.openedQueueId = null })
            add(MenuAction("Rename", Icons.Rounded.Edit) { renaming = q })
            if (active) {
                add(MenuAction("Duplicate", Icons.Rounded.ContentCopy) { vm.engine.duplicateQueue() })
                add(MenuAction("Save as playlist", Icons.AutoMirrored.Rounded.PlaylistAdd) { savingAs = true })
                add(MenuAction("Clear", Icons.Rounded.ClearAll) { vm.engine.clearQueue() })
            }
            add(MenuAction("Close queue", Icons.Rounded.Close) { vm.closeQueue(q) })
        }) { queueMenu = null }
    }
    renaming?.let { q -> TextPrompt("Rename queue", q.name, { renaming = null }) { vm.engine.renameQueue(q.id, it) } }
    if (savingAs) TextPrompt("Save queue as playlist", queues.firstOrNull { it.id == s.queueId }?.name ?: "Queue", { savingAs = false }) { vm.queueToPlaylist(it) }
    songMenu?.let { i ->
        val r = if (openedIsActive) qItems.getOrNull(i) else null
        val t = r?.track
        if (t == null) { songMenu = null; return@let }
        ActionSheet(t.title, t.artist, t.art(), listOf(
            MenuAction("Move up", Icons.Rounded.ArrowUpward) { vm.engine.moveInQueue(i, i - 1) },
            MenuAction("Move down", Icons.Rounded.ArrowDownward) { vm.engine.moveInQueue(i, i + 1) },
            MenuAction("Remove from queue", Icons.Rounded.RemoveCircleOutline) { vm.removeFromQueueUndoable(i) },
        ) + songActions(vm, listOf(t), r.favourite == true, context, { pick = listOf(t) }, nowPlaying = true).drop(1)) { songMenu = null }
    }
    pick?.let { l -> PlaylistPicker(vm, l) { pick = null } }
}

