package app.luma.music.data

import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.TagOptionSingleton
import org.jaudiotagger.tag.images.AndroidArtwork
import java.io.File
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.coroutines.resume

/** Editable tag fields, in the order the tag editor shows them. */
enum class TagField(val label: String, val key: FieldKey, val multiline: Boolean = false) {
    TITLE("Title", FieldKey.TITLE), ARTIST("Artist", FieldKey.ARTIST), ALBUM("Album", FieldKey.ALBUM),
    ALBUM_ARTIST("Album artist", FieldKey.ALBUM_ARTIST), GENRE("Genre", FieldKey.GENRE), COMPOSER("Composer", FieldKey.COMPOSER),
    YEAR("Year", FieldKey.YEAR), TRACK("Track number", FieldKey.TRACK), TRACK_TOTAL("Track total", FieldKey.TRACK_TOTAL),
    DISC("Disc number", FieldKey.DISC_NO), DISC_TOTAL("Disc total", FieldKey.DISC_TOTAL),
    COMMENT("Comment", FieldKey.COMMENT, true), LYRICS("Lyrics", FieldKey.LYRICS, true),
}

data class TagData(val values: Map<TagField, String>, val hasArtwork: Boolean, val format: String, val rgTrackDb: Float?, val rgAlbumDb: Float?)

sealed interface ArtworkChange {
    data object Keep : ArtworkChange
    data object Remove : ArtworkChange
    data class Replace(val bytes: ByteArray, val mime: String) : ArtworkChange
}

/**
 * Direct file operations. On Android 11+ these need "All files access", the same permission
 * Musicolet asks for before editing tags or moving files. Reading tags needs only the normal
 * music permission.
 */
object AudioFiles {
    init {
        TagOptionSingleton.getInstance().isAndroid = true
        Logger.getLogger("org.jaudiotagger").level = Level.OFF
    }

    fun hasFullAccess(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager()
        else context.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED

    fun fullAccessIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
        else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

    suspend fun readTags(path: String): TagData? = withContext(Dispatchers.IO) {
        runCatching {
            val f = AudioFileIO.read(File(path))
            val tag = f.tag
            val values = TagField.entries.associateWith { fld -> runCatching { tag?.getFirst(fld.key).orEmpty() }.getOrDefault("") }
            var rgT: Float? = null; var rgA: Float? = null
            tag?.fields?.forEach { tf ->
                val s = tf.toString()
                val v = Regex("(-?\\d+(?:\\.\\d+)?)\\s*dB", RegexOption.IGNORE_CASE).find(s)?.groupValues?.get(1)?.toFloatOrNull()
                if (s.contains("REPLAYGAIN_TRACK_GAIN", true)) rgT = v
                if (s.contains("REPLAYGAIN_ALBUM_GAIN", true)) rgA = v
            }
            TagData(values, tag?.firstArtwork != null, f.audioHeader?.format.orEmpty(), rgT, rgA)
        }.getOrNull()
    }

    suspend fun readArtwork(path: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching { AudioFileIO.read(File(path)).tag?.firstArtwork?.binaryData }.getOrNull()
    }

    /** Embedded lyrics (USLT / LYRICS field), or null. */
    suspend fun readEmbeddedLyrics(path: String): String? = withContext(Dispatchers.IO) {
        runCatching { AudioFileIO.read(File(path)).tag?.getFirst(FieldKey.LYRICS) }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    /** "song.lrc" next to "song.mp3" (needs All files access on Android 11+, since .lrc isn't a media file). */
    fun sidecarLrc(path: String): File = File(path.substringBeforeLast('.') + ".lrc")

    suspend fun readSidecarLrc(path: String): String? = withContext(Dispatchers.IO) {
        runCatching { sidecarLrc(path).takeIf { it.canRead() }?.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    suspend fun writeSidecarLrc(context: Context, path: String, text: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val lrc = sidecarLrc(path)
            if (SdCard.isOnSd(lrc.path) && !SdCard.canWriteDirect(lrc.path)) SdCard.writeText(context, lrc.path, text) else lrc.writeText(text)
            scan(context, listOf(lrc.path))
        }
    }

    /**
     * Writes [edits] (null value = leave unchanged, "" = clear) and [art] to every file.
     * Returns the paths that failed with their error.
     */
    suspend fun writeTags(context: Context, paths: List<String>, edits: Map<TagField, String?>, art: ArtworkChange,
                          progress: (Int) -> Unit = {}): Map<String, String> = withContext(Dispatchers.IO) {
        val failed = LinkedHashMap<String, String>()
        paths.forEachIndexed { i, p ->
            runCatching {
                // SD card: edit a copy in the app's cache, then write it back through the card permission
                val viaCard = SdCard.isOnSd(p) && !SdCard.canWriteDirect(p)
                if (viaCard && SdCard.docUri(context, p) == null) error("Allow SD card access first: Settings → Library → SD card access")
                val work = if (viaCard) File(context.cacheDir, "tagedit." + File(p).extension).also { File(p).copyTo(it, overwrite = true) } else File(p)
                val f = AudioFileIO.read(work)
                val tag = f.tagOrCreateAndSetDefault
                edits.forEach { (field, v) ->
                    when {
                        v == null -> Unit
                        v.isEmpty() -> runCatching { tag.deleteField(field.key) }
                        else -> tag.setField(field.key, v)
                    }
                }
                when (art) {
                    ArtworkChange.Keep -> Unit
                    ArtworkChange.Remove -> tag.deleteArtworkField()
                    is ArtworkChange.Replace -> {
                        tag.deleteArtworkField()
                        val a = AndroidArtwork()
                        a.binaryData = art.bytes; a.mimeType = art.mime; a.pictureType = 3
                        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        android.graphics.BitmapFactory.decodeByteArray(art.bytes, 0, art.bytes.size, o)
                        a.width = o.outWidth; a.height = o.outHeight
                        tag.setField(a)
                    }
                }
                f.commit()
                if (viaCard) { SdCard.writeFrom(context, p, work); work.delete() }
            }.onFailure { failed[p] = it.message ?: it.javaClass.simpleName }
            withContext(Dispatchers.Main) { progress(i + 1) }
        }
        scan(context, paths)
        failed
    }

    suspend fun rename(context: Context, path: String, newBaseName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val src = File(path)
            val clean = newBaseName.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
            require(clean.isNotEmpty()) { "Enter a file name" }
            val dst = File(src.parentFile, clean + "." + src.extension)
            require(!dst.exists()) { "A file with that name already exists" }
            if (SdCard.isOnSd(path) && !SdCard.canWriteDirect(path)) {
                SdCard.rename(context, path, dst.name)
                sidecarLrc(path).takeIf { it.exists() }?.let { SdCard.rename(context, it.path, sidecarLrc(dst.path).name) }
            } else {
                check(src.renameTo(dst)) { "Android refused to rename the file" }
                sidecarLrc(path).takeIf { it.exists() }?.renameTo(sidecarLrc(dst.path))
            }
            scan(context, listOf(path, dst.path)); dst.path
        }
    }

    /** Copies or moves files into [folder]. Returns the number done and any errors. */
    data class CopyResult(val ok: Int, val errors: List<String>, val moved: List<Pair<String, String>>)

    suspend fun copyOrMove(context: Context, paths: List<String>, folder: String, move: Boolean): CopyResult = withContext(Dispatchers.IO) {
        val dir = File(folder); var ok = 0; val errors = ArrayList<String>(); val touched = ArrayList<String>(); val moved = ArrayList<Pair<String, String>>()
        runCatching { dir.mkdirs() }
        paths.forEach { p ->
            runCatching {
                val src = File(p); var dst = File(dir, src.name); var n = 2
                while (dst.exists()) { dst = File(dir, "${src.nameWithoutExtension} ($n).${src.extension}"); n++ }
                val toCard = SdCard.isOnSd(dst.path) && !SdCard.canWriteDirect(dst.path)
                val fromCard = SdCard.isOnSd(p) && !SdCard.canWriteDirect(p)
                if (move && !toCard && !fromCard && src.renameTo(dst)) Unit else {
                    if (toCard) SdCard.copyTo(context, p, dst.path) else src.copyTo(dst)
                    if (move) { if (fromCard) SdCard.delete(context, p) else check(src.delete()) { "Copied, but couldn't delete the original" } }
                }
                touched += p; touched += dst.path; ok++; moved += p to dst.path
            }.onFailure { errors += "${File(p).name}: ${it.message}" }
        }
        scan(context, touched); CopyResult(ok, errors, moved)
    }

    /** Renames a folder in place. Returns the new folder path and each song's old → new path. */
    suspend fun renameFolder(context: Context, folder: String, newName: String, songPaths: List<String>): Result<Pair<String, List<Pair<String, String>>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val src = File(folder)
                val clean = newName.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
                require(clean.isNotEmpty()) { "Enter a folder name" }
                val dst = File(src.parentFile, clean)
                require(!dst.exists()) { "A folder with that name already exists" }
                if (SdCard.isOnSd(folder) && !SdCard.canWriteDirect(folder)) SdCard.rename(context, folder, clean)
                else check(src.renameTo(dst)) { "Android refused to rename the folder" }
                val moved = songPaths.map { it to dst.path + it.removePrefix(src.path) }
                scan(context, moved.flatMap { listOf(it.first, it.second) })
                dst.path to moved
            }
        }

    suspend fun scan(context: Context, paths: List<String>) {
        if (paths.isEmpty()) return
        suspendCancellableCoroutine { c ->
            var left = paths.size
            MediaScannerConnection.scanFile(context, paths.toTypedArray(), null) { _, _ -> if (--left == 0 && c.isActive) c.resume(Unit) }
        }
    }
}
