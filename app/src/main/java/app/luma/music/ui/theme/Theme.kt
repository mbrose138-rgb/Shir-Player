package app.luma.music.ui.theme

import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import app.luma.music.data.ColorTheme
import app.luma.music.data.ThemeMode
import coil.imageLoader
import coil.request.ImageRequest

/** Dark palette per colour theme: bg, fg, muted, surfaceVariant, surfaceContainer, primary, onPrimary, primaryContainer, onPrimaryContainer. */
private data class Pal(val bg: Long, val fg: Long, val mut: Long, val sv: Long, val sc: Long, val pr: Long, val onPr: Long, val pc: Long, val onPc: Long)

private val PALETTES = mapOf(
    // Pixel Player look: deep navy page, near-black cards, pale-blue accents
    ColorTheme.PIXEL to Pal(0xFF06284D, 0xFFDDE7F8, 0xFFB5C5E2, 0xFF1C2A42, 0xFF101621, 0xFFA9C7FF, 0xFF062E6F, 0xFF2D4678, 0xFFD8E2FF),
    ColorTheme.SAND to Pal(0xFF16130C, 0xFFEDE6D6, 0xFFA89F8A, 0xFF2B261B, 0xFF231F16, 0xFFE7D27A, 0xFF3A3000, 0xFF4C4300, 0xFFF1DF86),
    ColorTheme.ROSE to Pal(0xFF1A1015, 0xFFF3E3EA, 0xFFB39AA6, 0xFF33212A, 0xFF26181F, 0xFFF4A3C4, 0xFF4A1029, 0xFF6B2C49, 0xFFFFD8E8),
    ColorTheme.OCEAN to Pal(0xFF0F131B, 0xFFE2E6F2, 0xFF9AA3B8, 0xFF232A38, 0xFF1A202B, 0xFFAEC6FF, 0xFF0B2A63, 0xFF2B3F6A, 0xFFD9E3FF),
    ColorTheme.LAVENDER to Pal(0xFF14121C, 0xFFE8E3F4, 0xFFA59FB8, 0xFF2A2538, 0xFF1F1B2A, 0xFFCBBCFF, 0xFF33236B, 0xFF47386F, 0xFFE7DEFF),
    ColorTheme.MINT to Pal(0xFF0F1512, 0xFFE0EDE6, 0xFF98AB9F, 0xFF203029, 0xFF18221D, 0xFF9FD8B6, 0xFF0B3A24, 0xFF245038, 0xFFC4F0D4),
    ColorTheme.EMBER to Pal(0xFF18110E, 0xFFF1E4DE, 0xFFB09C92, 0xFF33231D, 0xFF261A15, 0xFFFFB59A, 0xFF5A1D06, 0xFF6E3420, 0xFFFFDBCD),
    ColorTheme.MONO to Pal(0xFF121212, 0xFFEEEEEE, 0xFF9A9A9A, 0xFF262626, 0xFF1C1C1C, 0xFFFFFFFF, 0xFF000000, 0xFF3A3A3A, 0xFFFFFFFF),
)

private fun c(v: Long) = Color(v.toInt())

private fun hsl(argb: Int, l: Float, sMax: Float = 1f): Color {
    val h = FloatArray(3); ColorUtils.colorToHSL(argb, h); h[2] = l; h[1] = h[1].coerceAtMost(sMax)
    return Color(ColorUtils.HSLToColor(h))
}

private fun darkScheme(p: Pal, black: Boolean) = darkColorScheme(
    primary = c(p.pr), onPrimary = c(p.onPr), primaryContainer = c(p.pc), onPrimaryContainer = c(p.onPc),
    secondary = c(p.fg).copy(alpha = 0.85f), onSecondary = c(p.bg),
    secondaryContainer = hsl(p.pc.toInt(), 0.22f), onSecondaryContainer = c(p.onPc),
    tertiary = Color(0xFFA7D3B9), onTertiary = Color(0xFF0E3A24),
    background = if (black) Color.Black else c(p.bg), onBackground = c(p.fg),
    surface = if (black) Color.Black else c(p.bg), onSurface = c(p.fg),
    surfaceVariant = c(p.sv), onSurfaceVariant = c(p.mut),
    surfaceContainerLowest = Color.Black, surfaceContainerLow = if (black) Color(0xFF0A0A0A) else hsl(p.sc.toInt(), 0.09f),
    surfaceContainer = c(p.sc), surfaceContainerHigh = c(p.sv), surfaceContainerHighest = hsl(p.sv.toInt(), 0.21f),
    outline = c(p.mut).copy(alpha = 0.6f), outlineVariant = c(p.sv),
)

private fun lightScheme(p: Pal): ColorScheme {
    val seed = p.pr.toInt()
    return lightColorScheme(
        primary = hsl(seed, 0.32f, 0.7f), onPrimary = Color.White,
        primaryContainer = hsl(seed, 0.84f), onPrimaryContainer = hsl(seed, 0.12f),
        secondary = hsl(seed, 0.36f, 0.2f), onSecondary = Color.White,
        secondaryContainer = hsl(seed, 0.89f, 0.35f), onSecondaryContainer = hsl(seed, 0.12f, 0.3f),
        tertiary = Color(0xFF3D6750), onTertiary = Color.White,
        background = hsl(seed, 0.975f, 0.5f), onBackground = hsl(seed, 0.1f, 0.15f),
        surface = hsl(seed, 0.975f, 0.5f), onSurface = hsl(seed, 0.1f, 0.15f),
        surfaceVariant = hsl(seed, 0.9f, 0.25f), onSurfaceVariant = hsl(seed, 0.3f, 0.12f),
        surfaceContainerLow = hsl(seed, 0.955f, 0.4f), surfaceContainer = hsl(seed, 0.935f, 0.35f),
        surfaceContainerHigh = hsl(seed, 0.915f, 0.3f), surfaceContainerHighest = hsl(seed, 0.895f, 0.3f),
        outline = hsl(seed, 0.47f, 0.1f), outlineVariant = hsl(seed, 0.8f, 0.15f),
    )
}

/** Sized for ~267dp-wide, 2.4:1 screens: slightly smaller display styles, readable body text. */
private val Type = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium),
    titleLarge = TextStyle(fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
    titleMedium = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    bodySmall = TextStyle(fontSize = 11.sp, lineHeight = 15.sp),
    labelLarge = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 10.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
)

private val LumaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun LumaTheme(mode: ThemeMode, color: ColorTheme = ColorTheme.PIXEL, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.LIGHT -> false; ThemeMode.DARK, ThemeMode.BLACK -> true; ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.BY_TIME -> nightByClock()
    }
    val black = mode == ThemeMode.BLACK
    val ctx = LocalContext.current
    val scheme = when {
        // Android 12+: the system's own Material You colours
        color == ColorTheme.DYNAMIC && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(ctx).let { if (black) it.copy(background = Color.Black, surface = Color.Black) else it } else dynamicLightColorScheme(ctx)
        // Android 8-11: build the same kind of palette from the wallpaper ourselves
        color == ColorTheme.DYNAMIC -> {
            val seed = remember { wallpaperSeed(ctx) }
            val p = seed?.let { palFromSeed(it) } ?: PALETTES.getValue(ColorTheme.PIXEL)
            if (dark) darkScheme(p, black) else lightScheme(p)
        }
        else -> {
            val p = PALETTES[color] ?: PALETTES.getValue(ColorTheme.PIXEL)
            if (dark) darkScheme(p, black) else lightScheme(p)
        }
    }
    MaterialTheme(colorScheme = scheme.readable(), typography = Type, shapes = LumaShapes, content = content)
}

/** Main wallpaper colour: WallpaperColors on 8.1+, otherwise the wallpaper image itself. */
private fun wallpaperSeed(ctx: android.content.Context): Int? = runCatching {
    val wm = android.app.WallpaperManager.getInstance(ctx)
    if (android.os.Build.VERSION.SDK_INT >= 27) {
        wm.getWallpaperColors(android.app.WallpaperManager.FLAG_SYSTEM)?.primaryColor?.toArgb()
    } else {
        @Suppress("MissingPermission", "DEPRECATION")
        val bmp = (wm.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
        bmp?.let { androidx.palette.graphics.Palette.from(it).generate().let { p -> p.vibrantSwatch?.rgb ?: p.dominantSwatch?.rgb } }
    }
}.getOrNull()

/** A full theme palette from one colour, in the same tones as the built-in themes. */
private fun palFromSeed(seed: Int): Pal {
    fun t(l: Float, sMax: Float = 1f) = hsl(seed, l, sMax).toArgb().toLong() and 0xFFFFFFFFL
    return Pal(t(0.07f, 0.25f), t(0.90f, 0.15f), t(0.74f, 0.12f), t(0.15f, 0.2f), t(0.11f, 0.2f), t(0.80f, 0.8f), t(0.20f, 0.8f), t(0.30f, 0.5f), t(0.90f, 0.8f))
}

/** Swatch colours for the settings picker. */
fun themeSwatch(t: ColorTheme): Pair<Color, Color> = PALETTES[t]?.let { c(it.pr) to c(it.pc) } ?: (Color(0xFF8AB4F8) to Color(0xFF3B4D73))

/** Colours for the now-playing screen and mini player, derived from the current artwork (PixelPlayer-style). */
@Immutable
data class PlayerColors(
    val background: Color,
    val container: Color,
    val onBackground: Color,
    val onBackgroundMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val play: Color,
    val onPlay: Color,
)

fun ColorScheme.defaultPlayerColors() = PlayerColors(
    background = primaryContainer, container = Color.Black.copy(alpha = 0.22f),
    onBackground = onPrimaryContainer, onBackgroundMuted = onPrimaryContainer.copy(alpha = 0.72f),
    accent = Color(0xFFD9C86D), onAccent = Color(0xFF3A3000),
    play = tertiary, onPlay = onTertiary,
)

private fun tone(c: Int, l: Float): Color {
    val hsl = FloatArray(3); ColorUtils.colorToHSL(c, hsl)
    hsl[2] = l; hsl[1] = hsl[1].coerceAtMost(0.75f)
    return Color(ColorUtils.HSLToColor(hsl))
}

/** Colours already worked out for recent artwork, so reopening the player (or the queues) shows them instantly. */
private val playerColorCache = object : LinkedHashMap<String, PlayerColors>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PlayerColors>?) = size > 60
}

@Composable
fun rememberPlayerColors(artwork: Any?, enabled: Boolean): PlayerColors {
    val fallback = MaterialTheme.colorScheme.defaultPlayerColors()
    val cacheKey = artwork?.toString()
    // Colours already worked out for this artwork are used straight away. Otherwise the previous song's colours
    // stay on screen until the new artwork has loaded, so the buttons don't flash to the plain theme for a moment.
    val cached = if (enabled && cacheKey != null) synchronized(playerColorCache) { playerColorCache[cacheKey] } else null
    var colors by remember(enabled) { mutableStateOf(cached ?: fallback) }
    val context = LocalContext.current
    LaunchedEffect(artwork, enabled) {
        if (!enabled || artwork == null) { colors = fallback; return@LaunchedEffect }
        synchronized(playerColorCache) { playerColorCache[cacheKey!!] }?.let { colors = it; return@LaunchedEffect }
        val result = context.imageLoader.execute(
            ImageRequest.Builder(context).data(artwork).size(96).allowHardware(false).build()
        )
        val bmp = (result.drawable as? BitmapDrawable)?.bitmap
        if (bmp == null) { colors = fallback; return@LaunchedEffect }
        val p = Palette.from(bmp).generate()
        val seed = p.vibrantSwatch?.rgb ?: p.dominantSwatch?.rgb ?: fallback.background.toArgb()
        val alt = p.lightMutedSwatch?.rgb ?: p.mutedSwatch?.rgb ?: seed
        colors = PlayerColors(
            background = tone(seed, 0.17f),
            container = tone(seed, 0.11f),
            onBackground = tone(seed, 0.86f),
            onBackgroundMuted = tone(seed, 0.70f),
            accent = tone(seed, 0.66f),
            onAccent = tone(seed, 0.14f),
            play = tone(alt, 0.76f),
            onPlay = tone(alt, 0.16f),
        ).also { c -> synchronized(playerColorCache) { playerColorCache[cacheKey!!] = c } }
    }
    return cached ?: colors
}

/** Musicolet 5.5 "day/night by time": dark from 19:00 to 07:00, re-checked every minute. */
@Composable
private fun nightByClock(): Boolean {
    fun now() = java.time.LocalTime.now().hour.let { it >= 19 || it < 7 }
    var night by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(now()) }
    androidx.compose.runtime.LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(60_000); night = now() } }
    return night
}


/** Contrast guard: any text/icon colour that would be hard to read on its background is pushed to black or white. */
private fun Color.on(bg: Color, min: Double = 4.5): Color =
    if (ColorUtils.calculateContrast(toArgb(), bg.toArgb()) >= min) this
    else if (ColorUtils.calculateContrast(Color.White.toArgb(), bg.toArgb()) >= ColorUtils.calculateContrast(Color.Black.toArgb(), bg.toArgb())) Color.White else Color.Black

private fun ColorScheme.readable(): ColorScheme = copy(
    onPrimary = onPrimary.on(primary),
    // `secondary` is intentionally translucent in the dark palette. Resolve it over
    // the theme background before passing it to calculateContrast(), which requires
    // an opaque background colour.
    onSecondary = onSecondary.on(Color(ColorUtils.compositeColors(secondary.toArgb(), background.toArgb()))),
    onTertiary = onTertiary.on(tertiary),
    onPrimaryContainer = onPrimaryContainer.on(primaryContainer), onSecondaryContainer = onSecondaryContainer.on(secondaryContainer),
    onTertiaryContainer = onTertiaryContainer.on(tertiaryContainer),
    onBackground = onBackground.on(background), onSurface = onSurface.on(surface),
    onSurfaceVariant = onSurfaceVariant.on(surfaceVariant, 4.5), onError = onError.on(error),
    primary = primary.on(background, 3.0),
)
