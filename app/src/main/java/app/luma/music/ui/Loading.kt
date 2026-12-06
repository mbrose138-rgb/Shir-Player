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
 * Google-style loaders, drawn directly so they don't depend on experimental Material 3 Expressive APIs:
 * the morphing-shape loading indicator for waits, and the wavy progress bar for scans and long jobs.
 */

/** Morphing, rotating shape in a tinted circle, with an optional caption underneath. */
@Composable
fun PixelLoading(modifier: Modifier = Modifier, caption: String? = null, contained: Boolean = true) {
    Column(modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        MorphSpinner(Modifier.size(if (contained) 56.dp else 48.dp), contained)
        caption?.let { Text(it, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/**
 * Google's Material 3 Expressive loading indicator, drawn by hand: a rounded shape that morphs through
 * soft burst → cookie → pentagon → pill → sunny → oval, turning as it goes, inside a tinted circle.
 */
@Composable
private fun MorphSpinner(modifier: Modifier, contained: Boolean) {
    // (lobes, depth): how many bumps the outline has and how deep they are; 2 lobes = pill/oval
    val shapes = listOf(10 to 0.10f, 9 to 0.16f, 5 to 0.13f, 2 to 0.22f, 8 to 0.07f, 2 to 0.10f)
    val t = rememberInfiniteTransition(label = "pixel-loading")
    val phase by t.animateFloat(0f, shapes.size.toFloat(), infiniteRepeatable(tween(650 * shapes.size, easing = LinearEasing)), label = "phase")
    val bg = MaterialTheme.colorScheme.secondaryContainer
    val fg = if (contained) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height / 2)
        if (contained) drawCircle(bg, radius = size.minDimension / 2, center = c)
        val base = size.minDimension * (if (contained) 0.29f else 0.44f)
        val seg = phase.toInt().coerceIn(0, shapes.lastIndex)
        val raw = phase - seg
        // hold each shape briefly, then morph quickly with a springy ease (like the real one)
        val f = FastOutSlowInEasing.transform(((raw - 0.35f) / 0.65f).coerceIn(0f, 1f))
        val (l1, d1) = shapes[seg]
        val (l2, d2) = shapes[(seg + 1) % shapes.size]
        // each morph also turns the shape a quarter turn, on top of a slow steady spin
        val rot = (phase * 90f + raw * 0f) * PI.toFloat() / 180f
        val path = Path()
        val steps = 144
        for (i in 0..steps) {
            val a = (i / steps.toFloat()) * 2f * PI.toFloat()
            val r1 = 1f + d1 * cos(l1 * a)
            val r2 = 1f + d2 * cos(l2 * a)
            val r = base * (r1 + (r2 - r1) * f)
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
