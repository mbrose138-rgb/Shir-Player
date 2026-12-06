package app.luma.music.playback

import android.media.MediaMetadataRetriever
import android.net.Uri
import app.luma.music.data.db.TrackEntity
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.key.Keyer
import coil.request.Options
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Buffer

/**
 * One song's own artwork. Android's album art is shared by every song it files under the same album
 * (songs with no album tag get grouped by folder), so the mini player and lists could show the wrong
 * picture after a skip. This loads the picture embedded in the song file first, then the album art.
 */
data class SongArt(val path: String, val albumId: Long, val folder: String)

fun TrackEntity.art(): SongArt = SongArt(path, albumId, folder)

class SongArtFetcher(private val data: SongArt, private val options: Options) : Fetcher {
    override suspend fun fetch(): FetchResult = withContext(Dispatchers.IO) {
        val embedded = runCatching {
            val r = MediaMetadataRetriever()
            try { r.setDataSource(data.path); r.embeddedPicture } finally { r.release() }
        }.getOrNull()
        val bytes = embedded ?: options.context.contentResolver
            .openInputStream(Uri.parse("content://media/external/audio/albumart/${data.albumId}"))?.use { it.readBytes() }
            ?: throw java.io.FileNotFoundException("No artwork for ${data.path}")
        SourceResult(ImageSource(Buffer().write(bytes), options.context), null, DataSource.DISK)
    }

    class Factory : Fetcher.Factory<SongArt> {
        override fun create(data: SongArt, options: Options, imageLoader: ImageLoader): Fetcher = SongArtFetcher(data, options)
    }
}

/** Memory-cache key: one entry per song file. */
class SongArtKeyer : Keyer<SongArt> {
    override fun key(data: SongArt, options: Options): String = "songart:" + data.path
}
