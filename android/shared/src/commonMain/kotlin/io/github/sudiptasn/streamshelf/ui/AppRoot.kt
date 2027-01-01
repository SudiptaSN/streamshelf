package io.github.sudiptasn.streamshelf.ui

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.DefaultNavTransitions
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.savedstate.read
import coil3.compose.setSingletonImageLoaderFactory
import io.github.sudiptasn.streamshelf.bridge.DownloadItem
import io.github.sudiptasn.streamshelf.bridge.DownloadState
import io.github.sudiptasn.streamshelf.platform.Platform
import io.github.sudiptasn.streamshelf.ui.downloads.CancelQuestion
import io.github.sudiptasn.streamshelf.player.PlayerLauncher
import io.github.sudiptasn.streamshelf.ui.account.AccountSheet
import io.github.sudiptasn.streamshelf.ui.account.FirstStart
import io.github.sudiptasn.streamshelf.ui.account.ProfileSheet
import io.github.sudiptasn.streamshelf.ui.account.SignInScreen
import io.github.sudiptasn.streamshelf.ui.account.WhoPage
import io.github.sudiptasn.streamshelf.ui.addons.AddonHost
import io.github.sudiptasn.streamshelf.ui.addons.AddonsViewModel
import io.github.sudiptasn.streamshelf.ui.addons.BrowseAddonsScreen
import io.github.sudiptasn.streamshelf.ui.addons.Provides
import io.github.sudiptasn.streamshelf.ui.common.BAR_TEXT_MOST
import io.github.sudiptasn.streamshelf.ui.common.LocalFloatingBarBottom
import io.github.sudiptasn.streamshelf.ui.common.MessageBox
import io.github.sudiptasn.streamshelf.ui.common.TextScale
import io.github.sudiptasn.streamshelf.ui.common.fittingTextScale
import io.github.sudiptasn.streamshelf.ui.common.onTv
import io.github.sudiptasn.streamshelf.ui.common.pictureLoader
import io.github.sudiptasn.streamshelf.ui.common.takesClearedFocus
import io.github.sudiptasn.streamshelf.ui.common.uriEncode
import io.github.sudiptasn.streamshelf.ui.detail.DetailScreen
import io.github.sudiptasn.streamshelf.ui.discover.DiscoverScreen
import io.github.sudiptasn.streamshelf.ui.discover.DiscoverViewModel
import io.github.sudiptasn.streamshelf.ui.downloads.DownloadsScreen
import io.github.sudiptasn.streamshelf.ui.downloads.OfflineShowScreen
import io.github.sudiptasn.streamshelf.ui.episodes.NewEpisodesScreen
import io.github.sudiptasn.streamshelf.ui.home.HomeScreen
import io.github.sudiptasn.streamshelf.ui.icons.CloudOff
import io.github.sudiptasn.streamshelf.ui.icons.Download
import io.github.sudiptasn.streamshelf.ui.icons.Explore
import io.github.sudiptasn.streamshelf.ui.icons.Home
import io.github.sudiptasn.streamshelf.ui.icons.House
import io.github.sudiptasn.streamshelf.ui.icons.Icons
import io.github.sudiptasn.streamshelf.ui.icons.Settings
import io.github.sudiptasn.streamshelf.ui.icons.VideoLibrary
import io.github.sudiptasn.streamshelf.ui.library.LibraryScreen
import io.github.sudiptasn.streamshelf.ui.listen.belowListenBar
import io.github.sudiptasn.streamshelf.ui.search.SearchScreen
import io.github.sudiptasn.streamshelf.ui.settings.SettingsScreen
import io.github.sudiptasn.streamshelf.ui.streams.TorrentQuestions
import io.github.sudiptasn.streamshelf.ui.theme.Palette
import io.github.sudiptasn.streamshelf.ui.theme.royalBackdrop
import io.github.sudiptasn.streamshelf.ui.theme.royalGlass
import io.github.sudiptasn.streamshelf.ui.theme.StreamShelfTheme
import io.github.sudiptasn.streamshelf.ui.tv.BarPlace
import io.github.sudiptasn.streamshelf.ui.tv.LocalInFront
import io.github.sudiptasn.streamshelf.ui.tv.Plan
import io.github.sudiptasn.streamshelf.ui.tv.Scene
import io.github.sudiptasn.streamshelf.ui.tv.SceneLayer
import io.github.sudiptasn.streamshelf.ui.tv.Show
import io.github.sudiptasn.streamshelf.ui.tv.Start
import io.github.sudiptasn.streamshelf.ui.tv.StartScene
import io.github.sudiptasn.streamshelf.ui.tv.TvBar
import io.github.sudiptasn.streamshelf.ui.tv.TvLive
import io.github.sudiptasn.streamshelf.ui.tv.TvNote
import io.github.sudiptasn.streamshelf.ui.tv.givesWay
import io.github.sudiptasn.streamshelf.ui.tv.isTelevision
import io.github.sudiptasn.streamshelf.ui.tv.watched
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.withTimeoutOrNull

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    Home(Routes.HOME, "Home", Icons.Rounded.Home),
    Discover(Routes.DISCOVER, "Discover", Icons.Rounded.Explore),
    Library(Routes.LIBRARY, "Library", Icons.Rounded.VideoLibrary),
    Downloads("downloads", "Downloads", Icons.Rounded.Download),
    Settings(Routes.SETTINGS, "Settings", Icons.Rounded.Settings),
}

object Routes {
    const val HOME = "home"
    const val DISCOVER = "discover"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val SEARCH = "search"
    /** The channels, on a television. */
    const val LIVE = "live"
    const val ADDONS = "addons?provides={provides}"
    const val DETAIL = "detail/{kind}/{id}"
    const val OFFLINE_SHOW = "offline/{metaId}"
    const val NEW_EPISODES = "episodes"
    const val SIGN_IN = "signin"
    const val WHO = "who?id={id}"
    fun who(id: String? = null) = if (id.isNullOrBlank()) "who" else "who?id=${uriEncode(id)}"
    fun detail(kind: String, id: String) = "detail/${uriEncode(kind)}/${uriEncode(id)}"
    /** [provides]: the name of a [Provides], the filter the list opens with. */
    fun addons(provides: String?) = if (provides == null) "addons" else "addons?provides=$provides"
    fun offlineShow(metaId: String) = "offline/${uriEncode(metaId)}"
}

/** The whole app: theme, image cache, adaptive navigation (bottom bar on phones, rail on wide screens). [startRoute]: the
 * tab to open on (a route of [Routes] or "library", "downloads", "settings", or a detail page
 * "detail/<kind>/<id>"); null: Home, or Downloads when offline. The iOS UI tests use it for their screenshots. */
@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
fun StreamShelfRoot(startRoute: String? = null) {
    setSingletonImageLoaderFactory(::pictureLoader)
    StreamShelfTheme {
        val app: AppViewModel = viewModel { AppViewModel() }
        val addons: AddonsViewModel = viewModel { AddonsViewModel(app::say) }
        // Offline at start: open on Downloads, the only tab that works without a network.
        // Saved: the restored back stack must keep the start destination it was built on, also
        // when the connection has changed by the time the activity is created again.
        val start = rememberSaveable { startRoute?.takeIf { !it.contains('/') } ?: if (Platform.current.isOnline()) Tab.Home.route else Tab.Downloads.route }
        val nav = rememberNavController()
        val entry by nav.currentBackStackEntryAsState()
        // A start on a detail page ("detail/movie/tt...": the iOS UI tests' screenshots) opens it over
        // Home, once the graph is there.
        LaunchedEffect(Unit) {
            if (startRoute?.startsWith("detail/") == true) {
                snapshotFlow { entry }.first { it != null }
                nav.navigate(startRoute)
            }
        }
        val route = entry?.destination?.route
        val coreError by app.coreError.collectAsStateWithLifecycle()
        // (Not the list itself: it changes twice a second, and with it all of the app.)
        val activeCount by remember(app) { app.downloads.map(::activeDownloads).distinctUntilChanged() }
            .collectAsStateWithLifecycle(activeDownloads(app.downloads.value))
        val snackbar = remember { SnackbarHostState() }
        LaunchedEffect(Unit) {
            app.notices.collectLatest { notice ->
                snackbar.currentSnackbarData?.dismiss()
                val result = snackbar.showSnackbar(
                    message = notice.message,
                    actionLabel = notice.actionLabel,
                    duration = SnackbarDuration.Short,
                )
                if (result == SnackbarResult.ActionPerformed) notice.onAction?.invoke()
            }
        }
        // The first start: the welcome page in place of the app. Nothing is shown until it is known whether it is one.
        // A link or a notification that started the app is taken up afterwards.
        val firstStart by app.firstStart.collectAsStateWithLifecycle()
        if (startRoute == null && firstStart != false) {
            Surface(
                Modifier.fillMaxSize().then(if (onTv) Modifier else Modifier.royalBackdrop()),
                color = if (onTv) MaterialTheme.colorScheme.background else Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onBackground,
            ) { if (firstStart == true) FirstStart(app) }
            if (onTv) StartScene()
            LaunchedEffect(firstStart) { if (firstStart == true) Start.ready = true }
            return@StreamShelfTheme
        }
        val profilesLocked by app.profiles.locked.collectAsStateWithLifecycle()
        val profilesState by app.profiles.state.collectAsStateWithLifecycle()
        if (startRoute == null && profilesLocked) {
            Surface(
                Modifier.fillMaxSize().then(if (onTv) Modifier else Modifier.royalBackdrop()),
                color = if (onTv) MaterialTheme.colorScheme.background else Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onBackground,
            ) {
                WhoPage(app, first = profilesState.open?.id, onBack = null)
            }
            if (onTv) StartScene()
            LaunchedEffect(Unit) { Start.ready = true }
            return@StreamShelfTheme
        }
        val editedProfile by app.profiles.edited.collectAsStateWithLifecycle()
        editedProfile?.let { edit ->
            key(edit) { ProfileSheet(app, edit.profile, onClose = { app.profiles.edited.value = null }) }
        }
        TorrentQuestions()
        CancelQuestion(app)
        LifecycleResumeEffect(app) {
            PlayerLauncher.clearActive()
            app.runAutoDeleteWatched()
            onPauseOrDispose { }
        }
        val online by app.online.collectAsStateWithLifecycle()
        var connections by remember { mutableStateOf(0) }
        var wasOnline by remember { mutableStateOf(online) }
        LaunchedEffect(online) {
            if (online && !wasOnline) {
                connections++
                kotlinx.coroutines.withContext(io.github.sudiptasn.streamshelf.core.ioDispatcher) {
                    runCatching { Platform.current.connectPictureHosts() }
                }
            }
            wasOnline = online
        }
        LaunchedEffect(Unit) {
            io.github.sudiptasn.streamshelf.platform.UpdateState.checkOnLaunchIfNeeded()
        }
        val updateDialog by io.github.sudiptasn.streamshelf.platform.UpdateState.dialogRelease.collectAsStateWithLifecycle()
        updateDialog?.let { info ->
            io.github.sudiptasn.streamshelf.ui.settings.UpdateAvailableDialog(
                info = info,
                currentVersion = Platform.current.appVersion,
                onDismiss = { io.github.sudiptasn.streamshelf.platform.UpdateState.dismissDialog() },
                onIgnore = { io.github.sudiptasn.streamshelf.platform.UpdateState.ignoreVersion(info.tagName) },
            )
        }

        BoxWithConstraints(Modifier.fillMaxSize().then(if (onTv) Modifier.watched() else Modifier.royalBackdrop())) {
            // Everything on a television stands before one picture.
            if (onTv) SceneLayer()
            val sizeClass = WindowSizeClass.calculateFromSize(DpSize(maxWidth, maxHeight))
            val wide = sizeClass.widthSizeClass != WindowWidthSizeClass.Compact
            val topLevel = Tab.entries.any { it.route == route }
            // The channels have a page of their own there, when an addon brings some.
            val channels = if (onTv) viewModel(key = "live") { DiscoverViewModel(::isTelevision, waits = true) } else null
            // The tab a pushed page (a title, Search) was opened from: it stays marked in the
            // rail, and a tap on it goes back to it.
            var parentTab by rememberSaveable { mutableStateOf(start) }
            LaunchedEffect(route) { if (topLevel && route != null) parentTab = route }
            val tabTap: (Tab) -> Unit = { tab ->
                when {
                    route == tab.route -> app.tabReselected(tab.route)
                    !topLevel && parentTab == tab.route -> if (!nav.popBackStack(tab.route, inclusive = false)) nav.goTab(tab.route)
                    else -> nav.goTab(tab.route)
                }
            }
            // A phone on its side has little height and no width to spare: pushed pages get the
            // whole screen there, as they do in portrait (no bottom bar). Tablets keep the rail.
            val lowWindow = maxHeight < 480.dp
            val barWidth = maxWidth
            val showRail = !onTv && wide && (topLevel || !lowWindow)
            val floatingBottom = !onTv && !wide && topLevel
            val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val floatingBarClearance = if (floatingBottom) navBarInset + 96.dp else 0.dp

            Row(Modifier.fillMaxSize()) {
                if (showRail) {
                    val shown = remember { FocusRequester() }
                    // From the page, the remote comes to the tab that is open, not to the one beside it.
                    NavigationRail(
                        if (onTv) Modifier.focusProperties { onEnter = { shown.requestFocus() } }.focusGroup()
                        else Modifier.drawWithContent {
                            drawContent()
                            val px = 0.8.dp.toPx()
                            drawRect(Palette.CardRimBottom, topLeft = Offset(size.width - px, 0f), size = Size(px, size.height))
                        },
                        containerColor = if (onTv) Palette.Night else Palette.RailSurface,
                    ) {
                        Spacer(Modifier.size(8.dp))
                        Tab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = (if (topLevel) route else parentTab) == tab.route,
                                onClick = { tabTap(tab) },
                                icon = { TabIcon(tab, activeCount) },
                                label = { TabLabel(tab) },
                                modifier = if ((if (topLevel) route else parentTab) == tab.route) Modifier.focusRequester(shown) else Modifier,
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = Palette.Amber, selectedTextColor = Palette.Amber,
                                    indicatorColor = Palette.AmberDeep,
                                    unselectedIconColor = Palette.TextFaint, unselectedTextColor = Palette.TextFaint,
                                ),
                            )
                        }
                    }
                }
                Scaffold(
                    // Without the rail nothing keeps the page clear of a camera cut-out at the side.
                    modifier = Modifier.weight(1f).then(if (showRail) Modifier else Modifier.windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))),
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    contentWindowInsets = if (floatingBottom) WindowInsets(0, 0, 0, 0) else WindowInsets.navigationBars,
                    snackbarHost = {
                        SnackbarHost(
                            snackbar,
                            modifier = if (floatingBottom) Modifier.padding(bottom = floatingBarClearance) else Modifier,
                        ) { data ->
                            if (onTv) TvNote(data.visuals.message)
                            else {
                                val msg = data.visuals.message
                                val isError = remember(msg) {
                                    val low = msg.lowercase()
                                    "could not" in low || "cannot" in low || "failed" in low || "error" in low || "invalid" in low || "denied" in low
                                }
                                val accent = if (isError) Palette.Rose else Palette.Amber
                                Row(
                                    modifier = Modifier
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                        .widthIn(max = 460.dp)
                                        .shadow(14.dp, RoundedCornerShape(22.dp), ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.35f))
                                        .royalGlass(RoundedCornerShape(22.dp), strong = true)
                                        .clickable { data.dismiss() }
                                        .padding(start = 16.dp, end = if (data.visuals.actionLabel != null) 8.dp else 18.dp, top = 11.dp, bottom = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(accent))
                                    Text(
                                        msg,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Palette.Text,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    data.visuals.actionLabel?.let { action ->
                                        Text(
                                            action,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = accent,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(accent.copy(alpha = 0.14f))
                                                .clickable { data.performAction() }
                                                .padding(horizontal = 12.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                        }
                    },
                    bottomBar = if (floatingBottom) ({}) else belowListenBar(atTheEdge = wide || !topLevel) {},
                ) { padding ->
                    // Consumed: a page's imePadding() then adds only what the keyboard covers more than the bar.
                    // On a television a page that opens has the remote, not the tabs beside it.
                    val page = remember { FocusRequester() }
                    var inPage by remember { mutableStateOf(false) }
                    if (onTv) LaunchedEffect(entry?.id) {
                        delay(450)
                        if (!inPage) page.requestFocus()
                    }
                    Box(Modifier.fillMaxSize().then(if (onTv) Modifier.givesWay() else Modifier).padding(padding).consumeWindowInsets(padding).focusRequester(page).onFocusChanged { inPage = it.hasFocus }.focusRestorer().takesClearedFocus()) {
                        val error = coreError
                        if (error != null) {
                            MessageBox(Icons.Rounded.CloudOff, "The app could not start", detail = error)
                        } else {
                            // Double taps during a transition must not navigate or pop twice.
                            val open: (NavBackStackEntry) -> (String, String) -> Unit = { from ->
                                { kind, id -> if (from.isFront()) nav.navigate(Routes.detail(kind, id)) }
                            }
                            val back: (NavBackStackEntry) -> () -> Unit = { from ->
                                { if (from.isFront()) nav.popBackStack() }
                            }
                            val signIn = { nav.navigate(Routes.SIGN_IN) { launchSingleTop = true } }
                            CompositionLocalProvider(
                                LocalFrontPage provides entry?.id,
                                LocalFloatingBarBottom provides floatingBarClearance,
                                io.github.sudiptasn.streamshelf.ui.common.LocalConnections provides connections,
                            ) { NavHost(
                                navController = nav, startDestination = start,
                                // The pages' own movements are for a tap on Back. This is the swipe: the page goes with the finger.
                                predictivePopEnterTransition = { edge ->
                                    if (Platform.current.name == "iOS") DefaultNavTransitions.predictivePopEnterTransition(this, edge) else slideInHorizontally(swipe) { -it / 12 * away(edge) }
                                },
                                predictivePopExitTransition = { edge ->
                                    if (Platform.current.name == "iOS") DefaultNavTransitions.predictivePopExitTransition(this, edge) else slideOutHorizontally(swipe) { it * away(edge) }
                                },
                            ) {
                                page(Tab.Home.route) {
                                    HomeScreen(
                                        app = app,
                                        onOpen = open(it),
                                        onSearch = { nav.navigate(Routes.SEARCH) { launchSingleTop = true } },
                                        onSeeAll = { query ->
                                            if (channels != null && isTelevision(query.kind)) {
                                                channels.apply(query)
                                                nav.goTab(Routes.LIVE)
                                            } else {
                                                app.pendingDiscover.value = query
                                                nav.goTab(Tab.Discover.route)
                                            }
                                        },
                                        onOpenDownloads = { nav.goTab(Tab.Downloads.route) },
                                        onSignIn = signIn,
                                    )
                                }
                                page(Routes.SIGN_IN) {
                                    SignInScreen(app, onBack = back(it), onDone = back(it))
                                }
                                page(Routes.WHO) { backStack ->
                                    WhoPage(
                                        app = app,
                                        first = backStack.arguments?.read { getStringOrNull("id") },
                                        onBack = back(backStack),
                                    )
                                }
                                page(Tab.Discover.route) {
                                    DiscoverScreen(app = app, onOpen = open(it), onSearch = { nav.navigate(Routes.SEARCH) { launchSingleTop = true } })
                                }
                                page(Tab.Library.route) {
                                    LibraryScreen(
                                        app = app, onOpen = open(it), onSignIn = signIn,
                                        onNewEpisodes = { nav.navigate(Routes.NEW_EPISODES) { launchSingleTop = true } },
                                        onBrowse = { nav.goTab(Tab.Home.route) },
                                    )
                                }
                                page(Routes.NEW_EPISODES) {
                                    NewEpisodesScreen(app = app, onOpen = open(it), onBack = back(it))
                                }
                                page(Tab.Downloads.route) { from ->
                                    DownloadsScreen(
                                        app = app,
                                        onOpenShow = { metaId -> if (from.isFront()) nav.navigate(Routes.offlineShow(metaId)) },
                                        onBrowse = { nav.goTab(Tab.Home.route) },
                                        onOpenTitle = open(from),
                                    )
                                }
                                page(Tab.Settings.route) {
                                    SettingsScreen(app = app, addons = addons, onSignIn = signIn)
                                }
                                if (channels != null) page(Routes.LIVE) { TvLive(channels, onOpen = open(it)) }
                                page(Routes.SEARCH) {
                                    SearchScreen(onOpen = open(it), onBack = back(it))
                                }
                                page(Routes.DETAIL) { backStack ->
                                    DetailScreen(
                                        app = app,
                                        kind = backStack.arguments?.read { getStringOrNull("kind") }.orEmpty(),
                                        id = backStack.arguments?.read { getStringOrNull("id") }.orEmpty(),
                                        onBack = back(backStack),
                                        onOpenDownloads = { nav.goTab(Tab.Downloads.route) },
                                        onOtherTitle = { kind, id -> nav.navigate(Routes.detail(kind, id)) },
                                    )
                                }
                                page(Routes.ADDONS) { backStack ->
                                    BrowseAddonsScreen(
                                        app = app,
                                        addons = addons,
                                        provides = Provides.of(backStack.arguments?.read { getStringOrNull("provides") }),
                                        onBack = back(backStack),
                                    )
                                }
                                page(Routes.OFFLINE_SHOW) { backStack ->
                                    OfflineShowScreen(
                                        app = app,
                                        metaId = backStack.arguments?.read { getStringOrNull("metaId") }.orEmpty(),
                                        onBack = back(backStack),
                                        onOpenTitle = open(backStack),
                                    )
                                }
                            } }
                            // Profile picker trigger & clean backstack reset on active profile switch.
                            val askedProfile by app.profiles.asked.collectAsStateWithLifecycle()
                            LaunchedEffect(askedProfile) {
                                val targetId = askedProfile ?: return@LaunchedEffect
                                nav.navigate(Routes.who(targetId)) { launchSingleTop = true }
                                app.profiles.asked.value = null
                            }
                            LaunchedEffect(nav) {
                                var previousId: String? = null
                                app.user.collect { current ->
                                    val nowId = current?.id
                                    if (previousId != null && nowId != null && previousId != nowId) {
                                        nav.navigate(start) {
                                            popUpTo(nav.graph.findStartDestination().id) { inclusive = false }
                                            launchSingleTop = true
                                        }
                                    }
                                    previousId = nowId
                                }
                            }
                            // [platform] A download notification was tapped (see DownloadWork.EXTRA_OPEN_DOWNLOADS).
                            val openDownloads by Platform.current.openDownloadsRequest.collectAsStateWithLifecycle()
                            LaunchedEffect(openDownloads) {
                                if (openDownloads) {
                                    nav.goTab(Tab.Downloads.route)
                                    Platform.current.downloadsShown()
                                }
                            }
                            // stremio:// links, the install sheet, and "Browse addons" of any screen.
                            AddonHost(
                                app, addons,
                                // A title opens over the one that is shown: Back returns to that one.
                                open = { page -> nav.navigate(page) { launchSingleTop = !page.startsWith("detail/") } },
                                goTab = { nav.goTab(it) },
                            )
                            // An addon that brings channels: they are what it was installed for, and they have their own page.
                            if (channels != null) LaunchedEffect(channels) {
                                addons.added.collectLatest { url ->
                                    val brought = withTimeoutOrNull(3_000) { channels.state.mapNotNull { s -> s.catalogs.firstOrNull { it.addonUrl == url } }.first() } ?: return@collectLatest
                                    channels.selectCatalog(brought)
                                    nav.goTab(Routes.LIVE)
                                }
                            }
                            // The player asks for a video's list of streams (the next episode's, most
                            // often). A title's page opens it itself (DetailScreen); from anywhere
                            // else, a downloaded show for one, its page is opened first.
                            val otherStreams by PlayerLauncher.otherStreamsRequest.collectAsStateWithLifecycle()
                            LaunchedEffect(otherStreams) {
                                val wanted = otherStreams ?: return@LaunchedEffect
                                if (nav.currentDestination?.route != Routes.DETAIL) nav.navigate(Routes.detail(wanted.kind, wanted.metaId))
                            }
                            // Floating translucent glass bottom tab bar: content scrolls cleanly underneath,
                            // and the active tinted pill covers BOTH the icon and the text label.
                            if (floatingBottom) {
                                val tabTextScale = barTextScale(barWidth - 40.dp)
                                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                                    belowListenBar(atTheEdge = false) {
                                        FloatingGlassTabBar(
                                            currentRoute = route,
                                            activeDownloads = activeCount,
                                            tabTextScale = tabTextScale,
                                            onTap = tabTap,
                                        )
                                    }()
                                }
                            }
                            // Over the page and after it: Up from the first thing on a page leads here.
                            if (onTv && (topLevel || route == Routes.SEARCH || route == Routes.LIVE || route == Routes.ADDONS)) {
                                val settings = route == Tab.Settings.route || route == Routes.ADDONS
                                val user by app.user.collectAsStateWithLifecycle()
                                val known by app.userKnown.collectAsStateWithLifecycle()
                                var account by remember { mutableStateOf(false) }
                                val search = BarPlace("Search", route == Routes.SEARCH) { nav.navigate(Routes.SEARCH) { launchSingleTop = true } }
                                val live = channels?.let { vm ->
                                    val has by remember(vm) { vm.state.map { it.catalogs.isNotEmpty() }.distinctUntilChanged() }.collectAsStateWithLifecycle(vm.state.value.catalogs.isNotEmpty())
                                    if (has || route == Routes.LIVE) BarPlace("Live", route == Routes.LIVE) { if (route != Routes.LIVE) nav.goTab(Routes.LIVE) } else null
                                }
                                val words = Tab.entries.filter { it != Tab.Settings }.map { tab -> BarPlace(tab.label, route == tab.route, activeCount.takeIf { tab == Tab.Downloads && it > 0 }?.toString()) { tabTap(tab) } }
                                TvBar(
                                    places = words.take(1) + search + words.drop(1).take(1) + listOfNotNull(live) + words.drop(2),
                                    ends = listOfNotNull(
                                        BarPlace(Tab.Settings.label, settings, icon = if (settings) House.settingsOn else House.settings) { tabTap(Tab.Settings) },
                                        if (!known) null else if (user == null) BarPlace("Sign in", false, icon = House.person, go = signIn) else BarPlace("Account", account, icon = if (account) House.personOn else House.person) { account = true },
                                    ),
                                    shown = Scene.menu,
                                )
                                user?.let { if (account) AccountSheet(app, it, onDismiss = { account = false }) }
                            }
                        }
                    }
                }
            }
            if (onTv) StartScene()
        }
    }
}

/** Floating translucent glass capsule tab bar whose active pill wraps BOTH icon and label. */
@Composable
private fun FloatingGlassTabBar(
    currentRoute: String?,
    activeDownloads: Int,
    tabTextScale: Float,
    onTap: (Tab) -> Unit,
) {
    val barShape = RoundedCornerShape(30.dp)
    val itemShape = RoundedCornerShape(22.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .shadow(
                elevation = 16.dp,
                shape = barShape,
                ambientColor = Color.Black.copy(alpha = 0.28f),
                spotColor = Color.Black.copy(alpha = 0.36f),
            )
            .royalGlass(barShape, strong = true),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab.entries.forEach { tab ->
                val isSelected = currentRoute == tab.route
                val pillFill by animateColorAsState(
                    if (isSelected) Palette.Amber.copy(alpha = if (Palette.isLight) 0.16f else 0.18f)
                    else Color.Transparent,
                    animationSpec = tween(180),
                    label = "tabPillFill",
                )
                val pillRim by animateColorAsState(
                    if (isSelected) Palette.Amber.copy(alpha = if (Palette.isLight) 0.38f else 0.34f)
                    else Color.Transparent,
                    animationSpec = tween(180),
                    label = "tabPillRim",
                )
                val contentColor by animateColorAsState(
                    if (isSelected) Palette.Amber else Palette.TextFaint,
                    animationSpec = tween(180),
                    label = "tabContentColor",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(itemShape)
                        .background(pillFill, itemShape)
                        .border(0.8.dp, pillRim, itemShape)
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                        }
                        .clickable(onClick = { onTap(tab) })
                        .padding(horizontal = 4.dp, vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    CompositionLocalProvider(LocalContentColor provides contentColor) {
                        TabIcon(tab, activeDownloads)
                        TextScale(tabTextScale) {
                            Text(
                                tab.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = contentColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A tab's name under its icon. Five tabs share a phone's width: [most], and only as large as the longest of them fits. */
@Composable
private fun TabLabel(tab: Tab, most: Float = BAR_TEXT_MOST) {
    TextScale(most) { Text(tab.label, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
}

private val TabNames = Tab.entries.map { it.label }

/** How large the names in the bar at the bottom can be, [bar] being its width. */
@Composable
private fun barTextScale(bar: Dp): Float =
    // Between two tabs the bar keeps 8 dp free; 2 dp more, for what a phone's font rounds up.
    fittingTextScale(TabNames, MaterialTheme.typography.labelMedium, (bar.value - 8 * (TabNames.size - 1)) / TabNames.size - 2)

@Composable
private fun TabIcon(tab: Tab, activeDownloads: Int) {
    if (tab == Tab.Downloads && activeDownloads > 0) {
        // The count sits off the icon's corner, not on the arrow.
        BadgedBox(
            badge = {
                Badge(containerColor = Palette.Amber, contentColor = Palette.Ink, modifier = Modifier.offset(x = 6.dp, y = (-4).dp)) {
                    TextScale { Text(activeDownloads.toString()) }
                }
            },
        ) {
            Icon(tab.icon, contentDescription = tab.label)
        }
    } else {
        Icon(tab.icon, contentDescription = tab.label)
    }
}

private fun NavBackStackEntry.isFront(): Boolean = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)

/** Even: how far the page is follows the finger, and once that has let go the rest takes no longer than this. */
private val swipe = tween<IntOffset>(200, easing = LinearEasing)

private const val RIGHT_EDGE = 1 // NavigationEvent.EDGE_RIGHT

/** Away from the edge the finger came from: 1 is to the right. */
private fun away(edge: Int): Int = if (edge == RIGHT_EDGE) -1 else 1

/**
 * A page of the app. Tabs and the search fade; a page that opens on top of another comes in from the
 * side and goes back there, the one below moves a little with it. Only the upper one fades: with both
 * half there, the screen would go dark for a moment. Only shifts and fades: nothing is
 * laid out again while they move. (An iPhone has its own movement for this, which follows the finger.)
 */
private fun NavGraphBuilder.page(route: String, content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit) = composable(
    route,
    enterTransition = {
        when (move(targetState)) {
            Move.Fade -> if (onTv) fadeIn(tween(220, delayMillis = 60)) else fadeIn(tween(150))
            Move.Push -> slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 5 } + fadeIn(tween(200))
            Move.System -> null
        }
    },
    exitTransition = {
        when (move(targetState)) {
            Move.Fade -> if (onTv) fadeOut(tween(120)) else fadeOut(tween(1, delayMillis = 150))
            Move.Push -> slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { -it / 12 }
            Move.System -> null
        }
    },
    popEnterTransition = {
        when (move(initialState)) {
            Move.Fade -> if (onTv) fadeIn(tween(200, delayMillis = 60)) else EnterTransition.None
            Move.Push -> slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 12 }
            Move.System -> null
        }
    },
    popExitTransition = {
        when (move(initialState)) {
            Move.Fade -> fadeOut(tween(120))
            Move.Push -> slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 5 } + fadeOut(tween(180))
            Move.System -> null
        }
    },
    // Not see-through: two pages lie over each other while one of them moves.
    content = { entry ->
        val scope = this
        if (onTv) {
            CompositionLocalProvider(LocalInFront provides (LocalFrontPage.current == entry.id)) {
                if (route !in TitledPages) Show(null, Plan.Dark)
                scope.content(entry)
            }
        } else Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { scope.content(entry) }
    },
)

/** The page the user is on, while another one goes. */
private val LocalFrontPage = compositionLocalOf<String?> { null }

/** On a television these say themselves what stands behind them; the others have nothing there. */
private val TitledPages = setOf(Tab.Home.route, Tab.Discover.route, Tab.Library.route, Routes.SEARCH, Routes.DETAIL)

private enum class Move { Fade, Push, System }

/** By the page [top] that comes or goes over the other. */
private fun move(top: NavBackStackEntry): Move = when {
    onTv || top.destination.route == Routes.SEARCH || Tab.entries.any { it.route == top.destination.route } -> Move.Fade
    Platform.current.name == "iOS" -> Move.System
    else -> Move.Push
}

private fun NavHostController.goTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun activeDownloads(items: List<DownloadItem>): Int =
    items.count { it.state == DownloadState.DOWNLOADING || it.state == DownloadState.QUEUED || it.state == DownloadState.PREPARING }
