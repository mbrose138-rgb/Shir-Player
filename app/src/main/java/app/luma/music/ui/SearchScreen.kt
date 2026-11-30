package app.luma.music.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.Normalizer

private fun norm(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()

/** Instant search: every word must match title, artist, album, album artist, genre, composer or file name. */
@Composable
fun SearchScreen(vm: MainViewModel) {
    val rows by vm.library.collectAsStateWithLifecycle()
    var q by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val index = remember(rows) {
        rows.map { r -> r to norm(listOf(r.track.title, r.track.artist, r.track.album, r.track.albumArtist, r.track.genre, r.track.composer,
            r.track.path.substringAfterLast('/')).joinToString(" ")) }
    }
    val words = norm(q).split(' ').filter { it.isNotBlank() }
    val hits = remember(index, q) { if (words.isEmpty()) emptyList() else index.filter { (_, s) -> words.all { it in s } }.map { it.first } }
    val albums = remember(hits) { albumsOf(hits).take(6) }
    val artists = remember(hits, q) { artistsOf(hits).filter { a -> words.all { it in norm(a.name) } }.take(6) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { vm.back() }
            OutlinedTextField(q, { q = it }, Modifier.weight(1f).padding(start = 8.dp).focusRequester(focus),
                placeholder = { Text("Songs, artists, albums") }, singleLine = true, shape = CircleShape,
                leadingIcon = { Icon(Icons.Rounded.Search, null) }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search))
        }
        if (vm.selection.isNotEmpty()) SelectionBar(vm, hits)
        TrackList(vm, hits, "Search: $q", Modifier.fillMaxSize(), header = {
            if (artists.isNotEmpty()) {
                item { SectionLabel("Artists") }
                artists.forEach { a ->
                    item {
                        Row(Modifier.fillMaxWidth().clickable { vm.open(Screen.Detail(ListKind.ARTIST, a.name, a.name.ifEmpty { "Unknown artist" })) }
                            .padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            InitialsAvatar(a.name.ifEmpty { "?" }, size = 40.dp)
                            Text(a.name, Modifier.padding(start = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            if (albums.isNotEmpty()) {
                item { SectionLabel("Albums") }
                albums.forEach { a -> item { AlbumRow(a) { vm.open(Screen.Detail(ListKind.ALBUM, a.key, a.name)) } } }
            }
            if (hits.isNotEmpty()) item { SectionLabel("Songs · ${hits.size}") }
            else if (words.isNotEmpty()) item { Text("No matches", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        })
    }
}
