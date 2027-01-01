package io.github.sudiptasn.streamshelf.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.LocalPlatformContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.sudiptasn.streamshelf.bridge.CatalogRow
import io.github.sudiptasn.streamshelf.bridge.CoreEvent
import io.github.sudiptasn.streamshelf.bridge.DiscoverQuery
import io.github.sudiptasn.streamshelf.bridge.LibraryItem
import io.github.sudiptasn.streamshelf.bridge.MetaPreview
import io.github.sudiptasn.streamshelf.bridge.PosterShape
import io.github.sudiptasn.streamshelf.core.CoreProvider
import io.github.sudiptasn.streamshelf.core.ioDispatcher
import io.github.sudiptasn.streamshelf.core.newRequestId
import io.github.sudiptasn.streamshelf.core.userMessage
import io.github.sudiptasn.streamshelf.platform.HomeNetwork
import io.github.sudiptasn.streamshelf.platform.IncognitoState
import io.github.sudiptasn.streamshelf.platform.Platform
import io.github.sudiptasn.streamshelf.ui.AppViewModel
import io.github.sudiptasn.streamshelf.ui.Routes
import io.github.sudiptasn.streamshelf.ui.account.AccountButton
import io.github.sudiptasn.streamshelf.ui.common.StreamShelfMark
import io.github.sudiptasn.streamshelf.ui.addons.AppLinks
import io.github.sudiptasn.streamshelf.ui.addons.Provides
import io.github.sudiptasn.streamshelf.ui.common.Artwork
import io.github.sudiptasn.streamshelf.ui.common.BlankPosterRow
import io.github.sudiptasn.streamshelf.ui.common.DropdownMenuItem
import io.github.sudiptasn.streamshelf.ui.common.FromTop
import io.github.sudiptasn.streamshelf.ui.common.IconButton
import io.github.sudiptasn.streamshelf.ui.common.picturesAheadList
import io.github.sudiptasn.streamshelf.ui.common.picturesAheadRow
import io.github.sudiptasn.streamshelf.ui.common.LocalFloatingBarBottom
import io.github.sudiptasn.streamshelf.ui.common.Menu
import io.github.sudiptasn.streamshelf.ui.common.PageSide
import io.github.sudiptasn.streamshelf.ui.common.PageTop
import io.github.sudiptasn.streamshelf.ui.common.PosterCard
import io.github.sudiptasn.streamshelf.ui.common.PullableMessage
import io.github.sudiptasn.streamshelf.ui.common.RemotePlace
import io.github.sudiptasn.streamshelf.ui.common.RowAction
import io.github.sudiptasn.streamshelf.ui.common.SectionLabel
import io.github.sudiptasn.streamshelf.ui.common.SidePicture
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.common.TextScale
import io.github.sudiptasn.streamshelf.ui.common.ThinProgress
import io.github.sudiptasn.streamshelf.ui.common.Titled
import io.github.sudiptasn.streamshelf.ui.common.WidePicture
import io.github.sudiptasn.streamshelf.ui.common.episodeCode
import io.github.sudiptasn.streamshelf.ui.common.floatingHeaderPadding
import io.github.sudiptasn.streamshelf.ui.common.formatEta
import io.github.sudiptasn.streamshelf.ui.common.hasRemote
import io.github.sudiptasn.streamshelf.ui.common.loading
import io.github.sudiptasn.streamshelf.ui.common.markIn
import io.github.sudiptasn.streamshelf.ui.common.onTv
import io.github.sudiptasn.streamshelf.ui.common.posterThumbUrl
import io.github.sudiptasn.streamshelf.ui.common.posterClick
import io.github.sudiptasn.streamshelf.ui.common.pulse
import io.github.sudiptasn.streamshelf.ui.common.rememberPulse
import io.github.sudiptasn.streamshelf.ui.common.rememberRemotePlace
import io.github.sudiptasn.streamshelf.ui.common.rememberRowMenu
import io.github.sudiptasn.streamshelf.ui.common.remoteFrame
import io.github.sudiptasn.streamshelf.ui.common.remotePlace
import io.github.sudiptasn.streamshelf.ui.common.retryOnReconnect
import io.github.sudiptasn.streamshelf.ui.common.windowDp
import io.github.sudiptasn.streamshelf.ui.detail.TitleCache
import io.github.sudiptasn.streamshelf.ui.settings.FeedState
import io.github.sudiptasn.streamshelf.ui.settings.applyFeedPrefs
import io.github.sudiptasn.streamshelf.ui.episodes.NewMark
import io.github.sudiptasn.streamshelf.ui.icons.Close
import io.github.sudiptasn.streamshelf.ui.icons.CloudOff
import io.github.sudiptasn.streamshelf.ui.icons.Extension
import io.github.sudiptasn.streamshelf.ui.icons.Icons
import io.github.sudiptasn.streamshelf.ui.icons.MoreVert
import io.github.sudiptasn.streamshelf.ui.icons.PlayArrow
import io.github.sudiptasn.streamshelf.ui.icons.Search
import io.github.sudiptasn.streamshelf.ui.theme.Overline
import io.github.sudiptasn.streamshelf.ui.theme.Palette
import io.github.sudiptasn.streamshelf.ui.theme.poster
import io.github.sudiptasn.streamshelf.ui.theme.royalGlass
import io.github.sudiptasn.streamshelf.ui.tv.MessagePage
import io.github.sudiptasn.streamshelf.ui.tv.Plan
import io.github.sudiptasn.streamshelf.ui.tv.PosterWidth
import io.github.sudiptasn.streamshelf.ui.tv.Show
import io.github.sudiptasn.streamshelf.ui.tv.TvBlankHome
import io.github.sudiptasn.streamshelf.ui.tv.TvHome
import io.github.sudiptasn.streamshelf.ui.tv.TvTile
import io.github.sudiptasn.streamshelf.ui.tv.front
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class HomeState(
    /** Nothing to show yet: blank shapes in place of the rows. */
    val loading: Boolean = true,
    /** The catalogs are being asked (rows may be on screen already). */
    val updating: Boolean = true,
    /** The first rows are arriving one by one and more are to come. */
    val filling: Boolean = false,
    val rows: List<CatalogRow> = emptyList(),
    val featured: MetaPreview? = null,
    val featuredItems: List<MetaPreview> = emptyList(),
    val error: String? = null,
    val continueWatching: List<LibraryItem> = emptyList(),
    /** A pull-to-refresh is running (account sync, then the catalogs). */
    val refreshing: Boolean = false,
)

class HomeViewModel : ViewModel() {
    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state
    private var loadJob: Job? = null
    private var reloadJob: Job? = null

    /** Touched on the main thread only, by [loadJob]. */
    private val board = HomeBoard()

    /** Counts the changes of the account and the addons, and how many the rows on the board know of. */
    private var addonsVersion = 0
    private var boardVersion = 0

    /**
     * A login or logout sends several account and addon events in a row: wait until they have
     * all arrived, then load once.
     */
    private fun reloadSoon() {
        addonsVersion++
        // A refresh loads the rows itself when its sync is over.
        if (_state.value.refreshing) return
        reloadJob?.cancel()
        reloadJob = viewModelScope.launch {
            delay(400)
            load()
        }
    }

    init {
        load()
        viewModelScope.launch { HomeNetwork.granted.drop(1).collect { reloadSoon() } }
        viewModelScope.launch {
            val core = runCatching { CoreProvider.await() }.getOrNull() ?: return@launch
            core.events.collect { event ->
                when (event) {
                    is CoreEvent.AddonsChanged, is CoreEvent.AccountChanged -> reloadSoon()
                    is CoreEvent.LibraryChanged -> loadContinueWatching()
                    else -> Unit
                }
            }
        }
    }

    fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch { loadRows() }
    }

    /**
     * Pull-to-refresh: pulls the account (addons, library and progress from other devices) when
     * signed in and [online], then loads the catalogs again. [onError] gets the reason when
     * either fails.
     */
    fun refresh(online: Boolean, onError: (String) -> Unit) {
        if (_state.value.refreshing) return
        _state.update { it.copy(refreshing = true) }
        reloadJob?.cancel()
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                var said = false
                if (online) {
                    try {
                        CoreProvider.await().sync()
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        said = true
                        onError(t.userMessage())
                    }
                }
                loadRows()
                val state = _state.value
                // The rows of before stay on screen: without a word nothing would seem to have happened.
                if (!said && state.error != null && state.rows.isNotEmpty()) onError(state.error)
            } finally {
                _state.update { it.copy(refreshing = false) }
            }
        }
    }

    /**
     * Asks the addons for their catalogs. Each row is shown as soon as it is there; until then
     * the rows of the last load stay (at the start of the app: those that were saved on the
     * device). Returns when every addon has answered or timed out.
     */
    private suspend fun loadRows() {
        _state.update { it.copy(loading = it.rows.isEmpty() && !it.refreshing, updating = true, error = null) }
        loadContinueWatching()
        try {
            val core = CoreProvider.await()
            var filling = board.isEmpty
            // Other addons than at the last load: its rows' places say nothing any more.
            val version = addonsVersion
            val samePlaces = version == boardVersion
            board.begin(samePlaces)
            // Show cached rows immediately while addons answer — and keep showing them offline
            // so users can browse cached history and jump straight into downloaded titles.
            val saved = if (board.isEmpty) {
                viewModelScope.launch {
                    val rows = try {
                        withTimeoutOrNull(SAVED_WAIT_MS) { core.savedHome() }
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        null
                    }
                    if (rows.isNullOrEmpty()) return@launch
                    board.seed(rows)
                    filling = false
                    showBoard(final = false)
                }
            } else {
                null
            }
            val id = newRequestId()
            var anyFreshRow = false
            val finished = withTimeoutOrNull(LOAD_LIMIT_MS) {
                core.events
                    .onSubscription { withContext(ioDispatcher) { core.requestHome(id) } }
                    .first { event ->
                        if (event is CoreEvent.HomeRowLoaded && event.requestId == id) {
                            anyFreshRow = true
                            board.put(event.index, event.row)
                            showBoard(final = false, filling = filling)
                        }
                        event is CoreEvent.HomeFinished && event.requestId == id
                    }
            } as? CoreEvent.HomeFinished
            saved?.join()
            val error = if (finished == null) "The addons did not answer." else finished.error
            // Nothing could be loaded: the rows of before stay, unless fresh rows replaced an older addon set.
            if (error == null || (!samePlaces && anyFreshRow)) {
                board.finish(finished?.failed.orEmpty())
                boardVersion = version
            }
            showBoard(final = true, error = error)
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            showBoard(final = true, error = t.userMessage())
        }
    }

    /** Puts the board's rows on screen. [final]: the load is over. */
    private fun showBoard(final: Boolean, filling: Boolean = false, error: String? = null) {
        val rows = board.rows
        if (final && error == null && rows.isNotEmpty()) FeedState.recordHomeRows(rows)
        _state.update {
            // The picture stays, also while the first rows come in (it would change under the finger);
            // after a pull to refresh it is chosen anew.
            val keep = if (final && it.refreshing && error == null) null else it.featured
            val keepList = if (final && it.refreshing && error == null) emptyList() else it.featuredItems
            it.copy(
                loading = rows.isEmpty() && !final && !it.refreshing, updating = !final, filling = filling && !final,
                rows = rows,
                featured = featuredOf(rows, keep, pictured = onTv),
                featuredItems = featuredListOf(rows, keepList, maxItems = 8, pictured = onTv),
                error = error,
            )
        }
    }

    private fun loadContinueWatching() {
        viewModelScope.launch {
            try {
                val core = CoreProvider.await()
                val items = withContext(ioDispatcher) { core.continueWatching().distinctBy { it.id } }
                _state.update { it.copy(continueWatching = items) }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
            }
        }
    }

    private companion object {
        /** The saved rows are a local file: longer than this something is wrong with it. */
        const val SAVED_WAIT_MS = 1_500L

        /** Every addon has its own, shorter limit in the core; this is only for an event that was lost. */
        const val LOAD_LIMIT_MS = 60_000L
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    app: AppViewModel,
    onOpen: (kind: String, id: String) -> Unit,
    onSearch: () -> Unit,
    onSeeAll: (DiscoverQuery) -> Unit,
    onOpenDownloads: () -> Unit,
    onSignIn: () -> Unit,
    vm: HomeViewModel = viewModel { HomeViewModel() },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val online by app.online.collectAsStateWithLifecycle()
    FeedState.ensureLoaded()
    val feedPrefs by FeedState.prefs.collectAsStateWithLifecycle()
    val shownRows = remember(state.rows, feedPrefs.hiddenHomeRows, feedPrefs.homeRowOrder) {
        applyFeedPrefs(state.rows, feedPrefs)
    }

    val listState = rememberLazyListState()
    // A tap on the Home tab while Home is shown: back to the top.
    LaunchedEffect(listState) {
        app.tabReselected.collect { if (it == Routes.HOME) listState.animateScrollToItem(0) }
    }
    // The window got another shape (rotation, resize, also while another screen was shown). The
    // list would keep its place as a number of pixels into the first row in view, which in the
    // new shape can be the middle of a row of posters with its heading above the screen. Each
    // list item starts with its heading: the first one in view is put at the top instead.
    val window = windowDp()
    val windowShape = "${window.width}x${window.height}"
    var shapeLaidOut by rememberSaveable { mutableStateOf(windowShape) }
    LaunchedEffect(windowShape) {
        if (windowShape != shapeLaidOut) {
            shapeLaidOut = windowShape
            if (listState.firstVisibleItemScrollOffset != 0) listState.scrollToItem(listState.firstVisibleItemIndex)
        }
    }

    val remote = rememberRemotePlace()
    val incognito by IncognitoState.enabled.collectAsStateWithLifecycle()
    LaunchedEffect(state.rows) {
        val sample = state.rows.take(3).mapNotNull { it.items.firstOrNull()?.poster }
        if (sample.isNotEmpty()) {
            kotlinx.coroutines.withContext(ioDispatcher) {
                runCatching { io.github.sudiptasn.streamshelf.platform.Platform.current.connectPictureHosts(sample) }
            }
        }
    }
    val topBarPad = floatingHeaderPadding(if (incognito) 38.dp else 6.dp)
    val bottomBarPad = LocalFloatingBarBottom.current
    // Offline, or the catalogs failed: when the connection is there they load by themselves
    // (no second error screen that says to check a connection that is back). Also when the
    // rows of the last time are shown meanwhile.
    val reconnecting = retryOnReconnect(
        online = online,
        failed = state.error != null,
        busy = state.updating || state.refreshing,
        retry = vm::load,
    )
    Box(Modifier.fillMaxSize()) {
        if (state.loading || (reconnecting && state.rows.isEmpty())) {
            if (onTv) TvBlankHome() else BlankHome(Modifier.padding(top = topBarPad))
        } else {
            if (onTv && state.rows.isEmpty() && state.continueWatching.isEmpty()) {
                Show(null, Plan.Dark)
            }
            // Pulling down syncs the account and loads the catalogs again, also from an empty or failed screen.
            PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = { vm.refresh(online, app::say) }, modifier = Modifier.fillMaxSize(), enabled = !onTv) {
                when {
                    state.error != null && state.rows.isEmpty() -> {
                        if (!online && onTv) {
                            MessagePage("No connection", "Your downloads still play.", "Try again", vm::load, lit = false, more = listOf("Downloads" to onOpenDownloads))
                        } else if (!online) {
                            PullableMessage(
                                Icons.Rounded.CloudOff, "You are offline",
                                actionLabel = "Open downloads", onAction = onOpenDownloads,
                            )
                        } else {
                            PullableMessage(Icons.Rounded.CloudOff, "Could not load the catalog", detail = state.error, actionLabel = "Try again", onAction = vm::load)
                        }
                    }
                    state.rows.isEmpty() && state.continueWatching.isEmpty() -> PullableMessage(
                        Icons.Rounded.Extension, "Nothing to show yet",
                        actionLabel = "Browse addons", onAction = { AppLinks.browseAddons(Provides.Catalogs) },
                    )
                    onTv -> TvHome(state, listState, remote, onOpen, onSeeAll, onRemove = app::dismissContinueWatching)
                    else -> FromTop { LazyColumn(Modifier.fillMaxSize(), state = listState, cacheWindow = picturesAheadList(listState), contentPadding = PaddingValues(top = topBarPad, bottom = bottomBarPad + 24.dp)) {
                        val carouselItems = if (feedPrefs.showFeatured) state.featuredItems.ifEmpty { listOfNotNull(state.featured) } else emptyList()
                        if (carouselItems.isNotEmpty()) {
                            item(key = "featured", contentType = "featured") {
                            FeaturedCarousel(carouselItems, remote = remote, onOpen = { item ->
                                TitleCache.tapped(item)
                                onOpen(item.kind, item.id)
                            })
                        }
                    }
                    if (feedPrefs.showContinueWatching && state.continueWatching.isNotEmpty()) {
                        item(key = "continue", contentType = "continue") {
                            Titled {
                                SectionLabel("Continue watching")
                                ContinueRow(state.continueWatching, onOpen, onRemove = app::dismissContinueWatching, remote = remote)
                            }
                        }
                    }
                    items(shownRows, key = { it.id }, contentType = { "row" }) { row ->
                        Titled {
                            SectionLabel(row.title) {
                                val query = row.discover
                                if (query != null) TextButton(onClick = { onSeeAll(query) }) { Text("See all") }
                            }
                            val rowState = rememberLazyListState()
                            LazyRow(state = rowState, cacheWindow = picturesAheadRow(rowState), contentPadding = PaddingValues(horizontal = PageSide), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(row.items, key = { it.id }, contentType = { "poster" }) { item ->
                                    PosterCard(
                                        item,
                                        width = if (item.posterShape == PosterShape.LANDSCAPE) 200.dp else 116.dp,
                                        onClick = {
                                            TitleCache.tapped(item)
                                            onOpen(item.kind, item.id)
                                        },
                                        modifier = Modifier.remotePlace(remote, "${row.id}:${item.id}", first = state.featured == null && row === shownRows.first() && item === row.items.first()),
                                    )
                                }
                            }
                        }
                    }
                    if (state.filling) {
                        item(key = "filling", contentType = "filling") {
                            Box(Modifier.pulse(rememberPulse()).loading()) { BlankPosterRow() }
                        }
                    } else if (carouselItems.isEmpty() && (!feedPrefs.showContinueWatching || state.continueWatching.isEmpty()) && shownRows.isEmpty() && state.rows.isNotEmpty()) {
                        item(key = "allHidden", contentType = "message") {
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = PageSide, vertical = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("Everything on Home is hidden by your Feed settings.", style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim)
                                TextButton(onClick = {
                                    FeedState.update(feedPrefs.copy(showFeatured = true, showContinueWatching = true, hiddenHomeRows = emptySet()))
                                }) { Text("Reset Home feed") }
                            }
                        }
                    }
                } }
            }
        }
        }
        if (!onTv) {
            Column(Modifier.align(Alignment.TopCenter).fillMaxWidth()) {
                HomeBar(app, onSearch, onSignIn)
                if (incognito) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PageSide)
                            .padding(bottom = 6.dp)
                            .royalGlass(CircleShape, strong = true)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "Incognito mode · browsing privately",
                            style = MaterialTheme.typography.labelMedium,
                            color = Palette.Text,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "Turn off",
                            style = MaterialTheme.typography.labelMedium,
                            color = Palette.Amber,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { IncognitoState.setEnabled(false) }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

/** The page before anything is known: its picture and its rows as shapes. */
@Composable
private fun BlankHome(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().clipToBounds().wrapContentHeight(Alignment.Top, unbounded = true).pulse(rememberPulse()).loading()) {
        Box(Modifier.padding(horizontal = PageSide, vertical = 6.dp).fillMaxWidth().height(featuredHeight()).background(Palette.Slate, MaterialTheme.shapes.large))
        repeat(3) { BlankPosterRow() }
    }
}

/** Less in a low window (a phone on its side), where the rows would be off the screen; more on a tablet. */
@Composable
private fun featuredHeight(): Dp {
    val window = windowDp()
    return when {
        // With a whole row below it.
        onTv -> 156.dp
        window.height < 480 -> 168.dp
        window.width >= 600 -> 260.dp
        else -> 210.dp
    }
}

/** The floating top of the home page: frosted mark, glass search capsule, and frosted account control. */
@Composable
private fun HomeBar(app: AppViewModel, onSearch: () -> Unit, onSignIn: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .size(48.dp)
                .shadow(10.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.22f), spotColor = Color.Black.copy(alpha = 0.28f))
                .royalGlass(CircleShape, strong = true),
            contentAlignment = Alignment.Center,
        ) {
            StreamShelfMark(
                modifier = Modifier.clip(CircleShape),
                size = 36.dp,
            )
        }
        Box(Modifier.weight(1f)) {
            Row(
                Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .shadow(10.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.22f), spotColor = Color.Black.copy(alpha = 0.28f))
                    .royalGlass(CircleShape, strong = true)
                    .clickable(interactionSource = null, indication = markIn(CircleShape), role = Role.Button, onClickLabel = "Search", onClick = onSearch)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = Palette.Amber.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
                TextScale { Text("Search", style = MaterialTheme.typography.bodyLarge, color = Palette.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
        Box(
            Modifier
                .size(48.dp)
                .shadow(10.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.22f), spotColor = Color.Black.copy(alpha = 0.28f))
                .royalGlass(CircleShape, strong = true),
            contentAlignment = Alignment.Center,
        ) {
            AccountButton(app, onSignIn)
        }
    }
}

@Composable
private fun FeaturedCarousel(
    items: List<MetaPreview>,
    remote: RemotePlace,
    onOpen: (MetaPreview) -> Unit,
) {
    if (items.size <= 1) {
        val single = items.firstOrNull() ?: return
        Featured(single, Modifier.remotePlace(remote, "featured", first = true), onClick = { onOpen(single) })
        return
    }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { items.size })
    LaunchedEffect(pagerState, items.size) {
        while (true) {
            delay(7_000L)
            if (!pagerState.isScrollInProgress && items.size > 1) {
                val next = (pagerState.currentPage + 1) % items.size
                pagerState.animateScrollToPage(next)
            }
        }
    }
    Box(Modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            key = { idx -> "${items[idx].kind}:${items[idx].id}" },
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val item = items[page]
            Featured(
                item = item,
                modifier = if (page == 0) Modifier.remotePlace(remote, "featured", first = true) else Modifier,
                onClick = { onOpen(item) },
            )
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = PageSide + 14.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.indices.forEach { idx ->
                val active = idx == pagerState.currentPage
                Box(
                    Modifier
                        .height(5.dp)
                        .width(if (active) 16.dp else 5.dp)
                        .clip(CircleShape)
                        .background(if (active) Color(0xFF9CD4FF) else Color.White.copy(alpha = 0.42f)),
                )
            }
        }
    }
}

@Composable
private fun Featured(item: MetaPreview, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val touches = remember { MutableInteractionSource() }
    Box(
        modifier
            .padding(horizontal = PageSide, vertical = 6.dp)
            .fillMaxWidth()
            .heightIn(min = featuredHeight())
            .remoteFrame(touches.hasRemote(), MaterialTheme.shapes.large, grows = 1f)
            .clip(MaterialTheme.shapes.large)
            .then(if (onTv) Modifier else Modifier.border(0.8.dp, Brush.verticalGradient(listOf(Palette.GlassRimTop, Palette.GlassRimBottom)), MaterialTheme.shapes.large))
            .posterClick(touches, onClick),
    ) {
        if (onTv) {
            Box(Modifier.matchParentSize().background(Palette.Night))
            // (In a box of its own: as high as the banner, not the other way round.)
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
                SidePicture(item.kind, item.background, item.poster ?: item.logo, item.name, Modifier.fillMaxWidth(0.56f).fillMaxHeight(), ground = Palette.Night)
            }
        } else {
            WidePicture(item.kind, item.background, item.poster ?: item.logo, item.name, Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x66060912), Color(0xEB050810)))))
        }
        // (The largest text sizes make the picture higher, not the title shorter.)
        val heroPrimary = if (onTv) Palette.Amber else Color(0xFF9CD4FF)
        val heroTitle = if (onTv) Palette.Text else Color(0xFFF6F8FF)
        val heroMeta = if (onTv) Palette.TextDim else Color(0xFFD5DDF0)
        Column(Modifier.align(Alignment.BottomStart).then(if (onTv) Modifier.fillMaxWidth(0.6f) else Modifier).padding(start = 16.dp, end = 16.dp, top = 48.dp, bottom = 16.dp)) {
            Text("FEATURED", style = Overline, color = heroPrimary)
            Text(item.name, style = MaterialTheme.typography.headlineSmall, color = heroTitle, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val line = listOfNotNull(item.releaseInfo, item.genres.take(2).joinToString(" / ").ifBlank { null }).joinToString("  ·  ")
            if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodySmall, color = heroMeta, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun ContinueRow(items: List<LibraryItem>, onOpen: (kind: String, id: String) -> Unit, onRemove: ((LibraryItem) -> Unit)? = null, remote: RemotePlace? = null) {
    val rowState = rememberLazyListState()
    // Another title is first now (it was just watched, or a sync brought it): the row shows it.
    // A lazy row keeps the poster that was first in view where it is, so the new first one
    // would come in off screen to its left. Not when the row merely comes back as it was (the
    // return from a title's page): its place is kept then.
    val firstId = items.firstOrNull()?.id
    var firstShown by rememberSaveable { mutableStateOf(firstId) }
    LaunchedEffect(firstId) {
        if (firstId != firstShown) {
            firstShown = firstId
            rowState.scrollToItem(0)
        }
    }
    LazyRow(state = rowState, contentPadding = PaddingValues(horizontal = PageSide), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(items, key = { it.id }, contentType = { "continue" }) { item ->
            ContinueCard(
                item,
                onOpen = {
                    TitleCache.tapped(item)
                    onOpen(item.kind, item.id)
                },
                onRemove = onRemove?.let { remove -> { remove(item) } },
                modifier = if (remote != null) Modifier.remotePlace(remote, "continue:${item.id}") else Modifier,
            )
        }
    }
}

/**
 * A title in progress: the poster with how far it is, the name, and a menu (the dots, or a long
 * press on the poster) to take it out of the row.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContinueCard(item: LibraryItem, onOpen: () -> Unit, onRemove: (() -> Unit)?, modifier: Modifier = Modifier) {
    var menu by remember { mutableStateOf(false) }
    if (onTv) return TvTile(
        remember(item) { item.front() }, item.posterShape, onOpen, modifier, width = PosterWidth, progress = item.progress, fresh = item.newEpisodes,
        menu = rememberRowMenu(if (onRemove == null) emptyList() else remember(item) { listOf(RowAction("Remove from Continue watching") { onRemove() }) }),
    )
    val left = remainingText(item)
    val touches = remember { MutableInteractionSource() }
    Column(Modifier.width(132.dp)) {
        Box(
            modifier.fillMaxWidth().aspectRatio(2f / 3f).remoteFrame(touches.hasRemote(), MaterialTheme.shapes.small).clip(MaterialTheme.shapes.small)
                .border(0.6.dp, Brush.verticalGradient(listOf(Palette.CardRimTop, Palette.CardRimBottom)), MaterialTheme.shapes.small)
                .combinedClickable(
                    interactionSource = touches,
                    indication = if (onTv) null else LocalIndication.current,
                    onClickLabel = "Play ${item.name}",
                    onLongClickLabel = if (onRemove != null) "More options" else null,
                    onLongClick = if (onRemove != null) ({ menu = true }) else null,
                    onClick = onOpen,
                ),
        ) {
            Artwork(posterThumbUrl(item.poster), item.name, Modifier.fillMaxSize(), showTitle = false, fallbackSource = item.poster)
            // A play badge: the tap continues the title.
            Box(
                Modifier.align(Alignment.Center).size(42.dp).clip(CircleShape).background(Color(0xB8080C18))
                    .border(0.8.dp, Color(0x66FFFFFF), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
            ThinProgress(item.progress, Modifier.align(Alignment.BottomCenter), height = 4.dp)
            NewMark(item.newEpisodes, Modifier.align(Alignment.TopEnd))
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(top = 2.dp)) {
                Text(item.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // Here for its new episodes only: the one it stopped at was watched.
                val line = if (item.newEpisodes > 0 && item.positionMs <= 0) "" else listOfNotNull(episodeCode(item.season, item.episode), left).joinToString(" · ")
                if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.labelSmall, color = Palette.TextFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (onRemove != null) {
                // As large as a finger needs: it reaches into the gap to the next one.
                Box(Modifier.layout { measurable, constraints ->
                    val button = measurable.measure(Constraints())
                    val over = 8.dp.roundToPx()
                    layout(button.width - 2 * over, button.height - over) { button.place(-over, -over) }
                }) {
                    IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "More options for ${item.name}", tint = Palette.TextDim, modifier = Modifier.size(20.dp))
                    }
                    Menu(expanded = menu, onDismiss = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Remove from Continue watching", color = if (onTv) Palette.Text else Palette.Rose) },
                            leadingIcon = { Icon(Icons.Rounded.Close, contentDescription = null, tint = if (onTv) Palette.TextDim else Palette.Rose) },
                            onClick = {
                                menu = false
                                onRemove()
                            },
                        )
                    }
                }
            }
        }
    }
}

/** "49 min left" for a title in progress whose length is known. */
private fun remainingText(item: LibraryItem): String? {
    if (item.durationMs <= 0 || item.positionMs <= 0) return null
    val secs = ((item.durationMs - item.positionMs) / 1000).coerceAtLeast(0)
    return if (secs < 60) null else formatEta(secs)
}
