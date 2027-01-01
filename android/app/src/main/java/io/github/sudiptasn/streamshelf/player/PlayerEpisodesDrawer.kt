package io.github.sudiptasn.streamshelf.player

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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons as ComposeIcons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.sudiptasn.streamshelf.bridge.Video
import io.github.sudiptasn.streamshelf.local.LocalLibraryRegistry
import io.github.sudiptasn.streamshelf.ui.common.EpisodeArtwork
import io.github.sudiptasn.streamshelf.ui.common.FilterChip
import io.github.sudiptasn.streamshelf.ui.common.IconButton
import io.github.sudiptasn.streamshelf.ui.common.episodeCode
import io.github.sudiptasn.streamshelf.ui.icons.CheckCircle
import io.github.sudiptasn.streamshelf.ui.icons.Close
import io.github.sudiptasn.streamshelf.ui.icons.Icons
import io.github.sudiptasn.streamshelf.ui.settings.FeedState
import io.github.sudiptasn.streamshelf.ui.theme.Palette

private val DrawerBg: Color get() = PlayerOverlayTheme.panelBg
private val DrawerRim: Color get() = PlayerOverlayTheme.rim
private val DrawerText: Color get() = PlayerOverlayTheme.text
private val DrawerTextDim: Color get() = PlayerOverlayTheme.textDim
private val DrawerCardBg: Color get() = PlayerOverlayTheme.cardBg
private val DrawerPlayingBg: Color get() = PlayerOverlayTheme.cardActiveBg

/**
 * Stremio-Enhanced style slide-in Season Overview drawer inside the phone/tablet player:
 * season selector chips, episode thumbnails, air dates, watched marks, overview snippets,
 * local-file badges, instant tap-to-play (local → #1 → #2 → #3), and a quick Sources picker.
 */
@Composable
internal fun BoxScope.PlayerEpisodesDrawer(
    showTitle: String,
    metaId: String,
    showPicture: String?,
    episodes: List<Video>,
    playingVideoId: String,
    playingSeason: Int?,
    isPlaybackActive: Boolean = true,
    showVisualizer: Boolean = true,
    onPlayEpisode: (Video) -> Unit,
    onChooseSources: (Video) -> Unit,
    onDismiss: () -> Unit,
) {
    MenuBackHandler(onBack = onDismiss)
    val accent = PlayerOverlayTheme.accent
    val feedPrefs by FeedState.prefs.collectAsState()
    val seasons = remember(episodes) {
        episodes.mapNotNull { it.season }.distinct().sortedWith(compareBy { if (it == 0) Int.MAX_VALUE else it })
    }
    var selectedSeason by remember(playingVideoId, seasons) {
        mutableStateOf(
            playingSeason?.takeIf { it in seasons }
                ?: episodes.firstOrNull { it.id == playingVideoId }?.season
                ?: seasons.firstOrNull(),
        )
    }
    val seasonEpisodes = remember(episodes, selectedSeason) {
        if (seasons.isEmpty()) episodes
        else episodes.filter { it.season == selectedSeason }.sortedBy { it.episode ?: Int.MAX_VALUE }
    }
    val listState = rememberLazyListState()
    val seasonRowState = rememberLazyListState()
    var seasonInitialized by remember(playingVideoId, seasons) { mutableStateOf(false) }
    LaunchedEffect(selectedSeason, seasons) {
        val seasonIdx = seasons.indexOf(selectedSeason)
        if (seasonIdx >= 0) {
            if (!seasonInitialized) {
                seasonRowState.scrollToItem(seasonIdx)
                seasonInitialized = true
            } else {
                seasonRowState.animateScrollToItem(seasonIdx)
            }
        }
    }
    LaunchedEffect(selectedSeason, playingVideoId) {
        val idx = seasonEpisodes.indexOfFirst { it.id == playingVideoId }
        if (idx >= 0) listState.scrollToItem((idx - 1).coerceAtLeast(0))
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.48f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Close episodes", onClick = onDismiss),
    )
    val shape = RoundedCornerShape(24.dp)
    Surface(
        color = DrawerBg,
        contentColor = DrawerText,
        shape = shape,
        tonalElevation = 0.dp,
        shadowElevation = 14.dp,
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(12.dp)
            .width(404.dp)
            .fillMaxHeight()
            .border(0.85.dp, DrawerRim, shape),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 10.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Episodes", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = DrawerText)
                    if (showTitle.isNotBlank()) {
                        Text(showTitle, style = MaterialTheme.typography.labelSmall, color = DrawerTextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close episodes", tint = DrawerText) }
            }

            if (seasons.size > 1) {
                LazyRow(
                    state = seasonRowState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(seasons, key = { it }) { season ->
                        val selected = season == selectedSeason
                        FilterChip(
                            selected = selected,
                            onClick = { selectedSeason = season },
                            label = { Text(if (season == 0) "Specials" else "Season $season", maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = DrawerCardBg,
                                labelColor = DrawerTextDim,
                                selectedContainerColor = accent.copy(alpha = 0.24f),
                                selectedLabelColor = accent,
                            ),
                        )
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(seasonEpisodes, key = { it.id }) { ep ->
                    val isPlaying = ep.id == playingVideoId
                    val hasLocal = remember(metaId, ep.id, LocalLibraryRegistry.current.totalFiles) {
                        LocalLibraryRegistry.current.findMatch(
                            metaId = metaId,
                            title = showTitle,
                            isSeries = true,
                            season = ep.season,
                            episode = ep.episode,
                        ) != null
                    }
                    val cardShape = RoundedCornerShape(14.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(if (isPlaying) DrawerPlayingBg else DrawerCardBg)
                            .border(0.7.dp, if (isPlaying) accent.copy(alpha = 0.65f) else DrawerRim, cardShape)
                            .clickable(role = Role.Button) {
                                if (!isPlaying) onPlayEpisode(ep) else onDismiss()
                            }
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val blurSpoiler = feedPrefs.blurUnwatchedThumbs && !ep.watched && !ep.thumbnail.isNullOrBlank()
                        Box(Modifier.width(108.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(9.dp))) {
                            EpisodeArtwork(
                                ep.thumbnail,
                                showPicture,
                                ep.title,
                                if (blurSpoiler) Modifier.fillMaxSize().blur(16.dp).alpha(0.18f) else Modifier.fillMaxSize(),
                                number = ep.episode?.toString(),
                                showTitle = false,
                            )
                            if (blurSpoiler) {
                                Box(
                                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("Spoiler", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = Color.White.copy(alpha = 0.92f))
                                }
                            }
                            if (isPlaying || hasLocal) {
                                Text(
                                    if (isPlaying) "PLAYING" else "LOCAL",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (isPlaying) PlayerOverlayTheme.onAccent else PlayerOverlayTheme.mint,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(4.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(if (isPlaying) accent else PlayerOverlayTheme.glassBg)
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                )
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                val code = episodeCode(ep.season, ep.episode)
                                Text(
                                    listOfNotNull(code, ep.title.takeIf { it.isNotBlank() }).joinToString(" · ").ifBlank { "Episode" },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.SemiBold),
                                    color = if (isPlaying) accent else DrawerText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (ep.watched) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Watched", tint = PlayerOverlayTheme.mint, modifier = Modifier.size(14.dp))
                                }
                            }
                            ep.released?.take(10)?.takeIf { it.isNotBlank() }?.let { date ->
                                Text(date, style = MaterialTheme.typography.labelSmall, color = DrawerTextDim)
                            }
                            ep.overview?.takeIf { it.isNotBlank() }?.let { desc ->
                                Text(desc, style = MaterialTheme.typography.bodySmall, color = DrawerTextDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (isPlaying && showVisualizer) {
                            SourceSwitchVisualizer(barCount = 4, compact = true, active = isPlaybackActive, tint = accent)
                        }
                        IconButton(onClick = { onChooseSources(ep) }, modifier = Modifier.size(36.dp)) {
                            Icon(ComposeIcons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = "Choose source for ${ep.title}", tint = DrawerTextDim, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
