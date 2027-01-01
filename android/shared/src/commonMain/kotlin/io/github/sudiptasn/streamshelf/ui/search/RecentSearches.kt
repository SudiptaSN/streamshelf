package io.github.sudiptasn.streamshelf.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.sudiptasn.streamshelf.core.CoreProvider
import io.github.sudiptasn.streamshelf.core.StreamCore
import io.github.sudiptasn.streamshelf.core.ioDispatcher
import io.github.sudiptasn.streamshelf.ui.common.IconButton
import io.github.sudiptasn.streamshelf.ui.common.PageSide
import io.github.sudiptasn.streamshelf.ui.common.SectionLabel
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.icons.Close
import io.github.sudiptasn.streamshelf.ui.icons.Icons
import io.github.sudiptasn.streamshelf.ui.icons.Schedule
import io.github.sudiptasn.streamshelf.ui.theme.Palette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What was searched for lately (`StreamCore.recentSearches`). The search runs while the user
 * types, so it does not say which words were meant: a search is remembered when one of its
 * results is opened, or with the keyboard's search key.
 */
class RecentSearchesViewModel : ViewModel() {
    private val _searches = MutableStateFlow(emptyList<String>())
    val searches: StateFlow<List<String>> = _searches

    init {
        viewModelScope.launch {
            io.github.sudiptasn.streamshelf.platform.IncognitoState.enabled.collect { incognito ->
                if (incognito) {
                    _searches.value = emptyList()
                } else {
                    change { }
                }
            }
        }
    }

    fun remember(query: String) {
        if (io.github.sudiptasn.streamshelf.platform.IncognitoState.isEnabled()) return
        val text = query.trim()
        if (text.length >= 2) change { it.rememberSearch(text) }
    }

    /** Null: all of them. */
    fun forget(query: String?) = change { it.forgetSearch(query) }

    private fun change(action: (StreamCore) -> Unit) {
        viewModelScope.launch {
            try {
                val core = CoreProvider.await()
                val loaded = withContext(ioDispatcher) {
                    action(core)
                    core.recentSearches()
                }
                _searches.value = visibleRecentSearches(loaded, io.github.sudiptasn.streamshelf.platform.IncognitoState.isEnabled())
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
            }
        }
    }
}

internal fun visibleRecentSearches(raw: List<String>, incognito: Boolean): List<String> =
    if (incognito) emptyList() else raw

@Composable
fun RecentSearches(searches: List<String>, onSearch: (String) -> Unit, onForget: (String?) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "label") {
            SectionLabel("Recent") { TextButton(onClick = { onForget(null) }) { Text("Clear all") } }
        }
        items(searches, key = { "s:$it" }) { search ->
            Row(
                Modifier.fillMaxWidth().clickable { onSearch(search) }.heightIn(min = 48.dp).padding(start = PageSide, end = PageSide - 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = Palette.TextFaint, modifier = Modifier.size(20.dp))
                Text(search, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                IconButton(onClick = { onForget(search) }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Remove $search", tint = Palette.TextFaint, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}
