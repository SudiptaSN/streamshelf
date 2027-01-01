package io.github.sudiptasn.streamshelf.local

import io.github.sudiptasn.streamshelf.platform.CinemetaMatch
import io.github.sudiptasn.streamshelf.platform.KeyValueStore
import io.github.sudiptasn.streamshelf.platform.Platform
import io.github.sudiptasn.streamshelf.platform.ScannedVideo

/** A single pre-downloaded video file with parsed info and optional Cinemeta match. */
data class LocalVideoItem(
    val uri: String,
    val fileName: String,
    val relativePath: String,
    val sizeBytes: Long,
    val root: String,
    val parsed: ParsedMedia,
    val metaId: String? = null,
    val matchedKind: String? = null,
    val displayTitle: String = parsed.title,
    val year: Int? = parsed.year,
    val poster: String? = null,
    val description: String? = null,
) {
    val isSeries: Boolean get() = parsed.isSeries || matchedKind == "series"
    val videoId: String
        get() = when {
            metaId != null && isSeries && parsed.season != null && parsed.episode != null ->
                "$metaId:${parsed.season}:${parsed.episode}"
            metaId != null -> metaId
            else -> uri
        }
}

/** Pre-downloaded episodes grouped under one show title. */
data class LocalShowGroup(
    val key: String,
    val metaId: String?,
    val name: String,
    val year: Int?,
    val poster: String?,
    val totalBytes: Long,
    val episodes: List<LocalVideoItem>,
    val description: String? = null,
)

/** Settings for read-only pre-downloaded local media scanning. */
data class LocalLibraryPrefs(
    val folders: List<String> = emptyList(),
    val autoScan: Boolean = true,
    val matchMetadata: Boolean = true,
    val lastScanMs: Long = 0L,
)

data class LocalLibraryState(
    val prefs: LocalLibraryPrefs = LocalLibraryPrefs(),
    val shows: List<LocalShowGroup> = emptyList(),
    val movies: List<LocalVideoItem> = emptyList(),
    val scanning: Boolean = false,
    val lastError: String? = null,
) {
    val totalFiles: Int get() = movies.size + shows.sumOf { it.episodes.size }

    /**
     * Finds a matching pre-downloaded local file for a Stremio title detail page
     * (first by IMDb `metaId` + season/episode, then by normalized title + season/episode).
     */
    fun findMatch(
        metaId: String,
        title: String,
        isSeries: Boolean,
        season: Int? = null,
        episode: Int? = null,
        year: Int? = null,
    ): LocalVideoItem? {
        val normTitle = normalizeTitle(title)
        return if (isSeries) {
            val allEps = shows.flatMap { it.episodes }
            allEps.firstOrNull { ep ->
                ep.metaId == metaId && ep.parsed.season == season && ep.parsed.episode == episode
            } ?: allEps.firstOrNull { ep ->
                normalizeTitle(ep.displayTitle) == normTitle &&
                    ep.parsed.season == season &&
                    ep.parsed.episode == episode
            }
        } else {
            movies.firstOrNull { it.metaId == metaId } ?: movies.firstOrNull { m ->
                normalizeTitle(m.displayTitle) == normTitle &&
                    (year == null || m.year == null || kotlin.math.abs(year - m.year) <= 1)
            }
        }
    }

    private fun normalizeTitle(s: String): String =
        s.lowercase().replace(Regex("""[^a-z0-9]+"""), " ").trim()
}

/** Shared in-process snapshot so player/NextUp/Streams always see scanned local files. */
object LocalLibraryRegistry {
    @kotlin.concurrent.Volatile
    var current: LocalLibraryState = LocalLibraryState()
}

/** Persists local folders and caches Cinemeta matches in app-private KeyValueStore (zero writes to user folders). */
class LocalLibraryStore(private val store: KeyValueStore) {
    fun loadPrefs(): LocalLibraryPrefs {
        val raw = store.getString(KEY_FOLDERS).orEmpty()
        return LocalLibraryPrefs(
            folders = raw.lines().map { it.trim() }.filter { it.isNotBlank() }.distinct(),
            autoScan = store.getBoolean(KEY_AUTO_SCAN, true),
            matchMetadata = store.getBoolean(KEY_MATCH_META, true),
            lastScanMs = store.getString(KEY_LAST_SCAN_MS)?.toLongOrNull() ?: 0L,
        )
    }

    fun savePrefs(prefs: LocalLibraryPrefs) {
        store.putString(KEY_FOLDERS, prefs.folders.distinct().joinToString("\n"))
        store.putBoolean(KEY_AUTO_SCAN, prefs.autoScan)
        store.putBoolean(KEY_MATCH_META, prefs.matchMetadata)
        store.putString(KEY_LAST_SCAN_MS, prefs.lastScanMs.toString())
    }

    fun getCachedMatch(cacheKey: String): CinemetaMatch? {
        val raw = store.getString("cm:$cacheKey") ?: return null
        if (raw == NONE_SENTINEL) return null
        val parts = raw.split('\t')
        if (parts.size < 4) return null
        return CinemetaMatch(
            id = parts[0],
            kind = parts[1],
            name = parts[2],
            year = parts[3].toIntOrNull(),
            poster = parts.getOrNull(4)?.takeIf { it.isNotBlank() },
            description = parts.getOrNull(5)?.takeIf { it.isNotBlank() },
        )
    }

    fun hasCachedEntry(cacheKey: String): Boolean = store.getString("cm:$cacheKey") != null

    fun getCachedCollection(cacheKey: String): String? =
        store.getString("col:$cacheKey")?.takeIf { it != NONE_SENTINEL && it.isNotBlank() }

    fun hasCachedCollection(cacheKey: String): Boolean = store.getString("col:$cacheKey") != null

    fun putCachedCollection(cacheKey: String, collection: String?) {
        store.putString("col:$cacheKey", collection?.trim()?.takeIf { it.isNotEmpty() } ?: NONE_SENTINEL)
    }

    fun putCachedMatch(cacheKey: String, match: CinemetaMatch?) {
        if (match == null) {
            store.putString("cm:$cacheKey", NONE_SENTINEL)
        } else {
            val clean = { s: String? -> s.orEmpty().replace('\t', ' ').replace('\n', ' ') }
            store.putString(
                "cm:$cacheKey",
                listOf(clean(match.id), clean(match.kind), clean(match.name), match.year?.toString().orEmpty(), clean(match.poster), clean(match.description)).joinToString("\t"),
            )
        }
    }

    /** Removes cached Cinemeta and movie-collection lookups (`cm:` / `col:`) without touching user folders or settings. */
    fun clearCaches() {
        store.clearKeysWithPrefix("cm:")
        store.clearKeysWithPrefix("col:")
    }

    companion object {
        const val NAME = "local_library"
        private const val KEY_FOLDERS = "folders"
        private const val KEY_AUTO_SCAN = "auto_scan"
        private const val KEY_MATCH_META = "match_meta"
        private const val KEY_LAST_SCAN_MS = "last_scan_ms"
        private const val NONE_SENTINEL = "__none__"
    }
}

/** Coordinates read-only folder scanning and Cinemeta matching. */
object LocalLibraryScanner {
    suspend fun scanAll(prefs: LocalLibraryPrefs, store: LocalLibraryStore): LocalLibraryState {
        val allVideos = ArrayList<LocalVideoItem>()
        for (folder in prefs.folders) {
            val scanned = runCatching { Platform.current.scanLocalFolder(folder) }.getOrDefault(emptyList())
            for (file in scanned) {
                allVideos += toItem(file, prefs.matchMetadata, store)
            }
        }
        val unique = allVideos.distinctBy { "${it.relativePath.lowercase()}|${it.sizeBytes}" }
        val (seriesItems, movieItems) = unique.partition { it.isSeries }
        val shows = seriesItems
            .groupBy { it.metaId ?: it.displayTitle.lowercase() }
            .entries
            .map { (key, eps) ->
                val sorted = eps.sortedWith(compareBy({ it.parsed.season ?: 999 }, { it.parsed.episode ?: 999 }, { it.fileName.lowercase() }))
                val first = sorted.first()
                LocalShowGroup(
                    key = key,
                    metaId = sorted.firstNotNullOfOrNull { it.metaId },
                    name = first.displayTitle,
                    year = sorted.firstNotNullOfOrNull { it.year },
                    poster = sorted.firstNotNullOfOrNull { it.poster },
                    totalBytes = sorted.sumOf { it.sizeBytes },
                    episodes = sorted,
                    description = sorted.firstNotNullOfOrNull { it.description },
                )
            }
            .sortedBy { it.name.lowercase() }
        val movies = movieItems.sortedBy { it.displayTitle.lowercase() }
        val updatedPrefs = prefs.copy(lastScanMs = Platform.current.nowMillis())
        store.savePrefs(updatedPrefs)
        return LocalLibraryState(prefs = updatedPrefs, shows = shows, movies = movies, scanning = false)
    }

    private suspend fun toItem(file: ScannedVideo, matchMeta: Boolean, store: LocalLibraryStore): LocalVideoItem {
        val parsed = LocalMediaParser.parse(file.name, file.relativePath)
        val cacheKey = "${if (parsed.isSeries) "s" else "m"}:${parsed.title.lowercase()}:${parsed.year ?: 0}"
        val match = if (!matchMeta || parsed.title.length < 2) {
            null
        } else if (store.hasCachedEntry(cacheKey)) {
            store.getCachedMatch(cacheKey)
        } else if (!Platform.current.isOnline()) {
            // Avoid permanently caching a miss while offline so the next online scan matches cleanly.
            null
        } else {
            runCatching { Platform.current.matchCinemeta(parsed.title, parsed.isSeries, parsed.year) }
                .getOrNull()
                .also { store.putCachedMatch(cacheKey, it) }
        }
        return LocalVideoItem(
            uri = file.uri,
            fileName = file.name,
            relativePath = file.relativePath,
            sizeBytes = file.sizeBytes,
            root = file.root,
            parsed = parsed,
            metaId = match?.id,
            matchedKind = match?.kind,
            displayTitle = match?.name ?: parsed.title,
            year = match?.year ?: parsed.year,
            poster = match?.poster,
            description = match?.description,
        )
    }
}
