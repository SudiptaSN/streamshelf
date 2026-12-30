package io.github.sudiptasn.streamshelf.ui.account

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.sudiptasn.streamshelf.platform.AppBackup
import io.github.sudiptasn.streamshelf.platform.Platform
import io.github.sudiptasn.streamshelf.ui.AppViewModel
import io.github.sudiptasn.streamshelf.ui.common.Button
import io.github.sudiptasn.streamshelf.ui.common.OutlinedButton
import io.github.sudiptasn.streamshelf.ui.common.StreamShelfMark
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.theme.royalGlass
import io.github.sudiptasn.streamshelf.ui.icons.Download
import io.github.sudiptasn.streamshelf.ui.icons.Explore
import io.github.sudiptasn.streamshelf.ui.icons.Icons
import io.github.sudiptasn.streamshelf.ui.icons.PlayArrow
import io.github.sudiptasn.streamshelf.ui.settings.BackupRestoreDialog
import io.github.sudiptasn.streamshelf.ui.theme.Palette
import io.github.sudiptasn.streamshelf.ui.theme.ThemePalette
import kotlinx.coroutines.launch

private data class IntroPage(
    val eyebrow: String,
    val title: String,
    val body: String,
    val bullets: List<String>,
    val icon: ImageVector? = null,
    val showRestore: Boolean = false,
    val showSwatches: Boolean = false,
)

private val INTRO_PAGES = listOf(
    IntroPage(
        eyebrow = "WELCOME",
        title = "Meet StreamShelf",
        body = "Your Stremio addons, unified media shelf, offline downloads, and cinema player in one fast app.",
        bullets = listOf(
            "Zero ads, zero tracking, zero hardcoded servers",
            "Works with or without a Stremio account",
            "Built on a native Rust engine & Media3 + FFmpeg",
        ),
    ),
    IntroPage(
        eyebrow = "DISCOVER",
        title = "Any addon, smarter shelf",
        body = "Plug in any addon setup you like—debrid, P2P, HTTP, or custom catalog addons.",
        bullets = listOf(
            "Built-in AIOStreams Auto Preset wizard",
            "More Like This & movie collections",
            "Reorder Home rows & blur unwatched thumbnails",
        ),
        icon = Icons.Rounded.Explore,
    ),
    IntroPage(
        eyebrow = "OFFLINE",
        title = "Downloads & local library",
        body = "Save movies, whole seasons, or full collections cleanly organized on your device.",
        bullets = listOf(
            "BitTorrent & segmented HTTP with Speed Profiles",
            "Magnet links, .torrent files & Smart Categorize",
            "Pre-existing Download/VeloDL & StreamDL files stay visible",
        ),
        icon = Icons.Rounded.Download,
        showRestore = true,
    ),
    IntroPage(
        eyebrow = "PLAYBACK",
        title = "Cinema player & themes",
        body = "Hardware + live FFmpeg decoding paired with Stremio-style gestures and 8 curated palettes.",
        bullets = listOf(
            "Numeric subtitle sizing (1–40 sp) & sync delay",
            "Skip Intro, Next Episode & Incognito mode",
            "Dark, Light & pure True Black (AMOLED) themes",
        ),
        icon = Icons.Rounded.PlayArrow,
        showSwatches = true,
    ),
)

/**
 * First-launch "Getting Started" onboarding carousel with an always-visible Skip button
 * and a shortcut to restore a backup JSON (e.g., when migrating from VeloDL v0.7.8.0-plus).
 */
@Composable
internal fun GettingStartedIntro(
    app: AppViewModel,
    onContinue: () -> Unit,
    onSkipAsGuest: () -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { INTRO_PAGES.size })
    val scope = rememberCoroutineScope()
    var pendingRestore by remember { mutableStateOf<Pair<String, AppBackup.BackupBundle>?>(null) }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF24141D), Color(0xFF0B0710), Palette.Ink),
                    radius = 1200f,
                ),
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Always-visible top bar with Skip
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StreamShelfMark(size = 26.dp)
                Text("StreamShelf", style = MaterialTheme.typography.titleSmall, color = Palette.Text)
            }
            TextButton(onClick = onContinue) {
                Text("Skip", color = Palette.TextDim)
            }
        }

        Column(
            Modifier.fillMaxSize().padding(top = 64.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { index ->
                val page = INTRO_PAGES[index]
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    if (page.icon == null) {
                        StreamShelfMark(
                            size = 104.dp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(26.dp))
                                .border(1.dp, Palette.CardRimTop, RoundedCornerShape(26.dp)),
                        )
                    } else {
                        Box(
                            Modifier
                                .size(88.dp)
                                .royalGlass(RoundedCornerShape(24.dp))
                                .border(1.dp, Palette.CardRimTop, RoundedCornerShape(24.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = page.icon,
                                contentDescription = null,
                                tint = Palette.Amber,
                                modifier = Modifier.size(40.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(28.dp))
                    Text(
                        page.eyebrow,
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.Amber,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        page.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Palette.Text,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        page.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Palette.TextDim,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 380.dp),
                    )
                    Spacer(Modifier.height(22.dp))

                    Column(
                        Modifier
                            .widthIn(max = 400.dp)
                            .fillMaxWidth()
                            .royalGlass(RoundedCornerShape(18.dp))
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        page.bullets.forEach { line ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(Palette.Amber))
                                Text(line, style = MaterialTheme.typography.bodySmall, color = Palette.Text)
                            }
                        }
                    }

                    if (page.showSwatches) {
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                ThemePalette.ROSEY_AMOLED,
                                ThemePalette.LILAC_AMOLED,
                                ThemePalette.ROSE_PINE_MOON,
                                ThemePalette.STARRY_NIGHT,
                                ThemePalette.TOKYO_NIGHT_STORM,
                                ThemePalette.CATPPUCCIN_LAVENDER,
                            ).forEach { palette ->
                                Box(
                                    Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(palette.dark.primary)
                                        .border(1.dp, Palette.Text.copy(alpha = 0.25f), CircleShape),
                                )
                            }
                        }
                    }

                    if (page.showRestore && Platform.current.canBackup) {
                        Spacer(Modifier.height(16.dp))
                        OutlinedButton(onClick = {
                            scope.launch {
                                Platform.current.openBackupFile()
                                    .onSuccess { picked ->
                                        if (picked == null) return@onSuccess
                                        runCatching { AppBackup.decodeBackup(picked.second) }
                                            .onSuccess { pendingRestore = picked.first to it }
                                            .onFailure { app.say(it.message ?: "Invalid backup file.") }
                                    }
                                    .onFailure { app.say(it.message ?: "Could not open backup file.") }
                            }
                        }) {
                            Text("Restore from backup JSON")
                        }
                    }
                }
            }

            // Indicator dots
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 16.dp),
            ) {
                repeat(INTRO_PAGES.size) { i ->
                    val selected = pagerState.currentPage == i
                    val width by animateDpAsState(if (selected) 24.dp else 7.dp, tween(220), label = "dotW")
                    val color by animateColorAsState(if (selected) Palette.Amber else Palette.TextFaint.copy(alpha = 0.45f), tween(220), label = "dotC")
                    Box(Modifier.height(7.dp).widthIn(min = width).clip(CircleShape).background(color))
                }
            }

            // Bottom action row
            val isLast = pagerState.currentPage == INTRO_PAGES.lastIndex
            Column(
                Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        if (isLast) onContinue()
                        else scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                ) {
                    Text(if (isLast) "Get started" else "Next", style = MaterialTheme.typography.titleSmall)
                }
                if (isLast) {
                    TextButton(
                        onClick = onSkipAsGuest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Skip sign-in for now", color = Palette.TextDim)
                    }
                } else {
                    TextButton(
                        onClick = {
                            if (pagerState.currentPage > 0) {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                            } else {
                                onSkipAsGuest()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (pagerState.currentPage > 0) "Back" else "Continue as guest", color = Palette.TextDim)
                    }
                }
            }
        }
    }

    pendingRestore?.let { (fileName, bundle) ->
        BackupRestoreDialog(
            fileName = fileName,
            bundle = bundle,
            app = app,
            onRestored = { pendingRestore = null },
            onDismiss = { pendingRestore = null },
        )
    }
}
