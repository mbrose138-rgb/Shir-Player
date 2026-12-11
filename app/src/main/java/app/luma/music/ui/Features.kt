package app.luma.music.ui

import kotlinx.coroutines.flow.first
import app.luma.music.data.db.TrackExtrasEntity
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import app.luma.music.data.AudioFiles
import app.luma.music.data.TrackKeys
import app.luma.music.data.db.AudioDeviceEntity
import app.luma.music.data.db.BookmarkEntity
import app.luma.music.data.db.LyricsEntity
import app.luma.music.data.db.PlayEventEntity
import app.luma.music.data.db.PlaylistEntity
import app.luma.music.data.db.PlaylistItemEntity
import app.luma.music.data.db.QueueEntity
import app.luma.music.data.db.QueueItemEntity
import app.luma.music.data.db.TrackEntity
import app.luma.music.data.db.TrackStatsEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private val MainViewModel.app get() = getApplication<android.app.Application>()

// ---------------------------------------------------------------- playlists (M3U)

/** Exports one playlist as an .m3u8 file with absolute paths (readable by Musicolet and most players). */
fun MainViewModel.exportPlaylistM3u(id: Long, uri: Uri) = viewModelScope.launch {
    val items = c.db.playlists().items(id)
    val byKey = items.map { it.trackKey }.distinct().chunked(500).flatMap { c.db.tracks().byKeys(it) }.associateBy { it.key }
    val text = buildString {
        append("#EXTM3U\n")
        items.forEach { i ->
            val t = byKey[i.trackKey]
            append("#EXTINF:${(t?.durationMs ?: i.durationMs) / 1000},${(t?.artist ?: i.artist)} - ${(t?.title ?: i.title)}\n")
            append(t?.path ?: i.trackKey).append('\n')
        }
    }
    withContext(Dispatchers.IO) { app.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } }
    message = "Playlist exported (${items.size} songs)"
}

/** Imports an .m3u/.m3u8 file. Entries are matched by path, so files on this phone resolve; others are kept as missing. */
fun MainViewModel.importPlaylistM3u(uri: Uri) = viewModelScope.launch {
    val text = withContext(Dispatchers.IO) { app.contentResolver.openInputStream(uri)?.use { String(it.readBytes()) } } ?: return@launch
    val name = (uri.lastPathSegment ?: "Imported").substringAfterLast('/').substringBeforeLast('.')
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
    val keys = lines.map { TrackKeys.fromPath(it) }
    val found = keys.distinct().chunked(500).flatMap { c.db.tracks().byKeys(it) }.associateBy { it.key }
    val id = c.db.playlists().insert(PlaylistEntity(name = name))
    c.db.playlists().insertItems(keys.mapIndexed { i, k ->
        val t = found[k]
        PlaylistItemEntity(id, i, k, t?.title ?: lines[i].substringAfterLast('/').substringBeforeLast('.'), t?.artist ?: "", t?.album ?: "", t?.durationMs ?: 0)
    })
    message = "Imported \"$name\": ${found.size} of ${keys.size} songs found"
}

// ---------------------------------------------------------------- statistics

fun MainViewModel.exportArtistsCsv(uri: Uri) = viewModelScope.launch {
    val list = artistsOf(library.value).filter { it.plays > 0 }.sortedByDescending { it.plays }
    val csv = buildString {
        append("artist,plays,share_percent,songs,albums\n")
        list.forEach { a -> append("\"${a.name.replace("\"", "\"\"")}\",${a.plays},${"%.2f".format(a.share * 100)},${a.songs},${a.albums}\n") }
    }
    withContext(Dispatchers.IO) { app.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) } }
    message = "Exported ${list.size} artists"
}

/** Text summary of Most Played for sharing (Musicolet 6.7). */
fun MainViewModel.shareSummary(periodLabel: String, songs: List<Pair<String, Int>>, artists: List<Pair<String, Int>>) {
    val text = buildString {
        append("My most played · $periodLabel\n\n")
        if (songs.isNotEmpty()) { append("Songs\n"); songs.take(10).forEachIndexed { i, (t, n) -> append("${i + 1}. $t ($n)\n") } }
        if (artists.isNotEmpty()) { append("\nArtists\n"); artists.take(5).forEachIndexed { i, (a, n) -> append("${i + 1}. $a ($n)\n") } }
        append("\nvia Shir Player")
    }
    app.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

// Each of these keeps a copy for a few seconds so the Undo bar can put everything back.
fun MainViewModel.resetAllCounts() = viewModelScope.launch {
    val before = c.db.stats().all()
    c.db.stats().resetAllCounts()
    offerUndo("All play counts reset") { viewModelScope.launch { c.db.stats().upsertAll(before) } }
}
fun MainViewModel.clearHistory() = viewModelScope.launch {
    val before = c.db.stats().allEvents()
    c.db.stats().clearEvents()
    offerUndo("Listening history cleared") { viewModelScope.launch { c.db.stats().insertEvents(before) } }
}
fun MainViewModel.clearHistoryFor(keys: List<String>) = viewModelScope.launch {
    val set = keys.toSet()
    val events = c.db.stats().allEvents().filter { it.key in set }
    val stats = keys.mapNotNull { c.db.stats().get(it) }
    c.db.stats().clearEventsFor(keys); c.db.stats().resetCounts(keys)
    offerUndo(if (keys.size == 1) "History cleared" else "History cleared for ${keys.size} songs") { viewModelScope.launch {
        if (events.isNotEmpty()) c.db.stats().insertEvents(events); c.db.stats().upsertAll(stats)
    } }
}
fun MainViewModel.unhide(keys: List<String>) = viewModelScope.launch { c.db.tracks().setHidden(keys, false) }

// ---------------------------------------------------------------- bookmarks / notes files (Musicolet 6.12)

/** Musicolet-compatible notes JSON: {"notes":[{"time":seconds,"text":"..."}]} plus the song file name. */
private fun notesJson(t: TrackEntity, marks: List<BookmarkEntity>) = JSONObject()
    .put("song", t.path.substringAfterLast('/'))
    .put("notes", JSONArray(marks.map { JSONObject().put("time", it.positionMs / 1000).put("timeMs", it.positionMs).put("text", it.text) })).toString(2)

fun MainViewModel.exportNotes(t: TrackEntity, uri: Uri) = viewModelScope.launch {
    val marks = c.db.misc().bookmarksFor(t.key)
    withContext(Dispatchers.IO) { app.contentResolver.openOutputStream(uri)?.use { it.write(notesJson(t, marks).toByteArray()) } }
    message = "Saved ${marks.size} notes"
}

fun MainViewModel.shareNotes(t: TrackEntity) = viewModelScope.launch {
    val marks = c.db.misc().bookmarksFor(t.key)
    val readable = marks.joinToString("\n") { "${formatTime(it.positionMs)}  ${it.text}" }
    app.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, "Notes: ${t.title}").putExtra(Intent.EXTRA_TEXT, "${t.title}\n\n$readable\n\n${notesJson(t, marks)}"), "Share notes")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Opens a notes file made by Luma, Musicolet (.info) or someone else, and adds its notes to [t]. */
fun MainViewModel.importNotes(t: TrackEntity, uri: Uri) = viewModelScope.launch {
    val text = withContext(Dispatchers.IO) { app.contentResolver.openInputStream(uri)?.use { String(it.readBytes()) } } ?: return@launch
    val json = text.substring(text.indexOf('{').coerceAtLeast(0))
    val arr = runCatching { JSONObject(json).optJSONArray("notes") }.getOrNull() ?: run { message = "Not a notes file"; return@launch }
    var n = 0
    for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val pos = if (o.has("timeMs")) o.getLong("timeMs") else o.optLong("time") * 1000
        val txt = o.optString("text")
        if (c.db.misc().findBookmark(t.key, pos, txt) == null) { c.db.misc().insertBookmark(BookmarkEntity(trackKey = t.key, positionMs = pos, text = txt)); n++ }
    }
    message = "Added $n notes"
}

// ---------------------------------------------------------------- file operations

fun MainViewModel.needsFullAccess(): Boolean {
    if (AudioFiles.hasFullAccess(app)) return false
    app.startActivity(AudioFiles.fullAccessIntent(app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    message = "Allow \"All files access\" for Shir Player, then try again"
    return true
}

fun MainViewModel.renameFile(t: TrackEntity, newName: String) = viewModelScope.launch {
    if (needsFullAccess()) return@launch
    AudioFiles.rename(app, t.path, newName).onSuccess { dst ->
        c.db.rekey().move(t.key, TrackKeys.fromPath(dst)); message = "Renamed"; rescan()
    }.onFailure { message = it.message }
}

fun MainViewModel.copyOrMove(tracks: List<TrackEntity>, move: Boolean) {
    if (needsFullAccess()) return
    val folders = library.value.map { it.track.folder }.distinct().sorted()
    pick(MainViewModel.ChoiceSpec(if (move) "Move ${tracks.size} to…" else "Copy ${tracks.size} to…", folders.map { it.substringAfterLast('/') },
        -1, folders) { i ->
        viewModelScope.launch {
            val (ok, errors, moved) = AudioFiles.copyOrMove(app, tracks.map { it.path }, folders[i], move)
            if (move) moved.forEach { (from, to) -> c.db.rekey().move(TrackKeys.fromPath(from), TrackKeys.fromPath(to)) }
            message = (if (move) "Moved $ok" else "Copied $ok") + if (errors.isNotEmpty()) " · ${errors.size} failed: ${errors.first()}" else ""
            rescan()
        }
    })
}

/** Folder page options (Musicolet 5.0 / 6.0). */
fun MainViewModel.excludeFolder(folder: String) = viewModelScope.launch {
    c.settings.update { it.copy(excludedFolders = it.excludedFolders + folder) }
    message = "Folder excluded. Undo in Settings › Library › Excluded folders"
    back(); rescan()
}

fun MainViewModel.renameFolder(folder: String, newName: String) = viewModelScope.launch {
    if (needsFullAccess()) return@launch
    val songs = library.value.map { it.track }.filter { it.folder == folder || it.folder.startsWith("$folder/") }
    AudioFiles.renameFolder(app, folder, newName, songs.map { it.path }).onSuccess { (dst, moved) ->
        moved.forEach { (from, to) -> c.db.rekey().move(TrackKeys.fromPath(from), TrackKeys.fromPath(to)) }
        message = "Folder renamed"; back(); rescan()
        open(Screen.Detail(ListKind.FOLDER, dst, dst.substringAfterLast('/')))
    }.onFailure { message = it.message }
}

// ---------------------------------------------------------------- Luma backup / restore

/** One .zip with settings, stats, history, playlists, queues, bookmarks, lyrics, ReplayGain and device EQ profiles. */
fun MainViewModel.backupTo(uri: Uri) = viewModelScope.launch {
    writeBackup(getApplication(), c, uri)
    message = "Backup saved"
}

/** Shared by manual backup and the daily/weekly automatic backup worker. */
suspend fun writeBackup(context: android.content.Context, c: app.luma.music.AppContainer, uri: Uri) {
    val db = c.db
    val files = linkedMapOf(
        "settings.json" to c.settings.exportJson(),
        "stats.json" to JSONArray(db.stats().all().map { s ->
            JSONObject().put("key", s.key).put("pos", s.lastPositionMs).put("last", s.lastPlayedAt).put("t", s.playsTotal)
                .put("w", s.playsWeek).put("m", s.playsMonth).put("y", s.playsYear).put("wi", s.weekId).put("mi", s.monthId).put("yi", s.yearId)
                .put("fav", s.favourite).put("favAt", s.favouritedAt).put("speed", s.speed.toDouble()).put("pitch", s.pitch.toDouble())
                .put("title", s.metaTitle).put("artist", s.metaArtist).put("album", s.metaAlbum).put("dur", s.metaDurationMs)
                .put("rating", s.rating)
        }).toString(),
        // Songs hidden from the library (0.5: the backup now holds everything)
        "hidden.json" to JSONArray(db.tracks().observeHidden().first().map { it.key }).toString(),
        "history.json" to JSONArray(db.stats().allEvents().map { JSONObject().put("k", it.key).put("at", it.at).put("ms", it.listenedMs) }).toString(),
        "playlists.json" to JSONArray(db.playlists().all().map { p ->
            JSONObject().put("name", p.name).put("items", JSONArray(db.playlists().items(p.id).map {
                JSONObject().put("k", it.trackKey).put("t", it.title).put("a", it.artist).put("al", it.album).put("d", it.durationMs)
            }))
        }).toString(),
        "queues.json" to JSONArray(db.queues().queues().map { q ->
            JSONObject().put("name", q.name).put("index", q.currentIndex).put("pos", q.currentPositionMs).put("shuffled", q.shuffled)
                .put("items", JSONArray(db.queues().items(q.id).map { JSONObject().put("k", it.trackKey).put("o", it.originalOrdinal) }))
        }).toString(),
        "bookmarks.json" to JSONArray(db.misc().allBookmarks().map { JSONObject().put("k", it.trackKey).put("p", it.positionMs).put("t", it.text).put("at", it.createdAt) }).toString(),
        "lyrics.json" to JSONArray(db.extras().allLyrics().map { JSONObject().put("k", it.key).put("t", it.text) }).toString(),
        "extras.json" to JSONArray(db.extras().allExtras().map { e ->
            JSONObject().put("k", e.key).put("src", e.lyricsSource).put("rt", e.rgTrackDb.toDouble()).put("ra", e.rgAlbumDb.toDouble()).put("pk", e.rgPeak.toDouble())
        }).toString(),
        "devices.json" to JSONArray(db.misc().allDevices().map { JSONObject().put("name", it.name).put("type", it.type).put("eq", it.eqJson) }).toString(),
        "luma.backup" to JSONObject().put("format", 1).put("time", System.currentTimeMillis()).toString(),
    )
    withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            ZipOutputStream(out).use { z -> files.forEach { (n, t) -> z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() } }
        }
    }
}

private fun JSONObject.f(k: String) = optDouble(k, Double.NaN).toFloat()

/** Restores a Luma backup. Stats merge with max(); playlists and queues are replaced by name; history is replaced. */
fun MainViewModel.restoreFrom(uri: Uri) = viewModelScope.launch {
    val files = withContext(Dispatchers.IO) {
        val m = HashMap<String, String>()
        app.contentResolver.openInputStream(uri)?.use { ins ->
            ZipInputStream(ins).use { z ->
                while (true) { val e = z.nextEntry ?: break; val b = ByteArrayOutputStream(); z.copyTo(b); m[e.name] = b.toString("UTF-8") }
            }
        }
        m
    }
    // Not a Shir Player backup: treat it as a Musicolet backup (preview first, then import)
    if ("luma.backup" !in files) { previewImport(uri); open(Screen.Import); return@launch }
    val db = c.db
    files["settings.json"]?.let { c.settings.importJson(it) }
    db.withTransaction {
        files["stats.json"]?.let { t ->
            val existing = db.stats().all().associateBy { it.key }
            val a = JSONArray(t)
            db.stats().upsertAll((0 until a.length()).map { i ->
                val o = a.getJSONObject(i); val e = existing[o.getString("key")] ?: TrackStatsEntity(o.getString("key"))
                e.copy(
                    lastPositionMs = if (e.lastPositionMs > 0) e.lastPositionMs else o.optLong("pos"),
                    lastPlayedAt = maxOf(e.lastPlayedAt, o.optLong("last")),
                    playsTotal = maxOf(e.playsTotal, o.optInt("t")), playsWeek = maxOf(e.playsWeek, o.optInt("w")),
                    playsMonth = maxOf(e.playsMonth, o.optInt("m")), playsYear = maxOf(e.playsYear, o.optInt("y")),
                    weekId = maxOf(e.weekId, o.optInt("wi")), monthId = maxOf(e.monthId, o.optInt("mi")), yearId = maxOf(e.yearId, o.optInt("yi")),
                    favourite = e.favourite || o.optBoolean("fav"), favouritedAt = maxOf(e.favouritedAt, o.optLong("favAt")),
                    speed = if (e.speed > 0) e.speed else o.optDouble("speed", 0.0).toFloat(),
                    pitch = if (e.pitch > 0) e.pitch else o.optDouble("pitch", 0.0).toFloat(),
                    metaTitle = e.metaTitle.ifEmpty { o.optString("title") }, metaArtist = e.metaArtist.ifEmpty { o.optString("artist") },
                    metaAlbum = e.metaAlbum.ifEmpty { o.optString("album") }, metaDurationMs = maxOf(e.metaDurationMs, o.optLong("dur")),
                    rating = if (e.rating > 0) e.rating else o.optInt("rating"),
                )
            })
        }
        files["hidden.json"]?.let { t -> val a = JSONArray(t); db.tracks().setHidden((0 until a.length()).map { a.getString(it) }, true) }
        files["history.json"]?.let { t ->
            val a = JSONArray(t); db.stats().clearEvents()
            db.stats().insertEvents((0 until a.length()).map { i -> val o = a.getJSONObject(i); PlayEventEntity(key = o.getString("k"), at = o.getLong("at"), listenedMs = o.optLong("ms")) })
        }
        files["playlists.json"]?.let { t ->
            val a = JSONArray(t)
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i); val name = o.getString("name")
                val id = db.playlists().byName(name)?.id ?: db.playlists().insert(PlaylistEntity(name = name))
                val it = o.getJSONArray("items")
                db.playlists().replaceItems(id, (0 until it.length()).map { j -> val x = it.getJSONObject(j)
                    PlaylistItemEntity(id, j, x.getString("k"), x.optString("t"), x.optString("a"), x.optString("al"), x.optLong("d")) })
            }
        }
        files["queues.json"]?.let { t ->
            val a = JSONArray(t); val existing = db.queues().queues()
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i); val name = o.getString("name")
                val id = existing.firstOrNull { it.name == name }?.id ?: db.queues().insertQueue(QueueEntity(name = name, sortOrder = existing.size + i))
                db.queues().setProgress(id, o.optInt("index"), o.optLong("pos")); db.queues().setShuffled(id, o.optBoolean("shuffled"))
                val it = o.getJSONArray("items")
                db.queues().replaceItems(id, (0 until it.length()).map { j -> val x = it.getJSONObject(j); QueueItemEntity(id, j, x.getString("k"), x.optInt("o", j)) })
            }
        }
        files["bookmarks.json"]?.let { t ->
            val a = JSONArray(t)
            for (i in 0 until a.length()) { val o = a.getJSONObject(i)
                if (db.misc().findBookmark(o.getString("k"), o.getLong("p"), o.optString("t")) == null)
                    db.misc().insertBookmark(BookmarkEntity(trackKey = o.getString("k"), positionMs = o.getLong("p"), text = o.optString("t"), createdAt = o.optLong("at"))) }
        }
        files["lyrics.json"]?.let { t -> val a = JSONArray(t)
            for (i in 0 until a.length()) { val o = a.getJSONObject(i); db.extras().upsertLyrics(LyricsEntity(o.getString("k"), o.getString("t"))) } }
        files["extras.json"]?.let { t -> val a = JSONArray(t)
            for (i in 0 until a.length()) { val o = a.getJSONObject(i)
                db.extras().upsertExtras(TrackExtrasEntity(o.getString("k"), o.optString("src", "AUTO"), o.f("rt"), o.f("ra"), o.f("pk"))) } }
        files["devices.json"]?.let { t -> val a = JSONArray(t)
            for (i in 0 until a.length()) { val o = a.getJSONObject(i); val name = o.getString("name")
                val d = db.misc().deviceByName(name) ?: AudioDeviceEntity(name = name, type = o.optInt("type"))
                db.misc().upsertDevice(d.copy(eqJson = o.optString("eq"))) } }
    }
    message = "Backup restored"
    engine.reloadActiveQueue()
}
