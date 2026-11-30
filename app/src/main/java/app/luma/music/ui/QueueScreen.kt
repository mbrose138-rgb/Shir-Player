package app.luma.music.ui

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
import app.luma.music.playback.artUri

@Composable
fun PlayingTab(vm: MainViewModel) {
    if (vm.showQueues) QueuesView(vm) else NowPlayingScreen(vm)
}

/** All saved queues as chips (tap = switch back to it at its own song/position), then the active queue's songs. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QueuesView(vm: MainViewModel) {
    val s by vm.engine.state.collectAsStateWithLifecycle()
    val queues by vm.queues.collectAsStateWithLifecycle()
    val keys by vm.engine.queueKeys.collectAsStateWithLifecycle()
    val rows by vm.library.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val byKey = remember(rows) { rows.associateBy { it.track.key } }
    val qItems: List<TrackRow?> = remember(keys, byKey) { keys.map { byKey[it] } }
    val cs = MaterialTheme.colorScheme
    var queueMenu by remember { mutableStateOf<QueueEntity?>(null) }
    var renaming by remember { mutableStateOf<QueueEntity?>(null) }
    var savingAs by remember { mutableStateOf(false) }
    var songMenu by remember { mutableStateOf<Int?>(null) }
    var pick by remember { mutableStateOf<List<app.luma.music.data.db.TrackEntity>?>(null) }
    val listState = rememberLazyListState()
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(s.queueId) { if (s.index > 2) listState.scrollToItem(s.index - 2) }

    // Keys that stay with a song while it is dragged to a new position (duplicates get a running number).
    val stableKeys = remember(qItems) {
        val seen = HashMap<String, Int>()
        qItems.map { r -> val k = r?.track?.key ?: "missing"; val n = (seen[k] ?: 0) + 1; seen[k] = n; "$k#$n" }
    }
    val remaining = qItems.drop(s.index + 1).sumOf { it?.track?.durationMs ?: 0 } + (s.durationMs - s.positionMs).coerceAtLeast(0)

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.Rounded.KeyboardArrowDown, "Back to player") { vm.showQueues = false }
            Text("Queues", Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.headlineSmall)
            CircleIconButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous queue") { vm.engine.adjacentQueue(-1) }
            androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
            CircleIconButton(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next queue") { vm.engine.adjacentQueue(1) }
            androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
            queues.firstOrNull { it.id == s.queueId }?.let { q -> CircleIconButton(Icons.Rounded.MoreVert, "Queue options") { queueMenu = q } }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(queues, key = { it.id }) { q ->
                val active = q.id == s.queueId
                Surface(shape = CircleShape, color = if (active) cs.primary else cs.surfaceVariant,
                    modifier = Modifier.combinedClickable(onClick = { vm.switchQueue(q.id) }, onLongClick = { queueMenu = q })) {
                    Text(q.name, Modifier.padding(horizontal = 12.dp, vertical = 6.dp).widthIn(max = 150.dp),
                        color = if (active) cs.onPrimary else cs.onSurface, style = MaterialTheme.typography.labelLarge,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Text("${keys.size} songs · ${s.index + 1} of ${keys.size} · ${formatTime(remaining)} left",
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)

        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = ListBottomPadding) {
            itemsIndexed(qItems, key = { i, _ -> stableKeys[i] }) { i, r ->
                val idx by androidx.compose.runtime.rememberUpdatedState(i)
                val playing = i == s.index
                // Swipe a row away to remove it from the queue (Musicolet 5.9); the playing song is protected.
                val dismiss = androidx.compose.material3.rememberSwipeToDismissBoxState(confirmValueChange = { v ->
                    if (v != androidx.compose.material3.SwipeToDismissBoxValue.Settled && !playing) { vm.removeFromQueueUndoable(i); true } else false
                })
                androidx.compose.material3.SwipeToDismissBox(dismiss, enableDismissFromStartToEnd = !playing, enableDismissFromEndToStart = !playing,
                    backgroundContent = {
                        Box(Modifier.fillMaxSize().background(cs.errorContainer).padding(horizontal = 20.dp), contentAlignment =
                            if (dismiss.dismissDirection == androidx.compose.material3.SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd) {
                            Icon(Icons.Rounded.Delete, "Remove", tint = cs.onErrorContainer)
                        }
                    }) {
                val cardLook = LocalListStyle.current.cards
                Row(
                    Modifier.fillMaxWidth()
                        .then(if (cardLook) Modifier.padding(horizontal = 8.dp, vertical = 2.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)) else Modifier)
                        .background(if (playing) cs.secondaryContainer else if (cardLook) cs.surfaceContainer else cs.background)
                        .combinedClickable(onClick = { vm.engine.jumpTo(i) }, onLongClick = { songMenu = i })
                        .padding(start = 12.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (playing) PlayingBars(cs.primary, Modifier.width(18.dp), s.isPlaying)
                    else Text("${i + 1}", Modifier.width(18.dp), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Artwork(r?.track?.artUri(), size = 40.dp)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(r?.track?.title ?: "Missing file", maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyLarge, color = if (playing) cs.primary else cs.onSurface)
                        Text((if (playing) "Playing · ${formatTime(s.positionMs)} / ${formatTime(s.durationMs)}" else r?.track?.artist?.ifEmpty { "Unknown artist" } ?: "") +
                            if (r?.track?.key == vm.engine.stopAfterKey || (playing && s.stopAfterCurrent)) " · stops after" else "",
                            maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    val qPlays = r?.playsTotal ?: 0
                    if (LocalListStyle.current.showPlays && qPlays > 0) Text("$qPlays", Modifier.padding(end = 2.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).background(cs.surfaceVariant).padding(horizontal = 7.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1)
                    Icon(Icons.Rounded.DragHandle, "Drag to reorder", tint = cs.onSurfaceVariant, modifier = Modifier.size(36.dp).padding(6.dp)
                        .pointerInput(Unit) {
                            var acc = 0f
                            detectDragGestures(onDragStart = { acc = 0f }, onDragEnd = { acc = 0f }, onDragCancel = { acc = 0f }) { change, drag ->
                                change.consume(); acc += drag.y
                                val h = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == idx }?.size?.toFloat() ?: 120f
                                if (acc > h / 2 && idx < qItems.lastIndex) { vm.engine.moveInQueue(idx, idx + 1); acc -= h }
                                else if (acc < -h / 2 && idx > 0) { vm.engine.moveInQueue(idx, idx - 1); acc += h }
                            }
                        })
                    androidx.compose.material3.IconButton({ songMenu = i }, Modifier.size(40.dp)) { Icon(Icons.Rounded.MoreVert, "More", tint = cs.onSurfaceVariant) }
                }
                }
            }
        }
    }

    queueMenu?.let { q ->
        val active = q.id == s.queueId
        ActionSheet(q.name, if (active) "Current queue" else "Saved queue", null, buildList {
            if (!active) add(MenuAction("Switch to this queue", Icons.Rounded.VerticalAlignTop) { vm.switchQueue(q.id) })
            add(MenuAction("Rename", Icons.Rounded.Edit) { renaming = q })
            if (active) {
                add(MenuAction("Duplicate", Icons.Rounded.ContentCopy) { vm.engine.duplicateQueue() })
                add(MenuAction("Save as playlist", Icons.AutoMirrored.Rounded.PlaylistAdd) { savingAs = true })
                add(MenuAction("Clear", Icons.Rounded.ClearAll) { vm.engine.clearQueue() })
            }
            add(MenuAction("Delete queue", Icons.Rounded.Delete) { vm.engine.deleteQueue(q.id) })
        }) { queueMenu = null }
    }
    renaming?.let { q -> TextPrompt("Rename queue", q.name, { renaming = null }) { vm.engine.renameQueue(q.id, it) } }
    if (savingAs) TextPrompt("Save queue as playlist", queues.firstOrNull { it.id == s.queueId }?.name ?: "Queue", { savingAs = false }) { vm.queueToPlaylist(it) }
    songMenu?.let { i ->
        val r = qItems.getOrNull(i)
        val t = r?.track
        if (t == null) { songMenu = null; return@let }
        ActionSheet(t.title, t.artist, t.artUri(), listOf(
            MenuAction("Move up", Icons.Rounded.ArrowUpward) { vm.engine.moveInQueue(i, i - 1) },
            MenuAction("Move down", Icons.Rounded.ArrowDownward) { vm.engine.moveInQueue(i, i + 1) },
            MenuAction("Remove from queue", Icons.Rounded.RemoveCircleOutline) { vm.removeFromQueueUndoable(i) },
        ) + songActions(vm, listOf(t), r.favourite == true, context, { pick = listOf(t) }, nowPlaying = true).drop(1)) { songMenu = null }
    }
    pick?.let { l -> PlaylistPicker(vm, l) { pick = null } }
}

