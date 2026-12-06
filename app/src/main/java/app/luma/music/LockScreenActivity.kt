package app.luma.music

import android.app.KeyguardManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.luma.music.playback.art
import app.luma.music.playback.artUri
import app.luma.music.ui.Artwork
import app.luma.music.ui.theme.LumaTheme
import coil.compose.AsyncImage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Shir Player's own lock screen: shows over the keyguard while music plays. Swipe up / Back to leave. */
class LockScreenActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        enableEdgeToEdge()
        val c = (application as LumaApp).container
        setContent {
            val settings by c.settings.flow.collectAsStateWithLifecycle(app.luma.music.data.AppSettings())
            val s by c.engine.state.collectAsStateWithLifecycle()
            LumaTheme(settings.theme, settings.colorTheme) {
                LockScreen(s, onPlay = { c.engine.togglePlay() }, onNext = { c.engine.next() }, onPrev = { c.engine.previous() },
                    onSeek = { c.engine.seekTo(it) }, onClose = { unlockAndFinish() }, big = settings.lockScreenLargeButtons)
            }
        }
    }

    private fun unlockAndFinish() {
        val km = getSystemService(KeyguardManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && km?.isKeyguardLocked == true) km.requestDismissKeyguard(this, null)
        finish()
    }
}

private fun fmt(ms: Long): String { val t = (ms / 1000).coerceAtLeast(0); return "%d:%02d".format(t / 60, t % 60) }

@Composable
private fun LockScreen(s: app.luma.music.playback.NowPlaying, onPlay: () -> Unit, onNext: () -> Unit, onPrev: () -> Unit, onSeek: (Long) -> Unit, onClose: () -> Unit, big: Boolean = false) {
    // Large buttons: easier to hit while walking or cycling
    val side = if (big) 76.dp else 52.dp; val mid = if (big) 104.dp else 68.dp
    val cs = MaterialTheme.colorScheme
    val t = s.track
    var drag by remember { mutableStateOf<Float?>(null) }
    var now by remember { mutableStateOf(Date()) }
    androidx.compose.runtime.LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(15_000); now = Date() } }
    var lift by remember { mutableStateOf(0f) }
    Box(Modifier.fillMaxSize().background(cs.background)
        .pointerInput(Unit) {
            detectVerticalDragGestures(
                onDragStart = { lift = 0f },
                onDragEnd = { if (lift < -300f) onClose() else lift = 0f },
                onDragCancel = { lift = 0f },
            ) { _, dy -> lift = (lift + dy).coerceAtMost(0f) }
        }
        .graphicsLayer { translationY = lift * 0.6f; alpha = 1f + lift / 1500f }) {
        if (t != null) AsyncImage(t.art(), null, Modifier.fillMaxSize().blur(48.dp).alpha(0.35f), contentScale = ContentScale.Crop)
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(16.dp))
            Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(now), fontSize = 56.sp, color = cs.onBackground)
            Text(SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(now), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Artwork(t?.art(), Modifier.fillMaxWidth(if (big) 0.55f else 0.78f), shape = RoundedCornerShape(28.dp))
            Spacer(Modifier.height(16.dp))
            Text(t?.title ?: "Nothing playing", style = MaterialTheme.typography.titleLarge, color = cs.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Text(t?.artist.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val dur = s.durationMs.coerceAtLeast(1)
            Slider(drag ?: (s.positionMs.toFloat() / dur), { drag = it }, Modifier.fillMaxWidth(),
                onValueChangeFinished = { drag?.let { onSeek((it * dur).toLong()) }; drag = null })
            Row(Modifier.fillMaxWidth()) {
                Text(fmt(s.positionMs), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text(fmt(s.durationMs), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onPrev, Modifier.size(side)) { Icon(Icons.Rounded.SkipPrevious, "Previous", Modifier.size(side * 0.62f), tint = cs.onBackground) }
                Box(Modifier.size(mid).clip(CircleShape).background(cs.primary), contentAlignment = Alignment.Center) {
                    IconButton(onPlay, Modifier.size(mid)) { Icon(if (s.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (s.isPlaying) "Pause" else "Play", Modifier.size(mid * 0.53f), tint = cs.onPrimary) }
                }
                IconButton(onNext, Modifier.size(side)) { Icon(Icons.Rounded.SkipNext, "Next", Modifier.size(side * 0.62f), tint = cs.onBackground) }
            }
            Icon(Icons.Rounded.KeyboardArrowUp, "Swipe up to unlock", tint = cs.onSurfaceVariant)
            Text("Swipe up to unlock", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
        }
    }
}
