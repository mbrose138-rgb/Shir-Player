package app.luma.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

/** Compact search pill shown at the top of every list. Filters as you type. */
@Composable
fun ListSearch(query: String, onQuery: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    val focus = LocalFocusManager.current
    val cs = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).height(40.dp)
            .clip(CircleShape).background(cs.surfaceContainerHigh).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, Modifier.size(18.dp), tint = cs.onSurfaceVariant)
        Box(Modifier.weight(1f).padding(start = 8.dp), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, maxLines = 1)
            BasicTextField(
                query, onQuery, Modifier.fillMaxWidth(), singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = cs.onSurface),
                cursorBrush = SolidColor(cs.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { focus.clearFocus() }),
            )
        }
        if (query.isNotEmpty()) IconButton({ onQuery(""); focus.clearFocus() }, Modifier.size(40.dp)) {
            Icon(Icons.Rounded.Close, "Clear search", Modifier.size(18.dp), tint = cs.onSurfaceVariant)
        }
    }
}

/** True if any of [fields] contains [q] (case-insensitive). Empty query matches everything. */
fun matchesQuery(q: String, vararg fields: String): Boolean {
    val t = q.trim()
    return t.isEmpty() || fields.any { it.contains(t, ignoreCase = true) }
}

@Composable
fun NoMatches(query: String) {
    Text("Nothing matches \"$query\"", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
}
