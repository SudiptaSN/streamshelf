package io.github.sudiptasn.streamshelf.torrents

import io.github.sudiptasn.streamshelf.platform.Platform
import kotlinx.coroutines.CancellationException

/** A tracker subscription source (Motrix-style curated Direct/CDN or custom remote `.txt` list). */
data class TrackerSource(
    val id: String,
    val label: String,
    val url: String,
    val builtin: Boolean,
    val badge: String, // "Direct", "CDN", or "Custom"
)

/** One effective tracker entry with source label and latest reachability/latency probe data. */
data class EffectiveTracker(
    val url: String,
    val source: String,
    val latencyMs: Int? = null,
    val healthy: Boolean? = null,
    val checkedAtMs: Long = 0L,
)

object TrackerSync {
    const val SYNC_INTERVAL_MS = 24L * 60L * 60L * 1000L

    /** All 6 built-in Motrix-style curated tracker lists. */
    val BUILTIN_SOURCES: List<TrackerSource> = listOf(
        TrackerSource(
            id = "ngosang_best",
            label = "ngosang/trackerslist (best)",
            url = "https://raw.githubusercontent.com/ngosang/trackerslist/master/trackers_best.txt",
            builtin = true,
            badge = "Direct",
        ),
        TrackerSource(
            id = "ngosang_best_cdn",
            label = "ngosang/trackerslist (best, CDN)",
            url = "https://cdn.jsdelivr.net/gh/ngosang/trackerslist@master/trackers_best.txt",
            builtin = true,
            badge = "CDN",
        ),
        TrackerSource(
            id = "xiu2_best",
            label = "XIU2/TrackersListCollection (best)",
            url = "https://raw.githubusercontent.com/XIU2/TrackersListCollection/master/best.txt",
            builtin = true,
            badge = "Direct",
        ),
        TrackerSource(
            id = "xiu2_best_cdn",
            label = "XIU2/TrackersListCollection (best, CDN)",
            url = "https://cdn.jsdelivr.net/gh/XIU2/TrackersListCollection@master/best.txt",
            builtin = true,
            badge = "CDN",
        ),
        TrackerSource(
            id = "desirefire_best",
            label = "DeSireFire/animeTrackerList (best)",
            url = "https://raw.githubusercontent.com/DeSireFire/animeTrackerList/master/AT_best.txt",
            builtin = true,
            badge = "Direct",
        ),
        TrackerSource(
            id = "desirefire_best_cdn",
            label = "DeSireFire/animeTrackerList (best, CDN)",
            url = "https://cdn.jsdelivr.net/gh/DeSireFire/animeTrackerList@master/AT_best.txt",
            builtin = true,
            badge = "CDN",
        ),
    )

    /** The 3 Direct curated lists enabled by default. */
    val DEFAULT_SELECTED_IDS: List<String> = listOf("ngosang_best", "xiu2_best", "desirefire_best")

    fun allSources(customListUrls: List<String>): List<TrackerSource> =
        BUILTIN_SOURCES + customListUrls.map { url ->
            val short = url.removePrefix("https://").removePrefix("http://").take(40)
            TrackerSource(id = url, label = short, url = url, builtin = false, badge = "Custom")
        }

    fun selectedSources(selectedIds: List<String>, customListUrls: List<String>): List<TrackerSource> {
        val byId = BUILTIN_SOURCES.associateBy { it.id }
        val builtins = selectedIds.mapNotNull { byId[it] }
        val customs = customListUrls
            .filter { it.isNotBlank() && it in selectedIds }
            .map { url ->
                val short = url.removePrefix("https://").removePrefix("http://").take(40)
                TrackerSource(id = url, label = short, url = url, builtin = false, badge = "Custom")
            }
        return builtins + customs
    }

    /**
     * Fetches all selected tracker lists, deduplicates preserving first source label,
     * removes blacklisted trackers, and probes TCP/UDP reachability latency where supported.
     */
    suspend fun sync(
        selectedIds: List<String>,
        customListUrls: List<String>,
        blacklist: Set<String>,
    ): Result<List<EffectiveTracker>> {
        val sources = selectedSources(selectedIds, customListUrls)
        if (sources.isEmpty()) {
            return Result.success(emptyList())
        }
        return try {
            val now = Platform.current.nowMillis()
            val byUrl = LinkedHashMap<String, EffectiveTracker>()
            var reachedAny = false
            for (src in sources) {
                val raw = Platform.current.fetchText(src.url, timeoutMs = 15_000) ?: continue
                reachedAny = true
                for (tracker in parseTrackerText(raw)) {
                    if (tracker !in byUrl) {
                        byUrl[tracker] = EffectiveTracker(url = tracker, source = src.label, checkedAtMs = now)
                    }
                }
            }
            if (!reachedAny) {
                return Result.failure(IllegalStateException("Could not reach selected tracker lists"))
            }
            val blackLower = blacklist.map { it.trim().lowercase() }.toSet()
            val effective = byUrl.values.filter { it.url.lowercase() !in blackLower }
            // Quick optional reachability probe implemented by AndroidPlatform (returns null on unsupported).
            val probed = effective.map { entry ->
                val ms = runCatching { Platform.current.probeTrackerLatencyMs(entry.url) }.getOrNull()
                if (ms != null) entry.copy(latencyMs = ms, healthy = ms >= 0, checkedAtMs = Platform.current.nowMillis())
                else entry
            }
            Result.success(probed)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun parseTrackerText(text: String): List<String> =
        text.lineSequence()
            .flatMap { it.split(',', ' ') }
            .map { it.trim() }
            .filter {
                val low = it.lowercase()
                (low.startsWith("udp://") || low.startsWith("http://") || low.startsWith("https://")) &&
                    !it.contains("localhost", ignoreCase = true)
            }
            .distinct()
            .toList()
}
