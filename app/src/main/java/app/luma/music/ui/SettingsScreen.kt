package app.luma.music.ui

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuOpen
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.luma.music.BuildConfig
import app.luma.music.data.AppSettings
import app.luma.music.data.ArtShape
import app.luma.music.data.AutoBackup
import app.luma.music.data.ShuffleMode
import app.luma.music.data.WidgetTheme
import app.luma.music.data.AudioFiles
import app.luma.music.data.ColorTheme
import app.luma.music.data.ControlsUi
import app.luma.music.data.FadeCurve
import app.luma.music.data.FfRwButtons
import app.luma.music.data.HeadsetAction
import app.luma.music.data.NextPrevMode
import app.luma.music.data.PlayerBackground
import app.luma.music.data.QueueNameConflict
import app.luma.music.data.ReplayGainMode
import app.luma.music.data.StartTab
import app.luma.music.data.TapAction
import app.luma.music.data.ThemeMode
import app.luma.music.policy.PlayCountMode
import app.luma.music.ui.theme.themeSwatch

// ------------------------------------------------------------------ preference model

sealed interface Pref { val title: String }
data class PHeader(override val title: String) : Pref
data class PSwitch(override val title: String, val sub: String?, val value: Boolean, val enabled: Boolean = true, val set: (Boolean) -> Unit) : Pref
data class PChoice(override val title: String, val options: List<String>, val selected: Int, val descriptions: List<String?> = emptyList(), val enabled: Boolean = true, val set: (Int) -> Unit) : Pref
/** [plusMinus] > 0 adds − and + buttons either side of the slider that move it by that much. */
data class PSlider(override val title: String, val valueText: (Float) -> String, val value: Float, val range: ClosedFloatingPointRange<Float>, val steps: Int = 0, val enabled: Boolean = true, val plusMinus: Float = 0f, val set: (Float) -> Unit) : Pref
data class PAction(override val title: String, val sub: String?, val run: () -> Unit) : Pref
data class PNav(override val title: String, val sub: String?, val page: String) : Pref
data class PCustom(override val title: String, val content: @Composable () -> Unit) : Pref

private fun secs(ms: Long) = when { ms == 0L -> "Off"; ms % 60_000L == 0L -> "${ms / 60_000} min"; else -> "${ms / 1000} s" }

private inline fun <reified E : Enum<E>> choice(title: String, value: E, crossinline label: (E) -> String, noinline desc: ((E) -> String?)? = null,
                                                enabled: Boolean = true, crossinline set: (E) -> Unit): PChoice {
    val all = enumValues<E>().toList()
    return PChoice(title, all.map { label(it) }, all.indexOf(value), desc?.let { d -> all.map(d) } ?: emptyList(), enabled) { set(all[it]) }
}

private fun msChoice(title: String, value: Long, options: List<Long>, fmt: (Long) -> String = ::secs, enabled: Boolean = true, set: (Long) -> Unit) =
    PChoice(title, options.map(fmt), options.indexOf(value), enabled = enabled) { set(options[it]) }

data class SettingsPageDef(val id: String, val title: String, val summary: String, val icon: ImageVector, val items: List<Pref>)

/** Activity-result launchers the settings pages need. */
class Launchers(
    val backup: () -> Unit, val restore: () -> Unit, val songsCsv: () -> Unit, val artistsCsv: () -> Unit,
    val importM3u: () -> Unit, val exportM3u: () -> Unit, val pickExportFolder: () -> Unit, val pickBackupFolder: () -> Unit,
    /** Android's picker to give Shir Player access to the SD card. */
    val sdCard: () -> Unit = {},
)

@Composable
private fun rememberLaunchers(vm: MainViewModel): Launchers {
    val ctx = LocalContext.current
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u: Uri? -> u?.let { vm.backupTo(it) } }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? -> u?.let { vm.restoreFrom(it) } }
    val songs = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { u: Uri? -> u?.let { vm.exportCsv(it) } }
    val artists = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { u: Uri? -> u?.let { vm.exportArtistsCsv(it) } }
    val m3uIn = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? -> u?.let { vm.importPlaylistM3u(it) } }
    var exportId by remember { mutableLongStateOf(0L) }
    val m3uOut = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { u: Uri? -> u?.let { vm.exportPlaylistM3u(exportId, it) } }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u: Uri? ->
        u?.let {
            runCatching { ctx.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            vm.updateSettings { s -> s.copy(autoExportFolderUri = it.toString(), autoExportCsv = true) }
            vm.scheduleAutoExport(true)
        }
    }
    val backupFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u: Uri? ->
        u?.let {
            runCatching { ctx.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            vm.updateSettings { s -> s.copy(autoBackupFolderUri = it.toString(), autoBackup = if (s.autoBackup == AutoBackup.OFF) AutoBackup.WEEKLY else s.autoBackup) }
            vm.scheduleAutoBackup(null)
        }
    }
    val sdLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val u = r.data?.data
        if (u != null && app.luma.music.data.SdCard.keepAccess(ctx, u)) vm.message = "SD card access allowed" else if (r.resultCode == android.app.Activity.RESULT_OK) vm.message = "Couldn't keep access to that folder"
    }
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    var choosing by remember { mutableStateOf(false) }
    // A dialog (not the choice page) so the file launcher above stays registered while choosing.
    if (choosing) androidx.compose.material3.AlertDialog(onDismissRequest = { choosing = false }, title = { Text("Export which playlist?") }, text = {
        LazyColumn { items(playlists) { p -> Text(p.name, Modifier.fillMaxWidth().clickable { choosing = false; exportId = p.id; m3uOut.launch(p.name + ".m3u8") }.padding(vertical = 12.dp)) } }
    }, confirmButton = { TextButton({ choosing = false }) { Text("Cancel") } })
    return Launchers(
        backup = { backup.launch("shir-player-backup-${java.time.LocalDate.now()}.zip") },
        restore = { restore.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
        songsCsv = { songs.launch("most-played-songs.csv") },
        artistsCsv = { artists.launch("most-played-artists.csv") },
        importM3u = { m3uIn.launch(arrayOf("audio/x-mpegurl", "audio/mpegurl", "application/vnd.apple.mpegurl", "*/*")) },
        exportM3u = { if (playlists.isEmpty()) vm.message = "No playlists yet" else choosing = true },
        pickExportFolder = { folder.launch(null) },
        pickBackupFolder = { backupFolder.launch(null) },
        sdCard = { sdLauncher.launch(app.luma.music.data.SdCard.accessIntent()) },
    )
}

private fun headsetLabel(a: HeadsetAction) = when (a) {
    HeadsetAction.NONE -> "Nothing"; HeadsetAction.PLAY_PAUSE -> "Play/pause"; HeadsetAction.NEXT -> "Next song"; HeadsetAction.PREVIOUS -> "Previous song"
    HeadsetAction.FORWARD -> "Fast-forward"; HeadsetAction.REWIND -> "Rewind"
}

/** All settings, grouped into pages. Shared by the pages and by settings search. */
@Composable
private fun buildPages(vm: MainViewModel, s: AppSettings, launch: Launchers, forceAll: Boolean = false): List<SettingsPageDef> {
    val u: ((AppSettings) -> AppSettings) -> Unit = { f -> vm.updateSettings(f) }
    val ctx = LocalContext.current
    val devices by vm.devices.collectAsStateWithLifecycle()
    val startupLists by vm.playlists.collectAsStateWithLifecycle()
    // One switch per Home section (Settings → Home & launcher → Home sections)
    val sectionSwitches = HOME_SECTIONS.map { (id, name) ->
        PSwitch("Show $name", null, id !in s.homeHidden) { v -> u { it.copy(homeHidden = if (v) it.homeHidden - id else it.homeHidden + id) } }
    }
    val raw = listOf(
        SettingsPageDef("appearance", "Appearance", "Theme, colours, player look", Icons.Rounded.Palette, listOf(
            choice("Theme", s.theme, { when (it) { ThemeMode.SYSTEM -> "Follow system"; ThemeMode.LIGHT -> "Light"; ThemeMode.DARK -> "Dark"; ThemeMode.BLACK -> "Black (AMOLED)"; ThemeMode.BY_TIME -> "Day / night by time" } }) { v -> u { it.copy(theme = v) } },
            PCustom("Colour theme") { ColorThemePicker(s.colorTheme) { v -> u { it.copy(colorTheme = v) } } },
            choice("Now Playing background", s.playerBackground, { when (it) { PlayerBackground.ARTWORK_COLOUR -> "Colour from artwork"; PlayerBackground.BLURRED_ARTWORK -> "Blurred artwork"; PlayerBackground.PLAIN -> "Plain" } }) { v -> u { it.copy(playerBackground = v) } },
            PSlider("Blur strength", { "${it.toInt()} dp" }, s.playerBlurDp.toFloat(), 5f..100f, enabled = s.playerBackground == PlayerBackground.BLURRED_ARTWORK) { v -> u { it.copy(playerBlurDp = v.toInt()) } },
            PSlider("Background dimming", { "${(it * 100).toInt()}%" }, s.playerBlurDim, 0f..0.9f, enabled = s.playerBackground == PlayerBackground.BLURRED_ARTWORK) { v -> u { it.copy(playerBlurDim = v) } },
            PSwitch("Colour the player from artwork", "Buttons and text follow the album art", s.artworkTintedPlayer) { v -> u { it.copy(artworkTintedPlayer = v) } },
            PChoice("Progress bar", listOf("Squiggly", "Straight"), if (s.wavySeekBar) 0 else 1) { i -> u { it.copy(wavySeekBar = i == 0) } },
            choice("Artwork shape in player", s.playerArtShape, { when (it) { ArtShape.ROUNDED -> "Rounded"; ArtShape.SQUARE -> "Square"; ArtShape.CIRCLE -> "Circle" } }) { v -> u { it.copy(playerArtShape = v) } },
            PSwitch("Show artwork in lists", null, s.showArtworkInLists) { v -> u { it.copy(showArtworkInLists = v) } },
            PSwitch("Compact lists", "Smaller rows fit more songs on screen", s.compactRows) { v -> u { it.copy(compactRows = v) } },
            PSwitch("Keep screen on in player", null, s.keepScreenOnInPlayer) { v -> u { it.copy(keepScreenOnInPlayer = v) } },
            PSwitch("Volume slider in player", null, s.nowPlayingVolumeSlider) { v -> u { it.copy(nowPlayingVolumeSlider = v) } },
            PChoice("Album grid columns", listOf("Automatic", "2", "3", "4"), listOf(0, 2, 3, 4).indexOf(s.albumGridColumns).coerceAtLeast(0)) { i ->
                u { it.copy(albumGridColumns = listOf(0, 2, 3, 4)[i]) } },
            PSwitch("Back button returns to the previous tab", "Off: Back from Library or Playing goes straight to Home", s.backReturnsToPreviousTab) { v -> u { it.copy(backReturnsToPreviousTab = v) } },
            PSwitch("Swipe down to close the player", null, s.swipeDownClosesPlayer) { v -> u { it.copy(swipeDownClosesPlayer = v) } },
            PSwitch("Swipe the artwork to change song", "Left for next, right for previous", s.swipeArtChangesSong) { v -> u { it.copy(swipeArtChangesSong = v) } },
            PSwitch("Player buttons bar", "Shuffle, repeat, favourite and more in a bar under the main buttons. Off puts them in the top bar", s.playerSecondaryBar) { v -> u { it.copy(playerSecondaryBar = v) } },
            PSwitch("Vibrate on play, skip and long press", null, s.hapticFeedback) { v -> u { it.copy(hapticFeedback = v) } },
            PAction("Test the Shir Player lock screen", "Opens it now so you can check it looks right. Lock the phone while playing to check it appears by itself") {
                vm.testLockScreen()
            },
            PChoice("Most played covers", listOf("This week", "This month", "This year", "All time"), s.mostPlayedPeriod.ordinal) { i -> u { it.copy(mostPlayedPeriod = app.luma.music.data.PlayPeriod.entries[i]) } },
            PSwitch("Song cards", "Each song sits in its own rounded card; off gives flat rows", s.songCards) { v -> u { it.copy(songCards = v) } },
            PSwitch("Show play counts in song lists", "A small badge next to each song's menu button", s.showPlayCounts) { v -> u { it.copy(showPlayCounts = v) } },
            PSwitch("Shir Player lock screen", "Shows a Shir Player screen with artwork and controls over the lock screen while music plays", s.shirLockScreen) { v -> u { it.copy(shirLockScreen = v) } },
            PSwitch("Show tabs as icons", "Library tab bar uses icons; the selected tab also shows its name", s.tabsAsIcons) { v -> u { it.copy(tabsAsIcons = v) } },
            PSwitch("Use as launcher", "Shir Player becomes the phone's home screen: a clock on Home, and the Home button always comes back here. After turning it on, choose Shir Player as the default home app", s.useAsLauncher) { v ->
                Launcher.setEnabled(vm.getApplication<android.app.Application>(), v); u { it.copy(useAsLauncher = v) }
            },
            PAction("Default home app", "Open Android's setting to pick which app is the home screen") { Launcher.openHomeSettings(vm.getApplication<android.app.Application>()) },
            PAction("All apps", "The list of every app on the phone (also the grid button on Home)") { vm.open(Screen.Apps) },
            PAction("Edit Home", "Switch sections on or off, drag them into order, or reset. Also: long-press any section title on Home") { vm.open(Screen.EditHome) },
            PAction("Reset Home", "Back to the default order and the default sections") { u { it.copy(homeOrder = emptyList(), homeHidden = app.luma.music.data.AppSettings().homeHidden, homeHiddenTiles = emptySet()) } },
            PSwitch("Lock Home layout", "No long-press editing or pinning on Home", s.homeLayoutLocked) { v -> u { it.copy(homeLayoutLocked = v) } },
            PChoice("Items per shelf", listOf("6", "10", "15", "20"), listOf(6, 10, 15, 20).indexOf(s.shelfSize).coerceAtLeast(0)) { i -> u { it.copy(shelfSize = listOf(6, 10, 15, 20)[i]) } },
            PChoice("Album of the day comes from", listOf("Albums not played lately", "Albums with favourites", "Any album"), s.albumOfDaySource.coerceIn(0, 2)) { i -> u { it.copy(albumOfDaySource = i) } },
            PChoice("Forgotten favourites: not played for", listOf("3 months", "6 months", "12 months"), listOf(3, 6, 12).indexOf(s.forgottenMonths).coerceAtLeast(0)) { i -> u { it.copy(forgottenMonths = listOf(3, 6, 12)[i]) } },
            PSwitch("Pick-up mode", "When headphones or a speaker connect, Continue listening moves to the top of Home", s.pickupMode) { v -> u { it.copy(pickupMode = v) } },
            PSwitch("Night Home", "At night Home becomes a dim black screen with a big clock and simple controls (launcher mode)", s.nightHome) { v -> u { it.copy(nightHome = v) } },
            PChoice("Night Home starts", (18..23).map { "%02d:00".format(it) }, (s.nightStart / 60 - 18).coerceIn(0, 5), enabled = s.nightHome) { i -> u { it.copy(nightStart = (18 + i) * 60) } },
            PChoice("Night Home ends", (5..10).map { "%02d:00".format(it) }, (s.nightEnd / 60 - 5).coerceIn(0, 5), enabled = s.nightHome) { i -> u { it.copy(nightEnd = (5 + i) * 60) } },
            PSwitch("Battery saver Home", "When the battery is low and not charging: no slide animations and no blurred player background", s.batterySaverHome) { v -> u { it.copy(batterySaverHome = v) } },
            PChoice("Battery saver starts at", listOf("10%", "15%", "20%", "30%"), listOf(10, 15, 20, 30).indexOf(s.batterySaverPercent).coerceAtLeast(0), enabled = s.batterySaverHome) { i -> u { it.copy(batterySaverPercent = listOf(10, 15, 20, 30)[i]) } },
            PChoice("Start-up playlist", listOf("Off") + startupLists.map { it.name }, (startupLists.indexOfFirst { it.id == s.startupPlaylistId } + 1).coerceAtLeast(0)) { i ->
                u { it.copy(startupPlaylistId = if (i == 0) 0 else startupLists[i - 1].id) }
            },
            PSwitch("Song under the clock", "Shows what's playing beneath the time", s.clockShowSong) { v -> u { it.copy(clockShowSong = v) } },
            PSwitch("Battery next to the date", null, s.clockShowBattery) { v -> u { it.copy(clockShowBattery = v) } },
            PSwitch("Tap the clock to open alarms", null, s.clockTapOpensAlarm) { v -> u { it.copy(clockTapOpensAlarm = v) } },
            PChoice("Language", I18n.CHOICES.map { it.second }, I18n.CHOICES.indexOfFirst { it.first == s.language }.coerceAtLeast(0),
                listOf("Menus, headings and buttons are translated; some longer descriptions stay in English. עברית and ייִדיש read right to left")) { i ->
                u { it.copy(language = I18n.CHOICES[i].first) }
            },
            PSwitch("Developer mode", if (s.developerMode) "Every setting is shown" else "Off: only the everyday settings are shown. Turn on to see all the extras", s.developerMode) { v -> u { it.copy(developerMode = v) } },
            PSwitch("\"Save queue as playlist\" in the player menu", "Adds it to the ⋮ menu on Now Playing", s.saveQueueInMenu) { v -> u { it.copy(saveQueueInMenu = v) } },
            PSwitch("Hold previous / next to rewind / fast-forward", "In the player. Off: holding does nothing", s.holdToSeek) { v -> u { it.copy(holdToSeek = v) } },
            PSwitch("Confirm before exiting", "Press Back twice to leave the app", s.confirmExit) { v -> u { it.copy(confirmExit = v) } },
            choice("Open the app on", s.startTab, { when (it) { StartTab.HOME -> "Home"; StartTab.PLAYING -> "Playing"; StartTab.LIBRARY -> "Library"; StartTab.LAST_USED -> "Last used tab" } }) { v -> u { it.copy(startTab = v) } },
            PHeader("Home"),
            PNav("Library tabs", "Show or hide tabs", "tabs"),
        )),
        SettingsPageDef("library", "Library and scanning", "Folders, artists, sorting", Icons.Rounded.LibraryMusic, listOf(
            PAction(if (vm.scanning) "Scanning…" else "Rescan music now", vm.lastScan?.let { "Last scan: ${it.found} songs, ${it.added} new, ${it.removed} gone" }) { vm.rescan() },
            PSwitch("Only scan when I ask", "Off: the library also refreshes whenever the app opens", !s.rescanOnLaunch) { v -> u { it.copy(rescanOnLaunch = !v) } },
            msChoice("Ignore files shorter than", s.minScanDurationSec * 1000L, listOf(0L, 5_000L, 10_000L, 30_000L, 60_000L, 120_000L, 180_000L, 300_000L)) { v -> u { it.copy(minScanDurationSec = (v / 1000).toInt()) } },
            PSwitch("Include non-music audio", "Recordings, audiobooks, podcasts, ringtones", s.includeNonMusicAudio) { v -> u { it.copy(includeNonMusicAudio = v) } },
            PNav("Excluded folders", if (s.excludedFolders.isEmpty()) "None" else "${s.excludedFolders.size} folders", "excluded"),
            PNav("Hidden songs", "Songs you hid from the library", "hidden"),
            PCustom("Artist separators") { ArtistSeparators(s.artistSeparators) { v -> u { it.copy(artistSeparators = v) } } },
            PSwitch("Group albums by album artist", "Off: albums with the same name merge", s.groupAlbumsByAlbumArtist) { v -> u { it.copy(groupAlbumsByAlbumArtist = v) } },
            PSwitch("Ignore \"The\", \"A\", \"An\" when sorting", null, s.ignoreArticlesInSort) { v -> u { it.copy(ignoreArticlesInSort = v) } },
            PSwitch("Use file name as title", "Applied on the next scan", s.titleFromFileName) { v -> u { it.copy(titleFromFileName = v) } },
            PSwitch("Hide website clutter in tags", "Removes things like \"www.site.com\" and \"[Free download]\" from titles, artists and albums", s.hideTagClutter) { v -> u { it.copy(hideTagClutter = v) } },
            PChoice("\"Recently added\" covers", listOf(7, 14, 30, 60, 90, 365).map { "Last $it days" }, listOf(7, 14, 30, 60, 90, 365).indexOf(s.recentlyAddedDays)) { i -> u { it.copy(recentlyAddedDays = listOf(7, 14, 30, 60, 90, 365)[i]) } },
            PChoice("\"Recently played\" covers", listOf(1, 3, 7, 14, 30, 90).map { if (it == 1) "Today" else "Last $it days" }, listOf(1, 3, 7, 14, 30, 90).indexOf(s.recentlyPlayedDays)) { i -> u { it.copy(recentlyPlayedDays = listOf(1, 3, 7, 14, 30, 90)[i]) } },
            PAction("Force full rescan", "Re-reads every file's tags, not just new ones") { vm.rescan(force = true) },
            PAction("SD card access", if (app.luma.music.data.SdCard.anyCardWithoutAccess(ctx)) "Needed to edit tags, rename, move and save lyrics on the memory card. In the picker, open the SD card and tap \"Use this folder\""
                else "Allowed, or no memory card in the phone") { launch.sdCard() },
            PAction("All files access", if (AudioFiles.hasFullAccess(ctx)) "Allowed: tag editing, rename, copy, move, .lrc files" else "Needed for tag editing, rename, copy, move and .lrc files") {
                ctx.startActivity(AudioFiles.fullAccessIntent(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            },
        )),
        SettingsPageDef("playback", "Playback", "Buttons, speed, focus, headphones", Icons.Rounded.PlayCircle, listOf(
            choice("Tapping a song", s.tapAction, { when (it) { TapAction.PLAY_ALL_FROM_HERE -> "Play the list from that song"; TapAction.PLAY_ONLY_THIS -> "Play only that song"; TapAction.PLAY_NEXT -> "Play it next"; TapAction.ADD_TO_QUEUE -> "Add it to the queue" } }) { v -> u { it.copy(tapAction = v) } },
            msChoice("Previous button restarts the song after", s.previousRestartsAfterMs, listOf(0L, 2_000L, 3_000L, 5_000L, 10_000L)) { v -> u { it.copy(previousRestartsAfterMs = v) } },
            choice("Headphone and car next/previous buttons", s.nextPrevMode, { when (it) { NextPrevMode.SKIP -> "Skip songs"; NextPrevMode.SEEK_FROM_MEDIA_BUTTONS -> "Fast-forward/rewind from headphones and car"; NextPrevMode.SEEK_ALWAYS -> "Always fast-forward/rewind" } }) { v -> u { it.copy(nextPrevMode = v) } },
            msChoice("Fast-forward step", s.seekForwardMs, listOf(5_000L, 10_000L, 15_000L, 30_000L, 60_000L, 300_000L)) { v -> u { it.copy(seekForwardMs = v) } },
            msChoice("Rewind step", s.seekBackMs, listOf(5_000L, 10_000L, 15_000L, 30_000L, 60_000L, 300_000L)) { v -> u { it.copy(seekBackMs = v) } },
            // 0.6: skip buttons only ever show on long songs; the time is its own setting inside the Skip buttons page
            PSwitch("Progress bar: drag only", "Tapping the progress bar does nothing; drag it to move through the song", s.seekDragOnly) { v -> u { it.copy(seekDragOnly = v) } },
            PNav("Skip buttons", if (s.ffRwButtons == FfRwButtons.NEVER) "Off" else "On for songs longer than ${s.longAudioMinutes} min", "skipbuttons"),
            PSwitch("Skip buttons on long songs", "Rewind and forward buttons in the player, only on songs longer than the time below", s.ffRwButtons != FfRwButtons.NEVER) { v ->
                u { it.copy(ffRwButtons = if (v) FfRwButtons.LONG_AUDIO_ONLY else FfRwButtons.NEVER) } },
            PSlider("Only show for songs longer than", { "${it.toInt()} min" }, s.longAudioMinutes.toFloat(), 1f..120f, enabled = s.ffRwButtons != FfRwButtons.NEVER, plusMinus = 1f) { v -> u { it.copy(longAudioMinutes = v.toInt()) } },
            choice("Repeat button", s.repeatUi, { if (it == ControlsUi.SIMPLE) "Simple: tap to cycle" else "Advanced: tap for all options" }) { v -> u { it.copy(repeatUi = v) } },
            choice("Speed control", s.speedUi, { if (it == ControlsUi.SIMPLE) "Simple: slider with − and +" else "Advanced: exact speed and pitch" }) { v -> u { it.copy(speedUi = v) } },
            PSwitch("Skip silence", "For every song. To skip silence in one song only, use its Now Playing menu", s.skipSilence) { v -> u { it.copy(skipSilence = v) } },
            PSwitch("Fade on play and pause", "A short fade instead of an abrupt stop/start", s.fadeOnPlayPause) { v -> u { it.copy(fadeOnPlayPause = v) } },
            PSwitch("Pause after each song", "Handy for practice, language lessons or quizzes", s.pauseAfterEachSong) { v -> u { it.copy(pauseAfterEachSong = v) } },
            PHeader("Shuffle"),
            choice("Shuffle by", s.shuffleMode, { when (it) { ShuffleMode.SONGS -> "Songs"; ShuffleMode.ALBUMS -> "Albums (songs stay in order)"; ShuffleMode.ARTISTS -> "Artists (songs grouped)"; ShuffleMode.FOLDERS -> "Folders (songs stay in order)" } }) { v -> u { it.copy(shuffleMode = v) } },
            PSwitch("Shuffle only songs below the current one", "Songs already played keep their place", s.shuffleOnlyBelowCurrent) { v -> u { it.copy(shuffleOnlyBelowCurrent = v) } },
            PHeader("Volume"),
            PChoice("Volume steps", listOf("15 (phone's own)", "30", "45", "60"), listOf(15, 30, 45, 60).indexOf(s.volumeSteps).coerceAtLeast(0),
                listOf("The volume buttons work as normal", "Each press is half as big", "Each press is a third as big", "Each press is a quarter as big")) { i -> u { it.copy(volumeSteps = listOf(15, 30, 45, 60)[i]) } },
            PSwitch("Pause when the volume is muted", null, s.pauseWhenMuted) { v -> u { it.copy(pauseWhenMuted = v) } },
            PSwitch("Resume when unmuted", "Only if it was paused by muting", s.resumeWhenUnmuted, s.pauseWhenMuted) { v -> u { it.copy(resumeWhenUnmuted = v) } },
            PSwitch("Warn instead of playing at zero volume", null, s.preventPlayAtZeroVolume) { v -> u { it.copy(preventPlayAtZeroVolume = v) } },
            PHeader("Other"),
            PSwitch("Start playing when the app opens", null, s.playOnLaunch) { v -> u { it.copy(playOnLaunch = v) } },
            PSwitch("Stop when the app is swiped away", null, s.stopOnTaskRemoved) { v -> u { it.copy(stopOnTaskRemoved = v) } },
            PSwitch("Pause for other apps' audio", "Calls, navigation, other players", s.handleAudioFocus) { v -> u { it.copy(handleAudioFocus = v) } },
            PSwitch("Pause when disconnected", "Headphones unplugged or Bluetooth lost", s.pauseOnNoisy) { v -> u { it.copy(pauseOnNoisy = v) } },
            PSwitch("Resume when Bluetooth connects", null, s.resumeOnBluetoothConnect) { v -> u { it.copy(resumeOnBluetoothConnect = v) } },
            PSwitch("Resume when aux connects", "Wired headphones, 3.5 mm aux or USB audio", s.resumeOnAuxConnect) { v -> u { it.copy(resumeOnAuxConnect = v) } },
            PSwitch("Resume only if paused by the disconnection", "Off: any connection starts the music, even if you paused it yourself",
                s.resumeOnlyIfPausedByDisconnect, s.resumeOnBluetoothConnect || s.resumeOnAuxConnect) { v -> u { it.copy(resumeOnlyIfPausedByDisconnect = v) } },
        )),
        SettingsPageDef("notification", "Notification and widgets", "Extra buttons, widget look", Icons.Rounded.Widgets, listOf(
            PChoice("Notification button 1", listOf("None", "Favourite", "Rewind", "Fast-forward", "Loop (repeat all / repeat one / shuffle)", "Next", "Shuffle", "Repeat"), s.notifSlot1) { v -> u { it.copy(notifSlot1 = v) } },
            PChoice("Notification button 2", listOf("None", "Favourite", "Rewind", "Fast-forward", "Loop (repeat all / repeat one / shuffle)", "Next", "Shuffle", "Repeat"), s.notifSlot2) { v -> u { it.copy(notifSlot2 = v) } },
            PChoice("Notification button 3", listOf("None", "Favourite", "Rewind", "Fast-forward", "Loop (repeat all / repeat one / shuffle)", "Next", "Shuffle", "Repeat"), s.notifSlot3) { v -> u { it.copy(notifSlot3 = v) } },
            PChoice("Notification background", listOf("Match with system", "Album art", "Light", "Dark"), s.notifBackground) { v -> u { it.copy(notifBackground = v) } },
            PSwitch("Close button", "Adds an X that stops playback and removes the notification", s.notifCloseButton) { v -> u { it.copy(notifCloseButton = v) } },
            PSwitch("Share artwork with the system", "Lock screen, notification, car and smartwatch show album art", s.shareArtworkWithSystem) { v -> u { it.copy(shareArtworkWithSystem = v) } },
            PHeader("Home-screen widgets"),
            choice("Widget theme", s.widgetTheme, { when (it) { WidgetTheme.SYSTEM -> "Follow system"; WidgetTheme.LIGHT -> "Light"; WidgetTheme.DARK -> "Dark"; WidgetTheme.ARTWORK_COLOUR -> "Colour from artwork" } }) { v -> u { it.copy(widgetTheme = v) } },
            PSlider("Widget background", { "${it.toInt()}% opaque" }, s.widgetOpacity.toFloat(), 0f..100f, 19) { v -> u { it.copy(widgetOpacity = v.toInt()) } },
            PSwitch("Show artwork in widgets", null, s.widgetShowArtwork) { v -> u { it.copy(widgetShowArtwork = v) } },
            PCustom("Widget help") {
                Text("Long-press your home screen, choose Widgets, then Shir Player. There's a 4×1 and a resizable 4×2.",
                    Modifier.padding(horizontal = 20.dp, vertical = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            },
        )),
        SettingsPageDef("queues", "Queues", "Multiple queues, shuffle, duplicates", Icons.AutoMirrored.Rounded.QueueMusic, listOf(
            PSwitch("Multiple queues", "Off: one queue only. Playing a list replaces it, and the Queues page shows just the current queue", s.multipleQueues) { v -> u { it.copy(multipleQueues = v) } },
            PSwitch("A new queue for each folder, album, artist or playlist", "Off: playing a list replaces the current queue", s.newQueuePerSource, s.multipleQueues) { v -> u { it.copy(newQueuePerSource = v) } },
            choice("When a queue with that name already exists", s.queueNameConflict, { when (it) { QueueNameConflict.ASK -> "Ask every time"; QueueNameConflict.REPLACE -> "Replace its songs"; QueueNameConflict.MERGE -> "Merge: add missing songs"; QueueNameConflict.NEW_QUEUE -> "Make another queue" } }, enabled = s.newQueuePerSource) { v -> u { it.copy(queueNameConflict = v) } },
            PSlider("Queues to keep", { "${it.toInt()} newest" }, s.maxQueues.toFloat(), 1f..30f, 28) { v -> u { it.copy(maxQueues = v.toInt()) } },
            PSwitch("Continue other queues from where they left off", "When switching to the next or previous queue", s.resumeQueueFromLastPosition) { v -> u { it.copy(resumeQueueFromLastPosition = v) } },
            PSwitch("Reshuffle a queue when it ends", "Shuffled queues only, with Repeat queue on", s.reshuffleOnQueueEnd) { v -> u { it.copy(reshuffleOnQueueEnd = v) } },
            PChoice("When a queue ends", listOf("Stop", "Open the next queue (paused)", "Play the next queue", "Start this queue again"), s.queueEndAction.coerceIn(0, 3),
                listOf("The music stops at the end of the last song", "The next queue is ready; press play to start it", "Carries straight on with the next queue", "Plays the same queue again from the top")) { v -> u { it.copy(queueEndAction = v) } },
            PSwitch("Allow the same song twice in a queue", null, s.allowDuplicatesInQueue) { v -> u { it.copy(allowDuplicatesInQueue = v) } },
        )),
        SettingsPageDef("resume", "Resume and play count", "Song positions, what counts as a play", Icons.Rounded.History, listOf(
            PHeader("Resume position"),
            PSwitch("Remember position in each song", "Long songs, audiobooks and podcasts continue where you left off", s.resume.enabled) { v -> u { it.copy(resume = it.resume.copy(enabled = v)) } },
            PSlider("Only for songs longer than", { if (it < 1f) "All songs" else "${it.toInt()} min" }, s.resume.minTrackDurationMs / 60_000f, 0f..120f, enabled = s.resume.enabled, plusMinus = 1f) { v -> u { it.copy(resume = it.resume.copy(minTrackDurationMs = v.toLong() * 60_000L)) } },
            PSwitch("Resume without asking", "Off: ask \"Resume from 12:34?\" when the song starts", s.resume.resumeWithoutAsking, s.resume.enabled) { v -> u { it.copy(resume = it.resume.copy(resumeWithoutAsking = v)) } },
            msChoice("Save position every", s.resume.checkpointIntervalMs, listOf(1_000L, 2_000L, 5_000L, 10_000L, 30_000L), enabled = s.resume.enabled) { v -> u { it.copy(resume = it.resume.copy(checkpointIntervalMs = v)) } },
            msChoice("Forget position this close to the end", s.resume.nearEndClearMs, listOf(0L, 5_000L, 10_000L, 15_000L, 30_000L, 60_000L, 120_000L), enabled = s.resume.enabled) { v -> u { it.copy(resume = it.resume.copy(nearEndClearMs = v)) } },
            PHeader("Play count"),
            // 0.6: one "A play counts after" entry; its page holds the choice and the percent slider
            PNav("A play counts after", when (s.playCount.mode) { PlayCountMode.PERCENT -> "${s.playCount.percent}% of a song"; PlayCountMode.FIXED_TIME -> secs(s.playCount.fixedTimeMs) + " of listening"; PlayCountMode.FULL_COMPLETION -> "The whole song" }, "playcount"),
            choice("Count a play after", s.playCount.mode, { when (it) { PlayCountMode.PERCENT -> "A percent of the song"; PlayCountMode.FIXED_TIME -> "A fixed listening time"; PlayCountMode.FULL_COMPLETION -> "The whole song" } },
                { "Paused, buffering and skipped-over parts never count" }) { v -> u { it.copy(playCount = it.playCount.copy(mode = v)) } },
            PSlider("Percent of a song", { "${it.toInt()}%" }, s.playCount.percent.toFloat(), 1f..100f, enabled = s.playCount.mode == PlayCountMode.PERCENT) { v -> u { it.copy(playCount = it.playCount.copy(percent = v.toInt())) } },
            msChoice("Listening time", s.playCount.fixedTimeMs, listOf(5_000L, 10_000L, 20_000L, 30_000L, 60_000L, 120_000L, 180_000L, 300_000L), enabled = s.playCount.mode == PlayCountMode.FIXED_TIME) { v -> u { it.copy(playCount = it.playCount.copy(fixedTimeMs = v)) } },
        )),
        SettingsPageDef("timers", "Transitions and sleep timer", "Fades between songs, sleep", Icons.Rounded.Timer, listOf(
            PSwitch("Fade between songs", "Fade out, then fade in the next song", s.fadeEnabled) { v -> u { it.copy(fadeEnabled = v) } },
            PChoice("Speed engine", listOf("Music quality", "Android's built-in (like Musicolet)", "Standard (made for speech)"),
                if (!s.hqSpeed && s.speedEngine == 0) 2 else s.speedEngine.coerceIn(0, 2),
                listOf("Shir Player's own stretcher. Applies from the next speed change",
                    "The phone's own audio system changes the speed. Applies after the app is closed and opened again",
                    "Media3's speech-style speed change. Applies from the next speed change")) { i -> u { it.copy(speedEngine = i, hqSpeed = i == 0) } },
            PChoice("Speed sound", listOf("Fuller", "Balanced", "Sharper"), s.speedSound.coerceIn(0, 2),
                listOf("Keeps more bass and body; drum hits a little softer", "In between", "Crisper drum hits; can sound thinner"), s.hqSpeed && s.speedEngine == 0) { i -> u { it.copy(speedSound = i) } },
            PSwitch("Crossfade", "The next song starts while this one fades out. Off: fade out, then fade in", s.crossfade, s.fadeEnabled) { v -> u { it.copy(crossfade = v) } },
            PSlider("Fade length", { "%.1f s".format(it) }, s.fadeMs / 1000f, 0.5f..10f, enabled = s.fadeEnabled) { v -> u { it.copy(fadeMs = (v * 1000).toLong()) } },
            choice("Fade curve", s.fadeCurve, { if (it == FadeCurve.SMOOTH) "Smooth" else "Linear" }, enabled = s.fadeEnabled) { v -> u { it.copy(fadeCurve = v) } },
            PHeader("Sleep timer"),
            PSwitch("Fade out at the end", null, s.sleepFadeOut) { v -> u { it.copy(sleepFadeOut = v) } },
            PSwitch("Let the last song finish", null, s.sleepFinishLastSong) { v -> u { it.copy(sleepFinishLastSong = v) } },
        )),
        SettingsPageDef("headset", "Headphones and Bluetooth", "Button clicks", Icons.Rounded.Headphones, listOf(
            msChoice("Time between clicks", s.headsetClickWindowMs, listOf(250L, 300L, 400L, 500L, 700L), { "$it ms" }) { v -> u { it.copy(headsetClickWindowMs = v) } },
        )),
        SettingsPageDef("audio", "Audio", "Equaliser, ReplayGain", Icons.Rounded.Equalizer, listOf(
            PAction("Equaliser", (if (s.eqEngine == app.luma.music.data.EqEngine.LUMA) "Built-in, ${s.eqBands} bands" else "Phone's own") + " · profile for the device you're listening on") { vm.open(Screen.Equalizer) },
            PSwitch("Separate equaliser for each device", "Speaker, wired and each Bluetooth device", s.eqPerDevice) { v -> u { it.copy(eqPerDevice = v) } },
            PCustom("Remembered devices") {
                Text("Remembered devices: " + devices.filter { !it.name.startsWith("__") }.joinToString { it.name }.ifEmpty { "none yet" },
                    Modifier.padding(horizontal = 20.dp, vertical = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            },
            PHeader("ReplayGain"),
            choice("ReplayGain", s.replayGain, { when (it) { ReplayGainMode.OFF -> "Off"; ReplayGainMode.TRACK -> "Track gain"; ReplayGainMode.ALBUM -> "Album gain" } }) { v -> u { it.copy(replayGain = v) } },
            PSlider("Pre-amp", { "%+.1f dB".format(it) }, s.replayGainPreampDb, -15f..15f, enabled = s.replayGain != ReplayGainMode.OFF) { v -> u { it.copy(replayGainPreampDb = v) } },
            PSwitch("Prevent clipping", "Never boost beyond the song's peak", s.replayGainPreventClipping, s.replayGain != ReplayGainMode.OFF) { v -> u { it.copy(replayGainPreventClipping = v) } },
            PAction(vm.rgProgress?.let { "Calculating… $it" } ?: "Calculate ReplayGain for songs without it", "Analyses each song's loudness on this phone; can take a while") { vm.calculateReplayGain() },
        )),
        SettingsPageDef("lyrics", "Lyrics", "Text size, scrolling", Icons.Rounded.Lyrics, listOf(
            PSlider("Text size", { "${it.toInt()} sp" }, s.lyricsTextSizeSp.toFloat(), 12f..32f, 19) { v -> u { it.copy(lyricsTextSizeSp = v.toInt()) } },
            PSwitch("Follow the song", "Synced lyrics scroll by themselves", s.lyricsAutoScroll) { v -> u { it.copy(lyricsAutoScroll = v) } },
        )),
        SettingsPageDef("menu", "Song menu", "Choose which options appear", Icons.AutoMirrored.Rounded.MenuOpen,
            SONG_MENU_ITEMS.map { (id, label) ->
                if (id == "hide") PSwitch(label, "Off by default", s.showHideInMenu) { v -> u { it.copy(showHideInMenu = v) } }
                else PSwitch(label, null, id !in s.hiddenSongMenuItems) { v -> u { it.copy(hiddenSongMenuItems = if (v) it.hiddenSongMenuItems - id else it.hiddenSongMenuItems + id) } }
            }),
        SettingsPageDef("playlists", "Playlists", "Import, export, duplicates", Icons.AutoMirrored.Rounded.PlaylistPlay, listOf(
            PSwitch("Skip songs already in the playlist", null, s.skipDuplicatesInPlaylists) { v -> u { it.copy(skipDuplicatesInPlaylists = v) } },
            PAction("Import a playlist (.m3u)", null) { launch.importM3u() },
            PAction("Export a playlist (.m3u8)", "Choose the playlist on the next page") { launch.exportM3u() },
        )),
        SettingsPageDef("stats", "Statistics", "Export, share, reset", Icons.Rounded.BarChart, listOf(
            PAction("Export most played songs (CSV)", null) { launch.songsCsv() },
            PAction("Export most played artists (CSV)", null) { launch.artistsCsv() },
            PSwitch("Export CSV automatically", if (s.autoExportFolderUri.isEmpty()) "Choose a folder; files are written at the end of each week, month and year" else "Into the chosen folder at the end of each week, month and year",
                s.autoExportCsv) { v -> if (v && s.autoExportFolderUri.isEmpty()) launch.pickExportFolder() else { u { it.copy(autoExportCsv = v) }; vm.scheduleAutoExport(v) } },
            PAction("Change export folder", s.autoExportFolderUri.ifEmpty { "Not set" }) { launch.pickExportFolder() },
            PAction("Clear listening history", "Removes daily listening times; play counts stay") { vm.confirm("Clear listening history?") { vm.clearHistory() } },
            PAction("Reset all play counts", "You can undo it for a few seconds afterwards") { vm.confirm("Reset every play count?") { vm.resetAllCounts() } },
        )),
        SettingsPageDef("backup", "Backup and restore", "Shir Player backup, Musicolet import", Icons.Rounded.Backup, listOf(
            PAction("Back up now", "Everything: settings, play counts, ratings, history, playlists, queues, hidden songs, notes, lyrics, equaliser") { launch.backup() },
            PAction("Restore from a backup", "A Shir Player backup, or a Musicolet backup (.zip from Musicolet → Backup and restore)") { launch.restore() },
            PHeader("Automatic backup"),
            choice("Back up automatically", s.autoBackup, { when (it) { AutoBackup.OFF -> "Off"; AutoBackup.DAILY -> "Every day"; AutoBackup.WEEKLY -> "Every week" } }) { v ->
                if (v != AutoBackup.OFF && s.autoBackupFolderUri.isEmpty()) launch.pickBackupFolder() else { u { it.copy(autoBackup = v) }; vm.scheduleAutoBackup(v) } },
            PAction("Automatic backup folder", if (s.autoBackupFolderUri.isEmpty()) "Not set · the newest 5 backups are kept"
                else (android.net.Uri.decode(s.autoBackupFolderUri).substringAfterLast(':').ifEmpty { "Chosen folder" }) + " · the newest 5 backups are kept") { launch.pickBackupFolder() },
            PAction("Last automatic backup", if (s.lastAutoBackupAt == 0L) "None yet" else java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(s.lastAutoBackupAt)) + " · tap to back up now") {
                if (s.autoBackupFolderUri.isEmpty()) launch.pickBackupFolder() else { app.luma.music.work.AutoBackupWorker.runNow(ctx); vm.message = "Backing up to the folder…" }
            },
            PAction("Import from Musicolet", "Play counts, positions, queues, playlists, favourites, notes") { vm.open(Screen.Import) },
        )),
        SettingsPageDef("help", "Help and info", "Version ${BuildConfig.VERSION_NAME} · built by RFKosher", Icons.AutoMirrored.Rounded.HelpOutline, listOf(
            PAction("Help and info", "What's new (the full changelog), our commitment, licences") { vm.open(Screen.Help) },
            PAction("Check for updates", "Version ${BuildConfig.VERSION_NAME} · looks for a newer version on GitHub") {
                vm.viewModelScope.launch { Updater.check(ctx, manual = true) { vm.message = it } }
            },
            PSwitch("Check for updates automatically", "About once a day, when the app opens", s.autoCheckUpdates) { v -> u { it.copy(autoCheckUpdates = v) } },
        )),
        SettingsPageDef("homesections", "Home sections", "", Icons.Rounded.Home, sectionSwitches),
        SettingsPageDef("extras", "Extras", "", Icons.Rounded.Home, listOf<Pref>(
            PChoice("Screen animations", listOf("Off", "Quick", "Normal"), s.animationSpeed.coerceIn(0, 2),
                listOf("Screens switch instantly", "Short slide, no fade: smooth on slow phones", "Longer slide with fade")) { i -> u { it.copy(animationSpeed = i) } },
            PSwitch("Skip folders with .nomedia", "Folders holding a .nomedia file (voice notes, app sounds) stay out of the library", s.skipNomedia) { v -> u { it.copy(skipNomedia = v) } },
            PSwitch("Folder artwork", "Use cover.jpg or folder.jpg from the song's folder when the song has no artwork", s.folderArtwork) { v -> u { it.copy(folderArtwork = v) } },
            PChoice("Audiobook mode", listOf("Off", "Files over 20 min", "Files over 30 min", "Files over 60 min"), listOf(0, 20, 30, 60).indexOf(s.audiobookMinutes).coerceAtLeast(0),
                listOf(null, "Long files stay out of Shuffle all, moods and Your Mix, and always remember their position", null, null)) { i ->
                val m = listOf(0, 20, 30, 60)[i]
                u { it.copy(audiobookMinutes = m, resume = if (m > 0) it.resume.copy(enabled = true, minTrackDurationMs = minOf(it.resume.minTrackDurationMs, m * 60_000L)) else it.resume) }
            },
            PSwitch("Hide status and navigation bars on Home", "Launcher mode: full-screen Home. Swipe from the edge to show them for a moment", s.hideSystemBarsOnHome) { v -> u { it.copy(hideSystemBarsOnHome = v) } },
            PSwitch("Large lock screen buttons", "Bigger play and skip buttons on the Shir Player lock screen", s.lockScreenLargeButtons) { v -> u { it.copy(lockScreenLargeButtons = v) } },
        )),
    )
    return arrangeLikeMusicolet(raw, forceAll || s.developerMode)
}

/** Never touched by "Reset": switching these back would surprise people (or hide the reset button itself). */
private val NO_RESET = setOf("Developer mode", "Language", "Use as launcher")

/**
 * Puts every switch, choice and slider in [items] back to its default. [defaults] is the same settings built
 * from a fresh AppSettings(), so each option's default is matched by its title. Returns how many changed.
 */
private fun resetPrefs(items: List<Pref>, defaults: List<Pref>): Int {
    val def = defaults.associateBy { it.title }
    var n = 0
    items.forEach { p ->
        if (p.title in NO_RESET) return@forEach
        when (val d = def[p.title]) {
            is PSwitch -> if (p is PSwitch && p.value != d.value) { p.set(d.value); n++ }
            is PChoice -> if (p is PChoice && d.selected >= 0 && p.selected != d.selected) { p.set(d.selected); n++ }
            is PSlider -> if (p is PSlider && p.value != d.value) { p.set(d.value); n++ }
            else -> {}
        }
    }
    return n
}

/** Pages hidden from the main list (reached from inside other pages). */
private val HIDDEN_PAGES = setOf("menu", "skipbuttons", "playcount")

/**
 * Sorts the settings into pages: General, Interface, Playback, Audio, Song library and tags, Queues,
 * Resume and play count, Headset/Bluetooth, Notification and widgets, Backup, Advanced. Options are
 * picked by title; anything not named lands at the end of Advanced, so no setting can go missing.
 */
/**
 * Lays the settings out in pages. [dev] = developer mode: everything. Otherwise only the everyday settings;
 * the rest stay hidden (but Settings search still finds them).
 */
private fun arrangeLikeMusicolet(raw: List<SettingsPageDef>, dev: Boolean): List<SettingsPageDef> {
    val all = raw.filter { it.id != "menu" && it.id != "help" }.flatMap { it.items }.filter { it !is PHeader }
    val byTitle = all.associateBy { it.title }
    val used = HashSet<String>()
    fun pick(vararg titles: String): List<Pref> = titles.mapNotNull { t -> byTitle[t]?.also { used += t } }
    fun starts(prefix: String): List<Pref> = all.filter { it.title.startsWith(prefix) }.also { l -> l.forEach { used += it.title } }
    // Developer-only: shown in developer mode, otherwise left out (and kept out of "More")
    fun d(vararg titles: String): List<Pref> = if (dev) pick(*titles) else { titles.forEach { used += it }; emptyList() }
    fun dStarts(prefix: String): List<Pref> = starts(prefix).let { if (dev) it else emptyList() }
    fun dh(title: String): List<Pref> = if (dev) listOf(PHeader(title)) else emptyList()
    val ic = androidx.compose.material.icons.Icons.Rounded
    used += "Import from Musicolet"   // removed: use Back up / Restore
    // Removed in 0.6: speed always uses Android's own engine; tapping a song always plays the list from that song
    used += "Speed engine"; used += "Speed sound"; used += "Tapping a song"
    // Sub-pages (opened from their entry, not listed on the main Settings page)
    val skipPage = SettingsPageDef("skipbuttons", "Skip buttons", "", ic.PlayCircle, pick("Skip buttons on long songs", "Only show for songs longer than"))
    val playCountPage = SettingsPageDef("playcount", "A play counts after", "", ic.History, pick("Count a play after", "Percent of a song", "Listening time"))
    used += "Reset Home"; HOME_SECTIONS.forEach { used += "Show ${it.second}" }   // now inside Edit Home

    val general = SettingsPageDef("general", "General", "Developer mode, start-up, back button", ic.Settings,
        pick("Developer mode") +
        PHeader("Opening and closing") + pick("Open the app on", "Back button returns to the previous tab") +
        d("Start playing when the app opens", "Stop when the app is swiped away", "Confirm before exiting") +
        PHeader("Language") + pick("Language"))

    val homeLauncher = SettingsPageDef("home", "Home", "Home sections" + if (dev) ", launcher, clock, night mode" else "", ic.Home,
        // One "Edit Home" entry: it has the on/off switches, the order and Reset (the old per-section switches were duplicates)
        listOf<Pref>(PHeader("Home sections")) + pick("Edit Home") + d("Lock Home layout") +
        dh("Launcher") + d("Use as launcher", "Default home app", "All apps", "Hide status and navigation bars on Home") +
        dh("Clock") + d("Song under the clock", "Battery next to the date", "Tap the clock to open alarms") +
        dh("Section options") + d("Items per shelf", "Album of the day comes from", "Forgotten favourites: not played for") +
        dh("Smart behaviour") + d("Pick-up mode", "Night Home", "Night Home starts", "Night Home ends", "Battery saver Home", "Battery saver starts at", "Start-up playlist"))

    val look = SettingsPageDef("interface", "Look", "Theme, colours, lists, tabs", ic.Palette,
        listOf<Pref>(PHeader("Theme")) + pick("Theme", "Colour theme", "Now Playing background", "Colour the player from artwork") +
        d("Blur strength", "Background dimming", "Progress bar", "Artwork shape in player") +
        PHeader("Lists") + pick("Song cards", "Show play counts in song lists") + d("Show artwork in lists", "Compact lists", "Album grid columns") +
        PHeader("Tabs") + pick("Show tabs as icons", "Library tabs", "Screen animations") +
        (if (dev) listOf(PHeader("Menus"), PNav("Song menu", "Switch options on or off and drag them into order", "songmenu")) else emptyList()))

    val nowPlaying = SettingsPageDef("nowplaying", "Now Playing", "Gestures, skip buttons", ic.PlayCircle,
        listOf<Pref>(PHeader("Artwork and gestures")) + pick("Swipe down to close the player", "Swipe the artwork to change song",
            "Vibrate on play, skip and long press") +
        PHeader("Progress bar") + pick("Progress bar: drag only") +
        PHeader("Skip buttons") + pick("Skip buttons") +
        d("Hold previous / next to rewind / fast-forward", "\"Save queue as playlist\" in the player menu", "Player buttons bar", "Keep screen on in player", "Volume slider in player"))

    val playback = SettingsPageDef("playback", "Playback", "Speed, fades, sleep timer" + if (dev) ", buttons, shuffle" else "", ic.PlayCircle,
        listOf<Pref>(PHeader("Speed")) + pick("Speed control") +
        PHeader("Between songs") + pick("Fade between songs", "Crossfade") + d("Fade length", "Fade curve", "Fade on play and pause", "Pause after each song", "Skip silence") +
        PHeader("Sleep timer") + pick("Fade out at the end", "Let the last song finish") +
        PHeader("Volume") + pick("Volume steps") +
        dh("Buttons") + d("Previous button restarts the song after", "Headphone and car next/previous buttons", "Fast-forward step", "Rewind step", "Repeat button") +
        dh("Shuffle") + d("Shuffle by", "Shuffle only songs below the current one"))

    val audio = SettingsPageDef("audio", "Audio", "Equaliser" + if (dev) ", volume, ReplayGain" else "", ic.Equalizer,
        pick("Equaliser") + d("Separate equaliser for each device", "Remembered devices") +
        PHeader("Other apps") + pick("Pause for other apps' audio") +
        dh("Volume") + d("Pause when the volume is muted", "Resume when unmuted", "Warn instead of playing at zero volume") +
        dh("ReplayGain") + d("ReplayGain", "Pre-amp", "Prevent clipping"))

    val headset = SettingsPageDef("headset", "Headphones and Bluetooth", "Plugging in and unplugging", ic.Headphones,
        listOf<Pref>(PHeader("Connecting and disconnecting")) + pick("Pause when disconnected", "Resume when Bluetooth connects", "Resume when aux connects") +
            d("Resume only if paused by the disconnection") +
        dh("Earphone buttons") + d("Time between clicks"))

    val library = SettingsPageDef("library", "Library", "Scanning, excluded folders, artwork" + if (dev) ", tags" else "", ic.LibraryMusic,
        listOf<Pref>(PHeader("Scanning")) + starts("Rescan music now") + starts("Scanning") + pick("Only scan when I ask", "Excluded folders", "Folder artwork", "SD card access") +
        d("Ignore files shorter than", "Include non-music audio", "Skip folders with .nomedia", "Hidden songs") +
        dh("Tags and names") + d("Artist separators", "Group albums by album artist", "Ignore \"The\", \"A\", \"An\" when sorting", "Use file name as title", "Hide website clutter in tags") +
        dh("Recent lists") + d("Most played covers", "\"Recently added\" covers", "\"Recently played\" covers") +
        dh("Maintenance") + d("Force full rescan", "All files access") + dStarts("Calculat"))

    val queuesResume = SettingsPageDef("resume", "Queues, resume and play counts", "Song positions, audiobooks, what counts as a play", ic.History,
        // Remembering positions is a developer option since 0.5 (off by default)
        dh("Resume") + d("Remember position in each song", "Only for songs longer than", "Audiobook mode", "Resume without asking", "Save position every", "Forget position this close to the end") +
        PHeader("Play count") + pick("A play counts after") +
        PHeader("Queues") + pick("Multiple queues", "Queues to keep") + d("A new queue for each folder, album, artist or playlist", "When a queue with that name already exists",
            "Continue other queues from where they left off", "Reshuffle a queue when it ends", "When a queue ends", "Allow the same song twice in a queue"))

    val notif = SettingsPageDef("notification", "Notification and lock screen", "Notification buttons, lock screen" + if (dev) ", widgets" else "", ic.Notifications,
        listOf<Pref>(PHeader("Lock screen")) + pick("Shir Player lock screen", "Large lock screen buttons", "Test the Shir Player lock screen") +
        PHeader("Notification") + pick("Notification button 1", "Notification button 2", "Notification button 3") +
        d("Notification background", "Close button", "Share artwork with the system") +
        dh("Home screen widgets") + d("Widget theme", "Widget background", "Show artwork in widgets", "Widget help"))

    val lyrics = SettingsPageDef("lyricspage", "Lyrics", "Text size, scrolling", ic.Lyrics, pick("Text size", "Follow the song"))

    val backup = SettingsPageDef("backup", "Backup and restore", "Back up, restore, automatic backup", ic.Backup,
        pick("Back up now", "Restore from a backup") +
        PHeader("Automatic backup") + pick("Back up automatically", "Automatic backup folder", "Last automatic backup") +
        dh("Statistics") + d("Export most played songs (CSV)", "Export most played artists (CSV)", "Export CSV automatically",
            "Change export folder", "Clear listening history", "Reset all play counts") +
        dh("Playlists") + d("Import a playlist (.m3u)", "Export a playlist (.m3u8)", "Skip songs already in the playlist"))

    val leftovers = all.filter { it.title !in used }
    val menu = raw.first { it.id == "menu" }
    val help = raw.first { it.id == "help" }
    return buildList {
        add(general); add(homeLauncher); add(look); add(nowPlaying)
        if (dev) { add(playback); add(audio); add(headset) }
        // Everyday settings: one "Sound and playback" page instead of four short ones
        else add(SettingsPageDef("sound", "Sound and playback", "Speed, fades, sleep timer, equaliser, headphones, resume", ic.PlayCircle,
            playback.items + PHeader("Equaliser") + audio.items + headset.items + queuesResume.items))
        add(library)
        if (dev) add(queuesResume)
        add(notif); add(lyrics); add(backup)
        if (dev && leftovers.isNotEmpty()) add(SettingsPageDef("advanced", "Advanced", "Everything else", ic.Tune, leftovers))
        add(help)
        add(skipPage); add(playCountPage)
    }
}

// ------------------------------------------------------------------ screens

/** Main settings: search + category list (Pixel style). */
@Composable
fun SettingsScreen(vm: MainViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val launch = rememberLaunchers(vm)
    val pages = buildPages(vm, s, launch)
    // Search finds every setting, including developer ones
    val allPages = buildPages(vm, s, launch, forceAll = true)
    var query by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { vm.back() }
            Text(tr("Settings"), Modifier.padding(start = 10.dp), style = MaterialTheme.typography.headlineSmall)
        }
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 12.dp), singleLine = true, shape = CircleShape,
            placeholder = { Text(tr("Search settings")) }, leadingIcon = { Icon(Icons.Rounded.Search, null) })
        if (query.isBlank()) LazyColumn(Modifier.fillMaxSize().padding(top = 6.dp), state = rememberKeptListState("settings"), contentPadding = ListBottomPadding) {
            items(pages.filter { it.id !in HIDDEN_PAGES }, key = { it.id }) { p ->
                Row(Modifier.fillMaxWidth().clickable { if (p.id == "help") vm.open(Screen.Help) else vm.open(Screen.SettingsPage(p.id)) }
                    .padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                        Icon(p.icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(22.dp))
                    }
                    Column(Modifier.weight(1f).padding(start = 16.dp)) {
                        Text(tr(p.title), style = MaterialTheme.typography.bodyLarge)
                        Text(tr(p.summary), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            item(key = "reset-all") {
                val defaults = buildPages(vm, AppSettings(), launch, forceAll = true).flatMap { it.items }
                TextButton({
                    vm.confirm("Reset all settings? Your music, playlists, play counts and history stay") {
                        resetPrefs(allPages.flatMap { it.items }, defaults)
                        val d = AppSettings()
                        vm.updateSettings { it.copy(hiddenSongMenuItems = d.hiddenSongMenuItems, songMenuOrder = d.songMenuOrder, colorTheme = d.colorTheme,
                            artistSeparators = d.artistSeparators, hiddenLibraryTabs = d.hiddenLibraryTabs, libraryTabOrder = d.libraryTabOrder,
                            homeOrder = d.homeOrder, homeHidden = d.homeHidden, homeHiddenTiles = d.homeHiddenTiles) }
                        vm.message = "Settings reset"
                    }
                }, Modifier.fillMaxWidth().padding(horizontal = 12.dp)) { Text(tr("Reset all settings"), color = MaterialTheme.colorScheme.error) }
            }
            item(key = "quick-backup") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.FilledTonalButton({ launch.backup() }, Modifier.weight(1f)) { Icon(Icons.Rounded.Backup, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Back up") }
                    androidx.compose.material3.FilledTonalButton({ launch.restore() }, Modifier.weight(1f)) { Icon(Icons.Rounded.Restore, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Restore") }
                }
            }
        } else {
            val q = query.trim().lowercase()
            val hits = allPages.flatMap { p -> p.items.filter { it !is PHeader && it.title.lowercase().contains(q) }.map { p to it } }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = ListBottomPadding) {
                if (hits.isEmpty()) item { Text("No settings match \"$query\"", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(hits.size) { i ->
                    val (p, pref) = hits[i]
                    Text(tr(p.title), Modifier.padding(start = 20.dp, top = 10.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    PrefRow(vm, pref)
                }
            }
        }
    }
}

@Composable
fun SettingsPageScreen(vm: MainViewModel, id: String) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val launch = rememberLaunchers(vm)
    // Normal pages follow developer mode; a page opened from search (e.g. Song menu) is found either way
    val page = buildPages(vm, s, launch).firstOrNull { it.id == id } ?: buildPages(vm, s, launch, forceAll = true).firstOrNull { it.id == id }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { vm.back() }
            Text(tr(page?.title ?: specialTitle(id)), Modifier.padding(start = 10.dp), style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        when {
            page != null -> {
                val defaults = buildPages(vm, AppSettings(), launch, forceAll = true).flatMap { it.items }
                LazyColumn(Modifier.fillMaxSize(), state = rememberKeptListState("page"), contentPadding = ListBottomPadding) {
                    items(page.items.size) { i -> PrefRow(vm, page.items[i]) }
                    if (page.id != "help") item(key = "reset-page") {
                        TextButton({
                            vm.confirm("Reset \"${tr(page.title)}\" to the default settings?") {
                                val n = resetPrefs(page.items, defaults)
                                vm.message = if (n == 0) "Already on the default settings" else "Reset $n settings"
                            }
                        }, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Icon(Icons.Rounded.Restore, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text(tr("Reset this page"))
                        }
                    }
                }
            }
            id == "tabs" -> TabsPage(vm, s)
            id == "songmenu" -> SongMenuPage(vm, s)
            id == "excluded" -> ExcludedFoldersPage(vm, s)
            id == "hidden" -> HiddenSongsPage(vm)
            else -> Text("Unknown page", Modifier.padding(20.dp))
        }
    }
}

private fun specialTitle(id: String) = when (id) { "tabs" -> "Library tabs"; "songmenu" -> "Song menu"; "excluded" -> "Excluded folders"; "hidden" -> "Hidden songs"; else -> "Settings" }

@Composable
private fun PrefRow(vm: MainViewModel, p: Pref) {
    val cs = MaterialTheme.colorScheme
    when (p) {
        is PHeader -> {
            HorizontalDivider(Modifier.padding(top = 10.dp))
            Text(tr(p.title), Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall, color = cs.primary)
        }
        is PSwitch -> Row(Modifier.fillMaxWidth().clickable(p.enabled) { p.set(!p.value) }.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr(p.title), style = MaterialTheme.typography.bodyLarge, color = if (p.enabled) cs.onSurface else cs.onSurfaceVariant)
                p.sub?.let { Text(tr(it), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) }
            }
            Switch(p.value, p.set, enabled = p.enabled, modifier = Modifier.padding(start = 8.dp))
        }
        is PChoice -> Column(Modifier.fillMaxWidth().clickable(p.enabled) {
            vm.pick(MainViewModel.ChoiceSpec(p.title, p.options, p.selected, p.descriptions) { p.set(it) })
        }.padding(horizontal = 20.dp, vertical = 10.dp)) {
            Text(tr(p.title), style = MaterialTheme.typography.bodyLarge, color = if (p.enabled) cs.onSurface else cs.onSurfaceVariant)
            Text(tr(p.options.getOrNull(p.selected) ?: ""), style = MaterialTheme.typography.bodySmall, color = if (p.enabled) cs.primary else cs.onSurfaceVariant)
        }
        is PSlider -> {
            var v by remember(p.value) { mutableFloatStateOf(p.value) }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
                Row {
                    Text(tr(p.title), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = if (p.enabled) cs.onSurface else cs.onSurfaceVariant)
                    Text(p.valueText(v), style = MaterialTheme.typography.bodySmall, color = cs.primary)
                }
                if (p.plusMinus > 0f) Row(verticalAlignment = Alignment.CenterVertically) {
                    fun nudge(by: Float) { v = (v + by).coerceIn(p.range.start, p.range.endInclusive); p.set(v) }
                    androidx.compose.material3.FilledTonalIconButton({ nudge(-p.plusMinus) }, enabled = p.enabled && v > p.range.start) {
                        Icon(Icons.Rounded.Remove, tr("Less"))
                    }
                    Slider(v, { v = kotlin.math.round(it / p.plusMinus) * p.plusMinus }, Modifier.weight(1f).padding(horizontal = 6.dp), valueRange = p.range,
                        enabled = p.enabled, onValueChangeFinished = { p.set(v) })
                    androidx.compose.material3.FilledTonalIconButton({ nudge(p.plusMinus) }, enabled = p.enabled && v < p.range.endInclusive) {
                        Icon(Icons.Rounded.Add, tr("More"))
                    }
                } else Slider(v, { v = it }, valueRange = p.range, steps = p.steps, enabled = p.enabled, onValueChangeFinished = { p.set(v) })
            }
        }
        is PAction -> Column(Modifier.fillMaxWidth().clickable { p.run() }.padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text(tr(p.title), style = MaterialTheme.typography.bodyLarge)
            p.sub?.let { Text(tr(it), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        is PNav -> Row(Modifier.fillMaxWidth().clickable { vm.open(Screen.SettingsPage(p.page)) }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr(p.title), style = MaterialTheme.typography.bodyLarge)
                p.sub?.let { Text(tr(it), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) }
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = cs.onSurfaceVariant)
        }
        is PCustom -> Column(Modifier.fillMaxWidth()) { p.content() }
    }
}

/** Full-page single choice: every setting (or action) with several options opens this. */
@Composable
fun ChoiceScreen(vm: MainViewModel) {
    val spec = vm.choice
    if (spec == null) { Text("Nothing to choose", Modifier.padding(24.dp)); return }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { vm.back() }
            Text(tr(spec.title), Modifier.padding(start = 10.dp), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = ListBottomPadding) {
            itemsIndexed(spec.options) { i, o ->
                val choose = { vm.back(); spec.onPick(i) }
                Row(Modifier.fillMaxWidth().clickable(onClick = choose).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(i == spec.selected, onClick = choose)
                    Column(Modifier.padding(start = 4.dp)) {
                        Text(tr(o), style = MaterialTheme.typography.bodyLarge)
                        spec.descriptions.getOrNull(i)?.let { Text(tr(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorThemePicker(current: ColorTheme, set: (ColorTheme) -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
        Text("Colour theme", style = MaterialTheme.typography.bodyLarge)
        Text(current.label(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        LazyRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(ColorTheme.entries) { t ->
                val (a, b) = themeSwatch(t)
                Box(Modifier.size(42.dp).clip(CircleShape).border(if (t == current) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                    .clickable { set(t) }.background(Brush.linearGradient(0.5f to a, 0.5f to b)), contentAlignment = Alignment.Center) {
                    if (t == current) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.surface, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

fun ColorTheme.label() = when (this) {
    ColorTheme.PIXEL -> "Pixel"; ColorTheme.SAND -> "Sand"; ColorTheme.ROSE -> "Rose"; ColorTheme.OCEAN -> "Ocean"; ColorTheme.LAVENDER -> "Lavender"
    ColorTheme.MINT -> "Mint"; ColorTheme.EMBER -> "Ember"; ColorTheme.MONO -> "Mono"; ColorTheme.DYNAMIC -> "Wallpaper colours (Material You)"
}

@Composable
private fun ArtistSeparators(current: String, set: (String) -> Unit) {
    val opts = listOf(";", "/", ",", " & ", " feat. ", " ft. ", " x ", " and ")
    val active = current.split('|').filter { it.isNotEmpty() }.toSet()
    Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
        Text("Artist separators", style = MaterialTheme.typography.bodyLarge)
        Text("One artist tag is split into several artists at these", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(opts) { o ->
                val on = o in active
                Surface(onClick = { set((if (on) active - o else active + o).joinToString("|")) }, shape = CircleShape,
                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface) {
                    Text("\"$o\"", Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun TabsPage(vm: MainViewModel, s: AppSettings) = LibraryTabsEditor(vm, s, Modifier.fillMaxSize(), ListBottomPadding)

/** Library tabs: switch off to hide, hold the grip to move, and icons or text. Used in Settings and in the pop-up you get by holding a tab. */
@Composable
fun LibraryTabsEditor(vm: MainViewModel, s: AppSettings, modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(0.dp), showIconsSwitch: Boolean = false) {
    val order = s.libraryTabsOrdered()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val reorder = rememberReorderState()
    LazyColumn(modifier, state = listState, contentPadding = padding) {
        if (showIconsSwitch) item {
            Row(Modifier.fillMaxWidth().clickable { vm.updateSettings { it.copy(tabsAsIcons = !it.tabsAsIcons) } }.padding(start = 20.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Show tabs as text", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(!s.tabsAsIcons, { v -> vm.updateSettings { it.copy(tabsAsIcons = !v) } })
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
        }
        item { Text("Hold the grip on the right and slide to change the order. Switch off to hide a tab.", Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        itemsIndexed(order, key = { _, t -> t }) { i, tab ->
            Row(Modifier.reorderItem(this, reorder, tab).fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Switch(tab !in s.hiddenLibraryTabs, { v ->
                    vm.updateSettings { it.copy(hiddenLibraryTabs = if (v) it.hiddenLibraryTabs - tab else it.hiddenLibraryTabs + tab) }; vm.libraryPage = 0
                })
                Text(tab, Modifier.weight(1f).padding(start = 14.dp), style = MaterialTheme.typography.bodyLarge)
                DragHandle(listState, i, order.lastIndex, { from, to ->
                    vm.updateSettings { st -> val l = st.libraryTabsOrdered().toMutableList(); if (from in l.indices && to in l.indices) { val x = l.removeAt(from); l.add(to, x) }; st.copy(libraryTabOrder = l) }
                    vm.libraryPage = 0
                }, state = reorder, key = tab)
            }
        }
    }
}

/** Song menu: one list. Switch an option on or off, and hold the grip to drag it into place. */
@Composable
private fun SongMenuPage(vm: MainViewModel, s: AppSettings) {
    val order = songMenuOrdered(s.songMenuOrder)
    val labels = SONG_MENU_ITEMS.toMap()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val reorder = rememberReorderState()
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = ListBottomPadding) {
        item { Text("Switch an option off to hide it from song menus. Hold the grip on the right and slide to change the order.",
            Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        itemsIndexed(order, key = { _, id -> id }) { i, id ->
            val on = if (id == "hide") s.showHideInMenu else id !in s.hiddenSongMenuItems
            Row(Modifier.reorderItem(this, reorder, id).fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Switch(on, { v ->
                    if (id == "hide") vm.updateSettings { it.copy(showHideInMenu = v) }
                    else vm.updateSettings { it.copy(hiddenSongMenuItems = if (v) it.hiddenSongMenuItems - id else it.hiddenSongMenuItems + id) }
                })
                Text(labels[id] ?: id, Modifier.weight(1f).padding(start = 14.dp), style = MaterialTheme.typography.bodyLarge)
                DragHandle(listState, i, order.lastIndex, { from, to ->
                    vm.updateSettings { st -> val l = songMenuOrdered(st.songMenuOrder).toMutableList(); if (from in l.indices && to in l.indices) { val x = l.removeAt(from); l.add(to, x) }; st.copy(songMenuOrder = l) }
                }, state = reorder, key = id)
            }
        }
    }
}

@Composable
private fun ExcludedFoldersPage(vm: MainViewModel, s: AppSettings) {
    val rows by vm.library.collectAsStateWithLifecycle()
    var text by remember { mutableStateOf("") }
    val known = remember(rows) { rows.map { it.track.folder }.distinct().sorted() }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), contentPadding = ListBottomPadding) {
        item {
            Text("Songs in these folders (and below) are left out. Rescan afterwards.", Modifier.padding(8.dp), style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(text, { text = it }, Modifier.weight(1f), placeholder = { Text("/storage/emulated/0/Recordings") }, singleLine = true)
                TextButton({ if (text.isNotBlank()) { vm.updateSettings { it.copy(excludedFolders = it.excludedFolders + text.trim()) }; text = "" } }) { Text("Add") }
            }
        }
        items(s.excludedFolders.toList()) { f ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(f, Modifier.weight(1f).padding(8.dp), style = MaterialTheme.typography.bodyMedium)
                IconButton({ vm.updateSettings { it.copy(excludedFolders = it.excludedFolders - f) } }) { Icon(Icons.Rounded.Delete, "Remove") }
            }
        }
        item { Text("Or tap a folder from your library to exclude it:", Modifier.padding(8.dp), style = MaterialTheme.typography.labelMedium) }
        items(known.filter { it !in s.excludedFolders }) { f ->
            Text(f, Modifier.fillMaxWidth().clickable { vm.updateSettings { it.copy(excludedFolders = it.excludedFolders + f) } }.padding(8.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HiddenSongsPage(vm: MainViewModel) {
    val hidden by vm.hiddenSongs.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = ListBottomPadding) {
        if (hidden.isEmpty()) item { EmptyState(Icons.Rounded.VisibilityOff, "No hidden songs", "Songs you hide from the library appear here, so you can bring them back.") }
        else item { TextButton({ vm.unhide(hidden.map { it.key }) }, Modifier.padding(horizontal = 12.dp)) { Text("Show all ${hidden.size} again") } }
        items(hidden, key = { it.key }) { t ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton({ vm.unhide(listOf(t.key)) }) { Text("Show") }
            }
        }
    }
}
