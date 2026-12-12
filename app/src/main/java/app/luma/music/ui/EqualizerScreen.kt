package app.luma.music.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.luma.music.data.EqEngine
import app.luma.music.playback.EqBand
import app.luma.music.playback.EqState
import app.luma.music.playback.LumaEq
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Equaliser: a pill switches between the classic band sliders and a curve you shape by dragging dots
 * (studio style). Tap empty space on the curve to add a dot, double-tap a dot to remove it. Behind the
 * curve, bars move with the music.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqualizerScreen(vm: MainViewModel) {
    val eq by vm.engine.eq.state.collectAsStateWithLifecycle()
    val st by vm.settings.collectAsStateWithLifecycle()
    val luma = eq.engine == EqEngine.LUMA
    val cs = MaterialTheme.colorScheme
    // While the equaliser is off, touching a control says so instead of doing nothing
    fun guard(action: () -> Unit) { if (eq.enabled) action() else vm.message = tr("Turn the equaliser on first to adjust") }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { vm.back() }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(tr("Equaliser"), style = MaterialTheme.typography.titleLarge)
                Text(tr("For") + ": " + eq.deviceName, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            Switch(eq.enabled, { vm.engine.eq.setEnabled(it) }, enabled = eq.available)
        }
        LazyColumn(Modifier.padding(horizontal = 16.dp), contentPadding = ListBottomPadding) {
            if (!eq.available) {
                item { Text(tr("This phone doesn't offer a system equaliser for apps. Switch to the built-in one below."), Modifier.padding(vertical = 16.dp)) }
            } else {
                item { PillSwitch(listOf(tr("Sliders"), tr("Curve")), if (st.eqCurveView) 1 else 0) { i -> vm.updateSettings { it.copy(eqCurveView = i == 1) } } }
                if (st.eqCurveView) {
                    item { EqCurve(eq, luma, vm) }
                    // Curve width (Q in studio equalisers), always under the graph: how wide each bump or dip is,
                    // i.e. how much moving one dot pulls the line around its neighbours
                    if (luma) item {
                        val set = eq.bands.firstOrNull()?.widthOct ?: 0f
                        val oct = if (set > 0f) set else 1f
                        Column(Modifier.padding(top = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(tr("Curve width"), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = cs.primary)
                                if (set > 0f) TextButton({ guard { vm.engine.eq.setWidthAll(0f) } }) { Text(tr("Auto")) }
                                Text(if (set > 0f) "Q %.1f".format(sqrt(2.0.pow(oct.toDouble())) / (2.0.pow(oct.toDouble()) - 1.0)) else tr("Auto"),
                                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(tr("Narrow"), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                Slider(oct, { v -> guard { vm.engine.eq.setWidthAll(v, persist = false) } }, Modifier.weight(1f).padding(horizontal = 8.dp),
                                    valueRange = 0.1f..4f, onValueChangeFinished = { if (eq.enabled) vm.engine.eq.commit() })
                                Text(tr("Wide"), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            }
                        }
                    }
                    item {
                        Text(tr(if (luma) "Drag a dot up, down or sideways. Tap empty space to add a dot; double-tap a dot to remove it."
                                else "Drag a dot up or down. The phone's own equaliser has fixed points."),
                            Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    if (luma) item {
                        Row(Modifier.padding(top = 6.dp)) {
                            FilterChip(false, { vm.engine.eq.addPoint(widestGapHz(eq.bands)) }, { Text(tr("+ Add point")) }, Modifier.padding(end = 6.dp), enabled = eq.bands.size < 31)
                            if (eq.custom) FilterChip(false, { vm.engine.eq.resetPoints() }, { Text(tr("Even bands again")) })
                        }
                    }
                }
                item {
                    Text(tr("Presets"), style = MaterialTheme.typography.labelLarge, color = cs.primary, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        eq.presets.forEachIndexed { i, name -> FilterChip(eq.preset == i, { vm.engine.eq.usePreset(i) }, { Text(tr(name)) }) }
                    }
                }
                if (luma) {
                    item { DbSlider(tr("Pre-amp"), eq.preampDb, -12f..12f, true) { v -> guard { vm.engine.eq.setPreamp(v) } } }
                    item { DbSlider(tr("Bass boost"), eq.bassDb, 0f..12f, true) { v -> guard { vm.engine.eq.setBass(v) } } }
                }
                if (!st.eqCurveView) {
                    item { Text(tr("Bands"), style = MaterialTheme.typography.labelLarge, color = cs.primary, modifier = Modifier.padding(top = 10.dp)) }
                    itemsIndexed(eq.bands) { i, b ->
                        Column(Modifier.padding(vertical = 2.dp)) {
                            Row {
                                Text(hzLabel(b.centerHz), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                Text("%+.1f dB".format(b.levelMb / 100f), style = MaterialTheme.typography.bodySmall)
                            }
                            Slider(b.levelMb.toFloat(), { v -> guard { vm.engine.eq.setBand(i, v.toInt()) } }, valueRange = eq.minMb.toFloat()..eq.maxMb.toFloat())
                        }
                    }
                }
                if (luma) item {
                    Text(tr("Balance"), style = MaterialTheme.typography.labelLarge, color = cs.primary, modifier = Modifier.padding(top = 10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("L", style = MaterialTheme.typography.bodySmall)
                        Slider(st.balance, { v -> vm.updateSettings { it.copy(balance = if (abs(v) < 0.04f) 0f else v) } }, Modifier.weight(1f).padding(horizontal = 8.dp), valueRange = -1f..1f)
                        Text("R", style = MaterialTheme.typography.bodySmall)
                    }
                }
                item { TextButton({ vm.engine.eq.reset() }) { Text(tr("Reset to flat")) } }
            }
            // Engine and number of bands
            item {
                Text(tr("Engine"), style = MaterialTheme.typography.labelLarge, color = cs.primary, modifier = Modifier.padding(top = 10.dp))
                Row {
                    FilterChip(luma, { vm.updateSettings { it.copy(eqEngine = EqEngine.LUMA) } }, { Text(tr("Shir (built-in)")) }, Modifier.padding(end = 6.dp))
                    FilterChip(!luma, { vm.updateSettings { it.copy(eqEngine = EqEngine.SYSTEM) } }, { Text(tr("Phone's own")) })
                }
                Text(tr(if (luma) "Works the same on every phone, and lets you add your own points." else "Uses the equaliser your phone provides; bands and presets depend on the phone."),
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            if (luma) item {
                Text(tr("Evenly spaced bands"), style = MaterialTheme.typography.labelLarge, color = cs.primary, modifier = Modifier.padding(top = 10.dp))
                Row {
                    listOf(3, 5, 10, 15, 31).forEach { n ->
                        FilterChip(!eq.custom && st.eqBands == n, {
                            if (st.eqBands == n) vm.engine.eq.resetPoints() else vm.updateSettings { it.copy(eqBands = n) }
                        }, { Text("$n") }, Modifier.padding(end = 6.dp))
                    }
                }
            }
        }
    }
}

/** Google-style two-way pill (segmented) switch. */
@Composable
fun PillSwitch(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(CircleShape).background(cs.surfaceContainerHigh).padding(3.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Box(Modifier.weight(1f).clip(CircleShape).background(if (on) cs.primary else androidx.compose.ui.graphics.Color.Transparent)
                .clickable { onSelect(i) }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                Text(o, style = MaterialTheme.typography.labelLarge, color = if (on) cs.onPrimary else cs.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DbSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, enabled: Boolean, onChange: (Float) -> Unit) {
    Column(Modifier.padding(top = 6.dp)) {
        Row {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            Text("%+.1f dB".format(value), style = MaterialTheme.typography.bodySmall)
        }
        Slider(value, onChange, valueRange = range, enabled = enabled)
    }
}

private fun hzLabel(hz: Int) = if (hz >= 1000) "%.1f kHz".format(hz / 1000f).replace(".0 ", " ") else "$hz Hz"

/** Where a new point goes from the "+ Add point" button: the middle of the widest gap between points. */
private fun widestGapHz(b: List<EqBand>): Int {
    if (b.isEmpty()) return 1000
    val edges = listOf(20) + b.map { it.centerHz } + listOf(20000)
    var best = 1000; var gap = 0.0
    for (i in 0 until edges.lastIndex) {
        val g = ln(edges[i + 1].toDouble() / edges[i])
        if (g > gap) { gap = g; best = sqrt(edges[i].toDouble() * edges[i + 1]).toInt() }
    }
    return best
}

// ---------- the curve: frequency (20 Hz … 20 kHz, log) across, ±12 dB up and down

private const val F_LO = 20.0
private const val F_HI = 20000.0
private fun xOf(hz: Double, w: Float) = (ln(hz / F_LO) / ln(F_HI / F_LO)).toFloat() * w
private fun hzOf(x: Float, w: Float) = F_LO * (F_HI / F_LO).pow((x / w).coerceIn(0f, 1f).toDouble())

/** The sound the equaliser actually makes at [hz] (same filters as the audio engine), in dB. */
private fun responseDb(eq: EqState, luma: Boolean, hz: Double): Double {
    if (eq.bands.isEmpty()) return 0.0
    if (!luma) {
        // Phone's own equaliser: a smooth line through its bands
        val b = eq.bands
        val i = b.indexOfFirst { it.centerHz >= hz }
        if (i <= 0) return (if (i == 0) b.first() else b.last()).levelMb / 100.0
        val a = b[i - 1]; val c = b[i]
        val t = ln(hz / a.centerHz) / ln(c.centerHz.toDouble() / a.centerHz)
        val s = t * t * (3 - 2 * t)
        return (a.levelMb + (c.levelMb - a.levelMb) * s) / 100.0
    }
    val rate = 48000.0
    var db = 0.0
    val f = eq.bands.map { it.centerHz.toDouble() }
    eq.bands.forEachIndexed { i, b ->
        if (b.levelMb == 0) return@forEachIndexed
        val left = if (i > 0) ln(f[i] / f[i - 1]) / ln(2.0) else Double.MAX_VALUE
        val right = if (i < f.lastIndex) ln(f[i + 1] / f[i]) / ln(2.0) else Double.MAX_VALUE
        val oct = if (b.widthOct > 0f) b.widthOct.toDouble().coerceIn(0.1, 4.0) else minOf(left, right).let { if (it == Double.MAX_VALUE) 1.0 else it }.coerceIn(0.2, 3.0)
        val q = sqrt(2.0.pow(oct)) / (2.0.pow(oct) - 1.0)
        db += biquadDb(peakingCoef(f[i], q, b.levelMb / 100.0, rate), hz, rate)
    }
    if (eq.bassDb != 0f) db += biquadDb(lowShelfCoef(100.0, eq.bassDb.toDouble(), rate), hz, rate)
    return db + eq.preampDb
}

private fun peakingCoef(f: Double, q: Double, db: Double, rate: Double): DoubleArray {
    val a = 10.0.pow(db / 40); val w = 2 * PI * f / rate; val al = sin(w) / (2 * q); val a0 = 1 + al / a
    return doubleArrayOf((1 + al * a) / a0, (-2 * cos(w)) / a0, (1 - al * a) / a0, (-2 * cos(w)) / a0, (1 - al / a) / a0)
}

private fun lowShelfCoef(f: Double, db: Double, rate: Double): DoubleArray {
    val a = 10.0.pow(db / 40); val w = 2 * PI * f / rate; val al = sin(w) / 2 * sqrt(2.0); val cw = cos(w); val sa = 2 * sqrt(a) * al
    val a0 = (a + 1) + (a - 1) * cw + sa
    return doubleArrayOf(a * ((a + 1) - (a - 1) * cw + sa) / a0, 2 * a * ((a - 1) - (a + 1) * cw) / a0, a * ((a + 1) - (a - 1) * cw - sa) / a0,
        -2 * ((a - 1) + (a + 1) * cw) / a0, ((a + 1) + (a - 1) * cw - sa) / a0)
}

private fun biquadDb(k: DoubleArray, hz: Double, rate: Double): Double {
    val w = 2 * PI * hz / rate
    val nr = k[0] + k[1] * cos(w) + k[2] * cos(2 * w); val ni = -(k[1] * sin(w) + k[2] * sin(2 * w))
    val dr = 1 + k[3] * cos(w) + k[4] * cos(2 * w); val di = -(k[3] * sin(w) + k[4] * sin(2 * w))
    return 10 * log10((nr * nr + ni * ni) / (dr * dr + di * di).coerceAtLeast(1e-12))
}

@Composable
private fun EqCurve(eq: EqState, luma: Boolean, vm: MainViewModel) {
    val cs = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val touch = with(density) { 30.dp.toPx() }
    val pad = with(density) { 16.dp.toPx() }
    val current by rememberUpdatedState(eq)
    val minDb = eq.minMb / 100f; val maxDb = eq.maxMb / 100f
    var dragging by remember { mutableStateOf(-1) }
    // The curve's shape is worked out once per change (not on every frame of the moving bars)
    val steps = 140
    val curveDb = remember(eq, luma) { DoubleArray(steps + 1) { s -> responseDb(eq, luma, F_LO * (F_HI / F_LO).pow(s.toDouble() / steps)) } }

    // Moving bars: measured from the music while this screen is open, rising fast and falling slowly
    var bars by remember { mutableStateOf(FloatArray(LumaEq.METER_BARS)) }
    DisposableEffect(Unit) { LumaEq.meterOn = true; onDispose { LumaEq.meterOn = false } }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { }
            val fresh = System.currentTimeMillis() - LumaEq.levelsAt < 300
            val src = LumaEq.levels
            bars = FloatArray(LumaEq.METER_BARS) { i -> val target = if (fresh) src[i] else 0f; val old = bars[i]
                if (target > old) old + (target - old) * 0.6f else old * 0.9f + target * 0.1f }
        }
    }

    Column {
        Box(Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(18.dp)).background(cs.surfaceContainerLowest)) {
            Canvas(Modifier.fillMaxSize()
                .pointerInput(luma, eq.enabled) {
                    if (!eq.enabled) {
                        detectTapGestures(onPress = { vm.message = tr("Turn the equaliser on first to adjust") })
                        return@pointerInput
                    }
                    detectTapGestures(
                        onDoubleTap = { p ->
                            val i = nearest(current, p, size.width.toFloat(), size.height.toFloat(), pad, minDb, maxDb, touch)
                            if (i >= 0) vm.engine.eq.removePoint(i)
                        },
                        onTap = { p ->
                            if (luma && nearest(current, p, size.width.toFloat(), size.height.toFloat(), pad, minDb, maxDb, touch) < 0)
                                vm.engine.eq.addPoint(hzOf(p.x, size.width.toFloat()).toInt())
                        },
                    )
                }
                .pointerInput(luma, eq.enabled) {
                    if (!eq.enabled) return@pointerInput
                    // Dragging a dot moves it; a drag that doesn't start on a dot scrolls the page as usual,
                    // and taps are left for adding / removing dots.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val w = size.width.toFloat(); val h = size.height.toFloat()
                        val i = nearest(current, down.position, w, h, pad, minDb, maxDb, touch)
                        if (i < 0) return@awaitEachGesture
                        // Where on the dot the finger landed, so the dot doesn't jump to the fingertip
                        val b0 = current.bands[i]
                        val gx = down.position.x - xOf(b0.centerHz.toDouble(), w)
                        val gy = down.position.y - (pad + (maxDb - b0.levelMb / 100f) / (maxDb - minDb) * (h - 2 * pad))
                        var moved = false
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            if (!moved && (ch.position - down.position).getDistance() < viewConfiguration.touchSlop / 2) continue
                            if (!moved) { moved = true; dragging = i }
                            ch.consume()
                            val db = maxDb - (ch.position.y - gy - pad) / (h - 2 * pad) * (maxDb - minDb)
                            // Up/down changes the level, side to side the frequency, both at once
                            val hz = hzOf(ch.position.x - gx, w).toInt()
                            vm.engine.eq.movePoint(i, hz, (db * 100).toInt(), persist = false)
                        }
                        if (moved) { vm.engine.eq.commit(); dragging = -1 }
                    }
                }) {
                val w = size.width; val h = size.height
                fun yOf(db: Double) = (pad + (maxDb - db) / (maxDb - minDb) * (h - 2 * pad)).toFloat()
                // bars
                val bw = w / LumaEq.METER_BARS * 0.62f
                LumaEq.meterFreqs.forEachIndexed { i, f ->
                    val bh = bars[i] * h * 0.85f
                    if (bh > 1f) drawRoundRect(cs.primary.copy(alpha = 0.28f), Offset(xOf(f.toDouble(), w) - bw / 2, h - bh), Size(bw, bh), CornerRadius(bw / 3))
                }
                // 0 dB line
                drawLine(cs.outlineVariant, Offset(0f, yOf(0.0)), Offset(w, yOf(0.0)), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
                // the curve
                val line = Path(); val fill = Path()
                for (s in 0..steps) {
                    val x = w * s / steps
                    val y = yOf(curveDb[s].coerceIn(minDb.toDouble(), maxDb.toDouble()))
                    if (s == 0) { line.moveTo(x, y); fill.moveTo(x, h); fill.lineTo(x, y) } else { line.lineTo(x, y); fill.lineTo(x, y) }
                }
                fill.lineTo(w, h); fill.close()
                val col = if (eq.enabled) cs.primary else cs.outline
                drawPath(fill, col.copy(alpha = 0.12f))
                drawPath(line, col, style = Stroke(width = 5f))
                // the dots
                eq.bands.forEachIndexed { i, b ->
                    val c = Offset(xOf(b.centerHz.toDouble(), w), yOf((b.levelMb / 100.0).coerceIn(minDb.toDouble(), maxDb.toDouble())))
                    // Small dots (the finger can still grab them from a little way off); the chosen one has a ring
                    val r = with(density) { (if (i == dragging) 9.dp else 6.dp).toPx() }
                    drawCircle(cs.surfaceContainerLowest, r + 3f, c)
                    drawCircle(col, r, c)
                }
            }
            Text("+%.0f dB".format(maxDb), Modifier.align(Alignment.TopStart).padding(8.dp), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            Text("%.0f dB".format(minDb), Modifier.align(Alignment.BottomEnd).padding(8.dp), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            // Reset to flat: a small round button in the corner of the graph
            Box(Modifier.align(Alignment.BottomStart).padding(6.dp).size(32.dp).clip(CircleShape).background(cs.surfaceContainerHigh)
                .clickable { if (eq.enabled) vm.engine.eq.reset() else vm.message = tr("Turn the equaliser on first to adjust") },
                contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(Icons.Rounded.RestartAlt, tr("Reset to flat"), Modifier.size(18.dp), tint = cs.onSurfaceVariant)
            }
            if (dragging in eq.bands.indices) eq.bands[dragging].let { b ->
                Text(hzLabel(b.centerHz) + " · " + "%+.1f dB".format(b.levelMb / 100f), Modifier.align(Alignment.TopCenter).padding(8.dp)
                    .clip(RoundedCornerShape(8.dp)).background(cs.inverseSurface).padding(horizontal = 8.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelMedium, color = cs.inverseOnSurface)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            listOf("20", "100", "500", "2k", "10k Hz").forEachIndexed { i, l ->
                Text(l, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant,
                    textAlign = when (i) { 0 -> TextAlign.Start; 4 -> TextAlign.End; else -> TextAlign.Center })
            }
        }
    }
}

/** Index of the dot under the finger, or -1. */
private fun nearest(eq: EqState, p: Offset, w: Float, h: Float, pad: Float, minDb: Float, maxDb: Float, touch: Float): Int {
    var best = -1; var bestD = Float.MAX_VALUE
    eq.bands.forEachIndexed { i, b ->
        val x = xOf(b.centerHz.toDouble(), w)
        val y = pad + (maxDb - b.levelMb / 100f) / (maxDb - minDb) * (h - 2 * pad)
        val d = sqrt((x - p.x) * (x - p.x) + (y - p.y) * (y - p.y))
        if (d < touch && d < bestD) { bestD = d; best = i }
    }
    return best
}
