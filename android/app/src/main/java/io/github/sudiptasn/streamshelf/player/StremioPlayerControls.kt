package io.github.sudiptasn.streamshelf.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons as ComposeIcons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.sudiptasn.streamshelf.live.clockText
import io.github.sudiptasn.streamshelf.ui.common.IconButton
import io.github.sudiptasn.streamshelf.ui.icons.Audiotrack
import io.github.sudiptasn.streamshelf.ui.icons.Forward10
import io.github.sudiptasn.streamshelf.ui.icons.Icons
import io.github.sudiptasn.streamshelf.ui.icons.OpenInNew
import io.github.sudiptasn.streamshelf.ui.icons.Pause
import io.github.sudiptasn.streamshelf.ui.icons.PlayArrow
import io.github.sudiptasn.streamshelf.ui.icons.Replay10
import io.github.sudiptasn.streamshelf.ui.icons.Settings
import io.github.sudiptasn.streamshelf.ui.icons.Speed
import io.github.sudiptasn.streamshelf.ui.icons.Subtitles
import io.github.sudiptasn.streamshelf.ui.theme.Palette

private fun stremioScrim(): Brush {
    val base = PlayerOverlayTheme.scrimBase
    return Brush.verticalGradient(
        0f to base.copy(alpha = 0.80f),
        0.26f to base.copy(alpha = 0.22f),
        0.50f to base.copy(alpha = 0.10f),
        0.72f to base.copy(alpha = 0.30f),
        1f to base.copy(alpha = 0.88f),
    )
}

private val StremioPlayCircleBg: Color get() = PlayerOverlayTheme.playCircleBg
private val StremioPlayCircleRim: Color get() = PlayerOverlayTheme.rimStrong
private val StremioActionBg = Color(0x00000000)

/**
 * Full custom Jetpack Compose player controls matching **Stremio Android** mobile/tablet layout:
 * - Minimal top bar (Back + Title/Episode + Next/Live badge)
 * - Centered transport cluster (`−10s` · large circular `Play/Pause` · `+10s`)
 * - Bottom scrubber with buffered torrent/HTTP range + toggleable remaining/total clock
 * - Bottom utility bar: Lock · Aspect Ratio · Speed · Subtitles · Audio · External Player · Settings
 *
 * Completely replaces Media3's stock `PlayerView` controller on phone/tablet (TV stays on `TvControls`).
 */
@Composable
internal fun StremioPlayerControls(
    visible: Boolean,
    waitingOnly: Boolean,
    state: PlayerUiState,
    side: Dp,
    hasNext: Boolean,
    otherPlayer: String?,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onGoLive: (() -> Unit)?,
    onTogglePlay: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onScrubbingChanged: (Boolean) -> Unit,
    onBumpTimeout: () -> Unit,
    onLock: () -> Unit,
    onCycleResize: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenSettings: () -> Unit,
    onOtherPlayer: () -> Unit,
    onTapBackground: () -> Unit,
    canPip: Boolean = false,
    onEnterPip: () -> Unit = {},
    hasEpisodes: Boolean = false,
    onOpenEpisodes: () -> Unit = {},
    onOpenSources: () -> Unit = {},
    onHold2xStart: () -> Unit = {},
    onHold2xEnd: () -> Unit = {},
) {
    val accent = PlayerOverlayTheme.accent
    var showRemaining by remember { mutableStateOf(true) }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val statusPad = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // While waiting for the first frame, only the clean top bar (Back + title) is drawn over the spinner.
    if (waitingOnly) {
        Box(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(PlayerOverlayTheme.scrimBase.copy(alpha = 0.72f), Color.Transparent)))
                .padding(top = statusPad, start = side + 8.dp, end = side + 12.dp, bottom = 18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(ComposeIcons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Column(Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(state.title, color = Color.White, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    state.subtitle?.takeIf { it.isNotBlank() }?.let {
                        Text(it, color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        return
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(160)),
        exit = fadeOut(tween(200)),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(stremioScrim())
                // Tapping empty overlay hides controls; holding anywhere on it engages YouTube-style 2x speed.
                .pointerInput(state.live) {
                    detectTapGestures(
                        onTap = { onTapBackground() },
                        onLongPress = if (!state.live) {
                            { onHold2xStart() }
                        } else null,
                        onPress = {
                            try {
                                tryAwaitRelease()
                            } finally {
                                onHold2xEnd()
                            }
                        },
                    )
                },
        ) {
            // 1. TOP BAR
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(top = statusPad + 6.dp, start = side + 10.dp, end = side + 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(onClick = { onBumpTimeout(); onBack() }) {
                    Icon(ComposeIcons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        state.title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    state.subtitle?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            it,
                            color = Color.White.copy(alpha = 0.78f),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (!state.live) {
                    IconButton(onClick = { onBumpTimeout(); onOpenSources() }) {
                        Icon(ComposeIcons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = "Choose source", tint = Color.White)
                    }
                }
                if (canPip) {
                    IconButton(onClick = { onBumpTimeout(); onEnterPip() }) {
                        Icon(ComposeIcons.Rounded.PictureInPictureAlt, contentDescription = "Picture in picture", tint = Color.White)
                    }
                }
                if (state.live) LiveBadge(onGoLive?.let { fn -> { onBumpTimeout(); fn() } })
            }

            // 2. CENTER TRANSPORT CLUSTER (-step · Play/Pause · +step)
            if (!state.buffering) {
                val step = state.seekStepSecs
                Row(
                    Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(38.dp),
                ) {
                    if (!state.unseekable) {
                        Box(
                            Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .clickable { onBumpTimeout(); onSeekBack() },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (step == 10) {
                                Icon(Icons.Rounded.Replay10, contentDescription = "Rewind 10 seconds", tint = Color.White, modifier = Modifier.size(38.dp))
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(ComposeIcons.Rounded.FastRewind, contentDescription = "Rewind $step seconds", tint = Color.White, modifier = Modifier.size(28.dp))
                                    Text("-${step}s", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    Box(
                        Modifier
                            .size(82.dp)
                            .clip(CircleShape)
                            .background(StremioPlayCircleBg)
                            .border(1.2.dp, StremioPlayCircleRim, CircleShape)
                            .clickable { onBumpTimeout(); onTogglePlay() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(48.dp),
                        )
                    }
                    if (!state.unseekable) {
                        Box(
                            Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .clickable { onBumpTimeout(); onSeekForward() },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (step == 10) {
                                Icon(Icons.Rounded.Forward10, contentDescription = "Forward 10 seconds", tint = Color.White, modifier = Modifier.size(38.dp))
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(ComposeIcons.Rounded.FastForward, contentDescription = "Forward $step seconds", tint = Color.White, modifier = Modifier.size(28.dp))
                                    Text("+${step}s", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            // 3. BOTTOM CLUSTER (Scrubber + Stremio Android Action Icon Row)
            BoxWithConstraints(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = side + 18.dp, end = side + 18.dp, bottom = navPad + 10.dp),
            ) {
                val showLabels = maxWidth >= 500.dp
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    // Timeline row
                    if (!state.unseekable) {
                        val duration = state.durationMs.coerceAtLeast(0L)
                        val livePos = if (scrubbing && duration > 0L) (scrubFraction * duration).toLong() else state.positionMs.coerceAtLeast(0L)
                        val progress = if (duration > 0L) (livePos.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f
                        val buffered = if (duration > 0L) (state.bufferedMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f

                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                clockText(livePos),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            )
                            StremioSeekBar(
                                progress = progress,
                                buffered = buffered,
                                accent = accent,
                                enabled = duration > 0L && state.seekable,
                                dragging = scrubbing,
                                onScrubStart = { frac ->
                                    scrubbing = true
                                    scrubFraction = frac
                                    onScrubbingChanged(true)
                                },
                                onScrubMove = { frac ->
                                    scrubFraction = frac
                                },
                                onScrubEnd = { frac ->
                                    scrubbing = false
                                    onScrubbingChanged(false)
                                    if (duration > 0L) onSeekTo((frac * duration).toLong().coerceIn(0L, duration))
                                    onBumpTimeout()
                                },
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                if (duration <= 0L) "--:--"
                                else if (showRemaining) "\u2212" + clockText((duration - livePos).coerceAtLeast(0L))
                                else clockText(duration),
                                color = Color.White.copy(alpha = 0.85f),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        showRemaining = !showRemaining
                                        onBumpTimeout()
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }
                    }

                    // Stremio Android action bar
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ActionTile(
                            icon = ComposeIcons.Rounded.Lock,
                            label = if (showLabels) "Lock" else null,
                            onClick = { onLock() },
                        )
                        ActionTile(
                            customIcon = { AspectRatioGlyph(state.film.fit, Color.White) },
                            label = if (showLabels) fitShortLabel(state.film.fit) else null,
                            contentDescription = "Aspect ratio ${state.film.fit.words}",
                            onClick = { onBumpTimeout(); onCycleResize() },
                        )
                        if (!state.live) {
                            ActionTile(
                                icon = Icons.Rounded.Speed,
                                label = if (showLabels) speedLabel(state.playbackSpeed) else null,
                                highlight = state.playbackSpeed != 1f,
                                accent = accent,
                                onClick = { onOpenSpeed() },
                            )
                        }
                        ActionTile(
                            icon = Icons.Rounded.Subtitles,
                            label = if (showLabels) "Subtitles" else null,
                            contentDescription = "Subtitles",
                            highlight = state.subtitlesActive,
                            accent = accent,
                            onClick = { onOpenSubtitles() },
                        )
                        ActionTile(
                            icon = Icons.Rounded.Audiotrack,
                            label = if (showLabels) "Audio" else null,
                            contentDescription = "Audio",
                            onClick = { onOpenAudio() },
                        )
                        if (hasEpisodes && !state.live) {
                            ActionTile(
                                icon = ComposeIcons.Rounded.VideoLibrary,
                                label = if (showLabels) "Episodes" else null,
                                contentDescription = "Episodes",
                                onClick = { onOpenEpisodes() },
                            )
                        }
                        if (otherPlayer != null) {
                            ActionTile(
                                icon = Icons.AutoMirrored.Rounded.OpenInNew,
                                label = if (showLabels) shortExternalLabel(otherPlayer) else null,
                                contentDescription = otherPlayer,
                                onClick = { onOtherPlayer() },
                            )
                        }
                        ActionTile(
                            icon = Icons.Rounded.Settings,
                            label = if (showLabels) "Settings" else null,
                            contentDescription = "Playback settings",
                            onClick = { onOpenSettings() },
                        )
                    }
                }
            }
        }
    }
}

private fun shortExternalLabel(label: String): String =
    when {
        label.contains("VLC", ignoreCase = true) -> "VLC"
        label.contains("MX", ignoreCase = true) -> "MX"
        label.contains("another", ignoreCase = true) -> "External"
        else -> label.take(10)
    }

@Composable
private fun StremioSeekBar(
    progress: Float,
    buffered: Float,
    accent: Color,
    enabled: Boolean,
    dragging: Boolean,
    onScrubStart: (Float) -> Unit,
    onScrubMove: (Float) -> Unit,
    onScrubEnd: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .height(32.dp)
            .then(
                if (!enabled) Modifier
                else Modifier
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            onScrubEnd(frac)
                        }
                    }
                    .pointerInput(Unit) {
                        var lastFrac = progress
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                lastFrac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                onScrubStart(lastFrac)
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                lastFrac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                onScrubMove(lastFrac)
                            },
                            onDragEnd = { onScrubEnd(lastFrac) },
                            onDragCancel = { onScrubEnd(lastFrac) },
                        )
                    },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxWidth().height(24.dp)) {
            val trackH = (if (dragging) 5.dp else 3.5.dp).toPx()
            val cy = size.height / 2f
            val r = CornerRadius(trackH / 2f, trackH / 2f)
            // Background track
            drawRoundRect(
                color = Color.White.copy(alpha = 0.24f),
                topLeft = Offset(0f, cy - trackH / 2f),
                size = Size(size.width, trackH),
                cornerRadius = r,
            )
            // Buffered / torrent downloaded range
            if (buffered > 0f) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.48f),
                    topLeft = Offset(0f, cy - trackH / 2f),
                    size = Size(size.width * buffered.coerceIn(0f, 1f), trackH),
                    cornerRadius = r,
                )
            }
            // Active played track
            val fillW = size.width * progress.coerceIn(0f, 1f)
            if (fillW > 0f) {
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(0f, cy - trackH / 2f),
                    size = Size(fillW, trackH),
                    cornerRadius = r,
                )
            }
            // Thumb dot
            val thumbR = (if (dragging) 9.dp else 6.5.dp).toPx()
            drawCircle(
                color = accent,
                radius = thumbR,
                center = Offset(fillW.coerceIn(thumbR * 0.5f, size.width - thumbR * 0.5f), cy),
            )
            if (dragging) {
                drawCircle(
                    color = accent.copy(alpha = 0.28f),
                    radius = 15.dp.toPx(),
                    center = Offset(fillW.coerceIn(thumbR * 0.5f, size.width - thumbR * 0.5f), cy),
                )
            }
        }
    }
}

@Composable
private fun ActionTile(
    icon: ImageVector? = null,
    customIcon: (@Composable () -> Unit)? = null,
    label: String?,
    contentDescription: String? = label,
    highlight: Boolean = false,
    accent: Color = Color.White,
    onClick: () -> Unit,
) {
    val tint = if (highlight) accent else Color.White.copy(alpha = 0.94f)
    Column(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(StremioActionBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (customIcon != null) {
            customIcon()
        } else if (icon != null) {
            Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(22.dp))
        }
        if (label != null) {
            Text(
                label,
                color = if (highlight) accent else Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** Crisp inline aspect-ratio glyph matching Fit / Fill / Stretch modes. */
@Composable
private fun AspectRatioGlyph(fit: PictureFit, color: Color) {
    Canvas(Modifier.size(22.dp)) {
        val stroke = 1.8.dp.toPx()
        val padX = 2.dp.toPx()
        val padY = 4.dp.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(padX, padY),
            size = Size(size.width - padX * 2, size.height - padY * 2),
            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
            style = Stroke(width = stroke),
        )
        when (fit) {
            PictureFit.Whole -> {
                // Inner letterboxed frame
                drawRect(
                    color = color.copy(alpha = 0.5f),
                    topLeft = Offset(padX + 3.dp.toPx(), padY + 3.dp.toPx()),
                    size = Size(size.width - (padX + 3.dp.toPx()) * 2, size.height - (padY + 3.dp.toPx()) * 2),
                )
            }
            PictureFit.Fill -> {
                // Diagonal outward arrows vibe
                drawLine(color, Offset(padX + 3.5.dp.toPx(), size.height - padY - 3.5.dp.toPx()), Offset(size.width - padX - 3.5.dp.toPx(), padY + 3.5.dp.toPx()), strokeWidth = stroke * 0.85f)
            }
            PictureFit.Stretch -> {
                // Horizontal expand line
                val cy = size.height / 2f
                drawLine(color, Offset(padX + 3.dp.toPx(), cy), Offset(size.width - padX - 3.dp.toPx(), cy), strokeWidth = stroke)
            }
        }
    }
}
