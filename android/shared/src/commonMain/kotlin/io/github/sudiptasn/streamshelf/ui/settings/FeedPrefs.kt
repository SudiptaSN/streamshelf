package io.github.sudiptasn.streamshelf.ui.settings

import io.github.sudiptasn.streamshelf.bridge.CatalogRow
import io.github.sudiptasn.streamshelf.bridge.DiscoverCatalog
import io.github.sudiptasn.streamshelf.platform.KeyValueStore
import io.github.sudiptasn.streamshelf.platform.Platform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** User customization for Home feed rows, Discover catalogs, and episode spoiler protection. */
data class FeedPrefs(
    val showFeatured: Boolean = true,
    val showContinueWatching: Boolean = true,
    val blurUnwatchedThumbs: Boolean = false,
    val hiddenHomeRows: Set<String> = emptySet(),
    val homeRowOrder: List<String> = emptyList(),
    val knownHomeRows: List<Pair<String, String>> = emptyList(),
    val hiddenDiscoverCatalogs: Set<String> = emptySet(),
    val knownDiscoverCatalogs: List<Pair<String, String>> = emptyList(),
)

/** Filters and orders Home rows according to [prefs]; unknown/new rows appear at the end in addon order. */
fun applyFeedPrefs(rows: List<CatalogRow>, prefs: FeedPrefs): List<CatalogRow> {
    if (rows.isEmpty()) return rows
    val visible = rows.filter { it.id !in prefs.hiddenHomeRows }
    if (prefs.homeRowOrder.isEmpty()) return visible
    val rank = prefs.homeRowOrder.withIndex().associate { (i, id) -> id to i }
    return visible.withIndex()
        .sortedWith(compareBy({ rank[it.value.id] ?: Int.MAX_VALUE }, { it.index }))
        .map { it.value }
}

/** Filters Discover catalogs according to [prefs], preserving an explicit hide-all choice. */
fun applyDiscoverPrefs(
    catalogs: List<DiscoverCatalog>,
    prefs: FeedPrefs,
    keyOf: (DiscoverCatalog) -> String,
): List<DiscoverCatalog> {
    if (catalogs.isEmpty() || prefs.hiddenDiscoverCatalogs.isEmpty()) return catalogs
    return catalogs.filter { keyOf(it) !in prefs.hiddenDiscoverCatalogs }
}

/** Orders remembered Home rows according to [FeedPrefs.homeRowOrder]. */
fun orderedKnownHomeRows(prefs: FeedPrefs): List<Pair<String, String>> {
    if (prefs.homeRowOrder.isEmpty()) return prefs.knownHomeRows
    val rank = prefs.homeRowOrder.withIndex().associate { (i, id) -> id to i }
    return prefs.knownHomeRows.withIndex()
        .sortedWith(compareBy({ rank[it.value.first] ?: Int.MAX_VALUE }, { it.index }))
        .map { it.value }
}

/** Persists and broadcasts [FeedPrefs] in real time to Home, Discover, Detail, and Settings. */
object FeedState {
    private const val STORE_NAME = "feed"
    private const val KEY_FEATURED = "show_featured"
    private const val KEY_CONTINUE = "show_continue"
    private const val KEY_BLUR = "blur_unwatched"
    private const val KEY_HIDDEN_HOME = "hidden_home_rows"
    private const val KEY_HOME_ORDER = "home_row_order"
    private const val KEY_KNOWN_HOME = "known_home_rows"
    private const val KEY_HIDDEN_DISCOVER = "hidden_discover"
    private const val KEY_KNOWN_DISCOVER = "known_discover"

    @kotlin.concurrent.Volatile
    private var loaded = false

    private val _prefs = MutableStateFlow(FeedPrefs())
    val prefs: StateFlow<FeedPrefs> = _prefs

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        val store = runCatching { Platform.current.settings(STORE_NAME) }.getOrNull() ?: return
        _prefs.value = loadFrom(store)
    }

    fun reload() {
        loaded = false
        ensureLoaded()
    }

    internal fun loadFrom(store: KeyValueStore): FeedPrefs = FeedPrefs(
        showFeatured = store.getBoolean(KEY_FEATURED, true),
        showContinueWatching = store.getBoolean(KEY_CONTINUE, true),
        blurUnwatchedThumbs = store.getBoolean(KEY_BLUR, false),
        hiddenHomeRows = store.getString(KEY_HIDDEN_HOME).orEmpty().lines().filter { it.isNotBlank() }.toSet(),
        homeRowOrder = store.getString(KEY_HOME_ORDER).orEmpty().lines().filter { it.isNotBlank() }.distinct(),
        knownHomeRows = decodePairs(store.getString(KEY_KNOWN_HOME)),
        hiddenDiscoverCatalogs = store.getString(KEY_HIDDEN_DISCOVER).orEmpty().lines().filter { it.isNotBlank() }.toSet(),
        knownDiscoverCatalogs = decodePairs(store.getString(KEY_KNOWN_DISCOVER)),
    )

    internal fun saveTo(store: KeyValueStore, p: FeedPrefs) {
        store.putBoolean(KEY_FEATURED, p.showFeatured)
        store.putBoolean(KEY_CONTINUE, p.showContinueWatching)
        store.putBoolean(KEY_BLUR, p.blurUnwatchedThumbs)
        store.putString(KEY_HIDDEN_HOME, p.hiddenHomeRows.joinToString("\n"))
        store.putString(KEY_HOME_ORDER, p.homeRowOrder.distinct().joinToString("\n"))
        store.putString(KEY_KNOWN_HOME, encodePairs(p.knownHomeRows))
        store.putString(KEY_HIDDEN_DISCOVER, p.hiddenDiscoverCatalogs.joinToString("\n"))
        store.putString(KEY_KNOWN_DISCOVER, encodePairs(p.knownDiscoverCatalogs))
    }

    fun update(next: FeedPrefs) {
        loaded = true
        _prefs.value = next
        runCatching { saveTo(Platform.current.settings(STORE_NAME), next) }
    }

    fun recordHomeRows(rows: List<CatalogRow>) {
        if (rows.isEmpty()) return
        ensureLoaded()
        val cur = _prefs.value
        val pairs = rows.map { it.id to it.title.ifBlank { it.id } }.distinctBy { it.first }
        if (pairs == cur.knownHomeRows) return
        update(cur.copy(knownHomeRows = pairs))
    }

    fun recordDiscoverCatalogs(entries: List<Pair<String, String>>) {
        if (entries.isEmpty()) return
        ensureLoaded()
        val cur = _prefs.value
        val distinct = entries.distinctBy { it.first }
        if (distinct == cur.knownDiscoverCatalogs) return
        update(cur.copy(knownDiscoverCatalogs = distinct))
    }

    private fun encodePairs(pairs: List<Pair<String, String>>): String =
        pairs.joinToString("\n") { (k, v) ->
            val cleanK = k.replace("\r", "").replace('\t', ' ').replace('\n', ' ')
            val cleanV = v.replace("\r", "").replace('\t', ' ').replace('\n', ' ')
            "$cleanK\t$cleanV"
        }

    private fun decodePairs(raw: String?): List<Pair<String, String>> =
        raw.orEmpty().lines().mapNotNull { line ->
            val idx = line.indexOf('\t')
            if (idx <= 0) null else line.substring(0, idx) to line.substring(idx + 1)
        }.distinctBy { it.first }
}
