package io.github.sudiptasn.streamshelf.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import io.github.sudiptasn.streamshelf.bridge.LibraryItem
import io.github.sudiptasn.streamshelf.live.Kinds
import io.github.sudiptasn.streamshelf.platform.KeyValueStore
import io.github.sudiptasn.streamshelf.platform.Platform
import io.github.sudiptasn.streamshelf.player.amberChip
import io.github.sudiptasn.streamshelf.ui.common.DropdownMenuItem
import io.github.sudiptasn.streamshelf.ui.common.FilterChip
import io.github.sudiptasn.streamshelf.ui.common.Menu
import io.github.sudiptasn.streamshelf.ui.common.PageSide
import io.github.sudiptasn.streamshelf.ui.common.SectionLabel
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.icons.ArrowDropDown
import io.github.sudiptasn.streamshelf.ui.icons.Check
import io.github.sudiptasn.streamshelf.ui.icons.Icons
import io.github.sudiptasn.streamshelf.ui.theme.Palette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The orders of Stremio's library. "Watched" and "Not watched", orders there, are filters here. */
enum class LibrarySort(val label: String) {
    LastWatched("Last watched"),
    Name("A to Z"),
    NameReverse("Z to A"),
    MostWatched("Most watched"),
}

/** What the Library shows of the user's titles. [kind] null: every type. [watched] null: both. */
data class LibraryFilter(
    val kind: String? = null,
    val watched: Boolean? = null,
    val sort: LibrarySort = LibrarySort.LastWatched,
    val inProgress: Boolean = false,
) {

    /** [items] as the core gives them: the one watched (or added) last first. */
    fun of(items: List<LibraryItem>): List<LibraryItem> {
        val shown = items.filter {
            (kind == null || it.kind == kind) &&
                (watched == null || (it.timesWatched > 0) == watched) &&
                (!inProgress || (it.progress > 0f && it.progress < 1f))
        }
        return when (sort) {
            LibrarySort.LastWatched -> shown
            LibrarySort.Name -> shown.sortedWith(compareBy<LibraryItem>({ it.name.trim().lowercase() }, { it.id }))
            LibrarySort.NameReverse -> shown.sortedWith(
                compareByDescending<LibraryItem> { it.name.trim().lowercase() }.thenByDescending { it.id },
            )
            LibrarySort.MostWatched -> shown.sortedByDescending { it.timesWatched }
        }
    }

    /** Without a type the library has no titles of (any more): its chip is gone, too. */
    fun within(kinds: List<String>): LibraryFilter = if (kind == null || kind in kinds) this else copy(kind = null)
}

/** The types in the library: movies and series first, the rest by name. */
fun libraryKinds(items: List<LibraryItem>): List<String> =
    items.map { it.kind }.distinct().sortedWith(compareBy({ listOf("movie", "series").indexOf(it).let { i -> if (i < 0) 9 else i } }, { it }))

/** A type as a chip says it. */
fun kindPlural(kind: String): String = Kinds.label(kind)

/** The filter, remembered on the device. */
class LibraryFilterStore(private val store: KeyValueStore) {
    fun load() = LibraryFilter(
        kind = store.getString("kind"),
        watched = store.getString("watched")?.toBooleanStrictOrNull(),
        inProgress = store.getBoolean("in_progress", false),
        sort = LibrarySort.entries.firstOrNull { it.name == store.getString("sort") } ?: LibrarySort.LastWatched,
    )

    fun save(filter: LibraryFilter) {
        store.putString("kind", filter.kind)
        store.putString("watched", filter.watched?.toString())
        store.putBoolean("in_progress", filter.inProgress)
        store.putString("sort", filter.sort.name)
    }
}

class LibraryFilterViewModel : ViewModel() {
    private val store = LibraryFilterStore(Platform.current.settings("library"))
    private val _filter = MutableStateFlow(store.load())
    val filter: StateFlow<LibraryFilter> = _filter

    fun set(filter: LibraryFilter) {
        _filter.value = filter
        store.save(filter)
    }
}

/** Above the titles: their order at the label, and chips for the type and what was watched. Scrolls edge to edge. */
@Composable
fun LibraryFilterBar(filter: LibraryFilter, kinds: List<String>, onChange: (LibraryFilter) -> Unit) {
    val colors = amberChip()
    Column {
        SectionLabel("All titles") { SortMenu(filter.sort, onSelect = { onChange(filter.copy(sort = it)) }) }
        LazyRow(contentPadding = PaddingValues(horizontal = PageSide), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (kinds.size > 1) {
                item(key = "all") { FilterChip(selected = filter.kind == null, onClick = { onChange(filter.copy(kind = null)) }, label = { Text("All") }, colors = colors) }
                items(kinds, key = { "k:$it" }) { kind ->
                    FilterChip(selected = filter.kind == kind, onClick = { onChange(filter.copy(kind = kind)) }, label = { Text(kindPlural(kind)) }, colors = colors)
                }
            }
            item(key = "in_progress") {
                FilterChip(
                    selected = filter.inProgress,
                    onClick = { onChange(filter.copy(inProgress = !filter.inProgress, watched = if (!filter.inProgress) null else filter.watched)) },
                    label = { Text("In progress") },
                    colors = colors,
                )
            }
            // Either or none of them: a second tap takes it off.
            for ((label, watched) in listOf("Not watched" to false, "Watched" to true)) {
                item(key = label) {
                    val selected = filter.watched == watched
                    FilterChip(selected = selected, onClick = { onChange(filter.copy(watched = if (selected) null else watched, inProgress = if (!selected) false else filter.inProgress)) }, label = { Text(label) }, colors = colors)
                }
            }
        }
    }
}

@Composable
private fun SortMenu(sort: LibrarySort, onSelect: (LibrarySort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }, contentPadding = PaddingValues(start = 12.dp, end = 6.dp)) {
            Text(sort.label, Modifier.semantics { contentDescription = "Order: ${sort.label}" })
            Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(22.dp))
        }
        Menu(expanded = open, onDismiss = { open = false }) {
            LibrarySort.entries.forEach { entry ->
                DropdownMenuItem(
                    text = { Text(entry.label) },
                    trailingIcon = if (entry == sort) ({ Icon(Icons.Rounded.Check, contentDescription = "Chosen", tint = Palette.Amber) }) else null,
                    onClick = {
                        open = false
                        onSelect(entry)
                    },
                )
            }
        }
    }
}
