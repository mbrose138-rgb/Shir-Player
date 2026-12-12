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
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.graphicsLayer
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
    // The queues page lies over the player and follows your finger: swipe up on the player to pull it up,
    // swipe down on its top to push it back down. Let go and it finishes the way you were going
    // (or springs back if you only moved it a little). Buttons and Back slide it all the way.
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val h = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val y = remember { androidx.compose.animation.core.Animatable(if (vm.showQueues) 0f else h) }
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        val slide = androidx.compose.animation.core.tween<Float>(280, easing = androidx.compose.animation.core.FastOutSlowInEasing)
        var dragging by remember { mutableStateOf(false) }
        LaunchedEffect(vm.showQueues, h) { if (!dragging) y.animateTo(if (vm.showQueues) 0f else h, slide) }
        fun drag(dy: Float) { dragging = true; scope.launch { y.snapTo((y.value + dy).coerceIn(0f, h)) } }
        fun release(opening: Boolean) {
            val open = if (opening) y.value < h * 0.8f else y.value < h * 0.2f
            scope.launch {
                y.animateTo(if (open) 0f else h, slide)
                dragging = false
                vm.showQueues = open
                if (!open) vm.openedQueueId = null
            }
        }
        NowPlayingScreen(vm, onSheetDrag = ::drag, onSheetRelease = { release(opening = true) })
        // Read the position only while drawing, so dragging doesn't rebuild the screens on every frame
        val sheetShown by remember(h) { androidx.compose.runtime.derivedStateOf { y.value < h } }
        if (sheetShown) Box(Modifier.fillMaxSize().graphicsLayer { translationY = y.value }) {
            QueuesView(vm, onSheetDrag = ::drag, onSheetRelease = { release(opening = false) })
        }
    }
}

/**
 * Queues page: the queues as cards (drag the handle to reorder, ✕ to close, tap to open), and under them the
 * songs of the open queue. Opening a queue doesn't start it: its songs show faded until you tap one.
 * The queues sit behind one row at the top showing the open queue; tap it for the drop-down with every queue.
 * Drag the top of the page down to go back to the player (it follows your finger); the list itself only scrolls. Plain app colours (not the artwork's), so the page looks the same for every song.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QueuesView(
    vm: MainViewModel,
    /** Dragging the top of the page moves the whole page with the finger; then the release. */
    onSheetDrag: (Float) -> Unit = {},
    onSheetRelease: () -> Unit = {},
) {
    val sheetDrag by androidx.compose.runtime.rememberUpdatedState(onSheetDrag)
    val sheetRelease by androidx.compose.runtime.rememberUpdatedState(onSheetRelease)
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

    // The app's own theme colours (0.5: no longer taken from the album art)
    val cs = MaterialTheme.colorScheme
    val bg = cs.surface
    val fg = cs.onSurface
    val muted = cs.onSurfaceVariant
    val card = cs.surfaceContainer
    val accent = cs.primary
    // Playing song / playing queue number: solid highlight
    val playBg = cs.primaryContainer
    val playFg = cs.onPrimaryContainer
    val multi = settings.multipleQueues
    // Song rows the same size as everywhere else in the app (follows the compact-rows setting)
    val listStyle = LocalListStyle.current
    val artSize = if (listStyle.compact) 36.dp else 46.dp
    val rowPad = if (listStyle.compact) 2.dp else 5.dp
    var dropOpen by remember { mutableStateOf(false) }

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

    androidx.activity.compose.BackHandler(enabled = dropOpen) { dropOpen = false }
    fun closePage() { vm.showQueues = false; vm.openedQueueId = null }
    Box(Modifier.fillMaxSize().background(bg).statusBarsPadding()) {
    Column(Modifier.fillMaxSize()) {
    // Only the top of the page (title and queue row) drags the page; the song list just scrolls
    Column(Modifier.pointerInput(Unit) {
        detectVerticalDragGestures(onDragEnd = { sheetRelease() }, onDragCancel = { sheetRelease() }) { ch, dy -> ch.consume(); sheetDrag(dy) }
    }) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            LabeledIconButton(Icons.Rounded.KeyboardArrowDown, "Back to player", fg, iconSize = 28.dp) { closePage() }
            Text(tr("Queues"), Modifier.weight(1f).padding(start = 6.dp), style = MaterialTheme.typography.headlineSmall, color = fg)
            opened?.let { q -> LabeledIconButton(Icons.Rounded.MoreVert, "Queue options", fg) { queueMenu = q } }
        }
        // ---- the open queue as one row; tap it or pull it down for every queue
        val openedNo0 = cardOrder.indexOfFirst { it.id == openedId } + 1
        val pillSub = when {
            openedIsActive && s.isPlaying -> tr("playing") + " · ${s.index + 1} " + tr("of") + " ${s.count}"
            openedIsActive -> tr("paused") + " · ${s.index + 1} " + tr("of") + " ${s.count}"
            else -> tr("not playing") + " · ${qItems.size} " + tr("songs")
        }
        Row(Modifier.padding(horizontal = 10.dp).fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp)).background(card)
            .then(if (multi) Modifier.clickable { dropOpen = true } else Modifier)
            .padding(start = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(24.dp).clip(CircleShape).background(if (openedIsActive) playBg else fg.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Text("${openedNo0.coerceAtLeast(1)}", style = MaterialTheme.typography.labelSmall, color = if (openedIsActive) playFg else fg)
            }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(opened?.name ?: tr("Queue"), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, color = fg)
                Text(pillSub, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = muted)
            }
            if (multi && cardOrder.size > 1) Text("${cardOrder.size} " + tr("queues"), Modifier.clip(RoundedCornerShape(10.dp)).background(fg.copy(alpha = 0.10f))
                .padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall, color = muted, maxLines = 1)
            if (multi) Icon(Icons.Rounded.KeyboardArrowDown, tr("Show all queues"), Modifier.padding(start = 4.dp).size(24.dp), tint = muted)
        }
    }

        // ---- songs of the open queue
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${qItems.size} " + tr("songs"), Modifier.weight(1f),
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
                        .padding(start = 14.dp, end = 12.dp, top = rowPad, bottom = rowPad).alpha(0.6f), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", Modifier.width(26.dp), style = MaterialTheme.typography.labelSmall, color = muted)
                        if (listStyle.showArt) Artwork(r?.track?.art(), size = artSize)
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(r?.track?.title ?: tr("Missing file"), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge, color = fg)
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
                        .padding(start = 6.dp, end = 0.dp, top = rowPad, bottom = rowPad)
                        .alpha(if (i < s.index) 0.55f else 1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (playing) PlayingBars(playFg, Modifier.width(18.dp), s.isPlaying)
                    else Text("${i + 1}", Modifier.width(18.dp), style = MaterialTheme.typography.labelSmall, color = muted)
                    Spacer(Modifier.width(8.dp))
                    if (listStyle.showArt) Artwork(r?.track?.art(), size = artSize)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(r?.track?.title ?: tr("Missing file"), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyLarge, color = rowFg,
                            fontWeight = if (playing) androidx.compose.ui.text.font.FontWeight.Medium else null)
                        Text((if (playing) tr("Playing") + " · ${formatTime(s.positionMs)} / ${formatTime(s.durationMs)}" else r?.track?.artist?.ifEmpty { tr("Unknown artist") } ?: "") +
                            if (r?.track?.key == vm.engine.stopAfterKey || (playing && s.stopAfterCurrent)) " · " + tr("stops after") else "",
                            maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = rowMuted)
                    }
                    val qPlays = r?.playsTotal ?: 0
                    if (LocalListStyle.current.showPlays && qPlays > 0) Text("$qPlays", Modifier.padding(end = 2.dp).clip(RoundedCornerShape(8.dp)).background(if (playing) playFg.copy(alpha = 0.12f) else card).padding(horizontal = 7.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall, color = rowMuted, maxLines = 1)
                    DragHandle(listState, idx, qItems.lastIndex, { from, to -> vm.engine.moveInQueue(from, to) }, Modifier.size(36.dp), state = reorder, key = stableKeys[i],
                        tint = rowMuted)
                    androidx.compose.material3.IconButton({ songMenu = i }, Modifier.size(36.dp)) { Icon(Icons.Rounded.MoreVert, "More", tint = rowMuted) }
                }
                }
            }
        }
    }
        // ---- the drop-down: every queue (drag to reorder, ✕ to close, tap to open)
        if (dropOpen && multi) {
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f))
                .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { dropOpen = false })
            Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 60.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(cs.surfaceContainerHigh).padding(6.dp)) {
                Row(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(18.dp)).clickable { dropOpen = false }.padding(start = 6.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Queues"), Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.titleSmall, color = fg)
                }
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp), state = cardsState) {
                    itemsIndexed(cardOrder, key = { _, q -> q.id }) { i, q ->
                        val active = q.id == s.queueId
                        val isOpen = q.id == openedId
                        val (_, count) = summaries[q.id] ?: (null to 0)
                        val sub = when {
                            active && s.isPlaying -> tr("playing") + " · ${s.index + 1} " + tr("of") + " ${s.count}"
                            active -> tr("paused") + " · ${s.index + 1} " + tr("of") + " ${s.count}"
                            q.currentIndex == 0 && q.currentPositionMs == 0L -> tr("ready") + " · $count " + tr("songs")
                            else -> tr("song") + " ${q.currentIndex + 1} " + tr("of") + " $count"
                        }
                        Row(Modifier.reorderItem(this, cardsReorder, q.id).fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (isOpen) fg.copy(alpha = 0.08f) else cs.surfaceContainerHigh)
                            .combinedClickable(onClick = { vm.openedQueueId = q.id; dropOpen = false }, onLongClick = { queueMenu = q }),
                            verticalAlignment = Alignment.CenterVertically) {
                            DragHandle(cardsState, i, cardOrder.lastIndex, { from, to ->
                                if (from in cardOrder.indices && to in cardOrder.indices) {
                                    cardOrder.add(to, cardOrder.removeAt(from))
                                    vm.engine.setQueueOrder(cardOrder.map { it.id })
                                }
                            }, Modifier.size(32.dp), state = cardsReorder, key = q.id, tint = muted)
                            // The queue's number: filled for the one that's playing
                            Box(Modifier.size(24.dp).clip(CircleShape).background(if (active) playBg else fg.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                                Text("${i + 1}", style = MaterialTheme.typography.labelSmall, color = if (active) playFg else fg)
                            }
                            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                Text(q.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, color = fg)
                                Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = muted)
                            }
                            LabeledIconButton(Icons.Rounded.Close, "Close queue", muted, iconSize = 16.dp, size = 32.dp) { vm.closeQueue(q) }
                        }
                    }
                }
                opened?.let { q ->
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        @Composable fun Act(label: String, onClick: () -> Unit) = Text(tr(label), Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .background(fg.copy(alpha = 0.08f)).clickable { onClick(); dropOpen = false }.padding(vertical = 10.dp),
                            style = MaterialTheme.typography.labelLarge, color = fg, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1)
                        Act("Rename") { renaming = q }
                        if (openedIsActive) { Act("Duplicate") { vm.engine.duplicateQueue() }; Act("Clear") { vm.engine.clearQueue() } }
                        else Act("Play this queue") { vm.switchQueue(q.id); vm.openedQueueId = null }
                    }
                }
                Box(Modifier.padding(top = 8.dp, bottom = 2.dp).align(Alignment.CenterHorizontally).size(width = 32.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp)).background(muted.copy(alpha = 0.4f)))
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

