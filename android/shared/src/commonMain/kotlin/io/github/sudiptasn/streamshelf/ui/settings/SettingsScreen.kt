package io.github.sudiptasn.streamshelf.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import kotlin.math.roundToInt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.sudiptasn.streamshelf.bridge.MetaSnapshot
import io.github.sudiptasn.streamshelf.bridge.StreamItem
import io.github.sudiptasn.streamshelf.bridge.StreamSource
import io.github.sudiptasn.streamshelf.platform.IncognitoState
import io.github.sudiptasn.streamshelf.platform.Platform
import io.github.sudiptasn.streamshelf.platform.UpdateChecker
import io.github.sudiptasn.streamshelf.platform.UpdateState
import io.github.sudiptasn.streamshelf.player.AddonSubtitles
import io.github.sudiptasn.streamshelf.player.PictureFit
import io.github.sudiptasn.streamshelf.player.PlayerPrefs
import io.github.sudiptasn.streamshelf.player.speedLabel
import io.github.sudiptasn.streamshelf.ui.detail.TitleCache
import io.github.sudiptasn.streamshelf.player.SubtitleBgStyle
import io.github.sudiptasn.streamshelf.player.SubtitleColor
import io.github.sudiptasn.streamshelf.player.SubtitleSize
import io.github.sudiptasn.streamshelf.player.SubtitleStyle
import io.github.sudiptasn.streamshelf.torrents.SpeedProfile
import io.github.sudiptasn.streamshelf.torrents.TorrentPrefs
import io.github.sudiptasn.streamshelf.ui.AppViewModel
import io.github.sudiptasn.streamshelf.ui.account.AccountSheet
import io.github.sudiptasn.streamshelf.ui.account.Avatar
import io.github.sudiptasn.streamshelf.ui.addons.AddonsViewModel
import io.github.sudiptasn.streamshelf.ui.addons.AppLinks
import io.github.sudiptasn.streamshelf.ui.common.AlertDialog
import io.github.sudiptasn.streamshelf.ui.common.IconButton
import io.github.sudiptasn.streamshelf.ui.common.LocalFloatingBarBottom
import io.github.sudiptasn.streamshelf.ui.common.OutlinedButton
import io.github.sudiptasn.streamshelf.ui.common.ScreenHeader
import io.github.sudiptasn.streamshelf.ui.common.Tag
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.common.floatingHeaderPadding
import io.github.sudiptasn.streamshelf.ui.common.onTv
import io.github.sudiptasn.streamshelf.ui.common.openOutside
import io.github.sudiptasn.streamshelf.ui.common.shade
import io.github.sudiptasn.streamshelf.ui.downloads.FolderSettings
import io.github.sudiptasn.streamshelf.ui.downloads.MoveQuestion
import io.github.sudiptasn.streamshelf.ui.icons.Close
import io.github.sudiptasn.streamshelf.ui.icons.DeleteOutline
import io.github.sudiptasn.streamshelf.ui.icons.Icons
import io.github.sudiptasn.streamshelf.ui.streams.DEFAULT_UPLOADER_ORDER
import io.github.sudiptasn.streamshelf.ui.streams.SmartPrefs
import io.github.sudiptasn.streamshelf.ui.theme.AppearanceMode
import io.github.sudiptasn.streamshelf.ui.theme.Palette
import io.github.sudiptasn.streamshelf.ui.theme.ThemePalette
import io.github.sudiptasn.streamshelf.ui.theme.ThemeState
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(app: AppViewModel, addons: AddonsViewModel, onSignIn: () -> Unit) {
    val user by app.user.collectAsStateWithLifecycle()
    val storage by app.storage.collectAsStateWithLifecycle()
    val isFake by app.isFake.collectAsStateWithLifecycle()
    val smart by app.smartPrefs.collectAsStateWithLifecycle()
    val torrentPrefs by app.torrentPrefs.collectAsStateWithLifecycle()
    val localLib by app.localLibrary.collectAsStateWithLifecycle()
    val installed by addons.installed.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var account by remember { mutableStateOf(false) }
    var showTrackers by remember { mutableStateOf(false) }
    var showCustomTrackers by remember { mutableStateOf(false) }
    var showUploaders by remember { mutableStateOf(false) }
    var showSmartCategorize by remember { mutableStateOf(false) }
    var showDownloadLog by remember { mutableStateOf(false) }
    var showAioPreset by remember { mutableStateOf(false) }
    var showFontSizeInput by remember { mutableStateOf(false) }
    var showHomeFeed by remember { mutableStateOf(false) }
    var showDiscoverFeed by remember { mutableStateOf(false) }
    var showBackupExport by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<Pair<String, io.github.sudiptasn.streamshelf.platform.AppBackup.BackupBundle>?>(null) }
    var restoreEpoch by remember { mutableStateOf(0) }
    FeedState.ensureLoaded()
    val feedPrefs by FeedState.prefs.collectAsStateWithLifecycle()
    val playerPrefs = remember(restoreEpoch) { PlayerPrefs(Platform.current.settings("player")) }
    var subtitleStyleState by remember(restoreEpoch) { mutableStateOf(playerPrefs.subtitleStyle) }

    if (onTv) TvSettings(app, user, installed.size, smart, storage, onSignIn) { account = true }
    else Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = floatingHeaderPadding(),
                bottom = LocalFloatingBarBottom.current + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "account") {
                Card {
                    val current = user
                    val profilesState by app.profiles.state.collectAsStateWithLifecycle()
                    val activeProfile = profilesState.open
                    if (current != null) PageRow(
                        activeProfile?.name ?: current.email,
                        value = if (profilesState.several) "Switch" else if (activeProfile != null) current.email else null,
                        start = { Avatar(current, 32.dp) },
                    ) { account = true }
                    else PageRow("Sign in", onClick = onSignIn)
                    PageRow("Addons", value = installed.size.takeIf { it > 0 }?.let { "$it installed" }) { AppLinks.browseAddons() }
                    PageRow("AIOStreams Auto Preset", value = "New config") { showAioPreset = true }
                }
            }

            item(key = "privacy") {
                val incognito by IncognitoState.enabled.collectAsStateWithLifecycle()
                Card("Privacy") {
                    SwitchRow("Incognito mode (Anonymous)", incognito) {
                        IncognitoState.setEnabled(it)
                    }
                    Text(
                        "Keeps all addons and playback working while pausing watch history, progress sync, watched marks, and recent searches.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.TextFaint,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                    )
                }
            }

            item(key = "appearance") {
                val themePrefs = ThemeState.prefs
                Card("Appearance") {
                    ChoiceRow(
                        "Mode",
                        AppearanceMode.entries,
                        themePrefs.mode,
                        { it.label },
                    ) { ThemeState.update(themePrefs.copy(mode = it)) }
                    SwitchRow("True black (AMOLED)", themePrefs.amoledBlack) {
                        ThemeState.update(themePrefs.copy(amoledBlack = it))
                    }
                    Text(
                        "Turns near-black surfaces pure #000000 in Dark mode.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.TextFaint,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                    )
                    Text(
                        "Color palette · ${themePrefs.palette.source}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.TextDim,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(ThemePalette.entries, key = { it.id }) { p ->
                            val selected = p.id == themePrefs.paletteId
                            val preview = if (Palette.isLight) p.light else p.dark
                            Column(
                                modifier = Modifier
                                    .width(96.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) Palette.AmberDeep else Palette.InsetSurface)
                                    .border(
                                        width = if (selected) 1.5.dp else 0.75.dp,
                                        color = if (selected) Palette.Amber else Palette.Line,
                                        shape = RoundedCornerShape(14.dp),
                                    )
                                    .clickable { ThemeState.update(themePrefs.copy(paletteId = p.id)) }
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(16.dp).clip(CircleShape).background(preview.primary))
                                    Box(Modifier.size(12.dp).clip(CircleShape).background(preview.secondary))
                                    Box(
                                        Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(preview.ink)
                                            .border(0.6.dp, Palette.Outline, CircleShape),
                                    )
                                }
                                Text(
                                    p.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (selected) Palette.Amber else Palette.Text,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.size(4.dp))
                }
            }

            item(key = "feed") {
                Card("Home & Discover Feed") {
                    SwitchRow("Featured hero carousel", feedPrefs.showFeatured) {
                        FeedState.update(feedPrefs.copy(showFeatured = it))
                    }
                    SwitchRow("Continue watching on Home", feedPrefs.showContinueWatching) {
                        FeedState.update(feedPrefs.copy(showContinueWatching = it))
                    }
                    SwitchRow("Blur unwatched episode thumbnails", feedPrefs.blurUnwatchedThumbs) {
                        FeedState.update(feedPrefs.copy(blurUnwatchedThumbs = it))
                    }
                    val homeSummary = when {
                        feedPrefs.hiddenHomeRows.isNotEmpty() -> "${feedPrefs.hiddenHomeRows.size} hidden"
                        feedPrefs.homeRowOrder.isNotEmpty() -> "Custom order"
                        else -> "Default"
                    }
                    PageRow("Customize Home rows", value = homeSummary) { showHomeFeed = true }
                    val discoverSummary = if (feedPrefs.hiddenDiscoverCatalogs.isNotEmpty()) "${feedPrefs.hiddenDiscoverCatalogs.size} hidden" else "All shown"
                    PageRow("Customize Discover catalogs", value = discoverSummary) { showDiscoverFeed = true }
                }
            }

            item(key = "speed") {
                Card("Speed Profile & Engine") {
                    ChoiceRow(
                        "Speed profile",
                        SpeedProfile.entries,
                        torrentPrefs.speedProfile,
                        { it.label },
                    ) { profile -> app.setTorrentPrefs(torrentPrefs.withProfile(profile)) }
                    SwitchRow("HTTP adaptive auto-tuning", torrentPrefs.httpAutoTune) {
                        app.setTorrentPrefs(torrentPrefs.copy(httpAutoTune = it, speedProfile = SpeedProfile.CUSTOM))
                    }
                    if (!torrentPrefs.httpAutoTune) {
                        IntChoiceRow("HTTP parallel files", TorrentPrefs.HTTP_PARALLEL_CHOICES, torrentPrefs.httpParallelFiles, { "$it" }, min = 1, max = null) {
                            app.setTorrentPrefs(torrentPrefs.copy(httpParallelFiles = it, speedProfile = SpeedProfile.CUSTOM))
                        }
                        IntChoiceRow("HTTP connections / file", TorrentPrefs.HTTP_CONNS_CHOICES, torrentPrefs.httpConnsPerFile, { "$it" }, min = 1, max = null) {
                            app.setTorrentPrefs(torrentPrefs.copy(httpConnsPerFile = it, speedProfile = SpeedProfile.CUSTOM))
                        }
                    }
                }
            }

            item(key = "torrents") {
                Card("Torrents & Trackers") {
                    SwitchRow("Allow mobile data", torrentPrefs.mobileData) {
                        app.setTorrentPrefs(torrentPrefs.copy(mobileData = it))
                    }
                    PageRow(
                        "Trackers (Motrix-style)",
                        value = if (torrentPrefs.injectCuratedTrackers) "${torrentPrefs.mergedTrackers().size} active" else "Off",
                    ) { showTrackers = true }
                    SwitchRow("Auto-sync trackers daily", torrentPrefs.autoSyncTrackers) {
                        app.setTorrentPrefs(torrentPrefs.copy(autoSyncTrackers = it))
                    }
                    PageRow(
                        "Custom extra trackers",
                        value = torrentPrefs.customTrackers.lines().count { it.isNotBlank() }.takeIf { it > 0 }?.let { "$it added" } ?: "None",
                    ) { showCustomTrackers = true }
                    IntChoiceRow(
                        "Max peers per torrent", TorrentPrefs.PEER_CHOICES, torrentPrefs.peerLimit,
                        { if (it == 0) "Unlimited" else "$it" }, min = 0, max = null, zeroNote = "0 = Unlimited",
                    ) {
                        app.setTorrentPrefs(torrentPrefs.copy(peerLimit = it, speedProfile = SpeedProfile.CUSTOM))
                    }
                    IntChoiceRow(
                        "Parallel torrent files", TorrentPrefs.PARALLEL_CHOICES, torrentPrefs.maxParallelTorrents,
                        { if (it == 0) "Unlimited" else "$it" }, min = 0, max = null, zeroNote = "0 = Unlimited",
                    ) {
                        app.setTorrentPrefs(torrentPrefs.copy(maxParallelTorrents = it, speedProfile = SpeedProfile.CUSTOM))
                    }
                    IntChoiceRow("Peer connect timeout", TorrentPrefs.TIMEOUT_CHOICES, torrentPrefs.connectTimeoutSecs, { "${it}s" }, min = 1, max = null, unit = "s") {
                        app.setTorrentPrefs(torrentPrefs.copy(connectTimeoutSecs = it, speedProfile = SpeedProfile.CUSTOM))
                    }
                    IntChoiceRow(
                        "Upload speed limit", TorrentPrefs.UPLOAD_KBPS_CHOICES, torrentPrefs.uploadLimitKbps,
                        { if (it == 0) "Unlimited" else "$it KB/s" }, min = 0, max = null, unit = "KB/s", zeroNote = "0 = Unlimited",
                    ) {
                        app.setTorrentPrefs(torrentPrefs.copy(uploadLimitKbps = it, speedProfile = SpeedProfile.CUSTOM))
                    }
                    IntChoiceRow(
                        "Download speed limit", TorrentPrefs.DOWNLOAD_KBPS_CHOICES, torrentPrefs.downloadLimitKbps,
                        { if (it == 0) "Unlimited" else if (it % 1024 == 0) "${it / 1024} MB/s" else "$it KB/s" },
                        min = 0, max = null, unit = "KB/s", zeroNote = "0 = Unlimited",
                    ) {
                        app.setTorrentPrefs(torrentPrefs.copy(downloadLimitKbps = it, speedProfile = SpeedProfile.CUSTOM))
                    }
                    IntChoiceRow(
                        "Max trackers / torrent", TorrentPrefs.TRACKER_CAP_CHOICES, torrentPrefs.maxTrackers,
                        { if (it == 0) "Unlimited" else "$it" }, min = 0, max = null, zeroNote = "0 = Unlimited",
                    ) {
                        app.setTorrentPrefs(torrentPrefs.copy(maxTrackers = it, speedProfile = SpeedProfile.CUSTOM))
                    }
                    SwitchRow("Enable DHT", torrentPrefs.dhtEnabled) {
                        app.setTorrentPrefs(torrentPrefs.copy(dhtEnabled = it))
                    }
                    SwitchRow("Seed after finish (keeps cache copy)", torrentPrefs.seedAfterFinish) {
                        app.setTorrentPrefs(torrentPrefs.copy(seedAfterFinish = it))
                    }
                }
            }

            item(key = "local") {
                Card("Local & Pre-downloaded Library") {
                    val hasAll = Platform.current.hasAllFilesAccess()
                    PageRow("All files access", value = if (hasAll) "Granted" else "Tap to grant") {
                        Platform.current.openAllFilesAccessSettings()?.let(app::say)
                    }
                    SwitchRow("Auto-scan on open", localLib.prefs.autoScan) {
                        app.setLocalPrefs(localLib.prefs.copy(autoScan = it))
                    }
                    SwitchRow("Auto-match Cinemeta posters", localLib.prefs.matchMetadata) {
                        app.setLocalPrefs(localLib.prefs.copy(matchMetadata = it))
                    }
                    if (localLib.prefs.folders.isEmpty()) {
                        Text(
                            "Pick any existing folder (for example Download/Movies) to play local files directly. Read-only — nothing is modified.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Palette.TextFaint,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    localLib.prefs.folders.forEach { folder ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(10.dp)).background(Palette.InsetSurface).padding(start = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                folder.substringAfter("primary:").ifBlank { folder },
                                style = MaterialTheme.typography.bodySmall,
                                color = Palette.Text,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(onClick = { app.removeLocalFolder(folder) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove folder", tint = shade(Palette.Rose), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val picked = Platform.current.pickLocalFolder()
                                    if (picked != null) app.addLocalFolder(picked)
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Add folder", maxLines = 1) }
                        OutlinedButton(
                            onClick = { app.scanLocalLibrary() },
                            enabled = !localLib.scanning,
                            modifier = Modifier.weight(1f),
                        ) { Text(if (localLib.scanning) "Scanning…" else "Scan (${localLib.totalFiles})", maxLines = 1) }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (localLib.prefs.folders.isEmpty()) app.say("Add a folder above first, then tap Smart categorize.")
                                else showSmartCategorize = true
                            },
                            enabled = !localLib.scanning,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Smart categorize (Shows / Collections / Movies)", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    Text(
                        "Sorts loose files into Shows/<Show>/Season XX/, Movies/<Collection>/, and Movies/<Movie>/ (with a preview before moving).",
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.TextFaint,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                    )
                }
            }

            item(key = "downloads") {
                Card("Smart & Season Downloads") {
                    Platform.current.downloadFolder?.let { FolderSettings(app, it, storage) }
                    val gigabytes = { gb: Int -> if (gb == 0) "No limit" else "$gb\u00A0GB" }
                    IntChoiceRow("Largest episode", SmartPrefs.EPISODE_CHOICES, smart.episodeGb, gigabytes, min = 0, max = null, unit = "GB", zeroNote = "0 = No limit") { app.setSmartPrefs(smart.copy(episodeGb = it)) }
                    IntChoiceRow("Largest movie", SmartPrefs.MOVIE_CHOICES, smart.movieGb, gigabytes, min = 0, max = null, unit = "GB", zeroNote = "0 = No limit") { app.setSmartPrefs(smart.copy(movieGb = it)) }
                    ChoiceRow("Best quality", SmartPrefs.HEIGHT_CHOICES, smart.maxHeight, { if (it == 2160) "4K" else "${it}p" }) { app.setSmartPrefs(smart.copy(maxHeight = it)) }
                    val languages = remember { SmartPrefs.SUBTITLE_CHOICES.toMap() }
                    ChoiceRow("Subtitles", SmartPrefs.SUBTITLE_CHOICES.map { it.first }, smart.subtitles, { languages[it].orEmpty() }) { app.setSmartPrefs(smart.copy(subtitles = it)) }
                    if (smart.subtitles.isNotEmpty()) {
                        var showExtraSubs by remember { mutableStateOf(false) }
                        PageRow(
                            "Extra offline subtitle languages",
                            value = if (smart.extraSubtitleLanguages.isEmpty()) "None" else smart.extraSubtitleLanguages.joinToString(", ") { languages[it] ?: it },
                        ) { showExtraSubs = true }
                        if (showExtraSubs) {
                            val opts = SmartPrefs.SUBTITLE_CHOICES.filter { it.first.isNotEmpty() && it.first != smart.subtitles }
                            AlertDialog(
                                onDismissRequest = { showExtraSubs = false },
                                containerColor = Palette.DialogSurface,
                                title = { Text("Extra subtitle languages (max 3)") },
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        opts.forEach { (code, label) ->
                                            val selected = code in smart.extraSubtitleLanguages
                                            SwitchRow(label, selected) { on ->
                                                val next = if (on) (smart.extraSubtitleLanguages + code).distinct().take(3)
                                                else smart.extraSubtitleLanguages - code
                                                app.setSmartPrefs(smart.copy(extraSubtitleLanguages = next))
                                            }
                                        }
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = { showExtraSubs = false }) { Text("Done") }
                                },
                            )
                        }
                    }
                    SwitchRow("Prefer torrents over HTTP", smart.preferTorrents) { app.setSmartPrefs(smart.copy(preferTorrents = it)) }
                    SwitchRow("Allow HTTP fallback", smart.allowHttpFallback) { app.setSmartPrefs(smart.copy(allowHttpFallback = it)) }
                    SwitchRow("Prefer season packs", smart.preferSeasonPack) { app.setSmartPrefs(smart.copy(preferSeasonPack = it)) }
                    SwitchRow("Skip packs", smart.skipPacks) { app.setSmartPrefs(smart.copy(skipPacks = it)) }
                    SwitchRow("Skip watched in season download", smart.skipWatchedInSeason) { app.setSmartPrefs(smart.copy(skipWatchedInSeason = it)) }
                    IntChoiceRow("Min preferred seeders", SmartPrefs.SEEDER_CHOICES, smart.minPreferredSeeders, { "$it+" }, min = 0, max = null) { app.setSmartPrefs(smart.copy(minPreferredSeeders = it)) }
                    PageRow(
                        "Uploader priority order",
                        value = if (smart.uploaderOrder.isEmpty()) "Any (by seeders)" else smart.uploaderOrder.take(3).joinToString(" > "),
                    ) { showUploaders = true }
                    io.github.sudiptasn.streamshelf.ui.downloads.DownloadLog.ensureLoaded()
                    val logCount by io.github.sudiptasn.streamshelf.ui.downloads.DownloadLog.count.collectAsStateWithLifecycle()
                    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { showDownloadLog = true },
                        ) { Text("View ($logCount)", maxLines = 1) }
                        OutlinedButton(
                            onClick = {
                                val text = io.github.sudiptasn.streamshelf.ui.downloads.DownloadLog.exportText()
                                if (text.isEmpty()) app.say("Download log is empty")
                                else {
                                    clipboard.setText(androidx.compose.ui.text.AnnotatedString(text))
                                    app.say("Copied $logCount download log entries")
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Copy log", maxLines = 1) }
                        if (logCount > 0) {
                            OutlinedButton(
                                onClick = {
                                    io.github.sudiptasn.streamshelf.ui.downloads.DownloadLog.clear()
                                    app.say("Download log cleared")
                                },
                            ) { Text("Clear", maxLines = 1) }
                        }
                    }
                    SwitchRow("Auto-delete watched episodes", smart.autoDeleteWatched) {
                        app.setSmartPrefs(smart.copy(autoDeleteWatched = it))
                    }
                    if (smart.autoDeleteWatched) {
                        IntChoiceRow(
                            "Delete after",
                            SmartPrefs.AUTO_DELETE_HOUR_CHOICES,
                            smart.autoDeleteWatchedHours,
                            { io.github.sudiptasn.streamshelf.ui.downloads.AutoDeleteWatched.formatDelay(it) },
                            min = 0,
                            max = null,
                            unit = "h",
                            zeroNote = "0 = Immediately",
                        ) { app.setSmartPrefs(smart.copy(autoDeleteWatchedHours = it)) }
                        SwitchRow("Also delete matching local files", smart.autoDeleteWatchedIncludeLocal) {
                            app.setSmartPrefs(smart.copy(autoDeleteWatchedIncludeLocal = it))
                        }
                        Text(
                            "Removes watched episodes after the delay. Never deletes episodes currently playing, unwatched, or downloading. Pre-existing local files stay untouched unless enabled above.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Palette.TextFaint,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                        )
                    }
                }
            }

            item(key = "player") {
                Card("Player & Subtitles") {
                    var swDecoder by remember(restoreEpoch) { mutableStateOf(playerPrefs.preferSoftwareDecoder) }
                    var showVisualizer by remember(restoreEpoch) { mutableStateOf(playerPrefs.showSourceVisualizer) }
                    var resizeOrd by remember(restoreEpoch) { mutableStateOf(playerPrefs.resizeModeOrdinal) }
                    val style = subtitleStyleState
                    var autoplay by remember(restoreEpoch) { mutableStateOf(playerPrefs.autoplayNext) }
                    var subsOff by remember(restoreEpoch) { mutableStateOf(playerPrefs.subtitlesOffByDefault) }
                    var audioLang by remember(restoreEpoch) { mutableStateOf(playerPrefs.preferredAudioLanguage) }
                    var subLang by remember(restoreEpoch) { mutableStateOf(playerPrefs.subtitleLanguage.orEmpty()) }
                    var seekStep by remember(restoreEpoch) { mutableStateOf(playerPrefs.seekStepSecs) }
                    var defaultSpeed by remember(restoreEpoch) { mutableStateOf(playerPrefs.defaultSpeed) }
                    var tunneling by remember(restoreEpoch) { mutableStateOf(playerPrefs.tunnelingEnabled) }
                    var matchRate by remember(restoreEpoch) { mutableStateOf(playerPrefs.matchFrameRate) }
                    var alwaysExternal by remember(restoreEpoch) { mutableStateOf(playerPrefs.alwaysExternalPlayer) }
                    var decodeSound by remember(restoreEpoch) { mutableStateOf(playerPrefs.decodeSound) }
                    val langLabels = remember { PlayerPrefs.LANGUAGE_CHOICES.toMap() }

                    SwitchRow("Play next episode automatically", autoplay) {
                        autoplay = it
                        playerPrefs.autoplayNext = it
                    }
                    Text(
                        "Tries local files first, then streams #1 → #2 → #3 automatically. Tap Choose source anytime to pick manually.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.TextFaint,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                    )
                    ChoiceRow(
                        "Preferred audio language",
                        PlayerPrefs.LANGUAGE_CHOICES.map { it.first },
                        audioLang,
                        { langLabels[it] ?: it },
                    ) {
                        audioLang = it
                        playerPrefs.preferredAudioLanguage = it
                    }
                    SwitchRow("Subtitles off by default", subsOff) {
                        subsOff = it
                        playerPrefs.subtitlesOffByDefault = it
                    }
                    if (!subsOff) {
                        ChoiceRow(
                            "Preferred subtitle language",
                            PlayerPrefs.LANGUAGE_CHOICES.map { it.first },
                            subLang,
                            { langLabels[it] ?: it },
                        ) {
                            subLang = it
                            playerPrefs.subtitleLanguage = it
                        }
                    }
                    Text(
                        "Keeps subtitles off until you pick one in the player menu (never disables the picker).",
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.TextFaint,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                    )
                    IntChoiceRow(
                        "Seek step (double-tap / buttons)",
                        PlayerPrefs.SEEK_STEP_CHOICES,
                        seekStep,
                        { "${it}s" },
                        min = 1,
                        max = 120,
                        unit = "s",
                    ) {
                        seekStep = it
                        playerPrefs.seekStepSecs = it
                    }
                    ChoiceRow(
                        "Default playback speed",
                        PlayerPrefs.SPEED_CHOICES,
                        defaultSpeed,
                        ::speedLabel,
                    ) {
                        defaultSpeed = it
                        playerPrefs.defaultSpeed = it
                    }
                    SwitchRow("Hardware tunneling (4K/HDR)", tunneling) {
                        tunneling = it
                        playerPrefs.tunnelingEnabled = it
                    }
                    SwitchRow("Match display refresh rate", matchRate) {
                        matchRate = it
                        playerPrefs.matchFrameRate = it
                    }
                    Text(
                        "Matches screen Hz to the video frame rate (exact or integer multiple) for smoother 24fps playback.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.TextFaint,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                    )
                    SwitchRow("Always open in external player", alwaysExternal) {
                        alwaysExternal = it
                        playerPrefs.alwaysExternalPlayer = it
                    }
                    SwitchRow("Source switching visualizer", showVisualizer) {
                        showVisualizer = it
                        playerPrefs.showSourceVisualizer = it
                    }
                    Text(
                        "Shows an animated wave visualizer in the player while checking local files and trying fallback streams.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.TextFaint,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                    )
                    SwitchRow("Prefer software decoder (FFmpeg)", swDecoder) {
                        swDecoder = it
                        playerPrefs.preferSoftwareDecoder = it
                    }
                    SwitchRow("Decode sound in the app", decodeSound) {
                        decodeSound = it
                        playerPrefs.decodeSound = it
                    }
                    ChoiceRow(
                        "Default video fit",
                        PictureFit.entries,
                        PictureFit.entries.getOrElse(resizeOrd) { PictureFit.Whole },
                        { it.words },
                    ) {
                        resizeOrd = it.ordinal
                        playerPrefs.resizeModeOrdinal = it.ordinal
                    }
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Subtitle font size", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${style.fontSizeSp} sp",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Palette.Amber,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { showFontSizeInput = true }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            TextButton(
                                enabled = style.fontSizeSp > SubtitleStyle.MIN_FONT_SP,
                                onClick = {
                                    val next = (style.fontSizeSp - 1).coerceIn(SubtitleStyle.MIN_FONT_SP, SubtitleStyle.MAX_FONT_SP)
                                    val updated = style.copy(size = SubtitleSize.nearest(next), fontSizeSp = next)
                                    subtitleStyleState = updated
                                    playerPrefs.subtitleStyle = updated
                                },
                            ) { Text("−", style = MaterialTheme.typography.titleMedium) }
                            Slider(
                                value = style.fontSizeSp.toFloat(),
                                onValueChange = { raw ->
                                    val next = raw.roundToInt().coerceIn(SubtitleStyle.MIN_FONT_SP, SubtitleStyle.MAX_FONT_SP)
                                    val updated = style.copy(size = SubtitleSize.nearest(next), fontSizeSp = next)
                                    subtitleStyleState = updated
                                    playerPrefs.subtitleStyle = updated
                                },
                                valueRange = SubtitleStyle.MIN_FONT_SP.toFloat()..SubtitleStyle.MAX_FONT_SP.toFloat(),
                                steps = SubtitleStyle.MAX_FONT_SP - SubtitleStyle.MIN_FONT_SP - 1,
                                colors = SliderDefaults.colors(
                                    thumbColor = Palette.Amber,
                                    activeTrackColor = Palette.Amber,
                                    inactiveTrackColor = Palette.Line,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                enabled = style.fontSizeSp < SubtitleStyle.MAX_FONT_SP,
                                onClick = {
                                    val next = (style.fontSizeSp + 1).coerceIn(SubtitleStyle.MIN_FONT_SP, SubtitleStyle.MAX_FONT_SP)
                                    val updated = style.copy(size = SubtitleSize.nearest(next), fontSizeSp = next)
                                    subtitleStyleState = updated
                                    playerPrefs.subtitleStyle = updated
                                },
                            ) { Text("+", style = MaterialTheme.typography.titleMedium) }
                        }
                    }
                    ChoiceRow("Subtitle color", SubtitleColor.entries, style.color, { it.label }) {
                        val updated = style.copy(color = it)
                        subtitleStyleState = updated
                        playerPrefs.subtitleStyle = updated
                    }
                    ChoiceRow("Subtitle background", SubtitleBgStyle.entries, style.bgStyle, { it.label }) {
                        val updated = style.copy(bgStyle = it, background = it != SubtitleBgStyle.OUTLINE)
                        subtitleStyleState = updated
                        playerPrefs.subtitleStyle = updated
                    }
                    IntChoiceRow(
                        "Subtitle position",
                        listOf(0, 5, 10, 15, 20, 25),
                        style.bottomOffsetPct,
                        { "$it%" },
                        min = 0,
                        max = 25,
                        unit = "%",
                    ) {
                        val updated = style.copy(bottomOffsetPct = it)
                        subtitleStyleState = updated
                        playerPrefs.subtitleStyle = updated
                    }
                    SwitchRow("Bold subtitles", style.bold) {
                        val updated = style.copy(bold = it)
                        subtitleStyleState = updated
                        playerPrefs.subtitleStyle = updated
                    }
                }
            }

            if (Platform.current.canBackup) {
                item(key = "backup") {
                    Card("Backup & Restore") {
                        PageRow("Back up settings & data", value = "Export JSON") {
                            showBackupExport = true
                        }
                        PageRow("Restore from backup", value = "Import JSON") {
                            scope.launch {
                                val res = Platform.current.openBackupFile()
                                res.onSuccess { picked ->
                                    if (picked == null) return@onSuccess
                                    val (name, raw) = picked
                                    runCatching { io.github.sudiptasn.streamshelf.platform.AppBackup.decodeBackup(raw) }
                                        .onSuccess { pendingRestore = name to it }
                                        .onFailure { app.say(it.message ?: "Invalid backup file.") }
                                }.onFailure { t ->
                                    app.say(t.message ?: "Could not open backup file.")
                                }
                            }
                        }
                        Text(
                            "Export your preferences, themes, feed layout, tracker lists, uploader order, and optional addon URLs before updating or switching builds.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Palette.TextFaint,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                        )
                    }
                }
            }

            item(key = "updates") {
                UpdateState.ensureLoaded()
                val updatePrefs by UpdateState.prefs.collectAsStateWithLifecycle()
                val checkingUpdate by UpdateState.checking.collectAsStateWithLifecycle()
                val updateStatus by UpdateState.status.collectAsStateWithLifecycle()
                val availableUpdate by UpdateState.available.collectAsStateWithLifecycle()
                val uriHandler = LocalUriHandler.current
                val platform = Platform.current
                val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                var canInstallUpdates by remember { mutableStateOf(platform.hasInstallPermission()) }
                androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
                    val obs = androidx.lifecycle.LifecycleEventObserver { _, event ->
                        if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                            canInstallUpdates = platform.hasInstallPermission()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(obs)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
                }
                Card("Updates") {
                    SwitchRow("Check for updates on launch", updatePrefs.checkOnLaunch) {
                        UpdateState.setCheckOnLaunch(it)
                    }
                    if (platform.canInstallUpdates) {
                        PageRow(
                            "Allow in-app installs",
                            value = if (canInstallUpdates) "Allowed" else "Not allowed",
                        ) {
                            platform.openInstallPermissionSettings()?.let { app.say(it) }
                        }
                    }
                    PageRow(
                        "Check for updates now",
                        value = when {
                            checkingUpdate -> "Checking..."
                            availableUpdate != null -> "${availableUpdate!!.tagName} available"
                            !updateStatus.isNullOrBlank() -> updateStatus
                            else -> "v${platform.appVersion}"
                        },
                    ) {
                        if (checkingUpdate) return@PageRow
                        if (availableUpdate != null) {
                            UpdateState.showAvailableDialog()
                        } else {
                            scope.launch {
                                val msg = UpdateState.checkNow(manual = true)
                                app.say(msg)
                            }
                        }
                    }
                    if (updatePrefs.ignoredVersion.isNotBlank()) {
                        PageRow("Skipped update (${updatePrefs.ignoredVersion})", value = "Show again") {
                            UpdateState.clearIgnoredVersion()
                            app.say("Update prompt re-enabled for ${updatePrefs.ignoredVersion}")
                        }
                    }
                    PageRow("View all releases", value = "GitHub") {
                        uriHandler.openOutside(UpdateChecker.RELEASES_PAGE_URL)
                    }
                    Text(
                        "Checks public GitHub Releases on launch with no tracking. Grant \"Install from this source\" to download, verify SHA-256, and install updates right inside StreamShelf.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.TextFaint,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                    )
                }
            }

            item(key = "cache") {
                Card("Cache & Maintenance") {
                    PageRow("Clear image & metadata cache", value = "Free memory/disk") {
                        TitleCache.clear()
                        AddonSubtitles.clear()
                        scope.launch {
                            Platform.current.clearAllCaches()
                            app.say("Cache cleared")
                        }
                    }
                    Text(
                        "Clears cached posters, title details, and subtitle lookups without affecting downloads or watch history.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.TextFaint,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                    )
                }
            }

            item(key = "about") {
                Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("StreamShelf ${Platform.current.appVersion}", style = MaterialTheme.typography.bodySmall, color = Palette.TextDim)
                    Text("Made with ❤️ by SudiptaSN", style = MaterialTheme.typography.bodySmall, color = Palette.TextDim)
                    Text("Open source under GNU GPL v3.0.", style = MaterialTheme.typography.bodySmall, color = Palette.TextFaint)
                    Platform.current.licenceNotice?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.TextFaint) }
                    if (isFake) Tag("Sample data build (no Rust core)", Palette.Amber)
                }
            }

            if (Platform.current.isDebug) {
                item(key = "developer") {
                    Card("Developer (debug build)") {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            var result by remember { mutableStateOf<String?>(null) }
                            Text(
                                "Queues a 1 MB Creative Commons clip (Big Buck Bunny) as a movie download.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Palette.TextDim,
                            )
                            OutlinedButton(onClick = {
                                result = "Adding the test clip..."
                                app.startDownload(testClipStream(), testClipMeta()) { error ->
                                    result = error ?: "Queued: see the Downloads tab"
                                    app.say(if (error == null) "Test clip queued." else "Failed: $error")
                                }
                            }) { Text("Download test clip") }
                            result?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.TextDim) }
                        }
                    }
                }
            }
        }
        ScreenHeader("Settings", modifier = Modifier.align(Alignment.TopCenter))
    }

    Platform.current.downloadFolder?.let { MoveQuestion(app, it, storage) }
    val current = user
    if (account && current != null) AccountSheet(app, current, onDismiss = { account = false })
    if (showAioPreset) AioStreamsPresetDialog(app) { showAioPreset = false }
    if (showHomeFeed) HomeFeedCustomizeDialog(feedPrefs, onChange = FeedState::update) { showHomeFeed = false }
    if (showDiscoverFeed) DiscoverCustomizeDialog(feedPrefs, onChange = FeedState::update) { showDiscoverFeed = false }
    if (showFontSizeInput) {
        IntInputDialog(
            title = "Subtitle font size",
            initialValue = subtitleStyleState.fontSizeSp,
            min = SubtitleStyle.MIN_FONT_SP,
            max = SubtitleStyle.MAX_FONT_SP,
            unit = "sp",
            onDismiss = { showFontSizeInput = false },
            onConfirm = { next ->
                showFontSizeInput = false
                val updated = subtitleStyleState.copy(size = SubtitleSize.nearest(next), fontSizeSp = next)
                subtitleStyleState = updated
                playerPrefs.subtitleStyle = updated
            },
        )
    }
    if (showTrackers) TrackersSheet(app) { showTrackers = false }
    if (showDownloadLog) {
        val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
        val logEntries = io.github.sudiptasn.streamshelf.ui.downloads.DownloadLog.entries()
        AlertDialog(
            onDismissRequest = { showDownloadLog = false },
            containerColor = Palette.DialogSurface,
            title = { Text("Download log (${logEntries.size})") },
            text = {
                if (logEntries.isEmpty()) {
                    Text("No download events recorded yet.", style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim)
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(logEntries.asReversed()) { line ->
                            Text(line, style = MaterialTheme.typography.labelSmall, color = Palette.Text)
                        }
                    }
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (logEntries.isNotEmpty()) {
                        TextButton(onClick = {
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(logEntries.joinToString("\n")))
                            app.say("Copied ${logEntries.size} download log entries")
                        }) { Text("Copy") }
                        TextButton(onClick = {
                            io.github.sudiptasn.streamshelf.ui.downloads.DownloadLog.clear()
                            app.say("Download log cleared")
                        }) { Text("Clear", color = shade(Palette.Rose)) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDownloadLog = false }) { Text("Close") }
            },
        )
    }
    if (showSmartCategorize) {
        SmartCategorizeDialog(
            app = app,
            addonUrls = installed.filter { "meta" in it.resources }.map { it.transportUrl },
            onDismiss = { showSmartCategorize = false },
        )
    }
    if (showCustomTrackers) {
        var draft by remember(torrentPrefs.customTrackers) { mutableStateOf(torrentPrefs.customTrackers) }
        AlertDialog(
            onDismissRequest = { showCustomTrackers = false },
            containerColor = Palette.DialogSurface,
            title = { Text("Custom Trackers") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("One tracker URL per line (udp://, http://, https://)") },
                    minLines = 5,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            dismissButton = { TextButton(onClick = { showCustomTrackers = false }) { Text("Cancel", color = shade(Palette.TextDim)) } },
            confirmButton = {
                TextButton(onClick = {
                    app.setTorrentPrefs(torrentPrefs.copy(customTrackers = draft))
                    showCustomTrackers = false
                }) { Text("Save") }
            },
        )
    }
    if (showBackupExport) {
        BackupExportDialog(
            addonUrls = installed.map { it.transportUrl },
            onDismiss = { showBackupExport = false },
            onMessage = { app.say(it) },
        )
    }
    pendingRestore?.let { (fileName, bundle) ->
        BackupRestoreDialog(
            fileName = fileName,
            bundle = bundle,
            app = app,
            onRestored = {
                restoreEpoch += 1
                pendingRestore = null
            },
            onDismiss = { pendingRestore = null },
        )
    }
    if (showUploaders) {
        val list = smart.uploaderOrder
        var newTag by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showUploaders = false },
            containerColor = Palette.DialogSurface,
            title = { Text("Uploader Priority Order") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (list.isEmpty()) "Any uploader — ranked purely by quality & seeders."
                        else "Highest priority first (when seeders >= ${smart.minPreferredSeeders}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.TextDim,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedTextField(
                            value = newTag,
                            onValueChange = { newTag = it },
                            placeholder = { Text("Add group (e.g. NTb, FLUX)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = {
                            val clean = newTag.trim().replace(",", "")
                            if (clean.isNotEmpty() && list.none { it.equals(clean, ignoreCase = true) }) {
                                app.setSmartPrefs(smart.copy(uploaderOrder = list + clean))
                                newTag = ""
                            }
                        }) { Text("Add") }
                    }
                    list.forEachIndexed { idx, tag ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Palette.Night).padding(start = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${idx + 1}. $tag", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = Palette.Text, modifier = Modifier.weight(1f))
                            TextButton(enabled = idx > 0, onClick = {
                                val next = list.toMutableList().apply { val tmp = this[idx - 1]; this[idx - 1] = this[idx]; this[idx] = tmp }
                                app.setSmartPrefs(smart.copy(uploaderOrder = next))
                            }) { Text("↑") }
                            TextButton(enabled = idx < list.lastIndex, onClick = {
                                val next = list.toMutableList().apply { val tmp = this[idx + 1]; this[idx + 1] = this[idx]; this[idx] = tmp }
                                app.setSmartPrefs(smart.copy(uploaderOrder = next))
                            }) { Text("↓") }
                            IconButton(onClick = {
                                app.setSmartPrefs(smart.copy(uploaderOrder = list.filterIndexed { i, _ -> i != idx }))
                            }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove $tag", tint = shade(Palette.TextDim), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (list.isNotEmpty()) {
                            TextButton(onClick = { app.setSmartPrefs(smart.copy(uploaderOrder = emptyList())) }) {
                                Text("Any (Clear)", color = shade(Palette.TextDim))
                            }
                        }
                        if (list != DEFAULT_UPLOADER_ORDER) {
                            TextButton(onClick = { app.setSmartPrefs(smart.copy(uploaderOrder = DEFAULT_UPLOADER_ORDER)) }) {
                                Text("Reset preset")
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showUploaders = false }) { Text("Done") } },
        )
    }
}

private const val TEST_CLIP_URL = "https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/360/Big_Buck_Bunny_360_10s_1MB.mp4"
private const val TEST_CLIP_ID = "streamshelf-test-clip"

private fun testClipStream() = StreamItem(
    id = TEST_CLIP_ID,
    name = "Test clip",
    description = "Big Buck Bunny, 10 s, 360p",
    source = StreamSource.Url(TEST_CLIP_URL),
    filename = "Big_Buck_Bunny_360_10s_1MB.mp4",
    sizeBytes = null,
    headers = emptyMap(),
    bingeGroup = null,
    addonUrl = "",
    addonName = "Developer",
    kind = "movie",
    metaId = TEST_CLIP_ID,
    videoId = TEST_CLIP_ID,
    playable = true,
    downloadable = true,
)

private fun testClipMeta() = MetaSnapshot(
    metaId = TEST_CLIP_ID,
    kind = "movie",
    name = "Big Buck Bunny",
    year = 2008,
    poster = "https://peach.blender.org/wp-content/uploads/bbb-splash.png",
    background = null,
    description = "Test clip (Creative Commons, Blender Foundation).",
    videoId = TEST_CLIP_ID,
    season = null,
    episode = null,
    episodeTitle = null,
    episodeOverview = null,
    episodeThumbnail = null,
)
