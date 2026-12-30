package io.github.sudiptasn.streamshelf.ui.addons

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Incoming raw magnet URI or `.torrent` file handed from Android intent or manual paste. */
sealed class IncomingTorrent {
    data class Magnet(val uri: String) : IncomingTorrent()
    class TorrentFile(val displayName: String, val bytes: ByteArray) : IncomingTorrent()
}

/**
 * What the app was asked to open from outside, or from deep inside a screen, until [AddonHost]
 * (or the screen it is for) takes it. Process-wide: a `stremio://` link, `magnet:` URI, or
 * `.torrent` file can start the app, long before the UI and the core are there.
 *
 * Links are never logged: an addon's address can hold the user's keys.
 */
object AppLinks {
    private val _pending = MutableStateFlow<String?>(null)

    /** A `stremio://` link that the browser (or another app) handed over. The newest one wins. */
    val pending: StateFlow<String?> = _pending.asStateFlow()

    private val _pendingTorrent = MutableStateFlow<IncomingTorrent?>(null)

    /** A `magnet:` link or `.torrent` file handed over from outside (or pasted in-app). */
    val pendingTorrent: StateFlow<IncomingTorrent?> = _pendingTorrent.asStateFlow()

    /** Words to look for: taken by the search screen. */
    val search = MutableStateFlow<String?>(null)

    /** A video whose list of streams is to be opened: taken by its title's page. */
    val video = MutableStateFlow<LinkedVideo?>(null)

    /** The list of addons is to be opened, with this filter chosen. */
    val browse = MutableStateFlow<BrowseRequest?>(null)

    /** Android: the link activity; iOS: the app delegate. Any thread. Nothing is installed by this. */
    fun open(link: String) {
        _pending.value = link
    }

    fun taken(link: String) {
        _pending.compareAndSet(link, null)
    }

    fun openMagnet(uri: String) {
        _pendingTorrent.value = IncomingTorrent.Magnet(uri)
    }

    fun openTorrentFile(displayName: String, bytes: ByteArray) {
        _pendingTorrent.value = IncomingTorrent.TorrentFile(displayName, bytes)
    }

    fun clearTorrent() {
        _pendingTorrent.value = null
    }

    /** Opens the list of addons, from any screen. */
    fun browseAddons(provides: Provides? = null) {
        browse.value = BrowseRequest(provides)
    }
}

/** [streams] false: only its season is shown (an episode that is not out yet). */
data class LinkedVideo(val metaId: String, val videoId: String, val streams: Boolean = true)

class BrowseRequest(val provides: Provides?)
