package io.github.sudiptasn.streamshelf.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.sudiptasn.streamshelf.ui.common.Button
import io.github.sudiptasn.streamshelf.ui.common.EpisodeArtwork
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.common.WhiteButton
import io.github.sudiptasn.streamshelf.ui.common.onTv
import io.github.sudiptasn.streamshelf.ui.icons.Icons
import io.github.sudiptasn.streamshelf.ui.icons.PlayArrow
import io.github.sudiptasn.streamshelf.ui.icons.SkipNext
import io.github.sudiptasn.streamshelf.ui.theme.Overline
import io.github.sudiptasn.streamshelf.ui.theme.Palette

private val NetflixCardBg: Color get() = PlayerOverlayTheme.glassSolidBg
private val NetflixCardRim: Color get() = PlayerOverlayTheme.rimStrong
private val NetflixButtonBase: Color get() = PlayerOverlayTheme.buttonBase
private val NetflixCreditsBg: Color get() = PlayerOverlayTheme.creditsBg

/** The "Next episode" button of the player's title bar. */
@Composable
fun NextEpisodeButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    WhiteButton(onClick, modifier) {
        Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(6.dp))
        Text("Next episode", maxLines = 1)
    }
}

/**
 * The floating popup card of [NextUp] near the end of an episode.
 * On phone/tablet it renders bottom-right in Netflix style (leaving the show visible behind it),
 * with a sweeping progress-fill `"Next Episode"` button and `"Watch Credits"` dismiss pill.
 * [small]: the picture-in-picture window, which takes no touch: one line says what is going on.
 */
@Composable
fun BoxScope.NextUpLayer(state: NextUpState, nextUp: NextUp, small: Boolean, side: Dp = 0.dp, controls: Boolean = false) {
    val card = state.card ?: return
    val next = state.next ?: return
    if (small) {
        SmallNote(card)
    } else if (onTv) {
        TvNextUp(next, card, controls, onPlay = nextUp::next, onChoose = nextUp::choose, onKeepWatching = nextUp::keepWatching, onCancel = nextUp::cancel)
    } else {
        AnimatedVisibility(
            visible = true,
            enter = fadeIn(tween(220)) + slideInVertically(tween(240)) { it / 3 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { it / 4 },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(horizontal = side)
                .padding(start = 16.dp, end = 20.dp, bottom = if (controls) 118.dp else 28.dp),
        ) {
            Card(
                next, card, state.status,
                onPlay = nextUp::next, onChoose = nextUp::choose, onKeepWatching = nextUp::keepWatching, onCancel = nextUp::cancel,
            )
        }
    }
}

/**
 * Computes the sweep fill target (0..1) for the Next Up countdown.
 * When `offerSeconds == totalSeconds` on the opening second, sweeps toward `1f / totalSeconds`
 * (avoiding a 1-second `0f` stall), and reaches `1.0f` when `offerSeconds == 1` (avoiding a `0.9f` stop).
 */
internal fun nextUpSweepTarget(offerSeconds: Int?, totalSeconds: Int): Float = when {
    offerSeconds == null -> 1f
    totalSeconds <= 0 -> 0f
    else -> ((totalSeconds - offerSeconds + 1).toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
}

@Composable
internal fun rememberNextUpSweep(next: NextUpEpisode, card: NextUpCard): Float {
    val offerSeconds = (card as? NextUpCard.Offer)?.seconds
    var totalSeconds by remember(next.code, next.title, card::class) {
        mutableIntStateOf(offerSeconds ?: 0)
    }
    if (offerSeconds != null && offerSeconds > totalSeconds) {
        totalSeconds = offerSeconds
    }
    val targetProgress = nextUpSweepTarget(offerSeconds, totalSeconds)
    val sweep = remember(next.code, next.title, card::class) { Animatable(0f) }
    LaunchedEffect(targetProgress, offerSeconds) {
        if (offerSeconds == null) {
            sweep.snapTo(1f)
        } else {
            sweep.animateTo(
                targetValue = targetProgress,
                animationSpec = tween(durationMillis = 950, easing = LinearEasing),
            )
        }
    }
    return sweep.value
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Card(
    next: NextUpEpisode,
    card: NextUpCard,
    status: String?,
    onPlay: () -> Unit,
    onChoose: () -> Unit,
    onKeepWatching: () -> Unit,
    onCancel: () -> Unit,
) {
    val textScale = LocalDensity.current.fontScale
    val heading = if (card == NextUpCard.StillThere) "Are you still watching?" else "Next episode"
    val shape = RoundedCornerShape(20.dp)
    val sweep = rememberNextUpSweep(next, card)

    Column(
        modifier = Modifier
            .widthIn(min = 272.dp, max = 372.dp * textScale.coerceIn(1f, 1.35f))
            .shadow(16.dp, shape, ambientColor = Color.Black.copy(alpha = 0.45f), spotColor = Color.Black.copy(alpha = 0.55f))
            .clip(shape)
            .background(NetflixCardBg)
            .border(0.9.dp, NetflixCardRim, shape)
            .padding(14.dp)
            .semantics { paneTitle = heading },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                EpisodeArtwork(
                    next.picture, next.showPicture, next.title,
                    Modifier.width(108.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)),
                    showTitle = false,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(heading.uppercase(), style = Overline, color = PlayerOverlayTheme.accent)
                    Text(
                        next.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = PlayerOverlayTheme.text,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val note = when (card) {
                        is NextUpCard.Offer -> card.seconds?.let { "Playing in ${it}\u00A0s" } ?: "Up next"
                        NextUpCard.Choose -> "No stream from the same source"
                        NextUpCard.MobileData -> "You are not on Wi-Fi"
                        NextUpCard.Working -> status ?: "Checking local files…"
                        NextUpCard.Offline -> "You are offline"
                        NextUpCard.StillThere -> null
                    }
                    if (note != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (card == NextUpCard.Working) CircularProgressIndicator(Modifier.size(13.dp), strokeWidth = 2.dp, color = PlayerOverlayTheme.accent)
                            Text(note, style = MaterialTheme.typography.labelSmall, color = PlayerOverlayTheme.textDim)
                        }
                    }
                }
            }
        }
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            when (card) {
                is NextUpCard.Offer -> {
                    NetflixCountdownButton(
                        label = "Next Episode",
                        progress = if (card.seconds == null) 1f else sweep,
                        onClick = onPlay,
                    )
                    CreditsButton(onClick = onCancel)
                }
                NextUpCard.MobileData -> {
                    Button(onClick = onPlay) { Text("Play now") }
                    TextButton(onClick = onCancel) { Text("Cancel", color = Color.White.copy(alpha = 0.85f)) }
                }
                NextUpCard.Choose -> {
                    Button(onClick = onChoose) { Text("Choose a stream") }
                    TextButton(onClick = onCancel) { Text("Cancel", color = Color.White.copy(alpha = 0.85f)) }
                }
                NextUpCard.Offline -> {
                    Button(onClick = onPlay) { Text("Try again") }
                    TextButton(onClick = onCancel) { Text("Cancel", color = Color.White.copy(alpha = 0.85f)) }
                }
                NextUpCard.StillThere -> {
                    Button(onClick = onKeepWatching) { Text("Keep watching") }
                    TextButton(onClick = onCancel) { Text("Stop", color = Color.White.copy(alpha = 0.85f)) }
                }
                NextUpCard.Working -> {
                    CreditsButton(label = "Choose source", onClick = onChoose)
                    TextButton(onClick = onCancel) { Text("Cancel", color = Color.White.copy(alpha = 0.85f)) }
                }
            }
        }
    }
}

/** Netflix-signature button whose bright fill sweeps left-to-right across the countdown. */
@Composable
private fun NetflixCountdownButton(label: String, progress: Float, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    val fill = progress.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .height(40.dp)
            .clip(shape)
            .background(NetflixButtonBase)
            .drawBehind {
                drawRect(
                    color = PlayerOverlayTheme.accent,
                    size = Size(size.width * fill, size.height),
                )
            }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        // Base light text (visible on the unfilled track).
        Row(
            Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = Color.White, maxLines = 1)
        }
        // Dark ink clipped to the lit sweeping bar for crisp contrast everywhere.
        Row(
            Modifier
                .drawWithContent {
                    clipRect(right = size.width * fill) {
                        this@drawWithContent.drawContent()
                    }
                }
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = PlayerOverlayTheme.onAccent, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = PlayerOverlayTheme.onAccent, maxLines = 1)
        }
    }
}

@Composable
private fun CreditsButton(label: String = "Watch Credits", onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .height(40.dp)
            .clip(shape)
            .background(NetflixCreditsBg)
            .border(0.75.dp, Color(0x38FFFFFF), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = Color.White, maxLines = 1)
    }
}

@Composable
private fun BoxScope.SmallNote(card: NextUpCard) {
    val text = when (card) {
        is NextUpCard.Offer -> card.seconds?.let { "Next episode in $it\u00A0s" } ?: return
        NextUpCard.Working -> "Next episode..."
        NextUpCard.Choose -> "Open to choose a stream"
        NextUpCard.MobileData -> "Open to use mobile data"
        NextUpCard.Offline -> "No connection"
        NextUpCard.StillThere -> "Still watching?"
    }
    Text(
        text, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.align(Alignment.TopCenter).padding(6.dp).clip(MaterialTheme.shapes.extraSmall)
            .background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
