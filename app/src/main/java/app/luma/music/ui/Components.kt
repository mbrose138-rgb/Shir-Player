package app.luma.music.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.luma.music.data.db.PlaylistEntity
import app.luma.music.data.db.TrackEntity
import app.luma.music.data.db.TrackRow
import app.luma.music.playback.art
import app.luma.music.playback.artUri
import coil.compose.AsyncImage
import coil.request.ImageRequest

/**
 * Square artwork. Always 1:1 and centre-cropped (never stretched); requested at its
 * on-screen pixel size so it's sharp on a 400x960 panel without wasting RAM.
 */
@Composable
fun Artwork(
    model: Any?,
    modifier: Modifier = Modifier,
    size: Dp? = null,
    shape: Shape = MaterialTheme.shapes.small,
    fallback: ImageVector = Icons.Rounded.MusicNote,
    /** width / height of the frame; the image is centre-cropped into it, never stretched. */
    aspect: Float = 1f,
    /** Fixed decode size in pixels (the player uses one size everywhere so the picture is ready in memory). */
    requestPx: Int? = null,
) {
    val ctx = LocalContext.current
    val px = requestPx ?: with(LocalDensity.current) { (size ?: 320.dp).roundToPx() }
    val m = (if (size != null) modifier.width(size) else modifier.fillMaxWidth()).aspectRatio(aspect).clip(shape)
    // No artwork: a soft two-tone gradient from the theme (each song/album gets its own angle and mix) with the icon on top
    val cs = MaterialTheme.colorScheme
    val seed = (model?.toString()?.hashCode() ?: 0)
    val pair = when (Math.floorMod(seed, 3)) { 0 -> cs.primaryContainer to cs.tertiaryContainer; 1 -> cs.secondaryContainer to cs.primaryContainer; else -> cs.tertiaryContainer to cs.secondaryContainer }
    val brush = if (Math.floorMod(seed shr 3, 2) == 0) androidx.compose.ui.graphics.Brush.linearGradient(listOf(pair.first, pair.second))
        else androidx.compose.ui.graphics.Brush.radialGradient(listOf(pair.second, pair.first))
    Box(m.background(brush), contentAlignment = Alignment.Center) {
        Icon(fallback, null, tint = cs.onPrimaryContainer.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxSize(0.42f))
        // No embedded art: fall back to cover.jpg / folder.jpg in the song's folder
        var alt by remember(model) { mutableStateOf<Any?>(null) }
        if (model != null) AsyncImage(
            model = ImageRequest.Builder(ctx).data(alt ?: model).size(px).crossfade(size == null || size > 100.dp).allowRgb565(size != null && size <= 100.dp).build(),
            onError = { if (alt == null) FolderArt.find(model)?.let { alt = it } },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** Initials avatar used for artists (no artist photos without an online source). */
@Composable
fun InitialsAvatar(name: String, modifier: Modifier = Modifier, size: Dp? = 48.dp, art: Any? = null) {
    if (art != null) {
        val am = (if (size != null) modifier.size(size) else modifier.fillMaxWidth()).aspectRatio(1f)
        Artwork(art, am, shape = CircleShape)
        return
    }
    val hues = listOf(0xFF3E5560, 0xFF5C3B3B, 0xFF384A33, 0xFF4A3F5E, 0xFF5E4B2A, 0xFF4B6470)
    val bg = Color(hues[(name.hashCode() and 0x7fffffff) % hues.size])
    val initials = name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "?" }
    val m = (if (size != null) modifier.size(size) else modifier.fillMaxWidth()).aspectRatio(1f).clip(CircleShape)
    Box(m.background(bg), contentAlignment = Alignment.Center) {
        Text(initials, color = Color.White.copy(alpha = 0.88f),
            style = if (size != null && size < 64.dp) MaterialTheme.typography.titleSmall else MaterialTheme.typography.headlineSmall)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackRowItem(
    row: TrackRow,
    subtitle: String = listOf(row.track.artist.ifEmpty { "Unknown artist" }, formatTime(row.track.durationMs)).joinToString(" · "),
    selected: Boolean = false,
    playing: Boolean = false,
    selectionMode: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    plays: Int = row.playsTotal ?: 0,
    /** False while paused: the bars stand still. */
    moving: Boolean = true,
    /** Shown before the ⋮ button, e.g. a drag handle in playlists. */
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMenu: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val view = androidx.compose.ui.platform.LocalView.current
    val haptics = LocalListStyle.current.haptics
    val cards = LocalListStyle.current.cards
    Row(
        Modifier.fillMaxWidth()
            .then(if (cards) Modifier.padding(horizontal = 8.dp, vertical = 2.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)) else Modifier)
            .background(if (selected) cs.secondaryContainer else if (cards) cs.surfaceContainer else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = {
                if (haptics) view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                onLongClick()
            })
            .padding(start = 12.dp, end = 2.dp, top = if (LocalListStyle.current.compact) 2.dp else 5.dp, bottom = if (LocalListStyle.current.compact) 2.dp else 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        val style = LocalListStyle.current
        if (style.showArt) Box {
            Artwork(row.track.art(), size = if (style.compact) 36.dp else 46.dp)
            if (selected) Icon(Icons.Rounded.CheckCircle, null, tint = cs.primary,
                modifier = Modifier.align(Alignment.BottomEnd).size(18.dp).background(cs.surface, CircleShape))
        }
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(row.track.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge, color = if (playing) cs.primary else cs.onSurface)
            if (row.track.key in style.broken) Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ErrorOutline, null, Modifier.size(14.dp), tint = cs.error)
                Text(" " + tr("Couldn't be played last time"), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = cs.error)
            } else Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        if (playing && !selectionMode) PlayingBars(cs.primary, Modifier.padding(end = 4.dp), moving)
        if (style.showPlays && plays > 0) Text("$plays", Modifier.padding(end = 2.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).background(cs.surfaceVariant).padding(horizontal = 7.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1)
        trailing?.invoke()
        if (!selectionMode) IconButton(onClick = onMenu, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Rounded.MoreVert, "More", tint = cs.onSurfaceVariant)
        } else Spacer(Modifier.width(10.dp))
    }
}

/**
 * One-time tips: shows the first tip in [tips] (id to text) that hasn't been closed yet. Closing it with ✕
 * means it never comes back. Nothing shows during the welcome screens.
 */
@Composable
fun OneTimeTip(vm: MainViewModel, tips: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    val st by vm.settings.collectAsStateWithLifecycle()
    if (!st.onboardingDone || vm.showWelcome) return
    val (id, text) = tips.firstOrNull { it.first !in st.tipsSeen } ?: return
    val cs = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(16.dp), color = cs.primaryContainer, contentColor = cs.onPrimaryContainer,
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Row(Modifier.padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Lightbulb, null, Modifier.size(18.dp))
            Text(tr(text), Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium)
            IconButton({ vm.updateSettings { it.copy(tipsSeen = it.tipsSeen + id) } }, Modifier.size(40.dp)) {
                Icon(Icons.Rounded.Close, tr("Got it"), Modifier.size(18.dp))
            }
        }
    }
}

/** A friendly empty screen: an icon in a soft circle, a heading, a line of help and (optionally) a button. */
@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier, button: String? = null, onButton: () -> Unit = {}) {
    val cs = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(76.dp).clip(CircleShape).background(cs.secondaryContainer), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(36.dp), tint = cs.onSecondaryContainer)
        }
        Text(tr(title), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(tr(body), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (button != null) androidx.compose.material3.FilledTonalButton(onButton, Modifier.padding(top = 18.dp)) { Text(tr(button)) }
    }
}

/** List appearance from settings, provided by LumaRoot. */
data class ListStyle(val showArt: Boolean = true, val compact: Boolean = false, val haptics: Boolean = true, val showPlays: Boolean = true, val cards: Boolean = false,
                     /** Songs that failed to play: shown with a warning mark. */
                     val broken: Set<String> = emptySet())
val LocalListStyle = androidx.compose.runtime.staticCompositionLocalOf { ListStyle() }

/** Small list/grid switch shown in the header row of Albums and Artists. */
@Composable
fun ViewToggle(grid: Boolean, onChange: (Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.clip(CircleShape).background(cs.surfaceVariant).padding(2.dp)) {
        listOf(false to Icons.AutoMirrored.Rounded.ViewList, true to Icons.Rounded.GridView).forEach { (g, icon) ->
            Box(
                Modifier.clip(CircleShape).background(if (grid == g) cs.primary else Color.Transparent)
                    .clickable { onChange(g) }.padding(horizontal = 7.dp, vertical = 3.dp),
            ) { Icon(icon, if (g) "Grid" else "List", Modifier.size(16.dp), tint = if (grid == g) cs.onPrimary else cs.onSurfaceVariant) }
        }
    }
}

@Composable
fun PillButton(text: String, icon: ImageVector, primary: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick, shape = CircleShape, modifier = modifier.height(40.dp),
        color = if (primary) cs.primary else cs.surfaceVariant, contentColor = if (primary) cs.onPrimary else cs.onSurface,
    ) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

data class MenuAction(val label: String, val icon: ImageVector, val id: String = "", val run: () -> Unit)

/** Song menu items that can be hidden in Settings → Song menu (id to label). */
val SONG_MENU_ITEMS = listOf(
    "play_next" to "Play next", "add_queue" to "Add to queue", "add_playlist" to "Add to playlist", "favourite" to "Favourite",
    "select" to "Select", "preview" to "Preview", "bookmarks" to "Bookmarks and notes", "edit_tags" to "Edit tags",
    "go_album" to "Go to album", "go_artist" to "Go to artist", "go_folder" to "Go to folder", "share" to "Share",
    "rename" to "Rename file", "info" to "Song info", "hide" to "Hide from library", "delete" to "Delete file",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionSheet(title: String, subtitle: String, art: Any?, actions: List<MenuAction>, onDismiss: () -> Unit) {
    // Opens straight to full height: with a half-open step in between, a quick swipe up while it was
    // still sliding in made it bounce between the two heights.
    ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(art, size = 48.dp)
            Column(Modifier.padding(start = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        LazyColumn(Modifier.padding(bottom = 24.dp)) {
            items(actions) { a ->
                Row(
                    Modifier.fillMaxWidth().clickable { onDismiss(); a.run() }.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(a.icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(tr(a.label), Modifier.padding(start = 16.dp), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

private val NOW_PLAYING_HIDDEN = setOf("play_next", "preview", "rename", "add_queue", "select")
private val LIBRARY_HIDDEN = setOf("select", "go_album", "go_folder", "rename", "bookmarks", "go_artist")

/** Per-song options in Musicolet's order. Items the user hid in Settings → Song menu are left out. */
fun songActions(
    vm: MainViewModel,
    tracks: List<TrackEntity>,
    favourite: Boolean,
    context: android.content.Context,
    onAddToPlaylist: () -> Unit,
    extra: List<MenuAction> = emptyList(),
    onSelect: (() -> Unit)? = null,
    /** Menu opened from the Now Playing tab: no play next / preview / rename. Library menus: no select / go to album / go to folder / rename. */
    nowPlaying: Boolean = false,
    /** Copy to / Move to: only when songs are selected inside a folder (Folders tab). */
    fileMoves: Boolean = false,
): List<MenuAction> {
    val keys = tracks.map { it.key }
    val one = tracks.singleOrNull()
    val hidden = vm.settings.value.hiddenSongMenuItems
    return buildList {
        add(MenuAction("Play next", Icons.AutoMirrored.Rounded.PlaylistPlay, "play_next") { vm.playNext(tracks) })
        add(MenuAction("Add to queue", Icons.AutoMirrored.Rounded.QueueMusic, "add_queue") { vm.addToQueue(tracks) })
        add(MenuAction("Add to playlist", Icons.AutoMirrored.Rounded.PlaylistAdd, "add_playlist", onAddToPlaylist))
        add(
            if (favourite) MenuAction("Remove from favourites", Icons.Rounded.Favorite, "favourite") { vm.toggleFavourite(keys, false) }
            else MenuAction("Add to favourites", Icons.Rounded.FavoriteBorder, "favourite") { vm.toggleFavourite(keys, true) }
        )
        if (onSelect != null) add(MenuAction("Select", Icons.Rounded.CheckCircle, "select", onSelect))
        addAll(extra)
        if (one != null) {
            add(MenuAction("Preview", Icons.Rounded.Hearing, "preview") { vm.engine.startPreview(one) })
            add(MenuAction("Bookmarks and notes", Icons.Rounded.BookmarkBorder, "bookmarks") { vm.bookmarksFor = one })
        }
        add(MenuAction(if (one != null) "Edit tags" else "Edit tags of ${tracks.size} songs", Icons.Rounded.EditNote, "edit_tags") { vm.editTags(keys) })
        if (one != null) {
            add(MenuAction("Go to album", Icons.Rounded.Album, "go_album") {
                vm.playerOpen = false; vm.open(Screen.Detail(ListKind.ALBUM, MainViewModel.albumKey(one), one.album.ifEmpty { "Unknown album" }))
            })
            add(MenuAction("Go to artist", Icons.Rounded.Person, "go_artist") {
                val a = MainViewModel.splitArtists(one.artist).first()
                vm.playerOpen = false; vm.open(Screen.Detail(ListKind.ARTIST, a, a.ifEmpty { "Unknown artist" }))
            })
            add(MenuAction("Go to folder", Icons.Rounded.Folder, "go_folder") {
                vm.playerOpen = false; vm.open(Screen.Detail(ListKind.FOLDER, one.folder, one.folder.substringAfterLast('/')))
            })
        }
        add(MenuAction("Share", Icons.Rounded.Share, "share") {
            val uris = ArrayList(tracks.map { Uri.parse(it.uri) })
            val i = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
            else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            i.type = "audio/*"; i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(Intent.createChooser(i, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })
        if (one != null) {
            add(MenuAction("Rename file", Icons.Rounded.DriveFileRenameOutline, "rename") { vm.renaming = one })
        }
        if (fileMoves) {
            add(MenuAction("Copy to…", Icons.Rounded.ContentCopy, "copy") { vm.copyOrMove(tracks, move = false) })
            add(MenuAction("Move to…", Icons.Rounded.DriveFileMove, "move") { vm.copyOrMove(tracks, move = true) })
        }
        // Reset play count and Clear playback history now live in Song info
        if (one != null) add(MenuAction("Song info", Icons.Rounded.Info, "info") { vm.infoFor = vm.library.value.firstOrNull { it.track.key == one.key } })
        if (vm.settings.value.showHideInMenu) add(MenuAction("Hide from library", Icons.Rounded.VisibilityOff, "hide") { vm.hide(keys) })
        add(MenuAction(if (one != null) "Delete file" else "Delete ${tracks.size} files", Icons.Rounded.Delete, "delete") { vm.confirmDelete = tracks })
    }.filter { it.id.isEmpty() || (it.id !in hidden && it.id !in (if (nowPlaying) NOW_PLAYING_HIDDEN else LIBRARY_HIDDEN)) }
        .let { applySongMenuOrder(it, vm.settings.value.songMenuOrder) }
}

/** Song-menu ids in the user's order; options added in later versions go at the end. */
fun songMenuOrdered(order: List<String>): List<String> {
    val ids = SONG_MENU_ITEMS.map { it.first }
    return order.filter { it in ids } + ids.filter { it !in order }
}

/** Puts the standard options into the chosen order; extra items (like Sleep timer) keep their places. */
private fun applySongMenuOrder(items: List<MenuAction>, order: List<String>): List<MenuAction> {
    if (order.isEmpty()) return items
    val rank = songMenuOrdered(order).withIndex().associate { (i, id) -> id to i }
    val slots = items.indices.filter { items[it].id in rank }
    val sorted = slots.map { items[it] }.sortedBy { rank[it.id] ?: Int.MAX_VALUE }
    val out = items.toMutableList()
    slots.forEachIndexed { n, slot -> out[slot] = sorted[n] }
    return out
}

/**
 * Add to / remove from several playlists at once (Musicolet 5.3). Ticks show which playlists already
 * hold the song(s); a dash means only some of the selected songs are in it.
 */
@Composable
fun PlaylistPicker(vm: MainViewModel, tracks: List<app.luma.music.data.db.TrackEntity>, onDismiss: () -> Unit) {
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    val keys = remember(tracks) { tracks.map { it.key }.distinct() }
    // playlistId -> how many of the songs it already has
    var have by remember { mutableStateOf<Map<Long, Int>?>(null) }
    LaunchedEffect(keys, playlists) { have = vm.playlistMembership(keys) }
    val want = remember { mutableStateMapOf<Long, Boolean>() }
    if (creating) {
        TextPrompt("New playlist", "", onDismiss = { creating = false }) { vm.createPlaylist(it, tracks) }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (tracks.size == 1) "Playlists" else "Playlists · ${tracks.size} songs") },
        text = {
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                item {
                    Row(Modifier.fillMaxWidth().clip(CircleShape).clickable { creating = true }.padding(vertical = 12.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary)
                        Text("New playlist", Modifier.padding(start = 12.dp), color = MaterialTheme.colorScheme.primary)
                    }
                }
                items(playlists, key = { it.id }) { p ->
                    val n = have?.get(p.id) ?: 0
                    val state = when (want[p.id]) {
                        true -> androidx.compose.ui.state.ToggleableState.On
                        false -> androidx.compose.ui.state.ToggleableState.Off
                        null -> when { n == 0 -> androidx.compose.ui.state.ToggleableState.Off; n >= keys.size -> androidx.compose.ui.state.ToggleableState.On
                            else -> androidx.compose.ui.state.ToggleableState.Indeterminate }
                    }
                    Row(Modifier.fillMaxWidth().clickable { want[p.id] = state != androidx.compose.ui.state.ToggleableState.On }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.TriStateCheckbox(state, { want[p.id] = state != androidx.compose.ui.state.ToggleableState.On })
                        Text(p.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val add = want.filterValues { it }.keys; val remove = want.filterValues { !it }.keys
                if (add.isNotEmpty() || remove.isNotEmpty()) vm.applyPlaylistChanges(tracks, add, remove)
                onDismiss()
            }) { Text("Done") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun TextPrompt(title: String, initial: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(text, { text = it }, singleLine = true) },
        confirmButton = { TextButton(onClick = { if (text.isNotBlank()) { onDone(text.trim()); onDismiss() } }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        trailing?.invoke()
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun CircleIconButton(icon: ImageVector, desc: String, container: Color = MaterialTheme.colorScheme.surfaceVariant,
                     tint: Color = MaterialTheme.colorScheme.onSurface, size: Dp = 36.dp, onClick: () -> Unit) {
    // Hold the button to see its name (Google-style label)
    var label by remember { mutableStateOf(false) }
    val view = androidx.compose.ui.platform.LocalView.current
    Surface(shape = CircleShape, color = container, modifier = Modifier.size(size)) {
        Box(Modifier.fillMaxSize().combinedClickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick,
            onLongClick = { view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); label = true }),
            contentAlignment = Alignment.Center) {
            Icon(icon, tr(desc), tint = tint, modifier = Modifier.size(size * 0.55f))
            if (label) IconLabel(desc, size) { label = false }
        }
    }
}

/** An icon-only button that shows its name when held (Now Playing top bar, mini player). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LabeledIconButton(icon: ImageVector, desc: String, tint: Color, modifier: Modifier = Modifier, iconSize: Dp = 24.dp, size: Dp = 48.dp, onClick: () -> Unit) {
    var label by remember { mutableStateOf(false) }
    val view = androidx.compose.ui.platform.LocalView.current
    Box(modifier.size(size).clip(CircleShape).combinedClickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick,
        onLongClick = { view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); label = true }),
        contentAlignment = Alignment.Center) {
        Icon(icon, tr(desc), tint = tint, modifier = Modifier.size(iconSize))
        if (label) IconLabel(desc, size) { label = false }
    }
}

/** The small dark label under a held icon button; goes away by itself after a moment. */
@Composable
fun IconLabel(text: String, below: Dp, onDone: () -> Unit) {
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(1500); onDone() }
    val y = with(LocalDensity.current) { (below + 6.dp).roundToPx() }
    val cs = MaterialTheme.colorScheme
    androidx.compose.ui.window.Popup(alignment = Alignment.TopCenter, offset = androidx.compose.ui.unit.IntOffset(0, y), onDismissRequest = onDone) {
        Surface(shape = RoundedCornerShape(8.dp), color = cs.inverseSurface, contentColor = cs.inverseOnSurface) {
            Text(tr(text), Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
    }
}

val PillShape = RoundedCornerShape(50)


/** Three little bars that bounce, shown on the song that is playing. */
@Composable
fun PlayingBars(color: Color, modifier: Modifier = Modifier, moving: Boolean = true) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "bars")
    val a by t.animateFloat(0.3f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(520), androidx.compose.animation.core.RepeatMode.Reverse), label = "a")
    val b by t.animateFloat(1f, 0.35f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(430), androidx.compose.animation.core.RepeatMode.Reverse), label = "b")
    val c by t.animateFloat(0.5f, 0.95f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(610), androidx.compose.animation.core.RepeatMode.Reverse), label = "c")
    androidx.compose.foundation.Canvas(modifier.size(width = 16.dp, height = 16.dp)) {
        val w = size.width / 5f
        (if (moving) listOf(a, b, c) else listOf(0.45f, 0.8f, 0.6f)).forEachIndexed { i, f ->
            val h = size.height * f
            drawRoundRect(color, androidx.compose.ui.geometry.Offset(i * 2 * w, size.height - h), androidx.compose.ui.geometry.Size(w, h), androidx.compose.ui.geometry.CornerRadius(w / 2))
        }
    }
}


/** Like remember(key) { calc() } but runs calc on a background thread; shows [initial] until it's ready. */
@Composable
fun <T> rememberBg(key: Any?, initial: T, calc: () -> T): T =
    androidx.compose.runtime.produceState(initial, key) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { calc() }
    }.value


/** Folder artwork (cover.jpg, folder.jpg, front.jpg, album.jpg, .png) for albums with no embedded art. */
object FolderArt {
    @Volatile var enabled: Boolean = true
    /** MediaStore album id to the folder of one of its songs; filled when the library loads. */
    @Volatile var folders: Map<Long, String> = emptyMap()
    private val found = java.util.concurrent.ConcurrentHashMap<Long, Any>()
    private val names = listOf("cover", "folder", "front", "album", "albumart", "albumartsmall")

    fun find(model: Any?): java.io.File? {
        if (!enabled) return null
        if (model is app.luma.music.playback.SongArt) return folderImage(model.folder)
        val id = model?.toString()?.takeIf { it.startsWith("content://media/external/audio/albumart/") }?.substringAfterLast('/')?.toLongOrNull() ?: return null
        found[id]?.let { return it as? java.io.File }
        val dir = folders[id]?.let { java.io.File(it) }
        val file = try {
            dir?.listFiles()?.firstOrNull { f ->
                val n = f.name.lowercase(); val base = n.substringBeforeLast('.'); val ext = n.substringAfterLast('.', "")
                base in names && ext in setOf("jpg", "jpeg", "png", "webp")
            }
        } catch (_: Exception) { null }
        found[id] = file ?: false
        return file
    }

    private val byFolder = java.util.concurrent.ConcurrentHashMap<String, Any>()
    private fun folderImage(folder: String): java.io.File? {
        byFolder[folder]?.let { return it as? java.io.File }
        val file = try {
            java.io.File(folder).listFiles()?.firstOrNull { f ->
                val n = f.name.lowercase(); n.substringBeforeLast('.') in names && n.substringAfterLast('.', "") in setOf("jpg", "jpeg", "png", "webp")
            }
        } catch (_: Exception) { null }
        byFolder[folder] = file ?: false
        return file
    }
}


/**
 * Google-style drag handle (the six-dot/two-line grip on the right of a row). Hold it and slide up or down
 * to move the row; each half row moved swaps one place. Used for Home sections, the queue, playlists and tabs.
 */
/** Which row is being dragged and how far it has moved, so that row can follow the finger. */
class ReorderState {
    var key by mutableStateOf<Any?>(null)
    var offset by androidx.compose.runtime.mutableFloatStateOf(0f)
}

@Composable
fun rememberReorderState(): ReorderState = remember { ReorderState() }

/**
 * Put on each reorderable row: the dragged row floats above the others and follows the finger;
 * the other rows slide smoothly into their new places.
 */
fun Modifier.reorderItem(scope: androidx.compose.foundation.lazy.LazyItemScope, state: ReorderState, key: Any): Modifier =
    if (state.key == key) this.zIndex(1f).graphicsLayer { translationY = state.offset; shadowElevation = 12f; scaleX = 1.02f; scaleY = 1.02f }
    else with(scope) { this@reorderItem.animateItem() }

@Composable
fun DragHandle(listState: androidx.compose.foundation.lazy.LazyListState, index: Int, lastIndex: Int, onMove: (from: Int, to: Int) -> Unit,
               modifier: Modifier = Modifier, state: ReorderState? = null, key: Any? = null,
               icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.DragHandle, tint: Color? = null) {
    val idx by androidx.compose.runtime.rememberUpdatedState(index)
    val last by androidx.compose.runtime.rememberUpdatedState(lastIndex)
    val move by androidx.compose.runtime.rememberUpdatedState(onMove)
    val view = androidx.compose.ui.platform.LocalView.current
    val cs = MaterialTheme.colorScheme
    var dragging by remember { mutableStateOf(false) }
    Box(modifier.size(44.dp).clip(CircleShape).background(if (dragging) cs.secondaryContainer else Color.Transparent)
        .pointerInput(Unit) {
            var acc = 0f
            var cur = 0
            detectDragGestures(
                onDragStart = { acc = 0f; cur = idx; dragging = true; state?.key = key; state?.offset = 0f; view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS) },
                onDragEnd = { dragging = false; state?.key = null; state?.offset = 0f },
                onDragCancel = { dragging = false; state?.key = null; state?.offset = 0f },
            ) { change, d ->
                change.consume(); acc += d.y
                val h = listState.layoutInfo.visibleItemsInfo.map { it.size }.average().toFloat().takeIf { it > 0f } ?: 140f
                if (acc > h / 2 && cur < last) { move(cur, cur + 1); cur++; acc -= h; view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) }
                else if (acc < -h / 2 && cur > 0) { move(cur, cur - 1); cur--; acc += h; view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) }
                state?.offset = acc   // the row follows the finger between swaps
            }
        }, contentAlignment = Alignment.Center) {
        Icon(icon, "Hold and slide to move", tint = if (dragging) cs.onSecondaryContainer else tint ?: cs.onSurfaceVariant)
    }
}
