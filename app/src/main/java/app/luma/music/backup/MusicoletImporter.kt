package app.luma.music.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.withTransaction
import app.luma.music.data.Periods
import app.luma.music.data.TrackKeys
import app.luma.music.data.db.AudioDeviceEntity
import app.luma.music.data.db.BookmarkEntity
import app.luma.music.data.db.ImportRecordEntity
import app.luma.music.data.db.LumaDatabase
import app.luma.music.data.db.PlaylistEntity
import app.luma.music.data.db.PlaylistItemEntity
import app.luma.music.data.db.QueueEntity
import app.luma.music.data.db.QueueItemEntity
import app.luma.music.data.db.RawPreferenceEntity
import app.luma.music.data.db.TrackStatsEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * Imports a Musicolet backup zip (.zip as written by Musicolet's Backup feature).
 *
 * Format, verified against the user's backup (Musicolet v445 backup format):
 *  - each member is Blowfish/ECB encrypted with key "JSTMUSIC_2", PKCS-style padded
 *    (public decoder: github.com/jtbrennan-git/musicolet-mcp, MIT)
 *  - DB_SONGS_LOG: SQLite TABLE_SONGS keyed by COL_PATH (file:// URI) with play counts, COL_LASTPOS,
 *    COL_EIJ per-track speed/pitch JSON {"s":speed,"p":pitch}
 *  - *.mpl playlists and 0.favs: JSON {S_P:[uri], S_T:[title], S_AR, S_AL, S_D:[duration]}
 *  - 0.qstk queues: {S0_CPQ: activeIndex, S0_PQ:[{S0_PQ_T name, S0_PQ_CPS index, S0_PQ_LKP posMs,
 *    S0_PQ_OQS:{S_P}, S0_PQ_SI: play order}]}
 *  - N.info notes: {"notes":[{"time":seconds,"text":...}]}, N = TABLE_SONGS rowid
 *  - DB_BDN TABLE_DEVICES: remembered audio devices
 *  - PCs_[WMY]_*: per-period play counts
 *  - PP/USP/OMV/RPN/SSP: preference stores, JSON [{key,value,type}] (keys opaque; preserved raw)
 *
 * Idempotent: a backup is identified by SHA-256 of its bytes and refused the second time;
 * count merging uses max(), never addition, so overlapping backups can't double plays.
 */
class MusicoletImporter(private val context: Context, private val db: LumaDatabase) {

    data class Report(
        val alreadyImported: Boolean = false,
        val backupVersion: Int = 0,
        val songs: Int = 0,
        val songsOnDevice: Int = 0,
        val lifetimePlays: Int = 0,
        val songsWithPlays: Int = 0,
        val savedPositions: Int = 0,
        val speedOverrides: Int = 0,
        val playlists: Int = 0,
        val playlistEntries: Int = 0,
        val favourites: Int = 0,
        val queues: Int = 0,
        val queueEntries: Int = 0,
        val activeQueue: String = "",
        val devices: Int = 0,
        val notes: Int = 0,
        val noteFiles: Int = 0,
        val periodFiles: Int = 0,
        val prefs: Int = 0,
        val missingSample: List<String> = emptyList(),
        val prefHints: List<String> = emptyList(),
        val warnings: List<String> = emptyList(),
    ) {
        fun toJson(): String = JSONObject().apply {
            put("songs", songs); put("songsOnDevice", songsOnDevice); put("lifetimePlays", lifetimePlays)
            put("savedPositions", savedPositions); put("playlists", playlists); put("favourites", favourites)
            put("queues", queues); put("devices", devices); put("notes", notes); put("prefs", prefs)
            put("warnings", JSONArray(warnings))
        }.toString()
    }

    private class Backup(val hash: String, val files: Map<String, ByteArray>)

    private fun readBackup(uri: Uri): Backup {
        val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Couldn't open the backup file")
        val hash = MessageDigest.getInstance("SHA-256").digest(raw).joinToString("") { "%02x".format(it) }
        val files = LinkedHashMap<String, ByteArray>()
        ZipInputStream(raw.inputStream()).use { zin ->
            while (true) {
                val e = zin.nextEntry ?: break
                if (!e.isDirectory) {
                    val buf = ByteArrayOutputStream(); zin.copyTo(buf)
                    files[e.name.substringAfterLast('/')] = decrypt(buf.toByteArray())
                }
            }
        }
        if ("DB_SONGS_LOG" !in files) error("This doesn't look like a Musicolet backup (no DB_SONGS_LOG).")
        return Backup(hash, files)
    }

    private fun decrypt(data: ByteArray): ByteArray {
        if (data.isEmpty() || data.size % 8 != 0) return data
        val c = Cipher.getInstance("Blowfish/ECB/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(KEY, "Blowfish"))
        val p = c.doFinal(data)
        val pad = p.last().toInt() and 0xff
        if (pad in 1..8 && (p.size - pad until p.size).all { (p[it].toInt() and 0xff) == pad }) return p.copyOf(p.size - pad)
        return p
    }

    private fun json(b: ByteArray): String {
        val s = String(b, Charsets.UTF_8).trim('\u0000', ' ', '\n', '\r', '\t')
        val end = maxOf(s.lastIndexOf('}'), s.lastIndexOf(']'))
        return if (end >= 0) s.substring(0, end + 1) else s
    }

    private fun <T> withSqlite(bytes: ByteArray, name: String, block: (SQLiteDatabase) -> T): T {
        val f = File(context.cacheDir, "mcimport_$name")
        f.writeBytes(bytes)
        try {
            val d = SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY)
            try { return block(d) } finally { d.close() }
        } finally { f.delete(); File(f.path + "-journal").delete() }
    }

    private data class Song(
        val rowId: Long, val key: String, val title: String, val artist: String, val album: String, val dur: Long,
        val plays: Int, val w: Int, val m: Int, val y: Int, val last: Long, val pos: Long, val eij: String?,
    )

    private fun readSongs(b: Backup): List<Song> = withSqlite(b.files.getValue("DB_SONGS_LOG"), "songs") { d ->
        val out = ArrayList<Song>()
        d.rawQuery(
            "SELECT rowid, COL_PATH, COL_TITLE, COL_ARTIST, COL_ALBUM, COL_DURATION, COL_NUM_PLAYED, " +
                "COL_NUM_PLAYED_W, COL_NUM_PLAYED_M, COL_NUM_PLAYED_Y, COL_LAST_PLAYED, COL_LASTPOS, COL_EIJ FROM TABLE_SONGS",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                fun s(i: Int) = c.getString(i).orEmpty().let { if (it == "<unknown>") "" else it }
                fun l(i: Int) = if (c.isNull(i)) 0L else c.getLong(i)
                out += Song(
                    l(0), TrackKeys.fromPath(s(1)), s(2), s(3), s(4), l(5),
                    l(6).toInt(), l(7).toInt(), l(8).toInt(), l(9).toInt(), l(10), l(11),
                    if (c.isNull(12)) null else c.getString(12),
                )
            }
        }
        out
    }

    private data class ListFile(val keys: List<String>, val titles: List<String>, val artists: List<String>, val albums: List<String>, val durs: List<Long>)

    private fun readList(bytes: ByteArray): ListFile {
        val o = JSONObject(json(bytes))
        fun arr(k: String) = o.optJSONArray(k) ?: JSONArray()
        val p = arr("S_P"); val t = arr("S_T"); val ar = arr("S_AR"); val al = arr("S_AL"); val d = arr("S_D")
        return ListFile(
            (0 until p.length()).map { TrackKeys.fromPath(p.getString(it)) },
            (0 until p.length()).map { t.optString(it) },
            (0 until p.length()).map { ar.optString(it) },
            (0 until p.length()).map { al.optString(it) },
            (0 until p.length()).map { d.optLong(it) },
        )
    }

    private data class Q(val name: String, val keys: List<String>, val order: List<Int>, val index: Int, val pos: Long)

    private fun readQueues(b: Backup): Pair<List<Q>, Int> {
        val bytes = b.files["0.qstk"] ?: return emptyList<Q>() to -1
        val o = JSONObject(json(bytes))
        val arr = o.optJSONArray("S0_PQ") ?: JSONArray()
        val qs = (0 until arr.length()).map { i ->
            val q = arr.getJSONObject(i)
            val paths = q.optJSONObject("S0_PQ_OQS")?.optJSONArray("S_P") ?: JSONArray()
            val keys = (0 until paths.length()).map { TrackKeys.fromPath(paths.getString(it)) }
            val si = q.optJSONArray("S0_PQ_SI")
            val order = if (si != null && si.length() == keys.size) (0 until si.length()).map { si.getInt(it) } else keys.indices.toList()
            Q(q.optString("S0_PQ_T", "Queue ${i + 1}"), keys, order, q.optInt("S0_PQ_CPS"), q.optLong("S0_PQ_LKP"))
        }
        return qs to o.optInt("S0_CPQ", -1)
    }

    private fun readNotes(b: Backup): Map<Long, List<Pair<Long, String>>> =
        b.files.filterKeys { it.endsWith(".info") && it.removeSuffix(".info").toLongOrNull() != null }
            .mapKeys { it.key.removeSuffix(".info").toLong() }
            .mapValues { (_, v) ->
                val notes = JSONObject(json(v)).optJSONArray("notes") ?: JSONArray()
                (0 until notes.length()).map { val n = notes.getJSONObject(it); n.optLong("time") * 1000 to n.optString("text") }
            }

    private fun readPrefs(b: Backup): List<RawPreferenceEntity> = PREF_STORES.flatMap { store ->
        val bytes = b.files[store] ?: return@flatMap emptyList()
        val a = try { JSONArray(json(bytes)) } catch (_: Exception) { return@flatMap emptyList() }
        (0 until a.length()).map {
            val p = a.getJSONObject(it)
            RawPreferenceEntity(SOURCE, store, p.optString("key"), p.optString("type"), p.opt("value")?.toString().orEmpty())
        }
    }

    private fun readDevices(b: Backup): List<Pair<String, Int>> {
        val bytes = b.files["DB_BDN"] ?: return emptyList()
        return withSqlite(bytes, "bdn") { d ->
            d.rawQuery("SELECT COL_NAME, COL_TYPE FROM TABLE_DEVICES", null).use { c ->
                buildList { while (c.moveToNext()) add(c.getString(0) to c.getInt(1)) }
            }
        }
    }

    private fun readPeriods(b: Backup): List<RawPreferenceEntity> =
        b.files.filterKeys { it.startsWith("PCs_") }.flatMap { (name, bytes) ->
            try {
                withSqlite(bytes, name) { d ->
                    d.rawQuery("SELECT COL_PATH, COL_NUM_PLAYED FROM TABLE_SONGS", null).use { c ->
                        buildList {
                            while (c.moveToNext()) add(
                                RawPreferenceEntity(SOURCE, name, TrackKeys.fromPath(c.getString(0)), "period_count", c.getInt(1).toString())
                            )
                        }
                    }
                }
            } catch (_: Exception) { emptyList() }
        }

    /** Hints only — shown to the user, never applied automatically, because the keys are undocumented. */
    private fun prefHints(prefs: List<RawPreferenceEntity>): List<String> {
        val byKey = prefs.associateBy { it.key }
        return listOfNotNull(
            byKey["MINPBR"]?.let { "MINPBR=${it.value}: possibly the play-count threshold (%)" },
            byKey["RCPOS"]?.let { "RCPOS=${it.value}: possibly a remember-position switch" },
            byKey["k_s_ffd"]?.let { "k_s_ffd=${it.value}: possibly fast-forward step" },
            byKey["k_s_rwd"]?.let { "k_s_rwd=${it.value}: possibly rewind step" },
        )
    }

    suspend fun preview(uri: Uri): Report = withContext(Dispatchers.IO) { analyse(readBackup(uri)) }

    private suspend fun analyse(b: Backup): Report {
        val songs = readSongs(b)
        val present = db.tracks().presentKeys().toHashSet()
        val playlists = b.files.filterKeys { it.endsWith(".mpl") }.mapValues { readList(it.value) }
        val favs = b.files["0.favs"]?.let { readList(it) }
        val (queues, active) = readQueues(b)
        val notes = readNotes(b)
        val prefs = readPrefs(b)
        val version = b.files["0.musicolet.backup"]?.let { JSONObject(json(it)).optInt("v") } ?: 0
        return Report(
            alreadyImported = db.misc().importRecord(b.hash) != null,
            backupVersion = version,
            songs = songs.size,
            songsOnDevice = songs.count { it.key in present },
            lifetimePlays = songs.sumOf { it.plays },
            songsWithPlays = songs.count { it.plays > 0 },
            savedPositions = songs.count { it.pos > 0 },
            speedOverrides = songs.count { !it.eij.isNullOrBlank() },
            playlists = playlists.size,
            playlistEntries = playlists.values.sumOf { it.keys.size },
            favourites = favs?.keys?.size ?: 0,
            queues = queues.size,
            queueEntries = queues.sumOf { it.keys.size },
            activeQueue = queues.getOrNull(active)?.name.orEmpty(),
            devices = readDevices(b).size,
            notes = notes.values.sumOf { it.size },
            noteFiles = notes.size,
            periodFiles = b.files.keys.count { it.startsWith("PCs_") },
            prefs = prefs.size,
            missingSample = songs.filter { it.key !in present }.take(5).map { it.key },
            prefHints = prefHints(prefs),
        )
    }

    /** Applies the backup. Returns the report; [Report.alreadyImported] = true means nothing was changed. */
    suspend fun import(uri: Uri, makeActiveQueue: (Long) -> Unit = {}): Report = withContext(Dispatchers.IO) {
        val b = readBackup(uri)
        val report = analyse(b)
        if (report.alreadyImported) return@withContext report

        val songs = readSongs(b)
        val byRow = songs.associateBy { it.rowId }
        val favs = b.files["0.favs"]?.let { readList(it) }
        val favSet = favs?.keys?.toHashSet() ?: hashSetOf()
        val playlists = b.files.filterKeys { it.endsWith(".mpl") }.mapValues { readList(it.value) }
        val (queues, active) = readQueues(b)
        val notes = readNotes(b)
        val warnings = ArrayList<String>()
        var activeQueueId = 0L

        db.withTransaction {
            // 1. per-track stats (max-merge, never add)
            val existing = db.stats().all().associateBy { it.key }
            db.stats().upsertAll(songs.map { s ->
                val e = existing[s.key] ?: TrackStatsEntity(s.key)
                val (sp, pi) = parseEij(s.eij)
                e.copy(
                    playsTotal = maxOf(e.playsTotal, s.plays),
                    playsWeek = maxOf(e.playsWeek, s.w),
                    playsMonth = maxOf(e.playsMonth, s.m),
                    playsYear = maxOf(e.playsYear, s.y),
                    weekId = if (s.last > 0 && e.weekId == 0) Periods.weekId(s.last) else e.weekId,
                    monthId = if (s.last > 0 && e.monthId == 0) Periods.monthId(s.last) else e.monthId,
                    yearId = if (s.last > 0 && e.yearId == 0) Periods.yearId(s.last) else e.yearId,
                    lastPlayedAt = maxOf(e.lastPlayedAt, s.last),
                    lastPositionMs = if (e.lastPositionMs > 0) e.lastPositionMs else s.pos,
                    favourite = e.favourite || s.key in favSet,
                    favouritedAt = if (s.key in favSet && e.favouritedAt == 0L) System.currentTimeMillis() else e.favouritedAt,
                    speed = if (e.speed > 0f) e.speed else sp,
                    pitch = if (e.pitch > 0f) e.pitch else pi,
                    metaTitle = s.title, metaArtist = s.artist, metaAlbum = s.album, metaDurationMs = s.dur,
                )
            })
            // favourites that aren't in the song table
            (favSet - songs.map { it.key }.toSet()).forEach { k ->
                db.stats().ensure(TrackStatsEntity(k)); db.stats().setFavourite(listOf(k), true, System.currentTimeMillis())
            }

            // 2. playlists (replace same-named playlists so re-import of a newer backup stays idempotent)
            playlists.forEach { (file, l) ->
                val name = file.removeSuffix(".mpl")
                val id = db.playlists().byName(name)?.id ?: db.playlists().insert(PlaylistEntity(name = name))
                db.playlists().replaceItems(id, l.keys.indices.map { i ->
                    PlaylistItemEntity(id, i, l.keys[i], l.titles[i], l.artists[i], l.albums[i], l.durs[i])
                })
            }

            // 3. queues: stored in play order (S0_PQ_SI), original order kept for un-shuffle
            val existingQueues = db.queues().queues()
            queues.forEachIndexed { i, q ->
                val playKeys = q.order.map { q.keys[it] }
                val shuffled = q.order != q.keys.indices.toList()
                val prior = existingQueues.firstOrNull { it.name == q.name }
                val id = prior?.id ?: db.queues().insertQueue(
                    QueueEntity(name = q.name, sortOrder = (existingQueues.maxOfOrNull { it.sortOrder } ?: 0) + 1 + i)
                )
                db.queues().upsertQueue(
                    (prior ?: QueueEntity(id = id, name = q.name, sortOrder = existingQueues.size + i))
                        .copy(id = id, currentIndex = q.index.coerceIn(0, (playKeys.size - 1).coerceAtLeast(0)), currentPositionMs = q.pos, shuffled = shuffled)
                )
                db.queues().replaceItems(id, playKeys.mapIndexed { j, k -> QueueItemEntity(id, j, k, q.order[j]) })
                if (i == active) activeQueueId = id
            }
            if (queues.isNotEmpty() && (active < 0 || active >= queues.size)) warnings += "Active queue index $active is out of range"

            // 4. notes -> bookmarks (deduplicated)
            notes.forEach { (row, list) ->
                val key = byRow[row]?.key
                if (key == null) { warnings += "Note file $row.info has no matching song"; return@forEach }
                list.forEach { (pos, text) ->
                    if (db.misc().findBookmark(key, pos, text) == null)
                        db.misc().insertBookmark(BookmarkEntity(trackKey = key, positionMs = pos, text = text))
                }
            }

            // 5. devices (profiles start empty; Musicolet's per-device EQ prefs are preserved raw)
            readDevices(b).forEach { (name, type) ->
                if (db.misc().deviceByName(name) == null) db.misc().insertDevice(AudioDeviceEntity(name = name, type = type))
            }

            // 6. raw preference + period-count preservation
            db.misc().upsertRawPrefs(readPrefs(b))
            readPeriods(b).chunked(500).forEach { db.misc().upsertRawPrefs(it) }

            val final = report.copy(warnings = warnings)
            db.misc().insertImport(ImportRecordEntity(b.hash, System.currentTimeMillis(), final.toJson()))
        }
        if (activeQueueId != 0L) withContext(Dispatchers.Main) { makeActiveQueue(activeQueueId) }
        report.copy(warnings = warnings)
    }

    private fun parseEij(s: String?): Pair<Float, Float> {
        if (s.isNullOrBlank()) return 0f to 0f
        return try { val o = JSONObject(s); o.optDouble("s", 0.0).toFloat() to o.optDouble("p", 0.0).toFloat() } catch (_: Exception) { 0f to 0f }
    }

    companion object {
        private val KEY = "JSTMUSIC_2".toByteArray()
        const val SOURCE = "musicolet"
        val PREF_STORES = listOf("PP", "USP", "OMV", "RPN", "SSP")
    }
}
