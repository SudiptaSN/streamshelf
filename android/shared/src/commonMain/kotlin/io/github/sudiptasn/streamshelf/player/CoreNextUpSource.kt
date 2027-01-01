package io.github.sudiptasn.streamshelf.player

import io.github.sudiptasn.streamshelf.bridge.CoreEvent
import io.github.sudiptasn.streamshelf.bridge.CoreException
import io.github.sudiptasn.streamshelf.bridge.DownloadState
import io.github.sudiptasn.streamshelf.bridge.PlayableStream
import io.github.sudiptasn.streamshelf.bridge.StreamItem
import io.github.sudiptasn.streamshelf.bridge.Video
import io.github.sudiptasn.streamshelf.core.CoreProvider
import io.github.sudiptasn.streamshelf.core.ioDispatcher
import io.github.sudiptasn.streamshelf.core.newRequestId
import io.github.sudiptasn.streamshelf.local.LocalLibraryRegistry
import io.github.sudiptasn.streamshelf.platform.Platform
import io.github.sudiptasn.streamshelf.torrents.Torrents
import io.github.sudiptasn.streamshelf.torrents.releaseTorrent
import io.github.sudiptasn.streamshelf.ui.detail.TitleCache
import io.github.sudiptasn.streamshelf.ui.detail.savedDetailOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** [NextUpSource] of the app: the core, the title's page as it was loaded last, and the connection. */
object CoreNextUpSource : NextUpSource {
    override suspend fun episodes(kind: String, metaId: String, title: String): EpisodeList? {
        val isLocalOnlyId = metaId.isBlank() || metaId.startsWith("local:")
        if (!isLocalOnlyId) {
            // Most often the title's page was just open.
            TitleCache.details(kind, metaId)?.let { return EpisodeList(it.videos) }
            val core = CoreProvider.await()
            try {
                return EpisodeList(core.meta(kind, metaId).videos)
            } catch (e: CancellationException) {
                throw e
            } catch (e: CoreException) {
                // No connection: the downloaded episodes are still known.
            }
        }
        val core = CoreProvider.await()
        val offlineVideos = if (metaId.isBlank()) emptyList() else withContext(ioDispatcher) {
            savedDetailOf(core.offlineLibrary(), metaId)?.videos.orEmpty()
        }
        val localShows = LocalLibraryRegistry.current.shows
        val localGroup = localShows.firstOrNull { show ->
            (metaId.isNotBlank() && (show.metaId == metaId || show.key == metaId)) ||
                (title.isNotBlank() && show.metaId == null && show.name.equals(title, ignoreCase = true))
        }
        val localVideos = localGroup?.episodes.orEmpty().map { ep ->
            Video(
                id = ep.videoId,
                title = ep.displayTitle.takeIf { it.isNotBlank() } ?: ep.fileName.substringBeforeLast('.'),
                season = ep.parsed.season,
                episode = ep.parsed.episode,
                released = null,
                overview = ep.description,
                thumbnail = ep.poster ?: localGroup?.poster,
                watched = false,
                progress = 0f,
            )
        }
        val merged = (offlineVideos + localVideos)
            .distinctBy { if (it.season != null && it.episode != null) "s${it.season}e${it.episode}" else it.id }
            .sortedWith(compareBy({ it.season ?: Int.MAX_VALUE }, { it.episode ?: Int.MAX_VALUE }, { it.id }))
        return merged.takeIf { it.isNotEmpty() }?.let { EpisodeList(it, complete = false) }
    }

    /** The core leaves out downloads whose file is gone. */
    override suspend fun download(metaId: String, videoId: String): String? = withContext(ioDispatcher) {
        CoreProvider.get().downloadBadges(metaId).firstOrNull { it.videoId == videoId && it.state == DownloadState.COMPLETED }?.filePath
    }

    /** Checks both app downloads and scanned local library folders for a playable local file. */
    override suspend fun localFile(metaId: String, videoId: String, kind: String, title: String, season: Int?, episode: Int?): String? {
        download(metaId, videoId)?.let { return it }
        return LocalLibraryRegistry.current.findMatch(
            metaId = metaId,
            title = title,
            isSeries = kind == "series" || season != null || episode != null,
            season = season,
            episode = episode,
        )?.uri
    }

    /** Collects streams across all addons in stream-list order for dynamic fallback (`#1 → #2 → #3`). */
    override suspend fun allStreams(kind: String, metaId: String, videoId: String): List<StreamItem> {
        val core = CoreProvider.await()
        val id = newRequestId()
        val groups = linkedMapOf<String, List<StreamItem>>()
        var finished = false
        try {
            withTimeoutOrNull(ALL_STREAMS_LIMIT_MS) {
                core.events
                    .onSubscription { withContext(ioDispatcher) { core.requestStreams(id, kind, metaId, videoId) } }
                    .collect { event ->
                        when {
                            event is CoreEvent.StreamsLoaded && event.requestId == id -> {
                                if (event.group.streams.isNotEmpty()) {
                                    groups[event.group.addonUrl] = event.group.streams
                                }
                            }
                            event is CoreEvent.StreamsFinished && event.requestId == id -> {
                                finished = true
                                throw StreamDone
                            }
                        }
                    }
            }
        } catch (_: StreamDone) {
            // Completed cleanly
        } finally {
            if (!finished) CoroutineScope(ioDispatcher).launch { runCatching { core.cancelStreams(id) } }
        }
        return groups.values.flatten()
    }

    override suspend fun lastStream(metaId: String, videoId: String): StreamItem? =
        withContext(ioDispatcher) { CoreProvider.get().lastStream(metaId, videoId) }

    /** The core asks all addons; this waits for the one, then the others need not go on. */
    override suspend fun streams(addonUrl: String, kind: String, metaId: String, videoId: String): List<StreamItem> {
        val core = CoreProvider.await()
        val id = newRequestId()
        var finished = false
        try {
            val event = withTimeoutOrNull(LIMIT_MS) {
                core.events
                    .onSubscription { withContext(ioDispatcher) { core.requestStreams(id, kind, metaId, videoId) } }
                    .first { (it is CoreEvent.StreamsLoaded && it.requestId == id && it.group.addonUrl == addonUrl) || (it is CoreEvent.StreamsFinished && it.requestId == id) }
            } ?: throw CoreException.Network("The addon did not answer.")
            // Finished without a word from it: the addon was removed.
            finished = event is CoreEvent.StreamsFinished
            val group = (event as? CoreEvent.StreamsLoaded)?.group ?: return emptyList()
            group.error?.let { throw CoreException.Network(it) }
            return group.streams
        } finally {
            if (!finished) CoroutineScope(ioDispatcher).launch { runCatching { core.cancelStreams(id) } }
        }
    }

    override suspend fun resolve(stream: StreamItem): PlayableStream = CoreProvider.await().resolveStream(stream)

    /** A torrent the app fetches itself: the core stops fetching it. */
    override fun giveBack(url: String) = releaseTorrent(url)

    /** As before every torrent that is watched ([io.github.sudiptasn.streamshelf.torrents.TorrentGate.before]). */
    override fun asksFirst(stream: StreamItem): Boolean = Torrents.gate.waitsForWifi(stream)

    override fun isOnline(): Boolean = Platform.current.isOnline()

    override fun prefetchSubtitles(kind: String, videoId: String) = AddonSubtitles.prefetch(kind, videoId)

    /** The core gives an addon less than this; it only guards against an event that got lost. */
    private const val LIMIT_MS = 60_000L
    private const val ALL_STREAMS_LIMIT_MS = 14_000L
}

private object StreamDone : CancellationException()
