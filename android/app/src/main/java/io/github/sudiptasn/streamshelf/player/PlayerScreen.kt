package io.github.sudiptasn.streamshelf.player

import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.sudiptasn.streamshelf.bridge.StreamItem
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import io.github.sudiptasn.streamshelf.ui.common.Button
import io.github.sudiptasn.streamshelf.ui.common.OutlinedButton
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.common.onTv
import io.github.sudiptasn.streamshelf.ui.theme.Palette
import io.github.sudiptasn.streamshelf.ui.theme.Stage
import io.github.sudiptasn.streamshelf.ui.theme.StreamShelfTheme
import io.github.sudiptasn.streamshelf.ui.theme.posterFor
import io.github.sudiptasn.streamshelf.ui.tv.Curtain
import io.github.sudiptasn.streamshelf.ui.tv.MessagePage

private val OverlayGlassBg: Color get() = PlayerOverlayTheme.glassBg
private val OverlayGlassRim: Color get() = PlayerOverlayTheme.rimStrong

internal fun fitShortLabel(fit: PictureFit): String = fit.words

/**
 * Full-screen player UI wrapping ExoPlayer's [PlayerView] surface:
 * - Phone/tablet uses the bespoke **Stremio Android** Compose overlay ([StremioPlayerControls]).
 * - TV keeps its dedicated [TvControls], [TvPlayerPanel], and [TvEpisodesPanel].
 */
@Composable
internal fun PlayerScreen(
    state: PlayerUiState,
    videoView: View?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOtherStreams: () -> Unit,
    onSubtitleStyle: (SubtitleStyle) -> Unit,
    onSubtitleChoice: (Int) -> Unit,
    onAudioChoice: (Int) -> Unit,
    onSpeedChoice: (Float) -> Unit,
    onCloseMenu: () -> Unit,
    nextUp: NextUp,
    skipIntro: SkipIntro,
    onSeekTo: (Long) -> Unit,
    onGoLive: () -> Unit = {},
    otherPlayer: String? = null,
    onOtherPlayer: () -> Unit = {},
    hasOthers: Boolean = false,
    tv: TvDoes? = null,
    onHideControls: () -> Unit = {},
    playingId: () -> String = { "" },
    season: () -> Int? = { null },
    onToggleLock: () -> Unit = {},
    onCycleResize: () -> Unit = {},
    onSubtitleDelay: (Long) -> Unit = {},
    onAudioDelay: (Long) -> Unit = {},
    onToggleSoftware: () -> Unit = {},
    onToggleAutoplay: () -> Unit = {},
    onToggleSubtitlesOffDefault: () -> Unit = {},
    onOpenSubtitlesTab: () -> Unit = {},
    onTogglePlay: () -> Unit = {},
    onSeekBack: () -> Unit = {},
    onSeekForward: () -> Unit = {},
    onScrubbingChanged: (Boolean) -> Unit = {},
    onBumpTimeout: () -> Unit = {},
    onOpenMenu: (PlayerMenu) -> Unit = {},
    canPip: Boolean = false,
    onEnterPip: () -> Unit = {},
    onOpenEpisodes: () -> Unit = {},
    onCloseEpisodes: () -> Unit = {},
    onChooseSource: () -> Unit = {},
    onUnlockDragChanged: (Boolean) -> Unit = {},
    onPickLocalSource: (String) -> Unit = {},
    onPickStreamSource: (StreamItem) -> Unit = {},
    onCloseSources: () -> Unit = {},
    currentStream: StreamItem? = null,
    currentUrl: String? = null,
    currentVideoId: String? = null,
    onHold2xStart: () -> Unit = {},
    onHold2xEnd: () -> Unit = {},
    showTitle: String = "",
    metaId: String = "",
    showPicture: String? = null,
) {
    val next by nextUp.state.collectAsState()
    StreamShelfTheme {
        val cutout = WindowInsets.displayCutout.asPaddingValues()
        val statusPad = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val direction = LocalLayoutDirection.current
        val side: Dp = maxOf(cutout.calculateStartPadding(direction), cutout.calculateEndPadding(direction), if (onTv) 56.dp else 0.dp)

        if (onTv && state.controlsVisible && state.menu == null && state.error == null && !state.waiting) MenuBackHandler(onHideControls)

        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (videoView != null) {
                AndroidView(
                    factory = { videoView },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (onTv && state.error == null && !state.inPip) TvWaiting(state, hasOthers, onOtherStreams)

            if (!onTv && (state.waiting || state.buffering) && state.error == null && !state.inPip && state.sourceTarget == null) {
                if (state.waiting && state.showSourceVisualizer && !state.live) {
                    SourceSwitchVisualizer(Modifier.align(Alignment.Center))
                } else {
                    CircularProgressIndicator(Modifier.align(Alignment.Center).size(48.dp), color = Color.White)
                }
            }

            if (!onTv && hasOthers && state.waiting && state.live && state.error == null && !state.inPip) OthersAfterAWhile(onOtherStreams)

            if (state.reconnecting && state.error == null) LiveReconnecting(small = state.inPip, modifier = Modifier.align(Alignment.Center))

            val loadingText = state.loadingText
            if (loadingText != null && (state.waiting && !onTv || state.buffering) && state.error == null && !state.inPip && state.sourceTarget == null) {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.5f).padding(top = 48.dp, start = 32.dp, end = 32.dp)) {
                    Column(Modifier.align(Alignment.TopCenter), horizontalAlignment = Alignment.CenterHorizontally) {
                        state.loadingProgress?.takeIf { state.waiting }?.let { StartBar(it) }
                        Text(if (onTv) loadingText.replace("\n", ", ") else loadingText, color = Color.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    }
                }
            }

            val barAlpha by remember {
                derivedStateOf {
                    if (state.inPip || state.error != null || state.locked) 0f else state.controlsAlpha
                }
            }
            val barShown by remember { derivedStateOf { barAlpha > 0f } }
            if (barShown && tv != null) TvControls(
                state.film, tv, alpha = { barAlpha }, live = state.live, seeks = !state.unseekable, hasNext = next.next != null && !state.live, hasEpisodes = next.episodes.isNotEmpty() && !state.live,
                onNext = nextUp::next, onGoLive = if (state.behindLive) onGoLive else null, elsewhere = state.live && otherPlayer != null,
            ) else if (!onTv && !state.inPip && state.error == null && !state.locked) {
                StremioPlayerControls(
                    visible = state.waiting || state.controlsVisible,
                    waitingOnly = state.waiting,
                    state = state,
                    side = side,
                    hasNext = next.next != null,
                    otherPlayer = otherPlayer,
                    onBack = onBack,
                    onNext = nextUp::next,
                    onGoLive = if (state.behindLive) onGoLive else null,
                    onTogglePlay = onTogglePlay,
                    onSeekBack = onSeekBack,
                    onSeekForward = onSeekForward,
                    onSeekTo = onSeekTo,
                    onScrubbingChanged = onScrubbingChanged,
                    onBumpTimeout = onBumpTimeout,
                    onLock = onToggleLock,
                    onCycleResize = onCycleResize,
                    onOpenSubtitles = { onOpenMenu(PlayerMenu.SUBTITLES) },
                    onOpenAudio = { onOpenMenu(PlayerMenu.AUDIO) },
                    onOpenSpeed = { onOpenMenu(PlayerMenu.SETTINGS) },
                    onOpenSettings = { onOpenMenu(PlayerMenu.SETTINGS) },
                    onOtherPlayer = onOtherPlayer,
                    onTapBackground = onHideControls,
                    canPip = canPip,
                    onEnterPip = onEnterPip,
                    hasEpisodes = next.episodes.isNotEmpty(),
                    onOpenEpisodes = onOpenEpisodes,
                    onOpenSources = onChooseSource,
                    onHold2xStart = onHold2xStart,
                    onHold2xEnd = onHold2xEnd,
                )
            }

            // Locked-screen floating swipe-to-unlock slider (phone/tablet only)
            if (!onTv && state.locked && !state.inPip && state.error == null) {
                AnimatedVisibility(
                    visible = state.unlockHintVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout))
                        .padding(horizontal = 16.dp, vertical = 24.dp),
                ) {
                    SwipeToUnlockBar(
                        onDragChanged = onUnlockDragChanged,
                        onUnlock = onToggleLock,
                    )
                }
            }

            // Hold-to-2x speed pill & quick action feedback toast near the top like YouTube
            if (!onTv && !state.inPip && state.error == null) {
                val pillText = when {
                    state.holding2x -> "2× Speed  ▸▸"
                    state.statusPill != null -> state.statusPill
                    else -> null
                }
                AnimatedVisibility(
                    visible = pillText != null,
                    enter = fadeIn(tween(110)),
                    exit = fadeOut(tween(160)),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = statusPad + 12.dp),
                ) {
                    pillText?.let { text ->
                        Text(
                            text,
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(OverlayGlassBg)
                                .border(0.8.dp, OverlayGlassRim, CircleShape)
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            SwipeHint(state.swipe, Modifier.align(Alignment.TopCenter).padding(top = statusPad + 12.dp))

            if (state.error == null && !state.waiting && !state.inPip && !state.locked && state.sourceTarget == null && next.card == null) SkipIntroLayer(skipIntro, state.controlsVisible, onSeekTo, side, onGone = { state.film.goTo(TvKey.Play) })
            if (state.error == null && !state.locked && state.sourceTarget == null) NextUpLayer(next, nextUp, small = state.inPip, side = side, controls = if (onTv) barShown else state.controlsVisible)

            // Dynamic source fallback status + manual "Choose source" button while loading.
            if (!onTv && state.waiting && state.error == null && !state.inPip && !state.live && state.sourceTarget == null) {
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    state.autoStatus?.takeIf { it.isNotBlank() }?.let { status ->
                        Text(
                            status,
                            color = Color.White.copy(alpha = 0.88f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .background(OverlayGlassBg)
                            .border(0.8.dp, OverlayGlassRim, CircleShape)
                            .clickable(onClick = onChooseSource)
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Choose source", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            if (!onTv && state.episodesDrawerOpen && !state.inPip && state.error == null && next.episodes.isNotEmpty()) {
                PlayerEpisodesDrawer(
                    showTitle = showTitle,
                    metaId = metaId,
                    showPicture = showPicture,
                    episodes = next.episodes,
                    playingVideoId = playingId(),
                    playingSeason = season(),
                    isPlaybackActive = state.isPlaying && !state.buffering,
                    showVisualizer = state.showSourceVisualizer,
                    onPlayEpisode = { ep ->
                        onCloseEpisodes()
                        nextUp.playEpisode(ep)
                    },
                    onChooseSources = { ep ->
                        onCloseEpisodes()
                        nextUp.chooseEpisode(ep)
                    },
                    onDismiss = onCloseEpisodes,
                )
            }

            val menu = state.menu
            if (tv != null && state.film.episodesOpen && !state.inPip && state.error == null) TvEpisodesPanel(
                next.episodes, season(), playingId(),
                onChoose = {
                    state.film.episodesOpen = false
                    nextUp.chooseEpisode(it)
                },
                onDismiss = tv.leaveEpisodes,
            )
            if (menu != null && tv != null && !state.inPip && state.error == null) TvPlayerPanel(
                menu, state.menuContent, state.film.forSpeed, state.subtitleStyle, onSubtitleStyle, onSubtitleChoice, onAudioChoice, onSpeedChoice, otherPlayer, onOtherPlayer, onCloseMenu,
            )
            else if (menu != null && !state.inPip && state.error == null) {
                PlayerMenuPanel(
                    menu = menu,
                    content = state.menuContent,
                    onSubtitle = onSubtitleChoice,
                    onAudio = onAudioChoice,
                    onSpeed = onSpeedChoice,
                    onDismiss = onCloseMenu,
                    subtitleStyle = state.subtitleStyle,
                    onSubtitleStyle = onSubtitleStyle,
                    otherPlayer = otherPlayer,
                    onOtherPlayer = onOtherPlayer,
                    subtitleDelayMs = state.subtitleDelayMs,
                    onSubtitleDelay = onSubtitleDelay,
                    audioDelayMs = state.audioDelayMs,
                    onAudioDelay = onAudioDelay,
                    resizeLabel = fitShortLabel(state.film.fit),
                    onCycleResize = onCycleResize,
                    preferSoftware = state.preferSoftware,
                    onToggleSoftware = onToggleSoftware,
                    autoplayNext = state.autoplayNext,
                    onToggleAutoplay = onToggleAutoplay,
                    subtitlesOffByDefault = state.subtitlesOffByDefault,
                    onToggleSubtitlesOffDefault = onToggleSubtitlesOffDefault,
                    onOpenSubtitlesTab = onOpenSubtitlesTab,
                )
            }

            state.error?.let { message ->
                if (state.inPip) SmallMessage(message, Modifier.fillMaxSize().background(Color.Black)) else ErrorMessage(
                    message = message,
                    canRetry = state.canRetry,
                    onRetry = onRetry,
                    onOtherStreams = onOtherStreams,
                    onClose = onBack,
                    otherPlayer = otherPlayer,
                    onOtherPlayer = onOtherPlayer,
                    modifier = Modifier.fillMaxSize().background(Color.Black),
                )
            }

            // In-player Source Chooser sits above controls AND error screen so users never leave the player.
            if (!onTv && !state.inPip) {
                state.sourceTarget?.let { target ->
                    PlayerSourcesDrawer(
                        target = target,
                        currentStream = currentStream,
                        currentUrl = currentUrl,
                        currentVideoId = currentVideoId,
                        isPlaybackActive = state.isPlaying && !state.buffering,
                        resolvingStreamId = state.resolvingStreamId,
                        resolveError = state.resolveError,
                        showVisualizer = state.showSourceVisualizer,
                        onPickLocal = onPickLocalSource,
                        onPickStream = onPickStreamSource,
                        onDismiss = onCloseSources,
                    )
                }
            }
        }
    }
}

@Composable
private fun SwipeToUnlockBar(
    onDragChanged: (Boolean) -> Unit,
    onUnlock: () -> Unit,
) {
    val trackHeight = 50.dp
    val thumbSize = 42.dp
    val density = LocalDensity.current
    val thumbAndPaddingPx = with(density) { (thumbSize + 8.dp).toPx() }
    var measuredWidthPx by remember { mutableFloatStateOf(with(density) { 260.dp.toPx() }) }
    val maxDragPx = (measuredWidthPx - thumbAndPaddingPx).coerceAtLeast(1f)
    val accent = PlayerOverlayTheme.accent
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    var triggered by remember { mutableStateOf(false) }
    val fraction = (offsetX.value / maxDragPx).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .widthIn(min = 248.dp, max = 310.dp)
            .height(trackHeight)
            .onSizeChanged { size ->
                if (size.width > 0) measuredWidthPx = size.width.toFloat()
            }
            .clip(CircleShape)
            .background(OverlayGlassBg)
            .border(0.9.dp, OverlayGlassRim, CircleShape),
        contentAlignment = Alignment.CenterStart,
    ) {
        // Fill tint trailing the thumb.
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction)
                .background(accent.copy(alpha = 0.28f)),
        )
        Text(
            if (fraction >= 0.78f) "Unlocking…" else "Swipe to unlock  ››",
            color = Color.White.copy(alpha = (0.92f - fraction * 0.55f).coerceAtLeast(0.4f)),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(start = 52.dp, end = 16.dp)
                .alpha(if (fraction > 0.15f && fraction < 0.78f) 0.78f else 1f),
        )
        Box(
            modifier = Modifier
                .padding(start = 4.dp)
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .size(thumbSize)
                .clip(CircleShape)
                .background(if (fraction >= 0.8f) accent else Color.White.copy(alpha = 0.92f))
                .pointerInput(maxDragPx) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            triggered = false
                            onDragChanged(true)
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            if (triggered) return@detectHorizontalDragGestures
                            val next = (offsetX.value + dragAmount).coerceIn(0f, maxDragPx)
                            scope.launch { offsetX.snapTo(next) }
                            if (next >= maxDragPx * 0.86f) {
                                triggered = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onDragChanged(false)
                                onUnlock()
                            }
                        },
                        onDragEnd = {
                            onDragChanged(false)
                            if (!triggered) {
                                scope.launch { offsetX.animateTo(0f, spring()) }
                            }
                        },
                        onDragCancel = {
                            onDragChanged(false)
                            if (!triggered) {
                                scope.launch { offsetX.animateTo(0f, spring()) }
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (fraction >= 0.8f) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                contentDescription = "Swipe to unlock",
                tint = PlayerOverlayTheme.onAccent,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun BoxScope.TvWaiting(state: PlayerUiState, hasOthers: Boolean, onOtherStreams: () -> Unit) {
    Curtain(state.waiting) {
        Column(Modifier.fillMaxSize().padding(top = 352.dp, start = 160.dp, end = 160.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(state.title, style = posterFor(state.title, MaterialTheme.typography.headlineMedium), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            state.subtitle?.takeIf { it.isNotBlank() }?.let { Text(it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, color = Stage.Mid, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Text(state.loadingText?.replace("\n", ", ") ?: "Starting", Modifier.padding(top = 22.dp, bottom = 10.dp), style = MaterialTheme.typography.bodyMedium, color = Stage.Read, textAlign = TextAlign.Center, maxLines = 2)
            Box(Modifier.width(260.dp).height(4.dp)) { state.loadingProgress?.let { StartBar(it) } }
        }
    }
    if (hasOthers && state.waiting) OthersAfterAWhile(onOtherStreams)
}

@Composable
private fun StartBar(progress: Float) {
    val shown by animateFloatAsState(progress, tween(900, easing = LinearEasing), label = "start")
    LinearProgressIndicator(
        progress = { shown }, color = PlayerOverlayTheme.accent, trackColor = Color.White.copy(alpha = 0.2f), drawStopIndicator = {},
        modifier = if (onTv) Modifier.fillMaxSize() else Modifier.padding(bottom = 14.dp).width(220.dp).height(4.dp),
    )
}

@Composable
private fun SmallMessage(message: String, modifier: Modifier = Modifier) {
    Box(modifier.padding(8.dp), contentAlignment = Alignment.Center) {
        Text(
            message, color = Color.White, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall,
            maxLines = 5, overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ErrorMessage(
    message: String,
    canRetry: Boolean,
    onRetry: () -> Unit,
    onOtherStreams: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    otherPlayer: String? = null,
    onOtherPlayer: () -> Unit = {},
) {
    if (onTv) return MessagePage(
        if (canRetry) "This version does not play" else "This cannot be played", message, if (canRetry) "Try again" else "Close", if (canRetry) onRetry else onClose, Modifier.background(Stage.Room),
        more = listOfNotNull(if (canRetry) "Other versions" to onOtherStreams else null, otherPlayer?.let { it to onOtherPlayer }),
    )
    Column(
        modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text(
            message, color = Color.White, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (canRetry) {
                Button(onClick = onRetry) { Text("Try again") }
                OutlinedButton(onClick = onOtherStreams) { Text("Other streams") }
                TextButton(onClick = onClose) { Text("Close") }
            } else {
                Button(onClick = onClose) { Text("Close") }
            }
            if (otherPlayer != null) TextButton(onClick = onOtherPlayer) { Text(otherPlayer) }
        }
    }
}
