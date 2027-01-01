package io.github.sudiptasn.streamshelf.ui.library

import io.github.sudiptasn.streamshelf.bridge.LibraryItem
import io.github.sudiptasn.streamshelf.bridge.PosterShape
import io.github.sudiptasn.streamshelf.platform.KeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals

class LibraryFilterTest {
    private fun item(id: String, kind: String, name: String, times: Int) = LibraryItem(
        id = id, kind = kind, name = name, poster = null, posterShape = PosterShape.POSTER, videoId = null, season = null, episode = null,
        positionMs = 0, durationMs = 0, progress = 0f, lastWatched = null, timesWatched = times,
    )

    /** As the core gives them. */
    private val items = listOf(
        item("1", "series", "the Wire", 12), item("2", "movie", "Alien", 1), item("3", "movie", " blade Runner", 0),
        item("4", "channel", "Cooking", 0), item("5", "movie", "Zodiac", 1),
    )

    private fun LibraryFilter.ids() = of(items).joinToString("") { it.id }

    @Test
    fun ordersAndFilters() {
        assertEquals("12345", LibraryFilter().ids())
        assertEquals("23415", LibraryFilter(sort = LibrarySort.Name).ids())
        assertEquals("51432", LibraryFilter(sort = LibrarySort.NameReverse).ids())
        // The same number: as before, the last one watched first.
        assertEquals("12534", LibraryFilter(sort = LibrarySort.MostWatched).ids())
        assertEquals("235", LibraryFilter(kind = "movie").ids())
        assertEquals("25", LibraryFilter(kind = "movie", watched = true).ids())
        assertEquals("34", LibraryFilter(watched = false).ids())
    }

    @Test
    fun theTypesAreThoseInTheLibrary() {
        assertEquals(listOf("movie", "series", "channel"), libraryKinds(items))
        val filter = LibraryFilter(kind = "channel", watched = false)
        assertEquals(filter, filter.within(libraryKinds(items)))
        assertEquals(LibraryFilter(watched = false), filter.within(listOf("movie")))
    }

    @Test
    fun itIsRemembered() {
        val values = HashMap<String, String?>()
        val store = LibraryFilterStore(object : KeyValueStore {
            override fun getString(key: String) = values[key]
            override fun putString(key: String, value: String?) { values[key] = value }
            override fun getBoolean(key: String, default: Boolean) = default
            override fun putBoolean(key: String, value: Boolean) = Unit
        })
        assertEquals(LibraryFilter(), store.load())
        for (filter in listOf(LibraryFilter("series", false, LibrarySort.Name), LibraryFilter(sort = LibrarySort.MostWatched))) {
            store.save(filter)
            assertEquals(filter, store.load())
        }
        values["sort"] = "SomethingOld"
        assertEquals(LibrarySort.LastWatched, store.load().sort)
    }

    @Test
    fun inProgressIncludesRewatchedTitles() {
        val rewatch = item("tt1", "movie", "Rewatch", 1).copy(progress = 0.4f)
        val finished = item("tt2", "movie", "Finished", 1).copy(progress = 1.0f)
        val unstarted = item("tt3", "movie", "Fresh", 0).copy(progress = 0f)
        val filtered = LibraryFilter(inProgress = true).of(listOf(rewatch, finished, unstarted))
        assertEquals(listOf("tt1"), filtered.map { it.id })
    }

    @Test
    fun nameSortUsesDeterministicIdTieBreaker() {
        val dupB = item("tt200", "movie", "Dune", 0)
        val dupA = item("tt100", "movie", "Dune", 0)
        assertEquals(
            listOf("tt100", "tt200"),
            LibraryFilter(sort = LibrarySort.Name).of(listOf(dupB, dupA)).map { it.id },
        )
        assertEquals(
            listOf("tt200", "tt100"),
            LibraryFilter(sort = LibrarySort.NameReverse).of(listOf(dupA, dupB)).map { it.id },
        )
    }
}
