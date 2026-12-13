package app.luma.music.ui

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.luma.music.data.db.TrackEntity

private data class RootDest(val depth: Int, val top: Screen?, val tab: Tab?)

/** Everything slides: pages push in from the right and pop back out; the player slides up from the bottom and down again; tabs slide sideways. */
/** speed: 0 = no animation, 1 = quick slide only (cheap on slow phones), 2 = normal slide + fade. */
private fun rootTransition(from: RootDest, to: RootDest, speed: Int = 1): androidx.compose.animation.ContentTransform {
    if (speed <= 0) return androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
    val ms = if (speed == 1) 170 else 300
    val spec = androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntOffset>(ms, easing = androidx.compose.animation.core.FastOutSlowInEasing)
    // Quick mode skips the cross-fade: fading two full screens at once is what made transitions stutter.
    val fade = androidx.compose.animation.core.tween<Float>(if (speed == 1) 0 else ms)
    fun h(i: (Int) -> Int) = androidx.compose.animation.slideInHorizontally(spec, i)
    fun ho(i: (Int) -> Int) = androidx.compose.animation.slideOutHorizontally(spec, i)
    return when {
        to.depth > from.depth -> (h { it } + androidx.compose.animation.fadeIn(fade)) togetherWith (ho { -it / 4 } + androidx.compose.animation.fadeOut(fade))
        to.depth < from.depth -> (h { -it / 4 } + androidx.compose.animation.fadeIn(fade)) togetherWith (ho { it } + androidx.compose.animation.fadeOut(fade))
        to.tab == Tab.PLAYING && from.tab != Tab.PLAYING ->
            (androidx.compose.animation.slideInVertically(spec) { it } + androidx.compose.animation.fadeIn(fade)) togetherWith androidx.compose.animation.fadeOut(fade)
        from.tab == Tab.PLAYING && to.tab != Tab.PLAYING ->
            androidx.compose.animation.fadeIn(fade) togetherWith (androidx.compose.animation.slideOutVertically(spec) { it } + androidx.compose.animation.fadeOut(fade))
        else -> {
            // Home ↔ Library: Google's "shared axis" motion: the old page drifts a little and fades out quickly,
            // the new one drifts in and fades in. Smoother than sliding two whole pages, and it hides the moment
            // the new page is being built.
            val right = (to.tab?.ordinal ?: 0) > (from.tab?.ordinal ?: 0)
            val sign = if (right) 1 else -1
            val axis = androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntOffset>(300, easing = androidx.compose.animation.core.FastOutSlowInEasing)
            (androidx.compose.animation.slideInHorizontally(axis) { it / 10 * sign } +
                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(210, delayMillis = 90, easing = androidx.compose.animation.core.LinearOutSlowInEasing))) togetherWith
                (androidx.compose.animation.slideOutHorizontally(axis) { -it / 10 * sign } +
                    androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(90, easing = androidx.compose.animation.core.FastOutLinearInEasing)))
        }
    }.let { t ->
        // the sheet that moves must be drawn on top
        when {
            to.depth < from.depth || (from.tab == Tab.PLAYING && to.tab != Tab.PLAYING && to.depth == from.depth) -> { t.targetContentZIndex = -1f; t }
            else -> { t.targetContentZIndex = 1f; t }
        }
    }
}

@Composable
fun LumaRoot(vm: MainViewModel) {
    // First open: the welcome screens come before anything else
    if (vm.showWelcome) { WelcomeScreen(vm); return }
    val ctx = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val now by vm.nowBrief.collectAsStateWithLifecycle()
    val prompt by vm.engine.resumePrompt.collectAsStateWithLifecycle()
    val top = vm.stack.lastOrNull()
    val onPlayer = vm.playerShown

    // Back at the root: optionally "press again to exit" (Musicolet 5.6)
    var lastBack by remember { mutableStateOf(0L) }
    BackHandler(enabled = settings.confirmExit) {
        val now2 = System.currentTimeMillis()
        if (now2 - lastBack < 2000) (ctx as? Activity)?.finish()
        else { lastBack = now2; Toast.makeText(ctx, "Press Back again to exit", Toast.LENGTH_SHORT).show() }
    }
    // As the launcher, Back on Home goes nowhere (there is nothing behind the home screen).
    BackHandler(enabled = settings.useAsLauncher && vm.tab == Tab.HOME && top == null && vm.selection.isEmpty() && !vm.playerShown) { }
    // Predictive back: while swiping back from a page the page shrinks a little, so you can see where you're going.
    var backProgress by remember { mutableStateOf(0f) }
    androidx.activity.compose.PredictiveBackHandler(enabled = vm.selection.isNotEmpty() || vm.stack.isNotEmpty() || vm.tab != Tab.HOME || vm.playerShown) { events ->
        try {
            events.collect { e -> backProgress = e.progress }
            backProgress = 0f
            vm.back()
        } catch (c: kotlinx.coroutines.CancellationException) { backProgress = 0f; throw c }
    }
    // Launcher option: no status or navigation bar on Home (swipe from the edge to show them briefly)
    val onHomeRoot = vm.tab == Tab.HOME && top == null && !vm.playerShown
    LaunchedEffect(onHomeRoot, settings.hideSystemBarsOnHome, settings.useAsLauncher) {
        val act = ctx as? Activity ?: return@LaunchedEffect
        val bars = androidx.core.view.WindowCompat.getInsetsController(act.window, act.window.decorView)
        if (onHomeRoot && settings.useAsLauncher && settings.hideSystemBarsOnHome) {
            bars.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        } else bars.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
    }
    // Battery saver Home: below the chosen level and not charging, skip animations and blur
    LaunchedEffect(settings.batterySaverHome, settings.batterySaverPercent) {
        while (true) {
            val b = ctx.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
            val level = b?.let { val l = it.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1); val sc = it.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100); if (l >= 0 && sc > 0) l * 100 / sc else 100 } ?: 100
            val charging = (b?.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
            vm.lowPower = settings.batterySaverHome && level <= settings.batterySaverPercent && !charging
            kotlinx.coroutines.delay(60_000)
        }
    }
    // Engine notices, e.g. "Volume is zero" (Musicolet 6.2)
    val notice by vm.engine.notice.collectAsStateWithLifecycle()
    LaunchedEffect(notice) { notice?.let { Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show(); vm.engine.clearNotice() } }
    val view = LocalView.current
    LaunchedEffect(onPlayer, settings.keepScreenOnInPlayer) { view.keepScreenOn = onPlayer && settings.keepScreenOnInPlayer }
    LaunchedEffect(vm.message) { vm.message?.let { Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show(); vm.message = null } }

    val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) { vm.afterTrashRequest(); vm.rescan(show = false) }
    }
    LaunchedEffect(vm.deleteRequest) { vm.deleteRequest?.let { deleteLauncher.launch(IntentSenderRequest.Builder(it).build()); vm.deleteRequest = null } }

    val conflict by vm.engine.conflict.collectAsStateWithLifecycle()
    val preview by vm.engine.preview.collectAsStateWithLifecycle()

    androidx.compose.runtime.CompositionLocalProvider(
        LocalListStyle provides ListStyle(settings.showArtworkInLists, settings.compactRows, settings.hapticFeedback, settings.showPlayCounts, settings.songCards, settings.brokenKeys),
        androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface,
    ) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).graphicsLayer {
        val sc = 1f - 0.08f * backProgress; scaleX = sc; scaleY = sc; alpha = 1f - 0.25f * backProgress
    }) {
        androidx.compose.animation.AnimatedContent(
            targetState = RootDest(vm.stack.size, top, if (top == null) vm.tab else null),
            transitionSpec = { rootTransition(initialState, targetState, if (vm.lowPower) 0 else settings.animationSpeed) },
            label = "screens",
        ) { d ->
            // Each page keeps its scroll position under its own key (tab pages: per epoch, reset on tab change)
            androidx.compose.runtime.CompositionLocalProvider(LocalScrollKey provides
                if (d.top == null) "d0:${d.tab}:e${ScrollMemory.epoch}" else "d${d.depth}:${d.top}") {
            when (val sc = d.top) {
                is Screen.Detail -> DetailScreen(vm, sc)
                is Screen.FolderTree -> FolderTreeScreen(vm, sc)
                Screen.Settings -> SettingsScreen(vm)
                is Screen.SettingsPage -> SettingsPageScreen(vm, sc.id)
                Screen.Choice -> ChoiceScreen(vm)
                Screen.TagEditor -> TagEditorScreen(vm)
                is Screen.LyricsEditor -> LyricsEditorScreen(vm, sc.key)
                Screen.Help -> HelpScreen(vm)
                Screen.Import -> ImportScreen(vm)
                Screen.Equalizer -> EqualizerScreen(vm)
                Screen.Search -> SearchScreen(vm)
                Screen.Stats -> StatsScreen(vm)
                Screen.Apps -> AppsScreen(vm)
                Screen.EditHome -> EditHomeScreen(vm)
                Screen.YearReview -> YearReviewScreen(vm)
                null -> when (d.tab) {
                    Tab.LIBRARY -> LibraryScreen(vm)
                    else -> HomeScreen(vm)
                }
            }
            }
        }

        // The player sits on top of the page you opened it from. Opening slides it up; swiping it down it follows
        // your finger and is gone the moment you let go; the close button / Back slide it down quickly.
        androidx.compose.animation.AnimatedVisibility(
            visible = vm.playerShown,
            enter = if (vm.lowPower || settings.animationSpeed <= 0) androidx.compose.animation.EnterTransition.None
                else androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { it },
            exit = if (vm.playerClosedBySwipe || vm.lowPower || settings.animationSpeed <= 0) androidx.compose.animation.ExitTransition.None
                else androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(160, easing = androidx.compose.animation.core.FastOutLinearInEasing)) { it },
        ) {
            // Catches touches on empty parts of the player / queues, so they never reach the page underneath
            Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) { PlayingTab(vm) }
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            prompt?.let { p ->
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                    Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Resume from ${formatTime(p.positionMs)}?", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton({ vm.engine.dismissResume() }) { Text("No") }
                        TextButton({ vm.engine.acceptResume() }) { Text("Resume") }
                    }
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = !onPlayer && now.key != null,
                enter = androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(300)) { it } + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(300)),
                exit = androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(300)) { it } + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200)),
            ) {
                Column {
                    OneTimeTip(vm, listOf("mini_swipe" to "Swipe the mini player left or right to change song, or up to open it"), Modifier.padding(bottom = 4.dp))
                    MiniPlayer(vm)
                }
            }
            vm.undo?.let { u -> UndoBar(u) { vm.undo = null } }
        }
    }
    }

    conflict?.let { c ->
        AlertDialog(onDismissRequest = { vm.engine.dismissConflict() }, title = { Text("A queue called \"${c.source}\" already exists") },
            text = { Text("Replace its songs, add the missing songs to it, or make a new queue?") },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton({ vm.engine.resolveConflict(c, app.luma.music.data.QueueNameConflict.REPLACE) }) { Text("Replace") }
                    TextButton({ vm.engine.resolveConflict(c, app.luma.music.data.QueueNameConflict.MERGE) }) { Text("Merge") }
                    TextButton({ vm.engine.resolveConflict(c, app.luma.music.data.QueueNameConflict.NEW_QUEUE) }) { Text("New queue") }
                }
            }, dismissButton = { TextButton({ vm.engine.dismissConflict() }) { Text("Cancel") } })
    }
    preview?.let { t -> PreviewSheet(vm, t) }
    vm.renaming?.let { t -> TextPrompt("Rename file", t.path.substringAfterLast('/').substringBeforeLast('.'), { vm.renaming = null }) { vm.renameFile(t, it) } }
    vm.confirmDialog?.let { c ->
        AlertDialog(onDismissRequest = { vm.confirmDialog = null }, title = { Text(c.title) },
            confirmButton = { TextButton({ vm.confirmDialog = null; c.run() }) { Text("OK") } },
            dismissButton = { TextButton({ vm.confirmDialog = null }) { Text("Cancel") } })
    }

    vm.bookmarksFor?.let { t -> TrackBookmarksSheet(vm, t) { vm.bookmarksFor = null } }
    if (vm.showScanSheet) ScanSheet(vm) { vm.showScanSheet = false }
    vm.infoFor?.let { r ->
        val t = r.track
        val cs = MaterialTheme.colorScheme
        // Tap the artist, album, genre or folder to go there
        fun go(kind: ListKind, id: String, title: String) { vm.infoFor = null; vm.playerOpen = false; vm.open(Screen.Detail(kind, id, title)) }
        val firstArtist = MainViewModel.splitArtists(t.artist).firstOrNull().orEmpty()
        val rowsInfo: List<Triple<String, String, (() -> Unit)?>> = listOf(
            Triple("Artist", t.artist, if (firstArtist.isNotBlank()) ({ go(ListKind.ARTIST, firstArtist, firstArtist) }) else null),
            Triple("Album", t.album, if (t.album.isNotBlank()) ({ go(ListKind.ALBUM, MainViewModel.albumKey(t), t.album) }) else null),
            Triple("Album artist", t.albumArtist, if (t.albumArtist.isNotBlank()) ({ go(ListKind.ALBUM_ARTIST, t.albumArtist, t.albumArtist) }) else null),
            Triple("Genre", t.genre, if (t.genre.isNotBlank()) ({ go(ListKind.GENRE, t.genre, t.genre) }) else null),
            Triple("Composer", t.composer, null),
            Triple("Year", t.year.takeIf { it > 0 }?.toString() ?: "", null),
            Triple("Track", listOf(t.discNo.takeIf { it > 0 }?.let { "Disc $it" }, t.trackNo.takeIf { it > 0 }?.toString()).filterNotNull().joinToString(" · "), null),
            Triple("Duration", formatTime(t.durationMs), null),
            Triple("Format", t.mimeType, null),
            Triple("Size", "%.1f MB".format(t.sizeBytes / 1_048_576f), null),
            Triple("Plays", "${r.playsTotal ?: 0} (week ${r.playsWeek ?: 0}, month ${r.playsMonth ?: 0}, year ${r.playsYear ?: 0})", null),
            Triple("Last played", r.lastPlayedAt?.takeIf { it > 0 }?.let { java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it)) } ?: "Never", null),
            Triple("Saved position", r.lastPositionMs?.takeIf { it > 0 }?.let { formatTime(it) } ?: "None", null),
            Triple("Folder", t.folder, ({ go(ListKind.FOLDER, t.folder, t.folder.substringAfterLast('/')) })),
            Triple("Path", t.path, null),
        ).filter { it.second.isNotBlank() }
        AlertDialog(onDismissRequest = { vm.infoFor = null }, title = { Text(t.title) }, text = {
            LazyColumn(Modifier.heightIn(max = 440.dp)) {
                items(rowsInfo) { (k, v, open) ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).then(if (open != null) Modifier.clickable { open() } else Modifier)
                        .padding(vertical = 5.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(k, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            Text(v, style = MaterialTheme.typography.bodyMedium, color = if (open != null) cs.primary else cs.onSurface)
                        }
                        if (open != null) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Go to $k", tint = cs.primary)
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.FilledTonalButton({ vm.resetCounts(listOf(t.key)); vm.infoFor = null }, Modifier.weight(1f)) {
                            Text("Reset play count", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                        androidx.compose.material3.FilledTonalButton({ vm.clearHistoryFor(listOf(t.key)); vm.infoFor = null }, Modifier.weight(1f)) {
                            Text("Clear history", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }, confirmButton = { TextButton({ vm.infoFor = null }) { Text("Close") } })
    }
    vm.confirmDelete?.let { list ->
        AlertDialog(onDismissRequest = { vm.confirmDelete = null }, icon = { Icon(Icons.Rounded.Delete, null) },
            title = { Text(if (list.size == 1) "Delete this file?" else "Delete ${list.size} files?") },
            text = { Text(list.take(5).joinToString("\n") { it.title } + if (list.size > 5) "\n…" else "") },
            confirmButton = { TextButton({ vm.deleteFiles(list); vm.selection.clear(); vm.confirmDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton({ vm.confirmDelete = null }) { Text("Cancel") } })
    }
}

@Composable
private fun UndoBar(u: UndoItem, dismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    LaunchedEffect(u) { kotlinx.coroutines.delay(5000); dismiss() }
    Surface(shape = RoundedCornerShape(16.dp), color = cs.inverseSurface, contentColor = cs.inverseOnSurface) {
        Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(u.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 2)
            TextButton({ dismiss(); u.run() }) { Text("Undo", color = cs.inversePrimary) }
        }
    }
}

/** "Scanning library": how far the scan has got, plus what to leave out. Closing it lets the scan carry on. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScanSheet(vm: MainViewModel, onDismiss: () -> Unit) {
    val st by vm.settings.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme
    val (done, total) = vm.scanProgress
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text(tr(if (vm.scanning) "Scanning library" else "Library scan finished"), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(14.dp))
            if (vm.scanning) {
                PixelProgressBar(Modifier.fillMaxWidth(), if (total > 0) ({ done / total.toFloat() }) else null)
                Text(if (total > 0) "$done of $total files" else "Looking for music…", Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            } else {
                PixelProgressBar(Modifier.fillMaxWidth(), { 1f })
                Text(vm.lastScan?.let { "${it.found} songs · ${it.added} new · ${it.removed} gone" } ?: "Done", Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            }
            Text("You can close this; the scan keeps going.", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(18.dp))
            Text(tr("Leave out"), style = MaterialTheme.typography.titleSmall, color = cs.primary)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onDismiss(); vm.open(Screen.SettingsPage("excluded")) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Excluded folders"), style = MaterialTheme.typography.bodyLarge)
                    Text(if (st.excludedFolders.isEmpty()) "None" else "${st.excludedFolders.size} folders", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = cs.onSurfaceVariant)
            }
            Text(tr("Songs shorter than"), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyLarge)
            val secs = listOf(0, 10, 30, 60, 120)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                secs.forEach { v ->
                    androidx.compose.material3.FilterChip(st.minScanDurationSec == v, { vm.updateSettings { it.copy(minScanDurationSec = v) } },
                        label = { Text(if (v == 0) "Off" else if (v < 60) "${v}s" else "${v / 60}m") }, modifier = Modifier.weight(1f))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Skip folders with .nomedia", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                androidx.compose.material3.Switch(st.skipNomedia, { v -> vm.updateSettings { it.copy(skipNomedia = v) } })
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Include voice notes, podcasts and ringtones", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                androidx.compose.material3.Switch(st.includeNonMusicAudio, { v -> vm.updateSettings { it.copy(includeNonMusicAudio = v) } })
            }
            if (!vm.scanning) TextButton({ vm.rescan() }, Modifier.align(Alignment.End).padding(top = 8.dp)) { Text(tr("Scan again")) }
        }
    }
}

/** Thin bar at the top of Home and the Library: Settings and Search on the left, Home / Playing / Library on the right. */
@Composable
fun TopNavBar(vm: MainViewModel) {
    val cs = MaterialTheme.colorScheme
    val st by vm.settings.collectAsStateWithLifecycle()
    Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 6.dp).height(44.dp).clip(CircleShape)
        .background(cs.surfaceContainer).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        BarIcon(Icons.Rounded.Settings, "Settings", false) { vm.open(Screen.Settings) }
        BarIcon(Icons.Rounded.Search, "Search", false) { vm.open(Screen.Search) }
        if (st.useAsLauncher) BarIcon(Icons.Rounded.Apps, "All apps", false) { vm.open(Screen.Apps) }
        Spacer(Modifier.weight(1f))
        BarIcon(Icons.Rounded.Home, "Home", vm.tab == Tab.HOME) { vm.selectTab(Tab.HOME) }
        BarIcon(Icons.Rounded.LibraryMusic, "Library", vm.tab == Tab.LIBRARY) { vm.selectTab(Tab.LIBRARY) }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun BarIcon(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val view = LocalView.current
    var showLabel by remember { mutableStateOf(false) }
    Box(Modifier.size(36.dp).clip(CircleShape).background(if (on) cs.primary else androidx.compose.ui.graphics.Color.Transparent)
        .combinedClickable(onClick = onClick, onLongClick = { view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); showLabel = true }),
        contentAlignment = Alignment.Center) {
        Icon(icon, tr(label), Modifier.size(20.dp), tint = if (on) cs.onPrimary else cs.onSurfaceVariant)
        if (showLabel) IconLabel(label, 36.dp) { showLabel = false }
    }
}

@Composable
private fun NavBar(vm: MainViewModel) {
    val cs = MaterialTheme.colorScheme
    val short = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 620
    Surface(shape = RoundedCornerShape(28.dp), color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth().height(if (short) 50.dp else 58.dp)) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            NavItem(Icons.Rounded.Home, "Home", vm.tab == Tab.HOME && vm.stack.isEmpty()) { vm.selectTab(Tab.HOME) }
            NavItem(Icons.Rounded.Album, "Playing", vm.tab == Tab.PLAYING && vm.stack.isEmpty()) { vm.selectTab(Tab.PLAYING) }
            NavItem(Icons.Rounded.LibraryMusic, "Library", vm.tab == Tab.LIBRARY && vm.stack.isEmpty()) { vm.selectTab(Tab.LIBRARY) }
        }
    }
}

@Composable
private fun NavItem(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.width(76.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.clip(CircleShape).background(if (on) cs.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
            .padding(horizontal = 16.dp, vertical = 3.dp)) {
            Icon(icon, label, Modifier.size(20.dp), tint = if (on) cs.primary else cs.onSurfaceVariant)
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (on) cs.primary else cs.onSurfaceVariant)
    }
}

/** Listen to a song without queuing it (Musicolet 4.2). Closing resumes what was playing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PreviewSheet(vm: MainViewModel, t: TrackEntity) {
    var pos by remember { mutableStateOf(0L) }
    var dur by remember { mutableStateOf(1L) }
    var playing by remember { mutableStateOf(true) }
    LaunchedEffect(t.key) {
        while (true) {
            vm.engine.previewPlayer()?.let { p -> pos = p.currentPosition; dur = p.duration.coerceAtLeast(1); playing = p.isPlaying }
            kotlinx.coroutines.delay(300)
        }
    }
    ModalBottomSheet(onDismissRequest = { vm.engine.stopPreview() }) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text("Preview", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(t.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(t.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            androidx.compose.material3.Slider(pos / dur.toFloat(), { f -> vm.engine.previewPlayer()?.seekTo((f * dur).toLong()) })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${formatTime(pos)} / ${formatTime(dur)}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                CircleIconButton(if (playing) androidx.compose.material.icons.Icons.Rounded.Pause else androidx.compose.material.icons.Icons.Rounded.PlayArrow, "Play/pause") {
                    vm.engine.previewPlayer()?.let { if (it.isPlaying) it.pause() else it.play() }
                }
                TextButton({ vm.engine.stopPreview(); vm.addToQueue(listOf(t)) }) { Text("Add to queue") }
                TextButton({ vm.engine.stopPreview() }) { Text("Close") }
            }
        }
    }
}

/** Bookmarks/notes for any song (from a list's ⋮ menu); tapping one plays the song from that point. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackBookmarksSheet(vm: MainViewModel, t: TrackEntity, onDismiss: () -> Unit) {
    val flow = remember(t.key) { vm.observeBookmarks(t.key) }
    val marks by flow.collectAsState(initial = emptyList())
    var text by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Text(t.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Bookmarks and notes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // Notes as files (Musicolet 6.12): share them, save them, or open a file made elsewhere
            val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u -> u?.let { vm.exportNotes(t, it) } }
            val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> u?.let { vm.importNotes(t, it) } }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton({ vm.shareNotes(t) }) { Text("Share") }
                TextButton({ save.launch(t.path.substringAfterLast('/').substringBeforeLast('.') + ".notes.json") }) { Text("Save file") }
                TextButton({ open.launch(arrayOf("*/*")) }) { Text("Open file") }
            }
            val playingThis = vm.engine.state.value.track?.key == t.key
            if (playingThis) Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(text, { text = it }, Modifier.weight(1f), placeholder = { Text("Note at current position") }, singleLine = true)
                IconButton({ vm.addBookmarkFor(t.key, vm.engine.player.currentPosition, text); text = "" }) { Icon(Icons.Rounded.Bookmark, "Add") }
            }
            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                items(marks, key = { it.id }) { b ->
                    Row(Modifier.fillMaxWidth().clickable {
                        if (!playingThis) vm.play(t.title, listOf(t), 0)
                        vm.engine.seekTo(b.positionMs); onDismiss()
                    }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(formatTime(b.positionMs), Modifier.width(64.dp), color = MaterialTheme.colorScheme.primary)
                        Text(b.text, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        IconButton({ vm.deleteBookmark(b.id) }) { Icon(Icons.Rounded.Delete, "Delete") }
                    }
                }
            }
            if (marks.isEmpty()) Text(if (playingThis) "No bookmarks yet." else "No bookmarks yet. Play the song to add one.",
                Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
