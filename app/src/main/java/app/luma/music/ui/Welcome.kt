package app.luma.music.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.luma.music.data.ThemeMode

/**
 * The welcome screens on first open: 1) allow music access, 2) choose which folders go in the library,
 * 3) pick a theme and language. "Skip" on any step finishes straight away.
 */
@Composable
fun WelcomeScreen(vm: MainViewModel) {
    val step = vm.welcomeStep
    BackHandler(enabled = step > 0) { vm.welcomeStep = step - 1 }
    // Access allowed while on the first step (here or earlier): go on to the folders
    LaunchedEffect(vm.musicAccess) { if (vm.musicAccess && vm.welcomeStep == 0) vm.welcomeStep = 1 }
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(cs.surface).statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
        // Progress dots and Skip
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { i ->
                    Box(Modifier.height(6.dp).width(if (i == step) 22.dp else 6.dp).clip(CircleShape)
                        .background(if (i <= step) cs.primary else cs.outlineVariant))
                }
            }
            TextButton({ vm.finishWelcome() }) { Text(tr("Skip")) }
        }
        when (step) {
            0 -> AccessStep(vm, Modifier.weight(1f))
            1 -> FoldersStep(vm, Modifier.weight(1f))
            else -> LookStep(vm, Modifier.weight(1f))
        }
    }
}

@Composable
private fun StepHeading(icon: ImageVector, title: String, body: String) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.padding(top = 24.dp).size(72.dp).clip(RoundedCornerShape(22.dp)).background(cs.primaryContainer), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(36.dp), tint = cs.onPrimaryContainer)
    }
    Text(tr(title), Modifier.padding(top = 20.dp), style = MaterialTheme.typography.headlineMedium)
    Text(tr(body), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant)
}

@Composable
private fun AccessStep(vm: MainViewModel, modifier: Modifier) {
    Column(modifier.fillMaxWidth()) {
        StepHeading(Icons.Rounded.MusicNote, "Welcome to Shir Player",
            "A music player for the songs on your phone. Setting up takes a few seconds.")
        Spacer(Modifier.weight(1f))
        Text(tr("Shir Player needs to see the music files on this phone. Nothing leaves the device."),
            Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button({ if (vm.musicAccess) vm.welcomeStep = 1 else vm.askMusicAccess() }, Modifier.fillMaxWidth().height(52.dp)) {
            Text(tr(if (vm.musicAccess) "Continue" else "Allow music access"))
        }
    }
}

@Composable
private fun FoldersStep(vm: MainViewModel, modifier: Modifier) {
    val rows by vm.library.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme
    // Folder -> number of songs, biggest first
    val folders = remember(rows) { rows.groupingBy { it.track.folder }.eachCount().toList().sortedByDescending { it.second } }
    Column(modifier.fillMaxWidth()) {
        StepHeading(Icons.Rounded.Folder, "Your music",
            if (rows.isEmpty()) "Looking for songs on this phone…"
            else tr("Found") + " ${rows.size} " + tr("songs in") + " ${folders.size} " + tr("folders. Untick any folder you don't want in your library."))
        if (rows.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (vm.scanning) PixelLoading(caption = tr("Looking for music on this phone…"))
                else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(tr("No music found yet. Copy songs into the Music or Download folder, then scan again."),
                        textAlign = TextAlign.Center, color = cs.onSurfaceVariant)
                    TextButton({ vm.rescan(show = false, full = true) }) { Text(tr("Scan again")) }
                }
            }
        } else LazyColumn(Modifier.weight(1f).padding(top = 12.dp)) {
            items(folders, key = { it.first }) { (folder, n) ->
                val on = folder !in vm.welcomeOff
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { if (on) vm.welcomeOff.add(folder) else vm.welcomeOff.remove(folder) }
                    .padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(on, { v -> if (v) vm.welcomeOff.remove(folder) else vm.welcomeOff.add(folder) })
                    Column(Modifier.weight(1f)) {
                        Text(folder.substringAfterLast('/').ifEmpty { folder }, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("$n " + tr("songs") + " · " + folder, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Button({ vm.welcomeStep = 2 }, Modifier.fillMaxWidth().padding(top = 12.dp).height(52.dp)) { Text(tr("Next")) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LookStep(vm: MainViewModel, modifier: Modifier) {
    val st by vm.settings.collectAsStateWithLifecycle()
    Column(modifier.fillMaxWidth()) {
        StepHeading(Icons.Rounded.Palette, "Make it yours", "Pick a look and a language. You can change these any time in Settings.")
        Text(tr("Theme"), Modifier.padding(top = 24.dp, bottom = 6.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(ThemeMode.SYSTEM to "Follow phone", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark", ThemeMode.BLACK to "Black").forEach { (m, name) ->
                FilterChip(st.theme == m, { vm.updateSettings { it.copy(theme = m) } }, { Text(tr(name)) })
            }
        }
        Text(tr("Language"), Modifier.padding(top = 18.dp, bottom = 6.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            I18n.CHOICES.forEach { (code, name) ->
                FilterChip(st.language == code, { vm.updateSettings { it.copy(language = code) } }, { Text(if (code.isEmpty()) tr(name) else name) })
            }
        }
        Spacer(Modifier.weight(1f))
        Button({ vm.finishWelcome() }, Modifier.fillMaxWidth().height(52.dp)) { Text(tr("Start listening")) }
    }
}
