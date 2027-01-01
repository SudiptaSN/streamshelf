package io.github.sudiptasn.streamshelf.ui.settings

import io.github.sudiptasn.streamshelf.bridge.CatalogRow
import io.github.sudiptasn.streamshelf.bridge.DiscoverCatalog
import io.github.sudiptasn.streamshelf.bridge.LibraryItem
import io.github.sudiptasn.streamshelf.bridge.PosterShape
import io.github.sudiptasn.streamshelf.platform.KeyValueStore
import io.github.sudiptasn.streamshelf.player.PlayerPrefs
import io.github.sudiptasn.streamshelf.ui.library.LibraryFilter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FeedPrefsTest {
    private class MemStore : KeyValueStore {
        val strings = HashMap<String, String?>()
        val bools = HashMap<String, Boolean>()
        override fun getString(key: String) = strings[key]
        override fun putString(key: String, value: String?) {
            if (value == null) strings.remove(key) else strings[key] = value
        }
        override fun getBoolean(key: String, default: Boolean) = bools[key] ?: default
        override fun putBoolean(key: String, value: Boolean) { bools[key] = value }
    }

    private fun row(id: String, title: String) = CatalogRow(
        id = id,
        title = title,
        addonName = "Addon",
        kind = "movie",
        items = emptyList(),
        discover = null,
    )

    @Test
    fun filtersAndReordersHomeRowsAndDiscoverCatalogs() {
        val rows = listOf(row("r1", "Trending"), row("r2", "Popular"), row("r3", "New"))
        val prefs = FeedPrefs(
            hiddenHomeRows = setOf("r2"),
            homeRowOrder = listOf("r3", "r1"),
        )
        assertEquals(listOf("r3", "r1"), applyFeedPrefs(rows, prefs).map { it.id })

        val c1 = DiscoverCatalog("u1", "A", "c1", "movie", "Cat 1", emptyList(), false)
        val c2 = DiscoverCatalog("u1", "A", "c2", "movie", "Cat 2", emptyList(), false)
        val keyOf: (DiscoverCatalog) -> String = { "${it.addonUrl}|${it.catalogId}|${it.kind}" }
        val filtered = applyDiscoverPrefs(listOf(c1, c2), FeedPrefs(hiddenDiscoverCatalogs = setOf(keyOf(c1))), keyOf)
        assertEquals(listOf("c2"), filtered.map { it.catalogId })
        // Respect explicit user choice when all catalogs are hidden.
        val allHidden = applyDiscoverPrefs(listOf(c1, c2), FeedPrefs(hiddenDiscoverCatalogs = setOf(keyOf(c1), keyOf(c2))), keyOf)
        assertTrue(allHidden.isEmpty())
    }

    @Test
    fun encodePairsStripsCarriageReturnForStoreRoundTrip() {
        val store = MemStore()
        val prefs = FeedPrefs(
            knownHomeRows = listOf("r1\r" to "Row\r One"),
            knownDiscoverCatalogs = listOf("u|c|m\r" to "Catalog\r Two"),
        )
        FeedState.saveTo(store, prefs)
        val reloaded = FeedState.loadFrom(store)
        assertEquals(listOf("r1" to "Row One"), reloaded.knownHomeRows)
        assertEquals(listOf("u|c|m" to "Catalog Two"), reloaded.knownDiscoverCatalogs)
    }

    @Test
    fun persistsFeedAndPlayerPrefsAndFiltersInProgressLibrary() {
        val store = MemStore()
        val saved = FeedPrefs(
            showFeatured = false,
            showContinueWatching = true,
            blurUnwatchedThumbs = true,
            hiddenHomeRows = setOf("r2"),
            homeRowOrder = listOf("r3", "r1"),
            knownHomeRows = listOf("r1" to "Trending", "r2" to "Popular"),
            hiddenDiscoverCatalogs = setOf("u|c|movie"),
            knownDiscoverCatalogs = listOf("u|c|movie" to "Movies · Top"),
        )
        FeedState.saveTo(store, saved)
        assertEquals(saved, FeedState.loadFrom(store))

        val pStore = MemStore()
        val p = PlayerPrefs(pStore)
        p.preferredAudioLanguage = "hi"
        p.seekStepSecs = 25
        p.defaultSpeed = 1.25f
        p.tunnelingEnabled = true
        p.alwaysExternalPlayer = true
        val p2 = PlayerPrefs(pStore)
        assertEquals("hi", p2.preferredAudioLanguage)
        assertEquals(25, p2.seekStepSecs)
        assertEquals(1.25f, p2.defaultSpeed)
        assertTrue(p2.tunnelingEnabled)
        assertTrue(p2.alwaysExternalPlayer)

        val itemNew = LibraryItem(
            id = "1",
            kind = "movie",
            name = "New",
            poster = null,
            posterShape = PosterShape.POSTER,
            videoId = "1",
            season = null,
            episode = null,
            positionMs = 0L,
            durationMs = 1000L,
            progress = 0f,
            lastWatched = null,
            newEpisodes = 0,
            timesWatched = 0,
        )
        val itemProg = itemNew.copy(id = "2", name = "Half", progress = 0.5f, timesWatched = 0)
        val itemDone = itemNew.copy(id = "3", name = "Done", progress = 1f, timesWatched = 1)
        val filtered = LibraryFilter(inProgress = true).of(listOf(itemNew, itemProg, itemDone))
        assertEquals(listOf("2"), filtered.map { it.id })
        assertFalse(LibraryFilter(inProgress = true).of(listOf(itemNew, itemDone)).isNotEmpty())
    }
}
