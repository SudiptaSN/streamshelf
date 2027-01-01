package io.github.sudiptasn.streamshelf.platform

import io.github.sudiptasn.streamshelf.bridge.DownloadItem
import io.github.sudiptasn.streamshelf.bridge.DownloadState
import io.github.sudiptasn.streamshelf.bridge.MetaDetail
import io.github.sudiptasn.streamshelf.bridge.PosterShape
import io.github.sudiptasn.streamshelf.ui.detail.TitleCache
import io.github.sudiptasn.streamshelf.ui.isReleasedOn
import io.github.sudiptasn.streamshelf.ui.parseActiveEpisode
import io.github.sudiptasn.streamshelf.ui.search.visibleRecentSearches
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IncognitoStateTest {
    private fun meta(id: String) = MetaDetail(
        id = id, kind = "movie", name = "Title $id", poster = null, background = null, logo = null,
        description = null, releaseInfo = null, year = null, runtime = null, imdbRating = null,
        genres = emptyList(), cast = emptyList(), directors = emptyList(), videos = emptyList(),
        defaultVideoId = null, inLibrary = false, watched = false, resumeVideoId = null, resumePositionMs = 0L,
    )

    @Test
    fun togglesAndReflectsStateInFlow() {
        IncognitoState.setEnabled(false)
        assertFalse(IncognitoState.isEnabled())
        assertFalse(IncognitoState.enabled.value)

        IncognitoState.toggle()
        assertTrue(IncognitoState.isEnabled())
        assertTrue(IncognitoState.enabled.value)

        IncognitoState.setEnabled(false)
        assertFalse(IncognitoState.isEnabled())
    }

    @Test
    fun suppressesRecentSearchesWhenIncognitoEnabled() {
        val raw = listOf("dune", "andor")
        assertEquals(raw, visibleRecentSearches(raw, incognito = false))
        assertTrue(visibleRecentSearches(raw, incognito = true).isEmpty())
    }

    @Test
    fun titleCacheLruPromotesAccessedEntryAndClearsCleanly() {
        TitleCache.clear()
        for (i in 1..20) {
            TitleCache.loaded("movie", "tt$i", meta("tt$i"))
        }
        // Touch tt1 so tt2 becomes the least-recently-used entry.
        assertNotNull(TitleCache.details("movie", "tt1"))
        TitleCache.loaded("movie", "tt21", meta("tt21"))
        assertNotNull(TitleCache.details("movie", "tt1"))
        assertNull(TitleCache.details("movie", "tt2"))
        TitleCache.clear()
        assertNull(TitleCache.details("movie", "tt1"))
    }

    @Test
    fun parsesActiveEpisodeAndChecksFullReleaseDate() {
        val item = DownloadItem(
            id = "d1", metaId = "tt1", kind = "series", videoId = "tt1:2:7",
            title = "Show S02E07", subtitle = "", poster = null,
            state = DownloadState.DOWNLOADING, downloadedBytes = 10L, totalBytes = 100L,
            progress = 0.1f, speedBps = 1L, etaSecs = 10L, error = null,
            streamKey = "k1", fileName = null, sourceInfo = null, collection = null,
        )
        assertEquals(2 to 7, parseActiveEpisode(item))

        val today = Triple(2026, 6, 15)
        assertTrue(isReleasedOn("2026-06-14", 2026, today))
        assertTrue(isReleasedOn("2026-06-15", 2026, today))
        assertFalse(isReleasedOn("2026-12-25", 2026, today))
        assertFalse(isReleasedOn(null, 2027, today))
    }
}
