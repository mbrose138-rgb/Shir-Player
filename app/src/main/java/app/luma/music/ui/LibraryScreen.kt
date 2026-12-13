package app.luma.music.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.luma.music.data.AlbumSort
import app.luma.music.data.ArtistSort
import app.luma.music.data.GroupSort
import app.luma.music.data.SongSort
import app.luma.music.data.db.TrackRow
import app.luma.music.playback.art
import app.luma.music.playback.artUri

fun tabIcon(p: String): ImageVector = when (p) {
    "Songs" -> Icons.Rounded.MusicNote; "Albums" -> Icons.Rounded.Album; "Artists" -> Icons.Rounded.Mic
    "Album artists" -> Icons.Rounded.Groups; "Genres" -> Icons.Rounded.Category; "Folders" -> Icons.Rounded.Folder
    else -> Icons.AutoMirrored.Rounded.QueueMusic
}

val LIBRARY_PAGES = listOf("Songs", "Albums", "Artists", "Album artists", "Genres", "Folders", "Playlists")
/** All library tabs in the user's order (Settings → Library tabs). */
fun app.luma.music.data.AppSettings.libraryTabsOrdered(): List<String> =
    libraryTabOrder.filter { it in LIBRARY_PAGES } + LIBRARY_PAGES.filter { it !in libraryTabOrder }
/** The tabs actually shown. */
fun app.luma.music.data.AppSettings.libraryPagesShown(): List<String> = libraryTabsOrdered().filter { it !in hiddenLibraryTabs }.ifEmpty { listOf("Songs") }

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(vm: MainViewModel) {
    val rows by vm.library.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme
    val pages = remember(settings.hiddenLibraryTabs, settings.libraryTabOrder) { settings.libraryPagesShown() }
    val pageCount by androidx.compose.runtime.rememberUpdatedState(pages.size) // stays right when tabs are hidden/shown
    val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = vm.libraryPage.coerceIn(0, pages.lastIndex)) { pageCount }
    val chipRow = androidx.compose.foundation.lazy.rememberLazyListState()
    // keep chips, pager and the remembered page in step (tap a chip or swipe)
    // Only the settled page is written back, so a chip tap's slide past the tabs in between
    // never cancels itself and leaves the pager stuck half-way between two pages.
    LaunchedEffect(vm.libraryPage) {
        val t = vm.libraryPage
        if (t in pages.indices && (pager.settledPage != t || pager.currentPageOffsetFraction != 0f)) pager.animateScrollToPage(t)
    }
    LaunchedEffect(pager.settledPage) {
        if (vm.libraryPage != pager.settledPage) { vm.libraryPage = pager.settledPage; vm.selection.clear() }
    }
    LaunchedEffect(pager.currentPage) { chipRow.animateScrollToItem((pager.currentPage - 1).coerceAtLeast(0)) }
    // Safety net: if anything ever stops the pager between pages, snap to the nearest one
    LaunchedEffect(pager) {
        androidx.compose.runtime.snapshotFlow { pager.isScrollInProgress }.collect { moving ->
            if (!moving && kotlin.math.abs(pager.currentPageOffsetFraction) > 0.001f) {
                kotlinx.coroutines.delay(60)
                if (!pager.isScrollInProgress && kotlin.math.abs(pager.currentPageOffsetFraction) > 0.001f)
                    runCatching { pager.animateScrollToPage(pager.currentPage) }
            }
        }
    }
    var tabsMenu by remember { mutableStateOf(false) }
    if (tabsMenu) androidx.compose.material3.AlertDialog(onDismissRequest = { tabsMenu = false },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { tabsMenu = false }) { Text("Done") } },
        title = { Text("Library tabs") },
        text = { LibraryTabsEditor(vm, settings, Modifier.fillMaxWidth().heightIn(max = 460.dp), showIconsSwitch = true) })
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        // Multi-select works on Songs, Albums and Artists (long-press a tile)
        LaunchedEffect(vm.selection.isEmpty()) { if (vm.selection.isEmpty()) vm.selectedGroups.clear() }
        if (vm.selection.isNotEmpty()) SelectionBar(vm, rows)
        if (vm.selection.isEmpty()) TopNavBar(vm)
        if (vm.scanning) PixelProgressBar(Modifier.fillMaxWidth().padding(horizontal = 12.dp))
        Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            LazyRow(Modifier.weight(1f), state = chipRow, contentPadding = PaddingValues(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                itemsIndexed(pages) { i, p ->
                    val sel = pager.targetPage == i
                    val tabColor = if (sel) cs.primary else cs.surfaceContainerHigh
                    val tabText = if (sel) cs.onPrimary else cs.onSurface
                    if (settings.tabsAsIcons) {
                        Box(Modifier.size(38.dp).clip(CircleShape).background(tabColor)
                            .combinedClickable(onClick = { vm.libraryPage = i }, onLongClick = { tabsMenu = true }),
                            contentAlignment = Alignment.Center) {
                            Icon(tabIcon(p), tr(p), Modifier.size(19.dp), tint = tabText)
                        }
                    } else Box(Modifier.height(34.dp).clip(CircleShape).background(tabColor)
                            .combinedClickable(onClick = { vm.libraryPage = i }, onLongClick = { tabsMenu = true })
                            .padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                        Text(tr(p), style = MaterialTheme.typography.labelLarge, color = tabText)
                    }
                }
            }
        }
        // On the first tab, one more swipe towards the start goes back to Home
        val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
        val homeAt = with(androidx.compose.ui.platform.LocalDensity.current) { 80.dp.toPx() }
        androidx.compose.foundation.pager.HorizontalPager(pager,
            Modifier.fillMaxSize().pointerInput(rtl) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startPage = pager.currentPage
                    var dx = 0f; var dy = 0f
                    while (true) {
                        val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        val d = ch.positionChange(); dx += d.x; dy += d.y
                    }
                    val towardsStart = if (rtl) dx < 0 else dx > 0
                    if (startPage == 0 && !pager.canScrollBackward && towardsStart && kotlin.math.abs(dx) > homeAt && kotlin.math.abs(dx) > 2 * kotlin.math.abs(dy))
                        vm.selectTab(Tab.HOME)
                }
            }.padding(start = 10.dp, end = 10.dp, top = 8.dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(cs.surfaceContainerLow), beyondViewportPageCount = 1, key = { pages[it] }) { i ->
            val page = pages[i]
            if (rows.isEmpty() && page != "Playlists") { EmptyLibrary(vm); return@HorizontalPager }
            // Pull down at the top of any tab to look for new or changed music
            androidx.compose.runtime.CompositionLocalProvider(LocalScrollKey provides LocalScrollKey.current + "/" + page) {
            androidx.compose.material3.pulltorefresh.PullToRefreshBox(isRefreshing = vm.scanning, onRefresh = { vm.rescan() }, modifier = Modifier.fillMaxSize()) {
                when (page) {
                    "Songs" -> SongsPage(vm, rows)
                    "Albums" -> AlbumsPage(vm, rows)
                    "Artists" -> ArtistsPage(vm, rows)
                    "Album artists" -> GroupPage(vm, rows, ListKind.ALBUM_ARTIST, "album artists") { listOf(it.track.albumArtist.ifEmpty { it.track.artist }) }
                    "Genres" -> GroupPage(vm, rows, ListKind.GENRE, "genres") { listOf(it.track.genre) }
                    "Folders" -> FoldersPage(vm, rows)
                    else -> PlaylistsPage(vm)
                }
            }
            }
        }
    }
}

/** "48 artists · Most songs ▾" row: tap the label for sort options; optional trailing view switch. */
@Composable
fun <T : Enum<T>> SortHeader(count: String, options: List<T>, current: T, reverse: Boolean, label: (T) -> String,
                             onPick: (T, Boolean) -> Unit, trailing: (@Composable () -> Unit)? = null,
                             /** When set, this goes on the left (e.g. Shuffle) and sorting becomes a round button on the right. */
                             leading: (@Composable () -> Unit)? = null) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) Box(Modifier.weight(1f)) { leading() }
        Box(if (leading != null) Modifier else Modifier.weight(1f)) {
            if (leading != null) CircleIconButton(Icons.AutoMirrored.Rounded.Sort, "Sort: ${label(current)}, $count") { open = true }
            else Row(Modifier.clip(CircleShape).clickable { open = true }.padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("$count · ${label(current)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Icon(if (reverse) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward, "Sort", Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            DropdownMenu(open, { open = false }) {
                options.forEach { o ->
                    DropdownMenuItem(text = { Text(label(o) + if (o == current) (if (reverse) "  ↑" else "  ↓") else "") },
                        onClick = { onPick(o, if (o == current) !reverse else false); open = false })
                }
            }
        }
        trailing?.invoke()
    }
}

@Composable
private fun EmptyLibrary(vm: MainViewModel) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        if (vm.scanning) { PixelLoading(caption = "Looking for music on this phone…"); return@Column }
        EmptyState(Icons.Rounded.LibraryMusic, "Your library is empty",
            "Scan this phone for music files. Songs in your Music and Download folders are found by themselves. Nothing leaves the device.",
            button = "Scan for music") { vm.rescan() }
        vm.lastScan?.let { Text("Found ${it.found} songs", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun SongsPage(vm: MainViewModel, rows: List<TrackRow>) {
    val st by vm.settings.collectAsStateWithLifecycle()
    val sorted by vm.songsSorted.collectAsStateWithLifecycle()
    TrackList(vm, sorted, "All songs", quickSearch = false, header = {
        if (rows.isNotEmpty()) item(key = "tip") { OneTimeTip(vm, listOf("select" to "Long-press a song to select several at once")) }
        item {
            SortHeader("${rows.size} songs", SongSort.entries, st.songSort, st.songSortReverse, { it.label() }, { o, r -> vm.updateSettings { it.copy(songSort = o, songSortReverse = r) } },
                leading = { PillButton("Shuffle ${rows.size}", Icons.Rounded.Shuffle, false) { vm.shuffle("All songs", vm.musicOnly(sorted.map { it.track })) } })
        }
    })
}

fun SongSort.label() = when (this) {
    SongSort.TITLE -> "Title"; SongSort.ARTIST -> "Artist"; SongSort.ALBUM -> "Album"; SongSort.DATE_ADDED -> "Date added"
    SongSort.DATE_MODIFIED -> "Date modified"; SongSort.DURATION -> "Duration"; SongSort.MOST_PLAYED -> "Most played"
    SongSort.LAST_PLAYED -> "Last played"; SongSort.FILE_NAME -> "File name"; SongSort.YEAR -> "Year"
    SongSort.LEAST_PLAYED -> "Least played"; SongSort.FOLDER_PATH -> "Folder path"
}
fun AlbumSort.label() = when (this) { AlbumSort.NAME -> "Name"; AlbumSort.ARTIST -> "Artist"; AlbumSort.ALBUM_ARTIST -> "Album artist"; AlbumSort.COMPOSER -> "Composer"; AlbumSort.YEAR -> "Year"; AlbumSort.SONGS -> "Most songs"; AlbumSort.PLAYS -> "Most played"; AlbumSort.DATE_ADDED -> "Recently added" }
fun ArtistSort.label() = when (this) { ArtistSort.NAME -> "Name"; ArtistSort.SONGS -> "Most songs"; ArtistSort.ALBUMS -> "Most albums"; ArtistSort.PLAYS -> "Most played" }
fun GroupSort.label() = when (this) { GroupSort.NAME -> "Name"; GroupSort.SONGS -> "Most songs"; GroupSort.PLAYS -> "Most played" }

data class AlbumInfo(val key: String, val name: String, val artist: String, val year: Int, val count: Int, val art: Any?, val plays: Int = 0, val added: Long = 0,
    val trackArtist: String = "", val composer: String = "")

fun albumsOf(rows: List<TrackRow>): List<AlbumInfo> = rows.groupBy { MainViewModel.albumKey(it.track) }.map { (k, l) ->
    val t = l.first().track
    AlbumInfo(k, t.album.ifEmpty { "Unknown album" }, t.albumArtist.ifEmpty { t.artist }.ifEmpty { "Unknown artist" },
        l.maxOf { it.track.year }, l.size, t.art(), l.sumOf { it.playsTotal ?: 0 }, l.maxOf { it.track.dateAdded },
        t.artist.ifEmpty { "Unknown artist" }, l.firstOrNull { it.track.composer.isNotEmpty() }?.track?.composer.orEmpty())
}.sortedBy { MainViewModel.sortKey(it.name) }

fun sortAlbums(l: List<AlbumInfo>, sort: AlbumSort, reverse: Boolean): List<AlbumInfo> {
    val r = when (sort) {
        AlbumSort.NAME -> l.sortedBy { MainViewModel.sortKey(it.name) }
        AlbumSort.ARTIST -> l.sortedWith(compareBy({ MainViewModel.sortKey(it.trackArtist) }, { MainViewModel.sortKey(it.name) }))
        AlbumSort.ALBUM_ARTIST -> l.sortedWith(compareBy({ MainViewModel.sortKey(it.artist) }, { MainViewModel.sortKey(it.name) }))
        AlbumSort.COMPOSER -> l.sortedWith(compareBy({ it.composer.isEmpty() }, { MainViewModel.sortKey(it.composer) }, { MainViewModel.sortKey(it.name) }))
        AlbumSort.YEAR -> l.sortedByDescending { it.year }
        AlbumSort.SONGS -> l.sortedByDescending { it.count }
        AlbumSort.PLAYS -> l.sortedByDescending { it.plays }
        AlbumSort.DATE_ADDED -> l.sortedByDescending { it.added }
    }
    return if (reverse) r.reversed() else r
}

@Composable
private fun AlbumsPage(vm: MainViewModel, rows: List<TrackRow>) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val albums by vm.albumsSorted.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(albums, query) { albums.filter { matchesQuery(query, it.name, it.artist, it.trackArtist) } }
    Column {
        ListSearch(query, { query = it }, "Search ${albums.size} albums")
        SortHeader("${albums.size} albums", AlbumSort.entries, settings.albumSort, settings.albumSortReverse, { it.label() },
            { o, r -> vm.updateSettings { it.copy(albumSort = o, albumSortReverse = r) } }) {
            ViewToggle(settings.albumsAsGrid) { g -> vm.updateSettings { it.copy(albumsAsGrid = g) } }
        }
        if (shown.isEmpty() && query.isNotBlank()) NoMatches(query)
        AlbumCollection(vm, shown, settings.albumsAsGrid, Modifier.fillMaxSize())
    }
}

/** Albums as a 2-column square grid or as rows; used by the Albums tab and artist pages. */
@Composable
fun AlbumCollection(vm: MainViewModel, albums: List<AlbumInfo>, grid: Boolean, modifier: Modifier = Modifier) {
    val open = { a: AlbumInfo -> vm.open(Screen.Detail(ListKind.ALBUM, a.key, a.name)) }
    val cols by vm.settings.collectAsStateWithLifecycle()
    val gridState = rememberKeptGridState("albumGrid")
    val listState = rememberKeptListState("albumList")
    val letter = { i: Int -> scrollLetter(albums.getOrNull(i)?.name ?: "") }
    Box(modifier) {
    if (grid) LazyVerticalGrid(
        if (cols.albumGridColumns >= 2) GridCells.Fixed(cols.albumGridColumns) else GridCells.Adaptive(minSize = 108.dp), Modifier.fillMaxSize(), state = gridState, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 144.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { items(albums, key = { it.key }) { a -> AlbumTile(a, vm.groupSelected(ListKind.ALBUM, a.key), { vm.toggleGroup(ListKind.ALBUM, a.key) }) { if (vm.selection.isNotEmpty()) vm.toggleGroup(ListKind.ALBUM, a.key) else open(a) } } }
    else LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = ListBottomPadding) { items(albums, key = { it.key }) { a -> AlbumRow(a, vm.groupSelected(ListKind.ALBUM, a.key), { vm.toggleGroup(ListKind.ALBUM, a.key) }) { if (vm.selection.isNotEmpty()) vm.toggleGroup(ListKind.ALBUM, a.key) else open(a) } } }
    if (albums.size > 20) { if (grid) FastScroller(gridState, albums.size, letter, Modifier.align(Alignment.CenterEnd)) else FastScroller(listState, albums.size, letter, Modifier.align(Alignment.CenterEnd)) }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun AlbumTile(a: AlbumInfo, selected: Boolean = false, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    Column(Modifier.clip(MaterialTheme.shapes.medium).combinedClickable(onClick = onClick, onLongClick = onLongClick)
        .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)) {
        Box {
            Artwork(a.art, shape = MaterialTheme.shapes.medium, fallback = Icons.Rounded.Album)
            if (selected) SelectedMark(Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
        Text(a.name, Modifier.padding(top = 5.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${a.artist} · ${a.count}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun AlbumRow(a: AlbumInfo, selected: Boolean = false, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(if (selected) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
        .combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box {
            Artwork(a.art, size = 46.dp, fallback = Icons.Rounded.Album)
            if (selected) SelectedMark(Modifier.align(Alignment.BottomEnd))
        }
        Column(Modifier.padding(start = 10.dp)) {
            Text(a.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(a.artist, "${a.count} songs", a.year.takeIf { it > 0 }?.toString()).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

data class ArtistInfo(val name: String, val songs: Int, val plays: Int, val share: Float, val albums: Int = 0, val art: Any? = null)

fun artistsOf(rows: List<TrackRow>): List<ArtistInfo> {
    val totalPlays = rows.sumOf { it.playsTotal ?: 0 }.coerceAtLeast(1)
    val songs = HashMap<String, Int>(); val plays = HashMap<String, Int>(); val albums = HashMap<String, MutableSet<String>>()
    // Per artist and album: plays and one artwork, so the artist shows the art of their most-played album (else any album with art)
    val albumPlays = HashMap<String, HashMap<String, Int>>(); val albumArt = HashMap<String, HashMap<String, Any>>()
    rows.forEach { r -> MainViewModel.splitArtists(r.track.artist).forEach { a ->
        songs[a] = (songs[a] ?: 0) + 1; plays[a] = (plays[a] ?: 0) + (r.playsTotal ?: 0)
        albums.getOrPut(a) { HashSet() }.add(r.track.album)
        val ak = MainViewModel.albumKey(r.track)
        val ap = albumPlays.getOrPut(a) { HashMap() }; ap[ak] = (ap[ak] ?: 0) + (r.playsTotal ?: 0)
        albumArt.getOrPut(a) { HashMap() }.putIfAbsent(ak, r.track.art())
    } }
    return songs.map { (n, c) ->
        val best = albumArt[n]?.keys?.maxByOrNull { albumPlays[n]?.get(it) ?: 0 }
        ArtistInfo(n, c, plays[n] ?: 0, (plays[n] ?: 0) / totalPlays.toFloat(), albums[n]?.size ?: 0, best?.let { albumArt[n]?.get(it) })
    }
}

fun sortArtists(l: List<ArtistInfo>, sort: ArtistSort, reverse: Boolean): List<ArtistInfo> {
    val r = when (sort) {
        ArtistSort.NAME -> l.sortedBy { MainViewModel.sortKey(it.name) }
        ArtistSort.SONGS -> l.sortedByDescending { it.songs }
        ArtistSort.ALBUMS -> l.sortedByDescending { it.albums }
        ArtistSort.PLAYS -> l.sortedByDescending { it.plays }
    }
    return if (reverse) r.reversed() else r
}

@Composable
private fun ArtistsPage(vm: MainViewModel, rows: List<TrackRow>) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val artists by vm.artistsSorted.collectAsStateWithLifecycle()
    val open = { a: ArtistInfo -> vm.open(Screen.Detail(ListKind.ARTIST, a.name, a.name.ifEmpty { "Unknown artist" })) }
    var query by rememberSaveable { mutableStateOf("") }
    val all = artists
    val artistsShown = remember(all, query) { all.filter { matchesQuery(query, it.name) } }
    Column {
        ListSearch(query, { query = it }, "Search ${all.size} artists")
        SortHeader("${artists.size} artists", ArtistSort.entries, settings.artistSort, settings.artistSortReverse, { it.label() },
            { o, r -> vm.updateSettings { it.copy(artistSort = o, artistSortReverse = r) } }) {
            ViewToggle(settings.artistsAsGrid) { g -> vm.updateSettings { it.copy(artistsAsGrid = g) } }
        }
        val artistGrid = rememberKeptGridState("artistGrid")
        val artistList = rememberKeptListState("artistList")
        val artistLetter = { i: Int -> scrollLetter(artistsShown.getOrNull(i)?.name ?: "") }
        Box(Modifier.fillMaxSize()) {
        if (settings.artistsAsGrid) LazyVerticalGrid(
            GridCells.Adaptive(minSize = 108.dp), Modifier.fillMaxSize(), state = artistGrid, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 144.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(artistsShown, key = { it.name }) { a ->
                val sel = vm.groupSelected(ListKind.ARTIST, a.name)
                Column(Modifier.clip(MaterialTheme.shapes.medium).background(if (sel) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                    .combinedClickable(onClick = { if (vm.selection.isNotEmpty()) vm.toggleGroup(ListKind.ARTIST, a.name) else open(a) },
                        onLongClick = { vm.toggleGroup(ListKind.ARTIST, a.name) }), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box {
                        InitialsAvatar(a.name.ifEmpty { "?" }, size = null, art = a.art)
                        if (sel) SelectedMark(Modifier.align(Alignment.TopEnd).padding(6.dp))
                    }
                    Text(a.name.ifEmpty { "Unknown artist" }, Modifier.padding(top = 5.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${a.songs} songs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else LazyColumn(Modifier.fillMaxSize(), state = artistList, contentPadding = ListBottomPadding) {
            if (artistsShown.isEmpty() && query.isNotBlank()) item { NoMatches(query) }
            items(artistsShown, key = { it.name }) { a ->
                val sel = vm.groupSelected(ListKind.ARTIST, a.name)
                Row(Modifier.fillMaxWidth().background(if (sel) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                    .combinedClickable(onClick = { if (vm.selection.isNotEmpty()) vm.toggleGroup(ListKind.ARTIST, a.name) else open(a) },
                        onLongClick = { vm.toggleGroup(ListKind.ARTIST, a.name) }).padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        InitialsAvatar(a.name.ifEmpty { "?" }, art = a.art)
                        if (sel) SelectedMark(Modifier.align(Alignment.BottomEnd))
                    }
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(a.name.ifEmpty { "Unknown artist" }, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${a.songs} songs · ${a.albums} albums · ${"%.0f".format(a.share * 100)}% of plays", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(3.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
                            Box(Modifier.fillMaxWidth(a.share.coerceIn(0f, 1f)).height(3.dp).background(MaterialTheme.colorScheme.primary))
                        }
                    }
                }
            }
        }
        if (artistsShown.size > 20) { if (settings.artistsAsGrid) FastScroller(artistGrid, artistsShown.size, artistLetter, Modifier.align(Alignment.CenterEnd))
            else FastScroller(artistList, artistsShown.size, artistLetter, Modifier.align(Alignment.CenterEnd)) }
        }
    }
}

@Composable
private fun GroupPage(vm: MainViewModel, rows: List<TrackRow>, kind: ListKind, noun: String, keysOf: (TrackRow) -> List<String>) {
    val st by vm.settings.collectAsStateWithLifecycle()
    val groups = remember(rows, st.genreSort, st.genreSortReverse) {
        val g = rows.flatMap { r -> keysOf(r).map { it to r } }.groupBy({ it.first }, { it.second })
            .map { (k, l) -> Triple(k, l, l.sumOf { it.playsTotal ?: 0 }) }
        val sorted = when (st.genreSort) {
            GroupSort.NAME -> g.sortedBy { MainViewModel.sortKey(it.first) }
            GroupSort.SONGS -> g.sortedByDescending { it.second.size }
            GroupSort.PLAYS -> g.sortedByDescending { it.third }
        }
        if (st.genreSortReverse) sorted.reversed() else sorted
    }
    var query by rememberSaveable(noun) { mutableStateOf("") }
    val shownGroups = remember(groups, query) { groups.filter { matchesQuery(query, it.first) } }
    val groupState = rememberKeptListState("group")
    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize(), state = groupState, contentPadding = ListBottomPadding) {
        item { ListSearch(query, { query = it }, "Search ${groups.size} $noun") }
        item { SortHeader("${groups.size} $noun", GroupSort.entries, st.genreSort, st.genreSortReverse, { it.label() },
            { o, r -> vm.updateSettings { it.copy(genreSort = o, genreSortReverse = r) } }) }
        if (shownGroups.isEmpty() && query.isNotBlank()) item { NoMatches(query) }
        items(shownGroups, key = { it.first }) { (name, l, _) ->
            Row(Modifier.fillMaxWidth().clickable { vm.open(Screen.Detail(kind, name, name.ifEmpty { "Unknown" })) }
                .padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                // Album artists: the art of their most-played album
                val groupArt = remember(l) {
                    l.groupBy { MainViewModel.albumKey(it.track) }.maxByOrNull { e -> e.value.sumOf { it.playsTotal ?: 0 } }?.value?.first()?.track?.art()
                }
                if (kind == ListKind.ALBUM_ARTIST) InitialsAvatar(name.ifEmpty { "?" }, size = 46.dp, art = groupArt) else Artwork(l.first().track.art(), size = 46.dp)
                Column(Modifier.padding(start = 10.dp)) {
                    Text(name.ifEmpty { "Unknown" }, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${l.size} songs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (shownGroups.size > 20) FastScroller(groupState, shownGroups.size, { i -> scrollLetter(shownGroups.getOrNull(i)?.first ?: "") }, Modifier.align(Alignment.CenterEnd))
    }
}

private fun commonFolder(folders: List<String>): String {
    if (folders.isEmpty()) return ""
    var prefix = folders.first().split('/')
    folders.forEach { f -> val s = f.split('/'); var i = 0; while (i < prefix.size && i < s.size && prefix[i] == s[i]) i++; prefix = prefix.take(i) }
    return prefix.joinToString("/")
}

/** The storage a folder lives on: the phone's own storage or a memory card's top folder. */
private fun volumeRootOf(f: String): String? = when {
    f.startsWith("/storage/emulated/0") -> "/storage/emulated/0"
    f.startsWith("/storage/") -> "/storage/" + f.removePrefix("/storage/").substringBefore('/')
    else -> null
}

/** The name Android gives a storage, e.g. "Internal shared storage" or "SanDisk SD card". */
private fun storageName(ctx: android.content.Context, root: String): String {
    val internal = root == "/storage/emulated/0"
    val named = runCatching {
        ctx.getSystemService(android.os.storage.StorageManager::class.java)?.getStorageVolume(java.io.File(root))?.getDescription(ctx)
    }.getOrNull()?.takeIf { it.isNotBlank() }
    return named ?: if (internal) "Internal storage" else "SD card"
}

@Composable
private fun FoldersPage(vm: MainViewModel, rows: List<TrackRow>) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val folders = remember(rows) { rows.map { it.track.folder }.distinct() }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // Phone storage and memory card shown by name instead of /storage/emulated/0 and /storage/1A2B-3C4D
    val volumes = remember(folders) { folders.mapNotNull { volumeRootOf(it) }.distinct().sortedBy { if (it == "/storage/emulated/0") "" else it } }
    val volName = remember(volumes) { volumes.associateWith { storageName(ctx, it) } }
    fun pretty(f: String): String = volumes.firstOrNull { f == it || f.startsWith("$it/") }?.let { v -> volName[v] + f.removePrefix(v) } ?: f
    if (!settings.foldersAsTree) {
        var query by rememberSaveable { mutableStateOf("") }
        val counts = remember(rows) { rows.groupingBy { it.track.folder }.eachCount() }
        LazyColumn(Modifier.fillMaxSize(), state = rememberKeptListState("folders"), contentPadding = ListBottomPadding) {
            item { ListSearch(query, { query = it }, "Search ${folders.size} folders") }
            item {
                SortHeader("${folders.size} folders", GroupSort.entries, settings.folderSort, settings.folderSortReverse, { it.label() },
                    { o, r -> vm.updateSettings { it.copy(folderSort = o, folderSortReverse = r) } }) {
                    TextButton({ vm.updateSettings { it.copy(foldersAsTree = true) } }) { Text("Tree view") }
                }
            }
            val plays = rows.groupBy { it.track.folder }.mapValues { e -> e.value.sumOf { it.playsTotal ?: 0 } }
            val ordered = when (settings.folderSort) {
                GroupSort.NAME -> folders.sortedBy { it.substringAfterLast('/').lowercase() }
                GroupSort.SONGS -> folders.sortedByDescending { counts[it] ?: 0 }
                GroupSort.PLAYS -> folders.sortedByDescending { plays[it] ?: 0 }
            }.let { if (settings.folderSortReverse) it.reversed() else it }
                .filter { matchesQuery(query, it.substringAfterLast('/'), it) }
            if (ordered.isEmpty() && query.isNotBlank()) item { NoMatches(query) }
            items(ordered) { f ->
                FolderRow(f.substringAfterLast('/'), "${counts[f]} songs · ${pretty(f.substringBeforeLast('/'))}") {
                    vm.open(Screen.Detail(ListKind.FOLDER, f, f.substringAfterLast('/')))
                }
            }
        }
        return
    }
    FolderTree(vm, rows, null)
}

/**
 * One level of the folder tree. The Library tab shows the top level ([path] = null); tapping a folder opens it
 * as its own page (slides in like an artist page, with a back button), so there is no ".." row.
 */
@Composable
fun FolderTree(vm: MainViewModel, rows: List<TrackRow>, path: String?) {
    val folders = remember(rows) { rows.map { it.track.folder }.distinct() }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val volumes = remember(folders) { folders.mapNotNull { volumeRootOf(it) }.distinct().sortedBy { if (it == "/storage/emulated/0") "" else it } }
    val volName = remember(volumes) { volumes.associateWith { storageName(ctx, it) } }
    fun pretty(f: String): String = volumes.firstOrNull { f == it || f.startsWith("$it/") }?.let { v -> volName[v] + f.removePrefix(v) } ?: f
    val root = remember(folders) { commonFolder(folders) }
    // Music on both the phone and a memory card: the top level lists the two storages by name
    val multi = volumes.size > 1
    val atTop = multi && path == null
    val cur = path ?: root
    val children = remember(folders, cur, atTop) {
        if (atTop) emptyList()
        else folders.filter { it.startsWith("$cur/") }.map { it.removePrefix("$cur/").substringBefore('/') }.distinct().sortedBy { it.lowercase() }
    }
    val here = remember(rows, cur, atTop) { if (atTop) emptyList() else rows.filter { it.track.folder == cur }.sortedBy { it.track.path.substringAfterLast('/').lowercase() } }
    fun openFolder(full: String, name: String) = vm.open(Screen.FolderTree(full, name))
    TrackList(vm, here, cur.substringAfterLast('/').ifEmpty { "Folder" }, Modifier.fillMaxSize(),
        subtitle = { it.track.path.substringAfterLast('/') },
        // A folder that only holds other folders has no songs of its own: show nothing rather than "No songs here"
        empty = {},
        header = {
        if (path == null) item {
            SectionLabel(if (atTop) tr("Storage") else if (volumes.any { cur == it || cur.startsWith("$it/") }) pretty(cur)
                else cur.removePrefix(root).ifEmpty { "/" }.let { if (it.startsWith("/")) it else "/$it" }) {
                TextButton({ vm.updateSettings { it.copy(foldersAsTree = false) } }) { Text("Flat view") }
            }
        }
        if (atTop) items(volumes) { v ->
            val n = rows.count { it.track.folder == v || it.track.folder.startsWith("$v/") }
            FolderRow(volName[v] ?: v, "$n songs", if (v == "/storage/emulated/0") Icons.Rounded.PhoneAndroid else Icons.Rounded.SdCard) { openFolder(v, volName[v] ?: v) }
        }
        items(children) { c ->
            val full = "$cur/$c"
            val n = rows.count { it.track.folder == full || it.track.folder.startsWith("$full/") }
            FolderRow(c, "$n songs") { openFolder(full, c) }
        }
        if (here.isNotEmpty() && children.isNotEmpty()) item { SectionLabel("${here.size} songs here") }
    })
}

/** A folder opened from the folder tree: its own page with a back button, like an artist or album. */
@Composable
fun FolderTreeScreen(vm: MainViewModel, sc: Screen.FolderTree) {
    val rows by vm.library.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        if (vm.selection.isNotEmpty()) SelectionBar(vm, rows.filter { it.track.folder == sc.path }, fileMoves = true)
        else Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { vm.back() }
            Text(sc.name, Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        FolderTree(vm, rows, sc.path)
    }
}

@Composable
private fun FolderRow(name: String, sub: String, icon: ImageVector = Icons.Rounded.Folder, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        }
        Column(Modifier.padding(start = 10.dp)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PlaylistsPage(vm: MainViewModel) {
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val counts by vm.playlistCounts.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val auto = listOf(
        Triple(ListKind.FAVOURITES, "Favourites", Icons.Rounded.Favorite),
        Triple(ListKind.MOST_PLAYED, "Most played", Icons.AutoMirrored.Rounded.TrendingUp),
        Triple(ListKind.RECENTLY_PLAYED, "Recently played", Icons.Rounded.History),
        Triple(ListKind.RECENTLY_ADDED, "Recently added", Icons.Rounded.NewReleases),
        Triple(ListKind.NEVER_PLAYED, "Never played", Icons.Rounded.VisibilityOff),
    )
    val autoShown = auto.filter { matchesQuery(query, it.second) }
    val listsShown = playlists.filter { matchesQuery(query, it.name) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = ListBottomPadding) {
        item { ListSearch(query, { query = it }, "Search playlists") }
        if (autoShown.isEmpty() && listsShown.isEmpty() && query.isNotBlank()) item { NoMatches(query) }
        if (autoShown.isNotEmpty()) item { SectionLabel("Automatic") }
        items(autoShown) { (k, name, icon) -> FolderRow(name, "Updates by itself", icon) { vm.open(Screen.Detail(k, "", name)) } }
        item { SectionLabel("Your playlists") { TextButton({ creating = true }) { Icon(Icons.Rounded.Add, null); Text("New") } } }
        if (playlists.isEmpty() && query.isBlank()) item(key = "no-playlists") {
            EmptyState(Icons.AutoMirrored.Rounded.PlaylistPlay, "No playlists yet", "Make one with New, or add songs from their ⋮ menu.", button = "New playlist") { creating = true }
        }
        items(listsShown, key = { it.id }) { p ->
            FolderRow(p.name, "${counts[p.id] ?: 0} songs", Icons.AutoMirrored.Rounded.PlaylistPlay) {
                vm.open(Screen.Detail(ListKind.PLAYLIST, p.id.toString(), p.name))
            }
        }
    }
    if (creating) TextPrompt("New playlist", "", { creating = false }) { vm.createPlaylist(it, emptyList()) }
}


/** Small tick shown on a selected album or artist. */
@Composable
private fun SelectedMark(modifier: Modifier = Modifier) {
    Icon(Icons.Rounded.CheckCircle, "Selected", modifier.size(22.dp).background(MaterialTheme.colorScheme.surface, CircleShape),
        tint = MaterialTheme.colorScheme.primary)
}
