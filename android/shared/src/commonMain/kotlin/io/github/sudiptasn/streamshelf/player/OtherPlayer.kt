package io.github.sudiptasn.streamshelf.player

import io.github.sudiptasn.streamshelf.Offered
import io.github.sudiptasn.streamshelf.bridge.PlaybackEvent
import io.github.sudiptasn.streamshelf.bridge.ProgressReport
import io.github.sudiptasn.streamshelf.bridge.StreamItem
import io.github.sudiptasn.streamshelf.bridge.StreamSource
import io.github.sudiptasn.streamshelf.core.CoreProvider
import io.github.sudiptasn.streamshelf.core.ioDispatcher
import io.github.sudiptasn.streamshelf.live.Kinds
import io.github.sudiptasn.streamshelf.platform.IncognitoState
import io.github.sudiptasn.streamshelf.platform.Platform
import io.github.sudiptasn.streamshelf.platform.isDownloadedFile
import io.github.sudiptasn.streamshelf.torrents.Torrents
import io.github.sudiptasn.streamshelf.torrents.isTorrentAddress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Playing a video in another app (VLC, MX Player, mpv, ...) instead of the app's own player. */
object OtherPlayer {
    private const val META_MS = 5_000L

    private val label: String? get() = Platform.current.otherPlayerLabel?.takeIf { Offered.otherPlayers }

    /** What the menu of [stream]'s row says ("Open in another app"), or null: not offered. */
    fun labelFor(stream: StreamItem): String? =
        label?.takeIf { canGoOutside(stream, fetchedHere = Torrents.gate.fetches(stream)) }

    /** The same for a downloaded file. */
    fun labelForFile(): String? = Platform.current.otherPlayerLabel?.takeIf { Platform.current.otherPlayerTakesFiles }

    /** The same for what the player plays now. */
    fun labelFor(request: PlayRequest): String? = when {
        request.unresolved || isTorrentAddress(request.url) || isLoopbackStagingUrl(request.url) -> null
        isDownloadedFile(request.url) -> labelForFile()
        else -> label
    }

    /** Opens it at [startMs], or where it was left. Returns what went wrong, in words, or null. */
    suspend fun open(request: PlayRequest, startMs: Long? = null): String? {
        // An address on this device that lives only as long as the app's own player asks for it.
        if (isTorrentAddress(request.url) || isLoopbackStagingUrl(request.url)) return "This video can only be played here"
        val core = CoreProvider.await()
        val from = startMs ?: if (IncognitoState.isEnabled()) 0L else withContext(ioDispatcher) {
            core.resumePosition(request.metaId, request.videoId)
        }
        return Platform.current.playElsewhere(request, from)
    }

    /** The other app is closed and said where it stopped: kept as if it had been played here. */
    suspend fun stopped(request: PlayRequest, stop: OutsideStop) {
        if (io.github.sudiptasn.streamshelf.platform.IncognitoState.isEnabled()) return
        val core = CoreProvider.await()
        try {
            // The core marks an episode in the title's list of videos, and finds the next one there.
            withTimeoutOrNull(META_MS) { core.meta(request.kind, request.metaId) }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
        }
        core.reportProgress(outsideReport(request, stop, PlaybackEvent.STARTED))
        core.reportProgress(outsideReport(request, stop, if (stop.ended) PlaybackEvent.ENDED else PlaybackEvent.STOPPED))
        // It did play: this is the video's stream now, for Resume.
        request.stream?.let(core::rememberStream)
    }
}

private val LOOPBACK_STAGING_URL = Regex("""^https?://(?:127\.0\.0\.1|localhost|\[::1])(?::\d+)?/staging/.*""", RegexOption.IGNORE_CASE)

/** Localhost HTTP staging URLs created for streaming downloaded/in-progress files inside this app. */
internal fun isLoopbackStagingUrl(url: String): Boolean = LOOPBACK_STAGING_URL.matches(url)

/** A link can be handed over; not a torrent the app fetches itself, nor a page. */
internal fun canGoOutside(stream: StreamItem, fetchedHere: Boolean): Boolean =
    stream.playable && !fetchedHere && (stream.source is StreamSource.Url || stream.source is StreamSource.Torrent)

/** Where another player says it stopped. [durationMs] 0: it did not say. */
data class OutsideStop(val positionMs: Long, val durationMs: Long, val ended: Boolean)

/**
 * Whether there is a place to come back to in a title of type [kind]: not in a channel, which
 * other players also give a position. They name no length then, or that of what can be wound back.
 */
fun hasPlace(kind: String, stop: OutsideStop, seenLive: Boolean): Boolean =
    !seenLive && !Kinds.isOnAir(kind) && (stop.durationMs > 0 || stop.ended || Kinds.isFilm(kind))

/**
 * What another player's answer means. Null: nothing is changed (it said nothing, or was closed
 * before it played; a place that is saved stays).
 */
fun outsideStop(positionMs: Long?, durationMs: Long?, saysEnded: Boolean): OutsideStop? {
    val duration = (durationMs ?: 0).coerceAtLeast(0)
    val position = (positionMs ?: 0).coerceAtLeast(0)
    return when {
        saysEnded -> OutsideStop(duration, duration, ended = true)
        position == 0L -> null
        duration > 0 && position >= duration - endTolerance(duration) -> OutsideStop(duration, duration, ended = true)
        else -> OutsideStop(position, duration, ended = false)
    }
}

internal fun outsideReport(request: PlayRequest, stop: OutsideStop, event: PlaybackEvent) = ProgressReport(
    kind = request.kind, metaId = request.metaId, videoId = request.videoId,
    name = request.title, poster = request.poster, season = request.season, episode = request.episode,
    positionMs = stop.positionMs, durationMs = stop.durationMs, event = event,
)
