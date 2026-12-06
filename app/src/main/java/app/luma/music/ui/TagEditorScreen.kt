package app.luma.music.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.luma.music.data.ArtworkChange
import app.luma.music.data.AudioFiles
import app.luma.music.data.TagField
import kotlinx.coroutines.launch

/**
 * Tag editor for one song or a batch (Musicolet: "edit tags of multiple songs at once").
 * In batch mode a field shows a value only when every song shares it; leaving a
 * "Multiple values" field untouched keeps each song's own value.
 */
@Composable
fun TagEditorScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val rows by vm.library.collectAsStateWithLifecycle()
    val tracks = remember(vm.tagEditKeys, rows) { val k = vm.tagEditKeys.toSet(); rows.map { it.track }.filter { it.key in k } }
    val values = remember { mutableStateMapOf<TagField, String>() }
    val original = remember { mutableStateMapOf<TagField, String?>() } // null = mixed
    var art by remember { mutableStateOf<ArtworkChange>(ArtworkChange.Keep) }
    var currentArt by remember { mutableStateOf<ByteArray?>(null) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(0) }
    var fileName by remember { mutableStateOf("") }
    val single = tracks.size == 1

    LaunchedEffect(tracks.map { it.key }) {
        loading = true
        val tags = tracks.mapNotNull { AudioFiles.readTags(it.path) }
        TagField.entries.forEach { f ->
            val vs = tags.map { it.values[f].orEmpty() }.distinct()
            original[f] = vs.singleOrNull() ?: if (tags.isEmpty()) "" else null
            values[f] = vs.singleOrNull() ?: ""
        }
        currentArt = tracks.firstOrNull()?.let { AudioFiles.readArtwork(it.path) }
        fileName = tracks.firstOrNull()?.path?.substringAfterLast('/')?.substringBeforeLast('.').orEmpty()
        loading = false
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u: Uri? ->
        u?.let { uri ->
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@let
            art = ArtworkChange.Replace(bytes, ctx.contentResolver.getType(uri) ?: "image/jpeg")
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { vm.back() }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(if (single) "Edit tags" else "Edit ${tracks.size} songs", style = MaterialTheme.typography.titleLarge)
                if (single) Text(tracks.first().path.substringAfterLast('/'), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            CircleIconButton(Icons.Rounded.Check, "Save", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary) {
                if (saving > 0 || loading) return@CircleIconButton
                if (vm.needsFullAccess()) return@CircleIconButton
                val edits = TagField.entries.associateWith { f ->
                    val v = values[f].orEmpty()
                    when {
                        original[f] == null && v.isEmpty() -> null       // mixed and untouched: keep each song's value
                        original[f] == v -> null                          // unchanged
                        else -> v
                    }
                }
                saving = 1
                vm.viewModelScope.launch {
                    val failed = AudioFiles.writeTags(ctx, tracks.map { it.path }, edits, art) { saving = it + 1 }
                    if (single && fileName.isNotBlank() && fileName != tracks.first().path.substringAfterLast('/').substringBeforeLast('.')) {
                        AudioFiles.rename(ctx, tracks.first().path, fileName).onFailure { vm.message = it.message }
                    }
                    saving = 0
                    vm.message = if (failed.isEmpty()) "Saved ${tracks.size} songs" else "${failed.size} failed: ${failed.values.first()}"
                    vm.rescan(show = false, full = true); vm.lyricsVersion++; vm.back()
                }
            }
        }
        if (loading) PixelProgressBar(Modifier.fillMaxWidth())
        if (saving > 0) PixelProgressBar(Modifier.fillMaxWidth()) { (saving - 1) / tracks.size.coerceAtLeast(1).toFloat() }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), contentPadding = ListBottomPadding) {
            item {
                Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val shown = when (val a = art) { is ArtworkChange.Replace -> a.bytes; ArtworkChange.Remove -> null; ArtworkChange.Keep -> currentArt }
                    Box(Modifier.size(96.dp).clip(MaterialTheme.shapes.medium)) {
                        val bmp = remember(shown) { shown?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
                        if (bmp != null) Image(bmp, "Artwork", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else Artwork(null, size = 96.dp)
                    }
                    Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton({ picker.launch("image/*") }) { androidx.compose.material3.Icon(Icons.Rounded.Image, null); Text("  Change artwork") }
                        TextButton({ art = ArtworkChange.Remove }) { androidx.compose.material3.Icon(Icons.Rounded.Delete, null); Text("  Remove artwork") }
                        if (art != ArtworkChange.Keep) TextButton({ art = ArtworkChange.Keep }) { androidx.compose.material3.Icon(Icons.AutoMirrored.Rounded.Undo, null); Text("  Undo") }
                    }
                }
            }
            if (single) item {
                OutlinedTextField(fileName, { fileName = it }, Modifier.fillMaxWidth().padding(vertical = 4.dp), label = { Text("File name") }, singleLine = true)
            }
            items(TagField.entries) { f ->
                OutlinedTextField(
                    values[f].orEmpty(), { values[f] = it }, Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    label = { Text(f.label) }, singleLine = !f.multiline, minLines = if (f == TagField.LYRICS) 4 else 1,
                    placeholder = { if (original[f] == null) Text("Multiple values (unchanged)") },
                )
            }
            item {
                Text("Changes are written into the files. Needs \"All files access\" on Android 11+.", Modifier.padding(vertical = 12.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

