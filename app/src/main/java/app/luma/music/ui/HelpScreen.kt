package app.luma.music.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.luma.music.BuildConfig

private val WHATS_NEW = listOf(
    "0.3" to listOf(
        "Renamed Shir Player, by Binny Rose",
        "Built-in equaliser: 3 to 31 bands, pre-amp, bass boost and left/right balance, identical on every phone (or use the phone's own)",
        "Notification, lock screen and car buttons for favourite, rewind and fast-forward; share artwork with the system",
        "Android Auto browsing: queues, favourites, recently played, playlists, albums, artists; Bluetooth play resumes your queue",
        "Home-screen widgets: 4×1 and a resizable 4×2, light, dark or artwork colour",
        "Play audio files from other apps; shortcuts for albums, artists, playlists and folders; long-press the app icon for quick actions",
        "A–Z fast scroller, quick search in long lists, range select, add to or remove from several playlists at once",
        "Folder options: rename, exclude, add to home screen; renames keep your play counts",
        "Shuffle by album, artist or folder; shuffle only what's below the current song; pause after each song; fade on play/pause",
        "Pause when muted, resume when unmuted, warning at zero volume; volume slider in the player",
        "Tap the title or artist in the player to open its album or artist; swipe a queue row to remove it; drag off the seek bar to cancel",
        "Day/night theme by time, album grid columns, recently added/played windows, previous week/month/year in Stats",
        "Automatic daily/weekly backup, hide website clutter in tags, force rescan, back-button tab history, confirm before exit",
    ),
    "0.2" to listOf(
        "Swipe between Library tabs; every list remembers its own sort (artists by name, songs, albums or plays)",
        "Settings rebuilt: category pages, search, and a full page for every multi-choice option",
        "Tag editor for one or many songs, with artwork",
        "Lyrics: embedded, .lrc files or saved in Shir Player; choose the source per song; synced highlighting",
        "Select lyric lines to copy, share or A-B repeat; create and sync LRC by tapping along",
        "Rename, copy and move files; preview a song without queuing it",
        "Bookmarks/notes files: share, save, open (Musicolet .info compatible)",
        "Queues: replace, merge or ask when a queue with the same name exists; reshuffle at the end; next/previous queue",
        "Next/Previous as fast-forward/rewind for headphones and car; double/triple-click actions",
        "ReplayGain: from tags or calculated on the phone, with pre-amp and clipping protection",
        "Most played artists CSV, automatic CSV export at the end of each week/month/year, shareable summary",
        "Blurred artwork background, artwork shape, recent sleep timers, simple/advanced repeat and speed",
        "Backup and restore of everything in one .zip; M3U playlist import/export",
        "Pixel colour theme by default; FFmpeg decoders for WMA, APE, ALAC, DSF and more",
    ),
    "0.1" to listOf(
        "Multiple queues, per-song resume position, configurable play-count threshold",
        "PixelPlayer-style Home with Your Mix, stats, Smart Mix and transitions",
        "Musicolet backup import",
    ),
)

@Composable
fun HelpScreen(vm: MainViewModel) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { vm.back() }
            Text("Help and info", Modifier.padding(start = 10.dp), style = MaterialTheme.typography.headlineSmall)
        }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = ListBottomPadding) {
            item { Text("Shir Player ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleLarge) }
            item { Text("Developed by Binny Rose", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            item { Section("Our commitment") }
            item {
                Text("Shir Player plays the music that's on this phone. It has no internet permission, so nothing about your music or listening " +
                    "ever leaves the device. No ads, no accounts, no tracking. Your library, stats and settings are yours: back them up to a single file any time.",
                    style = MaterialTheme.typography.bodyMedium)
            }
            item { Section("What's new") }
            WHATS_NEW.forEach { (v, notes) ->
                item { Text("Version $v", Modifier.padding(top = 8.dp, bottom = 2.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
                items(notes) { Text("• $it", Modifier.padding(vertical = 2.dp), style = MaterialTheme.typography.bodyMedium) }
            }
            item { Section("Tips") }
            items(listOf(
                "Tap a song to play it; tap ⋮ for options; long-press to select several songs.",
                "Playing from a folder, album, artist or playlist opens its own queue. Switch queues in Playing → Queues.",
                "Swipe left and right to move between Library tabs.",
                "Headphones: double and triple clicks can skip, go back or seek (Settings → Headphones and Bluetooth).",
                "Tag editing, renaming, copying, moving and .lrc files need \"All files access\" (Settings → Library).",
            )) { Text("• $it", Modifier.padding(vertical = 2.dp), style = MaterialTheme.typography.bodyMedium) }
            item { Section("Open-source licences") }
            items(listOf(
                "AndroidX, Jetpack Compose, Media3 (ExoPlayer), Room, DataStore, WorkManager — Apache 2.0",
                "Kotlin, kotlinx.coroutines, kotlinx.serialization — Apache 2.0",
                "Coil — Apache 2.0",
                "jaudiotagger — LGPL 2.1 (used unmodified as a library)",
                "Jellyfin media3-ffmpeg-decoder / FFmpeg — LGPL 2.1+",
                "Visual style inspired by PixelPlayer; behaviour inspired by Musicolet. Shir Player is not affiliated with either.",
            )) { Text("• $it", Modifier.padding(vertical = 2.dp), style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun Section(t: String) = Text(t, Modifier.padding(top = 18.dp, bottom = 6.dp), style = MaterialTheme.typography.titleMedium)
