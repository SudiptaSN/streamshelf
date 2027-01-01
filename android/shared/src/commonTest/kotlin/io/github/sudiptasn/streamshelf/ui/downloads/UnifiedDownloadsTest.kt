package io.github.sudiptasn.streamshelf.ui.downloads

import io.github.sudiptasn.streamshelf.bridge.DownloadItem
import io.github.sudiptasn.streamshelf.bridge.DownloadState
import io.github.sudiptasn.streamshelf.bridge.MetaDetail
import io.github.sudiptasn.streamshelf.bridge.OfflineEpisode
import io.github.sudiptasn.streamshelf.bridge.OfflineMovie
import io.github.sudiptasn.streamshelf.bridge.OfflineSeason
import io.github.sudiptasn.streamshelf.bridge.OfflineShow
import io.github.sudiptasn.streamshelf.bridge.Video
import io.github.sudiptasn.streamshelf.local.LocalLibraryState
import io.github.sudiptasn.streamshelf.local.LocalShowGroup
import io.github.sudiptasn.streamshelf.local.LocalVideoItem
import io.github.sudiptasn.streamshelf.local.ParsedMedia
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
                            filePath = "/storage/emulated/0/Download/StreamShelf/Shows/Friends (1994)/Season 06/Friends.S06E01.mkv",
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
            filePath = "/Downloads/StreamShelf/Movies/Dune Collection/Dune.2021.mkv",
            sizeBytes = 1000L, positionMs = 0L, durationMs = 0L, watched = true, completedAt = 1L,
            collection = "Dune Collection",
        )
        val m2 = m1.copy(
            downloadId = "m2", metaId = "tt15239678", videoId = "tt15239678",
            name = "Dune: Part Two", year = 2024,
            filePath = "/Downloads/StreamShelf/Movies/Dune Collection/Dune.Part.Two.2024.mkv",
            watched = false,
        )
        val standalone = m1.copy(
            downloadId = "s1", metaId = "tt1375666", videoId = "tt1375666",
            name = "Inception", year = 2010,
            filePath = "/Downloads/StreamShelf/Movies/Inception (2010)/Inception.2010.mkv",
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

    @Test
    fun prunesDeletedItemsFromLocalLibraryImmediately() {
        val ep1 = LocalVideoItem(
            uri = "/storage/Download/StreamShelf/Shows/Friends (1994)/Season 06/Friends.S06E01.mkv",
            fileName = "Friends.S06E01.mkv",
            relativePath = "Shows/Friends (1994)/Season 06/Friends.S06E01.mkv",
            sizeBytes = 500_000L,
            root = "/storage/Download/StreamShelf",
            parsed = ParsedMedia(title = "Friends", year = 1994, isSeries = true, season = 6, episode = 1),
            metaId = "tt0108778",
            matchedKind = "series",
            displayTitle = "Friends",
        )
        val ep2 = ep1.copy(
            uri = "/storage/Download/StreamShelf/Shows/Friends (1994)/Season 06/Friends.S06E02.mkv",
            fileName = "Friends.S06E02.mkv",
            sizeBytes = 600_000L,
            parsed = ParsedMedia(title = "Friends", year = 1994, isSeries = true, season = 6, episode = 2),
        )
        val otherShow = LocalShowGroup(
            key = "other",
            metaId = "tt0944947",
            name = "Other Show",
            year = 2011,
            poster = null,
            totalBytes = 700_000L,
            episodes = listOf(ep2.copy(uri = "/other/s01e01.mkv", fileName = "s01e01.mkv", metaId = "tt0944947", parsed = ParsedMedia(title = "Other Show", isSeries = true, season = 1, episode = 1), sizeBytes = 700_000L)),
        )
        val movie1 = LocalVideoItem(
            uri = "/storage/Download/StreamShelf/Movies/Dune (2021)/Dune.2021.mkv",
            fileName = "Dune.2021.mkv",
            relativePath = "Movies/Dune (2021)/Dune.2021.mkv",
            sizeBytes = 1_000_000L,
            root = "/storage/Download/StreamShelf",
            parsed = ParsedMedia(title = "Dune", year = 2021, isSeries = false),
            metaId = "tt1160419",
            matchedKind = "movie",
            displayTitle = "Dune",
        )
        val movie2 = movie1.copy(
            uri = "/storage/Download/StreamShelf/Movies/Inception (2010)/Inception.2010.mkv",
            fileName = "Inception.2010.mkv",
            metaId = "tt1375666",
            displayTitle = "Inception",
        )
        val initial = LocalLibraryState(
            shows = listOf(
                LocalShowGroup("friends", "tt0108778", "Friends", 1994, null, 1_100_000L, listOf(ep1, ep2)),
                otherShow,
            ),
            movies = listOf(movie1, movie2),
        )

        val afterEpDelete = pruneLocalLibrary(
            state = initial,
            epKeys = setOf("tt0108778:6:1"),
            metaIds = setOf("tt1160419"),
        )
        assertEquals(2, afterEpDelete.shows.size)
        assertEquals(1, afterEpDelete.shows.first { it.metaId == "tt0108778" }.episodes.size)
        assertEquals(600_000L, afterEpDelete.shows.first { it.metaId == "tt0108778" }.totalBytes)
        assertEquals(1, afterEpDelete.movies.size)
        assertEquals("tt1375666", afterEpDelete.movies.single().metaId)

        val afterWholeShowDelete = pruneLocalLibrary(
            state = afterEpDelete,
            metaIds = setOf("tt0108778"),
        )
        assertEquals(1, afterWholeShowDelete.shows.size)
        assertEquals("tt0944947", afterWholeShowDelete.shows.single().metaId)
    }

    @Test
    fun unifyMoviesMergesMixedCaseAndExplicitWithInferredCollectionsWithoutDuplicateKeys() {
        fun mv(id: String, metaId: String, name: String, year: Int, file: String, col: String?) = OfflineMovie(
            downloadId = id,
            metaId = metaId,
            kind = "movie",
            videoId = metaId,
            name = name,
            year = year,
            posterPath = null,
            description = null,
            filePath = file,
            sizeBytes = 1_000L,
            positionMs = 0L,
            durationMs = 0L,
            watched = false,
            completedAt = 1L,
            collection = col,
        )
        val m1 = mv("d1", "tt1", "Dune", 2021, "/Download/StreamShelf/Movies/Dune Collection/Dune.mkv", "Dune Collection")
        val m2 = mv("d2", "tt2", "Dune Part Two", 2024, "/Download/StreamShelf/Movies/Dune Collection/Dune2.mkv", "dune collection")
        val m3 = mv("d3", "tt3", "Dune Messiah", 2026, "/Download/StreamShelf/Movies/Dune Collection/Dune3.mkv", null)
        val m4 = mv("d4", "tt4", "Dune Extra", 2027, "/Download/StreamShelf/Movies/Dune Collection/Dune4.mkv", null)

        val entries = unifyMovies(listOf(m1, m2, m3, m4), emptyList())
        assertEquals(entries.size, entries.map { it.key }.distinct().size)
        val col = entries.single() as UnifiedMovieEntry.CollectionGroup
        assertEquals("Dune Collection", col.name)
        assertEquals(4, col.movies.size)
    }

    @Test
    fun unifyMoviesGroupsLocalOnlyAndNestedSmartOrganizedCollections() {
        fun local(uri: String, rel: String, metaId: String, title: String, year: Int) = LocalVideoItem(
            uri = uri,
            fileName = rel.substringAfterLast('/'),
            relativePath = rel,
            sizeBytes = 1_000_000L,
            root = "/storage/Download/StreamShelf",
            parsed = ParsedMedia(title = title, year = year, isSeries = false, season = null, episode = null),
            metaId = metaId,
            displayTitle = title,
            year = year,
            poster = null,
            description = null,
        )
        val l1 = local("u1", "Movies/John Wick Collection/John Wick (2014).mkv", "tt2911666", "John Wick", 2014)
        val l2 = local("u2", "VeloDL/MOVIES/john wick collection/John Wick 2 (2017).mkv", "tt4425200", "John Wick: Chapter 2", 2017)
        val solo = local("u3", "Movies/Inception (2010)/Inception (2010).mkv", "tt1375666", "Inception", 2010)
        val off = OfflineMovie(
            downloadId = "d9",
            metaId = "tt1160419",
            kind = "movie",
            videoId = "tt1160419",
            name = "Dune",
            year = 2021,
            posterPath = null,
            description = null,
            filePath = "/Download/StreamShelf/Movies/Dune Collection/Dune (2021).mkv",
            sizeBytes = 2_000_000L,
            positionMs = 0L,
            durationMs = 0L,
            watched = false,
            completedAt = 1L,
            collection = null,
        )
        val locDune = local("u4", "Movies/Dune Collection/Dune Part Two (2024).mkv", "tt15239678", "Dune: Part Two", 2024)

        val entries = unifyMovies(listOf(off), listOf(l1, l2, solo, locDune))
        assertEquals(3, entries.size)
        assertEquals(entries.size, entries.map { it.key }.distinct().size)
        val wick = entries.first { it.key == "col:john wick collection" } as UnifiedMovieEntry.CollectionGroup
        assertEquals(0, wick.movies.size)
        assertEquals(2, wick.localMovies.size)
        val dune = entries.first { it.key == "col:dune collection" } as UnifiedMovieEntry.CollectionGroup
        assertEquals(1, dune.movies.size)
        assertEquals(1, dune.localMovies.size)
        assertTrue(entries.any { it is UnifiedMovieEntry.LocalSingle && it.movie.metaId == "tt1375666" })
    }

    @Test
    fun resolveLocalAndOfflineEpisodeDisplayEnrichesFromMetaAndFallsBackCleanly() {
        val localEp = LocalVideoItem(
            uri = "/local/Friends.S06E01.1080p.mkv",
            fileName = "Friends.S06E01.1080p.mkv",
            relativePath = "Shows/Friends/Season 06/Friends.S06E01.1080p.mkv",
            sizeBytes = 600_000L,
            root = "/local",
            parsed = ParsedMedia(title = "Friends", year = 1994, isSeries = true, season = 6, episode = 1),
            metaId = "tt0108778",
            matchedKind = "series",
            displayTitle = "Friends",
            description = "Cached local overview",
        )
        val localShow = LocalShowGroup(
            key = "tt0108778",
            metaId = "tt0108778",
            name = "Friends",
            year = 1994,
            poster = null,
            totalBytes = 600_000L,
            episodes = listOf(localEp),
            description = "Cached local overview",
        )
        val entry = unifyShows(emptyList(), listOf(localShow)).single()
        val meta = MetaDetail(
            id = "tt0108778",
            kind = "series",
            name = "Friends",
            poster = "https://images.example/friends.jpg",
            background = null,
            logo = null,
            description = "Six friends navigate life in New York.",
            releaseInfo = "1994-2004",
            year = 1994,
            runtime = null,
            imdbRating = null,
            genres = emptyList(),
            cast = emptyList(),
            directors = emptyList(),
            videos = listOf(
                Video(
                    id = "tt0108778:6:1",
                    title = "The One After Vegas",
                    season = 6,
                    episode = 1,
                    released = null,
                    overview = "Ross and Rachel wake up married.",
                    thumbnail = "https://episodes.example/s6e1.jpg",
                    watched = true,
                    progress = 0.5f,
                ),
            ),
            defaultVideoId = null,
            inLibrary = true,
            watched = false,
            resumeVideoId = null,
            resumePositionMs = 0,
        )

        val richSummary = resolveShowSummary(entry, meta)
        assertEquals("https://images.example/friends.jpg", richSummary.poster)
        assertEquals("Six friends navigate life in New York.", richSummary.description)

        val fallbackSummary = resolveShowSummary(entry, null)
        assertEquals("Cached local overview", fallbackSummary.description)

        val richLocal = resolveLocalEpisodeDisplay(localEp, meta)
        assertEquals("The One After Vegas", richLocal.title)
        assertEquals("https://episodes.example/s6e1.jpg", richLocal.thumbnail)
        assertEquals("Ross and Rachel wake up married.", richLocal.overview)
        assertTrue(richLocal.watched)
        assertEquals(0f, richLocal.progress)
        assertTrue(richLocal.showNumber)

        val fallbackLocal = resolveLocalEpisodeDisplay(localEp, null)
        assertEquals("Friends.S06E01.1080p", fallbackLocal.title)
        assertEquals(null, fallbackLocal.thumbnail)
        assertTrue(!fallbackLocal.watched)

        val offlineEp = OfflineEpisode(
            downloadId = "d1",
            videoId = "tt0108778:6:1",
            season = 6,
            episode = 1,
            title = "",
            overview = null,
            thumbnailPath = null,
            filePath = "/dl/Friends.S06E01.mkv",
            sizeBytes = 700_000L,
            positionMs = 300_000L,
            durationMs = 1_200_000L,
            watched = false,
            completedAt = 1L,
        )
        val enrichedOffline = resolveOfflineEpisodeDisplay(offlineEp, meta)
        assertEquals("The One After Vegas", enrichedOffline.title)
        assertEquals("https://episodes.example/s6e1.jpg", enrichedOffline.thumbnail)
        assertEquals(0.25f, enrichedOffline.progress)
        assertTrue(!enrichedOffline.watched)
    }

    @Test
    fun urlDecodesSafUrisAndDisambiguatesSameNameDifferentYearAndKeepsLocalMovie() {
        assertEquals(
            "show.s01e01.1080p.mkv",
            fileNameOf("content://com.android.externalstorage/tree/primary%3ADownloads/document/primary%3ADownloads%2FShow%20Name%2FShow.S01E01.1080p.mkv"),
        )
        assertEquals(
            "Dune Collection",
            effectiveCollectionOf(
                OfflineMovie(
                    downloadId = "col1", metaId = "tt1160419", kind = "movie", videoId = "tt1160419",
                    name = "Dune", year = 2021, posterPath = null, description = null,
                    filePath = "content://doc/primary%3AMovies%2FDune%20Collection%2FDune.2021.mkv",
                    sizeBytes = 1_000_000_000L, positionMs = 0L, durationMs = 0L, watched = false,
                    completedAt = 1L, collection = null,
                ),
            ),
        )

        // Same show name with different years stays distinct.
        val officeUs = OfflineShow(
            metaId = "tt0386676", kind = "series", name = "The Office", year = 2005,
            posterPath = null, description = null, episodeCount = 0, sizeBytes = 0L, seasons = emptyList(),
        )
        val localOfficeUk = LocalShowGroup(
            key = "the-office-2001",
            metaId = "tt0290978",
            name = "The Office",
            year = 2001,
            poster = null,
            totalBytes = 500_000_000L,
            episodes = listOf(
                LocalVideoItem(
                    uri = "/Shows/The Office (2001)/S01/The.Office.UK.S01E01.mkv",
                    fileName = "The.Office.UK.S01E01.mkv",
                    relativePath = "Shows/The Office (2001)/S01/The.Office.UK.S01E01.mkv",
                    sizeBytes = 500_000_000L,
                    root = "/Shows",
                    parsed = ParsedMedia("The Office", 2001, isSeries = true, season = 1, episode = 1),
                    metaId = "tt0290978",
                ),
            ),
        )
        val shows = unifyShows(
            listOf(officeUs),
            listOf(localOfficeUk),
        )
        assertEquals(2, shows.size)

        // Local movies matching an offline metaId remain visible (not suppressed).
        val offlineMovie = OfflineMovie(
            downloadId = "dl1", metaId = "tt1160419", kind = "movie", videoId = "tt1160419",
            name = "Dune", year = 2021, posterPath = null, description = null,
            filePath = "/dl/Dune.2021.mkv", sizeBytes = 1_000_000_000L,
            positionMs = 0L, durationMs = 0L, watched = false, completedAt = 1L, collection = null,
        )
        val localMovie = LocalVideoItem(
            uri = "/Movies/Dune.2021.mkv",
            fileName = "Dune.2021.mkv",
            relativePath = "Movies/Dune.2021.mkv",
            sizeBytes = 2_000_000_000L,
            root = "/Movies",
            parsed = ParsedMedia("Dune", 2021),
            metaId = "tt1160419",
        )
        val movies = unifyMovies(
            listOf(offlineMovie),
            listOf(localMovie),
        )
        assertEquals(2, movies.size)
    }
}
