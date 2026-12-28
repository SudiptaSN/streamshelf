package dev.streamdl.app.ui.downloads

import dev.streamdl.app.bridge.DownloadItem
import dev.streamdl.app.bridge.DownloadState
import dev.streamdl.app.bridge.OfflineEpisode
import dev.streamdl.app.bridge.OfflineMovie
import dev.streamdl.app.bridge.OfflineSeason
import dev.streamdl.app.bridge.OfflineShow
import dev.streamdl.app.local.LocalShowGroup
import dev.streamdl.app.local.LocalVideoItem
import dev.streamdl.app.local.ParsedMedia
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UnifiedDownloadsTest {
    @Test
    fun deduplicatesSeasonDownloadsAgainstLocalLibrary() {
        val offlineShow = OfflineShow(
            metaId = "tt0108778",
            kind = "series",
            name = "Friends",
            year = 1994,
            posterPath = null,
            description = null,
            episodeCount = 1,
            sizeBytes = 500_000L,
            seasons = listOf(
                OfflineSeason(
                    season = 6,
                    episodes = listOf(
                        OfflineEpisode(
                            downloadId = "d1",
                            videoId = "tt0108778:6:1",
                            season = 6,
                            episode = 1,
                            title = "The One After Vegas",
                            overview = null,
                            thumbnailPath = null,
                            filePath = "/storage/emulated/0/Download/VeloDL/Shows/Friends (1994)/Season 06/Friends.S06E01.mkv",
                            sizeBytes = 500_000L,
                            positionMs = 0L,
                            durationMs = 0L,
                            watched = false,
                            completedAt = 1L,
                        ),
                    ),
                ),
            ),
        )
        val duplicateLocal = LocalVideoItem(
            uri = "content://com.android.externalstorage.documents/document/Friends.S06E01.mkv",
            fileName = "Friends.S06E01.mkv",
            relativePath = "Shows/Friends (1994)/Season 06/Friends.S06E01.mkv",
            sizeBytes = 500_000L,
            root = "content://root",
            parsed = ParsedMedia(title = "Friends", year = 1994, isSeries = true, season = 6, episode = 1),
            metaId = "tt0108778",
            matchedKind = "series",
            displayTitle = "Friends",
        )
        val uniqueLocal = duplicateLocal.copy(
            uri = "/other/Friends.S06E02.mkv",
            fileName = "Friends.S06E02.mkv",
            sizeBytes = 600_000L,
            parsed = ParsedMedia(title = "Friends", year = 1994, isSeries = true, season = 6, episode = 2),
        )
        val localShow = LocalShowGroup(
            key = "friends",
            metaId = "tt0108778",
            name = "Friends",
            year = 1994,
            poster = null,
            totalBytes = 1_100_000L,
            episodes = listOf(duplicateLocal, uniqueLocal),
        )

        val unified = unifyShows(listOf(offlineShow), listOf(localShow))
        assertEquals(1, unified.size)
        assertEquals(2, unified.single().episodeCount)
        assertEquals(1, unified.single().uniqueLocalCount)
        assertEquals(1_100_000L, unified.single().sizeBytes)
    }

    @Test
    fun groupsCollectionMoviesInBothDownloadedAndQueueViews() {
        val m1 = OfflineMovie(
            downloadId = "m1", metaId = "tt1160419", kind = "movie", videoId = "tt1160419",
            name = "Dune", year = 2021, posterPath = null, description = null,
            filePath = "/Downloads/VeloDL/Movies/Dune Collection/Dune.2021.mkv",
            sizeBytes = 1000L, positionMs = 0L, durationMs = 0L, watched = true, completedAt = 1L,
            collection = "Dune Collection",
        )
        val m2 = m1.copy(
            downloadId = "m2", metaId = "tt15239678", videoId = "tt15239678",
            name = "Dune: Part Two", year = 2024,
            filePath = "/Downloads/VeloDL/Movies/Dune Collection/Dune.Part.Two.2024.mkv",
            watched = false,
        )
        val standalone = m1.copy(
            downloadId = "s1", metaId = "tt1375666", videoId = "tt1375666",
            name = "Inception", year = 2010,
            filePath = "/Downloads/VeloDL/Movies/Inception (2010)/Inception.2010.mkv",
            collection = null,
        )

        val unifiedMovies = unifyMovies(listOf(m1, m2, standalone), emptyList())
        assertEquals(2, unifiedMovies.size)
        val col = unifiedMovies.first { it is UnifiedMovieEntry.CollectionGroup } as UnifiedMovieEntry.CollectionGroup
        assertEquals("Dune Collection", col.name)
        assertEquals(2, col.count)
        assertEquals(1, col.watchedCount)
        assertTrue(unifiedMovies.any { it is UnifiedMovieEntry.Single && it.movie.metaId == "tt1375666" })

        val q1 = DownloadItem(
            id = "q1", metaId = "tt1160419", kind = "movie", videoId = "tt1160419",
            title = "Dune", subtitle = "2021", poster = null, state = DownloadState.DOWNLOADING,
            downloadedBytes = 100L, totalBytes = 1000L, progress = 0.1f, speedBps = 10L,
            etaSecs = 90L, error = null, streamKey = "k1", fileName = null, sourceInfo = null,
            collection = "Dune Collection",
        )
        val q2 = q1.copy(id = "q2", metaId = "tt15239678", videoId = "tt15239678", title = "Dune: Part Two")
        val groupedQueue = groupActiveDownloads(listOf(q1, q2))
        assertEquals(1, groupedQueue.size)
        val qGroup = groupedQueue.single() as QueueEntry.Group
        assertEquals("collection", qGroup.kind)
        assertEquals("Dune Collection", qGroup.title)
        assertEquals(2, qGroup.items.size)
    }
}
