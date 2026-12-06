package app.luma.music.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import app.luma.music.data.db.playsIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.luma.music.data.db.TrackRow
import app.luma.music.playback.art
import app.luma.music.playback.artUri
import kotlinx.coroutines.flow.flowOf

@Composable
fun DetailScreen(vm: MainViewModel, d: Screen.Detail) {
    val rows by vm.library.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val playlistId = if (d.kind == ListKind.PLAYLIST) d.id.toLongOrNull() else null
    val itemsFlow = remember(playlistId) { playlistId?.let { vm.playlistItems(it) } ?: flowOf(emptyList()) }
    val plItems by itemsFlow.collectAsState(initial = emptyList())
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var renamingFolder by remember { mutableStateOf(false) }
    var pickAll by remember { mutableStateOf(false) }
    val playlists by vm.playlists.collectAsStateWithLifecycle()

    val list: List<TrackRow> = remember(rows, plItems, d, settings.mostPlayedPeriod) {
        if (playlistId != null) {
            val byKey = rows.associateBy { it.track.key }
            plItems.mapNotNull { byKey[it.trackKey] }
        } else vm.tracksFor(d.kind, d.id, rows)
    }
    val artistArt = remember(list) { if (d.kind == ListKind.ARTIST || d.kind == ListKind.ALBUM_ARTIST) (artistsOf(list).firstOrNull { it.name == d.title }?.art ?: list.groupBy { MainViewModel.albumKey(it.track) }.maxByOrNull { e -> e.value.sumOf { it.playsTotal ?: 0 } }?.value?.first()?.track?.art()) else null }
    val missing = if (playlistId != null) plItems.size - list.size else 0
    val tracks = remember(list) { list.map { it.track } }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        if (vm.selection.isNotEmpty()) SelectionBar(vm, list, fileMoves = d.kind == ListKind.FOLDER)
        else Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { vm.back() }
            Spacer(Modifier.weight(1f))
            Box {
                CircleIconButton(Icons.Rounded.MoreVert, "Options") { menu = true }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("Play next") }, { menu = false; vm.playNext(tracks) })
                    DropdownMenuItem({ Text("Add to queue") }, { menu = false; vm.addToQueue(tracks) })
                    DropdownMenuItem({ Text("Play in a new queue") }, { menu = false; vm.engine.playInNewQueue(d.title, tracks) })
                    DropdownMenuItem({ Text("Add all to playlist") }, { menu = false; pickAll = true })
                    DropdownMenuItem({ Text("Edit tags of all ${tracks.size}") }, { menu = false; vm.editTags(tracks.map { it.key }) })
                    DropdownMenuItem({ Text("Select songs") }, { menu = false; vm.selection.addAll(tracks.map { it.key }.take(1)) })
                    if (d.kind in setOf(ListKind.ALBUM, ListKind.ARTIST, ListKind.ALBUM_ARTIST, ListKind.PLAYLIST, ListKind.FOLDER, ListKind.GENRE)) {
                        val pinned = settings.pinned.any { Pin.decode(it)?.let { p -> p.kind == d.kind && p.id == d.id } == true }
                        DropdownMenuItem({ Text(if (pinned) "Unpin from Home" else "Pin to Home") }, { menu = false; vm.togglePin(Pin(d.kind, d.id, d.title)) })
                    }
                    DropdownMenuItem({ Text("Add to home screen") }, { menu = false; vm.pinShortcut(d.kind, d.id, d.title) })
                    if (d.kind == ListKind.FOLDER) {
                        DropdownMenuItem({ Text("Rename folder") }, { menu = false; renamingFolder = true })
                        DropdownMenuItem({ Text("Exclude this folder") }, { menu = false; vm.confirm("Hide \"${d.title}\" and its songs from the library?") { vm.excludeFolder(d.id) } })
                    }
                    if (playlistId == null) return@DropdownMenu
                    DropdownMenuItem({ Text("Rename") }, { menu = false; renaming = true }, leadingIcon = { androidx.compose.material3.Icon(Icons.Rounded.Edit, null) })
                    DropdownMenuItem({ Text("Delete playlist") }, { menu = false; vm.deletePlaylist(playlistId); vm.back() },
                        leadingIcon = { androidx.compose.material3.Icon(Icons.Rounded.Delete, null) })
                }
            }
        }

        val artistAlbums = remember(list, d) { if (d.kind == ListKind.ARTIST) albumsOf(list) else emptyList() }

        TrackList(
            vm, list, d.title, Modifier.fillMaxSize(),
            playsFor = { r -> if (d.kind == ListKind.MOST_PLAYED) r.playsIn(settings.mostPlayedPeriod) else r.playsTotal ?: 0 },
            subtitle = { r -> if (d.kind == ListKind.ALBUM) "${r.track.trackNo.takeIf { it > 0 }?.let { "$it · " } ?: ""}${formatTime(r.track.durationMs)}" else null },
            extraActions = { _, i ->
                if (playlistId == null) emptyList() else listOf(
                    MenuAction("Remove from playlist", Icons.Rounded.RemoveCircleOutline) { vm.removeFromPlaylist(playlistId, plItems.getOrNull(i)?.ordinal ?: -1) },
                )
            },
            onReorder = if (playlistId != null) ({ from, to -> vm.movePlaylistItem(playlistId, from, to) }) else null,
            empty = {
                when (d.kind) {
                    ListKind.PLAYLIST -> EmptyState(Icons.AutoMirrored.Rounded.PlaylistAdd, "This playlist is empty",
                        "Open a song's ⋮ menu and choose Add to playlist. To add several, long-press songs to select them first.", button = "Go to Library") { vm.selectTab(Tab.LIBRARY) }
                    ListKind.FAVOURITES -> EmptyState(Icons.Rounded.FavoriteBorder, "No favourites yet", "Tap the heart next to a song's title on Now Playing to keep it here.")
                    ListKind.MOST_PLAYED, ListKind.RECENTLY_PLAYED -> EmptyState(Icons.Rounded.History, "Nothing played yet",
                        "The songs you listen to will show up here.", button = "Shuffle all") { vm.shuffleAll() }
                    ListKind.NEVER_PLAYED -> EmptyState(Icons.Rounded.Celebration, "You've played everything", "Every song in your library has been played at least once.")
                    else -> EmptyState(Icons.Rounded.MusicNote, "No songs here", "Songs that belong here will show up by themselves.")
                }
            },
            header = {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    when (d.kind) {
                        ListKind.ARTIST, ListKind.ALBUM_ARTIST -> InitialsAvatar(d.title, size = 64.dp, art = artistArt)
                        else -> Artwork(list.firstOrNull()?.track?.art(), size = 64.dp, shape = MaterialTheme.shapes.medium,
                            fallback = Icons.Rounded.Album)
                    }
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(d.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val total = list.sumOf { it.track.durationMs }
                        Text(buildList {
                            add("${list.size} songs")
                            if (artistAlbums.isNotEmpty()) add("${artistAlbums.size} albums")
                            add(formatTime(total))
                            if (missing > 0) add("$missing missing")
                        }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (d.kind == ListKind.MOST_PLAYED) item {
                Row(Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(app.luma.music.data.PlayPeriod.WEEK to "This week", app.luma.music.data.PlayPeriod.MONTH to "This month",
                        app.luma.music.data.PlayPeriod.YEAR to "This year", app.luma.music.data.PlayPeriod.ALL to "All time").forEach { (p, label) ->
                        androidx.compose.material3.FilterChip(settings.mostPlayedPeriod == p, { vm.updateSettings { it.copy(mostPlayedPeriod = p) } },
                            { Text(label, maxLines = 1) }, shape = androidx.compose.foundation.shape.CircleShape, border = null)
                    }
                }
            }
            if (list.isNotEmpty()) item { PlayShuffleRow(vm, d.title, tracks) }
            if (artistAlbums.isNotEmpty()) {
                item {
                    SectionLabel("Albums") { ViewToggle(settings.artistAlbumsAsGrid) { g -> vm.updateSettings { it.copy(artistAlbumsAsGrid = g) } } }
                }
                if (settings.artistAlbumsAsGrid) {
                    val pairs = artistAlbums.chunked(2)
                    items(pairs.size) { i ->
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pairs[i].forEach { a -> Box(Modifier.weight(1f)) { AlbumTile(a) { vm.open(Screen.Detail(ListKind.ALBUM, a.key, a.name)) } } }
                            if (pairs[i].size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                } else items(artistAlbums.size) { i -> val a = artistAlbums[i]; AlbumRow(a) { vm.open(Screen.Detail(ListKind.ALBUM, a.key, a.name)) } }
                item { SectionLabel("Songs") }
            }
        }
        )
    }
    if (pickAll) PlaylistPicker(vm, tracks) { pickAll = false }
    if (renamingFolder) TextPrompt("Rename folder", d.title, { renamingFolder = false }) { vm.renameFolder(d.id, it) }
    if (renaming && playlistId != null) TextPrompt("Rename playlist", d.title, { renaming = false }) { vm.renamePlaylist(playlistId, it) }
}

