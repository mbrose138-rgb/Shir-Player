package app.luma.music.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TrackEntity::class, TrackStatsEntity::class, PlayEventEntity::class,
        QueueEntity::class, QueueItemEntity::class,
        PlaylistEntity::class, PlaylistItemEntity::class,
        BookmarkEntity::class, AudioDeviceEntity::class,
        RawPreferenceEntity::class, ImportRecordEntity::class,
        LyricsEntity::class, TrackExtrasEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class LumaDatabase : RoomDatabase() {
    abstract fun tracks(): TrackDao
    abstract fun stats(): StatsDao
    abstract fun queues(): QueueDao
    abstract fun rekey(): RekeyDao
    abstract fun playlists(): PlaylistDao
    abstract fun misc(): MiscDao
    abstract fun extras(): ExtrasDao

    companion object {
        fun build(context: Context): LumaDatabase =
            Room.databaseBuilder(context, LumaDatabase::class.java, "luma.db").build()
    }
}
