package app.luma.music.ui

import android.graphics.Bitmap
import coil.size.Size
import coil.transform.Transformation

/**
 * Blur that looks the same on every Android version (the platform blur only exists on 12+):
 * shrink the image to a few dozen pixels, soften it, and scale it back up with filtering.
 * [strength] is the setting's blur value (5-100).
 */
class BlurTransformation(private val strength: Int) : Transformation {
    override val cacheKey: String = "luma-blur-$strength"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val small = (160 / (strength / 5f + 1f)).toInt().coerceIn(6, 96)
        val h = (small * input.height / input.width.coerceAtLeast(1)).coerceAtLeast(6)
        var tiny = Bitmap.createScaledBitmap(input, small, h, true)
        repeat(2) { // two passes of down-up scaling smooth out blockiness
            val half = Bitmap.createScaledBitmap(tiny, (small / 2).coerceAtLeast(3), (h / 2).coerceAtLeast(3), true)
            tiny = Bitmap.createScaledBitmap(half, small, h, true)
        }
        val outW = input.width.coerceAtMost(720); val outH = (outW * input.height / input.width.coerceAtLeast(1)).coerceAtLeast(1)
        return Bitmap.createScaledBitmap(tiny, outW, outH, true)
    }
}
