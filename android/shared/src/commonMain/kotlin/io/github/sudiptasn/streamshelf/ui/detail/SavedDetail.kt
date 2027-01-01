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
    val finishedMovie = library.movies.firstOrNull { it.metaId == metaId }
    val finishedShow = library.shows.firstOrNull { it.metaId == metaId }
    val queued = downloads.filter { it.metaId == metaId }
    val localMovie = localLibrary.movies.firstOrNull { it.metaId == metaId }
    val localShow = localLibrary.shows.firstOrNull { it.metaId == metaId || it.key == metaId }

    val hasEpisodicQueue = queued.any {
        it.kind.equals("series", ignoreCase = true) || parseSeasonEpisode(it.subtitle) != null
    }
    val isSeries = finishedShow != null || localShow != null || hasEpisodicQueue

    if (!isSeries) {
        if (finishedMovie != null) return savedDetailOf(library, metaId)
        queued.firstOrNull()?.let { first ->
            val year = first.subtitle.trim().take(4).toIntOrNull()?.takeIf { it in 1888..2100 }
            return MetaDetail(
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
        return localMovie?.let { m ->
            MetaDetail(
                id = metaId, kind = "movie", name = m.displayTitle,
                poster = m.poster, background = null, logo = null, description = m.description,
                releaseInfo = m.year?.toString(), year = m.year, runtime = null, imdbRating = null,
                genres = emptyList(), cast = emptyList(), directors = emptyList(),
                videos = emptyList(), defaultVideoId = m.videoId,
                inLibrary = false, watched = false,
                resumeVideoId = null, resumePositionMs = 0,
            )
        }
    }

    val seenIds = HashSet<String>()
    val seenSE = HashSet<Pair<Int, Int>>()
    val merged = ArrayList<Video>()

    fun addVideo(video: Video) {
        if (!seenIds.add(video.id)) return
        val s = video.season
        val e = video.episode
        if (s != null && e != null && e > 0 && !seenSE.add(s to e)) return
        merged += video
    }

    // Priority order: finished offline library > queued downloads > scanned local files.
    finishedShow?.seasons?.flatMap { it.episodes }?.forEach { e ->
        addVideo(
            Video(
                id = e.videoId,
                title = e.title,
                season = e.season,
                episode = e.episode,
                released = null,
                overview = e.overview,
                thumbnail = e.thumbnailPath,
                watched = e.watched,
                progress = if (e.durationMs > 0 && !e.watched) (e.positionMs.toFloat() / e.durationMs).coerceIn(0f, 1f) else 0f,
            ),
        )
    }

    queued.forEachIndexed { idx, item ->
        val se = parseSeasonEpisode(item.subtitle)
        val season = se?.first
        val episode = se?.second ?: (idx + 1)
        addVideo(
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
            ),
        )
    }

    localShow?.episodes?.forEach { e ->
        addVideo(
            Video(
                id = e.videoId,
                title = e.displayTitle.takeIf { it.isNotBlank() } ?: e.fileName.substringBeforeLast('.'),
                season = e.parsed.season ?: 1,
                episode = e.parsed.episode ?: 0,
                released = null,
                overview = e.description,
                thumbnail = e.poster ?: localShow.poster,
                watched = false,
                progress = 0f,
            ),
        )
    }

    val videos = merged.sortedWith(compareBy({ it.season == 0 }, { it.season ?: Int.MAX_VALUE }, { it.episode ?: Int.MAX_VALUE }, { it.id }))
    val firstQueued = queued.firstOrNull()
    val name = finishedShow?.name ?: localShow?.name ?: firstQueued?.title?.ifBlank { metaId } ?: metaId
    val kind = finishedShow?.kind ?: firstQueued?.kind?.takeIf { it.equals("series", ignoreCase = true) || it.equals("anime", ignoreCase = true) } ?: "series"
    val poster = finishedShow?.posterPath ?: localShow?.poster ?: firstQueued?.poster
    val description = finishedShow?.description ?: localShow?.description
    val year = finishedShow?.year ?: localShow?.year
    return MetaDetail(
        id = finishedShow?.metaId ?: metaId,
        kind = kind,
        name = name,
        poster = poster,
        background = null,
        logo = null,
        description = description,
        releaseInfo = year?.toString(),
        year = year,
        runtime = null,
        imdbRating = null,
        genres = emptyList(),
        cast = emptyList(),
        directors = emptyList(),
        videos = videos,
        defaultVideoId = null,
        inLibrary = false,
        watched = videos.isNotEmpty() && videos.all { it.watched },
        resumeVideoId = null,
        resumePositionMs = 0,
    )
}

private val QUEUED_SE_PATTERNS = listOf(
    Regex("""\bS(\d{1,4})\s*E(\d{1,5})\b""", RegexOption.IGNORE_CASE),
    Regex("""\bSeason\s+(\d{1,4})\b.*?\bEpisode\s+(\d{1,5})\b""", RegexOption.IGNORE_CASE),
    Regex("""\b(0\d|[1-9]\d?)x(\d{1,5})\b""", RegexOption.IGNORE_CASE),
)

internal fun parseSeasonEpisode(subtitle: String): Pair<Int, Int>? {
    if (subtitle.isBlank()) return null
    for (regex in QUEUED_SE_PATTERNS) {
        val m = regex.find(subtitle) ?: continue
        val s = m.groupValues.getOrNull(1)?.toIntOrNull() ?: continue
        val e = m.groupValues.getOrNull(2)?.toIntOrNull() ?: continue
        return s to e
    }
    return null
}
