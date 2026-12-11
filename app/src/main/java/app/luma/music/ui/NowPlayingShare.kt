package app.luma.music.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.text.TextUtils
import android.widget.Toast
import androidx.core.content.FileProvider
import app.luma.music.data.AudioFiles
import app.luma.music.data.db.TrackEntity
import app.luma.music.playback.artUri
import app.luma.music.playback.art
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Draws a 1080x1350 "Now playing" card (artwork, title, artist, album) and opens the share sheet. */
fun shareNowPlaying(context: Context, t: TrackEntity) {
    CoroutineScope(Dispatchers.Main).launch {
        val file = withContext(Dispatchers.IO) { runCatching { renderCard(context, t) }.getOrNull() }
        if (file == null) { Toast.makeText(context, "Couldn't make the picture", Toast.LENGTH_SHORT).show(); return@launch }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "Now playing: ${t.title} - ${t.artist}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Share Now Playing").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private suspend fun renderCard(context: Context, t: TrackEntity): File {
    val bytes = AudioFiles.readArtwork(t.path)
        ?: if (!t.art().hasRealAlbum) null else runCatching { context.contentResolver.openInputStream(t.artUri())?.use { it.readBytes() } }.getOrNull()
    val art = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    val w = 1080; val h = 1350
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    // Background: dark gradient
    p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), Color.parseColor("#26323A"), Color.parseColor("#0E1316"), Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null
    // Artwork: centre-cropped square with rounded corners
    val side = 840; val left = (w - side) / 2f; val top = 90f
    val box = android.graphics.RectF(left, top, left + side, top + side)
    if (art != null) {
        val s = minOf(art.width, art.height)
        val src = android.graphics.Rect((art.width - s) / 2, (art.height - s) / 2, (art.width + s) / 2, (art.height + s) / 2)
        val layer = c.saveLayer(box, null)
        c.drawRoundRect(box, 48f, 48f, p.apply { color = Color.WHITE })
        p.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
        c.drawBitmap(art, src, box, p)
        p.xfermode = null
        c.restoreToCount(layer)
    } else {
        p.color = Color.parseColor("#3A4A54"); c.drawRoundRect(box, 48f, 48f, p)
    }
    // Text
    fun line(text: String, y: Float, size: Float, color: Int, bold: Boolean) {
        val tp = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; textSize = size; isFakeBoldText = bold; textAlign = Paint.Align.CENTER
        }
        val shown = TextUtils.ellipsize(text, tp, w - 160f, TextUtils.TruncateAt.END).toString()
        c.drawText(shown, w / 2f, y, tp)
    }
    line(t.title, 1040f, 62f, Color.WHITE, true)
    line(t.artist.ifEmpty { "Unknown artist" }, 1115f, 44f, Color.parseColor("#C5D1D8"), false)
    if (t.album.isNotEmpty()) line(t.album, 1180f, 36f, Color.parseColor("#8FA0AA"), false)
    line("Shir Player", 1290f, 32f, Color.parseColor("#6F8089"), true)

    val dir = File(context.cacheDir, "share").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val out = File(dir, "now-playing.png")
    out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    bmp.recycle()
    return out
}
