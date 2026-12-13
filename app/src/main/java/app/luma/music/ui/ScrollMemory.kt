package app.luma.music.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Where each list was scrolled to, so pressing Back returns to the same spot (Settings, an artist, a folder…).
 * Keys start with the page's depth ("d2:…"); opening a new page forgets anything at that depth or deeper, and
 * switching tabs forgets the tab pages (a new [epoch]), so those start from the top.
 */
object ScrollMemory {
    private val saved = HashMap<String, Pair<Int, Int>>()
    /** Changes when you switch tabs or Library tabs: the tab pages then start from the top. */
    var epoch by mutableIntStateOf(0)
    fun get(key: String) = saved[key]
    fun put(key: String, index: Int, offset: Int) { saved[key] = index to offset }
    fun dropFrom(depth: Int) { saved.keys.removeAll { k -> (k.substringBefore(':').removePrefix("d").toIntOrNull() ?: 0) >= depth } }
    fun newEpoch() { epoch++; dropFrom(0) }
}

/** The current page's key prefix (provided by LumaRoot and the Library tabs). */
val LocalScrollKey = staticCompositionLocalOf { "" }

/** A list state that comes back where it was when you return to this page. */
@Composable
fun rememberKeptListState(name: String = "list"): LazyListState {
    val key = LocalScrollKey.current + "/" + name
    val st = remember(key) { ScrollMemory.get(key).let { LazyListState(it?.first ?: 0, it?.second ?: 0) } }
    DisposableEffect(key) { onDispose { ScrollMemory.put(key, st.firstVisibleItemIndex, st.firstVisibleItemScrollOffset) } }
    return st
}

/** Same for grids (album and artist grids). */
@Composable
fun rememberKeptGridState(name: String = "grid"): LazyGridState {
    val key = LocalScrollKey.current + "/" + name
    val st = remember(key) { ScrollMemory.get(key).let { LazyGridState(it?.first ?: 0, it?.second ?: 0) } }
    DisposableEffect(key) { onDispose { ScrollMemory.put(key, st.firstVisibleItemIndex, st.firstVisibleItemScrollOffset) } }
    return st
}
