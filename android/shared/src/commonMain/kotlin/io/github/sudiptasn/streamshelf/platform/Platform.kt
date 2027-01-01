package io.github.sudiptasn.streamshelf.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontFamily
import coil3.ComponentRegistry
import io.github.sudiptasn.streamshelf.live.Listening
import io.github.sudiptasn.streamshelf.player.PlayRequest
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Some pixels (ARGB) of a picture. */
class Sample(val width: Int, val height: Int, val pixels: IntArray)

/**
 * What the shared UI needs from the platform it runs on (docs/IOS_DESIGN.md 1.1). Android: :app's
 * `AndroidPlatform` (connectivity, JobScheduler/foreground service, notifications, Keystore,
 * PlayerActivity). iOS: :iosframework's `IosPlatform` (NWPathMonitor, background URLSession,
 * Keychain, the VLCKit player). Set once, before the UI or the core starts: [Platform.current].
 */
interface AppPlatform {
    /** "0.2.0". */
    val appVersion: String

    /** A debug build: shows the developer extras in Settings. */
    val isDebug: Boolean

    /** "Android" / "iOS": for texts that name the platform. */
    val name: String

    /** A television, worked with a remote. */
    val isTv: Boolean get() = false

    /** The typeface of a television's pages; null: the system's. */
    val lettering: FontFamily? get() = null

    /** The narrow one of its titles, headings and numbers; null: the system's. */
    val posterLettering: FontFamily? get() = null

    /** A picture decoded to fit in [width] x [height] pixels, to tell its colours by; null: there is none. */
    suspend fun sample(source: String, width: Int, height: Int): Sample? = null

    /** The time of day as the device writes it. */
    fun clock(millis: Long): String = ""

    /** Clears cached poster/backdrop images from memory and disk. */
    fun clearMediaCache() {}

    /** Clears all app/core transient caches off the main thread without touching credentials or downloads. */
    suspend fun clearAllCaches() {
        clearMediaCache()
    }

    /** Inside a dialog: what is behind it stays as bright as it is. */
    @Composable
    fun Undimmed() {}

    /** Switches status/navigation bar icons between dark (on light themes) and light (on dark themes). */
    @Composable
    fun ApplySystemBars(darkIcons: Boolean) {}

    /** A picture of nothing but shade: [alpha] has a byte for each of [width] x [height] pixels. */
    fun mask(width: Int, height: Int, alpha: ByteArray): ImageBitmap? = null

    /** Whether the device has a usable network connection right now. */
    fun isOnline(): Boolean

    /** Monotonic counter incremented when the validated active network changes or connectivity transitions. */
    val networkKey: StateFlow<Long>

    /** The connectivity, now and on every change. */
    fun observeOnline(): Flow<Boolean>

    /** Whether the network in use costs money by the byte (mobile data, a phone's hotspot). Asked only with [hasTorrentEngine]. */
    fun isMetered(): Boolean = false

    /** The core can fetch torrents here (Android). False: torrent streams cannot be used. */
    val hasTorrentEngine: Boolean get() = false

    /** A download was started or resumed: keep the platform's background work running for it. */
    fun ensureDownloadsRunning()

    /** These finished downloads were deleted: their "finished" notifications go too. */
    fun cancelFinishedNotifications(downloadIds: List<String>)

    /** Opens the full-screen player. */
    fun play(request: PlayRequest)

    /** Radio, music and podcasts that go on when the app is left. Null: not on this platform, everything opens in the player. */
    val listening: Listening? get() = null

    /** The app may reach other devices at home. Used through [HomeNetwork]. */
    val homeNetworkAllowed: Boolean get() = true

    /** Asks the user for that; returns whether the app may now. */
    suspend fun askHomeNetwork(): Boolean = true

    /** What a menu calls handing a video to another app ("Open in another app"); null: not offered. */
    val otherPlayerLabel: String? get() = null

    /** [playElsewhere] takes downloaded files, too. */
    val otherPlayerTakesFiles: Boolean get() = false

    /**
     * Hands [request] to another video app, to start at [startMs] if it can. Returns what went
     * wrong, in words, or null. Called through [io.github.sudiptasn.streamshelf.player.OtherPlayer].
     */
    suspend fun playElsewhere(request: PlayRequest, startMs: Long): String? = null

    /** [share] works here. */
    val canShare: Boolean get() = false

    /** Opens the system's sheet to send [text] to somebody. */
    fun share(text: String) = Unit

    /**
     * Opens the system's sheet to send a downloaded video ([PlayRequest.url] is its file).
     * Returns what went wrong, in words, or null.
     */
    fun shareVideo(request: PlayRequest): String? = null

    /** True when a download notification asked to open the Downloads tab. */
    val openDownloadsRequest: StateFlow<Boolean>

    /** The Downloads tab was opened for [openDownloadsRequest]. */
    fun downloadsShown()

    /** A folder for the poster cache (an absolute path). */
    val imageCacheDir: String

    /** One of the app's own pictures ("welcome", "mark"), as its file is. Null: not there. Blocking. */
    fun picture(name: String): ByteArray? = null

    /** Where finished downloads are, for Settings ("Files app > On My iPhone > StreamDL"). Null: not shown. */
    val downloadsLocationText: String?

    /** The user can choose where finished downloads go. Null: not on this platform. */
    val downloadFolder: DownloadFolder? get() = null

    /** Licence notes of the libraries this platform ships, for Settings -> About. Null: none shown. */
    val licenceNotice: String? get() = null

    /** Whether this device has enough RAM to compose/preload scrolling grids ahead of view. */
    val picturesAhead: Boolean get() = false

    /** Optional fixed RAM image-cache cap in bytes (e.g. 160 MB on high-RAM phones). */
    val pictureMemory: Long? get() = null

    /** Pre-warms TLS/HTTP2 connections to image CDN origins (safe to call off the main thread). */
    fun connectPictureHosts(addresses: List<String> = emptyList()) = Unit

    /** Adds to the app's image loader what this platform needs (Android: no download of a huge picture). */
    fun setUpPictures(parts: ComponentRegistry.Builder) = Unit

    /** The device's distance from UTC at a moment (seconds since 1970), in seconds: for "Today" and "Tomorrow". */
    fun utcOffsetSeconds(epochSeconds: Long): Int = 0

    /** Small key-value settings of the app (nothing secret): [name] is the group ("player"). */
    fun settings(name: String): KeyValueStore

    /** Wall-clock Unix time in milliseconds (0 if unsupported). */
    fun nowMillis(): Long = 0L

    /** Plain HTTP GET returning UTF-8 response body, or null on failure. */
    suspend fun fetchText(url: String, timeoutMs: Int = 12_000): String? = null

    /** Plain HTTP POST with JSON body, returning `(statusCode, responseBody)`, or null on network error. */
    suspend fun postJson(url: String, jsonBody: String, timeoutMs: Int = 15_000): Pair<Int, String>? = null

    /** Quick reachability/latency probe for a tracker URL (returns ms, -1 on failure, null if unsupported). */
    suspend fun probeTrackerLatencyMs(trackerUrl: String): Int? = null

    /** Whether direct all-files access (`MANAGE_EXTERNAL_STORAGE`) is available and granted. */
    fun hasAllFilesAccess(): Boolean = false

    /** Opens Android's All Files Access settings screen for this app. */
    fun openAllFilesAccessSettings(): String? = null

    /** Opens Android's system settings to configure default handlers for `magnet:` and `.torrent`. */
    fun openDefaultAppsSettings(): String? = null

    /** Launches the SAF folder picker and returns a persisted tree URI string, or null if cancelled. */
    suspend fun pickLocalFolder(): String? = null

    /** Opens Android's file picker for a `.torrent` file and returns `(displayName, bytes)`, or null if cancelled. */
    suspend fun pickTorrentFile(): Pair<String, ByteArray>? = null

    /** Recursively scans a local path or SAF `content://` tree URI read-only for video files. */
    suspend fun scanLocalFolder(root: String): List<ScannedVideo> = emptyList()

    /** Matches a parsed movie or series title via Cinemeta (no API key). */
    suspend fun matchCinemeta(query: String, isSeries: Boolean, year: Int?): CinemetaMatch? = null

    /** Fetches "More Like This" titles (checks installed AIO Metadata first, falls back to Cinemeta). */
    suspend fun fetchSimilarTitles(
        metaId: String,
        kind: String,
        genres: List<String>,
        year: Int?,
        addonUrls: List<String>,
    ): List<SimilarItem> = emptyList()

    /** Fetches a movie's collection (AIO Metadata first, then curated franchise + Cinemeta fallback). */
    suspend fun fetchMovieCollection(
        metaId: String,
        title: String,
        addonUrls: List<String>,
        anchorYear: Int? = null,
    ): MovieCollectionInfo? = null

    /** Lists all files and directories under a local path or SAF `content://` tree URI (including hidden `.streamshelf*.json` and subtitles). */
    suspend fun listLocalFolderEntries(root: String): List<LocalFolderEntry> = emptyList()

    /** Moves a file within [root] from [sourceRel] to [targetRel]. Returns `null` on success, else an error message. */
    suspend fun moveLocalFile(
        root: String,
        sourceUri: String,
        sourceRel: String,
        targetRel: String,
    ): String? = "File moving is not supported on this platform."

    /** Deletes a single pre-downloaded local file (`content://` SAF URI or absolute file path). Returns `(deleted, errorMessage)`. */
    suspend fun deleteLocalFile(uri: String): Pair<Boolean, String?> = false to "Deleting local files is not supported on this platform."

    /** Removes empty leftover subdirectories inside [root] (never removes [root] itself). */
    suspend fun cleanupEmptyLocalDirs(root: String, relativeDirs: List<String>) {}

    /** True when this platform supports saving and loading app-specific backup files. */
    val canBackup: Boolean get() = false

    /** Reads all typed preference entries in [group] for export. */
    fun readSettingsGroup(group: String): Map<String, BackupPrefValue> = emptyMap()

    /** Writes typed preference [entries] into [group], returning the count written. */
    fun writeSettingsGroup(group: String, entries: Map<String, BackupPrefValue>, replace: Boolean = false): Int = 0

    /** Opens a save-file picker and writes [content] as UTF-8. Returns file display name, or `null` if cancelled. */
    suspend fun saveBackupFile(suggestedName: String, content: String): Result<String?> =
        Result.failure(UnsupportedOperationException("Backup is not supported on this platform."))

    /** Opens a file picker and reads a backup JSON file as `(displayName, content)`, or `null` if cancelled. */
    suspend fun openBackupFile(): Result<Pair<String, String>?> =
        Result.failure(UnsupportedOperationException("Restore is not supported on this platform."))

    /** True when this platform supports optional in-app APK updates. */
    val canInstallUpdates: Boolean get() = false

    /** True when Android's "Install unknown apps" permission is granted for this app. */
    fun hasInstallPermission(): Boolean = false

    /** Opens system settings for "Install from this source" / "Install unknown apps". Returns error text or null. */
    fun openInstallPermissionSettings(): String? = "Not supported on this platform."

    /**
     * Downloads an update APK from [url] to app cache, verifies [expectedSha256] when non-blank,
     * and returns the local file path.
     */
    suspend fun downloadUpdateApk(
        url: String,
        expectedSizeBytes: Long,
        expectedSha256: String?,
        onProgress: (downloadedBytes: Long, totalBytes: Long, speedBytesPerSec: Long) -> Unit,
    ): Result<String> = Result.failure(UnsupportedOperationException("In-app updates are not supported on this platform."))

    /** Launches the system package installer for a downloaded APK at [apkPath]. Returns error text or null. */
    fun installUpdateApk(apkPath: String): String? = "In-app updates are not supported on this platform."
}

/** Typed representation of one preference entry for portable JSON backups. */
data class BackupPrefValue(
    /** One of: `"s"` (String), `"b"` (Boolean), `"i"` (Int), `"l"` (Long), `"f"` (Float), `"ss"` (StringSet). */
    val type: String,
    val value: String = "",
    val setValues: List<String> = emptyList(),
)

/** A file or directory entry discovered inside a local folder (used by Smart categorize). */
data class LocalFolderEntry(
    val uri: String,
    val name: String,
    val relativePath: String,
    val isDir: Boolean,
    val sizeBytes: Long,
    val root: String,
)

/** A movie collection returned for a movie detail page or download flow. */
data class MovieCollectionInfo(
    val name: String,
    val movies: List<CollectionMovie> = emptyList(),
)

/** One movie entry inside a [MovieCollectionInfo]. */
data class CollectionMovie(
    val id: String,
    val kind: String = "movie",
    val name: String,
    val year: Int? = null,
    val poster: String? = null,
    val released: String? = null,
)

/** A plain video file discovered during read-only local library scanning. */
data class ScannedVideo(
    val uri: String,
    val name: String,
    val relativePath: String,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val root: String,
)

/** Minimal metadata match returned from Cinemeta for pre-downloaded local files. */
data class CinemetaMatch(
    val id: String,
    val kind: String,
    val name: String,
    val year: Int?,
    val poster: String?,
    val description: String?,
)

/** A recommendation card shown in the "More Like This" section of a title detail page. */
data class SimilarItem(
    val id: String,
    val kind: String,
    val name: String,
    val poster: String?,
    val year: String?,
    val rating: String?,
)

/** Plain, non-secret preferences (Android SharedPreferences, iOS NSUserDefaults). */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)
    fun getBoolean(key: String, default: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
    fun clearKeysWithPrefix(prefix: String) {}
    fun clearAll() {}
}

object Platform {
    private var platform: AppPlatform? = null

    /** The platform of this process. Set by the app at start-up, before anything else runs. */
    var current: AppPlatform
        get() = platform ?: error("Platform.current is not set: the app sets it at start-up")
        set(value) {
            platform = value
        }
}

private val processStart = TimeSource.Monotonic.markNow()

/** Milliseconds on a monotonic clock (Android's `SystemClock.elapsedRealtime` in the UI's use: differences only). */
fun monotonicMillis(): Long = processStart.elapsedNow().inWholeMilliseconds
