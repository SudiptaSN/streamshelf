package io.github.sudiptasn.streamshelf.torrents

import io.github.sudiptasn.streamshelf.Offered
import io.github.sudiptasn.streamshelf.bridge.DownloadEngineOptions
import io.github.sudiptasn.streamshelf.bridge.TorrentOptions
import io.github.sudiptasn.streamshelf.platform.KeyValueStore

/** Preset download speed & concurrency profiles (Ultra Fast is the default). */
enum class SpeedProfile(
    val id: String,
    val label: String,
    val peerLimit: Int,
    val maxParallelTorrents: Int,
    val connectTimeoutSecs: Int,
    val uploadLimitKbps: Int,
    val maxTrackers: Int,
    val httpAutoTune: Boolean,
    val httpParallelFiles: Int,
    val httpConnsPerFile: Int,
) {
    ULTRA_FAST(
        id = "ultra_fast",
        label = "Ultra Fast",
        peerLimit = 250,
        maxParallelTorrents = 6,
        connectTimeoutSecs = 3,
        uploadLimitKbps = 0,
        maxTrackers = 100,
        httpAutoTune = true,
        httpParallelFiles = 6,
        httpConnsPerFile = 16,
    ),
    FAST(
        id = "fast",
        label = "Fast",
        peerLimit = 80,
        maxParallelTorrents = 3,
        connectTimeoutSecs = 4,
        uploadLimitKbps = 300,
        maxTrackers = 80,
        httpAutoTune = false,
        httpParallelFiles = 4,
        httpConnsPerFile = 8,
    ),
    BALANCED(
        id = "balanced",
        label = "Balanced",
        peerLimit = 50,
        maxParallelTorrents = 2,
        connectTimeoutSecs = 5,
        uploadLimitKbps = 150,
        maxTrackers = 50,
        httpAutoTune = false,
        httpParallelFiles = 3,
        httpConnsPerFile = 4,
    ),
    CUSTOM(
        id = "custom",
        label = "Custom",
        peerLimit = 120,
        maxParallelTorrents = 4,
        connectTimeoutSecs = 3,
        uploadLimitKbps = 500,
        maxTrackers = 100,
        httpAutoTune = true,
        httpParallelFiles = 6,
        httpConnsPerFile = 16,
    );

    companion object {
        fun byId(id: String?): SpeedProfile = entries.firstOrNull { it.id == id } ?: ULTRA_FAST
    }
}

/**
 * Torrent & download engine preferences (defaults tuned for Ultra Fast free P2P + HTTP).
 * Includes Motrix-style curated tracker lists, blacklist, latency metadata, and custom trackers.
 */
data class TorrentPrefs(
    val mobileData: Boolean = !Offered.wifiOnlyTorrents,
    val speedProfile: SpeedProfile = SpeedProfile.ULTRA_FAST,
    val peerLimit: Int = SpeedProfile.ULTRA_FAST.peerLimit,
    val maxParallelTorrents: Int = SpeedProfile.ULTRA_FAST.maxParallelTorrents,
    val connectTimeoutSecs: Int = SpeedProfile.ULTRA_FAST.connectTimeoutSecs,
    /** Global upload cap in KB/s (0 = unlimited). */
    val uploadLimitKbps: Int = SpeedProfile.ULTRA_FAST.uploadLimitKbps,
    /** Global download cap in KB/s (0 = unlimited). */
    val downloadLimitKbps: Int = 0,
    val dhtEnabled: Boolean = true,
    val seedAfterFinish: Boolean = false,
    val maxTrackers: Int = SpeedProfile.ULTRA_FAST.maxTrackers,
    val httpAutoTune: Boolean = SpeedProfile.ULTRA_FAST.httpAutoTune,
    val httpParallelFiles: Int = SpeedProfile.ULTRA_FAST.httpParallelFiles,
    val httpConnsPerFile: Int = SpeedProfile.ULTRA_FAST.httpConnsPerFile,
    /** Master Motrix toggle: inject curated trackers into new public BitTorrent tasks (never private). */
    val injectCuratedTrackers: Boolean = true,
    val autoSyncTrackers: Boolean = true,
    val selectedTrackerSourceIds: List<String> = TrackerSync.DEFAULT_SELECTED_IDS,
    val customTrackerListUrls: List<String> = emptyList(),
    val customTrackers: String = "",
    val blacklistedTrackers: List<String> = emptyList(),
    val effectiveTrackers: List<EffectiveTracker> = emptyList(),
    val lastSyncedAtMs: Long = 0L,
) {
    fun withProfile(profile: SpeedProfile): TorrentPrefs {
        if (profile == SpeedProfile.CUSTOM) return copy(speedProfile = profile)
        return copy(
            speedProfile = profile,
            peerLimit = profile.peerLimit,
            maxParallelTorrents = profile.maxParallelTorrents,
            connectTimeoutSecs = profile.connectTimeoutSecs,
            uploadLimitKbps = profile.uploadLimitKbps,
            maxTrackers = profile.maxTrackers,
            httpAutoTune = profile.httpAutoTune,
            httpParallelFiles = profile.httpParallelFiles,
            httpConnsPerFile = profile.httpConnsPerFile,
        )
    }

    /** Final deduplicated tracker list injected into Rust (excluding blacklisted entries). */
    fun mergedTrackers(): List<String> {
        if (!injectCuratedTrackers) return TrackerSync.parseTrackerText(customTrackers)
        val black = blacklistedTrackers.map { it.trim().lowercase() }.toSet()
        val custom = TrackerSync.parseTrackerText(customTrackers)
        val curated = effectiveTrackers.map { it.url }
        return (custom + curated)
            .filter { it.lowercase() !in black }
            .distinct()
    }

    fun options() = TorrentOptions(
        enabled = true,
        accepted = true,
        mobileData = mobileData,
        peerLimit = peerLimit.coerceAtLeast(0),
        maxParallel = maxParallelTorrents.coerceAtLeast(0),
        connectTimeoutSecs = connectTimeoutSecs.coerceAtLeast(1),
        uploadLimitKbps = uploadLimitKbps.coerceAtLeast(0),
        downloadLimitKbps = downloadLimitKbps.coerceAtLeast(0),
        dhtEnabled = dhtEnabled,
        seedAfterFinish = seedAfterFinish,
        maxTrackers = maxTrackers.coerceAtLeast(0),
        extraTrackers = mergedTrackers(),
    )

    fun engineOptions() = DownloadEngineOptions(
        parallelFiles = httpParallelFiles.coerceAtLeast(1),
        connectionsPerFile = httpConnsPerFile.coerceAtLeast(1),
        autoTune = httpAutoTune,
    )

    companion object {
        val PEER_CHOICES = listOf(0, 60, 120, 180, 250, 350, 500)
        val PARALLEL_CHOICES = listOf(0, 1, 2, 4, 6, 8, 12)
        val TIMEOUT_CHOICES = listOf(2, 3, 4, 5, 8, 12)
        val UPLOAD_KBPS_CHOICES = listOf(0, 250, 500, 1000, 2500, 5000)
        val DOWNLOAD_KBPS_CHOICES = listOf(0, 1024, 2560, 5120, 10240, 20480)
        val TRACKER_CAP_CHOICES = listOf(0, 30, 60, 100, 120, 150, 200)
        val HTTP_PARALLEL_CHOICES = listOf(2, 3, 4, 6, 8, 12)
        val HTTP_CONNS_CHOICES = listOf(4, 8, 12, 16, 24, 32)
    }
}

/** Keeps [TorrentPrefs] in the app's preferences (the group [NAME]). */
class TorrentPrefsStore(private val store: KeyValueStore) {
    fun load(): TorrentPrefs {
        val d = TorrentPrefs()
        fun int(key: String, default: Int) = store.getString(key)?.toIntOrNull() ?: default
        fun long(key: String, default: Long) = store.getString(key)?.toLongOrNull() ?: default
        fun lines(key: String): List<String>? = store.getString(key)?.let { raw ->
            if (raw.isBlank()) emptyList() else raw.lines().map { it.trim() }.filter { it.isNotBlank() }
        }
        val effectiveRaw = store.getString(KEY_EFFECTIVE_TRACKERS).orEmpty()
        val effective = if (effectiveRaw.isBlank()) emptyList() else effectiveRaw.lines().mapNotNull { line ->
            val p = line.split('\t')
            if (p.isEmpty() || p[0].isBlank()) return@mapNotNull null
            EffectiveTracker(
                url = p[0],
                source = p.getOrNull(1).orEmpty().ifBlank { "Curated" },
                latencyMs = p.getOrNull(2)?.toIntOrNull(),
                healthy = p.getOrNull(3)?.takeIf { it.isNotBlank() }?.toBooleanStrictOrNull(),
                checkedAtMs = p.getOrNull(4)?.toLongOrNull() ?: 0L,
            )
        }
        return TorrentPrefs(
            mobileData = if (Offered.wifiOnlyTorrents) store.getBoolean(KEY_MOBILE_DATA, d.mobileData) else true,
            speedProfile = SpeedProfile.byId(store.getString(KEY_PROFILE)),
            peerLimit = int(KEY_PEER_LIMIT, d.peerLimit),
            maxParallelTorrents = int(KEY_MAX_PARALLEL, d.maxParallelTorrents),
            connectTimeoutSecs = int(KEY_CONNECT_TIMEOUT, d.connectTimeoutSecs),
            uploadLimitKbps = int(KEY_UPLOAD_KBPS, d.uploadLimitKbps),
            downloadLimitKbps = int(KEY_DOWNLOAD_KBPS, d.downloadLimitKbps),
            dhtEnabled = store.getBoolean(KEY_DHT, d.dhtEnabled),
            seedAfterFinish = store.getBoolean(KEY_SEED_AFTER, d.seedAfterFinish),
            maxTrackers = int(KEY_MAX_TRACKERS, d.maxTrackers),
            httpAutoTune = store.getBoolean(KEY_HTTP_AUTO_TUNE, d.httpAutoTune),
            httpParallelFiles = int(KEY_HTTP_PARALLEL, d.httpParallelFiles),
            httpConnsPerFile = int(KEY_HTTP_CONNS, d.httpConnsPerFile),
            injectCuratedTrackers = store.getBoolean(KEY_INJECT_CURATED, d.injectCuratedTrackers),
            autoSyncTrackers = store.getBoolean(KEY_AUTO_SYNC, d.autoSyncTrackers),
            selectedTrackerSourceIds = lines(KEY_SOURCE_IDS) ?: d.selectedTrackerSourceIds,
            customTrackerListUrls = lines(KEY_CUSTOM_LIST_URLS).orEmpty(),
            customTrackers = store.getString(KEY_CUSTOM_TRACKERS).orEmpty(),
            blacklistedTrackers = lines(KEY_BLACKLIST).orEmpty(),
            effectiveTrackers = effective,
            lastSyncedAtMs = long(KEY_LAST_SYNCED_MS, 0L),
        )
    }

    fun save(prefs: TorrentPrefs) {
        store.putBoolean(KEY_MOBILE_DATA, prefs.mobileData)
        store.putString(KEY_PROFILE, prefs.speedProfile.id)
        store.putString(KEY_PEER_LIMIT, prefs.peerLimit.toString())
        store.putString(KEY_MAX_PARALLEL, prefs.maxParallelTorrents.toString())
        store.putString(KEY_CONNECT_TIMEOUT, prefs.connectTimeoutSecs.toString())
        store.putString(KEY_UPLOAD_KBPS, prefs.uploadLimitKbps.toString())
        store.putString(KEY_DOWNLOAD_KBPS, prefs.downloadLimitKbps.toString())
        store.putBoolean(KEY_DHT, prefs.dhtEnabled)
        store.putBoolean(KEY_SEED_AFTER, prefs.seedAfterFinish)
        store.putString(KEY_MAX_TRACKERS, prefs.maxTrackers.toString())
        store.putBoolean(KEY_HTTP_AUTO_TUNE, prefs.httpAutoTune)
        store.putString(KEY_HTTP_PARALLEL, prefs.httpParallelFiles.toString())
        store.putString(KEY_HTTP_CONNS, prefs.httpConnsPerFile.toString())
        store.putBoolean(KEY_INJECT_CURATED, prefs.injectCuratedTrackers)
        store.putBoolean(KEY_AUTO_SYNC, prefs.autoSyncTrackers)
        store.putString(KEY_SOURCE_IDS, prefs.selectedTrackerSourceIds.distinct().joinToString("\n"))
        store.putString(KEY_CUSTOM_LIST_URLS, prefs.customTrackerListUrls.distinct().joinToString("\n"))
        store.putString(KEY_CUSTOM_TRACKERS, prefs.customTrackers)
        store.putString(KEY_BLACKLIST, prefs.blacklistedTrackers.distinct().joinToString("\n"))
        store.putString(
            KEY_EFFECTIVE_TRACKERS,
            prefs.effectiveTrackers.joinToString("\n") { e ->
                listOf(e.url, e.source.replace('\t', ' '), e.latencyMs?.toString().orEmpty(), e.healthy?.toString().orEmpty(), e.checkedAtMs.toString()).joinToString("\t")
            },
        )
        store.putString(KEY_LAST_SYNCED_MS, prefs.lastSyncedAtMs.toString())
    }

    companion object {
        const val NAME = "torrents"
        private const val KEY_MOBILE_DATA = "mobile_data"
        private const val KEY_PROFILE = "speed_profile"
        private const val KEY_PEER_LIMIT = "peer_limit"
        private const val KEY_MAX_PARALLEL = "max_parallel"
        private const val KEY_CONNECT_TIMEOUT = "connect_timeout_secs"
        private const val KEY_UPLOAD_KBPS = "upload_limit_kbps"
        private const val KEY_DOWNLOAD_KBPS = "download_limit_kbps"
        private const val KEY_DHT = "dht_enabled"
        private const val KEY_SEED_AFTER = "seed_after_finish"
        private const val KEY_MAX_TRACKERS = "max_trackers"
        private const val KEY_HTTP_AUTO_TUNE = "http_auto_tune"
        private const val KEY_HTTP_PARALLEL = "http_parallel_files"
        private const val KEY_HTTP_CONNS = "http_conns_per_file"
        private const val KEY_INJECT_CURATED = "inject_curated_trackers"
        private const val KEY_AUTO_SYNC = "auto_sync_trackers"
        private const val KEY_SOURCE_IDS = "tracker_source_ids"
        private const val KEY_CUSTOM_LIST_URLS = "custom_tracker_list_urls"
        private const val KEY_CUSTOM_TRACKERS = "custom_trackers"
        private const val KEY_BLACKLIST = "blacklisted_trackers"
        private const val KEY_EFFECTIVE_TRACKERS = "effective_trackers"
        private const val KEY_LAST_SYNCED_MS = "last_synced_at_ms"
    }
}
