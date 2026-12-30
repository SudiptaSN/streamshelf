package io.github.sudiptasn.streamshelf.ui.detail

import io.github.sudiptasn.streamshelf.bridge.DownloadItem
import io.github.sudiptasn.streamshelf.bridge.DownloadState
import io.github.sudiptasn.streamshelf.bridge.OfflineEpisode
import io.github.sudiptasn.streamshelf.bridge.OfflineLibrary
import io.github.sudiptasn.streamshelf.bridge.OfflineMovie
import io.github.sudiptasn.streamshelf.bridge.OfflineSeason
import io.github.sudiptasn.streamshelf.bridge.OfflineShow
import io.github.sudiptasn.streamshelf.local.LocalLibraryState
import io.github.sudiptasn.streamshelf.local.LocalVideoItem
import io.github.sudiptasn.streamshelf.local.ParsedMedia
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** [savedDetailOf]: a downloaded title's page when the addons cannot be asked. */
class SavedDetailTest {
    private fun episode(season: Int, episode: Int, position: Long = 0, watched: Boolean = false) = OfflineEpisode(
        downloadId = "d$season$episode", videoId = "tt1:$season:$episode", season = season, episode = episode, title = "Episode $episode",
        overview = null, thumbnailPath = "/files/thumb$episode.jpg", filePath = "/files/S${season}E$episode.mkv", sizeBytes = 1,
        positionMs = position, durationMs = 1_000, watched = watched, completedAt = 0,
    )

    private val library = OfflineLibrary(
        shows = listOf(
            OfflineShow(
                metaId = "tt1", kind = "series", name = "A show", year = 1950, posterPath = "/files/poster.jpg", description = "About it",
                episodeCount = 3, sizeBytes = 3,
                seasons = listOf(OfflineSeason(0, listOf(episode(0, 1))), OfflineSeason(2, listOf(episode(2, 1, position = 250))), OfflineSeason(1, listOf(episode(1, 5, watched = true)))),
            ),
        ),
        movies = listOf(
            OfflineMovie(
                downloadId = "m", metaId = "tt2", kind = "movie", videoId = "tt2", name = "A film", year = 1940, posterPath = "/files/film.jpg",
                description = "Film", filePath = "/files/film.mp4", sizeBytes = 1, positionMs = 0, durationMs = 0, watched = false, completedAt = 0,
            ),
        ),
    )

    @Test
    fun aMovieIsPlayableByItsVideo() {
        val meta = savedDetailOf(library, "tt2")!!
        assertEquals("A film", meta.name)
        assertEquals("tt2", meta.defaultVideoId)
        assertEquals("/files/film.jpg", meta.poster)
        assertEquals("1940", meta.releaseInfo)
        assertTrue(meta.videos.isEmpty())
    }

    @Test
    fun aShowListsItsDownloadedEpisodesInOrderWithSpecialsLast() {
        val meta = savedDetailOf(library, "tt1")!!
        assertNull(meta.defaultVideoId)
        assertEquals(listOf("tt1:1:5", "tt1:2:1", "tt1:0:1"), meta.videos.map { it.id })
        assertEquals(0.25f, meta.videos[1].progress)
        assertTrue(meta.videos[0].watched)
        assertEquals("/files/thumb5.jpg", meta.videos[0].thumbnail)
    }

    @Test
    fun nothingDownloadedGivesNothing() {
        assertNull(savedDetailOf(library, "tt3"))
    }

    @Test
    fun activeDownloadsAndLocalLibrarySupplyFallbackMetadata() {
        val queuedMovie = DownloadItem(
            id = "q1", metaId = "tt999", kind = "movie", videoId = "tt999",
            title = "In Progress Film", subtitle = "2025", poster = "/poster.jpg",
            state = DownloadState.DOWNLOADING, downloadedBytes = 100L, totalBytes = 1000L,
            progress = 0.1f, speedBps = 50L, etaSecs = 18L, error = null, streamKey = "k",
            fileName = "In.Progress.Film.2025.1080p.mkv", sourceInfo = "Torrent", collection = "My Collection",
        )
        val fromQueue = savedDetailOf(library, listOf(queuedMovie), LocalLibraryState(), "tt999")!!
        assertEquals("In Progress Film", fromQueue.name)
        assertEquals("movie", fromQueue.kind)
        assertEquals(2025, fromQueue.year)
        assertEquals("tt999", fromQueue.defaultVideoId)

        val queuedEp = queuedMovie.copy(
            id = "q2", metaId = "tt888", kind = "series", videoId = "tt888:2:4",
            title = "Queued Show", subtitle = "S02E04 - Episode Four",
        )
        val fromShowQueue = savedDetailOf(library, listOf(queuedEp), LocalLibraryState(), "tt888")!!
        assertEquals("series", fromShowQueue.kind)
        assertEquals(2, fromShowQueue.videos.single().season)
        assertEquals(4, fromShowQueue.videos.single().episode)

        val localMovie = LocalVideoItem(
            uri = "/storage/Movies/Local.2020.mkv", fileName = "Local.2020.mkv",
            relativePath = "Movies/Local.2020.mkv", sizeBytes = 500L, root = "/storage",
            parsed = ParsedMedia(title = "Local Film", year = 2020, isSeries = false),
            metaId = "tt777", matchedKind = "movie", displayTitle = "Local Film",
        )
        val fromLocal = savedDetailOf(library, emptyList(), LocalLibraryState(movies = listOf(localMovie)), "tt777")!!
        assertEquals("Local Film", fromLocal.name)
        assertEquals(2020, fromLocal.year)

        CollectionContext.remember("tt555", "Test Saga")
        assertEquals("Test Saga", CollectionContext.get("tt555"))
    }
}
