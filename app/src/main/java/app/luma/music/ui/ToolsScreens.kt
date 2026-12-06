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

@Composable
fun EqualizerScreen(vm: MainViewModel) {
    val eq by vm.engine.eq.state.collectAsStateWithLifecycle()
    val st by vm.settings.collectAsStateWithLifecycle()
    val luma = eq.engine == app.luma.music.data.EqEngine.LUMA
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { vm.back() }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text("Equaliser", style = MaterialTheme.typography.titleLarge)
                Text("For: ${eq.deviceName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(eq.enabled, { vm.engine.eq.setEnabled(it) }, enabled = eq.available)
        }
        LazyColumn(Modifier.padding(horizontal = 16.dp), contentPadding = ListBottomPadding) {
            item {
                Text("Engine", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row {
                    FilterChip(luma, { vm.updateSettings { it.copy(eqEngine = app.luma.music.data.EqEngine.LUMA) } }, label = { Text("Shir (built-in)") }, modifier = Modifier.padding(end = 6.dp))
                    FilterChip(!luma, { vm.updateSettings { it.copy(eqEngine = app.luma.music.data.EqEngine.SYSTEM) } }, label = { Text("Phone's own") })
                }
                Text(if (luma) "Works the same on every phone. Choose how many bands you want."
                    else "Uses the equaliser your phone provides; bands and presets depend on the phone.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (luma) item {
                Text("Bands", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 10.dp))
                androidx.compose.foundation.lazy.LazyRow {
                    items(listOf(3, 5, 10, 15, 31)) { n ->
                        FilterChip(st.eqBands == n, { vm.updateSettings { it.copy(eqBands = n) } }, label = { Text("$n") }, modifier = Modifier.padding(end = 6.dp))
                    }
                }
            }
            if (!eq.available) { item { Text("This phone doesn't offer a system equaliser for apps. Switch to the built-in one above.", Modifier.padding(vertical = 16.dp)) }; return@LazyColumn }
            item {
                Text("Presets", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 10.dp))
                androidx.compose.foundation.lazy.LazyRow {
                    items(eq.presets.size) { i ->
                        FilterChip(eq.preset == i, { vm.engine.eq.usePreset(i) }, label = { Text(eq.presets[i]) }, modifier = Modifier.padding(end = 6.dp))
                    }
                }
            }
            if (luma) {
                item { DbSlider("Pre-amp", eq.preampDb, -12f..12f, eq.enabled) { vm.engine.eq.setPreamp(it) } }
                item { DbSlider("Bass boost", eq.bassDb, 0f..12f, eq.enabled) { vm.engine.eq.setBass(it) } }
            }
            item { Text("Bands", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 10.dp)) }
            itemsIndexed(eq.bands) { i, b ->
                Column(Modifier.padding(vertical = 2.dp)) {
                    Row {
                        Text(if (b.centerHz >= 1000) "%.1f kHz".format(b.centerHz / 1000f).replace(".0 ", " ") else "${b.centerHz} Hz", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Text("%+.1f dB".format(b.levelMb / 100f), style = MaterialTheme.typography.bodySmall)
                    }
                    Slider(b.levelMb.toFloat(), { vm.engine.eq.setBand(i, it.toInt()) }, valueRange = eq.minMb.toFloat()..eq.maxMb.toFloat(), enabled = eq.enabled)
                }
            }
            if (luma) item {
                Text("Balance", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("L", style = MaterialTheme.typography.bodySmall)
                    Slider(st.balance, { v -> vm.updateSettings { it.copy(balance = if (kotlin.math.abs(v) < 0.04f) 0f else v) } }, Modifier.weight(1f).padding(horizontal = 8.dp), valueRange = -1f..1f)
                    Text("R", style = MaterialTheme.typography.bodySmall)
                }
            }
            item { TextButton({ vm.engine.eq.reset() }) { Text("Reset to flat") } }
        }
    }
}

@Composable
private fun DbSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, enabled: Boolean, onChange: (Float) -> Unit) {
    Column(Modifier.padding(top = 6.dp)) {
        Row {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            Text("%+.1f dB".format(value), style = MaterialTheme.typography.bodySmall)
        }
        Slider(value, onChange, valueRange = range, enabled = enabled)
    }
}
