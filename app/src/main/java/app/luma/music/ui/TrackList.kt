package app.luma.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Deselect
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.luma.music.data.db.TrackEntity
import app.luma.music.data.db.TrackRow
import app.luma.music.playback.art
import app.luma.music.playback.artUri

/** Bottom padding so the last rows clear the floating mini player + nav bar. */
val ListBottomPadding = PaddingValues(bottom = 144.dp)

/**
 * The song list used everywhere (Songs tab, album/artist/folder/playlist pages, search).
 * Tap plays from [source] as its own queue; long-press starts multi-select; ⋮ opens actions.
 */
@Composable
fun TrackList(
    vm: MainViewModel,
    rows: List<TrackRow>,
    source: String,
    modifier: Modifier = Modifier,
    subtitle: (TrackRow) -> String? = { null },
    extraActions: (TrackRow, Int) -> List<MenuAction> = { _, _ -> emptyList() },
    /** Letter shown in the fast-scroll bubble; defaults to the title's first letter. */
    scrollLabel: (TrackRow) -> String = { MainViewModel.sortKey(it.track.title).take(1).uppercase().ifEmpty { "#" } },
    /** Play count shown in the badge (e.g. just this month on the Most played page). */
    playsFor: (TrackRow) -> Int = { it.playsTotal ?: 0 },
    header: LazyListScope.() -> Unit = {},
    /** The Songs tab turns this off because Search is already in the top bar. */
    quickSearch: Boolean = true,
    /** Playlists: show a drag handle on each row to move songs. */
    onReorder: ((from: Int, to: Int) -> Unit)? = null,
    /** Shown when the list has no songs at all. */
    empty: (@Composable () -> Unit)? = null,
) {
    val now by vm.nowBrief.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var menuFor by remember { mutableStateOf<Pair<TrackRow, Int>?>(null) }
    var pickFor by remember { mutableStateOf<List<TrackEntity>?>(null) }
    val selecting = vm.selection.isNotEmpty()
    // Quick search inside this list (Musicolet 5.2)
    var query by remember { mutableStateOf("") }
    val shown = remember(rows, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) rows else rows.filter { r -> matchesQuery(q, r.track.title, r.track.artist, r.track.album, r.track.albumArtist, r.track.path.substringAfterLast('/')) }
    }
    val tracks = remember(shown) { shown.map { it.track } }
    // Comes back to the same place after opening something and pressing Back
    val state = rememberKeptListState("tracks")
    val reorder = rememberReorderState()
    // Keys that stay with a song when it moves (a repeated song gets a running number)
    val rowKeys = remember(shown) {
        val seen = HashMap<String, Int>()
        shown.map { r -> val n = (seen[r.track.key] ?: 0) + 1; seen[r.track.key] = n; r.track.key + "#" + n }
    }
    // Range select: long-press a second song while selecting selects everything in between (Musicolet 5.8)
    var anchor by remember { mutableStateOf(-1) }
    LaunchedEffect(selecting) { if (!selecting) anchor = -1 }

    Box(modifier) {
        LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = ListBottomPadding) {
            if (quickSearch && rows.isNotEmpty()) item(key = "quicksearch") { ListSearch(query, { query = it }, "Search ${rows.size} songs") }
            header()
            if (shown.isEmpty() && query.isNotBlank()) item { NoMatches(query) }
            if (rows.isEmpty()) item(key = "empty") {
                if (empty != null) empty() else EmptyState(Icons.Rounded.MusicNote, "No songs here", "Songs that belong here will show up by themselves.")
            }
            itemsIndexed(shown, key = { i, _ -> rowKeys[i] }, contentType = { _, _ -> "song" }) { i, r ->
                val sel = r.track.key in vm.selection
                val canDrag = onReorder != null && query.isBlank() && !selecting
                Box(if (canDrag) Modifier.reorderItem(this, reorder, rowKeys[i]).background(MaterialTheme.colorScheme.surfaceContainerLow) else Modifier) {
                TrackRowItem(
                    row = r,
                    subtitle = subtitle(r) ?: listOf(r.track.artist.ifEmpty { "Unknown artist" }, formatTime(r.track.durationMs)).joinToString(" · "),
                    selected = sel,
                    playing = now.key == r.track.key,
                    plays = playsFor(r),
                    moving = now.isPlaying,
                    selectionMode = selecting,
                    trailing = if (canDrag && onReorder != null) ({ DragHandle(state, i, shown.lastIndex, onReorder, state = reorder, key = rowKeys[i]) }) else null,
                    onClick = {
                        if (selecting) { if (sel) vm.selection.remove(r.track.key) else { vm.selection.add(r.track.key); anchor = i } }
                        else when (vm.settings.value.tapAction) {
                            app.luma.music.data.TapAction.PLAY_ALL_FROM_HERE -> vm.play(source, tracks, i)
                            app.luma.music.data.TapAction.PLAY_ONLY_THIS -> vm.play(r.track.title, listOf(r.track), 0)
                            app.luma.music.data.TapAction.PLAY_NEXT -> vm.playNext(listOf(r.track))
                            app.luma.music.data.TapAction.ADD_TO_QUEUE -> vm.addToQueue(listOf(r.track))
                        }
                    },
                    onLongClick = {
                        if (selecting && anchor in shown.indices && anchor != i) {
                            val range = (minOf(anchor, i)..maxOf(anchor, i)).map { shown[it].track.key }.filter { it !in vm.selection }
                            vm.selection.addAll(range); anchor = i
                        } else { if (!sel) vm.selection.add(r.track.key); anchor = i }
                    },
                    onMenu = { menuFor = r to i },
                )
                }
            }
        }
        if (shown.size > 20) FastScroller(state, shown.size, { idx -> scrollLabel(shown[idx.coerceIn(shown.indices)]) }, Modifier.align(Alignment.CenterEnd))
    }

    menuFor?.let { (r, i) ->
        ActionSheet(
            r.track.title, r.track.artist, r.track.art(),
            songActions(vm, listOf(r.track), r.favourite == true, context, { pickFor = listOf(r.track) }, extraActions(r, i),
                onSelect = { vm.selection.add(r.track.key); anchor = i }),
        ) { menuFor = null }
    }
    pickFor?.let { list -> PlaylistPicker(vm, list) { pickFor = null } }
}

/**
 * Pixel-style fast scroller on the right edge: a slim thumb that is always there (brighter while scrolling);
 * drag it to jump, with a bubble showing the letter you're at (Musicolet 5.2 A–Z scrolling).
 */
@Composable
fun FastScroller(state: LazyListState, count: Int, label: (Int) -> String, modifier: Modifier = Modifier) =
    FastScrollerCore(count, { state.firstVisibleItemIndex }, { state.layoutInfo.totalItemsCount }, state.isScrollInProgress,
        { state.scrollToItem(it) }, label, modifier)

/** The same for grids (albums and artists shown as tiles). */
@Composable
fun FastScroller(state: androidx.compose.foundation.lazy.grid.LazyGridState, count: Int, label: (Int) -> String, modifier: Modifier = Modifier) =
    FastScrollerCore(count, { state.firstVisibleItemIndex }, { state.layoutInfo.totalItemsCount }, state.isScrollInProgress,
        { state.scrollToItem(it) }, label, modifier)

/** First letter for the scroller bubble: A–Z (or any alphabet, e.g. Hebrew), digits and symbols as #. */
fun scrollLetter(name: String): String = name.trim().firstOrNull()?.let { if (it.isLetter()) it.uppercaseChar().toString() else "#" } ?: "#"

@Composable
private fun FastScrollerCore(count: Int, firstIndex: () -> Int, totalItems: () -> Int, scrolling: Boolean,
                             scrollTo: suspend (Int) -> Unit, label: (Int) -> String, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    var dragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableStateOf(0f) }
    var trackPx by remember { mutableStateOf(1) }
    val headerCount by remember { derivedStateOf { (totalItems() - count).coerceAtLeast(0) } }
    val frac by remember { derivedStateOf {
        if (dragging) dragFrac else ((firstIndex() - headerCount).coerceAtLeast(0) / (count - 1).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    } }
    val active = dragging || scrolling
    val alpha by androidx.compose.animation.core.animateFloatAsState(if (active) 1f else 0.45f,
        androidx.compose.animation.core.tween(if (active) 120 else 900, delayMillis = if (active) 0 else 700), label = "scroller")
    fun jump(y: Float) {
        dragFrac = (y / trackPx).coerceIn(0f, 1f)
        val idx = (dragFrac * (count - 1)).toInt()
        scope.launch { scrollTo(headerCount + idx) }
    }
    val thumbH = 44.dp
    val density = androidx.compose.ui.platform.LocalDensity.current
    // Right-hand edge: the thumb hugs the right side and the letter bubble sits to its left while dragging
    Box(modifier.fillMaxHeight().padding(top = 8.dp, bottom = 150.dp)) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.align(Alignment.TopEnd).fillMaxHeight().width(22.dp)
            .onSizeChanged { trackPx = it.height.coerceAtLeast(1) }
            .pointerInput(count) {
                detectVerticalDragGestures(
                    onDragStart = { o -> dragging = true; jump(o.y) },
                    onDragEnd = { dragging = false }, onDragCancel = { dragging = false },
                ) { change, _ -> change.consume(); jump(change.position.y) }
            }) {
            val travel = maxHeight - thumbH
            Box(Modifier.align(Alignment.TopEnd).offset(y = travel * frac).padding(end = 4.dp).width(if (dragging) 8.dp else 5.dp).height(thumbH)
                .graphicsLayer { this.alpha = alpha }
                .clip(CircleShape).background(if (dragging) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.7f)))
        }
        if (dragging) {
            val travelPx = (trackPx - with(density) { thumbH.toPx() }).coerceAtLeast(0f)
            val y = with(density) { (travelPx * frac).toDp() }
            Box(Modifier.align(Alignment.TopEnd).offset(x = (-26).dp, y = y - 6.dp).size(56.dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 28.dp, bottomEnd = 6.dp))
                .background(cs.primaryContainer), contentAlignment = Alignment.Center) {
                val idx = (frac * (count - 1)).toInt().coerceIn(0, (count - 1).coerceAtLeast(0))
                Text(label(idx), style = MaterialTheme.typography.headlineSmall, color = cs.onPrimaryContainer)
            }
        }
    }
}

/** Replaces the screen header while songs are selected. */
@Composable
fun SelectionBar(vm: MainViewModel, visible: List<TrackRow>, fileMoves: Boolean = false) {
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var more by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf(false) }
    val chosen = visible.filter { it.track.key in vm.selection }
    val tracks = chosen.map { it.track }
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().background(cs.secondaryContainer).padding(horizontal = 4.dp).height(52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { vm.selection.clear() }) { Icon(Icons.Rounded.Close, "Clear selection") }
        Text("${vm.selection.size}", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.weight(1f))
        IconButton(onClick = { vm.selection.clear(); vm.selection.addAll(visible.map { it.track.key }.distinct()) }) { Icon(Icons.Rounded.SelectAll, "Select all") }
        IconButton(onClick = {
            val vis = visible.map { it.track.key }.toSet()
            val inverted = vis - vm.selection.toSet()
            vm.selection.removeAll { it in vis }; vm.selection.addAll(inverted)
        }) { Icon(Icons.Rounded.SwapVert, "Invert selection") }
        IconButton(onClick = { vm.play("Selection", tracks, 0); vm.selection.clear() }) { Icon(Icons.Rounded.PlayArrow, "Play") }
        IconButton(onClick = { more = true }) { Icon(Icons.Rounded.MoreVert, "More") }
    }
    if (more) ActionSheet("${tracks.size} songs", "Selected", tracks.firstOrNull()?.art(),
        songActions(vm, tracks, chosen.all { it.favourite == true }, context, { pick = true }, fileMoves = fileMoves) +
            MenuAction("Play in new queue", Icons.AutoMirrored.Rounded.QueueMusic) { vm.engine.playInNewQueue("Selection", tracks) } +
            MenuAction("Deselect all", Icons.Rounded.Deselect) { vm.selection.clear() },
    ) { more = false }
    if (pick) PlaylistPicker(vm, tracks) { pick = false }
}

@Composable
fun PlayShuffleRow(vm: MainViewModel, source: String, tracks: List<TrackEntity>) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PillButton("Play", Icons.Rounded.PlayArrow, true, Modifier.weight(1f)) { vm.play(source, tracks, 0) }
        PillButton("Shuffle", Icons.Rounded.Shuffle, false, Modifier.weight(1f)) { vm.shuffle(source, tracks) }
    }
}
