package io.github.sudiptasn.streamshelf.ui

import kotlin.concurrent.Volatile
import io.github.sudiptasn.streamshelf.platform.monotonicMillis
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.sudiptasn.streamshelf.bridge.CoreEvent
import io.github.sudiptasn.streamshelf.bridge.DiscoverQuery
import io.github.sudiptasn.streamshelf.bridge.DownloadItem
import io.github.sudiptasn.streamshelf.bridge.DownloadState
import io.github.sudiptasn.streamshelf.bridge.LibraryItem
import io.github.sudiptasn.streamshelf.bridge.MetaDetail
import io.github.sudiptasn.streamshelf.bridge.MetaSnapshot
import io.github.sudiptasn.streamshelf.bridge.OfflineLibrary
import io.github.sudiptasn.streamshelf.bridge.StorageStats
import io.github.sudiptasn.streamshelf.bridge.StreamItem
import io.github.sudiptasn.streamshelf.bridge.StreamSource
import io.github.sudiptasn.streamshelf.bridge.User
import io.github.sudiptasn.streamshelf.bridge.Video
import io.github.sudiptasn.streamshelf.local.LocalLibraryPrefs
import io.github.sudiptasn.streamshelf.local.LocalLibraryRegistry
import io.github.sudiptasn.streamshelf.local.LocalLibraryScanner
import io.github.sudiptasn.streamshelf.local.LocalLibraryState
import io.github.sudiptasn.streamshelf.local.LocalLibraryStore
import io.github.sudiptasn.streamshelf.local.LocalMediaParser
import io.github.sudiptasn.streamshelf.local.LocalOrganizer
import io.github.sudiptasn.streamshelf.local.MovieCollections
import io.github.sudiptasn.streamshelf.local.OrganizePlan
import io.github.sudiptasn.streamshelf.local.OrganizeResult
import io.github.sudiptasn.streamshelf.platform.CinemetaMatch
import io.github.sudiptasn.streamshelf.platform.CollectionMovie
import io.github.sudiptasn.streamshelf.ui.detail.CollectionContext
import io.github.sudiptasn.streamshelf.ui.detail.isReleased
import kotlin.time.Clock
import io.github.sudiptasn.streamshelf.torrents.TorrentPrefs
import io.github.sudiptasn.streamshelf.torrents.TorrentPrefsStore
import io.github.sudiptasn.streamshelf.torrents.TrackerSync
import io.github.sudiptasn.streamshelf.ui.streams.isSeasonPack
import io.github.sudiptasn.streamshelf.ui.streams.torrentHashOf
import io.github.sudiptasn.streamshelf.ui.streams.uploaderOf
import io.github.sudiptasn.streamshelf.core.CoreProvider
import io.github.sudiptasn.streamshelf.core.StreamCore
import io.github.sudiptasn.streamshelf.core.userMessage
import io.github.sudiptasn.streamshelf.platform.DownloadFolder
import io.github.sudiptasn.streamshelf.platform.IncognitoState
import io.github.sudiptasn.streamshelf.platform.Platform
import io.github.sudiptasn.streamshelf.player.OtherPlayer
import io.github.sudiptasn.streamshelf.player.PlayRequest
import io.github.sudiptasn.streamshelf.player.PlayerLauncher
import io.github.sudiptasn.streamshelf.torrents.isTorrentAddress
import io.github.sudiptasn.streamshelf.torrents.releaseTorrent
import io.github.sudiptasn.streamshelf.ui.downloads.Press
import io.github.sudiptasn.streamshelf.ui.downloads.Presses
import io.github.sudiptasn.streamshelf.ui.downloads.fileNameOf
import io.github.sudiptasn.streamshelf.ui.downloads.pruneLocalLibrary
import io.github.sudiptasn.streamshelf.ui.common.episodeCode
import io.github.sudiptasn.streamshelf.ui.streams.SmartPrefs
import io.github.sudiptasn.streamshelf.ui.streams.SmartPrefsStore
import io.github.sudiptasn.streamshelf.ui.streams.describePick
import io.github.sudiptasn.streamshelf.ui.streams.factsOf
import io.github.sudiptasn.streamshelf.ui.streams.gatherStreams
import io.github.sudiptasn.streamshelf.ui.streams.isAcceptable
import io.github.sudiptasn.streamshelf.ui.streams.pickStreams
import io.github.sudiptasn.streamshelf.ui.streams.whyNothingFits
import io.github.sudiptasn.streamshelf.torrents.Torrents
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import io.github.sudiptasn.streamshelf.core.ioDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

data class OfflineFile(val downloadId: String, val filePath: String)

data class SnackbarNotice(
    val message: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
)

fun offlineKey(metaId: String, videoId: String) = "$metaId|$videoId"

/**
 * Activity-wide state every screen shares: the download queue, the offline library, storage,
 * the account, connectivity, and one-line messages for the snackbar.
 */
class AppViewModel : ViewModel() {

    private val _downloads = MutableStateFlow<List<DownloadItem>>(emptyList())
    val downloads: StateFlow<List<DownloadItem>> = _downloads

    private val _offline = MutableStateFlow<OfflineLibrary?>(null)
    val offline: StateFlow<OfflineLibrary?> = _offline

    /** "metaId|videoId" -> the finished download, for badges and offline playback. */
    private val _offlineFiles = MutableStateFlow<Map<String, OfflineFile>>(emptyMap())
    val offlineFiles: StateFlow<Map<String, OfflineFile>> = _offlineFiles

    private val _storage = MutableStateFlow<StorageStats?>(null)
    val storage: StateFlow<StorageStats?> = _storage

    private val _user = MutableStateFlow<User?>(null)
    val user: StateFlow<User?> = _user

    /** False until the core has said who is signed in. */
    private val _userKnown = MutableStateFlow(false)
    val userKnown: StateFlow<Boolean> = _userKnown

    private val appPrefs = Platform.current.settings("app")

    /** Native Stremio account profiles, PIN locking, and switching. */
    val profiles = io.github.sudiptasn.streamshelf.ui.account.Profiles(viewModelScope, appPrefs)

    /** The app is new here and nobody is signed in: it opens on the welcome page. Null: not known yet. */
    private val _firstStart = MutableStateFlow(if (appPrefs.getBoolean(WELCOMED, false)) false else null)
    val firstStart: StateFlow<Boolean?> = _firstStart

    /** The welcome page is done: signed in, or going on as a guest. It does not come again. */
    fun welcomed() {
        appPrefs.putBoolean(WELCOMED, true)
        _firstStart.value = false
    }

    private val _online = MutableStateFlow(Platform.current.isOnline())
    val online: StateFlow<Boolean> = _online

    private val _coreError = MutableStateFlow<String?>(null)
    val coreError: StateFlow<String?> = _coreError

    private val _isFake = MutableStateFlow(false)
    val isFake: StateFlow<Boolean> = _isFake

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages

    private val _notices = MutableSharedFlow<SnackbarNotice>(extraBufferCapacity = 8)
    val notices: SharedFlow<SnackbarNotice> = _notices

    /**
     * Download id -> `DownloadItem.streamKey`, of every download seen in the queue since the app
     * started. A finished download leaves the queue; this keeps telling which stream row it
     * came from (`DownloadBadge.streamKey` does that across restarts, once it is stored).
     */
    private val _streamKeys = MutableStateFlow<Map<String, String>>(emptyMap())
    val streamKeys: StateFlow<Map<String, String>> = _streamKeys

    /** Set by "See all" on a Home row; the Discover screen takes it once. */
    val pendingDiscover = MutableStateFlow<DiscoverQuery?>(null)

    private val _tabReselected = MutableSharedFlow<String>(extraBufferCapacity = 1)
    /** The route of a tab that was tapped while it is the one shown: its screen goes back to its top. */
    val tabReselected: SharedFlow<String> = _tabReselected

    fun tabReselected(route: String) {
        _tabReselected.tryEmit(route)
    }

    /** The account was pulled once since the app started (or a pull is running). */
    private var synced = false
    private val syncMutex = Mutex()
    private var syncJob: Job? = null
    private var lastOpenProfileId: String? = null
    private var pendingScan = false
    private var pendingScanQuiet = true
    /** The offline library changed: read at once, and when it changes many times in a row (videos on the move) not each time. */
    private val libraryChanges = Channel<Unit>(Channel.CONFLATED)
    private var storageJob: Job? = null
    @Volatile
    private var storageAt = 0L

    private val torrentStore = TorrentPrefsStore(Platform.current.settings(TorrentPrefsStore.NAME))
    private val _torrentPrefs = MutableStateFlow(torrentStore.load())
    val torrentPrefs: StateFlow<TorrentPrefs> = _torrentPrefs

    private val _syncingTrackers = MutableStateFlow(false)
    val syncingTrackers: StateFlow<Boolean> = _syncingTrackers

    private val localStore = LocalLibraryStore(Platform.current.settings(LocalLibraryStore.NAME))
    private val _localLibrary = MutableStateFlow(LocalLibraryState(prefs = localStore.loadPrefs()))
    val localLibrary: StateFlow<LocalLibraryState> = _localLibrary

    init {
        viewModelScope.launch {
            val core = try {
                CoreProvider.await()
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                _coreError.value = t.userMessage()
                profiles.unknown()
                // The app says so, not the welcome page.
                if (_firstStart.value == null) _firstStart.value = false
                return@launch
            }
            _isFake.value = core.isFake
            withContext(ioDispatcher) { core.setIncognito(IncognitoState.isEnabled()) }
            launch {
                IncognitoState.enabled.collect { enabled ->
                    withContext(ioDispatcher) { runCatching { core.setIncognito(enabled) } }
                }
            }
            launch {
                for (change in libraryChanges) {
                    reloadOffline(core)
                    delay(LIBRARY_EVERY_MS)
                }
            }
            core.events
                .onSubscription {
                    reloadAll(core)
                    syncAtStart()
                }
                .collect { event ->
                    when (event) {
                        is CoreEvent.DownloadsChanged -> {
                            setDownloads(event.items)
                            if (event.items.any { it.state == DownloadState.DOWNLOADING }) reloadStorageSoon(core)
                        }
                        is CoreEvent.OfflineLibraryChanged -> libraryChanges.trySend(Unit)
                        is CoreEvent.ProfilesChanged -> {
                            val previousProfile = lastOpenProfileId
                            profiles.read(core)
                            val nextProfile = profiles.state.value.open?.id
                            lastOpenProfileId = nextProfile
                            if (previousProfile != null && nextProfile != null && previousProfile != nextProfile) {
                                io.github.sudiptasn.streamshelf.ui.detail.TitleCache.clear()
                            }
                            if (!profiles.locked.value) {
                                withContext(ioDispatcher) { setDownloads(core.downloads()) }
                                libraryChanges.trySend(Unit)
                                syncAtStart()
                            }
                        }
                        is CoreEvent.AccountChanged -> {
                            val previous = _user.value?.id
                            _user.value = event.user
                            io.github.sudiptasn.streamshelf.ui.detail.TitleCache.clear()
                            profiles.read(core)
                            if (previous != event.user?.id) {
                                synced = false
                                withContext(ioDispatcher) { setDownloads(core.downloads()) }
                                libraryChanges.trySend(Unit)
                                syncAtStart()
                            }
                        }
                        is CoreEvent.AddonsChanged -> {
                            io.github.sudiptasn.streamshelf.ui.detail.TitleCache.clear()
                        }
                        else -> Unit
                    }
                }
        }
        viewModelScope.launch {
            Platform.current.observeOnline().catch { }.collect {
                _online.value = it
                if (it) {
                    // Reconnected: pull remote changes and push any offline progress/watched marks.
                    syncAtStart()
                    maybeAutoSyncTrackers()
                } else {
                    // Reset so coming back online triggers a full sync even if the app started online.
                    synced = false
                }
            }
        }
        maybeAutoSyncTrackers()
        if (_localLibrary.value.prefs.autoScan && _localLibrary.value.prefs.folders.isNotEmpty()) {
            scanLocalLibrary()
        }
    }

    private val lastDownloadStates = HashMap<String, DownloadState>()

    private fun setDownloads(items: List<DownloadItem>) {
        // Log meaningful state transitions without spamming progress ticks.
        val present = HashSet<String>(items.size)
        for (item in items) {
            present += item.id
            val prev = lastDownloadStates.put(item.id, item.state)
            if (prev != item.state) {
                val label = listOf(item.title, item.subtitle).filter { it.isNotBlank() }.joinToString(" ").ifBlank { item.metaId }
                val tag = when (item.state) {
                    DownloadState.QUEUED -> if (prev == null) "QUEUE" else "RETRY"
                    DownloadState.PREPARING -> "PREP"
                    DownloadState.DOWNLOADING -> "START"
                    DownloadState.PAUSED -> "PAUSE"
                    DownloadState.FAILED -> "FAIL"
                    DownloadState.COMPLETED -> "DONE"
                }
                val detail = item.error?.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()
                if (prev != null || item.state != DownloadState.DOWNLOADING) {
                    io.github.sudiptasn.streamshelf.ui.downloads.DownloadLog.record(tag, "$label$detail")
                }
            }
        }
        lastDownloadStates.keys.retainAll(present)
        _downloads.value = items
        presses.seen(items)
        val known = _streamKeys.value
        if (items.any { it.streamKey.isNotEmpty() && known[it.id] != it.streamKey }) {
            _streamKeys.update { old -> old + items.filter { it.streamKey.isNotEmpty() }.associate { it.id to it.streamKey } }
        }
    }

    /**
     * Addons, library and watch progress changed on another device are pulled once per app
     * start, as soon as there is a connection and an account. Silent: a failure only means the
     * app shows what it had (pull-to-refresh on Home and Library asks again, with a message).
     */
    private fun syncAtStart() {
        if (synced || !_online.value || _user.value == null || profiles.locked.value || syncJob?.isActive == true) return
        synced = true
        syncJob = viewModelScope.launch {
            try {
                syncMutex.withLock {
                    val core = CoreProvider.await()
                    withContext(ioDispatcher) { core.setOnline(true) }
                    core.sync()
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                // Tried again when the connection comes back.
                synced = false
            }
        }
    }

    private suspend fun reloadAll(core: StreamCore) {
        try {
            withContext(ioDispatcher) {
                _user.value = core.user()
                setDownloads(core.downloads())
            }
            profiles.read(core)
            lastOpenProfileId = profiles.state.value.open?.id
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
        }
        _userKnown.value = true
        // Somebody who was signed in before there was a welcome page does not get to see it.
        if (_firstStart.value == null) if (_user.value != null) welcomed() else _firstStart.value = true
        syncAtStart()
        reloadOffline(core)
    }

    private suspend fun reloadOffline(core: StreamCore) {
        try {
            withContext(ioDispatcher) {
                val library = core.offlineLibrary()
                _offline.value = library
                _offlineFiles.value = buildMap {
                    library.shows.forEach { show ->
                        show.seasons.forEach { season ->
                            season.episodes.forEach { put(offlineKey(show.metaId, it.videoId), OfflineFile(it.downloadId, it.filePath)) }
                        }
                    }
                    library.movies.forEach { put(offlineKey(it.metaId, it.videoId), OfflineFile(it.downloadId, it.filePath)) }
                }
                val moved = _storage.value?.moving == true
                _storage.value = core.storageStats()
                // It goes on when the app is left, as a download does.
                if (!moved && _storage.value?.moving == true) ensureWork()
                storageAt = monotonicMillis()
            }
            runAutoDeleteWatched()
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            if (_offline.value == null) _offline.value = OfflineLibrary(emptyList(), emptyList())
        }
    }

    /**
     * While something downloads, the storage figures move without any library change: read them
     * again, but not more than every few seconds (the core walks the downloads folder for it).
     */
    private fun reloadStorageSoon(core: StreamCore) {
        // Only while a screen shows them (Downloads, Settings).
        if (_storage.subscriptionCount.value == 0 || storageJob?.isActive == true) return
        if (monotonicMillis() - storageAt < STORAGE_EVERY_MS) return
        storageJob = viewModelScope.launch {
            try {
                _storage.value = withContext(ioDispatcher) { core.storageStats() }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
            } finally {
                storageAt = monotonicMillis()
            }
        }
    }

    fun say(message: String) {
        _messages.tryEmit(message)
        _notices.tryEmit(SnackbarNotice(message))
    }

    fun sayWithUndo(message: String, undoLabel: String = "Undo", onUndo: () -> Unit) {
        _messages.tryEmit(message)
        _notices.tryEmit(SnackbarNotice(message = message, actionLabel = undoLabel, onAction = onUndo))
    }

    /** Runs a core call off the main thread; a failure becomes a snackbar message. */
    private fun act(after: (() -> Unit)? = null, block: suspend (StreamCore) -> Unit) {
        viewModelScope.launch {
            try {
                val core = CoreProvider.await()
                withContext(ioDispatcher) { block(core) }
                after?.invoke()
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                say(t.userMessage())
            }
        }
    }

    private fun ensureWork() = Platform.current.ensureDownloadsRunning()

    private val presses = Presses()
    private val pressing = Mutex()

    /** The button of a download: pauses it, lets it go on, or tries it again. Quick presses are carried out one after the other. */
    fun pressDownload(id: String) {
        val press = downloads.value.firstOrNull { it.id == id }?.let(presses::next) ?: return
        act(after = if (press == Press.Pause) null else ::ensureWork) { core ->
            try {
                pressing.withLock {
                    when (press) {
                        Press.Pause -> core.pauseDownload(id)
                        Press.Resume -> core.resumeDownload(id)
                        Press.Retry -> core.retryDownload(id)
                    }
                }
                // (Tried again and failed at once: the next press tries again too.)
                if (press == Press.Retry) withContext(Dispatchers.Main) { presses.forget(id) }
            } catch (t: Throwable) {
                withContext(NonCancellable + Dispatchers.Main) { presses.forget(id) }
                throw t
            }
        }
    }

    private val _cancelling = MutableStateFlow<DownloadItem?>(null)

    /** The download the user is asked about: is it to be cancelled? */
    val cancelling: StateFlow<DownloadItem?> = _cancelling

    fun askCancel(item: DownloadItem?) {
        _cancelling.value = item
    }

    fun pause(id: String) = act { it.pauseDownload(id) }
    fun resume(id: String) = act(after = ::ensureWork) { it.resumeDownload(id) }
    fun retry(id: String) = act(after = ::ensureWork) { it.retryDownload(id) }
    fun cancel(id: String) = act { it.cancelDownload(id) }
    fun pauseMany(ids: List<String>) {
        if (ids.isEmpty()) return
        act { core -> for (id in ids) core.pauseDownload(id) }
    }
    fun resumeOrRetryMany(items: List<DownloadItem>) {
        val work = items.filter { it.state == DownloadState.PAUSED || it.state == DownloadState.FAILED }
        if (work.isEmpty()) return
        act(after = ::ensureWork) { core ->
            for (item in work) {
                when (item.state) {
                    DownloadState.PAUSED -> core.resumeDownload(item.id)
                    DownloadState.FAILED -> core.retryDownload(item.id)
                    else -> Unit
                }
            }
        }
    }
    fun cancelMany(ids: List<String>) {
        if (ids.isEmpty()) return
        act { core -> for (id in ids) core.cancelDownload(id) }
    }
    fun pauseAll() = act { it.pauseAllDownloads() }
    fun resumeAll() = act(after = ::ensureWork) { it.resumeAllDownloads() }

    // A deleted download's "Download finished" notification goes too: it would open a file
    // that is no longer there. Also prune the in-memory LocalLibraryState immediately so
    // Unified Downloads never shows a stale "Local" row until a manual rescan.
    fun deleteOffline(ids: List<String>) {
        val idSet = ids.toSet()
        val library = _offline.value
        val paths = HashSet<String>()
        val movieMetaIds = HashSet<String>()
        val fileSizes = HashSet<Pair<String, Long>>()
        val epKeys = HashSet<String>()
        if (library != null) {
            for (show in library.shows) {
                for (season in show.seasons) {
                    for (ep in season.episodes) {
                        if (ep.downloadId in idSet) {
                            paths += ep.filePath
                            epKeys += "${show.metaId}:${ep.season}:${ep.episode}"
                            if (ep.sizeBytes > 0L) {
                                fileSizes += fileNameOf(ep.filePath) to ep.sizeBytes
                            }
                        }
                    }
                }
            }
            for (movie in library.movies) {
                if (movie.downloadId in idSet) {
                    paths += movie.filePath
                    movieMetaIds += movie.metaId
                    if (movie.sizeBytes > 0L) {
                        fileSizes += fileNameOf(movie.filePath) to movie.sizeBytes
                    }
                }
            }
        }
        act(after = {
            Platform.current.cancelFinishedNotifications(ids)
            _localLibrary.update { cur ->
                pruneLocalLibrary(cur, paths, movieMetaIds, fileSizes, epKeys)
                    .also { updated -> LocalLibraryRegistry.current = updated }
            }
            if (_localLibrary.value.prefs.folders.isNotEmpty()) {
                scanLocalLibrary(quiet = true)
            }
        }) { it.deleteOffline(ids) }
    }

    /** Plays an active or partially downloaded queue item without interrupting its download. */
    fun playActiveDownload(item: DownloadItem) {
        viewModelScope.launch {
            try {
                val core = CoreProvider.await()
                val isTorrentHint = item.sourceInfo?.startsWith("Torrent", ignoreCase = true) == true
                val probeTorrent = StreamItem(
                    id = item.id,
                    name = item.title,
                    description = item.fileName,
                    source = StreamSource.Torrent("", null, emptyList()),
                    filename = item.fileName,
                    sizeBytes = item.totalBytes,
                    headers = emptyMap(),
                    bingeGroup = null,
                    addonUrl = "",
                    addonName = "",
                    kind = item.kind,
                    metaId = item.metaId,
                    videoId = item.videoId,
                    playable = true,
                    downloadable = true,
                )
                if (isTorrentHint && !Torrents.gate.before(probeTorrent, watching = true)) return@launch
                val playable = withContext(ioDispatcher) { core.openDownload(item.id) }
                if (!isTorrentHint && isTorrentAddress(playable.url) && !Torrents.gate.before(probeTorrent, watching = true)) {
                    releaseTorrent(playable.url)
                    return@launch
                }
                val (season, episode) = parseActiveEpisode(item)
                PlayerLauncher.play(
                    PlayRequest(
                        url = playable.url,
                        headers = playable.headers,
                        title = item.title,
                        subtitle = item.subtitle.ifBlank { null },
                        kind = item.kind,
                        metaId = item.metaId,
                        videoId = item.videoId,
                        poster = item.poster,
                        season = season,
                        episode = episode,
                    ),
                )
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                say(t.userMessage())
            }
        }
    }

    /** A download's menu, "Open in another app". */
    fun openElsewhere(request: PlayRequest) {
        viewModelScope.launch {
            try {
                OtherPlayer.open(request)?.let(::say)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                say(t.userMessage())
            }
        }
    }

    /** Videos can be moved and deleted outside the app: asked when the list comes into view. */
    fun refreshLibrary() {
        viewModelScope.launch {
            try {
                CoreProvider.await().refreshLibrary()
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
            }
        }
    }

    /** Settings, "Folder": [change] says what went wrong, or null. */
    fun changeFolder(change: suspend (DownloadFolder) -> String?) {
        val folder = Platform.current.downloadFolder ?: return
        viewModelScope.launch {
            try {
                change(folder)?.let(::say)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                say(t.userMessage())
            }
        }
    }

    /** The downloads that are in other folders go to the one that is used now. */
    fun moveLibrary() = act { core ->
        val moved = core.moveLibrary()
        if (moved > 0) say(if (moved == 1) "1 video moved" else "$moved videos moved")
    }

    fun stopMoving() = act { it.stopMovingLibrary() }

    /** A download's menu, "Share". */
    fun shareVideo(request: PlayRequest) {
        Platform.current.shareVideo(request)?.let(::say)
    }

    fun deleteTitle(metaId: String) {
        val library = _offline.value
        val paths = HashSet<String>()
        val fileSizes = HashSet<Pair<String, Long>>()
        val epKeys = HashSet<String>()
        val ids = library?.let { lib ->
            lib.shows.filter { it.metaId == metaId }.flatMap { show ->
                show.seasons.flatMap { season ->
                    season.episodes.map { ep ->
                        paths += ep.filePath
                        epKeys += "${show.metaId}:${ep.season}:${ep.episode}"
                        if (ep.sizeBytes > 0L) {
                            fileSizes += fileNameOf(ep.filePath) to ep.sizeBytes
                        }
                        ep.downloadId
                    }
                }
            } + lib.movies.filter { it.metaId == metaId }.map { movie ->
                paths += movie.filePath
                if (movie.sizeBytes > 0L) {
                    fileSizes += fileNameOf(movie.filePath) to movie.sizeBytes
                }
                movie.downloadId
            }
        }.orEmpty()
        act(after = {
            Platform.current.cancelFinishedNotifications(ids)
            _localLibrary.update { cur ->
                pruneLocalLibrary(cur, paths, setOf(metaId), fileSizes, epKeys)
                    .also { updated -> LocalLibraryRegistry.current = updated }
            }
            if (_localLibrary.value.prefs.folders.isNotEmpty()) {
                scanLocalLibrary(quiet = true)
            }
        }) { it.deleteOfflineTitle(metaId) }
    }

    /**
     * "Remove" on a Continue watching poster: the title leaves the row on every device of the
     * account (Stremio's "Dismiss"); it stays in the library with its watched marks.
     */
    fun dismissContinueWatching(item: LibraryItem) =
        act(after = { say("${item.name} removed from Continue watching") }) { it.dismissContinueWatching(item.id) }

    /** Queues the stream the user picked. [onResult] gets null on success (or when the user said no to torrents), else the reason. */
    fun startDownload(stream: StreamItem, meta: MetaSnapshot, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            try {
                val core = CoreProvider.await()
                if (!Torrents.gate.before(stream, watching = false)) {
                    onResult(null)
                    return@launch
                }
                val finalMeta = withCollection(core, meta)
                val id = queue(core) { startDownload(stream, finalMeta) }
                onResult(null)
                saveSubtitles(core, id, stream, finalMeta)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                onResult(t.userMessage())
            }
        }
    }

    private suspend fun queue(core: StreamCore, start: suspend StreamCore.() -> String): String {
        val id = core.start()
        ensureWork()
        // The queue event may have been sent before this call returned.
        setDownloads(withContext(ioDispatcher) { core.downloads() })
        return id
    }

    /**
     * The subtitles that go with a download, in the language chosen in Settings. When there are
     * none the core asks once more at the end of the download; the file can have its own, too.
     */
    private suspend fun saveSubtitles(core: StreamCore, downloadId: String, stream: StreamItem, video: MetaSnapshot) {
        if (video.season != null && video.episode != null && video.metaId.startsWith("tt")) {
            viewModelScope.launch(ioDispatcher) {
                runCatching { io.github.sudiptasn.streamshelf.player.fetchEpisodeSegments(video.metaId, video.season, video.episode) }
            }
        }
        val languages = _smartPrefs.value.subtitleLanguageList()
        // No addon: the developer's test clip.
        if (languages.isEmpty() || stream.addonUrl.isEmpty()) return
        try {
            val saved = core.saveSubtitles(downloadId, languages)
            if (saved == 0) {
                val primary = _smartPrefs.value.subtitles
                val name = SmartPrefs.SUBTITLE_CHOICES.firstOrNull { it.first == primary }?.second ?: return
                say("No $name subtitles found for ${episodeCode(video.season, video.episode) ?: video.name}")
                io.github.sudiptasn.streamshelf.ui.downloads.DownloadLog.record("SUBS", "No $languages subtitles for ${video.name}")
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
        }
    }

    // ------------------------------------------------------------------------------------
    // Torrents, Speed Profile & Motrix-style Tracker Auto-Sync
    // ------------------------------------------------------------------------------------

    fun setTorrentPrefs(prefs: TorrentPrefs) {
        _torrentPrefs.value = prefs
        torrentStore.save(prefs)
        viewModelScope.launch(ioDispatcher) {
            runCatching {
                val core = CoreProvider.await()
                core.setTorrentOptions(prefs.options())
                core.setDownloadEngineOptions(prefs.engineOptions())
            }
        }
    }

    private fun maybeAutoSyncTrackers() {
        val p = _torrentPrefs.value
        if (!p.autoSyncTrackers || !p.injectCuratedTrackers || !_online.value || _syncingTrackers.value) return
        val age = Platform.current.nowMillis() - p.lastSyncedAtMs
        if (p.effectiveTrackers.isNotEmpty() && age in 0 until TrackerSync.SYNC_INTERVAL_MS) return
        syncTrackers(force = false)
    }

    fun syncTrackers(force: Boolean = true) {
        if (_syncingTrackers.value) return
        val p = _torrentPrefs.value
        if (!_online.value) {
            if (force) say("You are offline")
            return
        }
        _syncingTrackers.value = true
        viewModelScope.launch {
            try {
                val res = TrackerSync.sync(
                    selectedIds = p.selectedTrackerSourceIds,
                    customListUrls = p.customTrackerListUrls,
                    blacklist = p.blacklistedTrackers.toSet(),
                )
                res.onSuccess { list ->
                    val updated = _torrentPrefs.value.copy(
                        effectiveTrackers = list,
                        lastSyncedAtMs = Platform.current.nowMillis(),
                    )
                    setTorrentPrefs(updated)
                    if (force) say("Synced ${list.size} trackers")
                }.onFailure { err ->
                    if (force) say("Tracker sync failed: ${err.message ?: "unreachable"}")
                }
            } finally {
                _syncingTrackers.value = false
            }
        }
    }

    // ------------------------------------------------------------------------------------
    // Pre-downloaded / Local Media Library (read-only scanner + Cinemeta matching)
    // ------------------------------------------------------------------------------------

    fun setLocalPrefs(prefs: LocalLibraryPrefs) {
        localStore.savePrefs(prefs)
        _localLibrary.update { it.copy(prefs = prefs).also { s -> LocalLibraryRegistry.current = s } }
    }

    fun addLocalFolder(pathOrUri: String) {
        val clean = pathOrUri.trim()
        if (clean.isEmpty()) return
        val cur = _localLibrary.value.prefs
        if (clean in cur.folders) {
            scanLocalLibrary()
            return
        }
        val next = cur.copy(folders = cur.folders + clean)
        setLocalPrefs(next)
        scanLocalLibrary()
    }

    fun removeLocalFolder(pathOrUri: String) {
        val cur = _localLibrary.value.prefs
        setLocalPrefs(cur.copy(folders = cur.folders - pathOrUri))
        scanLocalLibrary()
    }

    fun scanLocalLibrary(quiet: Boolean = false) {
        if (_localLibrary.value.scanning) {
            pendingScan = true
            pendingScanQuiet = pendingScanQuiet && quiet
            return
        }
        val prefs = _localLibrary.value.prefs
        if (!quiet) _localLibrary.update { it.copy(scanning = true, lastError = null) }
        else _localLibrary.update { it.copy(scanning = true) }
        viewModelScope.launch {
            try {
                val scanned = LocalLibraryScanner.scanAll(prefs, localStore)
                LocalLibraryRegistry.current = scanned
                _localLibrary.value = scanned
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                _localLibrary.update { it.copy(scanning = false, lastError = if (quiet) it.lastError else t.userMessage()) }
            } finally {
                if (pendingScan) {
                    val followQuiet = pendingScanQuiet
                    pendingScan = false
                    pendingScanQuiet = true
                    scanLocalLibrary(quiet = followQuiet)
                }
            }
        }
    }

    // ------------------------------------------------------------------------------------
    // Smart categorize: preview + organize pre-downloaded local folders
    // ------------------------------------------------------------------------------------

    suspend fun previewSmartCategorize(addonUrls: List<String> = emptyList()): List<OrganizePlan> = withContext(ioDispatcher) {
        val prefs = _localLibrary.value.prefs
        val skipPacks = _smartPrefs.value.skipPacks
        val plans = ArrayList<OrganizePlan>()
        for (folder in prefs.folders) {
            val entries = runCatching { Platform.current.listLocalFolderEntries(folder) }.getOrDefault(emptyList())
            val metaByRel = HashMap<String, CinemetaMatch>()
            val colByTitle = HashMap<String, String>()
            for (e in entries) {
                if (e.isDir || e.name.startsWith(".") || !LocalMediaParser.isVideoFile(e.name)) continue
                val parsed = LocalMediaParser.parse(e.name, e.relativePath)
                val cacheKey = "${if (parsed.isSeries) "s" else "m"}:${parsed.title.lowercase()}:${parsed.year ?: 0}"
                val cached = localStore.getCachedMatch(cacheKey)
                if (cached != null) metaByRel[e.relativePath] = cached
                if (!parsed.isSeries && (cached == null || cached.kind != "series")) {
                    val title = cached?.name ?: parsed.title
                    val normTitle = MovieCollections.normalizeForMatch(title)
                    val colKey = cached?.id?.takeIf { it.startsWith("tt") }
                    if (colKey != null && localStore.hasCachedCollection(colKey)) {
                        localStore.getCachedCollection(colKey)?.let { colByTitle[normTitle] = it }
                    } else if (cached != null && addonUrls.isNotEmpty() && Platform.current.isOnline()) {
                        val found = runCatching {
                            Platform.current.fetchMovieCollection(cached.id, title, addonUrls, cached.year)?.name
                        }.getOrNull()
                        if (colKey != null && found != null) localStore.putCachedCollection(colKey, found)
                        if (!found.isNullOrBlank()) colByTitle[normTitle] = found
                    } else {
                        val detected = MovieCollections.detectSingle(title, cached?.year ?: parsed.year)
                        if (!detected.isNullOrBlank()) colByTitle[normTitle] = detected
                    }
                }
            }
            plans += LocalOrganizer.plan(folder, entries, metaByRel, colByTitle, skipPacks = skipPacks)
        }
        plans
    }

    suspend fun executeSmartCategorize(
        plans: List<OrganizePlan>,
        onProgress: (done: Int, total: Int) -> Unit,
    ): OrganizeResult = withContext(ioDispatcher) {
        val total = plans.sumOf { it.totalFilesToMove }
        var done = 0
        var moved = 0
        var failed = 0
        var skipped = plans.sumOf { it.totalSkipped }
        var firstError: String? = null

        for (plan in plans) {
            val movedItems = ArrayList<io.github.sudiptasn.streamshelf.local.OrganizeItem>()
            for (item in plan.items) {
                val videoErr = Platform.current.moveLocalFile(
                    root = plan.root,
                    sourceUri = item.videoMove.sourceUri,
                    sourceRel = item.videoMove.sourceRel,
                    targetRel = item.videoMove.targetRel,
                )
                done++
                if (videoErr == null) {
                    moved++
                    val movedSubs = ArrayList<io.github.sudiptasn.streamshelf.local.FileMove>()
                    for (sub in item.sidecarMoves) {
                        val subErr = Platform.current.moveLocalFile(
                            root = plan.root,
                            sourceUri = sub.sourceUri,
                            sourceRel = sub.sourceRel,
                            targetRel = sub.targetRel,
                        )
                        done++
                        if (subErr == null) {
                            moved++
                            movedSubs += sub
                        } else {
                            failed++
                            if (firstError == null) firstError = subErr
                        }
                        onProgress(done, total)
                    }
                    movedItems += item.copy(sidecarMoves = movedSubs)
                } else {
                    failed++
                    done += item.sidecarMoves.size
                    skipped += item.sidecarMoves.size
                    if (firstError == null) firstError = videoErr
                }
                onProgress(done, total)
            }
            if (movedItems.isNotEmpty()) {
                Platform.current.cleanupEmptyLocalDirs(plan.root, LocalOrganizer.sourceDirsDeepestFirst(movedItems))
            }
        }
        scanLocalLibrary()
        OrganizeResult(movedFiles = moved, skippedFiles = skipped, failedFiles = failed, firstError = firstError)
    }

    // ------------------------------------------------------------------------------------
    // Whole-season download: Season-pack first, then consistent highest-priority uploader
    // ------------------------------------------------------------------------------------

    private val _seasonBusy = MutableStateFlow<Set<String>>(emptySet())
    val seasonBusy: StateFlow<Set<String>> = _seasonBusy

    /** Deletes local (non-StreamShelf-managed) video files by URI/path and immediately prunes [localLibrary]. */
    fun deleteLocalFiles(uris: List<String>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val deleted = ArrayList<String>()
            var firstError: String? = null
            withContext(ioDispatcher) {
                for (uri in uris.distinct()) {
                    val (ok, err) = Platform.current.deleteLocalFile(uri)
                    if (ok) deleted += uri
                    else if (firstError == null) firstError = err
                }
            }
            if (deleted.isNotEmpty()) {
                val pathSet = deleted.toSet()
                _localLibrary.update { cur ->
                    pruneLocalLibrary(cur, paths = pathSet)
                        .also { updated -> LocalLibraryRegistry.current = updated }
                }
            }
            if (firstError != null) {
                val failed = uris.distinct().size - deleted.size
                say("Deleted ${deleted.size}, $failed failed: $firstError")
            }
        }
    }

    /**
     * Loads series [MetaDetail] for [OfflineShowScreen] using the same sources as [DetailScreen]:
     * in-memory [TitleCache], saved offline metadata, and online addons when available.
     * When [metaId] is null and [allowMatch] is true while online, performs a read-only Cinemeta
     * lookup by [fallbackName]/[fallbackYear].
     */
    suspend fun loadShowMeta(
        metaId: String?,
        fallbackName: String,
        fallbackYear: Int?,
        online: Boolean,
        allowMatch: Boolean,
        onUpdate: (MetaDetail) -> Unit,
    ) {
        var resolvedId = metaId?.takeIf { it.isNotBlank() }
        var fallbackMatch: CinemetaMatch? = null
        if (resolvedId == null && allowMatch && online && fallbackName.trim().length >= 2) {
            fallbackMatch = runCatching {
                Platform.current.matchCinemeta(fallbackName.trim(), isSeries = true, year = fallbackYear)
            }.getOrElse { if (it is CancellationException) throw it else null }
            resolvedId = fallbackMatch?.id
        }
        val targetId = resolvedId ?: return
        val cached = io.github.sudiptasn.streamshelf.ui.detail.TitleCache.details("series", targetId)
        if (cached != null) {
            onUpdate(cached)
        } else {
            val saved = runCatching {
                withContext(ioDispatcher) { CoreProvider.await().savedMeta("series", targetId) }
            }.getOrElse { if (it is CancellationException) throw it else null }
            if (saved != null) onUpdate(saved)
        }
        if (online) {
            val fresh = runCatching {
                CoreProvider.await().meta("series", targetId)
            }.getOrElse { if (it is CancellationException) throw it else null }
            if (fresh != null) {
                io.github.sudiptasn.streamshelf.ui.detail.TitleCache.loaded("series", targetId, fresh)
                onUpdate(fresh)
                return
            }
        }
        if (cached == null && fallbackMatch != null) {
            onUpdate(
                MetaDetail(
                    id = fallbackMatch.id,
                    kind = "series",
                    name = fallbackMatch.name,
                    poster = fallbackMatch.poster,
                    background = null,
                    logo = null,
                    description = fallbackMatch.description,
                    releaseInfo = fallbackMatch.year?.toString(),
                    year = fallbackMatch.year,
                    runtime = null,
                    imdbRating = null,
                    genres = emptyList(),
                    cast = emptyList(),
                    directors = emptyList(),
                    videos = emptyList(),
                    defaultVideoId = null,
                    inLibrary = false,
                    watched = false,
                    resumeVideoId = null,
                    resumePositionMs = 0,
                ),
            )
        }
    }

    /** A candidate season-pack torrent discovered across probed episodes. */
    data class SeasonPackOption(
        val infoHash: String,
        val label: String,
        val uploader: String?,
        val resolution: String?,
        val sizeBytes: Long?,
        val seeders: Int?,
        val addonName: String,
        val hitCount: Int,
        val magnetUri: String,
    )

    /** Result of inspecting a season's streams so the user can pick a season pack, uploader, or auto mode. */
    data class SeasonDownloadPlan(
        val meta: MetaDetail,
        val season: Int,
        val todo: List<Video>,
        val packs: List<SeasonPackOption>,
        val uploaders: List<String>,
        val probeStreams: Map<String, List<StreamItem>>,
    )

    /** Probes up to 3 remaining episodes (waiting for all addons) to find season packs and consistent uploaders. */
    suspend fun inspectSeasonDownload(
        meta: MetaDetail,
        season: Int,
        videos: List<Video>,
        notOutIds: Set<String> = emptySet(),
    ): SeasonDownloadPlan? {
        if (!_online.value) {
            say("You are offline")
            return null
        }
        val seasonKey = "${meta.id}|S$season"
        if (seasonKey in _seasonBusy.value) return null
        val prefs = _smartPrefs.value
        val existingOffline = _offlineFiles.value
        val queuedIds = _downloads.value.map { it.videoId }.toSet()
        val todo = videos.filter { video ->
            video.id !in notOutIds &&
                offlineKey(meta.id, video.id) !in existingOffline &&
                video.id !in queuedIds &&
                (!prefs.skipWatchedInSeason || !video.watched)
        }
        if (todo.isEmpty()) {
            say("Season $season has no new episodes to download")
            return null
        }
        _seasonBusy.update { it + seasonKey }
        return try {
            val core = CoreProvider.await()
            val year = meta.year ?: meta.releaseInfo?.take(4)?.toIntOrNull()
            fun snapOf(v: Video) = MetaSnapshot(
                metaId = meta.id, kind = meta.kind, name = meta.name, year = year,
                poster = meta.poster, background = meta.background, description = meta.description,
                videoId = v.id, season = v.season ?: season, episode = v.episode,
                episodeTitle = v.title, episodeOverview = v.overview, episodeThumbnail = v.thumbnail,
            )
            val probeList = todo.take(3)
            val probeStreams = LinkedHashMap<String, List<StreamItem>>()
            for (v in probeList) {
                val snap = snapOf(v)
                val wish = prefs.wishFor(snap, meta.runtime, preferPack = !prefs.skipPacks, targetSeason = season)
                val found = withContext(Dispatchers.Default) {
                    gatherStreams(core, snap, graceMs = 15_000L) { isAcceptable(it, wish) }
                }
                probeStreams[v.id] = found
            }
            val hashHits = HashMap<String, Int>()
            probeStreams.values.forEach { list ->
                list.mapNotNull(::torrentHashOf).distinct().forEach { h ->
                    hashHits[h] = (hashHits[h] ?: 0) + 1
                }
            }
            val byHash = LinkedHashMap<String, StreamItem>()
            if (!prefs.skipPacks) {
                for (s in probeStreams.values.flatten()) {
                    val h = torrentHashOf(s) ?: continue
                    val shared = (hashHits[h] ?: 0) >= minOf(2, probeList.size) && probeList.size >= 2
                    if (s.downloadable && (isSeasonPack(s, season) || shared)) {
                        byHash.putIfAbsent(h, s)
                    }
                }
            }
            val packs = byHash.entries.map { (hash, s) ->
                val f = factsOf(s, meta.name, prefs.uploaderOrder)
                val res = f.height?.let { if (it == 2160) "4K" else "${it}p" }
                val trackers = (s.source as? StreamSource.Torrent)?.trackers.orEmpty()
                val magnet = buildString {
                    append("magnet:?xt=urn:btih:")
                    append(hash)
                    append("&dn=")
                    append(io.github.sudiptasn.streamshelf.ui.common.uriEncode("${meta.name} S${season.toString().padStart(2, '0')}"))
                    trackers.take(12).forEach { tr ->
                        append("&tr=")
                        append(io.github.sudiptasn.streamshelf.ui.common.uriEncode(tr))
                    }
                }
                SeasonPackOption(
                    infoHash = hash,
                    label = s.filename?.takeIf { it.isNotBlank() }
                        ?: s.description?.lineSequence()?.firstOrNull()?.trim()?.takeIf { it.isNotBlank() }
                        ?: s.name?.trim().orEmpty().ifBlank { hash.take(10) },
                    uploader = f.uploader,
                    resolution = res,
                    sizeBytes = f.sizeBytes,
                    seeders = f.seeders,
                    addonName = s.addonName,
                    hitCount = hashHits[hash] ?: 1,
                    magnetUri = magnet,
                )
            }.sortedWith(
                compareByDescending<SeasonPackOption> { opt ->
                    val idx = prefs.uploaderOrder.indexOfFirst { u -> u.equals(opt.uploader, ignoreCase = true) }
                    if (idx >= 0) (prefs.uploaderOrder.size - idx) * 100 else 0
                }.thenByDescending { it.hitCount }.thenByDescending { it.seeders ?: -1 },
            ).take(6)

            val allProbed = probeStreams.values.flatten()
            val uploaders = prefs.uploaderOrder.filter { cand ->
                allProbed.any { s -> uploaderOf(s, prefs.uploaderOrder).equals(cand, ignoreCase = true) }
            }
            SeasonDownloadPlan(meta, season, todo, packs, uploaders, probeStreams)
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            say("Could not inspect Season $season streams: ${t.userMessage()}")
            null
        } finally {
            _seasonBusy.update { it - seasonKey }
        }
    }

    /** Queues all episodes in [plan] using an optional chosen season-pack hash or pinned uploader. */
    fun queueSeasonPlan(plan: SeasonDownloadPlan, chosenPackHash: String? = null, pinnedUploader: String? = null) {
        val seasonKey = "${plan.meta.id}|S${plan.season}"
        if (seasonKey in _seasonBusy.value) return
        val prefs = _smartPrefs.value
        _seasonBusy.update { it + seasonKey }
        viewModelScope.launch {
            try {
                val core = CoreProvider.await()
                val year = plan.meta.year ?: plan.meta.releaseInfo?.take(4)?.toIntOrNull()
                fun snapOf(v: Video) = MetaSnapshot(
                    metaId = plan.meta.id, kind = plan.meta.kind, name = plan.meta.name, year = year,
                    poster = plan.meta.poster, background = plan.meta.background, description = plan.meta.description,
                    videoId = v.id, season = v.season ?: plan.season, episode = v.episode,
                    episodeTitle = v.title, episodeOverview = v.overview, episodeThumbnail = v.thumbnail,
                )
                val label = when {
                    chosenPackHash != null -> "Season ${plan.season} pack${pinnedUploader?.let { " ($it)" }.orEmpty()}"
                    pinnedUploader != null -> "Season ${plan.season} ($pinnedUploader)"
                    else -> "Season ${plan.season}"
                }
                say("Queuing ${plan.todo.size} episodes for $label…")
                var queued = 0
                var skipped = 0
                for (v in plan.todo) {
                    val snap = snapOf(v)
                    val wish = prefs.wishFor(
                        snap, plan.meta.runtime,
                        preferredUploader = pinnedUploader,
                        preferPack = !prefs.skipPacks && (chosenPackHash != null || prefs.preferSeasonPack),
                        targetSeason = plan.season,
                    )
                    val streams = plan.probeStreams[v.id] ?: withContext(Dispatchers.Default) {
                        gatherStreams(core, snap) { isAcceptable(it, wish) }
                    }
                    val ranked = withContext(Dispatchers.Default) {
                        val base = pickStreams(streams, wish)
                        if (chosenPackHash != null) {
                            val packMatches = streams.filter { torrentHashOf(it) == chosenPackHash && it.downloadable }
                            (packMatches + base).distinctBy { it.id }.take(5)
                        } else base
                    }
                    val best = ranked.firstOrNull()
                    if (best == null) {
                        skipped++
                        continue
                    }
                    if (!Torrents.gate.before(best, watching = false)) break
                    val id = queue(core) { startBestDownload(ranked, snap) }
                    queued++
                    saveSubtitles(core, id, best, snap)
                }
                say(
                    if (skipped == 0) "Queued $queued episodes for $label"
                    else "Queued $queued episodes for $label ($skipped had no matching stream)",
                )
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                say("Season ${plan.season} download stopped: ${t.userMessage()}")
            } finally {
                _seasonBusy.update { it - seasonKey }
            }
        }
    }

    fun downloadSeason(meta: MetaDetail, season: Int, videos: List<Video>, notOutIds: Set<String> = emptySet()) {
        val seasonKey = "${meta.id}|S$season"
        if (seasonKey in _seasonBusy.value) return
        if (!_online.value) {
            say("You are offline")
            return
        }
        val prefs = _smartPrefs.value
        val existingOffline = _offlineFiles.value
        val queuedIds = _downloads.value.map { it.videoId }.toSet()
        val todo = videos.filter { video ->
            video.id !in notOutIds &&
                offlineKey(meta.id, video.id) !in existingOffline &&
                video.id !in queuedIds &&
                (!prefs.skipWatchedInSeason || !video.watched)
        }
        if (todo.isEmpty()) {
            say("Season $season has no new episodes to download")
            return
        }
        _seasonBusy.update { it + seasonKey }
        viewModelScope.launch {
            try {
                val core = CoreProvider.await()
                val year = meta.year ?: meta.releaseInfo?.take(4)?.toIntOrNull()
                fun snapOf(v: Video) = MetaSnapshot(
                    metaId = meta.id,
                    kind = meta.kind,
                    name = meta.name,
                    year = year,
                    poster = meta.poster,
                    background = meta.background,
                    description = meta.description,
                    videoId = v.id,
                    season = v.season ?: season,
                    episode = v.episode,
                    episodeTitle = v.title,
                    episodeOverview = v.overview,
                    episodeThumbnail = v.thumbnail,
                )

                // Phase 1: probe first up to 3 episodes to detect a season pack or best consistent uploader.
                val probeList = todo.take(3)
                val probeStreams = HashMap<String, List<StreamItem>>()
                val allowPack = !prefs.skipPacks && prefs.preferSeasonPack
                for (v in probeList) {
                    val snap = snapOf(v)
                    val wish = prefs.wishFor(snap, meta.runtime, preferPack = allowPack, targetSeason = season)
                    val found = withContext(Dispatchers.Default) {
                        gatherStreams(core, snap) { isAcceptable(it, wish) }
                    }
                    probeStreams[v.id] = found
                }

                // Check for a shared season-pack hash across probed episodes (or explicit season-pack tag).
                var chosenPackHash: String? = null
                if (allowPack) {
                    val hashHits = HashMap<String, Int>()
                    probeStreams.values.forEach { list ->
                        list.mapNotNull(::torrentHashOf).distinct().forEach { h ->
                            hashHits[h] = (hashHits[h] ?: 0) + 1
                        }
                    }
                    val allProbed = probeStreams.values.flatten()
                    chosenPackHash = allProbed
                        .filter { isSeasonPack(it, season) || (torrentHashOf(it)?.let { h -> (hashHits[h] ?: 0) >= minOf(2, probeList.size) } == true) }
                        .sortedByDescending { s ->
                            val idx = prefs.uploaderOrder.indexOfFirst { u -> u.equals(uploaderOf(s, prefs.uploaderOrder), ignoreCase = true) }
                            val uBonus = if (idx >= 0) (prefs.uploaderOrder.size - idx) * 100 else 0
                            uBonus + (if (isSeasonPack(s, season)) 50 else 0)
                        }
                        .firstNotNullOfOrNull(::torrentHashOf)
                }

                // If no season pack, lock onto the highest-priority consistent uploader available.
                val pinnedUploader: String? = if (chosenPackHash != null) {
                    probeStreams.values.flatten()
                        .firstOrNull { torrentHashOf(it) == chosenPackHash }
                        ?.let { uploaderOf(it, prefs.uploaderOrder) }
                } else {
                    prefs.uploaderOrder.firstOrNull { cand ->
                        probeStreams.values.any { list ->
                            list.any { s -> uploaderOf(s, prefs.uploaderOrder).equals(cand, ignoreCase = true) }
                        }
                    }
                }

                var queued = 0
                var skipped = 0
                val label = when {
                    chosenPackHash != null -> "Season $season pack${pinnedUploader?.let { " ($it)" }.orEmpty()}"
                    pinnedUploader != null -> "Season $season ($pinnedUploader)"
                    else -> "Season $season"
                }
                say("Queuing ${todo.size} episodes for $label…")

                for (v in todo) {
                    val snap = snapOf(v)
                    val wish = prefs.wishFor(
                        snap,
                        meta.runtime,
                        preferredUploader = pinnedUploader,
                        preferPack = !prefs.skipPacks && prefs.preferSeasonPack,
                        targetSeason = season,
                    )
                    val streams = probeStreams[v.id] ?: withContext(Dispatchers.Default) {
                        gatherStreams(core, snap) { isAcceptable(it, wish) }
                    }
                    val ranked = withContext(Dispatchers.Default) {
                        val base = pickStreams(streams, wish)
                        if (chosenPackHash != null) {
                            val packMatches = base.filter { torrentHashOf(it) == chosenPackHash } +
                                streams.filter { torrentHashOf(it) == chosenPackHash && it.downloadable }
                            (packMatches + base).distinctBy { it.id }.take(5)
                        } else base
                    }
                    val best = ranked.firstOrNull()
                    if (best == null) {
                        skipped++
                        continue
                    }
                    if (!Torrents.gate.before(best, watching = false)) break
                    val id = queue(core) { startBestDownload(ranked, snap) }
                    queued++
                    saveSubtitles(core, id, best, snap)
                }
                say(
                    if (skipped == 0) "Queued $queued episodes for $label"
                    else "Queued $queued episodes for $label ($skipped had no matching stream)",
                )
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                say("Season $season download stopped: ${t.userMessage()}")
            } finally {
                _seasonBusy.update { it - seasonKey }
            }
        }
    }

    // ------------------------------------------------------------------------------------
    // Movie collection download: mirrors downloadSeason, saves to Movies/<Collection>/
    // ------------------------------------------------------------------------------------

    private val _collectionBusy = MutableStateFlow<Set<String>>(emptySet())
    val collectionBusy: StateFlow<Set<String>> = _collectionBusy

    private suspend fun withCollection(core: StreamCore, meta: MetaSnapshot): MetaSnapshot {
        if (meta.kind != "movie" || (meta.season != null && meta.episode != null) || !meta.collection.isNullOrBlank()) {
            return meta
        }
        // Prefer collection context captured when the user navigated through a collection shelf.
        CollectionContext.get(meta.metaId)?.let { return meta.copy(collection = it) }
        val imdbId = meta.metaId.takeIf { it.startsWith("tt") }
        if (imdbId != null && localStore.hasCachedCollection(imdbId)) {
            val cached = localStore.getCachedCollection(imdbId)
            if (!cached.isNullOrBlank()) return meta.copy(collection = cached)
        }
        val fromAddon = if (Platform.current.isOnline()) {
            runCatching {
                val urls = withContext(ioDispatcher) {
                    core.addons().filter { "meta" in it.resources }.map { it.transportUrl }
                }
                Platform.current.fetchMovieCollection(meta.metaId, meta.name, urls, meta.year)?.name
            }.getOrNull()
        } else null
        val detected = fromAddon ?: MovieCollections.detectSingle(meta.name, meta.year)
        if (!detected.isNullOrBlank()) {
            CollectionContext.remember(meta.metaId, detected)
            if (fromAddon != null && imdbId != null) {
                localStore.putCachedCollection(imdbId, detected)
            }
            return meta.copy(collection = detected)
        }
        return meta
    }

    fun downloadCollection(collectionName: String, movies: List<CollectionMovie>) {
        val cleanName = collectionName.trim().ifBlank { return }
        if (cleanName in _collectionBusy.value) return
        if (!_online.value) {
            say("You are offline")
            return
        }
        val today = utcYearMonthDay(Clock.System.now().epochSeconds)
        val prefs = _smartPrefs.value
        val existingOffline = _offlineFiles.value
        val localLib = LocalLibraryRegistry.current
        val queuedMetaIds = _downloads.value.map { it.metaId }.toSet()
        val todo = movies.filter { m ->
            isReleasedOn(m.released, m.year, today) &&
                offlineKey(m.id, m.id) !in existingOffline &&
                m.id !in queuedMetaIds &&
                localLib.findMatch(metaId = m.id, title = m.name, isSeries = false, year = m.year) == null
        }
        if (todo.isEmpty()) {
            say("$cleanName has no new movies to download")
            return
        }
        _collectionBusy.update { it + cleanName }
        viewModelScope.launch {
            try {
                val core = CoreProvider.await()
                var queued = 0
                var skipped = 0
                say("Queuing ${todo.size} ${if (todo.size == 1) "movie" else "movies"} for $cleanName…")
                for (m in todo) {
                    val snap = MetaSnapshot(
                        metaId = m.id,
                        kind = "movie",
                        name = m.name,
                        year = m.year,
                        poster = m.poster,
                        background = null,
                        description = null,
                        videoId = m.id,
                        season = null,
                        episode = null,
                        episodeTitle = null,
                        episodeOverview = null,
                        episodeThumbnail = null,
                        collection = cleanName,
                    )
                    val wish = prefs.wishFor(snap, null)
                    val streams = withContext(Dispatchers.Default) {
                        gatherStreams(core, snap) { isAcceptable(it, wish) }
                    }
                    val ranked = withContext(Dispatchers.Default) { pickStreams(streams, wish) }
                    val best = ranked.firstOrNull()
                    if (best == null) {
                        skipped++
                        continue
                    }
                    if (!Torrents.gate.before(best, watching = false)) break
                    val id = queue(core) { startBestDownload(ranked, snap) }
                    queued++
                    saveSubtitles(core, id, best, snap)
                }
                say(
                    if (skipped == 0) "Queued $queued ${if (queued == 1) "movie" else "movies"} → Movies/${MovieCollections.sanitizeSegment(cleanName)}/"
                    else "Queued $queued for $cleanName ($skipped had no matching stream)",
                )
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                say("$cleanName download stopped: ${t.userMessage()}")
            } finally {
                _collectionBusy.update { it - cleanName }
            }
        }
    }

    // ------------------------------------------------------------------------------------
    // Smart download: the best stream within the user's limits, picked by the app
    // ------------------------------------------------------------------------------------

    private val smartStore by lazy { SmartPrefsStore(Platform.current.settings("downloads")) }
    private val _smartPrefs = MutableStateFlow(smartStore.load())
    val smartPrefs: StateFlow<SmartPrefs> = _smartPrefs

    private val autoDeleteStore by lazy { Platform.current.settings("auto_delete") }
    private var autoDeleteJob: Job? = null

    /**
     * Applies watched-episode auto-delete retention rules (off by default).
     * Never removes currently playing, downloading, or unwatched episodes.
     */
    fun runAutoDeleteWatched() {
        val prefs = _smartPrefs.value
        if (!prefs.autoDeleteWatched || autoDeleteJob?.isActive == true) return
        val lib = _offline.value ?: return
        val nowMs = Platform.current.nowMillis()
        if (nowMs <= 0L) return
        autoDeleteJob = viewModelScope.launch {
            try {
                val activeVideoIds = _downloads.value
                    .filter { it.state != DownloadState.COMPLETED && it.state != DownloadState.FAILED }
                    .mapTo(HashSet()) { it.videoId }
                val watchedIds = if (prefs.autoDeleteWatchedIncludeLocal) {
                    runCatching {
                        withContext(ioDispatcher) {
                            CoreProvider.await().library().mapNotNull { item ->
                                if (item.timesWatched > 0) item.videoId else null
                            }.toSet()
                        }
                    }.getOrDefault(emptySet())
                } else emptySet()
                val existing = io.github.sudiptasn.streamshelf.ui.downloads.AutoDeleteWatched.loadTimestamps(autoDeleteStore)
                val plan = io.github.sudiptasn.streamshelf.ui.downloads.AutoDeleteWatched.computePlan(
                    nowMs = nowMs,
                    prefs = prefs,
                    offlineShows = lib.shows,
                    localShows = _localLibrary.value.shows,
                    activeDownloadVideoIds = activeVideoIds,
                    playingVideoId = PlayerLauncher.activeVideoId,
                    playingUrl = PlayerLauncher.activeUrl,
                    watchedVideoIds = watchedIds,
                    existingTimestamps = existing,
                )
                if (plan.nextTimestamps != existing) {
                    io.github.sudiptasn.streamshelf.ui.downloads.AutoDeleteWatched.saveTimestamps(autoDeleteStore, plan.nextTimestamps)
                }
                if (plan.deleteOfflineIds.isNotEmpty()) deleteOffline(plan.deleteOfflineIds)
                if (plan.deleteLocalUris.isNotEmpty()) deleteLocalFiles(plan.deleteLocalUris)
                if (plan.totalCount > 0) {
                    say("Auto-deleted ${plan.totalCount} watched ${if (plan.totalCount == 1) "episode" else "episodes"}")
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
            }
        }
    }

    fun setSmartPrefs(prefs: SmartPrefs) {
        _smartPrefs.value = prefs
        smartStore.save(prefs)
        if (prefs.autoDeleteWatched) runAutoDeleteWatched()
    }

    /** Reloads in-memory preference flows and pushes engine options to the core after a backup restore. */
    fun reloadAfterRestore() {
        val nextTorrent = torrentStore.load()
        _torrentPrefs.value = nextTorrent
        _smartPrefs.value = smartStore.load()
        val nextLocalPrefs = localStore.loadPrefs()
        _localLibrary.update { it.copy(prefs = nextLocalPrefs) }
        io.github.sudiptasn.streamshelf.ui.theme.ThemeState.reload()
        io.github.sudiptasn.streamshelf.ui.settings.FeedState.reload()
        io.github.sudiptasn.streamshelf.platform.IncognitoState.reload()
        viewModelScope.launch {
            runCatching {
                val core = CoreProvider.await()
                core.setIncognito(IncognitoState.isEnabled())
                core.setTorrentOptions(nextTorrent.options())
                core.setDownloadEngineOptions(nextTorrent.engineOptions())
            }
        }
        if (nextLocalPrefs.autoScan && nextLocalPrefs.folders.isNotEmpty()) {
            scanLocalLibrary(quiet = true)
        }
    }

    /** Restores missing addon URLs from a backup and aligns addon order. Returns `(installed, alreadyPresent, failed)`. */
    suspend fun restoreAddonsFromBackup(urls: List<String>): Triple<Int, Int, Int> {
        val core = CoreProvider.await()
        val existing = withContext(ioDispatcher) { core.addons().map { it.transportUrl } }
        return io.github.sudiptasn.streamshelf.platform.AppBackup.restoreAddons(
            backupAddonUrls = urls,
            existingAddonUrls = existing,
            install = { url -> core.installAddon(url) },
            arrange = { order -> core.arrangeAddons(order) },
        )
    }

    private val _picking = MutableStateFlow<Set<String>>(emptySet())
    /** The videos ([offlineKey]) a stream is being picked for. */
    val picking: StateFlow<Set<String>> = _picking

    /** A few episodes tapped one after the other: the addons are not all asked at once for each. */
    private val pickingSlots = Semaphore(4)

    /**
     * The download button of an episode or a movie: asks the addons, picks the best stream that
     * fits the settings ([smartPrefs]) and queues it, with its subtitles; the core goes on with
     * the next best one when that is of no use. It goes on when the
     * page is left. [onNothing] gets the reason when no stream fits (null: there are none), so
     * that the user can pick one: a limit is never exceeded without asking.
     */
    fun smartDownload(video: MetaSnapshot, runtime: String?, onNothing: (String?) -> Unit) {
        val key = offlineKey(video.metaId, video.videoId)
        if (key in _picking.value) return
        if (!_online.value) {
            say("You are offline")
            return
        }
        _picking.update { it + key }
        viewModelScope.launch {
            val name = episodeCode(video.season, video.episode) ?: video.name
            try {
                val core = CoreProvider.await()
                val enriched = withCollection(core, video)
                val worked = withContext(ioDispatcher) { core.downloadedGroup(enriched.metaId) }
                val wish = _smartPrefs.value.wishFor(enriched, runtime).copy(worked = worked)
                val (streams, picked) = pickingSlots.withPermit {
                    val streams = withContext(Dispatchers.Default) {
                        // Collect across addons (12s grace after first acceptable answer) so preferred
                        // uploaders from slower addons (e.g. AIOStreams) match the Watch sources list.
                        gatherStreams(core, enriched) { isAcceptable(it, wish) }
                    }
                    streams to withContext(Dispatchers.Default) { pickStreams(streams, wish) }
                }
                val stream = picked.firstOrNull()
                if (stream == null) {
                    onNothing(whyNothingFits(streams, wish, Torrents.gate.whyNot))
                    return@launch
                }
                if (!Torrents.gate.before(stream, watching = false)) return@launch
                val id = queue(core) { startBestDownload(picked, enriched) }
                _picking.update { it - key }
                val what = if (Torrents.gate.waitsForWifi(stream)) "$name waits for Wi-Fi" else "Downloading $name"
                say(listOf(what, describePick(stream, enriched.name, wish.uploaderOrder)).filter { it.isNotEmpty() }.joinToString(": "))
                saveSubtitles(core, id, stream, enriched)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                say("$name was not downloaded: ${t.userMessage()}")
            } finally {
                _picking.update { it - key }
            }
        }
    }

    private companion object {
        const val STORAGE_EVERY_MS = 5_000L
        const val LIBRARY_EVERY_MS = 400L

        /** In the settings "app": the welcome page was answered. */
        const val WELCOMED = "welcomed"
    }
}

private val ACTIVE_SUBTITLE_SE = Regex("""(?i)\bS(\d{1,3})E(\d{1,4})\b""")
private val RELEASE_DATE_PREFIX = Regex("""^(\d{4})(?:-(\d{1,2})(?:-(\d{1,2}))?)?""")

internal fun parseActiveEpisode(item: DownloadItem): Pair<Int?, Int?> {
    val parts = item.videoId.split(':')
    if (parts.size >= 3) {
        val s = parts[parts.size - 2].toIntOrNull()
        val e = parts[parts.size - 1].toIntOrNull()
        if (s != null && e != null) return s to e
    }
    ACTIVE_SUBTITLE_SE.find(item.subtitle)?.let { m ->
        val s = m.groupValues[1].toIntOrNull()
        val e = m.groupValues[2].toIntOrNull()
        if (s != null && e != null) return s to e
    }
    return null to null
}

internal fun utcYearMonthDay(epochSeconds: Long): Triple<Int, Int, Int> {
    val days = kotlin.math.floor(epochSeconds / 86_400.0).toLong() + 719_468L
    val era = (if (days >= 0) days else days - 146_096L) / 146_097L
    val doe = days - era * 146_097L
    val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146_096L) / 365L
    val y = yoe + era * 400L
    val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
    val mp = (5L * doy + 2L) / 153L
    val d = doy - (153L * mp + 2L) / 5L + 1L
    val m = mp + (if (mp < 10L) 3L else -9L)
    return Triple((y + (if (m <= 2L) 1L else 0L)).toInt(), m.toInt(), d.toInt())
}

internal fun isReleasedOn(released: String?, year: Int?, today: Triple<Int, Int, Int>): Boolean {
    val m = released?.trim()?.let { RELEASE_DATE_PREFIX.find(it) }
    if (m != null) {
        val y = m.groupValues[1].toIntOrNull()
        val mo = m.groupValues[2].toIntOrNull()
        val d = m.groupValues[3].toIntOrNull()
        if (y != null) {
            if (y != today.first) return y < today.first
            if (mo != null && mo != today.second) return mo < today.second
            if (d != null) return d <= today.third
            return true
        }
    }
    if (year != null) return year <= today.first
    return true
}
