package app.luma.music.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.view.KeyEvent
import android.widget.RemoteViews
import androidx.palette.graphics.Palette
import app.luma.music.LumaApp
import app.luma.music.MainActivity
import app.luma.music.R
import app.luma.music.data.AppSettings
import app.luma.music.data.WidgetTheme
import app.luma.music.data.db.TrackEntity
import app.luma.music.playback.PlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 4x1 widget. */
class SmallWidget : BaseWidget()
/** 4x2 (resizable) widget with favourite button and larger artwork. */
class LargeWidget : BaseWidget()

open class BaseWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = ShirWidgets.refresh(context)
    override fun onEnabled(context: Context) = ShirWidgets.refresh(context)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_FAV) {
            val c = (context.applicationContext as LumaApp).container
            val key = c.engine.state.value.track?.key ?: return
            val pending = goAsync()
            ShirWidgets.scope.launch {
                try { val fav = c.db.stats().get(key)?.favourite == true; c.repo.setFavourite(listOf(key), !fav) } finally { pending.finish() }
            }
            return
        }
        super.onReceive(context, intent)
    }

    companion object { const val ACTION_FAV = "shir.widget.FAV" }
}

/**
 * Pushes the now-playing state to every widget. Buttons go to the media service as media-button
 * intents (flagged so Next/Previous always skip there, whatever the headset "seek" setting is);
 * Android exempts widget taps from background-start limits, so play works with the app closed.
 */
object ShirWidgets {
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    const val EXTRA_FROM_WIDGET = "shir.fromWidget"

    private data class View(val track: TrackEntity?, val playing: Boolean, val fav: Boolean, val s: AppSettings)
    @Volatile private var last: View? = null
    private var artKey: String? = null
    private var art: Bitmap? = null
    private var artColour: Int? = null

    /** Called once from the app container: keep widgets in step with playback, favourites and settings. */
    fun start(context: Context) {
        val app = context.applicationContext
        val c = (app as LumaApp).container
        scope.launch {
            val now = c.engine.state.map { it.track to it.isPlaying }.distinctUntilChanged()
            combine(now, c.db.stats().observeFavourites(), c.settings.flow) { (t, playing), favs, s ->
                View(t, playing, t != null && favs.any { it.key == t.key }, s)
            }.distinctUntilChanged().collect { v -> last = v; push(app, v) }
        }
    }

    fun refresh(context: Context) {
        val app = context.applicationContext
        val v = last ?: run {
            val c = (app as LumaApp).container
            View(c.engine.state.value.track, c.engine.state.value.isPlaying, false, c.engine.currentSettings())
        }
        scope.launch { push(app, v) }
    }

    private suspend fun push(context: Context, v: View) {
        val mgr = AppWidgetManager.getInstance(context)
        val small = mgr.getAppWidgetIds(ComponentName(context, SmallWidget::class.java))
        val large = mgr.getAppWidgetIds(ComponentName(context, LargeWidget::class.java))
        if (small.isEmpty() && large.isEmpty()) return
        val t = v.track
        if (t?.key != artKey) {
            artKey = t?.key
            art = if (t != null && v.s.widgetShowArtwork) withContext(Dispatchers.IO) { loadSquareArt(context, t) } else null
            artColour = art?.let { b -> withContext(Dispatchers.Default) { Palette.from(b).generate().let { it.getDarkMutedColor(it.getMutedColor(0xFF2B2B2B.toInt())) } } }
        }
        if (small.isNotEmpty()) mgr.updateAppWidget(small, build(context, R.layout.widget_small, v))
        if (large.isNotEmpty()) mgr.updateAppWidget(large, build(context, R.layout.widget_large, v))
    }

    private fun build(context: Context, layout: Int, v: View): RemoteViews {
        val rv = RemoteViews(context.packageName, layout)
        val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val (bg, fg) = when (v.s.widgetTheme) {
            WidgetTheme.LIGHT -> 0xFFF3F1F6.toInt() to 0xFF1B1B1F.toInt()
            WidgetTheme.DARK -> 0xFF1E1E22.toInt() to Color.WHITE
            WidgetTheme.ARTWORK_COLOUR -> (artColour ?: 0xFF2B2B2B.toInt()) to Color.WHITE
            WidgetTheme.SYSTEM -> if (night) 0xFF1E1E22.toInt() to Color.WHITE else 0xFFF3F1F6.toInt() to 0xFF1B1B1F.toInt()
        }
        rv.setInt(R.id.w_bg, "setColorFilter", bg)
        rv.setInt(R.id.w_bg, "setImageAlpha", (v.s.widgetOpacity.coerceIn(0, 100) * 255 / 100))
        rv.setTextColor(R.id.w_title, fg); rv.setTextColor(R.id.w_artist, fg)
        listOf(R.id.w_prev, R.id.w_play, R.id.w_next).forEach { rv.setInt(it, "setColorFilter", fg) }
        if (layout == R.layout.widget_large) rv.setInt(R.id.w_fav, "setColorFilter", fg)

        val t = v.track
        rv.setTextViewText(R.id.w_title, t?.title ?: "Shir Player")
        rv.setTextViewText(R.id.w_artist, t?.artist?.ifEmpty { "Unknown artist" } ?: "Tap play to start")
        val a = art
        if (a != null) rv.setImageViewBitmap(R.id.w_art, a) else { rv.setImageViewResource(R.id.w_art, R.drawable.wi_note); rv.setInt(R.id.w_art, "setColorFilter", fg) }
        if (a != null) rv.setInt(R.id.w_art, "setColorFilter", 0)
        rv.setViewVisibility(R.id.w_art, if (v.s.widgetShowArtwork) android.view.View.VISIBLE else android.view.View.GONE)
        rv.setImageViewResource(R.id.w_play, if (v.playing) R.drawable.wi_pause else R.drawable.wi_play)

        rv.setOnClickPendingIntent(R.id.w_play, mediaKey(context, if (v.playing) KeyEvent.KEYCODE_MEDIA_PAUSE else KeyEvent.KEYCODE_MEDIA_PLAY))
        rv.setOnClickPendingIntent(R.id.w_next, mediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT))
        rv.setOnClickPendingIntent(R.id.w_prev, mediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS))
        val open = PendingIntent.getActivity(context, 10, Intent(context, MainActivity::class.java)
            .setAction(MainActivity.ACTION_OPEN).putExtra("kind", "PLAYING").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        rv.setOnClickPendingIntent(R.id.w_root, open)
        rv.setOnClickPendingIntent(R.id.w_art, open)
        if (layout == R.layout.widget_large) {
            rv.setImageViewResource(R.id.w_fav, if (v.fav) R.drawable.wi_fav else R.drawable.wi_fav_off)
            rv.setOnClickPendingIntent(R.id.w_fav, PendingIntent.getBroadcast(context, 11,
                Intent(context, LargeWidget::class.java).setAction(BaseWidget.ACTION_FAV), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
        return rv
    }

    private fun mediaKey(context: Context, code: Int): PendingIntent {
        val i = Intent(Intent.ACTION_MEDIA_BUTTON).setComponent(ComponentName(context, PlaybackService::class.java))
            .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, code)).putExtra(EXTRA_FROM_WIDGET, true)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        return if (Build.VERSION.SDK_INT >= 26) PendingIntent.getForegroundService(context, code, i, flags)
        else PendingIntent.getService(context, code, i, flags)
    }

    /** Embedded cover, else the album art MediaStore keeps; centre-cropped to a square so nothing is stretched. */
    private fun loadSquareArt(context: Context, t: TrackEntity): Bitmap? {
        val raw: Bitmap? = runCatching {
            MediaMetadataRetriever().run {
                try {
                    if (t.uri.isNotEmpty()) setDataSource(context, Uri.parse(t.uri)) else setDataSource(t.path)
                    embeddedPicture?.let { bytes ->
                        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
                        o.inSampleSize = sample(o.outWidth, o.outHeight, 320); o.inJustDecodeBounds = false
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
                    }
                } finally { release() }
            }
        }.getOrNull() ?: runCatching {
            if (Build.VERSION.SDK_INT >= 29) context.contentResolver.loadThumbnail(Uri.parse(t.uri), android.util.Size(320, 320), null)
            else context.contentResolver.openInputStream(Uri.parse("content://media/external/audio/albumart/${t.albumId}"))?.use { BitmapFactory.decodeStream(it) }
        }.getOrNull()
        raw ?: return null
        val side = minOf(raw.width, raw.height)
        val sq = Bitmap.createBitmap(raw, (raw.width - side) / 2, (raw.height - side) / 2, side, side)
        // Keep it small: RemoteViews bitmaps go through a size-limited binder transaction.
        return if (side > 320) Bitmap.createScaledBitmap(sq, 320, 320, true) else sq
    }

    private fun sample(w: Int, h: Int, target: Int): Int { var s = 1; while (w / (s * 2) >= target && h / (s * 2) >= target) s *= 2; return s }
}
