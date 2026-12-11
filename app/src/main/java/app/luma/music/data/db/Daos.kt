package app.luma.music.data.db

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** A track joined with its listening stats (stats columns null when never played). */
data class TrackRow(
    @Embedded val track: TrackEntity,
    val playsTotal: Int?,
    val playsWeek: Int?,
    val playsMonth: Int?,
    val playsYear: Int?,
    val weekId: Int?,
    val monthId: Int?,
    val yearId: Int?,
    val lastPlayedAt: Long?,
    val lastPositionMs: Long?,
    val favourite: Boolean?,
)

/** Just enough of a track to tell whether its file changed since the last scan. */
data class TrackFingerprint(val key: String, val mediaId: Long, val sizeBytes: Long, val dateModified: Long)

@Dao
interface TrackDao {
    @Query("SELECT `key`, mediaId, sizeBytes, dateModified FROM tracks WHERE present = 1")
    suspend fun fingerprints(): List<TrackFingerprint>

    @Query(
        """SELECT t.*, s.playsTotal, s.playsWeek, s.playsMonth, s.playsYear, s.weekId, s.monthId, s.yearId, s.lastPlayedAt,
                  s.lastPositionMs, s.favourite
           FROM tracks t LEFT JOIN track_stats s ON s.`key` = t.`key`
           WHERE t.present = 1 AND t.hidden = 0"""
    )
    fun observeLibrary(): Flow<List<TrackRow>>

    @Query("SELECT * FROM tracks WHERE `key` IN (:keys)")
    suspend fun byKeys(keys: List<String>): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE `key` = :key")
    suspend fun byKey(key: String): TrackEntity?

    @Query("SELECT `key` FROM tracks WHERE present = 1")
    suspend fun presentKeys(): List<String>

    @Upsert suspend fun upsertAll(tracks: List<TrackEntity>)

    @Query("UPDATE tracks SET present = 0 WHERE `key` IN (:keys)")
    suspend fun markAbsent(keys: List<String>)

    @Query("UPDATE tracks SET hidden = :hidden WHERE `key` IN (:keys)")
    suspend fun setHidden(keys: List<String>, hidden: Boolean)

    @Query("SELECT COUNT(*) FROM tracks WHERE present = 1")
    suspend fun countPresent(): Int

    @Query("SELECT * FROM tracks WHERE hidden = 1 AND present = 1 ORDER BY title")
    fun observeHidden(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE present = 1")
    suspend fun allPresent(): List<TrackEntity>
}

@Dao
interface StatsDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun ensure(row: TrackStatsEntity)

    @Upsert suspend fun upsert(row: TrackStatsEntity)

    @Upsert suspend fun upsertAll(rows: List<TrackStatsEntity>)

    @Query("SELECT * FROM track_stats WHERE `key` = :key")
    suspend fun get(key: String): TrackStatsEntity?

    @Query("SELECT * FROM track_stats")
    suspend fun all(): List<TrackStatsEntity>

    @Query("UPDATE track_stats SET lastPositionMs = :pos WHERE `key` = :key")
    suspend fun setPosition(key: String, pos: Long)

    @Query("UPDATE track_stats SET favourite = :fav, favouritedAt = :at WHERE `key` IN (:keys)")
    suspend fun setFavourite(keys: List<String>, fav: Boolean, at: Long)

    @Query("UPDATE track_stats SET speed = :speed, pitch = :pitch WHERE `key` = :key")
    suspend fun setSpeedPitch(key: String, speed: Float, pitch: Float)

    @Query("SELECT * FROM track_stats WHERE favourite = 1 ORDER BY favouritedAt")
    fun observeFavourites(): Flow<List<TrackStatsEntity>>

    @Query("SELECT * FROM track_stats WHERE playsTotal > 0 OR lastPlayedAt > 0")
    fun observePlayed(): Flow<List<TrackStatsEntity>>

    @Insert suspend fun insertEvent(e: PlayEventEntity)
    @Insert suspend fun insertEventId(e: PlayEventEntity): Long
    /** The real listening time of a play, filled in when the song stops (the play itself counts earlier). */
    @Query("UPDATE play_events SET listenedMs = :ms WHERE id = :id") suspend fun setEventListened(id: Long, ms: Long)

    @Query("SELECT * FROM play_events WHERE at >= :since ORDER BY at DESC")
    suspend fun eventsSince(since: Long): List<PlayEventEntity>

    @Query("UPDATE track_stats SET playsTotal = 0, playsWeek = 0, playsMonth = 0, playsYear = 0, lastPlayedAt = 0 WHERE `key` IN (:keys)")
    suspend fun resetCounts(keys: List<String>)

    @Query("UPDATE track_stats SET playsTotal = 0, playsWeek = 0, playsMonth = 0, playsYear = 0, lastPlayedAt = 0")
    suspend fun resetAllCounts()

    @Query("DELETE FROM play_events")
    suspend fun clearEvents()

    @Query("DELETE FROM play_events WHERE `key` IN (:keys)")
    suspend fun clearEventsFor(keys: List<String>)

    @Query("SELECT * FROM play_events") suspend fun allEvents(): List<PlayEventEntity>
    @Insert suspend fun insertEvents(e: List<PlayEventEntity>)
}

@Dao
interface QueueDao {
    @Query("SELECT * FROM queues ORDER BY sortOrder, id")
    fun observeQueues(): Flow<List<QueueEntity>>

    @Query("SELECT * FROM queues ORDER BY sortOrder, id")
    suspend fun queues(): List<QueueEntity>

    @Query("SELECT * FROM queues WHERE id = :id")
    suspend fun queue(id: Long): QueueEntity?

    @Insert suspend fun insertQueue(q: QueueEntity): Long

    @Upsert suspend fun upsertQueue(q: QueueEntity)

    @Query("UPDATE queues SET currentIndex = :index, currentPositionMs = :pos WHERE id = :id")
    suspend fun setProgress(id: Long, index: Int, pos: Long)

    @Query("UPDATE queues SET sortOrder = :order WHERE id = :id")
    suspend fun setOrder(id: Long, order: Int)

    @Query("UPDATE queues SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("UPDATE queues SET shuffled = :shuffled WHERE id = :id")
    suspend fun setShuffled(id: Long, shuffled: Boolean)

    @Query("DELETE FROM queues WHERE id = :id")
    suspend fun deleteQueue(id: Long)

    @Query("SELECT * FROM queue_items WHERE queueId = :id ORDER BY ordinal")
    suspend fun items(id: Long): List<QueueItemEntity>

    @Query("SELECT * FROM queue_items WHERE queueId = :id ORDER BY ordinal")
    fun observeItems(id: Long): Flow<List<QueueItemEntity>>

    @Query("DELETE FROM queue_items WHERE queueId = :id")
    suspend fun clearItems(id: Long)

    @Insert suspend fun insertItems(items: List<QueueItemEntity>)

    @Transaction
    suspend fun replaceItems(id: Long, items: List<QueueItemEntity>) {
        clearItems(id)
        if (items.isNotEmpty()) insertItems(items)
    }
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY name COLLATE NOCASE")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists ORDER BY name") suspend fun all(): List<PlaylistEntity>

    @Query("SELECT * FROM playlists WHERE name = :name LIMIT 1")
    suspend fun byName(name: String): PlaylistEntity?

    @Insert suspend fun insert(p: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name, modifiedAt = :at WHERE id = :id")
    suspend fun rename(id: Long, name: String, at: Long)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM playlist_items WHERE playlistId = :id ORDER BY ordinal")
    suspend fun items(id: Long): List<PlaylistItemEntity>

    @Query("SELECT * FROM playlist_items WHERE playlistId = :id ORDER BY ordinal")
    fun observeItems(id: Long): Flow<List<PlaylistItemEntity>>

    @Query("SELECT playlistId, COUNT(DISTINCT trackKey) AS n FROM playlist_items WHERE trackKey IN (:keys) GROUP BY playlistId")
    suspend fun membership(keys: List<String>): List<PlaylistCount>

    @Query("DELETE FROM playlist_items WHERE playlistId = :id AND trackKey IN (:keys)")
    suspend fun removeKeys(id: Long, keys: List<String>)

    @Query("SELECT playlistId, COUNT(*) AS n FROM playlist_items GROUP BY playlistId")
    fun observeCounts(): Flow<List<PlaylistCount>>

    @Query("DELETE FROM playlist_items WHERE playlistId = :id")
    suspend fun clearItems(id: Long)

    @Insert suspend fun insertItems(items: List<PlaylistItemEntity>)

    @Transaction
    suspend fun replaceItems(id: Long, items: List<PlaylistItemEntity>) {
        clearItems(id)
        if (items.isNotEmpty()) insertItems(items)
    }
}

data class PlaylistCount(val playlistId: Long, val n: Int)

@Dao
interface MiscDao {
    @Query("SELECT * FROM bookmarks WHERE trackKey = :key ORDER BY positionMs")
    fun observeBookmarks(key: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE trackKey = :key AND positionMs = :pos AND text = :text LIMIT 1")
    suspend fun findBookmark(key: String, pos: Long, text: String): BookmarkEntity?

    @Insert suspend fun insertBookmark(b: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteBookmark(id: Long)

    @Query("SELECT COUNT(*) FROM bookmarks")
    suspend fun bookmarkCount(): Int

    @Query("SELECT * FROM bookmarks WHERE trackKey = :key ORDER BY positionMs")
    suspend fun bookmarksFor(key: String): List<BookmarkEntity>

    @Query("SELECT * FROM bookmarks") suspend fun allBookmarks(): List<BookmarkEntity>
    @Query("SELECT * FROM audio_devices") suspend fun allDevices(): List<AudioDeviceEntity>

    @Query("SELECT * FROM audio_devices ORDER BY lastSeenAt DESC, name")
    fun observeDevices(): Flow<List<AudioDeviceEntity>>

    @Query("SELECT * FROM audio_devices WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun deviceByName(name: String): AudioDeviceEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDevice(d: AudioDeviceEntity): Long

    @Upsert suspend fun upsertDevice(d: AudioDeviceEntity)

    @Upsert suspend fun upsertRawPrefs(p: List<RawPreferenceEntity>)

    @Query("SELECT COUNT(*) FROM raw_prefs WHERE source = :source")
    suspend fun rawPrefCount(source: String): Int

    @Query("SELECT * FROM imports WHERE sourceHash = :hash")
    suspend fun importRecord(hash: String): ImportRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertImport(r: ImportRecordEntity)
}

@Dao
interface ExtrasDao {
    @Query("SELECT * FROM lyrics WHERE `key` = :key")
    suspend fun lyrics(key: String): LyricsEntity?

    @Upsert suspend fun upsertLyrics(l: LyricsEntity)

    @Query("DELETE FROM lyrics WHERE `key` = :key")
    suspend fun deleteLyrics(key: String)

    @Query("SELECT * FROM track_extras WHERE `key` = :key")
    suspend fun extras(key: String): TrackExtrasEntity?

    @Query("SELECT * FROM track_extras WHERE `key` IN (:keys)")
    suspend fun extrasFor(keys: List<String>): List<TrackExtrasEntity>

    @Upsert suspend fun upsertExtras(e: TrackExtrasEntity)

    @Query("SELECT * FROM lyrics") suspend fun allLyrics(): List<LyricsEntity>
    @Query("SELECT * FROM track_extras") suspend fun allExtras(): List<TrackExtrasEntity>
}

/**
 * Moves everything attached to a song from one key to another when Shir Player renames or moves the
 * file, so play counts, positions, favourites, playlists, queues, notes and lyrics follow it.
 * REPLACE on the primary-key tables keeps the new key's row if one somehow already exists.
 */
@Dao
interface RekeyDao {
    @Query("UPDATE OR REPLACE track_stats SET `key` = :to WHERE `key` = :from") suspend fun stats(from: String, to: String)
    @Query("UPDATE play_events SET `key` = :to WHERE `key` = :from") suspend fun events(from: String, to: String)
    @Query("UPDATE queue_items SET trackKey = :to WHERE trackKey = :from") suspend fun queueItems(from: String, to: String)
    @Query("UPDATE playlist_items SET trackKey = :to WHERE trackKey = :from") suspend fun playlistItems(from: String, to: String)
    @Query("UPDATE bookmarks SET trackKey = :to WHERE trackKey = :from") suspend fun bookmarks(from: String, to: String)
    @Query("UPDATE OR REPLACE lyrics SET `key` = :to WHERE `key` = :from") suspend fun lyrics(from: String, to: String)
    @Query("UPDATE OR REPLACE track_extras SET `key` = :to WHERE `key` = :from") suspend fun extras(from: String, to: String)

    @Transaction
    suspend fun move(from: String, to: String) {
        if (from == to) return
        stats(from, to); events(from, to); queueItems(from, to); playlistItems(from, to); bookmarks(from, to); lyrics(from, to); extras(from, to)
    }
}


/** Plays within a span; a counter from an earlier week, month or year no longer counts. */
fun TrackRow.playsIn(p: app.luma.music.data.PlayPeriod, now: Long = System.currentTimeMillis()): Int = when (p) {
    app.luma.music.data.PlayPeriod.WEEK -> if (weekId == app.luma.music.data.Periods.weekId(now)) playsWeek ?: 0 else 0
    app.luma.music.data.PlayPeriod.MONTH -> if (monthId == app.luma.music.data.Periods.monthId(now)) playsMonth ?: 0 else 0
    app.luma.music.data.PlayPeriod.YEAR -> if (yearId == app.luma.music.data.Periods.yearId(now)) playsYear ?: 0 else 0
    app.luma.music.data.PlayPeriod.ALL -> playsTotal ?: 0
}
