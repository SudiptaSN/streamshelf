package dev.streamdl.app.ui.torrents

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.streamdl.app.bridge.MetaSnapshot
import dev.streamdl.app.bridge.StreamItem
import dev.streamdl.app.bridge.StreamSource
import dev.streamdl.app.bridge.TorrentFileEntry
import dev.streamdl.app.bridge.TorrentMeta
import dev.streamdl.app.core.CoreProvider
import dev.streamdl.app.core.ioDispatcher
import dev.streamdl.app.core.userMessage
import dev.streamdl.app.local.LocalMediaParser
import dev.streamdl.app.player.PlayRequest
import dev.streamdl.app.player.PlayerLauncher
import dev.streamdl.app.ui.AppViewModel
import dev.streamdl.app.ui.addons.AppLinks
import dev.streamdl.app.ui.addons.IncomingTorrent
import dev.streamdl.app.ui.common.AlertDialog
import dev.streamdl.app.ui.common.Button
import dev.streamdl.app.ui.common.FilterChip
import dev.streamdl.app.ui.common.TextButton
import dev.streamdl.app.ui.common.formatBytes
import dev.streamdl.app.ui.common.shade
import dev.streamdl.app.ui.theme.Palette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Simple magnet URI parser in pure Kotlin (for instant UI preview without round-tripping). */
private data class MagnetPreview(
    val infoHash: String,
    val displayName: String,
    val trackers: List<String>,
    val fileIdx: Int?,
)

private fun parseMagnetPreview(uri: String): MagnetPreview? {
    val q = uri.substringAfter("magnet:?", "").takeIf { it.isNotEmpty() } ?: return null
    var hash = ""
    var dn = ""
    val trackers = ArrayList<String>()
    var so: Int? = null
    for (part in q.split('&')) {
        val k = part.substringBefore('=')
        val v = urlDecode(part.substringAfter('=', ""))
        when (k.lowercase()) {
            "xt" -> if (v.startsWith("urn:btih:", ignoreCase = true)) hash = v.substringAfter("urn:btih:").lowercase()
            "dn" -> if (v.isNotBlank()) dn = v
            "tr" -> if (v.isNotBlank()) trackers += v
            "so" -> so = v.toIntOrNull()
        }
    }
    if (hash.length < 32) return null
    return MagnetPreview(hash, dn.ifBlank { hash.take(12) }, trackers.distinct(), so)
}

private fun urlDecode(s: String): String {
    val out = StringBuilder(s.length)
    var i = 0
    while (i < s.length) {
        val c = s[i]
        when {
            c == '+' -> { out.append(' '); i++ }
            c == '%' && i + 2 < s.length -> {
                val b = s.substring(i + 1, i + 3).toIntOrNull(16)
                if (b != null) { out.append(b.toChar()); i += 3 } else { out.append(c); i++ }
            }
            else -> { out.append(c); i++ }
        }
    }
    return out.toString()
}

/** Hosted inside `AddonHost`: displays whenever a `magnet:` URI or `.torrent` file arrives. */
@Composable
fun AddTorrentSheet(app: AppViewModel) {
    val incoming by AppLinks.pendingTorrent.collectAsStateWithLifecycle()
    val torrentPrefs by app.torrentPrefs.collectAsStateWithLifecycle()
    val request = incoming ?: return

    var loading by remember(request) { mutableStateOf(true) }
    var error by remember(request) { mutableStateOf<String?>(null) }
    var meta by remember(request) { mutableStateOf<TorrentMeta?>(null) }
    var magnet by remember(request) { mutableStateOf<MagnetPreview?>(null) }
    var nameInput by remember(request) { mutableStateOf("") }
    var isSeries by remember(request) { mutableStateOf(false) }
    val selectedIdx = remember(request) { mutableStateListOf<Int>() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(request) {
        loading = true
        error = null
        selectedIdx.clear()
        when (request) {
            is IncomingTorrent.Magnet -> {
                val parsed = parseMagnetPreview(request.uri)
                if (parsed == null) {
                    error = "This magnet link does not contain a valid info hash."
                } else {
                    magnet = parsed
                    val media = LocalMediaParser.parse(parsed.displayName)
                    nameInput = media.title.ifBlank { parsed.displayName }
                    isSeries = media.isSeries
                }
                loading = false
            }
            is IncomingTorrent.TorrentFile -> {
                try {
                    val core = CoreProvider.await()
                    val parsed = withContext(ioDispatcher) { core.inspectAndCacheTorrent(request.bytes) }
                    meta = parsed
                    val media = LocalMediaParser.parse(parsed.name)
                    nameInput = media.title.ifBlank { parsed.name }
                    val videoFiles = parsed.files.filter { it.isVideo }
                    isSeries = media.isSeries || videoFiles.count { LocalMediaParser.parse(it.path, it.path).isSeries } >= 2
                    val defaults = if (videoFiles.isNotEmpty()) videoFiles else parsed.files.take(1)
                    selectedIdx.addAll(defaults.map { it.index })
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    error = t.userMessage()
                }
                loading = false
            }
        }
    }

    val boostCount = torrentPrefs.mergedTrackers().size
    val displayTitle = nameInput.trim().ifBlank { meta?.name ?: magnet?.displayName ?: "Torrent" }
    val categoryHint = if (isSeries) "Shows/$displayTitle/Season XX/" else "Movies/$displayTitle/"

    AlertDialog(
        onDismissRequest = { AppLinks.clearTorrent() },
        containerColor = Color(0xF212192A),
        title = { Text("Add Torrent") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                when {
                    loading -> Text("Reading torrent metadata…", style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim)
                    error != null -> Text(error.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = shade(Palette.Rose))
                    else -> {
                        val totalBytes = meta?.totalBytes ?: 0L
                        val rawTrackers = (meta?.trackers ?: magnet?.trackers).orEmpty().size
                        Text(
                            buildString {
                                append(if (totalBytes > 0) formatBytes(totalBytes) else "Magnet link")
                                append(" · ")
                                append(if (torrentPrefs.injectCuratedTrackers) "$rawTrackers + $boostCount curated trackers" else "$rawTrackers trackers")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Palette.TextDim,
                        )
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            label = { Text("Title / Folder name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = !isSeries, onClick = { isSeries = false }, label = { Text("Movie") })
                            FilterChip(selected = isSeries, onClick = { isSeries = true }, label = { Text("Show") })
                        }
                        Text("Save to: $categoryHint", style = MaterialTheme.typography.bodySmall, color = Palette.Amber, maxLines = 1, overflow = TextOverflow.Ellipsis)

                        val files = meta?.files.orEmpty()
                        if (files.isNotEmpty()) {
                            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp)) {
                                items(files, key = { it.index }) { entry: TorrentFileEntry ->
                                    val checked = entry.index in selectedIdx
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clickable {
                                            if (checked) selectedIdx.remove(entry.index) else selectedIdx.add(entry.index)
                                        }.padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(checked = checked, onCheckedChange = {
                                            if (it) { if (entry.index !in selectedIdx) selectedIdx.add(entry.index) }
                                            else selectedIdx.remove(entry.index)
                                        })
                                        Column(Modifier.weight(1f)) {
                                            Text(entry.path.substringAfterLast('/'), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(formatBytes(entry.sizeBytes), style = MaterialTheme.typography.labelSmall, color = Palette.TextDim)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { AppLinks.clearTorrent() }) { Text("Cancel", color = shade(Palette.TextDim)) }
                if (!loading && error == null) {
                    TextButton(onClick = {
                        val hash = meta?.infoHash ?: magnet?.infoHash ?: return@TextButton
                        val trackers = (meta?.trackers ?: magnet?.trackers).orEmpty()
                        val firstFile = selectedIdx.firstOrNull()?.let { idx -> meta?.files?.firstOrNull { it.index == idx } }
                        val stream = StreamItem(
                            id = "ext:$hash:${firstFile?.index ?: magnet?.fileIdx ?: 0}",
                            name = displayTitle,
                            description = firstFile?.path ?: magnet?.displayName,
                            source = StreamSource.Torrent(hash, firstFile?.index ?: magnet?.fileIdx, trackers),
                            filename = firstFile?.path?.substringAfterLast('/') ?: magnet?.displayName,
                            sizeBytes = firstFile?.sizeBytes,
                            headers = emptyMap(),
                            bingeGroup = null,
                            addonUrl = "",
                            addonName = "External Torrent",
                            kind = if (isSeries) "series" else "movie",
                            metaId = "torrent:$hash",
                            videoId = "torrent:$hash:${firstFile?.index ?: 0}",
                            playable = true,
                            downloadable = true,
                            subtitles = emptyList(),
                        )
                        AppLinks.clearTorrent()
                        scope.launch {
                            try {
                                val core = CoreProvider.await()
                                val playable = withContext(ioDispatcher) { core.resolveStream(stream) }
                                PlayerLauncher.play(
                                    PlayRequest(
                                        url = playable.url,
                                        title = displayTitle,
                                        subtitle = firstFile?.path?.substringAfterLast('/'),
                                        kind = stream.kind,
                                        metaId = stream.metaId,
                                        videoId = stream.videoId,
                                        headers = playable.headers,
                                        stream = stream,
                                    ),
                                )
                            } catch (t: Throwable) {
                                if (t is CancellationException) throw t
                                app.say("Could not stream torrent: ${t.userMessage()}")
                            }
                        }
                    }) { Text("Stream") }
                }
            }
        },
        confirmButton = {
            if (!loading && error == null) {
                Button(onClick = {
                    val hash = meta?.infoHash ?: magnet?.infoHash ?: return@Button
                    val trackers = (meta?.trackers ?: magnet?.trackers).orEmpty()
                    val pickedFiles = if (meta != null) {
                        meta!!.files.filter { it.index in selectedIdx }.ifEmpty { meta!!.files.take(1) }
                    } else emptyList()

                    if (pickedFiles.isNotEmpty()) {
                        var queuedCount = 0
                        pickedFiles.forEachIndexed { pos, f ->
                            val media = LocalMediaParser.parse(f.path.substringAfterLast('/'), f.path)
                            val epSeason = if (isSeries) (media.season ?: 1) else null
                            val epNum = if (isSeries) (media.episode ?: (pos + 1)) else null
                            val snap = MetaSnapshot(
                                metaId = "torrent:$hash",
                                kind = if (isSeries) "series" else "movie",
                                name = displayTitle,
                                year = media.year,
                                poster = null,
                                background = null,
                                description = null,
                                videoId = if (isSeries) "torrent:$hash:${epSeason}:${epNum}" else "torrent:$hash:${f.index}",
                                season = epSeason,
                                episode = epNum,
                                episodeTitle = if (isSeries) media.title.takeIf { !it.equals(displayTitle, ignoreCase = true) } else null,
                                episodeOverview = null,
                                episodeThumbnail = null,
                            )
                            val stream = StreamItem(
                                id = "ext:$hash:${f.index}",
                                name = displayTitle,
                                description = f.path,
                                source = StreamSource.Torrent(hash, f.index, trackers),
                                filename = f.path.substringAfterLast('/'),
                                sizeBytes = f.sizeBytes,
                                headers = emptyMap(),
                                bingeGroup = null,
                                addonUrl = "",
                                addonName = "External Torrent",
                                kind = snap.kind,
                                metaId = snap.metaId,
                                videoId = snap.videoId,
                                playable = true,
                                downloadable = true,
                                subtitles = emptyList(),
                            )
                            app.startDownload(stream, snap) { err ->
                                if (err != null) app.say("Torrent failed: $err")
                            }
                            queuedCount++
                        }
                        app.say("Queued $queuedCount torrent ${if (queuedCount == 1) "file" else "files"} → $categoryHint")
                    } else {
                        val m = magnet ?: return@Button
                        val media = LocalMediaParser.parse(m.displayName)
                        val snap = MetaSnapshot(
                            metaId = "torrent:$hash",
                            kind = if (isSeries) "series" else "movie",
                            name = displayTitle,
                            year = media.year,
                            poster = null,
                            background = null,
                            description = null,
                            videoId = "torrent:$hash:${m.fileIdx ?: 0}",
                            season = if (isSeries) (media.season ?: 1) else null,
                            episode = if (isSeries) (media.episode ?: 1) else null,
                            episodeTitle = null,
                            episodeOverview = null,
                            episodeThumbnail = null,
                        )
                        val stream = StreamItem(
                            id = "ext:$hash:${m.fileIdx ?: 0}",
                            name = displayTitle,
                            description = m.displayName,
                            source = StreamSource.Torrent(hash, m.fileIdx, trackers),
                            filename = m.displayName,
                            sizeBytes = null,
                            headers = emptyMap(),
                            bingeGroup = null,
                            addonUrl = "",
                            addonName = "External Torrent",
                            kind = snap.kind,
                            metaId = snap.metaId,
                            videoId = snap.videoId,
                            playable = true,
                            downloadable = true,
                            subtitles = emptyList(),
                        )
                        app.startDownload(stream, snap) { err ->
                            app.say(err ?: "Queued $displayTitle → $categoryHint")
                        }
                    }
                    AppLinks.clearTorrent()
                }) { Text("Download") }
            }
        },
    )
}
