package app.luma.music.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/**
 * Pixel-style seek bar. Wavy: the played part is a sine squiggle that moves while playing and
 * flattens when paused; the rest is a straight line ending in a dot. Straight: plain rounded bar.
 * [onSeek] fires once when the finger lifts (no seek spam while dragging).
 */
@Composable
fun PlayerSeekBar(
    fraction: Float,
    wavy: Boolean,
    playing: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    onScrub: (Float?) -> Unit,
    onSeek: (Float) -> Unit,
) {
    var drag by remember { mutableStateOf<Float?>(null) }
    val shown = (drag ?: fraction).coerceIn(0f, 1f)
    val amp by animateFloatAsState(if (wavy && playing && drag == null) 1f else 0f, tween(400), label = "amp")
    val phase by rememberInfiniteTransition(label = "wave").animateFloat(
        0f, (2 * PI).toFloat(), infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "phase",
    )
    Canvas(
        modifier.fillMaxWidth().height(32.dp)
            .pointerInput(Unit) { detectTapGestures { o -> onSeek((o.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) {
                // Drag away from the bar (about 70 dp up or down) and let go to cancel the seek (Musicolet 6.x)
                val cancelPx = 70.dp.toPx()
                var cancelled = false
                detectHorizontalDragGestures(
                    onDragStart = { o -> cancelled = false; drag = (o.x / size.width).coerceIn(0f, 1f); onScrub(drag) },
                    onDragEnd = { if (!cancelled) drag?.let(onSeek); drag = null; onScrub(null) },
                    onDragCancel = { drag = null; onScrub(null) },
                ) { change, _ ->
                    cancelled = kotlin.math.abs(change.position.y - size.height / 2f) > cancelPx
                    drag = if (cancelled) drag else (change.position.x / size.width).coerceIn(0f, 1f)
                    onScrub(drag)
                }
            },
    ) {
        val w = size.width; val cy = size.height / 2
        val stroke = 4.dp.toPx(); val x = w * shown
        val gap = 6.dp.toPx()
        // remaining (straight, faint)
        if (x + gap < w) drawLine(color.copy(alpha = 0.28f), Offset(x + gap, cy), Offset(w, cy), stroke, StrokeCap.Round)
        drawCircle(color.copy(alpha = 0.6f), 2.dp.toPx(), Offset(w - 1.dp.toPx(), cy))
        // played part
        if (amp > 0.01f) {
            val a = 4.dp.toPx() * amp; val wl = 26.dp.toPx()
            val p = Path().apply {
                moveTo(0f, cy + a * sin(phase))
                var px = 0f
                while (px < x) { px = (px + 2f).coerceAtMost(x); lineTo(px, cy + a * sin(phase + px / wl * 2 * PI.toFloat())) }
            }
            drawPath(p, color, style = Stroke(stroke, cap = StrokeCap.Round))
        } else if (x > 0f) drawLine(color, Offset(0f, cy), Offset(x, cy), stroke, StrokeCap.Round)
        // thumb: a short vertical pill like Pixel's
        drawLine(color, Offset(x, cy - 9.dp.toPx()), Offset(x, cy + 9.dp.toPx()), 5.dp.toPx(), StrokeCap.Round)
    }
}
