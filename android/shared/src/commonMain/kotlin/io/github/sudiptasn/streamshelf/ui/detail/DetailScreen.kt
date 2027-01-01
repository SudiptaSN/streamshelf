package io.github.sudiptasn.streamshelf.ui.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import coil3.compose.LocalPlatformContext
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.sudiptasn.streamshelf.bridge.CoreEvent
import io.github.sudiptasn.streamshelf.bridge.DownloadItem
import io.github.sudiptasn.streamshelf.bridge.DownloadState
import io.github.sudiptasn.streamshelf.bridge.LibraryItem
import io.github.sudiptasn.streamshelf.bridge.MetaDetail
import io.github.sudiptasn.streamshelf.bridge.MetaSnapshot
import io.github.sudiptasn.streamshelf.bridge.Video
import io.github.sudiptasn.streamshelf.core.CoreProvider
import io.github.sudiptasn.streamshelf.core.SyncMap
import io.github.sudiptasn.streamshelf.core.ioDispatcher
import io.github.sudiptasn.streamshelf.core.userMessage
import io.github.sudiptasn.streamshelf.live.Kinds
import io.github.sudiptasn.streamshelf.live.LiveTitles
import io.github.sudiptasn.streamshelf.live.OnNow
import io.github.sudiptasn.streamshelf.live.channelVideoId
import io.github.sudiptasn.streamshelf.live.isChannelPage
import io.github.sudiptasn.streamshelf.live.isLive
import io.github.sudiptasn.streamshelf.live.onNow
import io.github.sudiptasn.streamshelf.platform.HomeNetwork
import io.github.sudiptasn.streamshelf.platform.IncognitoState
import io.github.sudiptasn.streamshelf.platform.Platform
import io.github.sudiptasn.streamshelf.player.AddonSubtitles
import io.github.sudiptasn.streamshelf.player.PlayRequest
import io.github.sudiptasn.streamshelf.player.PlayerLauncher
import io.github.sudiptasn.streamshelf.player.amberChip
import io.github.sudiptasn.streamshelf.player.releasedAt
import io.github.sudiptasn.streamshelf.ui.AppViewModel
import io.github.sudiptasn.streamshelf.ui.OfflineFile
import io.github.sudiptasn.streamshelf.ui.addons.AppLinks
import io.github.sudiptasn.streamshelf.ui.common.AlertDialog
import io.github.sudiptasn.streamshelf.ui.common.Blank
import io.github.sudiptasn.streamshelf.ui.common.BlankLine
import io.github.sudiptasn.streamshelf.ui.common.Button
import io.github.sudiptasn.streamshelf.ui.common.ButtonSide
import io.github.sudiptasn.streamshelf.ui.common.EpisodeArtwork
import io.github.sudiptasn.streamshelf.ui.common.FilterChip
import io.github.sudiptasn.streamshelf.ui.common.Foldable
import io.github.sudiptasn.streamshelf.ui.common.IconButton
import io.github.sudiptasn.streamshelf.ui.common.ImagePrefetch
import io.github.sudiptasn.streamshelf.ui.common.MessageBox
import io.github.sudiptasn.streamshelf.ui.common.PageSide
import io.github.sudiptasn.streamshelf.ui.common.PageTop
import io.github.sudiptasn.streamshelf.ui.common.RoundProgress
import io.github.sudiptasn.streamshelf.ui.common.RowAction
import io.github.sudiptasn.streamshelf.ui.common.ScreenHeader
import io.github.sudiptasn.streamshelf.ui.common.SidePicture
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.common.ThinProgress
import io.github.sudiptasn.streamshelf.ui.common.WidePicture
import io.github.sudiptasn.streamshelf.ui.common.episodeCode
import io.github.sudiptasn.streamshelf.ui.common.formatEta
import io.github.sudiptasn.streamshelf.ui.common.loading
import io.github.sudiptasn.streamshelf.ui.common.onTv
import io.github.sudiptasn.streamshelf.ui.common.openOutside
import io.github.sudiptasn.streamshelf.ui.common.placeOf
import io.github.sudiptasn.streamshelf.ui.common.pulse
import io.github.sudiptasn.streamshelf.ui.common.rememberDownloads
import io.github.sudiptasn.streamshelf.ui.common.rememberPulse
import io.github.sudiptasn.streamshelf.ui.common.rememberRemotePlace
import io.github.sudiptasn.streamshelf.ui.common.rememberRowMenu
import io.github.sudiptasn.streamshelf.ui.common.remotePlace
import io.github.sudiptasn.streamshelf.ui.common.shade
import io.github.sudiptasn.streamshelf.ui.common.wholeInView
import io.github.sudiptasn.streamshelf.ui.common.windowDp
import io.github.sudiptasn.streamshelf.ui.downloads.downloadActions
import io.github.sudiptasn.streamshelf.ui.episodes.DeviceOffset
import io.github.sudiptasn.streamshelf.ui.episodes.nextToWatch
import io.github.sudiptasn.streamshelf.ui.episodes.notOutYet
import io.github.sudiptasn.streamshelf.ui.episodes.releaseDay
import io.github.sudiptasn.streamshelf.ui.icons.Add
import io.github.sudiptasn.streamshelf.ui.icons.ArrowBack
import io.github.sudiptasn.streamshelf.ui.icons.Check
import io.github.sudiptasn.streamshelf.ui.icons.CheckCircle
import io.github.sudiptasn.streamshelf.ui.icons.CheckCircleOutline
import io.github.sudiptasn.streamshelf.ui.icons.CloudOff
import io.github.sudiptasn.streamshelf.ui.icons.Download
import io.github.sudiptasn.streamshelf.ui.icons.House
import io.github.sudiptasn.streamshelf.ui.icons.Icons
import io.github.sudiptasn.streamshelf.ui.icons.List
import io.github.sudiptasn.streamshelf.ui.icons.Movie
import io.github.sudiptasn.streamshelf.ui.icons.PlayArrow
import io.github.sudiptasn.streamshelf.ui.offlineKey
import io.github.sudiptasn.streamshelf.ui.settings.FeedState
import io.github.sudiptasn.streamshelf.ui.streams.DownloadArrow
import io.github.sudiptasn.streamshelf.ui.streams.StreamsSheet
import io.github.sudiptasn.streamshelf.ui.streams.StreamsTarget
import io.github.sudiptasn.streamshelf.ui.streams.StreamsViewModel
import io.github.sudiptasn.streamshelf.ui.streams.arrowState
import io.github.sudiptasn.streamshelf.ui.streams.asSentence
import io.github.sudiptasn.streamshelf.ui.theme.Palette
import io.github.sudiptasn.streamshelf.ui.tv.EpisodeState
import io.github.sudiptasn.streamshelf.ui.tv.Front
import io.github.sudiptasn.streamshelf.ui.tv.Plan
import io.github.sudiptasn.streamshelf.ui.tv.PlayState
import io.github.sudiptasn.streamshelf.ui.tv.Show
import io.github.sudiptasn.streamshelf.ui.tv.TvTitle
import io.github.sudiptasn.streamshelf.ui.tv.episodeWords
import kotlin.concurrent.Volatile
import kotlin.coroutines.resume
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DetailState(
    val loading: Boolean = true,
    val meta: MetaDetail? = null,
    /**
     * Shown until [meta] is there: what the tapped poster said of the title (name, picture,
     * year, at best the description). Nothing of it can be played.
     */
    val hint: MetaDetail? = null,
    /** The first one known stays: a newer one, or another addon's, would flash in its place. */
    val backdrop: String? = null,
    val error: String? = null,
    /** Seasons in display order; empty for movies and for series without season numbers. */
    val seasons: List<Int> = emptyList(),
    val season: Int? = null,
    val episodes: List<Video> = emptyList(),
    val inLibrary: Boolean = false,
    val libraryBusy: Boolean = false,
    /** A movie is watched: `MetaDetail.watched`, or what the user marked here since the details were loaded. */
    val movieWatched: Boolean = false,
    /** The video whose last played stream is still known: its Play button starts it without the streams sheet. */
    val directVideoId: String? = null,
    /**
     * The addons could not be asked (no connection) and the page shows what was saved with the
     * title's downloads: its downloaded videos only, played from the device. Loaded again from
     * the addons when the connection is back.
     */
    val fromDevice: Boolean = false,
    /** The length of the video in progress (the library's), for "49 min left" under Resume; 0 = unknown. */
    val resumeDurationMs: Long = 0,
    /** A live channel or a station ([isChannelPage]): one button that starts it, nothing of films and episodes. */
    val channel: Boolean = false,
    /** A movie collection page: hides S01/episode list and renders collection movies directly. */
    val isCollection: Boolean = false,
) {
    val isSeries: Boolean get() = !channel && !isCollection && (episodes.isNotEmpty() || (meta != null && meta.defaultVideoId == null && meta.videos.isNotEmpty()))

    /** The episode the big button plays: the one in progress, else the one after the last watched, else the first of the shown season. */
    val primaryEpisode: Video? get() = if (!isSeries) null else meta?.videos?.firstOrNull { it.id == meta.resumeVideoId } ?: next ?: episodes.firstOrNull()

    /** Where the series goes on when nothing of it is in progress. */
    private val next: Video? by lazy(LazyThreadSafetyMode.NONE) { meta?.let { nextToWatch(it.videos, Clock.System.now()) } }

    /** The video id the big button plays. */
    val primaryVideoId: String? get() = if (isSeries) primaryEpisode?.id else meta?.let { if (channel) it.channelVideoId() else it.defaultVideoId ?: it.id }
}

class DetailViewModel : ViewModel() {
    private val _state = MutableStateFlow(DetailState())
    val state: StateFlow<DetailState> = _state
    private var kind = ""
    private var id = ""
    private var loadJob: Job? = null
    private var localJob: Job? = null

    /** Watched marks set here that the loaded details do not show yet: video id -> watched. */
    private val marks = SyncMap<String, Boolean>()

    @Volatile
    private var stale = false

    /** What the library knew of this title when its details were asked for: the video it stopped at, and whether it has a place there. */
    private var placeAtLoad: Pair<String?, Boolean>? = null

    @Volatile
    private var visible = false

    /** The season shown was chosen from details loaded earlier: the new ones may know better. */
    private var seasonIsGuess = false

    private var downloadsProvider: () -> List<DownloadItem> = { emptyList() }
    private var localProvider: () -> io.github.sudiptasn.streamshelf.local.LocalLibraryState = { io.github.sudiptasn.streamshelf.local.LocalLibraryRegistry.current }

    fun setFallbacks(
        downloads: () -> List<DownloadItem>,
        local: () -> io.github.sudiptasn.streamshelf.local.LocalLibraryState,
    ) {
        downloadsProvider = downloads
        localProvider = local
    }

    /** The screen is in front (not behind the player): changes are applied at once, else on return. */
    fun setVisible(visible: Boolean) {
        this.visible = visible
        if (!visible || _state.value.meta == null) return
        refreshLocal()
        if (stale) {
            // Something was played. Which episodes count as watched now, and whether a movie
            // does, is only in the details: asked for once per return from the player, quietly.
            // Everything else is local.
            load(quiet = true)
        }
    }

    /**
     * The details could not be loaded and the connection is back: asks again. False when there
     * is nothing to ask again for (they are there, or a load is running).
     */
    fun retryFailed(): Boolean {
        val s = _state.value
        if (s.loading || id.isEmpty()) return false
        return when {
            s.meta == null && s.error != null -> {
                load(quiet = false)
                true
            }
            // The saved copy of a download is shown: the full details replace it quietly.
            s.meta != null && s.fromDevice -> {
                load(quiet = true)
                true
            }
            else -> false
        }
    }

    init {
        viewModelScope.launch {
            val core = runCatching { CoreProvider.await() }.getOrNull() ?: return@launch
            core.events.collect { event ->
                // Library state changed (the Library button, a watched mark, a sync, the player's
                // reports). The details themselves did not: they are not fetched again, the
                // library's part of them is read from memory and laid over the copy that is here.
                if (event is CoreEvent.LibraryChanged) {
                    if (visible) refreshLocal() else stale = true
                }
            }
        }
    }

    fun start(kind: String, id: String) {
        if (this.kind == kind && this.id == id) return
        this.kind = kind
        this.id = id
        // Its new episodes were seen: no mark on its poster any more (skipped in Incognito).
        if (!IncognitoState.isEnabled()) {
            viewModelScope.launch(ioDispatcher) { runCatching { CoreProvider.await().seenNewEpisodes(id) } }
        }
        // Show cached details immediately (online or offline) so downloaded and visited titles open cleanly.
        val known = TitleCache.details(kind, id)
        if (known == null) {
            _state.update { TitleCache.hint(kind, id).let { hint -> it.copy(hint = hint, backdrop = hint?.background) } }
            load(quiet = false)
            showSaved()
        } else {
            // Opened a while ago: shown as it was then, and brought up to date behind it.
            seasonIsGuess = true
            viewModelScope.launch {
                show(known, fromDevice = false)
                refreshLocal()
            }
            load(quiet = true)
        }
    }

    /** Opened on another day: shown as it was then, unless its addon is quicker. */
    private fun showSaved() {
        viewModelScope.launch {
            var place: LibraryItem? = null
            val saved = try {
                val core = CoreProvider.await()
                place = withContext(ioDispatcher) { core.titleState(id) }.item
                core.savedMeta(kind, id)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                null
            }
            if (saved == null || _state.value.meta != null) return@launch
            seasonIsGuess = true
            show(saved, fromDevice = false, place = place)
            refreshLocal()
        }
    }

    /** [DetailState.backdrop] cannot be loaded — fall back to poster instead of retrying the same URL. */
    fun backdropFailed() = _state.update { s ->
        val fallback = (s.meta?.poster ?: s.hint?.poster)?.takeIf { it.isNotBlank() && it != s.backdrop }
        s.copy(backdrop = fallback ?: s.backdrop)
    }

    fun load(quiet: Boolean = false) {
        loadJob?.cancel()
        stale = false
        loadJob = viewModelScope.launch {
            if (!quiet) _state.update { it.copy(loading = true, error = null) }
            try {
                val marksBefore = marks.snapshot()
                val core = CoreProvider.await()
                val place = withContext(ioDispatcher) { core.titleState(id) }.item
                placeAtLoad = stopOf(place)
                val meta = core.meta(kind, id)
                // The details are the authority again: on the episodes (`Video.watched`) and on a
                // movie (`MetaDetail.watched`, from its library item, also a hidden one). That
                // flag is not used for a series: it stays set once anything of it was watched.
                // A mark set while they were on their way is newer than they are and stays.
                marksBefore.forEach { (videoId, watched) -> marks.remove(videoId, watched) }
                TitleCache.loaded(kind, id, meta)
                val newSeason = seasonIsGuess
                seasonIsGuess = false
                show(meta, fromDevice = false, newSeason, place)
                refreshLocal()
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                // No answer from the addons (offline): a downloaded title is shown from what was
                // saved with its downloads, with its Play button, instead of a dead end.
                val saved = if (_state.value.meta == null || _state.value.fromDevice) savedDetail() else null
                if (saved != null) {
                    show(saved, fromDevice = true)
                    refreshLocal()
                } else if (!quiet) {
                    _state.update { it.copy(loading = false, error = explained(t.userMessage())) }
                }
            }
        }
    }

    /** [problem], and that Android keeps the app from an addon in the home network, if there is one. */
    private suspend fun explained(problem: String): String = try {
        val closed = withContext(ioDispatcher) { CoreProvider.await().addons() }.firstOrNull { HomeNetwork.closed(it.transportUrl) }
        if (closed != null) HomeNetwork.explained(problem, closed.transportUrl) else problem
    } catch (t: Throwable) {
        if (t is CancellationException) throw t
        problem
    }

    /** [newSeason]: the season to show is chosen anew; otherwise the one shown stays. [place]: where the library says it was stopped, for the bar under Resume. */
    private suspend fun show(meta: MetaDetail, fromDevice: Boolean, newSeason: Boolean = false, place: LibraryItem? = null) {
        val movieId = (meta.defaultVideoId ?: meta.id).takeIf { meta.videos.size <= 1 }
        val channel = isChannel(meta)
        val collection = !channel && isCollectionMeta(meta)
        _state.update { old ->
            val seasons = if (channel || collection) emptyList() else meta.videos.mapNotNull { it.season }.distinct().sortedWith(compareBy({ it == 0 }, { it }))
            val resumeSeason = meta.videos.firstOrNull { it.id == meta.resumeVideoId }?.season
            val nextSeason = if (resumeSeason == null) nextToWatch(meta.videos, Clock.System.now())?.season else null
            val season = old.season?.takeIf { it in seasons && !newSeason } ?: (resumeSeason ?: nextSeason)?.takeIf { it in seasons } ?: seasons.firstOrNull()
            old.copy(
                loading = false, meta = meta, error = null, seasons = seasons, season = season,
                episodes = if (collection) emptyList() else episodesOf(meta, seasons, season, channel), inLibrary = meta.inLibrary, channel = channel,
                isCollection = collection,
                movieWatched = movieId != null && (marks[movieId] ?: meta.watched),
                fromDevice = fromDevice, backdrop = old.backdrop ?: meta.background,
                resumeDurationMs = place?.takeIf { it.positionMs > 0 }?.durationMs ?: old.resumeDurationMs,
            )
        }
        checkDirect()
    }

    /** Asked again on the return from the player: that is where a station of type "movie" shows that it is one. */
    private fun isChannel(meta: MetaDetail) = meta.isChannelPage(LiveTitles.shared.isLive(meta.id), Clock.System.now())

    /** What was saved with this title's downloads, active queue, or local library (no network). */
    private suspend fun savedDetail(): MetaDetail? = try {
        val library = withContext(ioDispatcher) { CoreProvider.await().offlineLibrary() }
        savedDetailOf(library, downloadsProvider(), localProvider(), id)
    } catch (t: Throwable) {
        if (t is CancellationException) throw t
        savedDetailOf(
            io.github.sudiptasn.streamshelf.bridge.OfflineLibrary(emptyList(), emptyList()),
            downloadsProvider(),
            localProvider(),
            id,
        )
    }

    /**
     * Lays the library's current state (in library, what is in progress and how far, the watched
     * marks set here) over the details that are already loaded. No network.
     */
    private fun refreshLocal() {
        localJob?.cancel()
        localJob = viewModelScope.launch {
            val metaId = _state.value.meta?.id ?: return@launch
            try {
                val core = CoreProvider.await()
                val (inLibrary, item) = withContext(ioDispatcher) { core.titleState(metaId) }
                _state.update { s ->
                    val meta = s.meta?.takeIf { it.id == metaId } ?: return@update s
                    val inProgress = item?.videoId?.takeIf { item.positionMs > 0 }
                    val videos = meta.videos.map { v ->
                        val progress = if (item != null && item.videoId == v.id && item.durationMs > 0) item.progress else 0f
                        val watched = marks[v.id] ?: v.watched
                        if (v.progress != progress || v.watched != watched) v.copy(progress = progress, watched = watched) else v
                    }
                    val updated = meta.copy(
                        videos = videos, inLibrary = inLibrary,
                        resumeVideoId = inProgress, resumePositionMs = if (inProgress != null) item.positionMs else 0,
                    )
                    val channel = isChannel(updated)
                    val collection = !channel && isCollectionMeta(updated)
                    s.copy(
                        channel = channel,
                        isCollection = collection,
                        meta = updated, episodes = if (collection) emptyList() else episodesOf(updated, s.seasons, s.season, channel), inLibrary = if (s.libraryBusy) s.inLibrary else inLibrary,
                        resumeDurationMs = if (inProgress != null) item.durationMs else 0,
                    )
                }
                checkDirect()
                // It went on to another video, or was over, after the details were asked for (the
                // player reports its end when this page is in front already; an episode one
                // listens to ends while the page is open): their watched marks are older than that.
                val before = placeAtLoad
                if (visible && !_state.value.fromDevice && before != null && stopOf(item) != before) load(quiet = true)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
            }
        }
    }

    private fun stopOf(item: LibraryItem?): Pair<String?, Boolean> = item?.videoId to ((item?.positionMs ?: 0) > 0)

    /** Is the last played stream of the big button's video still known (memory or a local file, no network)? */
    private suspend fun checkDirect() {
        val s = _state.value
        val metaId = s.meta?.id ?: return
        val videoId = s.primaryVideoId
        val known = videoId != null && try {
            withContext(ioDispatcher) { CoreProvider.await().lastStream(metaId, videoId)?.playable == true }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            false
        }
        _state.update { if (it.meta?.id == metaId) it.copy(directVideoId = videoId.takeIf { known }) else it }
        // One tap starts this video: the player finds its subtitles ready.
        if (known) AddonSubtitles.prefetch(kind, videoId)
    }

    private fun episodesOf(meta: MetaDetail, seasons: List<Int>, season: Int?, channel: Boolean = _state.value.channel): List<Video> {
        if (channel || (meta.videos.size <= 1 && meta.defaultVideoId != null)) return emptyList()
        val list = if (seasons.isEmpty()) meta.videos else meta.videos.filter { it.season == season }
        return list.distinctBy { it.id }
    }

    fun selectSeason(season: Int) {
        seasonIsGuess = false
        _state.update { s -> s.meta?.let { s.copy(season = season, episodes = episodesOf(it, s.seasons, season)) } ?: s }
        viewModelScope.launch { checkDirect() }
    }

    fun toggleLibrary(onError: (String) -> Unit) {
        if (IncognitoState.isEnabled()) {
            onError("Incognito mode is on — library changes are paused")
            return
        }
        val meta = _state.value.meta ?: return
        val add = !_state.value.inLibrary
        viewModelScope.launch {
            _state.update { it.copy(libraryBusy = true) }
            try {
                val core = CoreProvider.await()
                if (add) core.addToLibrary(meta.kind, meta.id) else core.removeFromLibrary(meta.id)
                _state.update { it.copy(inLibrary = add, libraryBusy = false) }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                _state.update { it.copy(libraryBusy = false) }
                onError(t.userMessage())
            }
        }
    }

    /** Marks an episode ([video]) or the movie (null) as watched or not. Shown at once, undone if it fails. Returns true if applied. */
    fun setWatched(video: Video?, watched: Boolean, onError: (String) -> Unit): Boolean {
        if (IncognitoState.isEnabled()) {
            onError("Incognito mode is on — watched marks are paused")
            return false
        }
        val meta = _state.value.meta ?: return false
        val videoId = video?.id ?: meta.defaultVideoId ?: meta.id
        val before = marks.put(videoId, watched)
        showMarks(meta.id, mapOf(videoId to watched), movie = video == null)
        viewModelScope.launch {
            try {
                CoreProvider.await().markWatched(meta.id, videoId, watched)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                if (before == null) marks.remove(videoId) else marks[videoId] = before
                showMarks(meta.id, mapOf(videoId to (before ?: !watched)), movie = video == null)
                onError(t.userMessage())
            }
        }
        return true
    }

    /** Marks several episodes at once (`WatchedCheck`): a season, all up to one. Shown at once, undone if it fails. */
    fun setWatched(videos: List<Video>, watched: Boolean, onError: (String) -> Unit) {
        if (IncognitoState.isEnabled()) {
            onError("Incognito mode is on — watched marks are paused")
            return
        }
        val meta = _state.value.meta ?: return
        videos.singleOrNull()?.let { setWatched(it, watched, onError); return }
        val before = videos.associate { it.id to marks.put(it.id, watched) }
        showMarks(meta.id, videos.associate { it.id to watched }, movie = false)
        viewModelScope.launch {
            try {
                CoreProvider.await().markVideosWatched(meta.id, videos.map { it.id }, watched)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                before.forEach { (id, mark) -> if (mark == null) marks.remove(id) else marks[id] = mark }
                showMarks(meta.id, before.mapValues { it.value ?: !watched }, movie = false)
                onError(t.userMessage())
            }
        }
    }

    /** [watched]: video id -> watched. A movie has one. */
    private fun showMarks(metaId: String, watched: Map<String, Boolean>, movie: Boolean) {
        _state.update { s ->
            val meta = s.meta?.takeIf { it.id == metaId } ?: return@update s
            var updated = meta.copy(videos = meta.videos.map { v -> watched[v.id]?.takeIf { it != v.watched }?.let { v.copy(watched = it) } ?: v })
            val movieWatched = watched.values.firstOrNull().takeIf { movie }
            // A movie marked watched has nothing left to resume (the core clears its position).
            if (movieWatched == true) updated = updated.copy(resumeVideoId = null, resumePositionMs = 0)
            // The page opens with it the next time, too.
            if (!s.fromDevice) TitleCache.loaded(kind, id, updated)
            s.copy(meta = updated, episodes = episodesOf(updated, s.seasons, s.season), movieWatched = movieWatched ?: s.movieWatched)
        }
    }
}

private fun snapshotOf(meta: MetaDetail, video: Video?, collection: String? = null): MetaSnapshot = MetaSnapshot(
    metaId = meta.id, kind = meta.kind, name = meta.name, year = meta.year,
    poster = meta.poster, background = meta.background, description = meta.description,
    videoId = video?.id ?: meta.defaultVideoId ?: meta.id,
    season = video?.season, episode = video?.episode,
    episodeTitle = video?.title, episodeOverview = video?.overview, episodeThumbnail = video?.thumbnail,
    collection = collection,
)

private fun targetOf(meta: MetaDetail, video: Video?, collection: String? = null): StreamsTarget {
    val code = episodeCode(video?.season, video?.episode)
    val subtitle = when {
        video == null -> meta.releaseInfo ?: meta.year?.toString()
        code != null -> "$code - ${video.title}"
        else -> video.title
    }
    return StreamsTarget(title = meta.name, subtitle = subtitle, snapshot = snapshotOf(meta, video, collection), released = video?.released, notOut = video?.notOutYet(meta.videos, Clock.System.now()) ?: false, runtime = meta.runtime)
}

/** A channel or a station: its page has one video, whatever the addon lists. */
private fun channelTargetOf(meta: MetaDetail): StreamsTarget =
    StreamsTarget(title = meta.name, subtitle = null, snapshot = snapshotOf(meta, null).copy(videoId = meta.channelVideoId()), channel = true)

/** The downloaded file of [target]'s video, for the player. */
private fun offlineRequest(target: StreamsTarget, file: OfflineFile): PlayRequest {
    val m = target.snapshot
    return PlayRequest(
        url = file.filePath, title = target.title, subtitle = target.subtitle,
        kind = m.kind, metaId = m.metaId, videoId = m.videoId,
        poster = m.poster, season = m.season, episode = m.episode,
    )
}

@Composable
fun DetailScreen(
    app: AppViewModel,
    kind: String,
    id: String,
    onBack: () -> Unit,
    /** The streams sheet's "View" on a download in progress. */
    onOpenDownloads: () -> Unit = {},
    /** The player asks for the streams of another title: its page is to be opened. */
    onOtherTitle: (kind: String, id: String) -> Unit = { _, _ -> },
    // Started here, not by an effect: the first frame already shows what is known of the title.
    vm: DetailViewModel = viewModel {
        DetailViewModel().apply {
            setFallbacks(downloads = { app.downloads.value }, local = { app.localLibrary.value })
            start(kind, id)
        }
    },
    streams: StreamsViewModel = viewModel { StreamsViewModel() },
) {
    LaunchedEffect(app, vm) {
        vm.setFallbacks(downloads = { app.downloads.value }, local = { app.localLibrary.value })
    }
    LaunchedEffect(kind, id) { vm.start(kind, id) }
    LifecycleResumeEffect(vm) {
        vm.setVisible(true)
        onPauseOrDispose { vm.setVisible(false) }
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val streamsState by streams.state.collectAsStateWithLifecycle()
    val offlineFiles by app.offlineFiles.collectAsStateWithLifecycle()
    val localLibrary by app.localLibrary.collectAsStateWithLifecycle()
    val seasonBusy by app.seasonBusy.collectAsStateWithLifecycle()
    val collectionBusy by app.collectionBusy.collectAsStateWithLifecycle()
    val picking by app.picking.collectAsStateWithLifecycle()
    FeedState.ensureLoaded()
    val feedPrefs by FeedState.prefs.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    var similar by remember(id) { mutableStateOf<List<io.github.sudiptasn.streamshelf.platform.SimilarItem>>(emptyList()) }
    var movieCollection by remember(id) { mutableStateOf<io.github.sudiptasn.streamshelf.platform.MovieCollectionInfo?>(null) }
    var watchedDialog by remember(id) { mutableStateOf(false) }
    var pendingUnwatch by remember(id) { mutableStateOf<Pair<String, List<Video>>?>(null) }
    var showTrailer by remember(id) { mutableStateOf(false) }
    val handleEpisodeMark: (List<Video>, Boolean) -> Unit = { videos, watched ->
        val single = if (!watched) videos.singleOrNull() else null
        when {
            single != null -> {
                if (vm.setWatched(single, false, app::say)) {
                    val epTag = single.episode?.let { "E${it.toString().padStart(2, '0')}" }
                        ?: single.title.ifBlank { "episode" }
                    app.sayWithUndo("Marked $epTag unwatched") {
                        vm.setWatched(single, true, app::say)
                    }
                }
            }
            !watched && videos.size > 1 -> {
                val seasonsIn = videos.mapNotNull { it.season }.distinct()
                val label = when {
                    seasonsIn.size == 1 && seasonsIn.single() == 0 -> "Specials"
                    seasonsIn.size == 1 -> "Season ${seasonsIn.single()}"
                    else -> "whole show"
                }
                pendingUnwatch = label to videos
            }
            else -> vm.setWatched(videos, watched, app::say)
        }
    }
    var seasonPlan by remember(id) { mutableStateOf<AppViewModel.SeasonDownloadPlan?>(null) }
    val detailScope = rememberCoroutineScope()
    val detailContext = LocalPlatformContext.current
    var libraryWatchedIds by remember(id) { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(state.meta?.id, state.episodes) {
        val m = state.meta ?: return@LaunchedEffect
        ImagePrefetch.warmBackdrop(detailContext, m.background)
        if (state.episodes.isNotEmpty()) {
            ImagePrefetch.warmEpisodes(detailContext, state.episodes.take(6).map { it.thumbnail }, limit = 6)
        }
    }
    val offlineLib by app.offline.collectAsStateWithLifecycle()
    LaunchedEffect(id) {
        val core = runCatching { CoreProvider.await() }.getOrNull() ?: return@LaunchedEffect
        suspend fun reloadWatched() {
            val ids = runCatching {
                withContext(ioDispatcher) { core.library().filter { it.timesWatched > 0 }.mapTo(HashSet()) { it.id } }
            }.getOrDefault(emptySet())
            libraryWatchedIds = ids
        }
        reloadWatched()
        core.events.collect { ev ->
            if (ev is CoreEvent.LibraryChanged) reloadWatched()
        }
    }
    LaunchedEffect(state.meta?.id, kind, state.fromDevice, state.isCollection, state.meta?.videos?.size) {
        val m = state.meta ?: return@LaunchedEffect
        if (state.channel) return@LaunchedEffect
        val addonUrls = runCatching {
            withContext(ioDispatcher) {
                CoreProvider.await().addons()
                    .filter { "meta" in it.resources || "catalog" in it.resources }
                    .map { it.transportUrl }
            }
        }.getOrDefault(emptyList())
        if (state.isCollection && m.videos.isNotEmpty()) {
            movieCollection = io.github.sudiptasn.streamshelf.platform.MovieCollectionInfo(
                name = m.name,
                movies = m.videos.map { v ->
                    io.github.sudiptasn.streamshelf.platform.CollectionMovie(
                        id = v.id,
                        kind = "movie",
                        name = v.title,
                        year = v.released?.take(4)?.toIntOrNull(),
                        poster = v.thumbnail ?: m.poster,
                        released = v.released,
                    )
                },
            )
        } else if (m.kind == "movie" && !state.fromDevice) {
            movieCollection = runCatching {
                val anchorYr = m.year ?: m.releaseInfo?.take(4)?.toIntOrNull()
                Platform.current.fetchMovieCollection(m.id, m.name, addonUrls, anchorYear = anchorYr)
            }.getOrNull()?.also { found ->
                CollectionContext.remember(m.id, found.name)
                found.movies.forEach { CollectionContext.remember(it.id, found.name) }
            }
        }
        similar = runCatching {
            Platform.current.fetchSimilarTitles(m.id, m.kind, m.genres, m.year ?: m.releaseInfo?.take(4)?.toIntOrNull(), addonUrls)
        }.getOrDefault(emptyList())
    }

    // The details could not be loaded (no connection): when the connection is back they are
    // asked for again, without a tap on "Try again". The core hears of the connection on a path
    // of its own and a new network needs a moment, so: a short wait, and one more try if the
    // first one was too early. Not more: an error that stays is shown with its button.
    val online by app.online.collectAsStateWithLifecycle()
    LaunchedEffect(online, vm) {
        if (!online) return@LaunchedEffect
        for (wait in longArrayOf(500, 3_000)) {
            delay(wait)
            if (!vm.retryFailed()) break
            vm.state.first { !it.loading }
        }
    }

    // The player opens only while this screen is in front: a stream that becomes ready later
    // (an addon that is slow to answer) must not start an activity from the background or pop up
    // when the user comes back. Leaving the screen stops the wait, and it stops it at once (on
    // pause, where taking requests ends too): a link that became ready between pause and stop
    // would otherwise wait for the return and open the player then.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(streams, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            streams.playRequests.collect { PlayerLauncher.play(it) }
        }
    }
    LifecycleResumeEffect(streams) {
        onPauseOrDispose { streams.cancelPlay() }
    }

    // Until the details are there, the page shows what the tapped poster said ([ready] is false).
    val ready = state.meta != null
    val meta = state.meta ?: state.hint.takeIf { state.loading }
    // (Of the downloads only this title's: the list changes twice a second while one runs.)
    val downloads by rememberDownloads(app, meta?.id) { it.metaId == meta?.id }

    // The player was closed with "Other streams" on its error screen: the sheet opens for that
    // video, if this is its title's page. Else (a radio's, or the small window's, while this title
    // is looked at) its own page opens over this one and takes the request.
    val otherStreams by PlayerLauncher.otherStreamsRequest.collectAsStateWithLifecycle()
    val noDetails = state.meta == null && !state.loading
    LaunchedEffect(otherStreams, state.meta?.id, noDetails) {
        val wanted = otherStreams ?: return@LaunchedEffect
        val shown = vm.state.value.meta
        if (wanted.metaId != id && wanted.metaId != shown?.id) {
            if (shown != null || noDetails) onOtherTitle(wanted.kind, wanted.metaId)
            return@LaunchedEffect
        }
        if (shown == null) return@LaunchedEffect
        if (vm.state.value.channel) {
            streams.open(channelTargetOf(shown))
        } else {
            val series = vm.state.value.isSeries
            val col = if (!series) (movieCollection?.name ?: CollectionContext.get(shown.id)) else null
            val video = shown.videos.firstOrNull { it.id == wanted.videoId }
            if (!series || video != null) streams.open(targetOf(shown, video.takeIf { series }, collection = col))
        }
        PlayerLauncher.otherStreamsShown()
    }
    // Left before its details came: the wish is over, and does not open this page again later.
    DisposableEffect(id) {
        onDispose { if (PlayerLauncher.otherStreamsRequest.value?.metaId == id) PlayerLauncher.otherStreamsShown() }
    }
    // A stremio:// link to one video of this title: its list of streams opens.
    val linked by AppLinks.video.collectAsStateWithLifecycle()
    LaunchedEffect(linked, state.meta?.id) {
        val wanted = linked?.takeIf { it.metaId == id } ?: return@LaunchedEffect
        val shown = vm.state.value.meta ?: return@LaunchedEffect
        val series = vm.state.value.isSeries
        val video = shown.videos.firstOrNull { it.id == wanted.videoId }
        video?.season?.let(vm::selectSeason)
        val col = if (!series) (movieCollection?.name ?: CollectionContext.get(shown.id)) else null
        if (vm.state.value.channel) { if (wanted.streams) streams.open(channelTargetOf(shown)) }
        else if (wanted.streams && (!series || video != null)) streams.open(targetOf(shown, video.takeIf { series }, collection = col))
        AppLinks.video.value = null
    }

    when {
        meta == null && state.loading -> if (onTv) Show(null, Plan.Film) else BlankPage(kind, onBack)
        meta == null -> Column(Modifier.fillMaxSize()) {
            // (Its name and picture, known from the page before, would stand behind the message.)
            if (onTv) Show(null, Plan.Dark) else ScreenHeader("", onBack = onBack)
            MessageBox(Icons.Rounded.CloudOff, "Could not open this title", detail = if (onTv) state.error?.let(::asSentence) else state.error, actionLabel = "Try again", onAction = { vm.load() })
        }
        else -> {
            val queueByVideo = remember(downloads, meta.id) { downloads.associateBy { it.videoId } }
            val isSeries = state.isSeries
            // What the big button plays: the movie, or the episode in progress (else the first one).
            val primaryEpisode = state.primaryEpisode
            val primaryId = state.primaryVideoId
            val primaryOffline = primaryId?.let { vid ->
                offlineFiles[offlineKey(meta.id, vid)] ?: localLibrary.findMatch(
                    metaId = meta.id,
                    title = meta.name,
                    isSeries = isSeries,
                    season = primaryEpisode?.season,
                    episode = primaryEpisode?.episode,
                    year = meta.year ?: meta.releaseInfo?.take(4)?.toIntOrNull(),
                )?.let { OfflineFile("local:${it.uri}", it.uri) }
            }
            val primaryQueued = primaryId?.let(queueByVideo::get)
            val canPlay = ready && !state.isCollection && (!isSeries || primaryEpisode != null)
            val starting = primaryId != null && streamsState.directVideoId == primaryId
            // A download plays from the device, and a video played before starts with the stream
            // it was played with. The streams sheet is then one tap further ("Other streams").
            val effectiveCollection = if (!isSeries) (movieCollection?.name ?: CollectionContext.get(meta.id)) else null
            val canWatchActive = primaryOffline == null && primaryQueued != null &&
                (primaryQueued.state == DownloadState.DOWNLOADING || (primaryQueued.state == DownloadState.PAUSED && primaryQueued.downloadedBytes > 0L))
            val direct = primaryOffline != null || canWatchActive || (primaryId != null && state.directVideoId == primaryId)
            val playPrimary = if (state.channel) ({ streams.startChannel(channelTargetOf(meta), atOnce = onTv) }) else ({
                val target = targetOf(meta, primaryEpisode, collection = effectiveCollection)
                when {
                    primaryOffline != null -> PlayerLauncher.play(offlineRequest(target, primaryOffline))
                    canWatchActive && primaryQueued != null -> app.playActiveDownload(primaryQueued)
                    else -> streams.resume(target)
                }
            })
            // The download button: the app picks the stream (Settings > Smart download). If none
            // fits, the streams sheet opens for the user to pick one, unless the page was left.
            val download = { video: Video? ->
                val target = targetOf(meta, video, collection = effectiveCollection)
                app.smartDownload(target.snapshot, meta.runtime) { reason ->
                    if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && streams.state.value.target == null) {
                        streams.open(target, notice = reason)
                    } else {
                        app.say("${episodeCode(video?.season, video?.episode) ?: target.title} was not downloaded. ${reason ?: "No streams were found."}")
                    }
                }
            }
            // The page is the saved copy of a download (offline): only what plays from the
            // device is offered; the library, watched marks and other streams need the addons.
            val fromDevice = state.fromDevice
            // How far the video Resume continues is, and what is left of it.
            val resumeMs = if (isSeries) meta.resumePositionMs.takeIf { primaryEpisode?.id == meta.resumeVideoId } ?: 0 else meta.resumePositionMs
            val resumeLeft = if (resumeMs > 0 && state.resumeDurationMs > resumeMs) state.resumeDurationMs - resumeMs else 0
            // A channel that has its programme in the list of videos.
            val onNow = remember(meta, state.channel) { if (state.channel) meta.onNow(Clock.System.now()) else null }
            val list = rememberLazyListState()
            val remote = rememberRemotePlace()
            val light = rememberPulse(moving = !ready)
            // One moment for all rows: what is out does not change while the page is looked at.
            val now = remember(meta.id) { Clock.System.now() }
            val notOut = remember(state.episodes, now) { state.episodes.filter { it.notOutYet(meta.videos, now) }.mapTo(HashSet()) { it.id } }
            val listNext = canPlay && !direct && online && !fromDevice && !state.channel && !state.isCollection
            LaunchedEffect(primaryId, listNext) {
                if (!listNext) return@LaunchedEffect
                delay(PREPARES_AFTER_MS)
                val target = targetOf(vm.state.value.meta ?: return@LaunchedEffect, primaryEpisode, collection = effectiveCollection)
                if (!target.notOut) streams.prepare(target)
            }
            DisposableEffect(streams) { onDispose { streams.dropPrepared() } }
            val label = if (!isSeries) {
                val start = if (Kinds.isSoundOnly(meta.kind) || LiveTitles.shared.of(meta.id)?.sound == true) "Listen" else "Watch"
                when {
                    state.channel -> start
                    meta.resumePositionMs > 0 && primaryOffline != null -> "Resume local"
                    meta.resumePositionMs > 0 -> "Resume"
                    primaryOffline != null && fromDevice -> "Play download"
                    primaryOffline != null -> "Play local file"
                    else -> start
                }
            } else {
                val verb = when {
                    primaryEpisode != null && primaryEpisode.id == meta.resumeVideoId && primaryOffline != null -> "Resume local"
                    primaryEpisode != null && primaryEpisode.id == meta.resumeVideoId -> "Resume"
                    primaryOffline != null -> "Play local"
                    else -> "Play"
                }
                listOfNotNull(verb, if (onTv) episodeWords(primaryEpisode?.season, primaryEpisode?.episode) else episodeCode(primaryEpisode?.season, primaryEpisode?.episode)).joinToString(" ")
            }
            val actions = if (fromDevice) emptyList() else buildList {
                add(
                    TitleAction(
                        "Library", if (onTv) (if (state.inLibrary) House.libraryOn else House.library) else if (state.inLibrary) Icons.Rounded.Check else Icons.Rounded.Add, if (state.inLibrary) Palette.Amber else Palette.TextDim,
                        state = if (state.inLibrary) "In your library" else "Not in your library", does = if (state.inLibrary) "Remove from the library" else "Add to the library",
                        enabled = !state.libraryBusy,
                    ) { vm.toggleLibrary(app::say) },
                )
                if (state.channel) {
                    if (onTv && canPlay) add(TitleAction("Streams", Icons.AutoMirrored.Rounded.List, spoken = "Other versions") { streams.open(channelTargetOf(meta)) })
                    return@buildList
                }
                // A film has no episode row to carry its download and its mark.
                if (!isSeries && !state.isCollection) {
                    if (canPlay && primaryId != null) add(
                        downloadAction(
                            arrowState(primaryQueued.takeIf { primaryOffline == null }, done = primaryOffline != null, starting = offlineKey(meta.id, primaryId) in picking),
                            onDownload = { download(null) },
                            onPress = { primaryQueued?.let { app.pressDownload(it.id) } },
                            onShow = onOpenDownloads,
                            menu = downloadActions(app, primaryQueued.takeIf { primaryOffline == null }),
                        ),
                    )
                    // Played again part of the way (Resume): in progress, not watched.
                    // The mark settles it (and ends the Resume).
                    val watched = state.movieWatched && meta.resumePositionMs <= 0
                    add(
                        TitleAction(
                            "Watched", if (watched) Icons.Rounded.CheckCircle else Icons.Rounded.CheckCircleOutline, if (watched) Palette.Amber else Palette.TextDim,
                            state = if (watched) "Watched" else "Not watched", does = if (watched) "Mark as not watched" else "Mark as watched",
                        ) { vm.setWatched(null, !watched, app::say) },
                    )
                }
                if (isSeries && meta.videos.isNotEmpty()) {
                    val allReleased = meta.videos.filter { it.season != 0 && !it.notOutYet(meta.videos, now) }
                    val showWatched = allReleased.isNotEmpty() && allReleased.all { it.watched }
                    add(
                        TitleAction(
                            "Watched",
                            if (showWatched) Icons.Rounded.CheckCircle else Icons.Rounded.CheckCircleOutline,
                            if (showWatched) Palette.Amber else Palette.TextDim,
                            state = if (showWatched) "All watched" else "Batch watch",
                            does = "Mark season or whole show watched",
                        ) { watchedDialog = true },
                    )
                }
                meta.trailerUrl?.let { trailer ->
                    val inlineId = if (!onTv) extractYouTubeId(trailer) else null
                    if (inlineId != null) {
                        add(
                            TitleAction(
                                if (showTrailer) "Hide trailer" else "Trailer",
                                Icons.Rounded.Movie,
                                if (showTrailer) Palette.Amber else Palette.TextDim,
                                state = if (showTrailer) "Playing inline" else "Preview inline",
                                does = if (showTrailer) "Hide inline trailer preview" else "Play trailer inline",
                            ) { showTrailer = !showTrailer },
                        )
                    } else {
                        add(TitleAction("Trailer", Icons.Rounded.Movie, spoken = "Trailer. Opens ${placeOf(trailer)}") { if (!uriHandler.openOutside(trailer)) app.say("No app can open the trailer") })
                    }
                }
                // The last: whether it is there turns out a moment later.
                if (canPlay && direct) add(TitleAction("Streams", Icons.AutoMirrored.Rounded.List, spoken = "Other streams") { streams.open(targetOf(meta, primaryEpisode, collection = effectiveCollection)) })
            }
            // (Online: its addon does not answer, or no longer knows the title.)
            val why = if (!fromDevice) null else if (online) "Could not load the details." else "You are offline."
            // Offline, a downloaded episode (or active download) plays at once.
            val openEpisode = { video: Video ->
                val file = offlineFiles[offlineKey(meta.id, video.id)]
                    ?: localLibrary.findMatch(
                        metaId = meta.id, title = meta.name, isSeries = true,
                        season = video.season, episode = video.episode,
                        year = meta.year ?: meta.releaseInfo?.take(4)?.toIntOrNull(),
                    )?.let { OfflineFile("local:${it.uri}", it.uri) }
                val queued = queueByVideo[video.id]
                val watchQueued = file == null && queued != null &&
                    (queued.state == DownloadState.DOWNLOADING || (queued.state == DownloadState.PAUSED && queued.downloadedBytes > 0L))
                when {
                    file != null && (fromDevice || !online) -> PlayerLauncher.play(offlineRequest(targetOf(meta, video), file))
                    watchQueued && queued != null && (fromDevice || !online) -> app.playActiveDownload(queued)
                    else -> streams.open(targetOf(meta, video))
                }
            }
            val fetchEpisode = { video: Video ->
                val item = queueByVideo[video.id]
                if (item == null) download(video) else app.pressDownload(item.id)
            }
            val seasonRowState = rememberLazyListState()
            var seasonScrolledOnce by remember(meta.id) { mutableStateOf(false) }
            if (onTv) TvTitle(
                meta, meta.front(state.backdrop, onNow, resumeLeft.takeIf { it > 0 && !isSeries && !state.channel }?.let { formatEta(it / 1000) }), ready,
                play = if (canPlay) PlayState(label, starting, if (resumeLeft > 0 && !state.channel) resumeMs.toFloat() / state.resumeDurationMs else 0f, resumeLeft.takeIf { it > 0 && isSeries }?.let { formatEta(it / 1000) }, playPrimary) else null,
                actions, why, state.seasons, state.season, vm::selectSeason, state.episodes, primaryEpisode,
                stateOf = { video ->
                    val out = video.id !in notOut
                    val file = offlineFiles[offlineKey(meta.id, video.id)]
                    val queued = queueByVideo[video.id]
                    val day = remember(video.released, now) { releasedAt(video.released)?.let { (if (it > now) "Out " else "") + releaseDay(it, now, DeviceOffset).let { day -> if (day.last().isDigit()) day.substringAfter(' ') else day } } } ?: if (out) null else "Not out yet"
                    val note = when {
                        file != null -> "Downloaded"
                        queued == null -> if (video.watched) "Watched" else null
                        queued.state == DownloadState.FAILED -> "Download failed"
                        queued.state == DownloadState.PAUSED -> "Download paused"
                        else -> "Downloading ${(queued.progress * 100).toInt()}%"
                    }
                    val fetch = if (fromDevice || !out || file != null) null else when (queued?.state) {
                        null -> "Download"
                        DownloadState.FAILED -> "Retry the download"
                        DownloadState.PAUSED -> "Resume the download"
                        else -> "Pause the download"
                    }
                    val icon = when (queued?.state) {
                        null -> House.download
                        DownloadState.FAILED -> House.retry
                        DownloadState.PAUSED -> House.play
                        else -> House.pause
                    }
                    val cancel = queued?.takeIf { fetch != null }?.let { item ->
                        RowAction("Cancel the download", danger = true, icon = House.close) { app.askCancel(item) }
                    }
                    val marks = remember(meta.videos, video) { if (fromDevice) emptyList() else markChoices(meta.videos, video, now) }
                    EpisodeState(
                        day, note, !out,
                        listOfNotNull(fetch?.let { RowAction(it, icon = icon) { fetchEpisode(video) } }, cancel) +
                            (if (out || video.watched) marks else emptyList()).map { RowAction(it.label, icon = House.watched) { handleEpisodeMark(it.videos, it.watched) } },
                        blurSpoiler = feedPrefs.blurUnwatchedThumbs && !video.watched && !video.thumbnail.isNullOrBlank(),
                    )
                },
                onEpisode = openEpisode,
                similar = similar,
                onOtherTitle = onOtherTitle,
            ) else
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 32.dp)) {
                item(key = "hero", contentType = "hero") {
                    Hero(meta, state.backdrop, waiting = !ready, onBack, state.channel, vm::backdropFailed) { if (list.firstVisibleItemIndex > 0) 1f else list.firstVisibleItemScrollOffset / it }
                }
                if (why != null) {
                    item(key = "saved", contentType = "saved") {
                        Row(
                            Modifier.padding(horizontal = PageSide, vertical = 4.dp).fillMaxWidth().clip(MaterialTheme.shapes.medium)
                                .background(Palette.Slate).padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = Palette.TextDim, modifier = Modifier.size(18.dp))
                            Text(
                                why,
                                style = MaterialTheme.typography.bodySmall, color = Palette.TextDim,
                            )
                        }
                    }
                }
                item(key = "actions", contentType = "actions") {
                    // As high as the buttons that take its place.
                    if (!ready) BlankActions(if (kind == "series") 2 else 4, Modifier.pulse(light).loading())
                    // (With the title over them.)
                    else Column(Modifier.fillMaxWidth().wholeInView(above = heroHeight())) {
                        if (canPlay) {
                            Button(
                                onClick = playPrimary, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.remotePlace(remote, "watch", first = true).padding(horizontal = PageSide, vertical = 8.dp).widthIn(max = ActionsWidth).fillMaxWidth().heightIn(min = BigButtonHeight),
                            ) {
                                if (starting) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, color = LocalContentColor.current, modifier = Modifier.size(20.dp))
                                } else {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(24.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (canPlay && resumeLeft > 0 && !state.channel) {
                            // Where Resume picks up: how far, and how much is left.
                            Row(
                                Modifier.padding(horizontal = PageSide).padding(bottom = 6.dp).widthIn(max = ActionsWidth).fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                RoundProgress(resumeMs.toFloat() / state.resumeDurationMs, Modifier.weight(1f), color = Palette.Amber, height = 4.dp)
                                Text(formatEta(resumeLeft / 1000), style = MaterialTheme.typography.labelSmall, color = Palette.TextDim, maxLines = 1)
                            }
                        }
                        if (!fromDevice) TitleActions(actions)
                    }
                }
                if (onNow != null) {
                    item(key = "now", contentType = "now") {
                        Column(Modifier.padding(horizontal = PageSide, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("On now: ${onNow.title}", style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            onNow.next?.let { Text("Next: $it", style = MaterialTheme.typography.bodySmall, color = Palette.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                }
                val trailerUrl = meta.trailerUrl
                val inlineTrailerId = trailerUrl?.let(::extractYouTubeId)
                if (inlineTrailerId != null && trailerUrl != null) {
                    item(key = "trailer", contentType = "trailer") {
                        AnimatedVisibility(visible = showTrailer) {
                            InlineTrailerPlayer(
                                videoId = inlineTrailerId,
                                title = meta.name,
                                modifier = Modifier
                                    .padding(horizontal = PageSide, vertical = 8.dp)
                                    .clip(RoundedCornerShape(20.dp)),
                                onClose = { showTrailer = false },
                                onOpenOutside = { if (!uriHandler.openOutside(trailerUrl)) app.say("No app can open the trailer") },
                            )
                        }
                    }
                }
                item(key = "about", contentType = "about") {
                    if (ready || !meta.description.isNullOrBlank()) About(meta) else BlankAbout(Modifier.pulse(light))
                }
                if (!ready && kind == "series") item(key = "blank", contentType = "blank") { BlankEpisodes(Modifier.pulse(light)) }
                if (state.seasons.size > 1 || (state.seasons.size == 1 && state.episodes.isNotEmpty())) {
                    item(key = "seasons", contentType = "seasons") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LaunchedEffect(state.season, state.seasons) {
                                val idx = state.seasons.indexOf(state.season)
                                if (idx >= 0) {
                                    if (seasonScrolledOnce) seasonRowState.animateScrollToItem(idx)
                                    else {
                                        seasonRowState.scrollToItem(idx)
                                        seasonScrolledOnce = true
                                    }
                                }
                            }
                            LazyRow(
                                state = seasonRowState,
                                contentPadding = PaddingValues(start = PageSide, end = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                items(state.seasons, key = { it }) { season ->
                                    FilterChip(
                                        selected = season == state.season,
                                        onClick = { vm.selectSeason(season) },
                                        label = { Text(if (season == 0) "Specials" else "Season $season") },
                                        colors = amberChip(),
                                    )
                                }
                            }
                            val curSeason = state.season
                            if (!fromDevice && curSeason != null && state.episodes.isNotEmpty()) {
                                val seasonReleased = state.episodes.filter { it.id !in notOut }
                                val seasonAllWatched = seasonReleased.isNotEmpty() && seasonReleased.all { it.watched }
                                FilterChip(
                                    selected = seasonAllWatched,
                                    onClick = {
                                        if (seasonAllWatched) {
                                            val toUnwatch = state.episodes.filter { it.watched }
                                            val seasonLabel = if (curSeason == 0) "Specials" else "Season $curSeason"
                                            if (toUnwatch.isNotEmpty()) pendingUnwatch = seasonLabel to toUnwatch
                                        } else {
                                            val toMark = seasonReleased.filter { !it.watched }
                                            if (toMark.isNotEmpty()) vm.setWatched(toMark, true, app::say)
                                            else app.say("No released episodes in this season yet")
                                        }
                                    },
                                    label = {
                                        Icon(
                                            if (seasonAllWatched) Icons.Rounded.CheckCircle else Icons.Rounded.CheckCircleOutline,
                                            contentDescription = if (seasonAllWatched) "Mark season unwatched" else "Mark season watched",
                                            tint = if (seasonAllWatched) Palette.Amber else Palette.TextDim,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    modifier = Modifier.padding(end = 6.dp),
                                )
                                val busy = "${meta.id}|S$curSeason" in seasonBusy
                                FilterChip(
                                    selected = false,
                                    enabled = !busy,
                                    onClick = {
                                        detailScope.launch {
                                            val plan = app.inspectSeasonDownload(meta, curSeason, state.episodes, notOut)
                                            if (plan != null) seasonPlan = plan
                                        }
                                    },
                                    label = {
                                        Text(
                                            if (busy) "Scanning…" else "↓ S${curSeason.toString().padStart(2, '0')}",
                                            maxLines = 1,
                                        )
                                    },
                                    modifier = Modifier.padding(end = PageSide),
                                )
                            }
                        }
                    }
                }
                items(state.episodes, key = { it.id }, contentType = { "episode" }) { video ->
                    val file = offlineFiles[offlineKey(meta.id, video.id)] ?: localLibrary.findMatch(
                        metaId = meta.id,
                        title = meta.name,
                        isSeries = true,
                        season = video.season,
                        episode = video.episode,
                        year = meta.year ?: meta.releaseInfo?.take(4)?.toIntOrNull(),
                    )?.let { OfflineFile("local:${it.uri}", it.uri) }
                    EpisodeRow(
                        video = video,
                        now = now,
                        notOut = video.id in notOut,
                        showPicture = meta.background ?: meta.poster,
                        queued = queueByVideo[video.id],
                        offline = file,
                        onClick = { openEpisode(video) },
                        watchedCheck = if (fromDevice) null else ({ WatchedCheck(video, { vm.state.value.meta?.videos.orEmpty() }, handleEpisodeMark, size = 36.dp) }),
                        picking = offlineKey(meta.id, video.id) in picking,
                        onDownload = if (fromDevice) null else ({ fetchEpisode(video) }),
                        downloadMenu = if (fromDevice) emptyList() else downloadActions(app, queueByVideo[video.id].takeIf { file == null }),
                        blurSpoiler = feedPrefs.blurUnwatchedThumbs && !video.watched && !video.thumbnail.isNullOrBlank(),
                    )
                }
                val activeCollection = movieCollection
                if (!fromDevice && activeCollection != null && activeCollection.movies.isNotEmpty()) {
                    item(key = "collection", contentType = "collection") {
                        val allDownloads by app.downloads.collectAsStateWithLifecycle()
                        val queuedMetaIds = remember(allDownloads) { allDownloads.map { it.metaId }.toSet() }
                        val watchedMetaIds = remember(libraryWatchedIds, offlineLib, state.movieWatched, meta.id) {
                            buildSet {
                                addAll(libraryWatchedIds)
                                offlineLib?.movies?.forEach { if (it.watched) add(it.metaId) }
                                if (state.movieWatched && !state.isCollection) add(meta.id)
                            }
                        }
                        MovieCollectionSection(
                            collection = activeCollection,
                            currentMetaId = if (state.isCollection) "" else meta.id,
                            offlineFiles = offlineFiles,
                            localLibrary = localLibrary,
                            queuedMetaIds = queuedMetaIds,
                            watchedMetaIds = watchedMetaIds,
                            busy = activeCollection.name in collectionBusy,
                            onOpenMovie = onOtherTitle,
                            onDownloadCollection = { selected -> app.downloadCollection(activeCollection.name, selected) },
                        )
                    }
                }
                if (similar.isNotEmpty()) {
                    item(key = "more_like_this", contentType = "mlt") {
                        MoreLikeThisSection(items = similar, onOpen = onOtherTitle)
                    }
                }
            }
            // The page does not run into the clock when it is scrolled.
            Box(
                Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).drawBehind {
                    val scrolled = if (list.firstVisibleItemIndex > 0) 1f else (list.firstVisibleItemScrollOffset / 96.dp.toPx()).coerceAtMost(1f)
                    drawRect(Palette.Ink, alpha = 0.9f * scrolled)
                },
            )
        }
    }

    val dMeta = state.meta
    if (watchedDialog && dMeta != null && state.isSeries && !state.fromDevice) {
        val dNow = remember(dMeta.id) { Clock.System.now() }
        val seasonLabel = state.season?.let { if (it == 0) "Specials" else "Season $it" }
        val seasonReleased = state.episodes.filter { !it.notOutYet(dMeta.videos, dNow) }
        val seasonOpen = seasonReleased.filter { !it.watched }
        val seasonDone = state.episodes.filter { it.watched }
        val allReleased = dMeta.videos.filter { it.season != 0 && !it.notOutYet(dMeta.videos, dNow) }
        val showOpen = allReleased.filter { !it.watched }
        val showDone = dMeta.videos.filter { it.season != 0 && it.watched }
        AlertDialog(
            onDismissRequest = { watchedDialog = false },
            containerColor = Palette.DialogSurface,
            title = { Text("Watched status") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (seasonLabel != null && seasonOpen.isNotEmpty()) {
                        BatchWatchedOption("Mark $seasonLabel as watched", "${seasonOpen.size} episodes") {
                            watchedDialog = false
                            vm.setWatched(seasonOpen, true, app::say)
                        }
                    }
                    if (seasonLabel != null && seasonDone.isNotEmpty()) {
                        BatchWatchedOption("Mark $seasonLabel as unwatched", "${seasonDone.size} episodes") {
                            watchedDialog = false
                            pendingUnwatch = seasonLabel to seasonDone
                        }
                    }
                    if (showOpen.isNotEmpty()) {
                        BatchWatchedOption("Mark whole show as watched", "${showOpen.size} released episodes") {
                            watchedDialog = false
                            vm.setWatched(showOpen, true, app::say)
                        }
                    }
                    if (showDone.isNotEmpty()) {
                        BatchWatchedOption("Mark whole show as unwatched", "${showDone.size} episodes") {
                            watchedDialog = false
                            pendingUnwatch = "whole show" to showDone
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { watchedDialog = false }) { Text("Close", color = shade(Palette.TextDim)) }
            },
        )
    }

    val confirmUnwatch = pendingUnwatch
    if (confirmUnwatch != null) {
        val (targetLabel, targetVideos) = confirmUnwatch
        val count = targetVideos.size
        AlertDialog(
            onDismissRequest = { pendingUnwatch = null },
            containerColor = Palette.DialogSurface,
            title = { Text("Mark $targetLabel as unwatched?") },
            text = {
                Text("This clears watched status for $count ${if (count == 1) "episode" else "episodes"}.")
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingUnwatch = null
                    vm.setWatched(targetVideos, false, app::say)
                }) {
                    Text("Unwatch", color = shade(Palette.Rose))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingUnwatch = null }) {
                    Text("Cancel", color = shade(Palette.TextDim))
                }
            },
        )
    }

    val activeSeasonPlan = seasonPlan
    if (activeSeasonPlan != null) {
        AlertDialog(
            onDismissRequest = { seasonPlan = null },
            containerColor = Palette.DialogSurface,
            title = { Text("Download Season ${activeSeasonPlan.season}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${activeSeasonPlan.todo.size} ${if (activeSeasonPlan.todo.size == 1) "episode" else "episodes"} to queue.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.TextDim,
                    )
                    if (activeSeasonPlan.packs.isNotEmpty()) {
                        Text("Season packs found", style = MaterialTheme.typography.labelMedium, color = Palette.Amber)
                        activeSeasonPlan.packs.take(3).forEach { pack ->
                            val details = listOfNotNull(
                                pack.uploader,
                                pack.resolution,
                                pack.sizeBytes?.let { io.github.sudiptasn.streamshelf.ui.common.formatBytes(it) },
                                pack.seeders?.let { "$it seeders" },
                                pack.addonName,
                            ).joinToString(" · ")
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Palette.SlateHigh)
                                    .clickable {
                                        seasonPlan = null
                                        app.queueSeasonPlan(activeSeasonPlan, chosenPackHash = pack.infoHash, pinnedUploader = pack.uploader)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(pack.label, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), color = Palette.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(details, style = MaterialTheme.typography.labelSmall, color = Palette.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "Pick files in torrent →",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Palette.Amber,
                                    modifier = Modifier.clickable {
                                        seasonPlan = null
                                        AppLinks.openMagnet(pack.magnetUri)
                                    },
                                )
                            }
                        }
                    } else {
                        Text(
                            "No season pack found across your addons — pick a consistent uploader or auto mode.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Palette.TextDim,
                        )
                    }
                    activeSeasonPlan.uploaders.take(3).forEach { uploader ->
                        BatchWatchedOption("Consistent uploader: $uploader", "Match $uploader across episodes when healthy") {
                            seasonPlan = null
                            app.queueSeasonPlan(activeSeasonPlan, pinnedUploader = uploader)
                        }
                    }
                    BatchWatchedOption("Auto best (episode by episode)", "Honors your uploader order & quality limits") {
                        seasonPlan = null
                        app.queueSeasonPlan(activeSeasonPlan)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { seasonPlan = null }) { Text("Cancel", color = shade(Palette.TextDim)) }
            },
        )
    }

    StreamsSheet(app, streams, onOpenDownloads = {
        streams.close()
        onOpenDownloads()
    })
}

private const val PREPARES_AFTER_MS = 1_200L

private val EPISODIC_KINDS = setOf("series", "anime", "tv")
private val COLLECTION_MOVIE_ITEM_ID = Regex("""^(?:tt\d+|(?:tmdb|imdb):\d+)$""", RegexOption.IGNORE_CASE)

/** Detects collection pages so addons returning movie lists under S01 never render as TV seasons, while protecting non-series episodic addons (anime/tv/other). */
internal fun isCollectionMeta(meta: MetaDetail): Boolean =
    meta.kind.contains("collection", ignoreCase = true) ||
        meta.id.contains("collection", ignoreCase = true) ||
        meta.id.startsWith("tmdb.col", ignoreCase = true) ||
        meta.id.startsWith("col:", ignoreCase = true) ||
        (meta.kind.lowercase() !in EPISODIC_KINDS && meta.videos.size >= 2 && (
            meta.videos.all { COLLECTION_MOVIE_ITEM_ID.matches(it.id) } ||
                (meta.kind.equals("movie", ignoreCase = true) && meta.videos.all { !it.id.contains(':') })
            ))

@Composable
private fun BatchWatchedOption(label: String, detail: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = Palette.Text)
        Text(detail, style = MaterialTheme.typography.labelSmall, color = Palette.TextDim)
    }
}

/** What its title card says. A live channel: what is on now. */
private fun MetaDetail.front(backdrop: String?, now: OnNow?, left: String?): Front {
    val seasons = videos.mapNotNull { it.season }.filter { it > 0 }.distinct().size
    return Front(
        id, kind, name.ifBlank { "No title" }, backdrop, poster, logo,
        if (now != null) listOf(now.title) else listOfNotNull(
            releaseInfo?.trimEnd('-', '–') ?: year?.toString(), if (seasons > 0) (if (seasons == 1) "1 season" else "$seasons seasons") else left ?: runtime, genres.firstOrNull(),
        ),
        rating = imdbRating?.takeIf { it.isNotBlank() }, description = now?.next?.let { "Next: $it" } ?: description?.trim(),
    )
}

/** The page of a title of which nothing is known yet. */
@Composable
private fun BlankPage(kind: String, onBack: () -> Unit) {
    val light = rememberPulse()
    Box(Modifier.fillMaxSize().clipToBounds()) {
        Column(Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true).pulse(light).loading()) {
            Box(Modifier.fillMaxWidth().height(heroHeight()).then(if (onTv) Modifier else Modifier.background(Brush.verticalGradient(listOf(Palette.Slate, Palette.Ink)))), contentAlignment = Alignment.BottomStart) {
                Column(Modifier.padding(horizontal = PageSide, vertical = 8.dp)) {
                    BlankLine(MaterialTheme.typography.headlineMedium, 220.dp)
                    BlankLine(MaterialTheme.typography.bodyMedium, 130.dp)
                }
            }
            BlankActions(if (kind == "series") 2 else 4)
            BlankAbout()
            if (kind == "series") BlankEpisodes()
        }
        IconButton(onClick = onBack, modifier = Modifier.statusBarsPadding().padding(horizontal = ButtonSide, vertical = PageTop - 4.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
    }
}

@Composable
private fun BlankAbout(modifier: Modifier = Modifier) = Column(modifier.padding(horizontal = PageSide, vertical = 6.dp)) {
    val lines = if (onTv) LineWidth else (windowDp().width - 40).dp
    BlankLine(MaterialTheme.typography.bodySmall, 150.dp, Modifier.padding(bottom = 8.dp))
    for (part in listOf(0.96f, 1f, 0.9f, 0.5f)) BlankLine(MaterialTheme.typography.bodyMedium, lines * part)
}

@Composable
private fun BlankEpisodes(modifier: Modifier = Modifier) = Column(modifier.padding(top = 8.dp)) {
    Row(Modifier.padding(horizontal = PageSide).height(48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { repeat(2) { Blank(Modifier.size(88.dp, 32.dp)) } }
    repeat(4) {
        Row(Modifier.fillMaxWidth().padding(start = PageSide, end = PageSide - 14.dp, top = 8.dp, bottom = 8.dp).height(EpisodeButtons), Arrangement.spacedBy(12.dp)) {
            Blank(Modifier.width(128.dp).aspectRatio(16f / 9f))
            Column {
                BlankLine(MaterialTheme.typography.titleSmall, 130.dp)
                BlankLine(MaterialTheme.typography.labelSmall, 60.dp)
                BlankLine(MaterialTheme.typography.bodySmall, 150.dp)
            }
        }
    }
}

/** At most 280 dp, and less than half of a low window (a phone on its side), so the description and the buttons are not pushed off the screen. On a television the picture is beside the buttons, and not above them. */
@Composable
private fun heroHeight(): Dp = if (onTv) 196.dp else (windowDp().height * 0.45f).dp.coerceIn(170.dp, 280.dp)

/** As long as lines can be read. */
private val LineWidth: Dp get() = if (onTv) 640.dp else Dp.Unspecified

@Composable
private fun Hero(meta: MetaDetail, backdrop: String?, waiting: Boolean, onBack: () -> Unit, channel: Boolean, onBackdropFailed: () -> Unit, gone: (height: Float) -> Float) {
    val low = windowDp().height < 480 || onTv
    val heroHeight = heroHeight()
    Box(Modifier.fillMaxWidth().height(heroHeight)) {
        val logo = channel || Kinds.hasLogo(meta.kind)
        // Down to the description: the rows of the list that follow lie over it. It has faded when this row has gone, and it with it.
        if (onTv) SidePicture(
            meta.kind, backdrop, meta.poster ?: meta.logo, meta.name,
            Modifier.align(Alignment.TopEnd).wrapContentHeight(Alignment.Top, unbounded = true).fillMaxWidth(0.64f).aspectRatio(16f / 9f)
                .graphicsLayer { alpha = (1f - gone(heroHeight.toPx())).coerceIn(0f, 1f) },
            logo = logo, soft = true, waiting = waiting, foot = true, onFailed = onBackdropFailed,
        ) else WidePicture(
            meta.kind, backdrop, meta.poster ?: meta.logo, meta.name, Modifier.fillMaxSize(), logo = logo,
            soft = true, waiting = waiting, onFailed = onBackdropFailed,
        )
        if (!onTv) Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to Palette.Ink.copy(alpha = 0.4f), 0.35f to Color.Transparent, 1f to Palette.Ink),
            ),
        )
        // Keeps status bar clock and icons readable over any bright or dark backdrop.
        if (!onTv) Box(
            Modifier.fillMaxWidth().height(96.dp).background(
                Brush.verticalGradient(
                    listOf(if (Palette.isLight) Palette.Ink.copy(alpha = 0.65f) else Color(0x99000000), Color.Transparent),
                ),
            ),
        )
        OverPicture(Icons.AutoMirrored.Rounded.ArrowBack, "Back", Modifier.statusBarsPadding().padding(horizontal = ButtonSide, vertical = PageTop - 4.dp), onBack)
        TitleMenu(meta, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(horizontal = ButtonSide, vertical = PageTop - 4.dp))
        Column(Modifier.align(Alignment.BottomStart).then(if (onTv) Modifier.fillMaxWidth(0.6f) else Modifier).padding(horizontal = PageSide, vertical = 8.dp)) {
            Text(meta.name, style = MaterialTheme.typography.headlineMedium, maxLines = if (low) 2 else 3, overflow = TextOverflow.Ellipsis)
            val facts = if (channel) "" else listOfNotNull(
                meta.releaseInfo ?: meta.year?.toString(),
                meta.runtime,
                meta.imdbRating?.takeIf { it.isNotBlank() }?.let { "IMDb $it" },
            ).joinToString("  ·  ")
            if (facts.isNotBlank()) Text(facts, style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim)
        }
    }
}

@Composable
private fun About(meta: MetaDetail) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = PageSide, vertical = 6.dp).widthIn(max = LineWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (meta.genres.isNotEmpty()) {
            Names(meta.genres.take(4), meta.linksOf("genres"), MaterialTheme.typography.bodySmall, Palette.TextFaint, separator = "  ·  ")
        }
        val description = meta.description
        if (!description.isNullOrBlank()) {
            Foldable(description, MaterialTheme.typography.bodyMedium, lines = 4, expanded) { expanded = !expanded }
        }
        if (meta.cast.isNotEmpty()) {
            Names(meta.cast.take(5), meta.linksOf("cast"), MaterialTheme.typography.bodySmall, Palette.TextFaint, label = "Cast: ")
        }
        if (meta.directors.isNotEmpty()) {
            Names(meta.directors.take(3), meta.linksOf("directors", "director"), MaterialTheme.typography.bodySmall, Palette.TextFaint, label = "Director: ")
        }
        val similar = meta.linksOf("similar")
        Names(similar.keys.take(6), similar, MaterialTheme.typography.bodySmall, Palette.TextFaint, label = "Similar: ")
    }
}

/** The arrow and the check of an episode, one above the other. */
private val EpisodeButtons = 100.dp

/**
 * An episode: tap opens the streams. At the end the arrow downloads it (the app picks the
 * stream) and shows how far that is, and the check marks the episode watched or not. One that is
 * [notOut] has nothing to download or to mark yet.
 */
@Composable
private fun EpisodeRow(
    video: Video,
    now: Instant,
    notOut: Boolean,
    /** For an episode without a picture of its own. */
    showPicture: String?,
    queued: DownloadItem?,
    offline: OfflineFile?,
    onClick: () -> Unit,
    watchedCheck: (@Composable () -> Unit)?,
    picking: Boolean,
    onDownload: (() -> Unit)?,
    downloadMenu: List<RowAction> = emptyList(),
    blurSpoiler: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = PageSide, end = PageSide - 6.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(128.dp).aspectRatio(16f / 9f).clip(MaterialTheme.shapes.small)) {
            val number = video.episode?.toString().orEmpty()
            EpisodeArtwork(
                video.thumbnail,
                showPicture,
                number,
                if (blurSpoiler) Modifier.fillMaxSize().blur(16.dp).alpha(0.18f) else Modifier.fillMaxSize(),
                number = number,
            )
            if (blurSpoiler) {
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Spoiler", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = Color.White.copy(alpha = 0.92f))
                }
            }
            if (video.progress > 0f && !video.watched) ThinProgress(video.progress, Modifier.align(Alignment.BottomCenter))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                listOfNotNull(video.episode?.let { "$it." }, video.title).joinToString(" "),
                style = MaterialTheme.typography.titleSmall, color = if (notOut) Palette.TextDim else Palette.Text, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            val day = remember(video.released, now) { releasedAt(video.released)?.let { (if (it > now) "Out " else "") + releaseDay(it, now, DeviceOffset) } } ?: if (notOut) "Not out yet" else null
            if (day != null) Text(day, style = MaterialTheme.typography.labelSmall, color = Palette.TextFaint)
            val overview = video.overview
            if (!overview.isNullOrBlank()) {
                Text(overview, style = MaterialTheme.typography.bodySmall, color = Palette.TextDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (offline == null && queued?.state == DownloadState.FAILED) Text("Download failed", style = MaterialTheme.typography.labelSmall, color = Palette.Rose)
        }
        // Stacked compactly at 36dp each (72dp total = exact 128dp 16:9 thumbnail height) so short
        // descriptions never get padded with dead vertical space or misaligned icons.
        Column(Modifier.width(36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (onDownload != null && (!notOut || queued != null || offline != null)) {
                DownloadArrow(
                    arrowState(queued, done = offline != null, starting = picking),
                    spoken = listOfNotNull(episodeCode(video.season, video.episode), video.title).joinToString(" "),
                    enabled = true, onClick = onDownload, icon = Icons.Rounded.Download, outlined = false,
                    touchSize = 36.dp, menu = rememberRowMenu(downloadMenu),
                )
            }
            if (!notOut || video.watched) watchedCheck?.invoke()
        }
    }
}
