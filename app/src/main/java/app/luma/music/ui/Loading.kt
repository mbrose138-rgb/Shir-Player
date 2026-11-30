package app.luma.music.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * Pixel-style loaders, drawn directly so they don't depend on Material 3 Expressive APIs:
 * a morphing-shape spinner for waits, and a wavy bar for scans and long jobs.
 */

/** Morphing, rotating shape in a tinted circle, with an optional caption underneath. */
@Composable
fun PixelLoading(modifier: Modifier = Modifier, caption: String? = null, contained: Boolean = true) {
    Column(modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        MorphSpinner(Modifier.size(if (contained) 56.dp else 48.dp), contained)
        caption?.let { Text(it, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun MorphSpinner(modifier: Modifier, contained: Boolean) {
    val t = rememberInfiniteTransition(label = "pixel-loading")
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "spin")
    val morph by t.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "morph")
    val bg = MaterialTheme.colorScheme.secondaryContainer
    val fg = if (contained) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height / 2)
        if (contained) drawCircle(bg, radius = size.minDimension / 2, center = c)
        val base = size.minDimension * (if (contained) 0.27f else 0.42f)
        val lobes = 6
        val depth = 0.06f + 0.20f * morph          // circle-ish <-> flower
        val path = Path()
        val steps = 120
        for (i in 0..steps) {
            val a = (i / steps.toFloat()) * 2f * PI.toFloat()
            val r = base * (1f + depth * cos(lobes * a))
            val rot = spin * PI.toFloat() / 180f
            val x = c.x + r * cos(a + rot); val y = c.y + r * sin(a + rot)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path, fg)
    }
}

/** Centred full-area version. */
@Composable
fun PixelLoadingBox(modifier: Modifier = Modifier, caption: String? = null) {
    Box(modifier, contentAlignment = Alignment.Center) { PixelLoading(caption = caption) }
}

/** Wavy bar: indeterminate (travelling wave) when [progress] is null. */
@Composable
fun PixelProgressBar(modifier: Modifier = Modifier.fillMaxWidth(), progress: (() -> Float)? = null) {
    val t = rememberInfiniteTransition(label = "pixel-bar")
    val phase by t.animateFloat(0f, 2f * PI.toFloat(), infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "phase")
    val slide by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "slide")
    val active = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.secondaryContainer
    Canvas(modifier.height(14.dp)) {
        val stroke = 4.dp.toPx(); val amp = 3.dp.toPx(); val len = 22.dp.toPx()
        val midY = size.height / 2
        val from: Float; val to: Float
        if (progress == null) { val span = size.width * 0.35f; from = (size.width + span) * slide - span; to = from + span }
        else { from = 0f; to = size.width * progress().coerceIn(0f, 1f) }
        // inactive track
        drawLine(track, Offset(0f, midY), Offset(size.width, midY), stroke, StrokeCap.Round)
        // active wavy section
        val a = from.coerceAtLeast(0f); val b = to.coerceAtMost(size.width)
        if (b > a) {
            val p = Path()
            var x = a
            while (x <= b) {
                val y = midY + amp * sin(((x / len) * 2f * PI.toFloat()) - phase)
                if (x == a) p.moveTo(x, y) else p.lineTo(x, y)
                x += 2f
            }
            drawPath(p, active, style = Stroke(stroke, cap = StrokeCap.Round))
        }
    }
}
