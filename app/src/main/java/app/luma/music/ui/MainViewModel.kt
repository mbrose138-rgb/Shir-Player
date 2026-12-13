package app.luma.music.ui

import app.luma.music.data.TapAction
import app.luma.music.data.FfRwButtons
import app.luma.music.policy.PlayCountMode
import app.luma.music.data.TrackKeys
import app.luma.music.R
import app.luma.music.MainActivity
import app.luma.music.data.StartTab
import app.luma.music.data.AutoBackup
import app.luma.music.work.AutoBackupWorker
import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import app.luma.music.LockScreenActivity
import android.content.Intent
import app.luma.music.data.db.playsIn
import androidx.lifecycle.viewModelScope
import app.luma.music.LumaApp
import app.luma.music.backup.MusicoletImporter
import app.luma.music.data.AppSettings
import app.luma.music.data.SongSort
import app.luma.music.data.ScanResult
import app.luma.music.data.db.BookmarkEntity
import app.luma.music.data.db.PlaylistEntity
import app.luma.music.data.db.QueueEntity
import app.luma.music.data.db.TrackEntity
import app.luma.music.data.db.TrackRow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class Tab { HOME, PLAYING, LIBRARY }

enum class ListKind { ALBUM, ARTIST, ALBUM_ARTIST, GENRE, COMPOSER, YEAR, FOLDER, PLAYLIST, FAVOURITES, MOST_PLAYED, RECENTLY_PLAYED, RECENTLY_ADDED, NEVER_PLAYED }

sealed interface Screen {
    data class Detail(val kind: ListKind, val id: String, val title: String) : Screen
    data object Settings : Screen
    data class SettingsPage(val id: String) : Screen
    /** Full-page single-choice picker; contents come from [MainViewModel.choice]. */
    data object Choice : Screen
    data object TagEditor : Screen
    data class LyricsEditor(val key: String) : Screen
    data object Help : Screen
    data object Import : Screen
    data object Equalizer : Screen
    data object Search : Screen
    data object Stats : Screen
    data object Apps : Screen
    data object EditHome : Screen
    data object YearReview : Screen
    /** A folder opened from the folder tree. */
    data class FolderTree(val path: String, val name: String) : Screen
}

enum class StatPeriod { TODAY, WEEK, MONTH, YEAR, ALL }


@OptIn(ExperimentalCoroutinesApi::class)
/** Just which song and whether it plays: changes rarely, unlike the position (ticks twice a second). */
data class NowBrief(val key: String? = null, val isPlaying: Boolean = false)

/** Something the Undo bar can take back. */
class UndoItem(val text: String, val run: () -> Unit)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    internal val c = (app as LumaApp).container
    val engine = c.engine
    private val started = SharingStarted.WhileSubscribed(5_000)
    /** Lists and the root watch this instead of the full player state, so they don't redraw on every position tick. */
    val nowBrief: StateFlow<NowBrief> by lazy {
        engine.state.map { NowBrief(it.track?.key, it.isPlaying) }.distinctUntilChanged()
            .stateIn(viewModelScope, SharingStarted.Eagerly, NowBrief())
    }

    val settings: StateFlow<AppSettings> = c.settings.flow.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    init {
        viewModelScope.launch { c.settings.flow.collect { configure(it) } }
    }
    val library: StateFlow<List<TrackRow>> = c.db.tracks().observeLibrary().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    // ---- Worked out once per library/settings change on a background thread and shared, so Home and the
    // Library tabs don't redo it every time you swipe to them (that was the slow tab swiping).
    private fun <K> settingsKey(f: (AppSettings) -> K) = settings.map(f).distinctUntilChanged()
    val homeData: StateFlow<HomeData> = combine(library, settingsKey { listOf(it.shelfSize, it.albumOfDaySource, it.forgottenMonths, it.audiobookMinutes) }) { rows, _ ->
        buildHomeData(rows, settings.value)
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, HomeData())
    val songsSorted: StateFlow<List<TrackRow>> = combine(library, settingsKey { listOf(it.songSort, it.songSortReverse, it.ignoreArticlesInSort) }) { rows, _ ->
        sortSongs(rows)
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val albumsSorted: StateFlow<List<AlbumInfo>> = combine(library, settingsKey { listOf(it.albumSort, it.albumSortReverse, it.groupAlbumsByAlbumArtist) }) { rows, _ ->
        val st = settings.value; sortAlbums(albumsOf(rows), st.albumSort, st.albumSortReverse)
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val artistsSorted: StateFlow<List<ArtistInfo>> = combine(library, settingsKey { listOf(it.artistSort, it.artistSortReverse, it.artistSeparators) }) { rows, _ ->
        val st = settings.value; sortArtists(artistsOf(rows), st.artistSort, st.artistSortReverse)
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        // Older versions saved "every section on": hide Pinned, Recently added and Never played once, like a new install
        viewModelScope.launch {
            val s0 = c.settings.flow.first()
            if (!s0.homeDefaultsApplied) updateSettings { it.copy(homeHidden = it.homeHidden + setOf("pinned", "recent", "never"), homeDefaultsApplied = true) }
            // Positions are remembered for every song now (the old default only kept songs longer than 10 minutes)
            // 0.5: remembering positions is off unless switched on in developer mode (once, for settings from older versions)
            if (!s0.resumeOffApplied) updateSettings { it.copy(resume = it.resume.copy(enabled = false), resumeAllApplied = true, resumeOffApplied = true) }
            // 0.5: the Album artists tab is hidden by default (Settings → Look → Library tabs brings it back)
            if (!s0.albumArtistTabDefaultApplied) updateSettings { it.copy(hiddenLibraryTabs = it.hiddenLibraryTabs + "Album artists", albumArtistTabDefaultApplied = true) }
            // 0.6 (once): developer mode starts off; tapping a song plays the list from it (its setting was removed);
            // a play counts after 50% of a song; skip buttons only on long songs; Android's own speed engine
            if (!s0.v06DefaultsApplied) updateSettings { it.copy(
                developerMode = false,
                tapAction = TapAction.PLAY_ALL_FROM_HERE,
                playCount = it.playCount.copy(mode = PlayCountMode.PERCENT, percent = 50),
                ffRwButtons = if (it.ffRwButtons == FfRwButtons.ALWAYS) FfRwButtons.LONG_AUDIO_ONLY else it.ffRwButtons,
                speedEngine = 1, hqSpeed = false,
                v06DefaultsApplied = true) }
            // 0.6.4 (once): keep 10 queues
            if (!s0.queues10Applied) updateSettings { it.copy(maxQueues = 10, queues10Applied = true) }
        }
        // Folder artwork lookup: which folder each album lives in
        viewModelScope.launch { library.collect { rows -> FolderArt.folders = rows.associate { it.track.albumId to it.track.folder } } }
        viewModelScope.launch { settings.collect { FolderArt.enabled = it.folderArtwork } }
    }

    val playlists: StateFlow<List<PlaylistEntity>> = c.db.playlists().observePlaylists().stateIn(viewModelScope, started, emptyList())
    val playlistCounts: StateFlow<Map<Long, Int>> = c.db.playlists().observeCounts()
        .map { l -> l.associate { it.playlistId to it.n } }.stateIn(viewModelScope, started, emptyMap())
    val queues: StateFlow<List<QueueEntity>> = c.db.queues().observeQueues().stateIn(viewModelScope, started, emptyList())
    val devices = c.db.misc().observeDevices().stateIn(viewModelScope, started, emptyList())

    val bookmarks: StateFlow<List<BookmarkEntity>> = engine.state.map { it.track?.key }
        .flatMapLatest { k -> if (k == null) flowOf(emptyList()) else c.db.misc().observeBookmarks(k) }
        .stateIn(viewModelScope, started, emptyList())

    // ---------- navigation (simple back stack; tabs at the root) ----------
    var tab by mutableStateOf(Tab.HOME)
    val stack = mutableStateListOf<Screen>()
    /**
     * The full player slides up over whatever page you're on, and that page stays exactly as it was underneath.
     * Closing it shows that same page again (instantly, nothing has to be rebuilt).
     */
    var playerShown by mutableStateOf(false)
    /** The player was closed by swiping it down: it has already followed the finger, so it just disappears. */
    var playerClosedBySwipe by mutableStateOf(false)
    var playerOpen: Boolean
        get() = playerShown
        set(v) {
            if (v) { playerClosedBySwipe = false; playerShown = true }
            else if (playerShown) { playerShown = false; showQueues = false; openedQueueId = null }
        }
    /** Tabs visited, so Back can return to the previous one (Musicolet 5.6). */
    private val tabHistory = ArrayList<Tab>()
    fun selectTab(t: Tab) {
        if (t != tab && t != Tab.PLAYING) { tabHistory.remove(t); tabHistory.add(tab); if (tabHistory.size > 10) tabHistory.removeAt(0) }
        if (t == Tab.PLAYING) playerOpen = true else { playerOpen = false; if (t != tab) ScrollMemory.newEpoch(); tab = t; stack.clear() }; selection.clear()
        val st = when (t) { Tab.HOME -> StartTab.HOME; Tab.PLAYING -> StartTab.PLAYING; Tab.LIBRARY -> StartTab.LIBRARY }
        if (settings.value.lastTab != st) updateSettings { it.copy(lastTab = st) }
    }
    fun open(s: Screen) { playerOpen = false; ScrollMemory.dropFrom(stack.size + 1); stack.add(s) }
    /** Night Home stays away until this time after a tap. */
    var nightDismissedUntil by mutableStateOf(0L)
    /** Battery saver Home is active (low battery, not charging). */
    var lowPower by mutableStateOf(false)

    fun togglePin(p: Pin) = updateSettings { s ->
        val has = s.pinned.any { Pin.decode(it)?.let { x -> x.kind == p.kind && x.id == p.id } == true }
        if (has) s.copy(pinned = s.pinned.filterNot { Pin.decode(it)?.let { x -> x.kind == p.kind && x.id == p.id } == true })
        else s.copy(pinned = s.pinned + p.encode())
    }

    /** Songs of a playlist, read straight away (for Home long-press menus). */
    fun playlistTracksNow(id: Long, rows: List<TrackRow>): List<TrackEntity> {
        val keys = kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) { c.db.playlists().items(id) }.map { it.trackKey }
        val byKey = rows.associateBy { it.track.key }
        return keys.mapNotNull { byKey[it]?.track }
    }

    /** Plays the chosen start-up playlist once per phone boot (launcher mode). */
    fun playStartupPlaylistIfDue(s: AppSettings) = viewModelScope.launch {
        if (!s.useAsLauncher || s.startupPlaylistId <= 0) return@launch
        val boot = System.currentTimeMillis() - android.os.SystemClock.elapsedRealtime()
        val prefs = getApplication<Application>().getSharedPreferences("startup", android.content.Context.MODE_PRIVATE)
        if (kotlin.math.abs(prefs.getLong("boot", 0) - boot) < 60_000) return@launch // already done this boot
        prefs.edit().putLong("boot", boot).apply()
        playPlaylist(s.startupPlaylistId)
    }

    /** Plays a saved playlist from the start (start-up playlist, device playlists). */
    fun playPlaylist(id: Long) = viewModelScope.launch {
        val rows = library.first { it.isNotEmpty() }
        val keys = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { c.db.playlists().items(id) }.map { it.trackKey }
        val byKey = rows.associateBy { it.track.key }
        val list = keys.mapNotNull { byKey[it]?.track }
        if (list.isNotEmpty()) play(playlists.value.firstOrNull { it.id == id }?.name ?: "Playlist", list, 0)
    }

    /** Home button pressed while Shir Player is the launcher: close everything and show Your Mix. */
    fun goHome() { selection.clear(); stack.clear(); playerOpen = false; tab = Tab.HOME }
    fun back(): Boolean = when {
        selection.isNotEmpty() -> { selection.clear(); true }
        playerShown && showQueues -> { showQueues = false; true }
        playerShown -> { playerOpen = false; true }
        stack.isNotEmpty() -> { stack.removeAt(stack.lastIndex); true }
        settings.value.backReturnsToPreviousTab && tabHistory.isNotEmpty() -> {
            val prev = tabHistory.removeAt(tabHistory.lastIndex)
            if (prev == Tab.PLAYING) playerOpen = true else tab = prev
            true
        }
        tab != Tab.HOME -> { tab = Tab.HOME; true }
        else -> false
    }

    /** Inside the Playing tab: false = player, true = queues view. */
    var showQueues by mutableStateOf(false)

    var statPeriod by mutableStateOf(StatPeriod.WEEK)
    /** Listening time recorded by this app (ms) since the start of the selected period. */
    suspend fun listenedSince(since: Long): Long = c.db.stats().eventsSince(since).sumOf { it.listenedMs }
    suspend fun eventsSince(since: Long) = c.db.stats().eventsSince(since)

    // ---------- library UI state ----------
    private var libraryPageState by mutableStateOf(0)
    /** The open Library tab; switching to another one starts the lists from the top. */
    var libraryPage: Int
        get() = libraryPageState
        set(v) { if (v != libraryPageState) ScrollMemory.newEpoch(); libraryPageState = v }
    val selection = mutableStateListOf<String>()
    /** Albums/artists picked in multi-select ("ALBUM|key"); their songs are in [selection]. */
    val selectedGroups = mutableStateListOf<String>()
    fun groupSelected(kind: ListKind, id: String) = "${kind.name}|$id" in selectedGroups
    fun toggleGroup(kind: ListKind, id: String) {
        val tag = "${kind.name}|$id"
        val keys = tracksFor(kind, id, library.value).map { it.track.key }
        if (tag in selectedGroups) { selectedGroups.remove(tag); val gone = keys.toHashSet(); selection.removeAll { it in gone } }
        else { selectedGroups.add(tag); val have = selection.toHashSet(); keys.forEach { if (have.add(it)) selection.add(it) } }
    }
    var scanning by mutableStateOf(false)
    var lastScan by mutableStateOf<ScanResult?>(null)

    // ---------- welcome screens (first open) ----------
    /** Shown on a fresh install until finished or skipped. Set by MainActivity once the real settings are read. */
    var showWelcome by mutableStateOf(false)
    var welcomeStep by mutableStateOf(0)
    /** Music access (READ_MEDIA_AUDIO / storage) is allowed. */
    var musicAccess by mutableStateOf(false)
    /** Asks Android for music access (set by MainActivity). */
    var askMusicAccess: () -> Unit = {}
    /** Folders unticked on the welcome screen: left out of the library. */
    val welcomeOff = androidx.compose.runtime.mutableStateListOf<String>()
    fun finishWelcome() {
        val off = welcomeOff.toList()
        showWelcome = false
        viewModelScope.launch {
            c.settings.update { it.copy(onboardingDone = true, excludedFolders = it.excludedFolders + off) }
            if (off.isNotEmpty()) {
                // The first scan may still be running: wait for it, then scan again without the unticked folders
                while (scanning) kotlinx.coroutines.delay(200)
                rescan(show = false, full = true)
            }
        }
    }
    var message by mutableStateOf<String?>(null)
    var undo by mutableStateOf<UndoItem?>(null)
    fun offerUndo(text: String, run: () -> Unit) { undo = UndoItem(text, run) }
    private var trashed: List<TrackEntity> = emptyList()
    private var restoring = false
    /** Called when the system's move-to-bin / restore dialog finishes with OK. */
    fun afterTrashRequest() {
        if (restoring) { restoring = false; message = "Restored"; return }
        val t = trashed
        if (t.isEmpty()) { message = "Done"; return }
        offerUndo(if (t.size == 1) "Moved \"${t.first().title}\" to bin" else "Moved ${t.size} files to bin") { restoreTrashed(t) }
    }
    private fun restoreTrashed(t: List<TrackEntity>) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) return
        restoring = true
        deleteRequest = android.provider.MediaStore.createTrashRequest(getApplication<Application>().contentResolver, t.map { Uri.parse(it.uri) }, false).intentSender
    }

    /** Opens Shir Player's lock screen now so it can be checked (settings → Interface). */
    fun testLockScreen() {
        getApplication<Application>().startActivity(Intent(getApplication<Application>(), LockScreenActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun updateSettings(f: (AppSettings) -> AppSettings) = viewModelScope.launch { c.settings.update(f) }

    /** Files looked at / total during a scan, for the scanning page. */
    var scanProgress by mutableStateOf(0 to 0)
    /** The "Scanning library" page is open. */
    var showScanSheet by mutableStateOf(false)

    /**
     * Scans the library. Pressing Scan again while a scan is running doesn't restart it: it just reopens the
     * scanning page showing how far it has got. [show] = false for the quiet scan when the app opens.
     * Scans you ask for read everything; the quiet ones only pick up new, changed and removed files.
     */
    fun rescan(force: Boolean = false, show: Boolean = true, full: Boolean = show || force) {
        // No music access yet (e.g. the welcome screens were skipped): ask for it first
        if (!musicAccess) { askMusicAccess(); return }
        if (show) showScanSheet = true
        if (scanning) return
        viewModelScope.launch {
            scanning = true; scanProgress = 0 to 0
            if (force) c.scanner.forceRefresh()
            // Read settings fresh: at launch the cached StateFlow may still hold defaults (excluded folders etc.)
            try { lastScan = c.scanner.scan(c.settings.flow.first(), full) { done, total -> scanProgress = done to total } }
            catch (e: SecurityException) { message = "Storage permission needed to scan music" }
            scanning = false
        }
    }

    // ---------- list resolution ----------
    fun tracksFor(kind: ListKind, id: String, rows: List<TrackRow>): List<TrackRow> = when (kind) {
        ListKind.ALBUM -> rows.filter { albumKey(it.track) == id }.sortedWith(compareBy({ it.track.discNo }, { it.track.trackNo }, { it.track.title.lowercase() }))
        ListKind.ARTIST -> rows.filter { splitArtists(it.track.artist).contains(id) }.sortedBy { it.track.title.lowercase() }
        ListKind.ALBUM_ARTIST -> rows.filter { it.track.albumArtist.ifEmpty { it.track.artist } == id }.sortedWith(compareBy({ it.track.album.lowercase() }, { it.track.trackNo }))
        ListKind.GENRE -> rows.filter { it.track.genre == id }.sortedBy { it.track.title.lowercase() }
        ListKind.COMPOSER -> rows.filter { it.track.composer == id }.sortedBy { it.track.title.lowercase() }
        ListKind.YEAR -> rows.filter { it.track.year.toString() == id }.sortedBy { it.track.title.lowercase() }
        ListKind.FOLDER -> rows.filter { it.track.folder == id }.sortedBy { it.track.path.substringAfterLast('/').lowercase() }
        ListKind.FAVOURITES -> rows.filter { it.favourite == true }
        ListKind.MOST_PLAYED -> { val per = settings.value.mostPlayedPeriod; rows.filter { it.playsIn(per) > 0 }.sortedByDescending { it.playsIn(per) }.take(100) }
        ListKind.RECENTLY_PLAYED -> { val since = System.currentTimeMillis() - settings.value.recentlyPlayedDays * 86_400_000L
            rows.filter { (it.lastPlayedAt ?: 0) > since }.sortedByDescending { it.lastPlayedAt } }
        ListKind.RECENTLY_ADDED -> { val since = System.currentTimeMillis() - settings.value.recentlyAddedDays * 86_400_000L
            rows.filter { it.track.dateAdded > since }.sortedByDescending { it.track.dateAdded } }
        ListKind.NEVER_PLAYED -> rows.filter { (it.playsTotal ?: 0) == 0 }.sortedBy { it.track.title.lowercase() }
        ListKind.PLAYLIST -> emptyList() // resolved from playlist items, see playlistTracks
    }

    fun playlistItems(id: Long) = c.db.playlists().observeItems(id)

    fun sortSongs(rows: List<TrackRow>): List<TrackRow> {
        val st = settings.value
        val s = when (st.songSort) {
            SongSort.TITLE -> rows.sortedBy { sortKey(it.track.title) }
            SongSort.ARTIST -> rows.sortedWith(compareBy({ sortKey(it.track.artist) }, { sortKey(it.track.title) }))
            SongSort.ALBUM -> rows.sortedWith(compareBy({ sortKey(it.track.album) }, { it.track.discNo }, { it.track.trackNo }))
            SongSort.DATE_ADDED -> rows.sortedByDescending { it.track.dateAdded }
            SongSort.DATE_MODIFIED -> rows.sortedByDescending { it.track.dateModified }
            SongSort.DURATION -> rows.sortedByDescending { it.track.durationMs }
            SongSort.MOST_PLAYED -> { val per = settings.value.mostPlayedPeriod; rows.sortedByDescending { it.playsIn(per) } }
            SongSort.LAST_PLAYED -> rows.sortedByDescending { it.lastPlayedAt ?: 0 }
            SongSort.LEAST_PLAYED -> rows.sortedWith(compareBy<TrackRow> { it.playsTotal ?: 0 }.thenBy { sortKey(it.track.title) })
            SongSort.FOLDER_PATH -> rows.sortedWith(compareBy<TrackRow> { it.track.folder.lowercase() }.thenBy { it.track.path.substringAfterLast('/').lowercase() })
            SongSort.FILE_NAME -> rows.sortedBy { it.track.path.substringAfterLast('/').lowercase() }
            SongSort.YEAR -> rows.sortedWith(compareByDescending<TrackRow> { it.track.year }.thenBy { sortKey(it.track.album) })
        }
        return if (st.songSortReverse) s.reversed() else s
    }

    // ---------- playback actions ----------
    /** Tap on a song inside a list named [source]: that list becomes (or returns to) its own queue. */
    fun play(source: String, list: List<TrackEntity>, index: Int) = engine.playFrom(source, list, index)
    fun shuffle(source: String, list: List<TrackEntity>) = engine.playFrom(source, list, 0, shuffle = true)
    /** Shuffle every song (used by the empty-screen buttons). */
    fun shuffleAll() {
        val all = library.value.map { it.track }
        if (all.isEmpty()) { message = "No songs yet: scan for music first"; return }
        shuffle("All songs", musicOnly(all))
    }
    /** Audiobook mode: drops files longer than the set length (used by Shuffle all and mood shuffles). */
    fun musicOnly(list: List<TrackEntity>): List<TrackEntity> {
        val m = settings.value.audiobookMinutes
        return if (m <= 0) list else list.filter { it.durationMs < m * 60_000L }.ifEmpty { list }
    }
    fun playNext(list: List<TrackEntity>) { engine.playNext(list); message = "${list.size} to play next" }
    fun addToQueue(list: List<TrackEntity>) { engine.addToQueue(list); message = "${list.size} added to queue" }
    fun removeFromQueueUndoable(i: Int) {
        val (t, at) = engine.removeFromQueue(i) ?: return
        offerUndo("Removed \"${t.title}\" from queue") { engine.restoreToQueue(t, at) }
    }
    fun switchQueue(id: Long) = viewModelScope.launch { engine.switchQueue(id) }

    // ---------- Queues page ----------
    /** The queue whose songs are shown on the Queues page (null = the one playing). Opening one never starts it. */
    var openedQueueId by mutableStateOf<Long?>(null)
    /** Songs of a queue that isn't playing, read from storage. */
    suspend fun queueKeysOf(id: Long): List<String> = c.repo.queueKeys(id)
    /** Closes (deletes) a queue, with Undo. */
    fun closeQueue(q: QueueEntity) = viewModelScope.launch {
        if (openedQueueId == q.id) openedQueueId = null
        // The last queue can't go: it's just emptied
        if (queues.value.size <= 1) { engine.deleteQueue(q.id); return@launch }
        val items = c.db.queues().items(q.id)
        engine.deleteQueue(q.id)
        offerUndo("Queue \"${q.name}\" closed") { viewModelScope.launch {
            c.db.queues().insertQueue(q); if (items.isNotEmpty()) c.db.queues().insertItems(items)
        } }
    }

    fun toggleFavourite(keys: List<String>, fav: Boolean) = viewModelScope.launch { c.repo.setFavourite(keys, fav) }
    fun hide(keys: List<String>) = viewModelScope.launch {
        c.db.tracks().setHidden(keys, true)
        offerUndo("${keys.size} hidden from library") { viewModelScope.launch { c.db.tracks().setHidden(keys, false) } }
    }
    fun resetCounts(keys: List<String>) = viewModelScope.launch {
        val before = keys.mapNotNull { c.db.stats().get(it) }
        c.db.stats().resetCounts(keys)
        offerUndo(if (keys.size == 1) "Play count reset" else "Play counts reset for ${keys.size} songs") { viewModelScope.launch { c.db.stats().upsertAll(before) } }
    }

    fun createPlaylist(name: String, tracks: List<TrackEntity>) = viewModelScope.launch {
        c.repo.createPlaylist(name, tracks); message = "Playlist \"$name\" created"
    }
    fun addToPlaylist(id: Long, tracks: List<TrackEntity>) = viewModelScope.launch {
        val n = c.repo.addToPlaylist(id, tracks, skipDuplicates = settings.value.skipDuplicatesInPlaylists); message = if (n == 0) "Already in playlist" else "$n added"
    }
    suspend fun playlistMembership(keys: List<String>): Map<Long, Int> =
        keys.chunked(500).flatMap { c.db.playlists().membership(it) }.groupBy { it.playlistId }.mapValues { (_, l) -> l.sumOf { it.n } }

    fun applyPlaylistChanges(tracks: List<TrackEntity>, add: Set<Long>, remove: Set<Long>) = viewModelScope.launch {
        var added = 0
        add.forEach { added += c.repo.addToPlaylist(it, tracks, skipDuplicates = true) }
        remove.forEach { id ->
            tracks.map { it.key }.chunked(500).forEach { c.db.playlists().removeKeys(id, it) }
            c.repo.setPlaylistOrder(id, c.db.playlists().items(id)) // close the gaps in ordinals
        }
        message = listOfNotNull(
            if (add.isNotEmpty()) "Added to ${add.size} playlist${if (add.size > 1) "s" else ""}" else null,
            if (remove.isNotEmpty()) "removed from ${remove.size}" else null,
        ).joinToString(", ").replaceFirstChar { it.uppercase() }
    }

    fun renamePlaylist(id: Long, name: String) = viewModelScope.launch { c.db.playlists().rename(id, name, System.currentTimeMillis()) }
    fun deletePlaylist(id: Long) = viewModelScope.launch {
        val p = c.db.playlists().all().firstOrNull { it.id == id }
        val items = c.db.playlists().items(id)
        c.db.playlists().delete(id); c.db.playlists().clearItems(id)
        // Undo puts it back with the same id, so Home pins and the start-up playlist still point at it
        if (p != null) offerUndo("Playlist \"${p.name}\" deleted") { viewModelScope.launch {
            c.db.playlists().insert(p); if (items.isNotEmpty()) c.db.playlists().insertItems(items)
        } }
    }
    fun removeFromPlaylist(id: Long, ordinal: Int) = viewModelScope.launch {
        val items = c.db.playlists().items(id).filter { it.ordinal != ordinal }
        c.repo.setPlaylistOrder(id, items)
    }
    fun movePlaylistItem(id: Long, from: Int, to: Int) = viewModelScope.launch {
        val items = c.db.playlists().items(id).toMutableList()
        if (from in items.indices && to in items.indices) { items.add(to, items.removeAt(from)); c.repo.setPlaylistOrder(id, items) }
    }
    fun queueToPlaylist(name: String) = viewModelScope.launch {
        val tracks = engine.queueKeys.value.mapNotNull { engine.trackFor(it) }
        c.repo.createPlaylist(name, tracks); message = "Saved queue as \"$name\""
    }

    fun addBookmark(text: String) = viewModelScope.launch {
        val s = engine.state.value
        val key = s.track?.key ?: return@launch
        c.repo.addBookmark(key, engine.player.currentPosition, text.ifBlank { formatTime(engine.player.currentPosition) })
    }
    fun deleteBookmark(id: Long) = viewModelScope.launch { c.db.misc().deleteBookmark(id) }

    /** Bumped whenever lyrics or their source change, so open lyric views reload. */
    var lyricsVersion by mutableStateOf(0)
    /** A point for A-B repeat (set from the repeat menu). */
    var abStart = 0L

    // ---------- full-page choice picker ----------
    class ChoiceSpec(val title: String, val options: List<String>, val selected: Int, val descriptions: List<String?> = emptyList(), val onPick: (Int) -> Unit)
    var choice by mutableStateOf<ChoiceSpec?>(null)
    fun pick(spec: ChoiceSpec) { choice = spec; open(Screen.Choice) }

    // ---------- tag editor target ----------
    var tagEditKeys by mutableStateOf<List<String>>(emptyList())
    fun editTags(keys: List<String>) { tagEditKeys = keys; open(Screen.TagEditor) }

    // ---------- per-song dialogs & system actions (rendered by LumaRoot) ----------
    var bookmarksFor by mutableStateOf<TrackEntity?>(null)
    var infoFor by mutableStateOf<TrackRow?>(null)
    var renaming by mutableStateOf<TrackEntity?>(null)
    var deleteRequest by mutableStateOf<android.content.IntentSender?>(null)
    var confirmDelete by mutableStateOf<List<TrackEntity>?>(null)

    fun observeBookmarks(key: String) = c.db.misc().observeBookmarks(key)
    fun addBookmarkFor(key: String, pos: Long, text: String) = viewModelScope.launch { c.repo.addBookmark(key, pos, text.ifBlank { formatTime(pos) }) }

    /** Android 11+: system confirmation dialog deletes the files; older: direct delete. */
    fun deleteFiles(tracks: List<TrackEntity>) {
        val app = getApplication<Application>()
        val uris = tracks.map { Uri.parse(it.uri) }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            trashed = tracks; restoring = false
            deleteRequest = android.provider.MediaStore.createTrashRequest(app.contentResolver, uris, true).intentSender
        } else viewModelScope.launch {
            var n = 0
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                uris.forEach { u -> try { n += app.contentResolver.delete(u, null, null) } catch (_: SecurityException) {} }
            }
            message = "Deleted $n files"; rescan()
        }
    }

    /** Needs "Modify system settings" permission; opens that screen first if missing. */
    fun setRingtone(t: TrackEntity) {
        val app = getApplication<Application>()
        if (!android.provider.Settings.System.canWrite(app)) {
            app.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${app.packageName}"))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            message = "Allow \"Modify system settings\", then try again"
            return
        }
        android.media.RingtoneManager.setActualDefaultRingtoneUri(app, android.media.RingtoneManager.TYPE_RINGTONE, Uri.parse(t.uri))
        message = "\"${t.title}\" set as ringtone"
    }

    /** Pinned launcher shortcut that plays this song. */
    fun createShortcut(t: TrackEntity) {
        val app = getApplication<Application>()
        val intent = android.content.Intent(app, MainActivity::class.java)
            .setAction(MainActivity.ACTION_PLAY_KEY).putExtra("key", t.key)
        val info = androidx.core.content.pm.ShortcutInfoCompat.Builder(app, "song_" + t.key.hashCode())
            .setShortLabel(t.title.take(24)).setIntent(intent)
            .setIcon(androidx.core.graphics.drawable.IconCompat.createWithResource(app, R.mipmap.ic_launcher))
            .build()
        if (!androidx.core.content.pm.ShortcutManagerCompat.requestPinShortcut(app, info, null)) message = "Launcher doesn't support shortcuts"
    }

    /**
     * A file opened from another app (file manager, chat, browser download). If it's in the library
     * the real track is used so stats/resume apply; otherwise a temporary entry is made. It opens in
     * the preview sheet, which can add it to the queue (Musicolet 4.2 / 5.1 "play from other apps").
     */
    fun openExternal(uri: Uri) = viewModelScope.launch {
        val app = getApplication<Application>()
        val path = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { resolvePath(app, uri) }
        val known = path?.let { c.db.tracks().byKey(TrackKeys.fromPath(it)) }
        if (known != null && known.present) { engine.startPreview(known); return@launch }
        val name = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { app.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull()
        } ?: uri.lastPathSegment ?: "Audio file"
        val temp = TrackEntity(key = "ext:" + uri.toString(), mediaId = -1, uri = uri.toString(), path = path ?: "", folder = "",
            title = name.substringBeforeLast('.'), artist = "", album = "", albumArtist = "", genre = "", composer = "", year = 0,
            durationMs = 0, trackNo = 0, discNo = 0, albumId = -1, mimeType = app.contentResolver.getType(uri) ?: "audio/*",
            sizeBytes = 0, dateAdded = 0, dateModified = 0)
        engine.startPreview(temp)
    }

    private fun resolvePath(app: Application, uri: Uri): String? = when (uri.scheme) {
        "file" -> uri.path
        "content" -> runCatching {
            app.contentResolver.query(uri, arrayOf(android.provider.MediaStore.MediaColumns.DATA), null, null, null)?.use { cur ->
                if (cur.moveToFirst()) cur.getString(0) else null
            }
        }.getOrNull()
        else -> null
    }

    /** From a pinned or static launcher shortcut (Musicolet 4.4 / 5.0). */
    fun openShortcut(kind: String, id: String) {
        when (kind) {
            "SHUFFLE_ALL" -> viewModelScope.launch {
                val all = (kotlinx.coroutines.withTimeoutOrNull(4000) { library.first { it.isNotEmpty() } } ?: library.value).map { it.track }
                if (all.isNotEmpty()) { shuffle("All songs", all); selectTab(Tab.PLAYING) }
            }
            "SEARCH" -> open(Screen.Search)
            "PLAYING" -> selectTab(Tab.PLAYING)
            else -> runCatching { ListKind.valueOf(kind) }.getOrNull()?.let { k ->
                selectTab(Tab.LIBRARY)
                open(Screen.Detail(k, id, shortcutTitle(k, id)))
            }
        }
    }

    private fun shortcutTitle(k: ListKind, id: String) = when (k) {
        ListKind.FAVOURITES -> "Favourites"; ListKind.MOST_PLAYED -> "Most played"; ListKind.RECENTLY_PLAYED -> "Recently played"
        ListKind.RECENTLY_ADDED -> "Recently added"; ListKind.NEVER_PLAYED -> "Never played"
        ListKind.FOLDER -> id.trimEnd('/').substringAfterLast('/').ifEmpty { id }
        ListKind.ALBUM -> id.substringBefore('\u0000').ifEmpty { "Unknown album" }
        ListKind.PLAYLIST -> playlistNames[id] ?: "Playlist"
        else -> id.ifEmpty { "Unknown" }
    }
    @Volatile private var playlistNames: Map<String, String> = emptyMap()

    /** Pin an album / artist / playlist / folder to the home screen. */
    fun pinShortcut(kind: ListKind, id: String, title: String) {
        val app = getApplication<Application>()
        if (kind == ListKind.PLAYLIST) playlistNames = playlistNames + (id to title)
        val intent = android.content.Intent(app, MainActivity::class.java)
            .setAction(MainActivity.ACTION_OPEN).putExtra("kind", kind.name).putExtra("id", id)
        val info = androidx.core.content.pm.ShortcutInfoCompat.Builder(app, "${kind.name}_${id.hashCode()}")
            .setShortLabel(title.ifEmpty { "Shir Player" }.take(24)).setLongLabel(title.ifEmpty { "Shir Player" }).setIntent(intent)
            .setIcon(androidx.core.graphics.drawable.IconCompat.createWithResource(app, R.mipmap.ic_launcher))
            .build()
        if (!androidx.core.content.pm.ShortcutManagerCompat.requestPinShortcut(app, info, null)) message = "Launcher doesn't support shortcuts"
    }

    fun playKey(key: String) = viewModelScope.launch {
        val t = c.db.tracks().byKey(key) ?: return@launch
        engine.playFrom("Shortcut", listOf(t), 0)
    }

    // ---------- confirmations ----------
    class Confirm(val title: String, val run: () -> Unit)
    var confirmDialog by mutableStateOf<Confirm?>(null)
    fun confirm(title: String, run: () -> Unit) { confirmDialog = Confirm(title, run) }

    val hiddenSongs = c.db.tracks().observeHidden().stateIn(viewModelScope, started, emptyList())

    /** null = re-read the current setting (after picking a folder). */
    fun scheduleAutoBackup(mode: AutoBackup?) = viewModelScope.launch {
        AutoBackupWorker.schedule(getApplication(), mode ?: c.settings.flow.first().autoBackup)
    }

    fun scheduleAutoExport(on: Boolean) = app.luma.music.work.AutoExportWorker.schedule(getApplication(), on)

    // ---------- ReplayGain calculation ----------
    var rgProgress by mutableStateOf<String?>(null)
    private var rgJob: kotlinx.coroutines.Job? = null
    /** Analyses songs that have no ReplayGain yet (tags or earlier calculation), album by album. */
    fun calculateReplayGain() {
        if (rgJob?.isActive == true) { rgJob?.cancel(); rgProgress = null; message = "ReplayGain calculation stopped"; return }
        rgJob = viewModelScope.launch {
            val all = library.value.map { it.track }
            val known = all.map { it.key }.chunked(500).flatMap { c.db.extras().extrasFor(it) }.filter { !it.rgTrackDb.isNaN() }.map { it.key }.toSet()
            val todo = all.filter { it.key !in known }.groupBy { albumKey(it) }
            var done = 0; val total = todo.values.sumOf { it.size }
            for ((_, songs) in todo) {
                val results = songs.mapNotNull { t ->
                    rgProgress = "${++done} of $total"
                    app.luma.music.playback.ReplayGainCalc.analyse(t.path)?.let { t to it }
                }
                val album = if (results.isNotEmpty()) app.luma.music.playback.ReplayGainCalc.albumGain(results.map { it.second }) else Float.NaN
                results.forEach { (t, r) ->
                    val e = c.db.extras().extras(t.key) ?: app.luma.music.data.db.TrackExtrasEntity(t.key)
                    c.db.extras().upsertExtras(e.copy(rgTrackDb = r.gainDb, rgAlbumDb = album, rgPeak = r.peak))
                }
            }
            rgProgress = null; message = "ReplayGain calculated for $done songs"
        }
    }

    // ---------- import ----------
    var importPreview by mutableStateOf<MusicoletImporter.Report?>(null)
    var importResult by mutableStateOf<MusicoletImporter.Report?>(null)
    var importBusy by mutableStateOf(false)
    var importError by mutableStateOf<String?>(null)
    var importUri: Uri? = null

    fun previewImport(uri: Uri) = viewModelScope.launch {
        importUri = uri; importBusy = true; importError = null; importResult = null
        try { importPreview = c.importer.preview(uri) } catch (e: Exception) { importError = e.message ?: e.toString() }
        importBusy = false
    }

    fun runImport() = viewModelScope.launch {
        val uri = importUri ?: return@launch
        importBusy = true; importError = null
        try {
            importResult = c.importer.import(uri) { id -> viewModelScope.launch { engine.switchQueue(id) } }
        } catch (e: Exception) { importError = e.message ?: e.toString() }
        importBusy = false
    }

    // ---------- stats export ----------
    fun exportCsv(uri: Uri) = viewModelScope.launch {
        val rows = library.value.filter { (it.playsTotal ?: 0) > 0 }.sortedByDescending { it.playsTotal }
        val csv = buildString {
            append("title,artist,album,plays_total,plays_week,plays_month,plays_year,last_played\n")
            rows.forEach { r ->
                fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
                append(listOf(q(r.track.title), q(r.track.artist), q(r.track.album), r.playsTotal ?: 0, r.playsWeek ?: 0,
                    r.playsMonth ?: 0, r.playsYear ?: 0, r.lastPlayedAt?.takeIf { it > 0 }?.let { java.time.Instant.ofEpochMilli(it).toString() } ?: "").joinToString(","))
                append('\n')
            }
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) }
        }
        message = "Exported ${rows.size} songs"
    }

    /** Where you were: kept while the app is running, so leaving and coming back reopens the same page. */
    data class NavSnapshot(val tab: Tab, val stack: List<Screen>, val playerOpen: Boolean, val showQueues: Boolean, val libraryPage: Int)
    fun snapshot() = NavSnapshot(tab, stack.toList(), playerOpen, showQueues, libraryPage)
    fun restore(n: NavSnapshot) {
        tab = n.tab; stack.clear()
        // Pages that need what was being edited at the time (a choice list, tag or lyrics editor) aren't reopened
        stack.addAll(n.stack.takeWhile { it !is Screen.Choice && it !is Screen.TagEditor && it !is Screen.LyricsEditor })
        libraryPage = n.libraryPage
        playerOpen = n.playerOpen; if (n.playerOpen) showQueues = n.showQueues
    }

    companion object {
        /** The page you were on when the app last went into the background (lost only if Android ends the app). */
        @Volatile var lastNav: NavSnapshot? = null
        @Volatile private var artistSplit = Regex("\\s*(;|/| feat\\. | ft\\. | & )\\s*", RegexOption.IGNORE_CASE)
        @Volatile var groupByAlbumArtist = true
        @Volatile var ignoreArticles = true
        fun configure(s: AppSettings) {
            val parts = s.artistSeparators.split('|').filter { it.isNotEmpty() }.map { Regex.escape(it) }
            artistSplit = if (parts.isEmpty()) Regex("(?!)") else Regex("\\s*(" + parts.joinToString("|") + ")\\s*", RegexOption.IGNORE_CASE)
            groupByAlbumArtist = s.groupAlbumsByAlbumArtist
            ignoreArticles = s.ignoreArticlesInSort
        }
        fun albumKey(t: TrackEntity) = if (groupByAlbumArtist) "${t.album}\u0000${t.albumArtist.ifEmpty { t.artist }}" else t.album
        fun splitArtists(a: String): List<String> = if (a.isBlank()) listOf("") else a.split(artistSplit).map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf(a) }
        private val articles = Regex("^(the|a|an)\\s+", RegexOption.IGNORE_CASE)
        fun sortKey(s: String): String = (if (ignoreArticles) s.replace(articles, "") else s).lowercase()
    }
}

fun formatTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
