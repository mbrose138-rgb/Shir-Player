package app.luma.music.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Identity: every track is keyed by [TrackEntity.key], a normalised storage-relative path
 * (see TrackKeys). It survives SD-card renames (external_sd -> 1234-ABCD) and lets imported
 * Musicolet stats attach to files scanned on the new device.
 */
@Entity(tableName = "tracks", indices = [Index("album"), Index("artist"), Index("folder")])
data class TrackEntity(
    @PrimaryKey val key: String,
    val mediaId: Long,
    val uri: String,
    val path: String,
    val folder: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val genre: String,
    val composer: String,
    val year: Int,
    val durationMs: Long,
    val trackNo: Int,
    val discNo: Int,
    val albumId: Long,
    val mimeType: String,
    val sizeBytes: Long,
    val dateAdded: Long,
    val dateModified: Long,
    val present: Boolean = true,
    val hidden: Boolean = false,
)

/** Per-track listening state. Exists independently of TrackEntity so data for missing files is kept. */
@Entity(tableName = "track_stats")
data class TrackStatsEntity(
    @PrimaryKey val key: String,
    val lastPositionMs: Long = 0,
    val lastPlayedAt: Long = 0,
    val playsTotal: Int = 0,
    val playsWeek: Int = 0,
    val playsMonth: Int = 0,
    val playsYear: Int = 0,
    /** Period identifiers (e.g. 2026W48, 202611, 2026) the period counters belong to. */
    val weekId: Int = 0,
    val monthId: Int = 0,
    val yearId: Int = 0,
    val favourite: Boolean = false,
    val favouritedAt: Long = 0,
    /** Per-track tempo/pitch; 0 = use global. */
    val speed: Float = 0f,
    val pitch: Float = 0f,
    val rating: Int = 0,
    // Fallback metadata for tracks whose file isn't on this device (from imports)
    val metaTitle: String = "",
    val metaArtist: String = "",
    val metaAlbum: String = "",
    val metaDurationMs: Long = 0,
)

@Entity(tableName = "play_events", indices = [Index("key"), Index("at")])
data class PlayEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val key: String,
    val at: Long,
    val listenedMs: Long,
)

@Entity(tableName = "queues")
data class QueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sortOrder: Int,
    val currentIndex: Int = 0,
    val currentPositionMs: Long = 0,
    val shuffled: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "queue_items",
    primaryKeys = ["queueId", "ordinal"],
    indices = [Index("trackKey")],
)
data class QueueItemEntity(
    val queueId: Long,
    val ordinal: Int,
    val trackKey: String,
    /** Position in the queue before it was shuffled, for un-shuffle. */
    val originalOrdinal: Int,
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val modifiedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "playlist_items", primaryKeys = ["playlistId", "ordinal"], indices = [Index("trackKey")])
data class PlaylistItemEntity(
    val playlistId: Long,
    val ordinal: Int,
    val trackKey: String,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0,
)

@Entity(tableName = "bookmarks", indices = [Index("trackKey")])
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trackKey: String,
    val positionMs: Long,
    val text: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "audio_devices", indices = [Index(value = ["name"], unique = true)])
data class AudioDeviceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Musicolet COL_TYPE preserved verbatim; our own detections store the Android AudioDeviceInfo type. */
    val type: Int,
    /** JSON: {"enabled":true,"bands":[mB...],"preset":-1}. Empty = none. */
    val eqJson: String = "",
    val lastSeenAt: Long = 0,
)

/** Unmapped preferences preserved verbatim from an import, for later mapping. */
@Entity(tableName = "raw_prefs", primaryKeys = ["source", "store", "key"])
data class RawPreferenceEntity(
    val source: String,
    val store: String,
    val key: String,
    val type: String,
    val value: String,
    val mappedTo: String = "",
)

/** Import ledger: same backup imported twice is detected via its content hash. */
@Entity(tableName = "imports")
data class ImportRecordEntity(
    @PrimaryKey val sourceHash: String,
    val importedAt: Long,
    val report: String,
)

/** User-created or imported lyrics (LRC or plain text) for a track. */
@Entity(tableName = "lyrics")
data class LyricsEntity(
    @PrimaryKey val key: String,
    val text: String,
    val modifiedAt: Long = System.currentTimeMillis(),
)

/**
 * Per-track extras: chosen lyrics source (Musicolet 6.9 "different source for each song") and
 * ReplayGain values read from tags or calculated (dB; NaN = unknown).
 */
@Entity(tableName = "track_extras")
data class TrackExtrasEntity(
    @PrimaryKey val key: String,
    val lyricsSource: String = "AUTO",
    val rgTrackDb: Float = Float.NaN,
    val rgAlbumDb: Float = Float.NaN,
    val rgPeak: Float = Float.NaN,
)
