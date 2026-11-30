package app.luma.music.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/*
 * Google's Material 3 Expressive loaders (as in Pixel apps and PixelPlayer): the morphing-shape
 * LoadingIndicator for waits, and wavy progress bars for scans and long jobs.
 */

/** Morphing-shape loader in a tinted circle, with an optional caption underneath. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PixelLoading(modifier: Modifier = Modifier, caption: String? = null, contained: Boolean = true) {
    Column(modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (contained) ContainedLoadingIndicator(Modifier.size(56.dp)) else LoadingIndicator(Modifier.size(48.dp))
        caption?.let { Text(it, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** Centred full-area version. */
@Composable
fun PixelLoadingBox(modifier: Modifier = Modifier, caption: String? = null) {
    Box(modifier, contentAlignment = Alignment.Center) { PixelLoading(caption = caption) }
}

/** Wavy bar: indeterminate when [progress] is null. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PixelProgressBar(modifier: Modifier = Modifier.fillMaxWidth(), progress: (() -> Float)? = null) {
    if (progress == null) LinearWavyProgressIndicator(modifier) else LinearWavyProgressIndicator(progress, modifier)
}
