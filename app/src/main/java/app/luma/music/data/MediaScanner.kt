package app.luma.music.data

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import app.luma.music.data.db.LumaDatabase
import app.luma.music.data.db.TrackEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun MediaScanner.readLegacyGenres(): Map<Long, String> = runCatching {
    val map = HashMap<Long, String>()
    @Suppress("DEPRECATION")
    contextRef.contentResolver.query(MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI,
        arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME), null, null, null)?.use { g ->
        while (g.moveToNext()) {
            val gid = g.getLong(0); val name = g.getString(1).orEmpty()
            if (name.isBlank()) continue
            contextRef.contentResolver.query(MediaStore.Audio.Genres.Members.getContentUri("external", gid),
                arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID), null, null, null)?.use { m ->
                while (m.moveToNext()) map.putIfAbsent(m.getLong(0), name)
            }
        }
    }
    map
}.getOrDefault(emptyMap())

data class ScanResult(val found: Int, val added: Int, val removed: Int)

/** Reads the device library from MediaStore into Room. Idempotent; marks vanished files absent (never deletes stats). */
class MediaScanner(private val context: Context, private val db: LumaDatabase) {
    internal val contextRef: Context get() = context


    /**
     * "Force rescan": asks Android to re-read every known file (e.g. after tags were edited in another
     * app), waits for it, then scans as usual.
     */
    suspend fun forceRefresh() = withContext(Dispatchers.IO) {
        val paths = (db.tracks().allPresent().map { it.path }.filter { it.isNotEmpty() } + findUnindexedAudiobooks()).distinct()
        if (paths.isEmpty()) return@withContext
        val left = java.util.concurrent.CountDownLatch(paths.size)
        android.media.MediaScannerConnection.scanFile(context, paths.toTypedArray(), null) { _, _ -> left.countDown() }
        left.await(2, java.util.concurrent.TimeUnit.MINUTES)
    }

    /**
     * Some Android versions don't index .m4b audiobooks at all. With "All files access", look for them on
     * internal storage and SD cards so a forced rescan can hand them to Android's media scanner.
     */
    private fun findUnindexedAudiobooks(): List<String> {
        if (!AudioFiles.hasFullAccess(context)) return emptyList()
        val roots = context.getExternalFilesDirs(null).filterNotNull().mapNotNull { d -> d.absolutePath.substringBefore("/Android/", "").takeIf { it.isNotEmpty() } }.distinct()
        return roots.flatMap { r ->
            runCatching {
                java.io.File(r).walkTopDown().onEnter { !it.name.startsWith(".") && it.name != "Android" }
                    .filter { it.isFile && it.extension.equals("m4b", ignoreCase = true) }.map { it.path }.toList()
            }.getOrDefault(emptyList())
        }
    }

    /**
     * [onProgress] gets (files looked at, total files) every few dozen files, for the scanning page.
     * [full] = true (a scan you ask for) re-reads every song. [full] = false (the quiet scan when the app opens)
     * only saves songs that are new or whose file changed since last time, which is much quicker.
     */
    suspend fun scan(settings: AppSettings, full: Boolean = true, onProgress: (Int, Int) -> Unit = { _, _ -> }): ScanResult = withContext(Dispatchers.IO) {
        // Settings that change how songs are read: when one of them changed since last time, read everything once
        val prefs = context.getSharedPreferences("scan", android.content.Context.MODE_PRIVATE)
        val sig = "${settings.titleFromFileName}|${settings.hideTagClutter}|${settings.skipNomedia}"
        val readAll = full || prefs.getString("sig", null) != sig
        // key -> fingerprint of what's saved already, for the quick scan
        val known: Map<String, app.luma.music.data.db.TrackFingerprint> =
            if (readAll) emptyMap() else db.tracks().fingerprints().associateBy { it.key }
        val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        val cols = buildList {
            add(MediaStore.Audio.Media._ID); add(MediaStore.Audio.Media.DATA)
            add(MediaStore.Audio.Media.TITLE); add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM); add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.COMPOSER); add(MediaStore.Audio.Media.YEAR)
            add(MediaStore.Audio.Media.DURATION); add(MediaStore.Audio.Media.TRACK)
            add(MediaStore.Audio.Media.MIME_TYPE); add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.DATE_ADDED); add(MediaStore.Audio.Media.DATE_MODIFIED)
            add("album_artist")
            if (modern) add("genre")
        }.toTypedArray()

        // Audiobooks (.m4b) are flagged "not music" by Android, so they're always let through.
        val selection = if (settings.includeNonMusicAudio) null else buildString {
            append("${MediaStore.Audio.Media.IS_MUSIC} != 0")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) append(" OR ${MediaStore.Audio.Media.IS_AUDIOBOOK} != 0")
            append(" OR ${MediaStore.Audio.Media.DISPLAY_NAME} LIKE '%.m4b'")
        }
        val minMs = settings.minScanDurationSec * 1000L
        val excluded = settings.excludedFolders.map { TrackKeys.fromPath(it).trimEnd('/') + "/" }
        val out = ArrayList<TrackEntity>()
        val unchanged = HashSet<String>()
        val clean = settings.hideTagClutter
        // Folders with a .nomedia file (and everything under them) are left out, like other media apps do.
        val nomedia = HashMap<String, Boolean>()
        fun hidden(dir: String): Boolean = nomedia.getOrPut(dir) {
            val f = java.io.File(dir)
            if (java.io.File(f, ".nomedia").exists()) true
            else f.parent?.takeIf { it.length > 1 && it != "/storage" && it != "/storage/emulated" }?.let { hidden(it) } ?: false
        }
        // Android 8-10 has no genre column on songs; genres live in their own table there.
        val legacyGenres: Map<Long, String> = if (modern) emptyMap() else readLegacyGenres()

        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols, selection, null, null
        )?.use { c ->
            fun idx(n: String) = c.getColumnIndex(n)
            val iId = idx(MediaStore.Audio.Media._ID); val iData = idx(MediaStore.Audio.Media.DATA)
            val iTitle = idx(MediaStore.Audio.Media.TITLE); val iArtist = idx(MediaStore.Audio.Media.ARTIST)
            val iAlbum = idx(MediaStore.Audio.Media.ALBUM); val iAlbumId = idx(MediaStore.Audio.Media.ALBUM_ID)
            val iComposer = idx(MediaStore.Audio.Media.COMPOSER); val iYear = idx(MediaStore.Audio.Media.YEAR)
            val iDur = idx(MediaStore.Audio.Media.DURATION); val iTrack = idx(MediaStore.Audio.Media.TRACK)
            val iMime = idx(MediaStore.Audio.Media.MIME_TYPE); val iSize = idx(MediaStore.Audio.Media.SIZE)
            val iAdded = idx(MediaStore.Audio.Media.DATE_ADDED); val iMod = idx(MediaStore.Audio.Media.DATE_MODIFIED)
            val iAA = idx("album_artist"); val iGenre = idx("genre")
            fun s(i: Int) = if (i >= 0) c.getString(i).orEmpty().let { if (it == "<unknown>") "" else it } else ""
            fun l(i: Int) = if (i >= 0 && !c.isNull(i)) c.getLong(i) else 0L

            val totalFiles = c.count
            var seen = 0
            while (c.moveToNext()) {
                seen++
                if (seen % 25 == 0 || seen == totalFiles) onProgress(seen, totalFiles)
                val path = s(iData)
                if (path.isEmpty()) continue
                val dur = l(iDur)
                if (dur in 1 until minMs) continue
                val key = TrackKeys.fromPath(path)
                if (excluded.any { key.startsWith(it) }) continue
                val id = l(iId)
                val old = known[key]
                if (old != null && old.mediaId == id && old.sizeBytes == l(iSize) && old.dateModified == l(iMod) * 1000) {
                    unchanged += key; continue
                }
                if (settings.skipNomedia && hidden(path.substringBeforeLast('/'))) continue
                val trackRaw = l(iTrack).toInt()
                val name = path.substringAfterLast('/')
                out += TrackEntity(
                    key = key,
                    mediaId = id,
                    uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString(),
                    path = path,
                    folder = TrackKeys.folderOf(path),
                    title = (if (settings.titleFromFileName) name.substringBeforeLast('.') else s(iTitle).ifEmpty { name.substringBeforeLast('.') }).let { if (clean) declutter(it) else it },
                    artist = s(iArtist).let { if (clean) declutter(it) else it },
                    album = s(iAlbum).let { if (clean) declutter(it) else it },
                    albumArtist = s(iAA).let { if (clean) declutter(it) else it },
                    genre = s(iGenre).ifEmpty { legacyGenres[id].orEmpty() },
                    composer = s(iComposer),
                    year = l(iYear).toInt(),
                    durationMs = dur,
                    trackNo = trackRaw % 1000,
                    discNo = trackRaw / 1000,
                    albumId = l(iAlbumId),
                    mimeType = s(iMime),
                    sizeBytes = l(iSize),
                    dateAdded = l(iAdded) * 1000,
                    dateModified = l(iMod) * 1000,
                )
            }
        }

        val before = db.tracks().presentKeys().toSet()
        val changed = out.map { it.key }.toSet()
        val now = changed + unchanged
        val hiddenKeep = changed.intersect(before).toList().chunked(500)
            .flatMap { db.tracks().byKeys(it) }.filter { it.hidden }.map { it.key }.toSet()
        db.tracks().upsertAll(out.map { if (it.key in hiddenKeep) it.copy(hidden = true) else it })
        val gone = (before - now).toList()
        gone.chunked(500).forEach { db.tracks().markAbsent(it) }
        prefs.edit().putString("sig", sig).apply()
        ScanResult(found = now.size, added = (now - before).size, removed = gone.size)
    }
}

private val clutter = listOf(
    Regex("""\s*[\[(【{][^\])】}]*(www\.|\.com|\.net|\.org|\.in|\.pk|\.me|download|downloaded|mp3|songs?pk|djmaza|mr-?jatt|pagal|free)[^\])】}]*[\])】}]""", RegexOption.IGNORE_CASE),
    Regex("""\s*[-–|:]*\s*(https?://)?(www\.)?[a-z0-9-]+\.(com|net|org|in|pk|me|info|co|io|biz|xyz)(\.[a-z]{2})?\b\s*""", RegexOption.IGNORE_CASE),
)

/** Musicolet 5.7 "hide clutter in tags": drop website names and download-site junk; never returns blank. */
internal fun declutter(v: String): String {
    var r = v
    clutter.forEach { r = r.replace(it, " ") }
    r = r.replace(Regex("\\s{2,}"), " ").trim().trim('-', '–', '|', ':', ' ')
    return r.ifEmpty { v }
}
