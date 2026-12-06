package app.luma.music.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.luma.music.data.db.PlayEventEntity
import app.luma.music.playback.art
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** "Your year in music": listening time, top songs and artists, and month by month, from this app's own play log. */
@Composable
fun YearReviewScreen(vm: MainViewModel) {
    val rows by vm.library.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    val year = LocalDate.now(zone).year
    var events by remember { mutableStateOf<List<PlayEventEntity>?>(null) }
    LaunchedEffect(Unit) { events = vm.eventsSince(LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()) }
    val ev = events
    val byKey = remember(rows) { rows.associateBy { it.track.key } }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { vm.back() }
            Text(tr("Your year in music"), Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.headlineSmall)
        }
        if (ev == null) { PixelLoadingBox(Modifier.fillMaxSize()); return@Column }
        val listened = ev.sumOf { it.listenedMs }
        val topSongs = ev.groupingBy { it.key }.eachCount().entries.sortedByDescending { it.value }.mapNotNull { e -> byKey[e.key]?.let { it to e.value } }.take(5)
        val topArtists = ev.mapNotNull { e -> byKey[e.key]?.let { r -> MainViewModel.splitArtists(r.track.artist).firstOrNull()?.takeIf { it.isNotBlank() }?.let { it to r } } }
            .groupBy({ it.first }, { it.second }).map { (a, l) -> Triple(a, l.size, l.first()) }.sortedByDescending { it.second }.take(5)
        val months = (1..12).map { m -> ev.filter { Instant.ofEpochMilli(it.at).atZone(zone).monthValue == m }.sumOf { it.listenedMs } }
        val bestMonth = months.indices.maxByOrNull { months[it] }?.takeIf { months[it] > 0 }
        val monthNames = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Big headline card
            item {
                Surface(shape = RoundedCornerShape(32.dp), color = cs.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(24.dp)) {
                        Text("$year", style = MaterialTheme.typography.titleMedium, color = cs.onPrimaryContainer.copy(alpha = 0.7f))
                        Text(formatDuration(listened), fontSize = 48.sp, lineHeight = 52.sp, fontWeight = FontWeight.Medium, color = cs.onPrimaryContainer)
                        Text("of music so far · ${ev.size} plays · ${ev.map { it.key }.distinct().size} different songs",
                            style = MaterialTheme.typography.bodyMedium, color = cs.onPrimaryContainer)
                        bestMonth?.let { Text("Your biggest month: ${monthNames[it]}", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleSmall, color = cs.onPrimaryContainer) }
                    }
                }
            }
            if (ev.isEmpty()) item {
                Text("Nothing yet this year. Play some music and come back!", Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center, color = cs.onSurfaceVariant)
            }
            // Month by month
            if (ev.isNotEmpty()) item {
                Surface(shape = RoundedCornerShape(28.dp), color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp)) {
                        Text("Month by month", style = MaterialTheme.typography.titleMedium)
                        val max = (months.maxOrNull() ?: 0L).coerceAtLeast(1L)
                        Row(Modifier.fillMaxWidth().height(110.dp).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
                            months.forEachIndexed { i, v ->
                                Box(Modifier.weight(1f).fillMaxHeight((v / max.toFloat()).coerceAtLeast(0.03f)).clip(RoundedCornerShape(6.dp))
                                    .background(if (i == bestMonth) cs.primary else cs.secondaryContainer))
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            monthNames.forEach { Text(it.take(1), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant) }
                        }
                    }
                }
            }
            if (topSongs.isNotEmpty()) item { Text(tr("Top songs"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 6.dp)) }
            itemsIndexed(topSongs, key = { _, p -> "s_" + p.first.track.key }) { i, (r, n) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", Modifier.width(28.dp), style = MaterialTheme.typography.titleLarge, color = cs.primary)
                    Artwork(r.track.art(), size = 52.dp, shape = RoundedCornerShape(14.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(r.track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(r.track.artist, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("$n", Modifier.clip(CircleShape).background(cs.secondaryContainer).padding(horizontal = 10.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelMedium, color = cs.onSecondaryContainer)
                }
            }
            if (topArtists.isNotEmpty()) item { Text(tr("Top artists"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 6.dp)) }
            itemsIndexed(topArtists, key = { _, a -> "a_" + a.first }) { i, (a, n, r) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", Modifier.width(28.dp), style = MaterialTheme.typography.titleLarge, color = cs.primary)
                    InitialsAvatar(a, size = 52.dp, art = r.track.art())
                    Text(a, Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("$n plays", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                }
            }
            if (ev.isNotEmpty()) item {
                Spacer(Modifier.height(4.dp))
                androidx.compose.material3.Button({
                    val text = buildString {
                        append("My $year in music with Shir Player: ${formatDuration(listened)}, ${ev.size} plays.\n")
                        if (topSongs.isNotEmpty()) append("\nTop songs:\n" + topSongs.mapIndexed { i, (r, _) -> "${i + 1}. ${r.track.title} – ${r.track.artist}" }.joinToString("\n") + "\n")
                        if (topArtists.isNotEmpty()) append("\nTop artists:\n" + topArtists.mapIndexed { i, t -> "${i + 1}. ${t.first}" }.joinToString("\n"))
                    }
                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }, Modifier.fillMaxWidth().height(54.dp)) {
                    androidx.compose.material3.Icon(Icons.Rounded.Share, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text("Share my year")
                }
            }
        }
    }
}
