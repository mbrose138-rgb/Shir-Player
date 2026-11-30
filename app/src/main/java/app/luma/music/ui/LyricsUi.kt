package app.luma.music.ui

import androidx.lifecycle.viewModelScope
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.luma.music.data.AudioFiles
import app.luma.music.data.Lrc
import app.luma.music.data.LrcLine
import app.luma.music.data.LyricsResult
import app.luma.music.data.LyricsSource
import app.luma.music.data.TagField
import app.luma.music.data.ArtworkChange
import kotlinx.coroutines.launch

/**
 * Lyrics in the player: synced lines highlight and scroll, tap a line to jump there.
 * Long-press selects lines → copy, share, or A-B repeat them (Musicolet 6.9).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LyricsPanel(vm: MainViewModel, fg: Color, muted: Color, modifier: Modifier = Modifier) {
    val s by vm.engine.state.collectAsStateWithLifecycle()
    val st by vm.settings.collectAsStateWithLifecycle()
    val t = s.track ?: return
    val ctx = LocalContext.current
    var result by remember(t.key) { mutableStateOf<LyricsResult?>(null) }
    LaunchedEffect(t.key, vm.lyricsVersion) { result = vm.c.lyrics.load(t) }
    val r = result
    val sel = remember(t.key) { mutableStateListOf<Int>() }
    val list = rememberLazyListState()
    val cur = if (r?.synced == true) Lrc.currentIndex(r.lines, s.positionMs) else -1
    LaunchedEffect(cur) { if (cur >= 0 && st.lyricsAutoScroll && sel.isEmpty()) list.animateScrollToItem((cur - 2).coerceAtLeast(0)) }

    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(onClick = {
                val opts = LyricsSource.entries
                vm.pick(MainViewModel.ChoiceSpec("Lyrics source for this song", opts.map { it.label }, opts.indexOf(r?.chosen ?: LyricsSource.AUTO),
                    opts.map { if (it == LyricsSource.AUTO || it == LyricsSource.NONE || r?.available?.contains(it) == true) null else "Not available for this song" }) { i ->
                    vm.chooseLyricsSource(t.key, opts[i]) })
            }, shape = CircleShape, color = fg.copy(alpha = 0.14f)) {
                Text(r?.source?.label ?: "…", Modifier.padding(horizontal = 10.dp, vertical = 4.dp), color = fg, style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.weight(1f))
            if (sel.isNotEmpty()) {
                val chosen = sel.sorted().mapNotNull { r?.lines?.getOrNull(it) }
                IconButton({
                    ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Lyrics", chosen.joinToString("\n") { it.text }))
                    vm.message = "Copied"; sel.clear()
                }) { Icon(Icons.Rounded.ContentCopy, "Copy lines", tint = fg) }
                IconButton({
                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, chosen.joinToString("\n") { it.text } + "\n— ${t.title}, ${t.artist}"), "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    sel.clear()
                }) { Icon(Icons.Rounded.Share, "Share lines", tint = fg) }
                if (r?.synced == true) IconButton({
                    val ix = sel.sorted(); val a = r.lines[ix.first()].timeMs ?: 0
                    val b = r.lines.getOrNull(ix.last() + 1)?.timeMs ?: s.durationMs
                    vm.engine.setAbRepeat(a, b); vm.message = "Repeating ${formatTime(a)}–${formatTime(b)}"; sel.clear()
                }) { Icon(Icons.Rounded.Repeat, "A-B repeat these lines", tint = fg) }
                IconButton({ sel.clear() }) { Icon(Icons.Rounded.Close, "Cancel selection", tint = fg) }
            } else {
                if (vm.engine.abRepeat != null) TextButton({ vm.engine.clearAbRepeat() }) { Text("Stop A-B", color = fg) }
                IconButton({ vm.open(Screen.LyricsEditor(t.key)) }) { Icon(Icons.Rounded.Edit, "Create or edit lyrics", tint = fg) }
            }
        }
        if (r == null) return@Column
        if (r.lines.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No lyrics", color = muted)
                    TextButton({ vm.open(Screen.LyricsEditor(t.key)) }) { Text("Add lyrics", color = fg) }
                }
            }
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize(), state = list) {
            itemsIndexed(r.lines) { i, l ->
                val active = i == cur
                val selected = i in sel
                Text(l.text.ifBlank { "♪" },
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (selected) fg.copy(alpha = 0.18f) else Color.Transparent)
                        .combinedClickable(
                            onClick = { if (sel.isNotEmpty()) { if (selected) sel.remove(i) else sel.add(i) } else l.timeMs?.let { vm.engine.seekTo(it) } },
                            onLongClick = { if (!selected) sel.add(i) },
                        ).padding(horizontal = 6.dp, vertical = 5.dp),
                    color = if (!r.synced || active) fg else muted, fontSize = st.lyricsTextSizeSp.sp,
                    lineHeight = (st.lyricsTextSizeSp * 1.35f).sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

/**
 * Create / edit lyrics (Musicolet 6.4 + 6.9): type or import text, then sync it by tapping "Stamp"
 * as each line is sung. Save in Luma, as an .lrc file next to the song, or embedded in the song.
 */
@Composable
fun LyricsEditorScreen(vm: MainViewModel, key: String) {
    val s by vm.engine.state.collectAsStateWithLifecycle()
    val rows by vm.library.collectAsStateWithLifecycle()
    val t = rows.firstOrNull { it.track.key == key }?.track ?: vm.engine.trackFor(key)
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var text by remember(key) { mutableStateOf("") }
    var syncing by remember { mutableStateOf(false) }
    var lineIdx by remember { mutableIntStateOf(0) }
    LaunchedEffect(key) { if (t != null) text = vm.c.lyrics.load(t).raw }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? ->
        u?.let { scope.launch { text = ctx.contentResolver.openInputStream(it)?.use { st -> String(st.readBytes()) } ?: text } }
    }
    val cs = MaterialTheme.colorScheme
    if (t == null) { Text("Song not found", Modifier.padding(24.dp)); return }
    val playingThis = s.track?.key == key

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(bottom = 76.dp)) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { vm.back() }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(if (syncing) "Sync lyrics" else "Edit lyrics", style = MaterialTheme.typography.titleLarge)
                Text(t.title, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1)
            }
            IconButton({ importer.launch(arrayOf("*/*")) }) { Icon(Icons.Rounded.FileOpen, "Import .lrc or text file") }
        }
        if (!syncing) {
            OutlinedTextField(text, { text = it }, Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                placeholder = { Text("Paste or type lyrics, one line per line. Tap Sync to add timings.") }, textStyle = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("Sync", Icons.Rounded.Timer, false, Modifier.weight(1f)) {
                    if (!playingThis) vm.play(t.title, listOf(t), 0)
                    text = text.lines().joinToString("\n") { Regex("^(\\[\\d+:\\d+(?:[.:]\\d+)?])+").replace(it, "") }
                    lineIdx = 0; syncing = true
                }
                PillButton("Save", Icons.Rounded.Edit, true, Modifier.weight(1f)) { saveChoice(vm, t, text) }
            }
        } else {
            val lines = remember(syncing) { mutableStateListOf<LrcLine>().apply { addAll(text.lines().filter { it.isNotBlank() }.map { LrcLine(null, it) }) } }
            val listState = rememberLazyListState()
            LaunchedEffect(lineIdx) { listState.animateScrollToItem((lineIdx - 2).coerceAtLeast(0)) }
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp), state = listState) {
                itemsIndexed(lines) { i, l ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (i == lineIdx) cs.secondaryContainer else Color.Transparent)
                        .padding(8.dp)) {
                        Text(l.timeMs?.let { Lrc.stamp(it) } ?: "[--:--.--]", Modifier.width(84.dp), color = cs.primary, style = MaterialTheme.typography.labelMedium)
                        Text(l.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Text("${formatTime(s.positionMs)} · line ${(lineIdx + 1).coerceAtMost(lines.size)} of ${lines.size}", Modifier.fillMaxWidth().padding(4.dp),
                textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                CircleIconButton(Icons.AutoMirrored.Rounded.Undo, "Back one line", size = 48.dp) {
                    if (lineIdx > 0) { lineIdx--; lines[lineIdx] = lines[lineIdx].copy(timeMs = null); vm.engine.seekTo((vm.engine.player.currentPosition - 3000).coerceAtLeast(0)) }
                }
                CircleIconButton(if (s.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play/pause", size = 48.dp) { vm.engine.togglePlay() }
                Surface(onClick = {
                    if (lineIdx < lines.size) { lines[lineIdx] = lines[lineIdx].copy(timeMs = vm.engine.player.currentPosition); lineIdx++ }
                }, shape = RoundedCornerShape(20.dp), color = cs.primary, modifier = Modifier.weight(1f).height(56.dp)) {
                    Box(contentAlignment = Alignment.Center) { Text(if (lineIdx < lines.size) "Stamp line" else "All lines timed", color = cs.onPrimary, style = MaterialTheme.typography.titleMedium) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton({ syncing = false }, Modifier.weight(1f)) { Text("Back to text") }
                TextButton({ text = Lrc.toText(lines); syncing = false; saveChoice(vm, t, text) }, Modifier.weight(1f)) { Text("Save LRC") }
            }
        }
    }
}

private fun saveChoice(vm: MainViewModel, t: app.luma.music.data.db.TrackEntity, text: String) {
    val opts = listOf("Save in Shir Player", "Save as .lrc file next to the song", "Embed in the song file")
    vm.pick(MainViewModel.ChoiceSpec("Save lyrics", opts, -1, listOf("Only this app sees them", "Needs All files access; other apps can read it", "Writes the song's tags; needs All files access")) { i ->
        vm.saveLyrics(t, text, i)
    })
}

/** Called from MainViewModel; kept here with the lyrics UI. */
fun MainViewModel.saveLyrics(t: app.luma.music.data.db.TrackEntity, text: String, where: Int) = viewModelScope.launch {
    val app = getApplication<android.app.Application>()
    when (where) {
        0 -> { c.lyrics.save(t.key, text); c.lyrics.choose(t.key, LyricsSource.SAVED) }
        1 -> {
            if (needsFullAccess()) return@launch
            AudioFiles.writeSidecarLrc(app, t.path, text).onFailure { message = it.message; return@launch }
            c.lyrics.choose(t.key, LyricsSource.LRC_FILE)
        }
        else -> {
            if (needsFullAccess()) return@launch
            val failed = AudioFiles.writeTags(app, listOf(t.path), mapOf(TagField.LYRICS to text), ArtworkChange.Keep)
            if (failed.isNotEmpty()) { message = failed.values.first(); return@launch }
            c.lyrics.choose(t.key, LyricsSource.EMBEDDED)
        }
    }
    lyricsVersion++; message = "Lyrics saved"; back()
}

fun MainViewModel.chooseLyricsSource(key: String, src: LyricsSource) = viewModelScope.launch {
    c.lyrics.choose(key, src); lyricsVersion++
}
