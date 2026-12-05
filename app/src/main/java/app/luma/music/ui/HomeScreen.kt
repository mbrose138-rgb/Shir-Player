package app.luma.music.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import app.luma.music.data.db.playsIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.luma.music.data.FadeCurve
import app.luma.music.data.db.PlayEventEntity
import app.luma.music.data.db.TrackRow
import app.luma.music.playback.artUri
import java.time.DayOfWeek
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

// Home accents follow the current theme instead of fixed peach/lilac, so they never clash.
private val Peach: Color @Composable get() = MaterialTheme.colorScheme.primary
private val OnPeach: Color @Composable get() = MaterialTheme.colorScheme.onPrimary
private val Lilac: Color @Composable get() = MaterialTheme.colorScheme.tertiary
private val OnLilac: Color @Composable get() = MaterialTheme.colorScheme.onTertiary

private data class HomeNow(val key: String?, val queueId: Long)

/** PixelPlayer-style home. Every section can be hidden or moved (Edit Home); see HOME_SECTIONS. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(vm: MainViewModel) {
    val rows by vm.library.collectAsStateWithLifecycle()
    // Only what Home needs from the player, so position ticks don't recompose the whole screen
    val nowFlow = remember { vm.engine.state.map { HomeNow(it.track?.key, it.queueId) }.distinctUntilChanged() }
    val now by nowFlow.collectAsStateWithLifecycle(HomeNow(null, 0))
    val queues by vm.queues.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val homeSt by vm.settings.collectAsStateWithLifecycle()
    val hd by vm.homeData.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme
    val shortScreen = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 620
    val mix = hd.mix
    val screenW = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    val twoUp = (screenW - 24.dp - 8.dp) / 2     // album tiles: exactly 2 across
    val threeUp = (screenW - 24.dp - 20.dp) / 3  // artists / songs: exactly 3 across
    val byKey = remember(rows) { rows.associateBy { it.track.key } }
    var menu by remember { mutableStateOf<HomeMenu?>(null) }
    val editable = !homeSt.homeLayoutLocked
    val editHome: (() -> Unit)? = if (editable) ({ vm.open(Screen.EditHome) }) else null

    // Night Home takes over the screen at night (launcher mode)
    var minute by remember { mutableStateOf(nowMinutes()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(30_000); minute = nowMinutes() } }
    if (homeSt.useAsLauncher && homeSt.nightHome && inWindow(minute, homeSt.nightStart, homeSt.nightEnd) && System.currentTimeMillis() > vm.nightDismissedUntil) {
        NightHome(vm) { vm.nightDismissedUntil = System.currentTimeMillis() + 10 * 60_000L }
        return
    }
    val headphones = rememberHeadphonesConnected()

    // ---- stats from this app's own listening log (exact listened time, not just counters)
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    var events by remember { mutableStateOf<List<PlayEventEntity>>(emptyList()) }
    LaunchedEffect(now.key, rows.size) {
        val yearStart = today.withDayOfYear(1)
        events = vm.eventsSince((if (weekStart.isBefore(yearStart)) weekStart else yearStart).atStartOfDay(zone).toInstant().toEpochMilli())
    }
    val period = vm.statPeriod
    val periodStart = when (period) {
        StatPeriod.TODAY -> today; StatPeriod.WEEK -> weekStart; StatPeriod.MONTH -> today.withDayOfMonth(1)
        StatPeriod.YEAR -> today.withDayOfYear(1); StatPeriod.ALL -> LocalDate.of(1970, 1, 1)
    }
    val startMs = periodStart.atStartOfDay(zone).toInstant().toEpochMilli()
    val inPeriod = events.filter { it.at >= startMs }
    val days = (ChronoUnit.DAYS.between(periodStart, today) + 1).coerceIn(1, 3650)
    val listened = inPeriod.sumOf { it.listenedMs }
    // "All time" also includes imported Musicolet counters
    val plays = if (period == StatPeriod.ALL) rows.sumOf { it.playsTotal ?: 0 } else inPeriod.size
    val trackCount = if (period == StatPeriod.ALL) rows.count { (it.playsTotal ?: 0) > 0 } else inPeriod.map { it.key }.distinct().size
    val top: List<Pair<TrackRow, Int>> = remember(inPeriod, rows, period) {
        if (period == StatPeriod.ALL) rows.filter { (it.playsTotal ?: 0) > 0 }.sortedByDescending { it.playsTotal }.take(5).map { it to (it.playsTotal ?: 0) }
        else inPeriod.groupingBy { it.key }.eachCount().entries.sortedByDescending { it.value }.mapNotNull { e -> byKey[e.key]?.let { it to e.value } }.take(5)
    }
    val rhythm = (0..6).map { d ->
        val day = weekStart.plusDays(d.toLong())
        events.filter { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() == day }.sumOf { it.listenedMs }
    }
    val todayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
    val todayEvents = events.filter { it.at >= todayStart }

    fun albumMenu(a: AlbumInfo) = HomeMenu(a.name, a.artist, a.art, { vm.tracksFor(ListKind.ALBUM, a.key, rows).map { it.track } },
        { vm.open(Screen.Detail(ListKind.ALBUM, a.key, a.name)) }, Pin(ListKind.ALBUM, a.key, a.name))
    fun songsMenu(title: String, list: List<TrackRow>, i: Int) = HomeMenu(list[i].track.title, list[i].track.artist, list[i].track.artUri(),
        { listOf(list[i].track) }, null, null)

    val order = homeSt.homeSectionOrder().filter { it !in homeSt.homeHidden }.let { o ->
        if (homeSt.pickupMode && headphones && "continue" in o) listOf("continue") + (o - "continue") else o
    }

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 144.dp)) {
        item(key = "top") {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                CircleIconButton(Icons.Rounded.MoreVert, "Settings", size = 40.dp) { vm.open(Screen.Settings) }
                Spacer(Modifier.width(8.dp))
                if (homeSt.useAsLauncher) LauncherClock(vm, Modifier.weight(1f))
                else {
                    val h = java.time.LocalTime.now().hour
                    Text(when (h) { in 5..11 -> "Good morning"; in 12..17 -> "Good afternoon"; in 18..22 -> "Good evening"; else -> "Up late?" },
                        Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                }
                if (homeSt.useAsLauncher) { CircleIconButton(Icons.Rounded.Apps, "All apps", size = 40.dp) { vm.open(Screen.Apps) }; Spacer(Modifier.width(6.dp)) }
                CircleIconButton(Icons.Rounded.Search, "Search", size = 40.dp) { vm.open(Screen.Search) }
            }
        }
        if (homeSt.useAsLauncher) item(key = "searchpill") {
            Surface(onClick = { vm.open(Screen.Search) }, shape = CircleShape, color = cs.surfaceContainer,
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp).height(44.dp)) {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Search, null, tint = cs.onSurfaceVariant)
                    Text("  Songs, albums, artists, apps", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (rows.isEmpty()) item(key = "empty") {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Your library is empty", style = MaterialTheme.typography.titleMedium)
                TextButton({ vm.rescan() }) { Text("Scan for music") }
            }
        }
        if (rows.isNotEmpty()) for (id in order) when (id) {
            "stats_line" -> if (todayEvents.isNotEmpty()) item(key = id) {
                Text("${todayEvents.size} songs today · ${formatDuration(todayEvents.sumOf { it.listenedMs })} listened",
                    Modifier.fillMaxWidth().clickable { vm.open(Screen.Stats) }.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            "mix" -> {
                item(key = id) {
                    val subtitle = if (mix.isEmpty()) "Building your mix…" else "Today's mix for you"
                    val playMix: () -> Unit = { if (mix.isNotEmpty()) vm.play("Your Mix", mix.map { it.track }, 0) }
                    if (shortScreen) Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Your Mix", fontSize = 26.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium)
                            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                        Surface(onClick = playMix, shape = CircleShape, color = cs.primary, modifier = Modifier.size(46.dp)) {
                            Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.PlayArrow, "Play your mix", tint = cs.onPrimary, modifier = Modifier.size(22.dp)) }
                        }
                    } else Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 34.dp)) {
                        Column {
                            Text("Your\nMix", fontSize = 54.sp, lineHeight = 50.sp, fontWeight = FontWeight.Medium, letterSpacing = (-1.5).sp)
                            Text(subtitle, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant)
                        }
                        Surface(onClick = playMix, shape = CircleShape, color = cs.primary, modifier = Modifier.align(Alignment.BottomEnd).size(80.dp),
                        ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.PlayArrow, "Play your mix", tint = cs.onPrimary, modifier = Modifier.size(34.dp)) } }
                    }
                }
                if (mix.size >= 3) item(key = "collage") { Collage(mix.take(3)) { vm.play("Your Mix", mix.map { it.track }, it) } }
                item(key = "quick") {
                    LazyRow(Modifier.padding(top = 10.dp), contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item { QuickChip(Icons.Rounded.Shuffle, "Shuffle all") { vm.shuffle("All songs", rows.map { it.track }) } }
                        item { QuickChip(Icons.Rounded.Favorite, "Favourites") { vm.open(Screen.Detail(ListKind.FAVOURITES, "", "Favourites")) } }
                        item { QuickChip(Icons.Rounded.NewReleases, "Recently added") { vm.open(Screen.Detail(ListKind.RECENTLY_ADDED, "", "Recently added")) } }
                        item { QuickChip(Icons.Rounded.History, "History") { vm.open(Screen.Detail(ListKind.RECENTLY_PLAYED, "", "Recently played")) } }
                    }
                }
            }
            "continue" -> {
                val q = queues.firstOrNull { it.id == now.queueId } ?: queues.firstOrNull()
                if (q != null) {
                    item(key = "h_$id") { HomeHeader("Continue listening", onLongClick = editHome) }
                    item(key = id) {
                        val r = now.key?.let { byKey[it] }
                        Surface(onClick = { vm.switchQueue(q.id); vm.playerOpen = true }, shape = RoundedCornerShape(22.dp), color = cs.surfaceContainer,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Artwork(r?.track?.artUri(), size = 52.dp, shape = RoundedCornerShape(14.dp))
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    Text(r?.track?.title ?: q.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(listOf(q.name, if (q.currentPositionMs > 0) "from ${formatTime(q.currentPositionMs)}" else "song ${q.currentIndex + 1}").joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val dur = r?.track?.durationMs ?: 0L
                                    if (dur > 0 && q.currentPositionMs > 0) androidx.compose.material3.LinearProgressIndicator(
                                        progress = { (q.currentPositionMs.toFloat() / dur).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(4.dp).clip(CircleShape))
                                }
                                Icon(Icons.Rounded.PlayArrow, "Continue", tint = cs.primary, modifier = Modifier.size(30.dp))
                            }
                        }
                    }
                }
            }
            "tiles" -> {
                item(key = "h_$id") { HomeHeader("Library", onLongClick = editHome) { vm.selectTab(Tab.LIBRARY) } }
                item(key = id) {
                    val c = hd.counts
                    val pages = LIBRARY_PAGES.filter { it !in homeSt.hiddenLibraryTabs }
                    fun goTab(name: String) { val i = pages.indexOf(name); if (i >= 0) vm.libraryPage = i; vm.selectTab(Tab.LIBRARY) }
                    Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            listOf(Triple(Icons.Rounded.MusicNote, "Songs", c.songs), Triple(Icons.Rounded.Album, "Albums", c.albums), Triple(Icons.Rounded.Person, "Artists", c.artists)),
                            listOf(Triple(Icons.Rounded.Folder, "Folders", c.folders), Triple(Icons.AutoMirrored.Rounded.QueueMusic, "Playlists", playlists.size), Triple(Icons.Rounded.Favorite, "Favourites", c.favourites)),
                        ).forEach { line ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                line.forEach { (ic, name, n) ->
                                    Surface(onClick = { if (name == "Favourites") vm.open(Screen.Detail(ListKind.FAVOURITES, "", "Favourites")) else goTab(name) },
                                        shape = RoundedCornerShape(18.dp), color = cs.surfaceContainer, modifier = Modifier.weight(1f)) {
                                        Column(Modifier.padding(10.dp)) {
                                            Icon(ic, null, tint = cs.primary, modifier = Modifier.size(20.dp))
                                            Text(name, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                            Text("$n", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            "pinned" -> {
                val pins = homeSt.pinned.mapNotNull { Pin.decode(it) }
                item(key = "h_$id") { HomeHeader("Pinned", if (pins.isEmpty()) null else "${pins.size}", onLongClick = editHome) }
                item(key = id) {
                    if (pins.isEmpty()) Text("Open an album, artist, playlist or folder and choose Pin to Home from its menu.",
                        Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    else LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(pins, key = { it.encode() }) { p ->
                            val art: Any? = when (p.kind) { ListKind.ALBUM -> hd.albumArt[p.id]; ListKind.ARTIST, ListKind.ALBUM_ARTIST -> hd.artistArt[p.id]; else -> null }
                            ShelfTile(art, p.title, pinLabel(p.kind), threeUp, if (p.kind == ListKind.ARTIST || p.kind == ListKind.ALBUM_ARTIST) CircleShape else RoundedCornerShape(16.dp),
                                fallback = pinIcon(p.kind),
                                onLongClick = { menu = HomeMenu(p.title, pinLabel(p.kind), art, { pinTracks(vm, p, rows) }, { vm.open(Screen.Detail(p.kind, p.id, p.title)) }, p) }) {
                                vm.open(Screen.Detail(p.kind, p.id, p.title))
                            }
                        }
                    }
                }
            }
            "jump" -> if (queues.isNotEmpty()) {
                item(key = "h_$id") { HomeHeader("Jump back in", onLongClick = editHome) { vm.showQueues = true; vm.playerOpen = true } }
                item(key = id) {
                    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(queues.sortedByDescending { it.id == now.queueId }.take(10), key = { it.id }) { q ->
                            Surface(onClick = { vm.switchQueue(q.id); vm.playerOpen = true }, shape = RoundedCornerShape(18.dp),
                                color = if (q.id == now.queueId) cs.secondaryContainer else cs.surfaceContainer, modifier = Modifier.width(158.dp)) {
                                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(cs.primary.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                                        Icon(if (q.id == now.queueId) Icons.Rounded.GraphicEq else Icons.AutoMirrored.Rounded.QueueMusic, null, tint = cs.primary)
                                    }
                                    Column(Modifier.padding(start = 8.dp)) {
                                        Text(q.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(if (q.id == now.queueId) "Playing now" else if (q.currentPositionMs > 0) "Resume ${formatTime(q.currentPositionMs)}" else "Song ${q.currentIndex + 1}",
                                            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            "moods" -> if (hd.moods.isNotEmpty()) {
                item(key = "h_$id") { HomeHeader("Moods", "tap to shuffle", onLongClick = editHome) }
                item(key = id) {
                    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(hd.moods, key = { it.first }) { (g, _) ->
                            Surface(shape = CircleShape, color = cs.surfaceContainerHigh, modifier = Modifier.clip(CircleShape).combinedClickable(
                                onClick = { vm.shuffle(g, rows.filter { it.track.genre.trim() == g }.map { it.track }) },
                                onLongClick = { vm.open(Screen.Detail(ListKind.GENRE, rows.firstOrNull { it.track.genre.trim() == g }?.track?.genre ?: g, g)) })) {
                                Text(g, Modifier.padding(horizontal = 14.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
            "album_day" -> hd.albumOfDay?.let { a ->
                item(key = "h_$id") { HomeHeader("Album of the day", onLongClick = editHome) }
                item(key = id) {
                    Surface(shape = RoundedCornerShape(22.dp), color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                        .clip(RoundedCornerShape(22.dp)).combinedClickable(onClick = { vm.open(Screen.Detail(ListKind.ALBUM, a.key, a.name)) }, onLongClick = { menu = albumMenu(a) })) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Artwork(a.art, size = 84.dp, shape = RoundedCornerShape(16.dp))
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(a.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(listOf(a.artist, a.year.takeIf { it > 0 }?.toString()).filterNotNull().joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                Text("${a.count} songs", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            }
                            CircleIconButton(Icons.Rounded.PlayArrow, "Play album", cs.primary, cs.onPrimary, 44.dp) {
                                vm.play(a.name, vm.tracksFor(ListKind.ALBUM, a.key, rows).map { it.track }, 0)
                            }
                        }
                    }
                }
            }
            "recent" -> if (hd.recentAlbums.isNotEmpty()) {
                item(key = "h_$id") { HomeHeader("Recently added", onLongClick = editHome) { vm.open(Screen.Detail(ListKind.RECENTLY_ADDED, "", "Recently added")) } }
                item(key = id) {
                    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(hd.recentAlbums, key = { it.key }) { a ->
                            ShelfTile(a.art, a.name, a.artist, twoUp, onLongClick = { menu = albumMenu(a) }) { vm.open(Screen.Detail(ListKind.ALBUM, a.key, a.name)) }
                        }
                    }
                }
            }
            "on_this_day" -> if (hd.onThisDay.isNotEmpty()) songShelf(id, "On this day", hd.onThisDayLabel, hd.onThisDay, threeUp, vm, editHome) { l, i -> menu = songsMenu("On this day", l, i) }
            "forgotten" -> if (hd.forgotten.isNotEmpty()) songShelf(id, "Forgotten favourites", null, hd.forgotten, threeUp, vm, editHome) { l, i -> menu = songsMenu("Forgotten", l, i) }
            "never" -> if (hd.never.isNotEmpty()) songShelf(id, "Never played", "${hd.counts.songs - rows.count { (it.playsTotal ?: 0) > 0 }} songs", hd.never, threeUp, vm, editHome,
                onMore = { vm.open(Screen.Detail(ListKind.NEVER_PLAYED, "", "Never played")) }) { l, i -> menu = songsMenu("Never played", l, i) }
            "decades" -> if (hd.decades.isNotEmpty()) {
                item(key = "h_$id") { HomeHeader("Decades", "tap to shuffle", onLongClick = editHome) }
                item(key = id) {
                    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(hd.decades, key = { it.first }) { (d, n) ->
                            Surface(onClick = { vm.shuffle("${d}s", rows.filter { it.track.year / 10 * 10 == d }.map { it.track }) }, shape = CircleShape, color = cs.surfaceContainerHigh) {
                                Text("${if (d >= 2000) d else d % 100}s · $n", Modifier.padding(horizontal = 14.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
            "unfinished" -> if (hd.unfinished.isNotEmpty()) {
                item(key = "h_$id") { HomeHeader("Finish these albums", onLongClick = editHome) }
                items(hd.unfinished.take(3), key = { "u_" + it.album.key }) { u ->
                    Surface(shape = RoundedCornerShape(18.dp), color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp)
                        .clip(RoundedCornerShape(18.dp)).combinedClickable(onClick = { vm.open(Screen.Detail(ListKind.ALBUM, u.album.key, u.album.name)) }, onLongClick = { menu = albumMenu(u.album) })) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Artwork(u.album.art, size = 42.dp)
                            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                Row { Text(u.album.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                    Text("${u.played} of ${u.album.count}", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant) }
                                androidx.compose.material3.LinearProgressIndicator(progress = { u.played.toFloat() / u.album.count },
                                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(4.dp).clip(CircleShape))
                            }
                        }
                    }
                }
            }
            "folders" -> if (hd.folders.isNotEmpty()) {
                item(key = "h_$id") { HomeHeader("Folders", onLongClick = editHome) }
                item(key = id) {
                    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(hd.folders, key = { it.first }) { (f, n) ->
                            val name = f.trimEnd('/').substringAfterLast('/').ifEmpty { f }
                            Surface(onClick = { vm.open(Screen.Detail(ListKind.FOLDER, f, name)) }, shape = CircleShape, color = cs.surfaceContainerHigh) {
                                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Folder, null, Modifier.size(16.dp)); Text(" $name · $n", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
            "top_songs" -> if (top.isNotEmpty()) {
                item(key = "h_$id") { HomeHeader("Top songs", onLongClick = editHome) { vm.open(Screen.Detail(ListKind.MOST_PLAYED, "", "Most played")) } }
                itemsIndexed(top, key = { _, p -> "ts_" + p.first.track.key }) { i, (r, n) ->
                    Row(Modifier.fillMaxWidth().clickable { vm.play("Top songs", top.map { it.first.track }, i) }.padding(horizontal = 14.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Artwork(r.track.artUri(), size = 34.dp)
                        Text(r.track.title, Modifier.weight(1f).padding(horizontal = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        Text("$n", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
            }
            "top_artists" -> if (hd.topArtists.isNotEmpty()) {
                item(key = "h_$id") { HomeHeader("Top artists", onLongClick = editHome) { vm.libraryPage = 2; vm.selectTab(Tab.LIBRARY) } }
                item(key = id) {
                    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(hd.topArtists, key = { it.name }) { a ->
                            val p = Pin(ListKind.ARTIST, a.name, a.name)
                            Column(Modifier.width(threeUp).clip(MaterialTheme.shapes.medium).combinedClickable(
                                onClick = { vm.open(Screen.Detail(ListKind.ARTIST, a.name, a.name)) },
                                onLongClick = { menu = HomeMenu(a.name, "Artist", a.art, { pinTracks(vm, p, rows) }, { vm.open(Screen.Detail(ListKind.ARTIST, a.name, a.name)) }, p) }),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                InitialsAvatar(a.name, size = threeUp, art = a.art)
                                Text(a.name, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("%.0f%%".format(a.share * 100), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            "stats" -> if (homeSt.showHomeStats) {
                item(key = "h_$id") { HomeHeader("Listening stats", onLongClick = editHome) { vm.open(Screen.Stats) } }
                item(key = id) {
                    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(StatPeriod.entries) { p ->
                            FilterChip(period == p, { vm.statPeriod = p }, label = {
                                Text(when (p) { StatPeriod.TODAY -> "Today"; StatPeriod.WEEK -> "Week to date"; StatPeriod.MONTH -> "Month to date"; StatPeriod.YEAR -> "Year"; StatPeriod.ALL -> "All time" })
                            }, shape = CircleShape, border = null,
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = cs.primary, selectedLabelColor = cs.onPrimary))
                        }
                    }
                }
                item(key = "stats_big") {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BigStat(Icons.Rounded.Headphones, "Listening", formatDuration(listened), "${formatDuration(listened / days)} / day", Peach, OnPeach, Modifier.weight(1f))
                        BigStat(Icons.Rounded.MusicNote, "Plays", "$plays", "$trackCount tracks", Lilac, OnLilac, Modifier.weight(1f))
                    }
                }
                item(key = "stats_rhythm") {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text("Weekly rhythm", style = MaterialTheme.typography.titleMedium)
                        Text("Minutes listened each day this week", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        val max = (rhythm.maxOrNull() ?: 0L).coerceAtLeast(1L)
                        val todayIdx = today.dayOfWeek.value - 1
                        Row(Modifier.fillMaxWidth().height(100.dp).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                            rhythm.forEachIndexed { i, v ->
                                Box(Modifier.weight(1f).fillMaxHeight((v / max.toFloat()).coerceAtLeast(0.04f))
                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                    .background(if (i == todayIdx) cs.primary else cs.secondaryContainer))
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { i, d ->
                                Text(d, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall,
                                    color = if (i == todayIdx) cs.primary else cs.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            "smart_mix" -> if (homeSt.showHomeSmartMix) item(key = id) { SmartMixCard(vm, rows) }
            "transitions" -> if (homeSt.showHomeTransitions) item(key = id) { TransitionsCard(vm) }
            "widget" -> if (homeSt.useAsLauncher) {
                item(key = "h_$id") { HomeHeader("Widget", onLongClick = editHome) }
                item(key = id) { WidgetSlot(vm) }
            }
        }
        if (editable && rows.isNotEmpty()) item(key = "edit") {
            TextButton({ vm.open(Screen.EditHome) }, Modifier.fillMaxWidth().padding(top = 12.dp)) { Text("Edit Home") }
        }
    }
    menu?.let { m -> HomeMenuSheet(vm, m) { menu = null } }
}

/** What a long-press on a Home tile offers. */
class HomeMenu(val title: String, val subtitle: String, val art: Any?, val tracks: () -> List<app.luma.music.data.db.TrackEntity>,
               val open: (() -> Unit)?, val pin: Pin?)

@Composable
private fun HomeMenuSheet(vm: MainViewModel, m: HomeMenu, onDismiss: () -> Unit) {
    val st by vm.settings.collectAsStateWithLifecycle()
    val pin = m.pin
    val pinned = pin != null && st.pinned.any { Pin.decode(it)?.let { p -> p.kind == pin.kind && p.id == pin.id } == true }
    ActionSheet(m.title, m.subtitle, m.art, buildList {
        add(MenuAction("Play", Icons.Rounded.PlayArrow) { vm.play(m.title, m.tracks(), 0) })
        add(MenuAction("Shuffle", Icons.Rounded.Shuffle) { vm.shuffle(m.title, m.tracks()) })
        add(MenuAction("Add to queue", Icons.AutoMirrored.Rounded.QueueMusic) { vm.addToQueue(m.tracks()) })
        m.open?.let { o -> add(MenuAction("Open", Icons.AutoMirrored.Rounded.ArrowForward) { o() }) }
        if (pin != null && !st.homeLayoutLocked) add(MenuAction(if (pinned) "Unpin from Home" else "Pin to Home", Icons.Rounded.PushPin) { vm.togglePin(pin) })
    }, onDismiss)
}

private fun LazyListScope.songShelf(id: String, title: String, sub: String?, list: List<TrackRow>, w: androidx.compose.ui.unit.Dp, vm: MainViewModel,
                                    editHome: (() -> Unit)?, onMore: (() -> Unit)? = null, onLong: (List<TrackRow>, Int) -> Unit) {
    item(key = "h_$id") { HomeHeader(title, sub, onLongClick = editHome, onMore = onMore) }
    item(key = id) {
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(list, key = { _, r -> r.track.key }) { i, r ->
                ShelfTile(r.track.artUri(), r.track.title, r.track.artist, w, onLongClick = { onLong(list, i) }) { vm.play(title, list.map { it.track }, i) }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ShelfTile(art: Any?, title: String, sub: String?, w: androidx.compose.ui.unit.Dp, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(16.dp),
                      fallback: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.MusicNote, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    Column(Modifier.width(w).clip(RoundedCornerShape(16.dp)).combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        Artwork(art, size = w, shape = shape, fallback = fallback)
        Text(title, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (sub != null) Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun pinLabel(k: ListKind) = when (k) { ListKind.ALBUM -> "Album"; ListKind.ARTIST, ListKind.ALBUM_ARTIST -> "Artist"; ListKind.PLAYLIST -> "Playlist"
    ListKind.FOLDER -> "Folder"; ListKind.GENRE -> "Genre"; else -> "List" }
private fun pinIcon(k: ListKind) = when (k) { ListKind.PLAYLIST -> Icons.AutoMirrored.Rounded.QueueMusic; ListKind.FOLDER -> Icons.Rounded.Folder
    ListKind.ARTIST, ListKind.ALBUM_ARTIST -> Icons.Rounded.Person; ListKind.ALBUM -> Icons.Rounded.Album; else -> Icons.Rounded.MusicNote }

/** Songs of a pinned item; playlists come from the database. */
private fun pinTracks(vm: MainViewModel, p: Pin, rows: List<TrackRow>): List<app.luma.music.data.db.TrackEntity> =
    if (p.kind == ListKind.PLAYLIST) vm.playlistTracksNow(p.id.toLongOrNull() ?: -1, rows) else vm.tracksFor(p.kind, p.id, rows).map { it.track }

private fun nowMinutes(): Int = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
/** True when [m] is inside start..end, where the window may cross midnight. */
private fun inWindow(m: Int, start: Int, end: Int) = if (start <= end) m in start until end else m >= start || m < end

/** True while wired headphones, USB headphones or a Bluetooth speaker/headset is connected. */
@Composable
private fun rememberHeadphonesConnected(): Boolean {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val am = remember { ctx.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager }
    fun check() = am.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).any {
        it.type in setOf(android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES, android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET,
            android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, android.media.AudioDeviceInfo.TYPE_USB_HEADSET)
    }
    var on by remember { mutableStateOf(check()) }
    androidx.compose.runtime.DisposableEffect(am) {
        val cb = object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesAdded(d: Array<out android.media.AudioDeviceInfo>?) { on = check() }
            override fun onAudioDevicesRemoved(d: Array<out android.media.AudioDeviceInfo>?) { on = check() }
        }
        am.registerAudioDeviceCallback(cb, null)
        onDispose { am.unregisterAudioDeviceCallback(cb) }
    }
    return on
}

/** Dim, almost black Home for the night: big clock and simple controls. Tap to bring back normal Home. */
@Composable
private fun NightHome(vm: MainViewModel, onWake: () -> Unit) {
    val now by vm.engine.state.collectAsStateWithLifecycle()
    var t by remember { mutableStateOf(java.time.LocalTime.now()) }
    LaunchedEffect(Unit) { while (true) { t = java.time.LocalTime.now(); kotlinx.coroutines.delay(15_000) } }
    val dim = Color(0xFFB8C2D6)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val is24 = android.text.format.DateFormat.is24HourFormat(ctx)
    Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClick = onWake), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(t.format(java.time.format.DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm")), fontSize = 76.sp, fontWeight = FontWeight.ExtraLight, color = dim)
            Text(LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM")), color = dim.copy(alpha = 0.6f), style = MaterialTheme.typography.bodyMedium)
            now.track?.let { tr ->
                Text("${tr.title} · ${tr.artist}", Modifier.padding(top = 48.dp, start = 24.dp, end = 24.dp), color = dim.copy(alpha = 0.7f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.IconButton({ vm.engine.previous() }) { Icon(Icons.Rounded.SkipPrevious, "Previous", tint = dim, modifier = Modifier.size(34.dp)) }
                    androidx.compose.material3.IconButton({ vm.engine.togglePlay() }) { Icon(if (now.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play or pause", tint = dim, modifier = Modifier.size(40.dp)) }
                    androidx.compose.material3.IconButton({ vm.engine.next() }) { Icon(Icons.Rounded.SkipNext, "Next", tint = dim, modifier = Modifier.size(34.dp)) }
                }
            }
            Text("Tap to wake", Modifier.padding(top = 40.dp), color = dim.copy(alpha = 0.35f), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun BigStat(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String, badge: String, bg: Color, fg: Color, modifier: Modifier) {
    Surface(modifier, shape = RoundedCornerShape(20.dp), color = bg, contentColor = fg) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Icon(icon, null, Modifier.size(14.dp)); Text(" $label", style = MaterialTheme.typography.labelMedium) }
            Text(value, Modifier.padding(vertical = 6.dp), fontSize = 26.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(badge, Modifier.clip(CircleShape).background(fg).padding(horizontal = 8.dp, vertical = 2.dp), color = bg, style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** Glowing orb, PixelPlayer Smart Mix style. */
@Composable
private fun Orb(c: Color, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).background(androidx.compose.ui.graphics.Brush.radialGradient(
        listOf(Color.White.copy(alpha = 0.95f), c, c.copy(alpha = 0.35f), Color.Transparent)), CircleShape))
}

/** Home entry point; opens the full Smart Mix sheet. */
@Composable
private fun SmartMixCard(vm: MainViewModel, rows: List<TrackRow>) {
    val cs = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    Surface(onClick = { open = true }, modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 20.dp),
        shape = RoundedCornerShape(28.dp), color = cs.surfaceContainerHigh) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp)) {
                Orb(Lilac, 26.dp, Modifier.align(Alignment.TopStart)); Orb(Peach, 22.dp, Modifier.align(Alignment.BottomEnd))
                Orb(Lilac, 16.dp, Modifier.align(Alignment.BottomStart).offset(x = 6.dp))
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = Lilac, modifier = Modifier.size(14.dp)); Text(" Smart Mix", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                }
                Text("What do you want to hear?", style = MaterialTheme.typography.titleMedium)
            }
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = cs.onSurfaceVariant)
        }
    }
    if (open) SmartMixSheet(vm, rows) { open = false }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun SmartMixSheet(vm: MainViewModel, rows: List<TrackRow>, onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var q by rememberSaveable { mutableStateOf("") }
    fun go(name: String, list: List<TrackRow>) {
        if (list.isEmpty()) { vm.message = "Nothing in your library matches \"$name\""; return }
        vm.play("Smart Mix: $name", list.shuffled().take(60).map { it.track }, 0); onDismiss()
    }
    fun search() {
        val words = q.lowercase().split(' ').filter { it.isNotBlank() }
        go(q.trim(), rows.filter { r ->
            val hay = listOf(r.track.artist, r.track.albumArtist, r.track.album, r.track.genre, r.track.composer, r.track.folder, r.track.title).joinToString(" ").lowercase()
            words.isNotEmpty() && words.all { it in hay }
        })
    }
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss, containerColor = cs.surfaceContainer,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp), dragHandle = null) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = Lilac); Text("  Smart Mix", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                CircleIconButton(Icons.Rounded.Close, "Close", size = 40.dp, onClick = onDismiss)
            }
            Box(Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.Center) {
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Orb(Lilac, 30.dp); Orb(Peach, 26.dp, Modifier.offset(y = (-10).dp)); Orb(Lilac, 28.dp, Modifier.offset(y = 6.dp)); Orb(Peach, 24.dp, Modifier.offset(y = (-4).dp))
                }
            }
            Text("What do you want to hear?", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontSize = 24.sp, lineHeight = 30.sp)
            Text("Make a mix from your music library", Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 18.dp), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(q, { q = it }, Modifier.weight(1f).height(64.dp), placeholder = { Text("An artist, genre, folder…", fontSize = 16.sp) },
                    singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp), shape = RoundedCornerShape(24.dp),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Go),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = { search() }),
                    colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = cs.surfaceVariant, focusedContainerColor = cs.surfaceVariant,
                        unfocusedBorderColor = Color.Transparent, focusedBorderColor = Lilac))
                Spacer(Modifier.width(8.dp))
                Surface(onClick = { search() }, shape = RoundedCornerShape(24.dp), color = Lilac, modifier = Modifier.size(64.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Make mix", tint = OnLilac) }
                }
            }
            val month = System.currentTimeMillis() - 30L * 86_400_000
            Text("Or try", Modifier.padding(top = 18.dp, bottom = 8.dp), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { MixChip("Most played") { val per = vm.settings.value.mostPlayedPeriod; go("Most played", rows.filter { it.playsIn(per) > 0 }.sortedByDescending { it.playsIn(per) }.take(60)) } }
                item { MixChip("Forgotten") { go("Forgotten", rows.filter { (it.playsTotal ?: 0) > 2 && (it.lastPlayedAt ?: 0) < month }) } }
                item { MixChip("Favourites") { go("Favourites", rows.filter { it.favourite == true }) } }
                item { MixChip("Never played") { go("Never played", rows.filter { (it.playsTotal ?: 0) == 0 }) } }
                item { MixChip("Short songs") { go("Short songs", rows.filter { it.track.durationMs in 1..180_000 }) } }
            }
        }
    }
}

/** Section title with a small › that opens the full list. Long-press opens Edit Home. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun HomeHeader(t: String, sub: String? = null, onLongClick: (() -> Unit)? = null, onMore: (() -> Unit)? = null) {
    val m = if (onMore != null || onLongClick != null) Modifier.combinedClickable(onClick = { onMore?.invoke() }, onLongClick = onLongClick) else Modifier
    Row(Modifier.fillMaxWidth().then(m).padding(start = 16.dp, end = 8.dp, top = 22.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(t, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        if (sub != null) Text(sub, Modifier.padding(end = 6.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (onMore != null) Box(Modifier.size(30.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "See all", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun QuickChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(16.dp)); Text(" $label", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun MixChip(label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
        Text(label, Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge)
    }
}

/** Fade-out / fade-in between songs. (Overlapping crossfade isn't implemented yet; see docs/PARITY.md.) */
@Composable
private fun TransitionsCard(vm: MainViewModel) {
    val peachC = Peach; val lilacC = Lilac
    val s by vm.settings.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme
    var secs by remember(s.fadeMs) { mutableFloatStateOf(s.fadeMs / 1000f) }
    Surface(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp), shape = RoundedCornerShape(24.dp), color = cs.surfaceContainer) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Transitions", style = MaterialTheme.typography.titleMedium)
                    Text("Fade out, then fade in the next song", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                Switch(s.fadeEnabled, { v -> vm.updateSettings { it.copy(fadeEnabled = v) } })
            }
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 8.dp)) {
                Text("%.1f".format(secs), fontSize = 24.sp, fontWeight = FontWeight.Medium)
                Text(" sec fade", Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            val smooth = s.fadeCurve == FadeCurve.SMOOTH
            Canvas(Modifier.fillMaxWidth().height(52.dp).padding(vertical = 6.dp).clip(RoundedCornerShape(12.dp)).background(cs.surface)) {
                val w = size.width; val h = size.height; val top = h * 0.18f; val bot = h * 0.86f
                fun curvePath(out: Boolean): Path = Path().apply {
                    val x0 = if (out) w * 0.30f else w * 0.52f; val x1 = if (out) w * 0.48f else w * 0.70f
                    if (out) { moveTo(0f, top); lineTo(x0, top) } else moveTo(x0, bot)
                    for (i in 0..20) {
                        val t = i / 20f; val c = if (smooth) t * t * (3 - 2 * t) else t
                        val y = if (out) top + (bot - top) * c else bot - (bot - top) * c
                        lineTo(x0 + (x1 - x0) * t, y)
                    }
                    if (!out) lineTo(w, top)
                }
                drawPath(curvePath(true), peachC, style = Stroke(4f))
                drawPath(curvePath(false), lilacC, style = Stroke(4f))
                drawCircle(peachC, 5f, Offset(w * 0.30f, top)); drawCircle(lilacC, 5f, Offset(w * 0.70f, top))
            }
            Slider(secs, { secs = it }, valueRange = 0.5f..10f, enabled = s.fadeEnabled,
                onValueChangeFinished = { vm.updateSettings { it.copy(fadeMs = (secs * 1000).toLong()) } })
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(FadeCurve.SMOOTH to "Smooth", FadeCurve.LINEAR to "Linear").forEach { (c, label) ->
                    Surface(onClick = { vm.updateSettings { it.copy(fadeCurve = c) } }, shape = CircleShape, modifier = Modifier.weight(1f).height(36.dp),
                        color = if (s.fadeCurve == c) Lilac else cs.surfaceVariant, contentColor = if (s.fadeCurve == c) OnLilac else cs.onSurface) {
                        Box(contentAlignment = Alignment.Center) { Text(label, style = MaterialTheme.typography.labelLarge) }
                    }
                }
            }
        }
    }
}

/** Three artworks in PixelPlayer-like shapes (circle, tilted pill, circle). Each is a centred 1:1 crop. */
@Composable
private fun Collage(items: List<TrackRow>, onPlay: (Int) -> Unit) {
    val short = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 620
    BoxWithConstraints(Modifier.fillMaxWidth().height(if (short) 140.dp else 250.dp).padding(horizontal = 12.dp).padding(top = if (short) 8.dp else 18.dp)) {
        val w = maxWidth
        val small = if (short) 48.dp else 66.dp; val pillW = if (short) w * 0.36f else w * 0.52f
        Box(Modifier.offset(0.dp, 0.dp).clip(CircleShape).clickable { onPlay(0) }) { Artwork(items[0].track.artUri(), size = small, shape = CircleShape) }
        Box(Modifier.offset(w * 0.24f, 4.dp).rotate(-32f).clip(RoundedCornerShape(pillW / 2)).clickable { onPlay(1) }) {
            Artwork(items[1].track.artUri(), size = pillW, shape = RoundedCornerShape(pillW / 2), aspect = 0.7f)
        }
        Box(Modifier.offset(w - small, if (short) 70.dp else 118.dp).clip(CircleShape).clickable { onPlay(2) }) { Artwork(items[2].track.artUri(), size = small, shape = CircleShape) }
    }
}

fun formatDuration(ms: Long): String {
    val m = ms / 60_000
    return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"
}
