package dev.streamdl.app.player

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.streamdl.app.bridge.CoreEvent
import dev.streamdl.app.bridge.DownloadState
import dev.streamdl.app.bridge.StreamGroup
import dev.streamdl.app.bridge.StreamItem
import dev.streamdl.app.bridge.StreamSource
import dev.streamdl.app.core.CoreProvider
import dev.streamdl.app.core.ioDispatcher
import dev.streamdl.app.core.newRequestId
import dev.streamdl.app.local.LocalLibraryRegistry
import dev.streamdl.app.ui.common.FilterChip
import dev.streamdl.app.ui.common.IconButton
import dev.streamdl.app.ui.common.formatBytes
import dev.streamdl.app.ui.icons.Close
import dev.streamdl.app.ui.icons.Icons
import dev.streamdl.app.ui.icons.PlayArrow
import dev.streamdl.app.ui.icons.Refresh
import dev.streamdl.app.ui.theme.Palette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private val SourceDrawerBg: Color get() = PlayerOverlayTheme.panelBg
private val SourceDrawerRim: Color get() = PlayerOverlayTheme.rim
private val SourceDrawerText: Color get() = PlayerOverlayTheme.text
private val SourceDrawerTextDim: Color get() = PlayerOverlayTheme.textDim
private val SourceDrawerCardBg: Color get() = PlayerOverlayTheme.cardBg
private val SourceDrawerCurrentBg: Color get() = PlayerOverlayTheme.cardActiveBg
private val SourceSizeRegex = Regex("""\d\s?[GM]i?B\b""", RegexOption.IGNORE_CASE)

/** Active target for the in-player source chooser drawer. */
internal data class SourceTarget(
    val request: PlayRequest,
    val finished: Boolean,
)

/**
 * Animated equalizer/wave visualizer displayed in the player while checking local files
 * and cycling through fallback streams (`#1 → #2 → #3`). Respects the Settings toggle.
 */
@Composable
internal fun SourceSwitchVisualizer(
    modifier: Modifier = Modifier,
    barCount: Int = 7,
    compact: Boolean = false,
) {
    val accent = PlayerOverlayTheme.accent
    val transition = rememberInfiniteTransition(label = "sourceVisualizer")
    val barWidth = if (compact) 3.5.dp else 4.5.dp
    val maxHeight = if (compact) 18.dp else 32.dp
    val minHeight = if (compact) 5.dp else 8.dp
    val spacing = if (compact) 3.5.dp else 5.dp
    val heights = List(barCount) { idx ->
        val dist = kotlin.math.abs(idx - (barCount - 1) / 2f)
        val duration = 420 + idx * 65
        val targetFrac = (1f - dist * 0.14f).coerceIn(0.45f, 1f)
        transition.animateFloat(
            initialValue = 0.22f,
            targetValue = targetFrac,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = duration, delayMillis = idx * 55, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "bar$idx",
        )
    }

    Row(
        modifier = modifier
            .then(
                if (compact) {
                    Modifier
                } else {
                    Modifier
                        .clip(CircleShape)
                        .background(PlayerOverlayTheme.glassBg)
                        .border(0.8.dp, PlayerOverlayTheme.rimStrong, CircleShape)
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                },
            ),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        heights.forEachIndexed { idx, anim ->
            val h = minHeight + (maxHeight - minHeight) * anim.value
            val brush = if (idx % 2 == 0) {
                Brush.verticalGradient(listOf(Color.White, accent))
            } else {
                Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.55f)))
            }
            Box(
                Modifier
                    .width(barWidth)
                    .height(h)
                    .clip(CircleShape)
                    .background(brush),
            )
        }
    }
}

private data class LocalCandidate(val path: String, val label: String, val detail: String)

/**
 * In-player dark frosted obsidian source chooser drawer so users NEVER get kicked back to the
 * episode screen to pick a stream, retry after an error, or switch episodes/sources.
 */
@Composable
internal fun BoxScope.PlayerSourcesDrawer(
    target: SourceTarget,
    currentStream: StreamItem?,
    resolvingStreamId: String?,
    resolveError: String?,
    showVisualizer: Boolean,
    onPickLocal: (String) -> Unit,
    onPickStream: (StreamItem) -> Unit,
    onDismiss: () -> Unit,
) {
    MenuBackHandler(onBack = onDismiss)
    val req = target.request
    val accent = PlayerOverlayTheme.accent
    var reloadTick by remember { mutableIntStateOf(0) }
    var loading by remember(req.videoId, reloadTick) { mutableStateOf(true) }
    var selectedAddon by remember(req.videoId) { mutableStateOf<String?>(null) }
    var localCandidate by remember(req.metaId, req.videoId) { mutableStateOf<LocalCandidate?>(null) }
    val groups = remember(req.videoId, reloadTick) { mutableStateListOf<StreamGroup>() }

    // Look up completed app downloads + scanned local library files for this video.
    LaunchedEffect(req.metaId, req.videoId) {
        val downloadPath = runCatching {
            withContext(ioDispatcher) {
                CoreProvider.get().downloadBadges(req.metaId)
                    .firstOrNull { it.videoId == req.videoId && it.state == DownloadState.COMPLETED }
                    ?.filePath
            }
        }.getOrNull()
        localCandidate = if (downloadPath != null) {
            LocalCandidate(downloadPath, "Play downloaded file", "Stored on device · Instant offline playback")
        } else {
            LocalLibraryRegistry.current.findMatch(
                metaId = req.metaId,
                title = req.title,
                isSeries = req.kind == "series" || req.season != null || req.episode != null,
                season = req.season,
                episode = req.episode,
            )?.let { LocalCandidate(it.uri, "Play from local files", it.fileName) }
        }
    }

    // Fetch streams live across all installed addons directly inside the player.
    LaunchedEffect(req.kind, req.metaId, req.videoId, reloadTick) {
        loading = true
        groups.clear()
        val id = newRequestId()
        val core = runCatching { CoreProvider.await() }.getOrNull()
        if (core == null) {
            loading = false
            return@LaunchedEffect
        }
        var finished = false
        try {
            withTimeoutOrNull(45_000L) {
                core.events
                    .onSubscription { withContext(ioDispatcher) { core.requestStreams(id, req.kind, req.metaId, req.videoId) } }
                    .collect { event ->
                        when {
                            event is CoreEvent.StreamsLoaded && event.requestId == id -> {
                                val g = event.group
                                val existingIdx = groups.indexOfFirst { it.addonUrl == g.addonUrl }
                                if (existingIdx >= 0) groups[existingIdx] = g else groups.add(g)
                            }
                            event is CoreEvent.StreamsFinished && event.requestId == id -> {
                                finished = true
                                throw SourcesFinishedSignal
                            }
                        }
                    }
            }
        } catch (_: SourcesFinishedSignal) {
            // Normal completion
        } catch (ce: CancellationException) {
            if (!finished) CoroutineScope(ioDispatcher).launch { runCatching { core.cancelStreams(id) } }
            throw ce
        } finally {
            if (!finished) CoroutineScope(ioDispatcher).launch { runCatching { core.cancelStreams(id) } }
            loading = false
        }
    }

    val addonTabs = remember(groups.toList()) {
        groups.filter { it.streams.isNotEmpty() }.map { it.addonUrl to "${it.addonName} (${it.streams.size})" }
    }
    val shownGroups = remember(groups.toList(), selectedAddon) {
        val active = selectedAddon?.takeIf { url -> groups.any { it.addonUrl == url && it.streams.isNotEmpty() } }
        if (active == null) groups.filter { it.streams.isNotEmpty() } else groups.filter { it.addonUrl == active }
    }
    val allStreams = remember(shownGroups) {
        shownGroups.flatMap { g -> g.streams.filter { it.playable && it.source !is StreamSource.External }.map { g.addonName to it } }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Close sources", onClick = onDismiss),
    )
    val shape = RoundedCornerShape(24.dp)
    Surface(
        color = SourceDrawerBg,
        contentColor = SourceDrawerText,
        shape = shape,
        tonalElevation = 0.dp,
        shadowElevation = 16.dp,
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(12.dp)
            .width(420.dp)
            .fillMaxHeight()
            .border(0.85.dp, SourceDrawerRim, shape),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 10.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Choose source", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = SourceDrawerText)
                    val sub = listOfNotNull(req.title.takeIf { it.isNotBlank() }, req.subtitle?.takeIf { it.isNotBlank() }).joinToString(" · ")
                    if (sub.isNotBlank()) {
                        Text(sub, style = MaterialTheme.typography.labelSmall, color = SourceDrawerTextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                IconButton(onClick = { reloadTick++ }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh sources", tint = SourceDrawerTextDim)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close sources", tint = SourceDrawerText)
                }
            }

            if (addonTabs.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "all") {
                        FilterChip(
                            selected = selectedAddon == null,
                            onClick = { selectedAddon = null },
                            label = { Text("All", maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = SourceDrawerCardBg,
                                labelColor = SourceDrawerTextDim,
                                selectedContainerColor = accent.copy(alpha = 0.24f),
                                selectedLabelColor = accent,
                            ),
                        )
                    }
                    items(addonTabs, key = { it.first }) { (url, label) ->
                        FilterChip(
                            selected = selectedAddon == url,
                            onClick = { selectedAddon = url },
                            label = { Text(label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = SourceDrawerCardBg,
                                labelColor = SourceDrawerTextDim,
                                selectedContainerColor = accent.copy(alpha = 0.24f),
                                selectedLabelColor = accent,
                            ),
                        )
                    }
                }
            }

            if (!resolveError.isNullOrBlank()) {
                Text(
                    resolveError,
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Rose,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Palette.Rose.copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }

            if (loading || resolvingStreamId != null) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (showVisualizer) {
                        SourceSwitchVisualizer(barCount = 5, compact = true)
                    } else {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = accent, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        if (resolvingStreamId != null) "Connecting to selected stream…" else "Loading streams from addons…",
                        style = MaterialTheme.typography.labelSmall,
                        color = SourceDrawerTextDim,
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                localCandidate?.let { local ->
                    item(key = "local") {
                        val cardShape = RoundedCornerShape(14.dp)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(cardShape)
                                .background(Palette.Mint.copy(alpha = 0.16f))
                                .border(0.8.dp, Palette.Mint.copy(alpha = 0.45f), cardShape)
                                .clickable(role = Role.Button) { onPickLocal(local.path) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Palette.Mint, modifier = Modifier.size(22.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(local.label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = Palette.Mint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(local.detail, style = MaterialTheme.typography.labelSmall, color = SourceDrawerTextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                if (!loading && allStreams.isEmpty()) {
                    item(key = "empty") {
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val err = groups.firstNotNullOfOrNull { it.error }
                            Text("No playable streams found", style = MaterialTheme.typography.titleSmall, color = SourceDrawerText)
                            if (!err.isNullOrBlank()) {
                                Text(err, style = MaterialTheme.typography.bodySmall, color = SourceDrawerTextDim)
                            }
                        }
                    }
                }

                items(allStreams, key = { (_, s) -> "${s.addonUrl}|${s.id}" }) { (addonName, stream) ->
                    val isCurrent = currentStream != null &&
                        currentStream.videoId == stream.videoId &&
                        currentStream.source == stream.source &&
                        currentStream.addonUrl == stream.addonUrl
                    val isResolving = resolvingStreamId == stream.id
                    val cardShape = RoundedCornerShape(14.dp)
                    val headline = stream.name?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() }?.joinToString(" · ").orEmpty()
                        .ifBlank { addonName }
                    val desc = stream.description?.trim().orEmpty()
                    val sizeHint = stream.sizeBytes?.takeIf { it > 0L && !SourceSizeRegex.containsMatchIn(desc) }?.let(::formatBytes)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(if (isCurrent || isResolving) SourceDrawerCurrentBg else SourceDrawerCardBg)
                            .border(0.75.dp, if (isCurrent || isResolving) accent.copy(alpha = 0.65f) else SourceDrawerRim, cardShape)
                            .clickable(enabled = resolvingStreamId == null, role = Role.Button) { onPickStream(stream) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    headline,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (isCurrent || isResolving) accent else SourceDrawerText,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (isCurrent) {
                                    Text(
                                        "PLAYING",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = PlayerOverlayTheme.onAccent,
                                        modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(accent).padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                            }
                            if (desc.isNotEmpty()) {
                                Text(desc, style = MaterialTheme.typography.bodySmall, color = SourceDrawerTextDim, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                            val meta = listOfNotNull(addonName.takeIf { it.isNotBlank() }, sizeHint).joinToString(" · ")
                            if (meta.isNotEmpty()) {
                                Text(meta, style = MaterialTheme.typography.labelSmall, color = SourceDrawerTextDim.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (isResolving) {
                            CircularProgressIndicator(strokeWidth = 2.dp, color = accent, modifier = Modifier.size(20.dp))
                        } else {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play stream", tint = if (isCurrent) accent else SourceDrawerTextDim, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
    }
}

private object SourcesFinishedSignal : CancellationException()
