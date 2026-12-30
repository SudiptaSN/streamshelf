package io.github.sudiptasn.streamshelf.ui.downloads

import io.github.sudiptasn.streamshelf.bridge.OfflineEpisode
import io.github.sudiptasn.streamshelf.bridge.OfflineSeason
import io.github.sudiptasn.streamshelf.bridge.OfflineShow
import io.github.sudiptasn.streamshelf.local.LocalShowGroup
import io.github.sudiptasn.streamshelf.local.LocalVideoItem
import io.github.sudiptasn.streamshelf.local.ParsedMedia
import io.github.sudiptasn.streamshelf.platform.KeyValueStore
import io.github.sudiptasn.streamshelf.ui.streams.SmartPrefs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AutoDeleteWatchedTest {
    private val hour = 3_600_000L

    private fun episode(
        id: String,
        videoId: String,
        epNum: Int,
        watched: Boolean,
        path: String = "/tmp/$id.mkv",
    ) = OfflineEpisode(
        downloadId = id,
        videoId = videoId,
        season = 1,
        episode = epNum,
        title = "Ep $epNum",
        overview = null,
        thumbnailPath = null,
        filePath = path,
        sizeBytes = 100L,
        positionMs = 0L,
        durationMs = 0L,
        watched = watched,
        completedAt = 0L,
    )

    private fun show(vararg eps: OfflineEpisode) = OfflineShow(
        metaId = "tt1",
        kind = "series",
        name = "Show",
        year = 2024,
        posterPath = null,
        description = null,
        episodeCount = eps.size,
        sizeBytes = eps.sumOf { it.sizeBytes },
        seasons = listOf(OfflineSeason(season = 1, episodes = eps.toList())),
    )

    @Test
    fun disabledByDefaultDoesNotDeleteOrTouchTimestamps() {
        val prefs = SmartPrefs()
        val plan = AutoDeleteWatched.computePlan(
            nowMs = 100 * hour,
            prefs = prefs,
            offlineShows = listOf(show(episode("d1", "tt1:1:1", 1, watched = true))),
            localShows = emptyList(),
            activeDownloadVideoIds = emptySet(),
            playingVideoId = null,
            playingUrl = null,
            watchedVideoIds = emptySet(),
            existingTimestamps = emptyMap(),
        )
        assertEquals(0, plan.totalCount)
        assertTrue(plan.nextTimestamps.isEmpty())
    }

    @Test
    fun startsTimerOnFirstObservationAndDeletesAfterRetention() {
        val prefs = SmartPrefs(autoDeleteWatched = true, autoDeleteWatchedHours = 24)
        val s = show(
            episode("d1", "tt1:1:1", 1, watched = true),
            episode("d2", "tt1:1:2", 2, watched = false),
        )
        val t0 = 1_000 * hour
        val first = AutoDeleteWatched.computePlan(t0, prefs, listOf(s), emptyList(), emptySet(), null, null, emptySet(), emptyMap())
        assertEquals(0, first.totalCount)
        assertEquals(t0, first.nextTimestamps["off:d1"])
        assertEquals(null, first.nextTimestamps["off:d2"])

        val before = AutoDeleteWatched.computePlan(t0 + 23 * hour, prefs, listOf(s), emptyList(), emptySet(), null, null, emptySet(), first.nextTimestamps)
        assertEquals(0, before.totalCount)
        assertEquals(t0, before.nextTimestamps["off:d1"])

        val due = AutoDeleteWatched.computePlan(t0 + 24 * hour, prefs, listOf(s), emptyList(), emptySet(), null, null, emptySet(), first.nextTimestamps)
        assertEquals(listOf("d1"), due.deleteOfflineIds)
        assertTrue(due.nextTimestamps.isEmpty())
    }

    @Test
    fun skipsPlayingDownloadingUnwatchedAndRespectsLocalOptIn() {
        val prefsOffLocal = SmartPrefs(autoDeleteWatched = true, autoDeleteWatchedHours = 0, autoDeleteWatchedIncludeLocal = false)
        val prefsOnLocal = prefsOffLocal.copy(autoDeleteWatchedIncludeLocal = true)
        val s = show(
            episode("d1", "tt1:1:1", 1, watched = true),
            episode("d2", "tt1:1:2", 2, watched = true),
            episode("d3", "tt1:1:3", 3, watched = true),
        )
        val locItem = LocalVideoItem(
            uri = "content://loc/ep4.mkv",
            fileName = "ep4.mkv",
            relativePath = "Shows/Show/Season 01/ep4.mkv",
            sizeBytes = 200L,
            root = "content://loc",
            parsed = ParsedMedia("Show", 2024, isSeries = true, season = 1, episode = 4),
            metaId = "tt1",
            matchedKind = "series",
        )
        val locGroup = LocalShowGroup("k1", "tt1", "Show", 2024, null, 200L, listOf(locItem))

        val p1 = AutoDeleteWatched.computePlan(
            nowMs = 100 * hour,
            prefs = prefsOffLocal,
            offlineShows = listOf(s),
            localShows = listOf(locGroup),
            activeDownloadVideoIds = setOf("tt1:1:2"),
            playingVideoId = "tt1:1:1",
            playingUrl = null,
            watchedVideoIds = setOf("tt1:1:4"),
            existingTimestamps = mapOf("off:d1" to 50 * hour, "off:d2" to 50 * hour, "off:d3" to 50 * hour),
        )
        assertEquals(listOf("d3"), p1.deleteOfflineIds)
        assertTrue(p1.deleteLocalUris.isEmpty())

        val p2 = AutoDeleteWatched.computePlan(
            nowMs = 100 * hour,
            prefs = prefsOnLocal,
            offlineShows = emptyList(),
            localShows = listOf(locGroup),
            activeDownloadVideoIds = emptySet(),
            playingVideoId = null,
            playingUrl = null,
            watchedVideoIds = setOf("tt1:1:4"),
            existingTimestamps = mapOf("loc:${locItem.uri}" to 50 * hour),
        )
        assertEquals(listOf(locItem.uri), p2.deleteLocalUris)
    }

    @Test
    fun unmarkingClearsTimestampAndStoreRoundTrips() {
        val prefs = SmartPrefs(autoDeleteWatched = true, autoDeleteWatchedHours = 24)
        val unwatched = show(episode("d1", "tt1:1:1", 1, watched = false))
        val plan = AutoDeleteWatched.computePlan(
            nowMs = 100 * hour,
            prefs = prefs,
            offlineShows = listOf(unwatched),
            localShows = emptyList(),
            activeDownloadVideoIds = emptySet(),
            playingVideoId = null,
            playingUrl = null,
            watchedVideoIds = emptySet(),
            existingTimestamps = mapOf("off:d1" to 80 * hour),
        )
        assertTrue(plan.deleteOfflineIds.isEmpty())
        assertTrue(plan.nextTimestamps.isEmpty())

        val mem = HashMap<String, String>()
        val store = object : KeyValueStore {
            override fun getString(key: String) = mem[key]
            override fun putString(key: String, value: String?) { if (value == null) mem.remove(key) else mem[key] = value }
            override fun getBoolean(key: String, default: Boolean) = default
            override fun putBoolean(key: String, value: Boolean) = Unit
        }
        val ts = mapOf("off:d1" to 123456L, "loc:content://a/b\tc" to 789L)
        AutoDeleteWatched.saveTimestamps(store, ts)
        assertEquals(ts, AutoDeleteWatched.loadTimestamps(store))
    }
}
