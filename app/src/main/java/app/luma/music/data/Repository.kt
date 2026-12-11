package app.luma.music.data

import androidx.room.withTransaction
import app.luma.music.data.db.BookmarkEntity
import app.luma.music.data.db.LumaDatabase
import app.luma.music.data.db.PlaylistEntity
import app.luma.music.data.db.PlaylistItemEntity
import app.luma.music.data.db.QueueEntity
import app.luma.music.data.db.QueueItemEntity
import app.luma.music.data.db.TrackEntity
import app.luma.music.data.db.TrackStatsEntity
import app.luma.music.data.db.PlayEventEntity

/** Write-side operations shared by the player and the UI. */
class Repository(val db: LumaDatabase) {

    // ---------------- stats ----------------

    suspend fun stats(key: String): TrackStatsEntity? = db.stats().get(key)

    suspend fun savePosition(key: String, pos: Long) {
        db.stats().ensure(TrackStatsEntity(key))
        db.stats().setPosition(key, pos)
    }

    /** Adds one play, rolling week/month/year counters into the current period first. */
    suspend fun recordPlay(key: String, listenedMs: Long, now: Long = System.currentTimeMillis()): Long =
        db.withTransaction {
            val s = db.stats().get(key) ?: TrackStatsEntity(key)
            val w = Periods.weekId(now); val m = Periods.monthId(now); val y = Periods.yearId(now)
            db.stats().upsert(
                s.copy(
                    playsTotal = s.playsTotal + 1,
                    playsWeek = (if (s.weekId == w) s.playsWeek else 0) + 1,
                    playsMonth = (if (s.monthId == m) s.playsMonth else 0) + 1,
                    playsYear = (if (s.yearId == y) s.playsYear else 0) + 1,
                    weekId = w, monthId = m, yearId = y,
                    lastPlayedAt = now,
                )
            )
            db.stats().insertEventId(PlayEventEntity(key = key, at = now, listenedMs = listenedMs))
        }

    suspend fun setFavourite(keys: List<String>, fav: Boolean) {
        keys.forEach { db.stats().ensure(TrackStatsEntity(it)) }
        db.stats().setFavourite(keys, fav, System.currentTimeMillis())
    }

    suspend fun setSpeedPitch(key: String, speed: Float, pitch: Float) {
        db.stats().ensure(TrackStatsEntity(key))
        db.stats().setSpeedPitch(key, speed, pitch)
    }

    // ---------------- queues ----------------

    suspend fun ensureDefaultQueue(): QueueEntity {
        db.queues().queues().firstOrNull()?.let { return it }
        val id = db.queues().insertQueue(QueueEntity(name = "Queue 1", sortOrder = 0))
        return db.queues().queue(id)!!
    }

    suspend fun createQueue(name: String, keys: List<String>, startIndex: Int = 0, startPos: Long = 0): Long =
        db.withTransaction {
            val order = (db.queues().queues().maxOfOrNull { it.sortOrder } ?: -1) + 1
            val id = db.queues().insertQueue(
                QueueEntity(name = name, sortOrder = order, currentIndex = startIndex, currentPositionMs = startPos)
            )
            db.queues().insertItems(keys.mapIndexed { i, k -> QueueItemEntity(id, i, k, i) })
            id
        }

    suspend fun saveQueueItems(id: Long, keys: List<String>, original: List<Int>? = null) {
        db.queues().replaceItems(id, keys.mapIndexed { i, k -> QueueItemEntity(id, i, k, original?.getOrNull(i) ?: i) })
    }

    suspend fun queueKeys(id: Long): List<String> = db.queues().items(id).map { it.trackKey }

    // ---------------- playlists ----------------

    suspend fun createPlaylist(name: String, tracks: List<TrackEntity> = emptyList()): Long = db.withTransaction {
        val id = db.playlists().insert(PlaylistEntity(name = uniquePlaylistName(name)))
        db.playlists().insertItems(tracks.mapIndexed { i, t -> t.toPlaylistItem(id, i) })
        id
    }

    private suspend fun uniquePlaylistName(base: String): String {
        if (db.playlists().byName(base) == null) return base
        var n = 2
        while (db.playlists().byName("$base ($n)") != null) n++
        return "$base ($n)"
    }

    /** Appends tracks; skipDuplicates mirrors the "don't add songs already in playlist" choice. */
    suspend fun addToPlaylist(id: Long, tracks: List<TrackEntity>, skipDuplicates: Boolean = true): Int = db.withTransaction {
        val existing = db.playlists().items(id)
        val have = existing.map { it.trackKey }.toHashSet()
        val toAdd = if (skipDuplicates) tracks.filter { it.key !in have }.distinctBy { it.key } else tracks
        val base = existing.size
        db.playlists().insertItems(toAdd.mapIndexed { i, t -> t.toPlaylistItem(id, base + i) })
        toAdd.size
    }

    suspend fun setPlaylistOrder(id: Long, items: List<PlaylistItemEntity>) {
        db.playlists().replaceItems(id, items.mapIndexed { i, it -> it.copy(playlistId = id, ordinal = i) })
    }

    // ---------------- bookmarks ----------------

    suspend fun addBookmark(key: String, pos: Long, text: String): Long =
        db.misc().insertBookmark(BookmarkEntity(trackKey = key, positionMs = pos, text = text))

    private fun TrackEntity.toPlaylistItem(pid: Long, ordinal: Int) =
        PlaylistItemEntity(pid, ordinal, key, title, artist, album, durationMs)
}
