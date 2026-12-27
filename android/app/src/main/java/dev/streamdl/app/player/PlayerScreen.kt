package dev.streamdl.app.player

import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.streamdl.app.ui.common.Button
import dev.streamdl.app.ui.common.IconButton
import dev.streamdl.app.ui.common.OutlinedButton
import dev.streamdl.app.ui.common.TextButton
import dev.streamdl.app.ui.common.onTv
import dev.streamdl.app.ui.theme.Palette
import dev.streamdl.app.ui.theme.Stage
import dev.streamdl.app.ui.theme.StreamDlTheme
import dev.streamdl.app.ui.theme.posterFor
import dev.streamdl.app.ui.tv.Curtain
import dev.streamdl.app.ui.tv.MessagePage

private val OverlayGlassBg = Color(0x94070B14)
private val OverlayGlassRim = Color(0x38FFFFFF)

internal fun fitShortLabel(fit: PictureFit): String = when (fit) {
    PictureFit.Whole -> "Fit"
    PictureFit.Fill -> "Fill"
    PictureFit.Stretch -> "Stretch"
}

/**
 * Stremio Android-style overlay around the ExoPlayer [PlayerView]:
 * - Top title bar with Back, Aspect Ratio (`Fit`/`Fill`/`Stretch`), Lock toggle, Next Episode / Live badge
 * - Screen-lock unlock pill when locked
 * - Floating pills for hold-to-2× speed, resize toggle, and double-tap seek feedback
 * - Frosted obsidian right-edge `PlayerMenuPanel` with rich subtitle styling, sync delay, audio, speed, and decoder toggle
 * - TV controls (`TvControls`, `TvPlayerPanel`, `TvEpisodesPanel`) stay untouched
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
    onToggleSoftware: () -> Unit = {},
) {
    val next by nextUp.state.collectAsState()
    StreamDlTheme {
        val cutout = WindowInsets.displayCutout.asPaddingValues()
        val direction = LocalLayoutDirection.current
        val side: Dp = maxOf(cutout.calculateStartPadding(direction), cutout.calculateEndPadding(direction), if (onTv) 56.dp else 0.dp)
        val sidePx = with(LocalDensity.current) { side.roundToPx() }

        if (onTv && state.controlsVisible && state.menu == null && state.error == null && !state.waiting) MenuBackHandler(onHideControls)

        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (videoView != null) {
                AndroidView(
                    factory = { videoView },
                    update = { view ->
                        if (!onTv) keepControlsClear(view, sidePx)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (onTv && state.error == null && !state.inPip) TvWaiting(state, hasOthers, onOtherStreams)

            if (!onTv && state.waiting && state.error == null && !state.inPip) {
                CircularProgressIndicator(Modifier.align(Alignment.Center).size(48.dp), color = Color.White)
            }

            if (!onTv && hasOthers && state.waiting && state.error == null && !state.inPip) OthersAfterAWhile(onOtherStreams)

            if (state.reconnecting && state.error == null) LiveReconnecting(small = state.inPip, modifier = Modifier.align(Alignment.Center))

            val loadingText = state.loadingText
            if (loadingText != null && (state.waiting && !onTv || state.buffering) && state.error == null && !state.inPip) {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.5f).padding(top = 48.dp, start = 32.dp, end = 32.dp)) {
                    Column(Modifier.align(Alignment.TopCenter), horizontalAlignment = Alignment.CenterHorizontally) {
                        state.loadingProgress?.takeIf { state.waiting }?.let { StartBar(it) }
                        Text(if (onTv) loadingText.replace("\n", ", ") else loadingText, color = Color.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    }
                }
            }

            val waitingAlpha by animateFloatAsState(if (state.waiting) 1f else 0f, tween(250), label = "waiting")
            val barAlpha by remember {
                derivedStateOf {
                    if (state.inPip || state.error != null || state.locked) 0f
                    else maxOf(if (onTv) 0f else waitingAlpha, state.controlsAlpha)
                }
            }
            val barShown by remember { derivedStateOf { barAlpha > 0f } }
            if (barShown && tv != null) TvControls(
                state.film, tv, alpha = { barAlpha }, live = state.live, seeks = !state.unseekable, hasNext = next.next != null && !state.live, hasEpisodes = next.episodes.isNotEmpty() && !state.live,
                onNext = nextUp::next, onGoLive = if (state.behindLive) onGoLive else null, elsewhere = state.live && otherPlayer != null,
            )
            else if (barShown) {
                TitleBar(
                    state,
                    side = side,
                    onBack = onBack,
                    onNext = if (next.next != null && !state.live) nextUp::next else null,
                    onGoLive = if (state.behindLive) onGoLive else null,
                    resizeLabel = if (!state.waiting) fitShortLabel(state.film.fit) else null,
                    onCycleResize = if (!state.waiting) onCycleResize else null,
                    onLock = if (!state.waiting) onToggleLock else null,
                    modifier = Modifier.align(Alignment.TopStart).graphicsLayer { alpha = barAlpha },
                )
            }

            // Locked-screen floating unlock pill (phone/tablet only)
            if (!onTv && state.locked && !state.inPip && state.error == null) {
                AnimatedVisibility(
                    visible = state.unlockHintVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 36.dp),
                ) {
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .background(OverlayGlassBg)
                            .border(0.8.dp, OverlayGlassRim, CircleShape)
                            .clickable(onClick = onToggleLock)
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text("Locked · Tap to unlock", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Hold-to-2x speed pill & quick action feedback toast (resize / double-tap seek)
            if (!onTv && !state.inPip && state.error == null) {
                val pillText = when {
                    state.holding2x -> "2× ▸▸"
                    state.statusPill != null -> state.statusPill
                    else -> null
                }
                AnimatedVisibility(
                    visible = pillText != null,
                    enter = fadeIn(tween(120)),
                    exit = fadeOut(tween(180)),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 68.dp),
                ) {
                    pillText?.let { text ->
                        Text(
                            text,
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(OverlayGlassBg)
                                .border(0.8.dp, OverlayGlassRim, CircleShape)
                                .padding(horizontal = 18.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            SwipeHint(state.swipe, Modifier.align(Alignment.TopCenter).padding(top = 72.dp))

            if (state.error == null && !state.waiting && !state.inPip && !state.locked) SkipIntroLayer(skipIntro, state.controlsVisible, onSeekTo, side, onGone = { state.film.goTo(TvKey.Play) })
            if (state.error == null && !state.locked) NextUpLayer(next, nextUp, small = state.inPip, side = side, controls = barShown)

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
                    resizeLabel = fitShortLabel(state.film.fit),
                    onCycleResize = onCycleResize,
                    preferSoftware = state.preferSoftware,
                    onToggleSoftware = onToggleSoftware,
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
        }
    }
}

internal fun keepControlsClear(playerView: View, side: Int) {
    val controller = playerView.findViewById<ViewGroup>(androidx.media3.ui.R.id.exo_controller) ?: return
    if (controller.clipToPadding) {
        controller.clipToPadding = false
        controller.findViewById<View>(androidx.media3.ui.R.id.exo_bottom_bar)?.background = null
        controller.findViewById<View>(androidx.media3.ui.R.id.exo_controls_background)?.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xAA04060C.toInt(), 0x4404060C.toInt(), 0xCC04060C.toInt()),
        )
    }
    controller.setPadding(side, 0, side, 0)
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
        progress = { shown }, color = if (Palette.isLight) Color(0xFF8CC8FF) else Palette.Amber, trackColor = Color.White.copy(alpha = 0.2f), drawStopIndicator = {},
        modifier = if (onTv) Modifier.fillMaxSize() else Modifier.padding(bottom = 14.dp).width(220.dp).height(4.dp),
    )
}

@Composable
private fun TitleBar(
    state: PlayerUiState,
    side: Dp,
    onBack: () -> Unit,
    onNext: (() -> Unit)?,
    onGoLive: (() -> Unit)?,
    resizeLabel: String?,
    onCycleResize: (() -> Unit)?,
    onLock: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = side).padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
        }
        Column(Modifier.weight(1f).padding(end = 6.dp)) {
            Text(state.title, color = Color.White, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            state.subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (resizeLabel != null && onCycleResize != null) {
            Text(
                resizeLabel,
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(OverlayGlassBg)
                    .border(0.7.dp, OverlayGlassRim, CircleShape)
                    .clickable(onClick = onCycleResize)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
        if (onLock != null) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(OverlayGlassBg)
                    .border(0.7.dp, OverlayGlassRim, CircleShape)
                    .clickable(onClick = onLock),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = "Lock controls", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
        if (onNext != null) NextEpisodeButton(onNext)
        if (state.live) LiveBadge(onGoLive)
    }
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
