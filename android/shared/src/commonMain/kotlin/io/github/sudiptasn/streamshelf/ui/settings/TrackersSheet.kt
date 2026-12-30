package io.github.sudiptasn.streamshelf.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.sudiptasn.streamshelf.platform.Platform
import io.github.sudiptasn.streamshelf.torrents.TrackerSource
import io.github.sudiptasn.streamshelf.torrents.TrackerSync
import io.github.sudiptasn.streamshelf.ui.AppViewModel
import io.github.sudiptasn.streamshelf.ui.common.AlertDialog
import io.github.sudiptasn.streamshelf.ui.common.Button
import io.github.sudiptasn.streamshelf.ui.common.FilterChip
import io.github.sudiptasn.streamshelf.ui.common.IconButton
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.common.shade
import io.github.sudiptasn.streamshelf.ui.icons.Add
import io.github.sudiptasn.streamshelf.ui.icons.Check
import io.github.sudiptasn.streamshelf.ui.icons.Close
import io.github.sudiptasn.streamshelf.ui.icons.DeleteOutline
import io.github.sudiptasn.streamshelf.ui.icons.Icons
import io.github.sudiptasn.streamshelf.ui.icons.Refresh
import io.github.sudiptasn.streamshelf.ui.theme.Palette

/** Format timestamp cleanly without java.text so commonMain stays multiplatform. */
private fun formatSyncTime(ms: Long): String {
    if (ms <= 0L) return "Never"
    val clock = Platform.current.clock(ms)
    return clock.ifBlank { "Recently" }
}

/**
 * Motrix-style **Trackers** manager dialog:
 * - Master toggle: `Inject curated trackers`
 * - Multi-select chip + dropdown source picker (6 built-in Direct/CDN lists + custom `.txt` list URLs)
 * - `Effective` | `Blacklist` tabs + search/filter box
 * - Effective entries show URL, health dot, latency (`ms`), last checked, source label, and blacklist button
 * - Footer: `<count> trackers · Last successful update: <timestamp>` + `Sync Now`
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrackersSheet(app: AppViewModel, onDismiss: () -> Unit) {
    val prefs by app.torrentPrefs.collectAsStateWithLifecycle()
    val syncing by app.syncingTrackers.collectAsStateWithLifecycle()

    var tab by remember { mutableStateOf(0) } // 0 = Effective, 1 = Blacklist
    var search by remember { mutableStateOf("") }
    var pickerOpen by remember { mutableStateOf(false) }
    var newListUrl by remember { mutableStateOf("") }
    var newBlacklist by remember { mutableStateOf("") }

    val allSources = remember(prefs.customTrackerListUrls) {
        TrackerSync.allSources(prefs.customTrackerListUrls)
    }
    val selectedSet = prefs.selectedTrackerSourceIds.toSet()
    val blackLower = remember(prefs.blacklistedTrackers) {
        prefs.blacklistedTrackers.map { it.lowercase() }.toSet()
    }
    val effectiveFiltered = remember(prefs.effectiveTrackers, blackLower, search) {
        val q = search.trim().lowercase()
        prefs.effectiveTrackers
            .filter { it.url.lowercase() !in blackLower }
            .filter { q.isEmpty() || it.url.lowercase().contains(q) || it.source.lowercase().contains(q) }
    }
    val blacklistFiltered = remember(prefs.blacklistedTrackers, search) {
        val q = search.trim().lowercase()
        prefs.blacklistedTrackers.filter { q.isEmpty() || it.lowercase().contains(q) }
    }
    val activeCount = prefs.mergedTrackers().size

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.DialogSurface,
        title = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Trackers")
                TextButton(onClick = onDismiss) { Text("Done") }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                // Master toggle
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Palette.InsetSurface).border(0.6.dp, Palette.CardRimBottom, RoundedCornerShape(12.dp)).clickable {
                        app.setTorrentPrefs(prefs.copy(injectCuratedTrackers = !prefs.injectCuratedTrackers))
                    }.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Inject curated trackers", style = MaterialTheme.typography.titleSmall, color = Palette.Text)
                        Text(
                            "Add curated trackers to new public BitTorrent tasks (never private).",
                            style = MaterialTheme.typography.labelSmall,
                            color = Palette.TextDim,
                        )
                    }
                    Switch(checked = prefs.injectCuratedTrackers, onCheckedChange = null)
                }

                // Selected tracker list chips + dropdown toggle
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Tracker Sources (${selectedSet.size})", style = MaterialTheme.typography.labelMedium, color = Palette.Amber)
                        TextButton(onClick = { pickerOpen = !pickerOpen }) {
                            Text(if (pickerOpen) "Hide sources" else "Edit sources")
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        allSources.filter { it.id in selectedSet }.forEach { src ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Palette.Night)
                                    .clickable {
                                        app.setTorrentPrefs(prefs.copy(selectedTrackerSourceIds = prefs.selectedTrackerSourceIds - src.id))
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(src.label, style = MaterialTheme.typography.labelSmall, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                SourceBadge(src.badge)
                                Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = Palette.TextDim, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                    if (pickerOpen) {
                        Column(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Palette.Night).padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            allSources.forEach { src ->
                                val on = src.id in selectedSet
                                Row(
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable {
                                        val next = if (on) prefs.selectedTrackerSourceIds - src.id else (prefs.selectedTrackerSourceIds + src.id).distinct()
                                        app.setTorrentPrefs(prefs.copy(selectedTrackerSourceIds = next))
                                    }.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                                        if (on) Icon(Icons.Rounded.Check, contentDescription = null, tint = Palette.Amber, modifier = Modifier.size(16.dp))
                                    }
                                    Text(src.label, style = MaterialTheme.typography.bodySmall, color = Palette.Text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (src.builtin) SourceBadge("builtin")
                                    SourceBadge(src.badge)
                                    if (!src.builtin) {
                                        IconButton(onClick = {
                                            app.setTorrentPrefs(
                                                prefs.copy(
                                                    customTrackerListUrls = prefs.customTrackerListUrls - src.url,
                                                    selectedTrackerSourceIds = prefs.selectedTrackerSourceIds - src.id,
                                                ),
                                            )
                                        }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete list", tint = Palette.TextDim, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = newListUrl,
                                    onValueChange = { newListUrl = it },
                                    placeholder = { Text("https://example.com/list.txt", style = MaterialTheme.typography.labelSmall) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = {
                                    val clean = newListUrl.trim()
                                    if (clean.startsWith("https://") || clean.startsWith("http://")) {
                                        app.setTorrentPrefs(
                                            prefs.copy(
                                                customTrackerListUrls = (prefs.customTrackerListUrls + clean).distinct(),
                                                selectedTrackerSourceIds = (prefs.selectedTrackerSourceIds + clean).distinct(),
                                            ),
                                        )
                                        newListUrl = ""
                                    } else {
                                        app.say("Enter a valid http(s) tracker list URL")
                                    }
                                }) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Add source URL", tint = Palette.Amber)
                                }
                            }
                        }
                    }
                }

                // Effective | Blacklist tabs
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        label = { Text("Effective (${prefs.effectiveTrackers.count { it.url.lowercase() !in blackLower }})") },
                    )
                    FilterChip(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        label = { Text("Blacklist (${prefs.blacklistedTrackers.size})") },
                    )
                }

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text(if (tab == 0) "Search effective trackers..." else "Search blacklist...", style = MaterialTheme.typography.bodySmall) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (tab == 1) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = newBlacklist,
                            onValueChange = { newBlacklist = it },
                            placeholder = { Text("udp://tracker.example:1337/announce", style = MaterialTheme.typography.labelSmall) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = {
                            val clean = newBlacklist.trim()
                            if (clean.isNotEmpty()) {
                                app.setTorrentPrefs(prefs.copy(blacklistedTrackers = (prefs.blacklistedTrackers + clean).distinct()))
                                newBlacklist = ""
                            }
                        }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Blacklist tracker", tint = Palette.Amber)
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 230.dp).clip(RoundedCornerShape(12.dp)).background(Palette.InsetSurface).border(0.6.dp, Palette.CardRimBottom, RoundedCornerShape(12.dp)),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    if (tab == 0) {
                        if (effectiveFiltered.isEmpty()) {
                            item {
                                Text(
                                    if (syncing) "Syncing and checking tracker latency…" else "No trackers cached yet. Tap Sync Now.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Palette.TextDim,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        } else {
                            items(effectiveFiltered, key = { it.url }) { entry ->
                                val dotColor = when (entry.healthy) {
                                    true -> Palette.Mint
                                    false -> Palette.Rose
                                    null -> Palette.TextFaint
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                                    Column(Modifier.weight(1f)) {
                                        Text(entry.url, style = MaterialTheme.typography.labelSmall, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val meta = buildList {
                                            if (entry.latencyMs != null && entry.latencyMs >= 0) add("${entry.latencyMs} ms")
                                            else if (entry.healthy == false) add("Unreachable")
                                            add(entry.source)
                                            if (entry.checkedAtMs > 0L) add(formatSyncTime(entry.checkedAtMs))
                                        }.joinToString(" · ")
                                        Text(meta, style = MaterialTheme.typography.labelSmall, color = Palette.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(onClick = {
                                        app.setTorrentPrefs(prefs.copy(blacklistedTrackers = (prefs.blacklistedTrackers + entry.url).distinct()))
                                    }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Blacklist", tint = Palette.TextDim, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    } else {
                        if (blacklistFiltered.isEmpty()) {
                            item {
                                Text("No blacklisted trackers.", style = MaterialTheme.typography.bodySmall, color = Palette.TextDim, modifier = Modifier.padding(12.dp))
                            }
                        } else {
                            items(blacklistFiltered, key = { it }) { url ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(url, style = MaterialTheme.typography.labelSmall, color = Palette.Text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    IconButton(onClick = {
                                        app.setTorrentPrefs(prefs.copy(blacklistedTrackers = prefs.blacklistedTrackers - url))
                                    }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Unblock", tint = shade(Palette.Rose), modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Footer count + timestamp + Sync Now
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "$activeCount trackers · Last successful update: ${formatSyncTime(prefs.lastSyncedAtMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.TextDim,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                    )
                    Spacer(Modifier.size(6.dp))
                    Button(onClick = { app.syncTrackers(force = true) }, enabled = !syncing) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(if (syncing) "Syncing…" else "Sync Now")
                    }
                }
            }
        },
        confirmButton = {},
    )
}

@Composable
private fun SourceBadge(text: String) {
    val bg = when (text) {
        "Direct" -> Palette.Amber.copy(alpha = 0.16f)
        "CDN" -> Palette.Sapphire.copy(alpha = 0.18f)
        else -> Palette.Slate
    }
    val fg = when (text) {
        "Direct" -> Palette.Amber
        "CDN" -> Palette.Sapphire
        else -> Palette.TextDim
    }
    Text(
        text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
        color = fg,
        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(bg).padding(horizontal = 5.dp, vertical = 1.dp),
    )
}
