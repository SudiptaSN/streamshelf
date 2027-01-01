package io.github.sudiptasn.streamshelf.ui.downloads

import io.github.sudiptasn.streamshelf.bridge.MetaDetail
import io.github.sudiptasn.streamshelf.bridge.OfflineEpisode
import io.github.sudiptasn.streamshelf.bridge.OfflineMovie
import io.github.sudiptasn.streamshelf.bridge.OfflineShow
import io.github.sudiptasn.streamshelf.local.LocalLibraryState
import io.github.sudiptasn.streamshelf.local.LocalShowGroup
import io.github.sudiptasn.streamshelf.local.LocalVideoItem
import io.github.sudiptasn.streamshelf.local.MovieCollections

/** Decodes percent-encoded UTF-8 sequences (`%2F`, `%2f`, `%20`, ...) in SAF URIs/paths without altering `+`. */
internal fun urlDecodePath(s: String): String {
    if ('%' !in s) return s
    val bytes = ArrayList<Byte>(s.length)
    var i = 0
    while (i < s.length) {
        val c = s[i]
        if (c == '%' && i + 2 < s.length) {
            val b = s.substring(i + 1, i + 3).toIntOrNull(16)
            if (b != null) {
                bytes.add(b.toByte())
                i += 3
                continue
            }
        }
        c.toString().encodeToByteArray().forEach { bytes.add(it) }
        i++
    }
    return bytes.toByteArray().decodeToString()
}

/** Normalizes a file or content URI/path for duplicate detection across Downloads & Local Library. */
internal fun normalizeMediaKey(raw: String): String {
    val stripped = urlDecodePath(raw).removePrefix("file://").replace('\\', '/').trimEnd('/')
    return stripped.lowercase()
}

private val MOVIES_SEGMENT_REGEX = Regex("""(?i)(?:^|[/:])Movies/""")

internal fun fileNameOf(path: String): String =
    urlDecodePath(path).replace('\\', '/').substringAfterLast('/').lowercase()

/**
 * Returns the collection name for an [OfflineMovie], preferring the DB-backed `collection` field
 * and falling back to inspecting `Movies/<Collection Name>/<file>` for older downloads.
 */
internal fun effectiveCollectionOf(movie: OfflineMovie): String? {
    movie.collection?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    val clean = urlDecodePath(movie.filePath).replace('\\', '/')
    val match = MOVIES_SEGMENT_REGEX.find(clean) ?: return null
    val rest = clean.substring(match.range.last + 1)
    val folder = rest.substringBefore('/', missingDelimiterValue = "").trim()
    if (folder.isEmpty() || folder.equals("Movies", ignoreCase = true)) return null
    val standaloneNoYear = MovieCollections.sanitizeSegment(movie.name)
    val standaloneWithYear = MovieCollections.titleFolderName(movie.name, movie.year)
    if (folder.equals(standaloneNoYear, ignoreCase = true) || folder.equals(standaloneWithYear, ignoreCase = true)) {
        return null
    }
    return folder
}

internal data class UnifiedShowEntry(
    val key: String,
    val metaId: String?,
    val name: String,
    val poster: String?,
    val episodeCount: Int,
    val sizeBytes: Long,
    val offlineShow: OfflineShow?,
    val localShow: LocalShowGroup?,
    val uniqueLocalCount: Int,
)

internal sealed class UnifiedMovieEntry(val key: String) {
    data class Single(val movie: OfflineMovie) : UnifiedMovieEntry("movie:${movie.downloadId}")
    data class LocalSingle(val movie: LocalVideoItem) : UnifiedMovieEntry("locmov:${movie.uri}")
    data class CollectionGroup(
        val name: String,
        val movies: List<OfflineMovie>,
        val localMovies: List<LocalVideoItem>,
    ) : UnifiedMovieEntry("col:${name.lowercase()}") {
        val count: Int get() = movies.size + localMovies.size
        val sizeBytes: Long get() = movies.sumOf { it.sizeBytes } + localMovies.sumOf { it.sizeBytes }
        val watchedCount: Int get() = movies.count { it.watched }
        val poster: String? get() = movies.firstOrNull { !it.posterPath.isNullOrBlank() }?.posterPath
            ?: localMovies.firstOrNull { !it.poster.isNullOrBlank() }?.poster
    }
}

/**
 * Merges app-managed [offlineShows] and scanned [localShows] into one deduplicated list so
 * season downloads in the configured folder never bleed into a second Local Library section.
 */
internal fun unifyShows(
    offlineShows: List<OfflineShow>,
    localShows: List<LocalShowGroup>,
): List<UnifiedShowEntry> {
    val offlinePaths = HashSet<String>()
    val offlineEpKeys = HashSet<String>()
    val offlineFileSizes = HashSet<Pair<String, Long>>()

    val merged = LinkedHashMap<String, UnifiedShowEntry>()
    val offlineByMeta = HashMap<String, OfflineShow>()
    val offlineByName = HashMap<String, MutableList<OfflineShow>>()

    for (show in offlineShows) {
        offlineByMeta[show.metaId] = show
        offlineByName.getOrPut(MovieCollections.normalizeForMatch(show.name)) { mutableListOf() }.add(show)
        var epCount = 0
        for (season in show.seasons) {
            for (ep in season.episodes) {
                epCount++
                offlinePaths += normalizeMediaKey(ep.filePath)
                offlineEpKeys += "${show.metaId}:${ep.season}:${ep.episode}"
                if (ep.sizeBytes > 0L) offlineFileSizes += fileNameOf(ep.filePath) to ep.sizeBytes
            }
        }
        merged["show:${show.metaId}"] = UnifiedShowEntry(
            key = "show:${show.metaId}",
            metaId = show.metaId,
            name = show.name,
            poster = show.posterPath,
            episodeCount = epCount,
            sizeBytes = show.sizeBytes,
            offlineShow = show,
            localShow = null,
            uniqueLocalCount = 0,
        )
    }

    fun matchOfflineShow(local: LocalShowGroup): OfflineShow? {
        if (local.metaId != null) return offlineByMeta[local.metaId]
        val localYear = local.year ?: return null
        val candidates = offlineByName[MovieCollections.normalizeForMatch(local.name)].orEmpty()
        return candidates.singleOrNull { off ->
            val offYear = off.year ?: return@singleOrNull false
            kotlin.math.abs(offYear - localYear) <= 1
        }
    }

    for (local in localShows) {
        val matchedOffline = matchOfflineShow(local)
        val uniqueEps = local.episodes.filter { ep ->
            val pathKey = normalizeMediaKey(ep.uri)
            if (pathKey in offlinePaths) return@filter false
            val s = ep.parsed.season
            val e = ep.parsed.episode
            if (ep.metaId != null && s != null && e != null && "${ep.metaId}:$s:$e" in offlineEpKeys) {
                return@filter false
            }
            if (matchedOffline != null && s != null && e != null && "${matchedOffline.metaId}:$s:$e" in offlineEpKeys) {
                return@filter false
            }
            if (ep.sizeBytes > 0L && (fileNameOf(ep.fileName) to ep.sizeBytes) in offlineFileSizes) {
                return@filter false
            }
            true
        }
        if (uniqueEps.isEmpty()) continue

        if (matchedOffline != null) {
            val k = "show:${matchedOffline.metaId}"
            val cur = merged[k] ?: continue
            merged[k] = cur.copy(
                episodeCount = cur.episodeCount + uniqueEps.size,
                sizeBytes = cur.sizeBytes + uniqueEps.sumOf { it.sizeBytes },
                localShow = local.copy(episodes = uniqueEps),
                uniqueLocalCount = cur.uniqueLocalCount + uniqueEps.size,
            )
        } else {
            val k = "locshow:${local.key}"
            merged[k] = UnifiedShowEntry(
                key = k,
                metaId = local.metaId,
                name = local.name,
                poster = local.poster,
                episodeCount = uniqueEps.size,
                sizeBytes = uniqueEps.sumOf { it.sizeBytes },
                offlineShow = null,
                localShow = local.copy(episodes = uniqueEps),
                uniqueLocalCount = uniqueEps.size,
            )
        }
    }

    return merged.values.sortedBy { it.name.lowercase() }
}

/**
 * Merges [offlineMovies] and [localMovies] into one deduplicated list, collapsing movies belonging
 * to a collection into expandable [UnifiedMovieEntry.CollectionGroup] cards.
 */
internal fun unifyMovies(
    offlineMovies: List<OfflineMovie>,
    localMovies: List<LocalVideoItem>,
): List<UnifiedMovieEntry> {
    val offlinePaths = HashSet<String>()
    val offlineMetaIds = HashSet<String>()
    val offlineFileSizes = HashSet<Pair<String, Long>>()

    val explicitColMovies = LinkedHashMap<String, MutableList<OfflineMovie>>()
    val explicitDisplayNames = LinkedHashMap<String, String>()
    val inferredColMovies = LinkedHashMap<String, MutableList<OfflineMovie>>()
    val inferredDisplayNames = LinkedHashMap<String, String>()
    val standaloneOffline = ArrayList<OfflineMovie>()

    for (m in offlineMovies) {
        offlinePaths += normalizeMediaKey(m.filePath)
        offlineMetaIds += m.metaId
        if (m.sizeBytes > 0L) offlineFileSizes += fileNameOf(m.filePath) to m.sizeBytes

        val explicit = m.collection?.trim()?.takeIf { it.isNotEmpty() }
        if (explicit != null) {
            val k = explicit.lowercase()
            explicitDisplayNames.putIfAbsent(k, explicit)
            explicitColMovies.getOrPut(k) { mutableListOf() }.add(m)
        } else {
            val inferred = effectiveCollectionOf(m)
            if (inferred != null) {
                val k = inferred.lowercase()
                inferredDisplayNames.putIfAbsent(k, inferred)
                inferredColMovies.getOrPut(k) { mutableListOf() }.add(m)
            } else {
                standaloneOffline += m
            }
        }
    }

    val uniqueLocal = localMovies.filter { lm ->
        if (normalizeMediaKey(lm.uri) in offlinePaths) return@filter false
        if (lm.sizeBytes > 0L && (fileNameOf(lm.fileName) to lm.sizeBytes) in offlineFileSizes) return@filter false
        true
    }

    val localByCol = LinkedHashMap<String, MutableList<LocalVideoItem>>()
    val localDisplayNames = LinkedHashMap<String, String>()
    val standaloneLocal = ArrayList<LocalVideoItem>()
    for (lm in uniqueLocal) {
        val clean = urlDecodePath(lm.relativePath).replace('\\', '/')
        val afterMovies = MOVIES_SEGMENT_REGEX.find(clean)?.let { clean.substring(it.range.last + 1) }
        val seg = afterMovies?.substringBefore('/', "")
        val standaloneNoYear = MovieCollections.sanitizeSegment(lm.displayTitle)
        val standaloneWithYear = MovieCollections.titleFolderName(lm.displayTitle, lm.year)
        val colName = seg?.takeIf {
            it.isNotBlank() &&
                !it.equals(standaloneNoYear, ignoreCase = true) &&
                !it.equals(standaloneWithYear, ignoreCase = true)
        }
        if (colName != null) {
            val k = colName.lowercase()
            localDisplayNames.putIfAbsent(k, colName)
            localByCol.getOrPut(k) { mutableListOf() }.add(lm)
        } else {
            standaloneLocal += lm
        }
    }

    // Merge inferred offline collections with explicit offline and local movies sharing the same
    // lowercase Movies/<Collection>/ folder name (e.g. organized by Smart Organize).
    val allKeys = (explicitColMovies.keys + inferredColMovies.keys + localByCol.keys).toSet()
    val out = ArrayList<UnifiedMovieEntry>()
    for (k in allKeys) {
        val explicit = explicitColMovies[k].orEmpty()
        val inferred = inferredColMovies[k].orEmpty()
        val locals = localByCol[k].orEmpty()
        val combinedOffline = explicit + inferred
        val totalCount = combinedOffline.size + locals.size
        when {
            explicit.isNotEmpty() || totalCount >= 2 -> {
                val display = explicitDisplayNames[k] ?: inferredDisplayNames[k] ?: localDisplayNames[k] ?: k
                val sortedOffline = combinedOffline.sortedWith(compareBy({ it.year ?: 9999 }, { it.name.lowercase() }))
                val sortedLocals = locals.sortedWith(compareBy({ it.year ?: 9999 }, { it.displayTitle.lowercase() }))
                out += UnifiedMovieEntry.CollectionGroup(display, sortedOffline, sortedLocals)
            }
            else -> {
                standaloneOffline += combinedOffline
                standaloneLocal += locals
            }
        }
    }
    standaloneOffline.forEach { out += UnifiedMovieEntry.Single(it) }
    standaloneLocal.forEach { out += UnifiedMovieEntry.LocalSingle(it) }

    return out.sortedBy {
        when (it) {
            is UnifiedMovieEntry.CollectionGroup -> it.name.lowercase()
            is UnifiedMovieEntry.Single -> it.movie.name.lowercase()
            is UnifiedMovieEntry.LocalSingle -> it.movie.displayTitle.lowercase()
        }
    }
}

/**
 * Immediately drops deleted offline items from the in-memory [LocalLibraryState] so Unified
 * Downloads stays in sync right after deletion without waiting for a manual rescan.
 */
internal fun pruneLocalLibrary(
    state: LocalLibraryState,
    paths: Set<String> = emptySet(),
    metaIds: Set<String> = emptySet(),
    fileSizes: Set<Pair<String, Long>> = emptySet(),
    epKeys: Set<String> = emptySet(),
): LocalLibraryState {
    if (paths.isEmpty() && metaIds.isEmpty() && fileSizes.isEmpty() && epKeys.isEmpty()) return state
    val normPaths = paths.mapTo(HashSet(), ::normalizeMediaKey)
    val normFileSizes = fileSizes.mapTo(HashSet()) { (name, size) -> fileNameOf(name) to size }

    val remainingMovies = state.movies.filterNot { m ->
        normalizeMediaKey(m.uri) in normPaths ||
            (m.metaId != null && m.metaId in metaIds) ||
            (m.sizeBytes > 0L && (fileNameOf(m.fileName) to m.sizeBytes) in normFileSizes)
    }

    val remainingShows = state.shows.mapNotNull { group ->
        val keptEps = group.episodes.filterNot { ep ->
            val s = ep.parsed.season
            val e = ep.parsed.episode
            val epMeta = ep.metaId ?: group.metaId
            normalizeMediaKey(ep.uri) in normPaths ||
                (ep.metaId != null && ep.metaId in metaIds) ||
                (group.metaId != null && group.metaId in metaIds) ||
                (epMeta != null && s != null && e != null && "$epMeta:$s:$e" in epKeys) ||
                (ep.sizeBytes > 0L && (fileNameOf(ep.fileName) to ep.sizeBytes) in normFileSizes)
        }
        if (keptEps.isEmpty()) null
        else if (keptEps.size == group.episodes.size) group
        else group.copy(episodes = keptEps, totalBytes = keptEps.sumOf { it.sizeBytes })
    }

    return if (remainingMovies.size == state.movies.size && remainingShows == state.shows) state
    else state.copy(shows = remainingShows, movies = remainingMovies)
}

internal data class ResolvedEpisodeDisplay(
    val season: Int,
    val episode: Int,
    val showNumber: Boolean,
    val title: String,
    val overview: String?,
    val thumbnail: String?,
    val watched: Boolean,
    val progress: Float,
    val sizeBytes: Long,
    val videoId: String,
    val isLocal: Boolean,
)

internal data class ResolvedShowSummary(
    val poster: String?,
    val year: Int?,
    val description: String?,
)

/**
 * Picks the best show poster, year, and overview for [OfflineShowScreen]: prefers in-app offline
 * info, enriches from Stremio [meta], and falls back to scanned [UnifiedShowEntry.localShow] data.
 */
internal fun resolveShowSummary(
    entry: UnifiedShowEntry,
    meta: MetaDetail?,
): ResolvedShowSummary = ResolvedShowSummary(
    poster = entry.poster?.takeIf { it.isNotBlank() } ?: meta?.poster?.takeIf { it.isNotBlank() },
    year = entry.offlineShow?.year ?: meta?.year ?: entry.localShow?.year,
    description = entry.offlineShow?.description?.takeIf { it.isNotBlank() }
        ?: meta?.description?.takeIf { it.isNotBlank() }
        ?: entry.localShow?.description?.takeIf { it.isNotBlank() },
)

/** Enriches a local episode row with [meta] when available, keeping parsed/filename fallback otherwise. */
internal fun resolveLocalEpisodeDisplay(
    item: LocalVideoItem,
    meta: MetaDetail?,
): ResolvedEpisodeDisplay {
    val season = item.parsed.season ?: 1
    val epNum = item.parsed.episode
    val metaEp = if (epNum != null) {
        meta?.videos?.firstOrNull { it.season == season && it.episode == epNum }
    } else null
    val fallbackTitle = item.parsed.title
        .takeIf { it.isNotBlank() && !it.equals(item.displayTitle, ignoreCase = true) }
        ?: item.fileName.substringBeforeLast('.')
    val watched = metaEp?.watched == true
    val progress = if (watched) 0f else (metaEp?.progress ?: 0f).coerceIn(0f, 1f)
    return ResolvedEpisodeDisplay(
        season = season,
        episode = epNum ?: 0,
        showNumber = epNum != null && epNum > 0,
        title = metaEp?.title?.takeIf { it.isNotBlank() } ?: fallbackTitle,
        overview = metaEp?.overview?.takeIf { it.isNotBlank() },
        thumbnail = metaEp?.thumbnail?.takeIf { it.isNotBlank() },
        watched = watched,
        progress = progress,
        sizeBytes = item.sizeBytes,
        videoId = metaEp?.id?.takeIf { it.isNotBlank() } ?: item.videoId,
        isLocal = true,
    )
}

/** Formats an in-app downloaded episode row, falling back to [meta] for missing title/thumbnail/overview. */
internal fun resolveOfflineEpisodeDisplay(
    episode: OfflineEpisode,
    meta: MetaDetail?,
): ResolvedEpisodeDisplay {
    val metaEp = meta?.videos?.firstOrNull { it.season == episode.season && it.episode == episode.episode }
    val progress = if (episode.durationMs > 0 && episode.positionMs > 0 && !episode.watched) {
        (episode.positionMs.toFloat() / episode.durationMs).coerceIn(0f, 1f)
    } else 0f
    return ResolvedEpisodeDisplay(
        season = episode.season,
        episode = episode.episode,
        showNumber = true,
        title = episode.title.takeIf { it.isNotBlank() }
            ?: metaEp?.title?.takeIf { it.isNotBlank() }
            ?: "Episode ${episode.episode}",
        overview = episode.overview?.takeIf { it.isNotBlank() } ?: metaEp?.overview?.takeIf { it.isNotBlank() },
        thumbnail = episode.thumbnailPath?.takeIf { it.isNotBlank() } ?: metaEp?.thumbnail?.takeIf { it.isNotBlank() },
        watched = episode.watched,
        progress = progress,
        sizeBytes = episode.sizeBytes,
        videoId = episode.videoId,
        isLocal = false,
    )
}
