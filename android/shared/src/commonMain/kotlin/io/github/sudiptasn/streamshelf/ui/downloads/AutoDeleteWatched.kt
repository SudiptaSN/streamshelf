package io.github.sudiptasn.streamshelf.ui.downloads

import io.github.sudiptasn.streamshelf.bridge.OfflineShow
import io.github.sudiptasn.streamshelf.local.LocalShowGroup
import io.github.sudiptasn.streamshelf.platform.KeyValueStore
import io.github.sudiptasn.streamshelf.ui.streams.SmartPrefs

/** Result of evaluating auto-delete watched-episode retention rules. */
data class AutoDeletePlan(
    val deleteOfflineIds: List<String> = emptyList(),
    val deleteLocalUris: List<String> = emptyList(),
    val nextTimestamps: Map<String, Long> = emptyMap(),
) {
    val totalCount: Int get() = deleteOfflineIds.size + deleteLocalUris.size
}

/**
 * Pure Kotlin retention planner + timestamp store for automatically removing watched episodes
 * after [SmartPrefs.autoDeleteWatchedHours]. Safe defaults: disabled by default, app-managed
 * downloads only by default, never removes currently playing, downloading, or unwatched episodes.
 */
object AutoDeleteWatched {
    const val KEY_TIMESTAMPS = "watched_at_map"
    private const val HOUR_MS = 3_600_000L

    fun formatDelay(hours: Int): String = when {
        hours <= 0 -> "Immediately"
        hours % 24 == 0 -> {
            val days = hours / 24
            if (days == 1) "1 day" else "$days days"
        }
        else -> if (hours == 1) "1 hour" else "$hours hours"
    }

    fun computePlan(
        nowMs: Long,
        prefs: SmartPrefs,
        offlineShows: List<OfflineShow>,
        localShows: List<LocalShowGroup>,
        activeDownloadVideoIds: Set<String>,
        playingVideoId: String?,
        playingUrl: String?,
        watchedVideoIds: Set<String>,
        existingTimestamps: Map<String, Long>,
    ): AutoDeletePlan {
        if (!prefs.autoDeleteWatched) {
            return AutoDeletePlan(nextTimestamps = existingTimestamps)
        }
        val retentionMs = prefs.autoDeleteWatchedHours.coerceAtLeast(0).toLong() * HOUR_MS
        val next = HashMap<String, Long>()
        val deleteOffline = ArrayList<String>()
        val deleteLocal = ArrayList<String>()

        for (show in offlineShows) {
            for (season in show.seasons) {
                for (ep in season.episodes) {
                    val key = "off:${ep.downloadId}"
                    val isPlaying = (playingVideoId != null && ep.videoId == playingVideoId) ||
                        (playingUrl != null && ep.filePath == playingUrl)
                    val isDownloading = ep.videoId in activeDownloadVideoIds
                    val isWatched = ep.watched || ep.videoId in watchedVideoIds
                    if (!isWatched) {
                        // Unmarked as watched: clear timer so future re-watch starts fresh.
                        continue
                    }
                    val watchedAt = existingTimestamps[key] ?: nowMs
                    if (isPlaying || isDownloading || nowMs < watchedAt || (nowMs - watchedAt) < retentionMs) {
                        next[key] = watchedAt
                    } else {
                        deleteOffline += ep.downloadId
                    }
                }
            }
        }

        if (prefs.autoDeleteWatchedIncludeLocal) {
            for (group in localShows) {
                for (item in group.episodes) {
                    val key = "loc:${item.uri}"
                    val isPlaying = (playingVideoId != null && item.videoId == playingVideoId) ||
                        (playingUrl != null && item.uri == playingUrl)
                    val isDownloading = item.videoId in activeDownloadVideoIds
                    val isWatched = item.videoId in watchedVideoIds
                    if (!isWatched) continue
                    val watchedAt = existingTimestamps[key] ?: nowMs
                    if (isPlaying || isDownloading || nowMs < watchedAt || (nowMs - watchedAt) < retentionMs) {
                        next[key] = watchedAt
                    } else {
                        deleteLocal += item.uri
                    }
                }
            }
        } else {
            // Preserve local timestamps only? No — drop them cleanly while local scope is off so enabling starts fresh.
        }

        return AutoDeletePlan(
            deleteOfflineIds = deleteOffline,
            deleteLocalUris = deleteLocal,
            nextTimestamps = next,
        )
    }

    fun loadTimestamps(store: KeyValueStore): Map<String, Long> {
        val raw = store.getString(KEY_TIMESTAMPS).orEmpty()
        if (raw.isBlank()) return emptyMap()
        val out = HashMap<String, Long>()
        for (line in raw.lineSequence()) {
            val sep = line.lastIndexOf('\t')
            if (sep <= 0) continue
            val k = line.substring(0, sep)
            val ts = line.substring(sep + 1).toLongOrNull() ?: continue
            if (ts > 0L) out[k] = ts
        }
        return out
    }

    fun saveTimestamps(store: KeyValueStore, map: Map<String, Long>) {
        val encoded = if (map.isEmpty()) "" else map.entries.joinToString("\n") { "${it.key}\t${it.value}" }
        store.putString(KEY_TIMESTAMPS, encoded.ifEmpty { null })
    }
}
