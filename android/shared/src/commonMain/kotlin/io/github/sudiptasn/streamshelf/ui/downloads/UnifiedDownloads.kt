package io.github.sudiptasn.streamshelf.ui.downloads

import io.github.sudiptasn.streamshelf.bridge.OfflineMovie
import io.github.sudiptasn.streamshelf.bridge.OfflineShow
import io.github.sudiptasn.streamshelf.local.LocalLibraryState
import io.github.sudiptasn.streamshelf.local.LocalShowGroup
import io.github.sudiptasn.streamshelf.local.LocalVideoItem
import io.github.sudiptasn.streamshelf.local.MovieCollections

/** Normalizes a file or content URI/path for duplicate detection across Downloads & Local Library. */
internal fun normalizeMediaKey(raw: String): String {
    val stripped = raw.removePrefix("file://").replace('\\', '/').trimEnd('/')
    return stripped.lowercase()
}

private fun fileNameOf(path: String): String =
    path.replace('\\', '/').substringAfterLast('/').substringAfterLast("%2F").lowercase()

/**
 * Returns the collection name for an [OfflineMovie], preferring the DB-backed `collection` field
 * and falling back to inspecting `Movies/<Collection Name>/<file>` for older downloads.
 */
internal fun effectiveCollectionOf(movie: OfflineMovie): String? {
    movie.collection?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    val clean = movie.filePath.replace('\\', '/')
    val marker = "/Movies/"
    val idx = clean.indexOf(marker, ignoreCase = true)
    if (idx < 0) return null
    val rest = clean.substring(idx + marker.length)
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
    val offlineByName = HashMap<String, OfflineShow>()

    for (show in offlineShows) {
        offlineByMeta[show.metaId] = show
        offlineByName[MovieCollections.normalizeForMatch(show.name)] = show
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

    for (local in localShows) {
        val uniqueEps = local.episodes.filter { ep ->
            val pathKey = normalizeMediaKey(ep.uri)
            if (pathKey in offlinePaths) return@filter false
            val s = ep.parsed.season
            val e = ep.parsed.episode
            if (ep.metaId != null && s != null && e != null && "${ep.metaId}:$s:$e" in offlineEpKeys) {
                return@filter false
            }
            val matchedShow = local.metaId?.let(offlineByMeta::get)
                ?: offlineByName[MovieCollections.normalizeForMatch(local.name)]
            if (matchedShow != null && s != null && e != null && "${matchedShow.metaId}:$s:$e" in offlineEpKeys) {
                return@filter false
            }
            if (ep.sizeBytes > 0L && (ep.fileName.lowercase() to ep.sizeBytes) in offlineFileSizes) {
                return@filter false
            }
            true
        }
        if (uniqueEps.isEmpty()) continue

        val matchedOffline = local.metaId?.let(offlineByMeta::get)
            ?: offlineByName[MovieCollections.normalizeForMatch(local.name)]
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
        if (lm.metaId != null && lm.metaId in offlineMetaIds) return@filter false
        if (lm.sizeBytes > 0L && (lm.fileName.lowercase() to lm.sizeBytes) in offlineFileSizes) return@filter false
        true
    }

    // Merge inferred collections into matching explicit collections so case-insensitive keys never collide.
    for ((k, list) in inferredColMovies) {
        if (k in explicitColMovies) {
            explicitColMovies.getValue(k).addAll(list)
        } else if (list.size >= 2) {
            explicitDisplayNames.putIfAbsent(k, inferredDisplayNames[k] ?: k)
            explicitColMovies[k] = list
        } else {
            standaloneOffline += list
        }
    }

    val localByCol = LinkedHashMap<String, MutableList<LocalVideoItem>>()
    val standaloneLocal = ArrayList<LocalVideoItem>()
    for (lm in uniqueLocal) {
        val clean = lm.relativePath.replace('\\', '/')
        val colName = when {
            clean.startsWith("Movies/", ignoreCase = true) -> {
                val seg = clean.removePrefix("Movies/").removePrefix("movies/").substringBefore('/', "")
                val standaloneNoYear = MovieCollections.sanitizeSegment(lm.displayTitle)
                val standaloneWithYear = MovieCollections.titleFolderName(lm.displayTitle, lm.year)
                seg.takeIf {
                    it.isNotBlank() &&
                        !it.equals(standaloneNoYear, ignoreCase = true) &&
                        !it.equals(standaloneWithYear, ignoreCase = true) &&
                        it.lowercase() in explicitColMovies
                }
            }
            else -> null
        }
        val matchedKey = colName?.lowercase()?.takeIf { it in explicitColMovies }
        if (matchedKey != null) {
            localByCol.getOrPut(matchedKey) { mutableListOf() }.add(lm)
        } else {
            standaloneLocal += lm
        }
    }

    val out = ArrayList<UnifiedMovieEntry>()
    for ((k, list) in explicitColMovies) {
        val display = explicitDisplayNames[k] ?: k
        val sorted = list.sortedWith(compareBy({ it.year ?: 9999 }, { it.name.lowercase() }))
        val locals = localByCol[k].orEmpty().sortedWith(compareBy({ it.year ?: 9999 }, { it.displayTitle.lowercase() }))
        out += UnifiedMovieEntry.CollectionGroup(display, sorted, locals)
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
    val normFileSizes = fileSizes.mapTo(HashSet()) { (name, size) -> name.lowercase() to size }

    val remainingMovies = state.movies.filterNot { m ->
        normalizeMediaKey(m.uri) in normPaths ||
            (m.metaId != null && m.metaId in metaIds) ||
            (m.sizeBytes > 0L && (m.fileName.lowercase() to m.sizeBytes) in normFileSizes)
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
                (ep.sizeBytes > 0L && (ep.fileName.lowercase() to ep.sizeBytes) in normFileSizes)
        }
        if (keptEps.isEmpty()) null
        else if (keptEps.size == group.episodes.size) group
        else group.copy(episodes = keptEps, totalBytes = keptEps.sumOf { it.sizeBytes })
    }

    return if (remainingMovies.size == state.movies.size && remainingShows == state.shows) state
    else state.copy(shows = remainingShows, movies = remainingMovies)
}
