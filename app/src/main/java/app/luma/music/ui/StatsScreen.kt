package app.luma.music.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.luma.music.data.db.PlayEventEntity
import app.luma.music.playback.art
import app.luma.music.playback.artUri
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Full statistics: ranked songs and artists for a period, with CSV export. */
@Composable
fun StatsScreen(vm: MainViewModel) {
    val rows by vm.library.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme
    val period = vm.statPeriod
    val zone = ZoneId.systemDefault(); val today = LocalDate.now(zone)
    // "Previous" shows the last full week / month / year from this app's play log (Musicolet 5.9)
    var previous by remember { mutableStateOf(false) }
    val canPrev = period == StatPeriod.WEEK || period == StatPeriod.MONTH || period == StatPeriod.YEAR
    val prev = previous && canPrev
    val thisStart = when (period) {
        StatPeriod.TODAY -> today; StatPeriod.WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        StatPeriod.MONTH -> today.withDayOfMonth(1); StatPeriod.YEAR -> today.withDayOfYear(1); StatPeriod.ALL -> LocalDate.of(1970, 1, 1)
    }
    val startDate = if (!prev) thisStart else when (period) {
        StatPeriod.WEEK -> thisStart.minusWeeks(1); StatPeriod.MONTH -> thisStart.minusMonths(1); else -> thisStart.minusYears(1)
    }
    val start = startDate.atStartOfDay(zone).toInstant().toEpochMilli()
    val end = if (prev) thisStart.atStartOfDay(zone).toInstant().toEpochMilli() else Long.MAX_VALUE
    var events by remember { mutableStateOf<List<PlayEventEntity>>(emptyList()) }
    LaunchedEffect(period, prev) { events = vm.eventsSince(start).filter { it.at < end } }
    val byKey = remember(rows) { rows.associateBy { it.track.key } }
    // Today/week/month use this app's exact log; year and all time use the stored counters (they include imports)
    val ranked = remember(events, rows, period, prev) {
        when {
            prev -> events.groupingBy { it.key }.eachCount().mapNotNull { (k, n) -> byKey[k]?.let { it to n } }
            period == StatPeriod.ALL -> rows.map { it to (it.playsTotal ?: 0) }
            period == StatPeriod.YEAR -> rows.map { it to (if (it.lastPlayedAt != null && java.time.Instant.ofEpochMilli(it.lastPlayedAt).atZone(zone).year == today.year) it.playsYear ?: 0 else 0) }
            else -> events.groupingBy { it.key }.eachCount().mapNotNull { (k, n) -> byKey[k]?.let { it to n } }
        }.filter { it.second > 0 }.sortedByDescending { it.second }
    }
    val total = ranked.sumOf { it.second }.coerceAtLeast(1)
    val artists = remember(ranked) {
        ranked.flatMap { (r, n) -> MainViewModel.splitArtists(r.track.artist).map { it to n } }
            .groupBy({ it.first }, { it.second }).map { (a, l) -> a to l.sum() }.sortedByDescending { it.second }
    }
    var showArtists by remember { mutableStateOf(false) }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { u: Uri? -> u?.let { vm.exportCsv(it) } }
    val artistCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { u: Uri? -> u?.let { vm.exportArtistsCsv(it) } }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { vm.back() }
            Text(tr("Listening stats"), Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.headlineSmall)
            CircleIconButton(Icons.Rounded.AutoAwesome, tr("Your year in music")) { vm.open(Screen.YearReview) }
            androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
            CircleIconButton(Icons.Rounded.Share, "Share summary") {
                val label = when (period) { StatPeriod.TODAY -> "today"; StatPeriod.WEEK -> "this week"; StatPeriod.MONTH -> "this month"; StatPeriod.YEAR -> "this year"; StatPeriod.ALL -> "all time" }
                vm.shareSummary(label, ranked.map { "${it.first.track.title} – ${it.first.track.artist}" to it.second }, artists)
            }
            androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
            CircleIconButton(Icons.Rounded.Download, "Export CSV") { if (showArtists) artistCsv.launch("most-played-artists.csv") else csv.launch("most-played-songs.csv") }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(StatPeriod.entries) { p ->
                FilterChip(period == p, { vm.statPeriod = p }, label = {
                    Text(when (p) { StatPeriod.TODAY -> "Today"; StatPeriod.WEEK -> "Week"; StatPeriod.MONTH -> "Month"; StatPeriod.YEAR -> "Year"; StatPeriod.ALL -> "All time" })
                }, shape = CircleShape, border = null, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = cs.primary, selectedLabelColor = cs.onPrimary))
            }
        }
        if (canPrev) Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(!previous, { previous = false }, label = { Text("This ${period.name.lowercase()}") }, shape = CircleShape)
            FilterChip(previous, { previous = true }, label = { Text("Previous ${period.name.lowercase()}") }, shape = CircleShape)
        }
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(!showArtists, { showArtists = false }, label = { Text("Songs · ${ranked.size}") }, shape = CircleShape)
            FilterChip(showArtists, { showArtists = true }, label = { Text("Artists · ${artists.size}") }, shape = CircleShape)
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = ListBottomPadding) {
            // Time actually listened (paused and skipped-over parts don't count), not the songs' lengths
            item { Text("$total plays · ${formatDuration(events.sumOf { it.listenedMs })} " + tr("listened") + if (prev) " · from this app's own history" else "", Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) }
            if (!showArtists) itemsIndexed(ranked.take(200)) { i, (r, n) ->
                Row(Modifier.fillMaxWidth().clickable { vm.play("Top songs", ranked.take(200).map { it.first.track }, i) }.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", Modifier.width(28.dp), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                    Artwork(r.track.art(), size = 40.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(r.track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        Text(r.track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    Text("$n", style = MaterialTheme.typography.labelLarge)
                }
            } else itemsIndexed(artists) { i, (a, n) ->
                val share = n / total.toFloat()
                Row(Modifier.fillMaxWidth().clickable { vm.open(Screen.Detail(ListKind.ARTIST, a, a.ifEmpty { "Unknown artist" })) }.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", Modifier.width(28.dp), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                    InitialsAvatar(a.ifEmpty { "?" }, size = 36.dp)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Row { Text(a.ifEmpty { "Unknown artist" }, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                            Text("%.1f%% · %d".format(share * 100, n), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) }
                        Box(Modifier.padding(top = 3.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(cs.surfaceVariant)) {
                            Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).height(4.dp).background(cs.primary))
                        }
                    }
                }
            }
        }
    }
}
