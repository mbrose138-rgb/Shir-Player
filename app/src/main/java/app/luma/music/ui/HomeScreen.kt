package app.luma.music.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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

/** PixelPlayer-style home: "Your Mix" hero + collage, listening stats, Smart Mix, Transitions. */
@Composable
fun HomeScreen(vm: MainViewModel) {
    val rows by vm.library.collectAsStateWithLifecycle()
    // Only what Home needs from the player, so position ticks don't recompose the whole screen
    val nowFlow = remember { vm.engine.state.map { HomeNow(it.track?.key, it.queueId) }.distinctUntilChanged() }
    val now by nowFlow.collectAsStateWithLifecycle(HomeNow(null, 0))
    val queues by vm.queues.collectAsStateWithLifecycle()
    val homeSt by vm.settings.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme
    val shortScreen = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 620
    // Worked out off the main thread so scrolling and taps stay smooth with big libraries
    val mix = rememberBg(rows, emptyList<TrackRow>()) {
        val top = rows.filter { (it.playsTotal ?: 0) > 0 }.sortedByDescending { it.playsTotal }.take(40)
        (top + rows.shuffled().take(50)).distinctBy { it.track.key }.take(50).shuffled()
    }
    val topArtists = rememberBg(rows, emptyList<ArtistInfo>()) { artistsOf(rows).filter { it.plays > 0 && it.name.isNotEmpty() }.sortedByDescending { it.plays }.take(10) }
    val recentAlbums = rememberBg(rows, emptyList<AlbumInfo>()) {
        val recent = rows.sortedByDescending { it.track.dateAdded }.take(200)
        val l = albumsOf(recent).associateBy { it.key }
        recent.map { MainViewModel.albumKey(it.track) }.distinct().mapNotNull { l[it] }.take(10)
    }
    val never = rememberBg(rows, emptyList<TrackRow>()) { rows.filter { (it.playsTotal ?: 0) == 0 }.shuffled().take(12) }
    val screenW = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    val twoUp = (screenW - 24.dp - 8.dp) / 2     // album tiles: exactly 2 across
    val threeUp = (screenW - 24.dp - 20.dp) / 3  // artists / songs: exactly 3 across
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { u: Uri? -> u?.let { vm.exportCsv(it) } }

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
    val byKey = remember(rows) { rows.associateBy { it.track.key } }
    val top: List<Pair<TrackRow, Int>> = remember(inPeriod, rows, period) {
        if (period == StatPeriod.ALL) rows.filter { (it.playsTotal ?: 0) > 0 }.sortedByDescending { it.playsTotal }.take(5).map { it to (it.playsTotal ?: 0) }
        else inPeriod.groupingBy { it.key }.eachCount().entries.sortedByDescending { it.value }.mapNotNull { e -> byKey[e.key]?.let { it to e.value } }.take(5)
    }
    val rhythm = (0..6).map { d ->
        val day = weekStart.plusDays(d.toLong())
        events.filter { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() == day }.sumOf { it.listenedMs }
    }

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = if (homeSt.useAsLauncher) 220.dp else 144.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                CircleIconButton(Icons.Rounded.MoreVert, "Settings", size = 40.dp) { vm.open(Screen.Settings) }
                Spacer(Modifier.width(8.dp))
                if (homeSt.useAsLauncher) LauncherClock(vm, Modifier.weight(1f))
                else {
                    val h = java.time.LocalTime.now().hour
                    Text(when (h) { in 5..11 -> "Good morning"; in 12..17 -> "Good afternoon"; in 18..22 -> "Good evening"; else -> "Up late?" },
                        Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                }
                CircleIconButton(Icons.Rounded.Search, "Search", size = 40.dp) { vm.open(Screen.Search) }
            }
        }
        item {
            val subtitle = if (mix.isEmpty()) "Scan your music to build it" else "Today's mix for you"
            val playMix: () -> Unit = { if (mix.isNotEmpty()) vm.play("Your Mix", mix.map { it.track }, 0) else vm.rescan() }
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
        if (mix.size >= 3) item { Collage(mix.take(3)) { vm.play("Your Mix", mix.map { it.track }, it) } }
        if (rows.isNotEmpty()) item {
            LazyRow(Modifier.padding(top = 10.dp), contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { QuickChip(Icons.Rounded.Shuffle, "Shuffle all") { vm.shuffle("All songs", rows.map { it.track }) } }
                item { QuickChip(Icons.Rounded.Favorite, "Favourites") { vm.open(Screen.Detail(ListKind.FAVOURITES, "", "Favourites")) } }
                item { QuickChip(Icons.Rounded.NewReleases, "Recently added") { vm.open(Screen.Detail(ListKind.RECENTLY_ADDED, "", "Recently added")) } }
                item { QuickChip(Icons.Rounded.History, "History") { vm.open(Screen.Detail(ListKind.RECENTLY_PLAYED, "", "Recently played")) } }
            }
        }
        if (queues.isNotEmpty() && rows.isNotEmpty()) {
            item { HomeHeader("Jump back in") { vm.showQueues = true; vm.playerOpen = true } }
            item {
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

        // ---------------- Listening stats
        if (homeSt.showHomeStats) {
        item { HomeHeader("Listening stats") { vm.open(Screen.Stats) } }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(StatPeriod.entries) { p ->
                    FilterChip(period == p, { vm.statPeriod = p }, label = {
                        Text(when (p) { StatPeriod.TODAY -> "Today"; StatPeriod.WEEK -> "Week to date"; StatPeriod.MONTH -> "Month to date"; StatPeriod.YEAR -> "Year"; StatPeriod.ALL -> "All time" })
                    }, shape = CircleShape, border = null,
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = cs.primary, selectedLabelColor = cs.onPrimary))
                }
            }
        }
        item {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigStat(Icons.Rounded.Headphones, "Listening", formatDuration(listened), "${formatDuration(listened / days)} / day", Peach, OnPeach, Modifier.weight(1f))
                BigStat(Icons.Rounded.MusicNote, "Plays", "$plays", "$trackCount tracks", Lilac, OnLilac, Modifier.weight(1f))
            }
        }
        item {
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
        if (top.isNotEmpty()) {
            item { HomeHeader("Top songs") { vm.open(Screen.Detail(ListKind.MOST_PLAYED, "", "Most played")) } }
            itemsIndexed(top) { i, (r, n) ->
                Row(Modifier.fillMaxWidth().clickable { vm.play("Top songs", top.map { it.first.track }, i) }.padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Artwork(r.track.artUri(), size = 34.dp)
                    Text(r.track.title, Modifier.weight(1f).padding(horizontal = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    Text("$n", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
        }

        val artists = topArtists
        if (artists.isNotEmpty()) {
            item { HomeHeader("Top artists") { vm.libraryPage = 2; vm.selectTab(Tab.LIBRARY) } }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(artists, key = { it.name }) { a ->
                        Column(Modifier.width(threeUp).clip(MaterialTheme.shapes.medium).clickable { vm.open(Screen.Detail(ListKind.ARTIST, a.name, a.name)) },
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            InitialsAvatar(a.name, size = threeUp, art = a.art)
                            Text(a.name, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("%.0f%%".format(a.share * 100), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        if (homeSt.showHomeSmartMix) item { SmartMixCard(vm, rows) }
        if (recentAlbums.isNotEmpty()) {
            item { HomeHeader("Recently added") { vm.open(Screen.Detail(ListKind.RECENTLY_ADDED, "", "Recently added")) } }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(recentAlbums, key = { it.key }) { a -> Box(Modifier.width(twoUp)) { AlbumTile(a) { vm.open(Screen.Detail(ListKind.ALBUM, a.key, a.name)) } } }
                }
            }
        }
        if (homeSt.showHomeTransitions) item { TransitionsCard(vm) }
        if (never.isNotEmpty()) {
            item { HomeHeader("Never played") { vm.open(Screen.Detail(ListKind.NEVER_PLAYED, "", "Never played")) } }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(never) { i, r ->
                        Column(Modifier.width(threeUp).clip(MaterialTheme.shapes.small).clickable { vm.play("Never played", never.map { it.track }, i) }) {
                            Artwork(r.track.artUri(), size = threeUp)
                            Text(r.track.title, Modifier.padding(top = 3.dp), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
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

/** Section title with a small › that opens the full list. */
@Composable
private fun HomeHeader(t: String, onMore: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().then(if (onMore != null) Modifier.clickable(onClick = onMore) else Modifier)
        .padding(start = 16.dp, end = 8.dp, top = 22.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(t, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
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
