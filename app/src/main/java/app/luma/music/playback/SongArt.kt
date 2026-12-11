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
data class SongArt(val path: String, val albumId: Long, val folder: String, val album: String = "") {
    /**
     * Android files songs with no album tag under an "album" named after their folder, and gives that whole group
     * the picture of whichever song in it has one. So the shared album art is only trusted for a real album tag;
     * otherwise a song without its own picture shows cover.jpg from its folder, or no picture at all.
     */
    val hasRealAlbum: Boolean get() = album.isNotBlank() && album != "<unknown>" && !album.equals(folder.trimEnd('/').substringAfterLast('/'), ignoreCase = true)
}

fun TrackEntity.art(): SongArt = SongArt(path, albumId, folder, album)

class SongArtFetcher(private val data: SongArt, private val options: Options) : Fetcher {
    override suspend fun fetch(): FetchResult = withContext(Dispatchers.IO) {
        val embedded = runCatching {
            val r = MediaMetadataRetriever()
            try { r.setDataSource(data.path); r.embeddedPicture } finally { r.release() }
        }.getOrNull()
        val bytes = embedded ?: (if (data.hasRealAlbum) runCatching { options.context.contentResolver
            .openInputStream(Uri.parse("content://media/external/audio/albumart/${data.albumId}"))?.use { it.readBytes() } }.getOrNull() else null)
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
