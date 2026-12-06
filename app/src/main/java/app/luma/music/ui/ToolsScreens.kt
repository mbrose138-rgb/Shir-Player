package app.luma.music.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.luma.music.backup.MusicoletImporter

@Composable
fun ImportScreen(vm: MainViewModel) {
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? -> u?.let { vm.previewImport(it) } }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { vm.back() }
            Text("Restore a Musicolet backup", Modifier.padding(start = 10.dp), style = MaterialTheme.typography.titleLarge)
        }
        LazyColumn(Modifier.padding(horizontal = 16.dp), contentPadding = ListBottomPadding) {
            item {
                Text("In Musicolet: Settings → Backup and restore → Backup. Pick that .zip here. Your music should be scanned first, so stats can attach to the files on this phone. Importing the same backup twice changes nothing.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                PillButton("Choose backup file", Icons.Rounded.FileOpen, true, Modifier.padding(vertical = 12.dp)) { pick.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }
            }
            if (vm.importBusy) item { PixelLoading(Modifier.fillMaxWidth(), "Reading the backup…") }
            vm.importError?.let { e -> item { Text(e, color = MaterialTheme.colorScheme.error) } }
            val r = vm.importResult ?: vm.importPreview
            if (r != null) {
                item { Text(if (vm.importResult != null) "Imported" else if (r.alreadyImported) "Already imported — nothing to do" else "Preview",
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 8.dp)) }
                item { ReportTable(r) }
                if (vm.importResult == null && !r.alreadyImported && !vm.importBusy) item {
                    PillButton("Import now", Icons.Rounded.Download, true, Modifier.padding(vertical = 12.dp)) { vm.runImport() }
                }
            }
        }
    }
}

@Composable
private fun ReportTable(r: MusicoletImporter.Report) {
    val lines = listOf(
        "Songs in backup" to "${r.songs}",
        "Found on this phone" to "${r.songsOnDevice}",
        "Lifetime plays" to "${r.lifetimePlays} (${r.songsWithPlays} songs)",
        "Saved positions" to "${r.savedPositions}",
        "Per-song speed" to "${r.speedOverrides}",
        "Playlists" to "${r.playlists} (${r.playlistEntries} songs)",
        "Favourites" to "${r.favourites}",
        "Queues" to "${r.queues} (${r.queueEntries} songs)" + if (r.activeQueue.isNotEmpty()) ", active: ${r.activeQueue}" else "",
        "Audio devices" to "${r.devices}",
        "Notes" to "${r.notes} in ${r.noteFiles} songs",
        "Period history files" to "${r.periodFiles} (kept as-is)",
        "Raw settings" to "${r.prefs} (kept, not applied)",
    )
    Column {
        lines.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(k, Modifier.width(130.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(v, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (r.songsOnDevice < r.songs) Text("Songs not on this phone keep their stats and reappear if the files are added later.",
            Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (r.prefHints.isNotEmpty()) {
            Text("Musicolet settings that may matter (not applied automatically):", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium)
            r.prefHints.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
        }
        r.warnings.forEach { Text("⚠ $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
    }
}

