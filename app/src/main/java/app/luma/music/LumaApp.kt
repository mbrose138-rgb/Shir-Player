package app.luma.music

import app.luma.music.data.LyricsRepository
import android.app.Application
import app.luma.music.backup.MusicoletImporter
import app.luma.music.data.MediaScanner
import app.luma.music.data.Repository
import app.luma.music.data.SettingsRepository
import app.luma.music.data.db.LumaDatabase
import app.luma.music.playback.PlaybackEngine

class AppContainer(app: Application) {
    val db = LumaDatabase.build(app)
    val settings = SettingsRepository(app)
    val repo = Repository(db)
    val scanner = MediaScanner(app, db)
    val importer = MusicoletImporter(app, db)
    val lyrics = LyricsRepository(db)
    val engine: PlaybackEngine by lazy { PlaybackEngine(app, repo, settings) }
}

class LumaApp : Application(), coil.ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        container = AppContainer(this)
        container.engine // build the player on the main thread now
        app.luma.music.widget.ShirWidgets.start(this)
        app.luma.music.work.AutoBackupWorker.ensureScheduled(this)
    }

    /** Image loader that understands SongArt (each song's own embedded artwork). */
    override fun newImageLoader(): coil.ImageLoader = coil.ImageLoader.Builder(this)
        // Capped caches so artwork never takes over the phone's memory or storage
        .memoryCache { coil.memory.MemoryCache.Builder(this).maxSizePercent(0.15).build() }
        .diskCache { coil.disk.DiskCache.Builder().directory(cacheDir.resolve("artwork")).maxSizeBytes(64L * 1024 * 1024).build() }
        .components {
            add(app.luma.music.playback.SongArtFetcher.Factory())
            add(app.luma.music.playback.SongArtKeyer())
        }
        .build()
}
