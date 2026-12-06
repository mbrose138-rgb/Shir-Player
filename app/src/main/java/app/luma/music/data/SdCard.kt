package app.luma.music.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File

/**
 * Writing to a removable SD card. Android doesn't let apps write there with normal file paths, so the user
 * gives Shir Player access to the card once (Android's folder picker → pick the card itself). After that,
 * tag edits, renames, .lrc files, copies, moves and deletes on the card go through that permission.
 */
object SdCard {
    /** True for paths on a removable card, e.g. /storage/1A2B-3C4D/Music/song.mp3. */
    fun isOnSd(path: String): Boolean =
        path.startsWith("/storage/") && !path.startsWith("/storage/emulated/") && !path.startsWith("/storage/self/")

    private fun volumeId(path: String) = path.removePrefix("/storage/").substringBefore('/')
    private fun relative(path: String) = path.removePrefix("/storage/").substringAfter('/', "")

    /** Can this path be written with the normal file API (internal storage with all-files access)? */
    fun canWriteDirect(path: String): Boolean {
        val f = File(path)
        return if (f.exists()) f.canWrite() else f.parentFile?.canWrite() == true
    }

    /** True when the file is on a card Shir Player hasn't been given access to yet. */
    fun needsAccess(context: Context, path: String): Boolean = isOnSd(path) && !canWriteDirect(path) && treeFor(context, path) == null

    /** Any SD card in the phone that we can't write to yet. */
    fun anyCardWithoutAccess(context: Context): Boolean =
        context.getExternalFilesDirs(null).drop(1).filterNotNull().any { dir ->
            val vol = dir.path.removePrefix("/storage/").substringBefore('/')
            treeFor(context, "/storage/$vol/x") == null
        }

    private fun treeFor(context: Context, path: String): Uri? {
        val vol = volumeId(path)
        return context.contentResolver.persistedUriPermissions.firstOrNull { p ->
            p.isWritePermission && runCatching { DocumentsContract.getTreeDocumentId(p.uri) }.getOrNull()?.let { id -> id == "$vol:" || id.startsWith("$vol:") } == true
        }?.uri
    }

    /** The card's document for [path], or null when there's no access. */
    fun docUri(context: Context, path: String): Uri? {
        val tree = treeFor(context, path) ?: return null
        return DocumentsContract.buildDocumentUriUsingTree(tree, volumeId(path) + ":" + relative(path))
    }

    /** Opens Android's folder picker; the user picks the SD card. */
    fun accessIntent(): Intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)

    /** Keeps the permission the user just gave (survives restarts). */
    fun keepAccess(context: Context, uri: Uri): Boolean = runCatching {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    }.isSuccess

    private fun needDoc(context: Context, path: String): Uri =
        docUri(context, path) ?: error("Allow SD card access first: Settings → Library → SD card access")

    /** Replaces the file's contents. */
    fun writeBytes(context: Context, path: String, bytes: ByteArray) {
        context.contentResolver.openOutputStream(needDoc(context, path), "wt")!!.use { it.write(bytes) }
    }

    /** Copies a local file over the card file. */
    fun writeFrom(context: Context, path: String, from: File) {
        context.contentResolver.openOutputStream(needDoc(context, path), "wt")!!.use { out -> from.inputStream().use { it.copyTo(out) } }
    }

    /** Creates the file if needed, then writes [text]. */
    fun writeText(context: Context, path: String, text: String) {
        if (!File(path).exists()) create(context, path)
        writeBytes(context, path, text.toByteArray())
    }

    /** Creates an empty file at [path] (its folder must exist). */
    fun create(context: Context, path: String): Uri {
        val parent = needDoc(context, path.substringBeforeLast('/'))
        return DocumentsContract.createDocument(context.contentResolver, parent, "application/octet-stream", path.substringAfterLast('/'))
            ?: error("Couldn't create ${path.substringAfterLast('/')}")
    }

    /** Renames in place; returns the new path. */
    fun rename(context: Context, path: String, newName: String): String {
        DocumentsContract.renameDocument(context.contentResolver, needDoc(context, path), newName) ?: error("Android refused to rename it")
        return path.substringBeforeLast('/') + "/" + newName
    }

    fun delete(context: Context, path: String) {
        check(DocumentsContract.deleteDocument(context.contentResolver, needDoc(context, path))) { "Couldn't delete ${path.substringAfterLast('/')}" }
    }

    /** Copies [src] (anywhere) to [dst] on the card. */
    fun copyTo(context: Context, src: String, dst: String) {
        create(context, dst)
        context.contentResolver.openOutputStream(needDoc(context, dst), "wt")!!.use { out -> File(src).inputStream().use { it.copyTo(out) } }
    }
}
