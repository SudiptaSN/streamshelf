package io.github.sudiptasn.streamshelf.ui.detail

import io.github.sudiptasn.streamshelf.bridge.DownloadItem
import io.github.sudiptasn.streamshelf.bridge.MetaDetail
import io.github.sudiptasn.streamshelf.bridge.OfflineLibrary
import io.github.sudiptasn.streamshelf.bridge.Video
import io.github.sudiptasn.streamshelf.local.LocalLibraryState

/**
 * A title's page from what was saved with its downloads (`offline_library`, no network): the
 * name, year, poster and description, and for a show its downloaded episodes. Used when the
 * addons cannot be asked (offline), so a downloaded title opens with a working Play button
 * instead of an error. Null when nothing of [metaId] is downloaded. In-library state and the
 * position to resume come from the library afterwards, as for any page.
 */
fun savedDetailOf(library: OfflineLibrary, metaId: String): MetaDetail? {
    library.movies.firstOrNull { it.metaId == metaId }?.let { m ->
        return MetaDetail(
            id = m.metaId, kind = m.kind, name = m.name,
            poster = m.posterPath, background = null, logo = null, description = m.description,
            releaseInfo = m.year?.toString(), year = m.year, runtime = null, imdbRating = null,
            genres = emptyList(), cast = emptyList(), directors = emptyList(),
            videos = emptyList(), defaultVideoId = m.videoId,
            inLibrary = false, watched = m.watched,
            resumeVideoId = null, resumePositionMs = 0,
        )
    }
    val show = library.shows.firstOrNull { it.metaId == metaId } ?: return null
    val videos = show.seasons
        .flatMap { it.episodes }
        .sortedWith(compareBy({ it.season == 0 }, { it.season }, { it.episode }))
        .map { e ->
            Video(
                id = e.videoId, title = e.title, season = e.season, episode = e.episode,
                released = null, overview = e.overview, thumbnail = e.thumbnailPath,
                watched = e.watched,
                progress = if (e.durationMs > 0 && !e.watched) (e.positionMs.toFloat() / e.durationMs).coerceIn(0f, 1f) else 0f,
            )
        }
    return MetaDetail(
        id = show.metaId, kind = show.kind, name = show.name,
        poster = show.posterPath, background = null, logo = null, description = show.description,
        releaseInfo = show.year?.toString(), year = show.year, runtime = null, imdbRating = null,
        genres = emptyList(), cast = emptyList(), directors = emptyList(),
        videos = videos, defaultVideoId = null,
        inLibrary = false, watched = videos.isNotEmpty() && videos.all { it.watched },
        resumeVideoId = null, resumePositionMs = 0,
    )
}

/**
 * Fallback detail metadata combining finished downloads ([library]), active queue items
 * ([downloads]), and pre-downloaded [localLibrary] entries so opening an in-progress download
 * or offline title never dead-ends on "Could not open this title".
 */
fun savedDetailOf(
    library: OfflineLibrary,
    downloads: List<DownloadItem>,
    localLibrary: LocalLibraryState,
    metaId: String,
): MetaDetail? {
    savedDetailOf(library, metaId)?.let { return it }

    val queued = downloads.filter { it.metaId == metaId }
    if (queued.isNotEmpty()) {
        val first = queued.first()
        val isSeries = queued.any { it.kind == "series" } || queued.size > 1
        return if (isSeries) {
            val videos = queued.mapIndexed { idx, item ->
                val se = QUEUED_SE_REGEX.find(item.subtitle)
                val season = se?.groupValues?.getOrNull(1)?.toIntOrNull()
                val episode = se?.groupValues?.getOrNull(2)?.toIntOrNull() ?: (idx + 1)
                Video(
                    id = item.videoId,
                    title = item.subtitle.ifBlank { item.title },
                    season = season ?: 1,
                    episode = episode,
                    released = null,
                    overview = null,
                    thumbnail = item.poster,
                    watched = false,
                    progress = 0f,
                )
            }
            MetaDetail(
                id = first.metaId,
                kind = "series",
                name = first.title.ifBlank { first.metaId },
                poster = first.poster,
                background = null,
                logo = null,
                description = null,
                releaseInfo = null,
                year = null,
                runtime = null,
                imdbRating = null,
                genres = emptyList(),
                cast = emptyList(),
                directors = emptyList(),
                videos = videos,
                defaultVideoId = null,
                inLibrary = false,
                watched = false,
                resumeVideoId = null,
                resumePositionMs = 0,
            )
        } else {
            val year = first.subtitle.trim().take(4).toIntOrNull()?.takeIf { it in 1888..2100 }
            MetaDetail(
                id = first.metaId,
                kind = first.kind.takeUnless { it.equals("collection", ignoreCase = true) } ?: "movie",
                name = first.title.ifBlank { first.metaId },
                poster = first.poster,
                background = null,
                logo = null,
                description = null,
                releaseInfo = first.subtitle.takeIf { it.isNotBlank() },
                year = year,
                runtime = null,
                imdbRating = null,
                genres = emptyList(),
                cast = emptyList(),
                directors = emptyList(),
                videos = emptyList(),
                defaultVideoId = first.videoId.ifBlank { first.metaId },
                inLibrary = false,
                watched = false,
                resumeVideoId = null,
                resumePositionMs = 0,
            )
        }
    }

    localLibrary.movies.firstOrNull { it.metaId == metaId }?.let { m ->
        return MetaDetail(
            id = metaId, kind = "movie", name = m.displayTitle,
            poster = m.poster, background = null, logo = null, description = m.description,
            releaseInfo = m.year?.toString(), year = m.year, runtime = null, imdbRating = null,
            genres = emptyList(), cast = emptyList(), directors = emptyList(),
            videos = emptyList(), defaultVideoId = m.videoId,
            inLibrary = false, watched = false,
            resumeVideoId = null, resumePositionMs = 0,
        )
    }
    localLibrary.shows.firstOrNull { it.metaId == metaId }?.let { show ->
        val videos = show.episodes
            .sortedWith(compareBy({ it.parsed.season == 0 }, { it.parsed.season ?: 1 }, { it.parsed.episode ?: 0 }))
            .map { e ->
                Video(
                    id = e.videoId, title = e.fileName, season = e.parsed.season ?: 1, episode = e.parsed.episode ?: 0,
                    released = null, overview = e.description, thumbnail = show.poster,
                    watched = false, progress = 0f,
                )
            }
        return MetaDetail(
            id = metaId, kind = "series", name = show.name,
            poster = show.poster, background = null, logo = null, description = show.description,
            releaseInfo = show.year?.toString(), year = show.year, runtime = null, imdbRating = null,
            genres = emptyList(), cast = emptyList(), directors = emptyList(),
            videos = videos, defaultVideoId = null,
            inLibrary = false, watched = false,
            resumeVideoId = null, resumePositionMs = 0,
        )
    }
    return null
}

private val QUEUED_SE_REGEX = Regex("""S(\d{1,2})E(\d{1,3})""", RegexOption.IGNORE_CASE)
