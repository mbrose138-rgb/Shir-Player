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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.luma.music.BuildConfig
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch

private val WHATS_NEW = listOf(
    "0.6.5" to listOf(
        "The A to Z scroll bar is now on the right edge in Songs, Albums, Artists and the other lists",
        "Hold any tab at the top of Library for a pop-up: switch tabs off, hold the grip to move them, or show the tabs as text instead of icons",
        "Song menus (three dots): swiping up quickly right after opening one no longer makes it jump up and down. It now opens straight to full height",
        "Updates: the app now checks GitHub for a new version once a week instead of every day (Settings → Help and info → Check for updates automatically)",
    ),
    "0.6.4" to listOf(
        "Progress bar: dragging it always works, on any song. A slightly slanted drag used to be taken as a swipe on the player instead",
        "New setting: Settings → Now Playing → \"Progress bar: drag only\". Tapping the bar then does nothing; drag it to move through the song",
        "Back returns to the same scroll position: in Settings, and after opening an artist, album, folder or playlist from a list. Switching tabs starts from the top",
        "Queues to keep: 10, and the setting now shows without developer mode",
    ),
    "0.6.3" to listOf(
        "Equaliser: a \"Curve width\" slider sits under the graph all the time, from Narrow to Wide. It sets how far each dot's bump or dip spreads into its neighbours, like the Q control on studio equalisers; Auto puts it back",
        "Equaliser: a small round reset button in the bottom-left corner of the graph puts everything back to flat",
        "Equaliser: while it's switched off, touching the graph or a slider says \"Turn the equaliser on first to adjust\" instead of doing nothing",
    ),
    "0.6.2" to listOf(
        "Each new build is published as an update by itself, with its own build number (for example 0.6.2.112); no release to make by hand",
                "Equaliser: smaller dots, and a dot slides side to side (frequency) as freely as up and down",
        "Leave the app and come back while it's still running, and it opens on the same page you left",
    ),
    "0.6.1" to listOf(
        "Queues page follows your finger: swipe up on Now Playing and it comes up with you, drag its top down and it goes down with you. Let go and it finishes the way you were going, or springs back if you only moved it a little",
        "Swiping down on the queue's song list only scrolls the list; it no longer closes the page (drag the title area at the top to close it)",
    ),
    "0.6" to listOf(
        "New app icon: a bold round play button in Material You blue, with a one-colour version for themed icons",
        "Queues: swipe up anywhere on Now Playing to open them, and swipe down from the top to close them",
        "Now Playing: a bar along the very bottom shows the next song; tap it or swipe up for the queues",
        "Now Playing: the queue button is gone from the button pill (swipe up instead)",
        "Queues: songs are the same size as in the rest of the app, and the move handle is the usual lines icon",
        "Queues drop-down: no up arrow; tap the Queues title to close it",
        "Folders: a folder opens as its own page that slides in like an artist, with a back button; no more \"..\" row and no \"No songs here\" for folders that only hold other folders",
        "Skip buttons only show on songs longer than a time you choose: Settings → Now Playing → Skip buttons, with the minutes slider inside",
        "A play counts after 50% of a song by default; Settings → A play counts after opens its own page with the percent slider (\"Percent of a song\")",
        "Speed always uses Android's own engine; the Speed engine and Speed sound choices are gone",
        "Developer mode starts off",
        "Removed the \"Tapping a song\" setting: tapping a song always plays the list from that song",
        "Help and info: Check for updates and Check automatically are now on the page itself",
        "What's new is closed until you tap it",
        "Hold a Library tile on Home (Songs, Albums, Artists, Folders, Playlists, Favourites) to remove it; Edit Home → Reset brings them back",
    ),
    "0.5" to listOf(
        "Queues page redesigned: the open queue is one row at the top; tap it or pull it down for a drop-down of every queue (drag to reorder, ✕ to close, Rename, Duplicate, Clear)",
        "Queues page uses the app's own colours instead of the album art's",
        "New up-and-down icon for moving songs in the queue",
        "Swipe up on the bar at the bottom of Now Playing to open the queues; they slide up over the player",
        "New option: Multiple queues. Off = one queue only, and the Queues page shows just the current queue",
        "Remembering each song's position is now off by default; switch it on in developer mode, with a minutes slider for which songs",
        "Skip buttons show only on songs longer than 20 minutes by default; change the minutes with a slider and − / + buttons",
        "Changing songs no longer flashes the player buttons: the old colours stay until the new artwork has loaded",
        "Fixed: songs without their own artwork could show another song's picture",
        "Album artists tab is hidden by default (Settings → Look → Library tabs)",
        "Removed: the \"When I tap the artwork\" choice, earphone double/triple click choices, and a playlist for each headphone",
        "Speed engine and Speed sound now sit under Settings → Playback → Speed, for everyone",
        "Library: a letter scroll bar on the left of Songs, Albums, Artists and Genres, with a bubble showing the letter",
        "Pull down on any Library tab to look for new music",
        "Folders shows your phone storage and memory card by name",
        "Stats count the time you actually listened, not the songs' lengths",
        "Your Mix is a different blend each time",
        "If the app ever crashes, it offers to share a crash report next time it opens",
        "Now built by RFKosher",
        "Shir Player can update itself: Settings → Help and info → Check for updates, and it checks about once a day by itself",
        "Releases are now signed with one permanent key, so updates install over the old version",
        "Equaliser sounds cleaner: it leaves headroom so boosts don't distort, glides smoothly when you move a slider, and no longer squeezes loud songs",
        "Backups now hold everything, including ratings and hidden songs",
    ),
    "0.4" to listOf(
        "Fuller speed sound by default, plus a Speed sound choice (Fuller, Balanced, Sharper)",
        "Speed engine choice: Music quality, Android's built-in (like Musicolet) or Standard",
        "Fixed Library tabs sometimes stopping half-way between two pages",
        "Queues page tidied: numbered queue rows, thinner song rows, clearer playing song, sweep animation",
        "Swipe from the first Library tab back to Home; smoother Home ↔ Library motion",
        "Much clearer sound when playing faster or slower: a music-quality speed and pitch engine",
        "Pitch slider under the speed, plus \"Pitch follows speed\" for the clearest sound when faster or slower",
        "Fixes from a full bug check: queue page taps, smoother swipe-down, song positions no longer wiped by quick skips, equaliser dragging, scans after changing reading settings",
        "Now Playing opens instantly with its artwork and colours",
        "Swipe Now Playing down: it follows your finger and closes the moment you let go",
        "Closing Now Playing returns to the page you opened it from",
        "Playing button removed from the top bar; swipe left on Home for the Library",
        "Queues page redesigned: cards you can drag to reorder or close, songs of the open queue underneath, colours from the artwork",
        "Opening a queue doesn't start it until you tap a song",
        "The music stops when a queue ends (developer option: next queue or repeat)",
        "Every song remembers where you stopped",
        "Better sound when changing speed or using the equaliser",
        "Equaliser: Sliders or a new Curve view with draggable dots, add your own points, and bars that move with the music",
        "Sleep timer times: 15 min, 30 min, 1 h",
        "Volume steps: 30, 45 or 60 instead of 15",
        "Welcome screens on first open: allow music access, untick folders you don't want, pick a theme and language",
        "Friendly empty screens with a button: empty playlists, favourites, queue, library, hidden songs; 'Tap here to shuffle all' when nothing is playing",
        "One-time tips for hidden gestures (close them with ✕ and they never come back)",
        "Hold any icon button to see its name",
        "Simpler settings: Playback, Audio, Headphones and Resume become one 'Sound and playback' page; lock screen moves to 'Notification and lock screen' (developer mode keeps them separate)",
        "'Reset this page' at the bottom of every settings page, and 'Reset all settings' (music, playlists and play counts stay)",
        "Setting descriptions translated into Hebrew, Yiddish, French and Spanish",
        "Mini player: swipe left or right to change song, swipe up to open",
        "Undo after deleting a playlist, clearing history or resetting play counts",
        "Automatic backup shows when it last ran; tap it to back up now",
        "Quicker scans: the scan when the app opens only reads new and changed files; Rescan from Settings or Library still reads everything",
        "Songs that can't be played are skipped with a message; missing files leave the library and damaged ones get a warning mark",
        "Less battery with the screen off, and capped artwork caches",
        "True crossfade: Settings → Sound and playback → Crossfade (the next song starts while this one fades out)",
        "Now Playing ⋮ tidied: Share picture removed; Save queue as playlist is a developer option, off by default",
        "Now Playing redesigned in Google's style: close arrow, 'Playing from', ⋮; bigger artwork; heart beside the title; big pill play button",
        "−10 / +10 skip buttons beside the controls: hold one to set the jump with a slider or turn them off",
        "One quiet row in a grey pill: shuffle, repeat, lyrics, queue. Swipe down anywhere to close the player",
        "Tap the artwork to play/pause; long-press it to choose what a tap does (nothing, play/pause, full size, change artwork)",
        "Speed pill under the seek bar; speed dialog with a slider, − and +, and a 'For this file only' checkbox",
        "Thin bar at the top (Settings, Search; Home, Playing, Library) replaces the bottom bar",
        "Launcher mode: Shir Player can be the phone's home screen, with clock, all apps, search for apps, widget slot, Night Home, Pick-up mode, Battery saver Home and a start-up playlist",
        "Home sections you can switch on or off and drag into order: Continue listening, Library tiles, Pinned, Moods, Album of the day, Recently added, On this day, Forgotten favourites, Never played, Finish these albums, Folders, Top songs, Top artists, stats",
        "Pin albums, artists, playlists, folders and genres to Home; long-press Home tiles for Play, Shuffle, Add to queue, Open",
        "Smooth drag to reorder with a Google-style grip: queue, playlists, Home sections, Library tabs and the song menu",
        "Song menu: one list in Settings to switch options on or off and drag them into order; Copy/Move only when selecting inside a folder; Hide from library off by default",
        "Song info: tap the artist, album, album artist, genre or folder to go there; Reset play count and Clear history buttons",
        "Each song now shows its own artwork everywhere (fixes the mini player showing the wrong picture); cover.jpg / folder.jpg used when a song has none; colourful placeholder art when there's nothing at all",
        "Artists and album artists show the art of their most-played album",
        "Multi-select on Albums and Artists; Undo bar for queue removal, hiding and deleting (delete goes to the bin first)",
        "Scanning page shows how far a scan has got, with 'leave out' options; scanning again doesn't restart it; .nomedia folders skipped",
        "Audiobook mode, a playlist for each Bluetooth device, large lock-screen buttons, folder artwork",
        "Developer mode (Settings → General): everyday settings by default, everything else when it's on; search always finds every setting",
        "Much faster: release build, lists no longer redraw while music plays, Library tabs and Home worked out in the background, quick screen animations",
        "Song cards, play-count badges, playing bars in the queue, compact Your Mix on small screens, Home colours follow the theme",
        "Languages: English, Hebrew, Yiddish, French and Spanish (Settings → General → Language); Hebrew and Yiddish read right to left",
        "SD card support: allow access once (Settings → Library → SD card access) to edit tags, rename, move and save lyrics on the memory card",
        "New sleep timer: after a time or after a number of songs, with a big readout, slider and quick times",
        "Google's newest loading circle; Quick Settings tile to play or pause; 'Your year in music' with top songs, artists and months",
        "Restore takes Musicolet backups too: pick the Musicolet .zip and you get the usual preview, then import",
        "Developer name is now RoseStudios",
    ),
    "0.3.1" to listOf(
        "Notification: choose the 3 buttons (including a loop button that steps shuffle → repeat all → repeat one), background to match the system, artwork, light or dark, and an optional close button",
        "Pixel Player navy theme by default, and a contrast guard so text never disappears into its background",
        "Library tabs as icons (on by default) with a logo, Search and Settings in the top row; long-press a tab icon to see its name; rounded panel behind the lists",
        "Skip buttons in the player: off, on, or only for songs longer than a time you choose",
        "Scan library settings: excluded folders, ignore short files, only scan when I ask",
        "Back up and Restore buttons at the bottom of Settings",
        "Shir Player lock screen: big artwork, clock, seek bar and controls; swipe up to unlock; a button to test it",
        "Slide animations for screens, the player and the mini player",
        "Song menus split: the Now Playing menu and the Library menu each show only what makes sense there",
        "Pixel-style Now Playing: top bar, a bar of shuffle / repeat / favourite / skip / more, swipe down to close, swipe the artwork to change song, artwork shrinks on small screens",
        "Drag songs in the queue to reorder them; predictive back gesture",
        "Animated bars on the song that's playing; small vibrations on play, skip and long press (can be turned off)",
        "Most played by week, month, year or all time, and a play-count badge on every song (can be turned off)",
        "Play counts follow the 'A play counts after' setting exactly, and the weekly, monthly and yearly counts reset on time",
        "Small screens: the player hides the bottom bar for bigger artwork; Shuffle and sort share one row on the Songs tab; compact Your Mix",
        "Song cards (setting), queue rows with playing bars and play counts, Home colours follow the theme",
        "Undo bar for removing from the queue, hiding and deleting (delete moves to the bin first)",
        "Artists show the art of their most-played album",
    ),
    "0.3" to listOf(
        "Renamed Shir Player, by RoseStudios",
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
    val st by vm.settings.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val cs = MaterialTheme.colorScheme
    // What's new stays closed until you tap it
    var showNew by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { vm.back() }
            Text("Help and info", Modifier.padding(start = 10.dp), style = MaterialTheme.typography.headlineSmall)
        }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = ListBottomPadding) {
            item { Text("Shir Player ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleLarge) }
            item { Text("Built by RFKosher", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            item { Section("Updates") }
            item {
                HelpRow(tr("Check for updates"), "Version ${BuildConfig.VERSION_NAME} · " + tr("looks for a newer version on GitHub")) {
                    vm.viewModelScope.launch { Updater.check(ctx, manual = true) { vm.message = it } }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { vm.updateSettings { it.copy(autoCheckUpdates = !it.autoCheckUpdates) } }
                    .padding(vertical = 10.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Check for updates automatically"), style = MaterialTheme.typography.bodyLarge)
                        Text(tr("Once a week, when the app opens"), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    androidx.compose.material3.Switch(st.autoCheckUpdates, { v -> vm.updateSettings { it.copy(autoCheckUpdates = v) } })
                }
            }
            item { Section("What's new") }
            item {
                HelpRow(tr("What's new"), if (showNew) tr("Tap to close") else tr("Tap to see what changed in each version"),
                    trailing = if (showNew) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown) { showNew = !showNew }
            }
            if (showNew) WHATS_NEW.forEach { (v, notes) ->
                item { Text("Version $v", Modifier.padding(top = 8.dp, bottom = 2.dp), style = MaterialTheme.typography.titleSmall, color = cs.primary) }
                items(notes) { Text("• $it", Modifier.padding(vertical = 2.dp), style = MaterialTheme.typography.bodyMedium) }
            }
            item { Section("Our commitment") }
            item {
                Text("Shir Player plays the music that's on this phone. Nothing about your music or listening ever leaves the device: " +
                    "the only time it goes online is to check GitHub for a newer version of the app. No ads, no accounts, no tracking. " +
                    "Your library, stats and settings are yours: back them up to a single file any time.",
                    style = MaterialTheme.typography.bodyMedium)
            }
            item { Section("Tips") }
            items(listOf(
                "Tap a song to play it; tap ⋮ for options; long-press to select several songs.",
                "Playing from a folder, album, artist or playlist opens its own queue. Switch queues in Playing → Queues.",
                "Swipe left and right to move between Library tabs.",
                "Swipe up anywhere on Now Playing for your queues; swipe down from the top of the queues to go back.",
                "Tag editing, renaming, copying, moving and .lrc files need \"All files access\" (Settings → Library).",
            )) { Text("• $it", Modifier.padding(vertical = 2.dp), style = MaterialTheme.typography.bodyMedium) }
            item { Section("Open-source licences") }
            items(listOf(
                "AndroidX, Jetpack Compose, Media3 (ExoPlayer), Room, DataStore, WorkManager — Apache 2.0",
                "Kotlin, kotlinx.coroutines, kotlinx.serialization — Apache 2.0",
                "Coil — Apache 2.0",
                "Signalsmith Stretch and Signalsmith Linear (speed and pitch) — MIT",
                "jaudiotagger — LGPL 2.1 (used unmodified as a library)",
                "Jellyfin media3-ffmpeg-decoder / FFmpeg — LGPL 2.1+",
                "Visual style inspired by PixelPlayer; behaviour inspired by Musicolet. Shir Player is not affiliated with either.",
            )) { Text("• $it", Modifier.padding(vertical = 2.dp), style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun HelpRow(title: String, sub: String, trailing: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (trailing != null) androidx.compose.material3.Icon(trailing, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Section(t: String) = Text(t, Modifier.padding(top = 18.dp, bottom = 6.dp), style = MaterialTheme.typography.titleMedium)

/** After a crash: offers to share what went wrong (the report stays on the phone unless you share it). */
@Composable
fun CrashReportDialog() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var report by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(app.luma.music.CrashLog.read(ctx)) }
    val r = report ?: return
    fun close() { app.luma.music.CrashLog.clear(ctx); report = null }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { close() },
        title = { androidx.compose.material3.Text(tr("Shir Player closed unexpectedly")) },
        text = {
            androidx.compose.material3.Text(tr("Share the crash report so it can be fixed. It only says where the app went wrong; no songs or personal files are included.") +
                "\n\n" + r.lineSequence().take(6).joinToString("\n"), style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
        },
        confirmButton = {
            androidx.compose.material3.TextButton({
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(android.content.Intent.EXTRA_SUBJECT, "Shir Player crash report").putExtra(android.content.Intent.EXTRA_TEXT, r)
                runCatching { ctx.startActivity(android.content.Intent.createChooser(send, tr("Share crash report")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                close()
            }) { androidx.compose.material3.Text(tr("Share")) }
        },
        dismissButton = { androidx.compose.material3.TextButton({ close() }) { androidx.compose.material3.Text(tr("Not now")) } },
    )
}
