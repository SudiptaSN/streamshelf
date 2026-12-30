package io.github.sudiptasn.streamshelf.ui.home

import androidx.compose.foundation.background
import io.github.sudiptasn.streamshelf.bridge.CatalogRow
import io.github.sudiptasn.streamshelf.bridge.HomeRow
import io.github.sudiptasn.streamshelf.bridge.MetaPreview
import io.github.sudiptasn.streamshelf.live.Kinds
import io.github.sudiptasn.streamshelf.ui.search.inOrder
import io.github.sudiptasn.streamshelf.ui.search.withoutDoubles

/**
 * The rows of Home by their place (`HomeRow.index`, `HomeRowLoaded.index`) while a load runs:
 * what was there stays until its place is loaded anew, so the screen is never empty in between.
 * Not thread-safe: use it from one thread (the view model's).
 */
class HomeBoard {
    private val shown = HashMap<Int, CatalogRow>()
    private val loaded = HashSet<Int>()
    private var samePlaces = true
    private var over = false

    val isEmpty: Boolean get() = shown.isEmpty()

    /** The rows in their order, cleaned up as those of a search. */
    val rows: List<CatalogRow> get() = inOrder(shown)

    /** The rows saved at the last load, where nothing newer is there yet; too late when the load is over. */
    fun seed(saved: List<HomeRow>) {
        if (over && !isEmpty) return
        val ids = shown.values.mapTo(HashSet()) { it.id }
        saved.forEach { if (it.index !in shown && it.row.id !in ids) shown[it.index] = withoutDoubles(it.row) }
    }

    /**
     * A load starts. [samePlaces]: false when the installed addons may be others than at the
     * last load (a login, an addon added or removed): a place then says nothing about the row
     * that was there.
     */
    fun begin(samePlaces: Boolean) {
        loaded.clear()
        over = false
        this.samePlaces = samePlaces
    }

    fun put(index: Int, row: CatalogRow) {
        // The same catalog at its old place.
        shown.entries.removeAll { it.key !in loaded && it.value.id == row.id }
        shown[index] = withoutDoubles(row)
        loaded += index
    }

    /**
     * The load is over: of the rows it did not bring, only those stay whose addon could not be
     * asked ([failed]). The others are empty now, or their catalog is gone.
     */
    fun finish(failed: Collection<Int>) {
        over = true
        val kept = if (samePlaces) failed.toSet() else emptySet()
        shown.keys.removeAll { it !in loaded && it !in kept }
    }
}

/**
 * The big picture on top of Home. It stays the title it is ([current]) for as long as a row has
 * it: it must not change under the user's eyes each time a row arrives. Else the first title
 * of the first row that has a backdrop.
 *
 * [pictured] (a TV, where it lies across the screen): a film or series with a backdrop out of any row comes
 * first. The row that answers first may be the one of an addon on this device, with channels that have none.
 */
fun featuredOf(rows: List<CatalogRow>, current: MetaPreview?, pictured: Boolean = false): MetaPreview? {
    if (pictured) {
        val wide = rows.asSequence().flatMap { it.items }.filter { !it.background.isNullOrBlank() && !Kinds.isOnAir(it.kind) }
        (wide.firstOrNull { it.id == current?.id && it.kind == current.kind } ?: wide.firstOrNull())?.let { return it }
    }
    if (current != null) {
        rows.forEach { row -> row.items.firstOrNull { it.id == current.id && it.kind == current.kind }?.let { return it } }
    }
    val first = rows.firstOrNull()?.items.orEmpty()
    return first.firstOrNull { !it.background.isNullOrBlank() } ?: first.firstOrNull()
}

/**
 * Picks up to [maxItems] unique titles for the auto-rotating Home featured hero carousel.
 * Prefers backdrop-bearing films/series (excluding live/on-air channels) and falls back to
 * any items if none have backdrops yet. Keeps [current] intact while incremental rows stream in.
 */
fun featuredListOf(
    rows: List<CatalogRow>,
    current: List<MetaPreview>,
    maxItems: Int = 8,
    pictured: Boolean = false,
): List<MetaPreview> {
    if (rows.isEmpty() || maxItems <= 0) return emptyList()
    val pool = rows.asSequence().flatMap { it.items }
    val picked = LinkedHashMap<Pair<String, String>, MetaPreview>()

    // Preserve currently displayed slides when they still exist so the carousel never jumps mid-load.
    if (current.isNotEmpty()) {
        val lookup = HashMap<Pair<String, String>, MetaPreview>()
        pool.forEach { lookup.putIfAbsent(it.kind to it.id, it) }
        for (item in current) {
            if (picked.size >= maxItems) break
            lookup[item.kind to item.id]?.let { picked[it.kind to it.id] = it }
        }
    }

    // Fill remaining slots round-robin across rows (with backdrops and non-live items first).
    val wideRows = rows.map { row ->
        row.items.filter { !it.background.isNullOrBlank() && !Kinds.isOnAir(it.kind) }
    }.filter { it.isNotEmpty() }
    var col = 0
    while (picked.size < maxItems && wideRows.isNotEmpty()) {
        var addedAny = false
        for (r in wideRows) {
            if (picked.size >= maxItems) break
            val item = r.getOrNull(col) ?: continue
            addedAny = true
            picked.putIfAbsent(item.kind to item.id, item)
        }
        if (!addedAny) break
        col++
    }

    if (picked.isEmpty() && !pictured) {
        for (item in pool) {
            if (picked.size >= maxItems) break
            picked.putIfAbsent(item.kind to item.id, item)
        }
    }
    return picked.values.toList()
}
