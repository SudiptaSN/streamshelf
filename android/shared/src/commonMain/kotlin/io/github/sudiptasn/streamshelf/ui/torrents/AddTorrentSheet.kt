package io.github.sudiptasn.streamshelf.ui.torrents

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.sudiptasn.streamshelf.bridge.MetaSnapshot
import io.github.sudiptasn.streamshelf.bridge.StreamItem
import io.github.sudiptasn.streamshelf.bridge.StreamSource
import io.github.sudiptasn.streamshelf.bridge.TorrentFileEntry
import io.github.sudiptasn.streamshelf.bridge.TorrentMeta
import io.github.sudiptasn.streamshelf.core.CoreProvider
import io.github.sudiptasn.streamshelf.core.ioDispatcher
import io.github.sudiptasn.streamshelf.core.userMessage
import io.github.sudiptasn.streamshelf.local.LocalMediaParser
import io.github.sudiptasn.streamshelf.local.MovieCollections
import io.github.sudiptasn.streamshelf.player.PlayRequest
import io.github.sudiptasn.streamshelf.player.PlayerLauncher
import io.github.sudiptasn.streamshelf.ui.AppViewModel
import io.github.sudiptasn.streamshelf.ui.addons.AppLinks
import io.github.sudiptasn.streamshelf.ui.addons.IncomingTorrent
import io.github.sudiptasn.streamshelf.ui.common.AlertDialog
import io.github.sudiptasn.streamshelf.ui.common.Button
import io.github.sudiptasn.streamshelf.ui.common.FilterChip
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.common.formatBytes
import io.github.sudiptasn.streamshelf.ui.common.shade
import io.github.sudiptasn.streamshelf.ui.theme.Palette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Simple magnet URI parser in pure Kotlin (for instant UI preview without round-tripping). */
internal data class MagnetPreview(
    val infoHash: String,
    val displayName: String,
    val trackers: List<String>,
    val fileIndices: List<Int>,
    val isV2Only: Boolean = false,
) {
    val fileIdx: Int? get() = fileIndices.firstOrNull()
}

private val HEX40_REGEX = Regex("""^[0-9a-fA-F]{40}$""")
private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

internal fun base32ToHex(raw: String): String? {
    val clean = raw.trim().trimEnd('=').uppercase()
    if (clean.length != 32) return null
    var buffer = 0
    var bitsLeft = 0
    val out = ByteArray(20)
    var outIdx = 0
    for (ch in clean) {
        val val5 = BASE32_ALPHABET.indexOf(ch)
        if (val5 < 0) return null
        buffer = (buffer shl 5) or val5
        bitsLeft += 5
        if (bitsLeft >= 8) {
            bitsLeft -= 8
            if (outIdx >= out.size) return null
            out[outIdx++] = ((buffer ushr bitsLeft) and 0xFF).toByte()
        }
    }
    if (outIdx != 20) return null
    val hexChars = "0123456789abcdef"
    return buildString(40) {
        for (b in out) {
            val v = b.toInt() and 0xFF
            append(hexChars[v ushr 4])
            append(hexChars[v and 0x0F])
        }
    }
}

internal fun parseSelectOnly(raw: String): List<Int> {
    if (raw.isBlank()) return emptyList()
    val out = LinkedHashSet<Int>()
    for (token in raw.split(',')) {
        val part = token.trim()
        if (part.isEmpty()) continue
        if ('-' in part) {
            val start = part.substringBefore('-').trim().toIntOrNull() ?: continue
            val end = part.substringAfter('-').trim().toIntOrNull() ?: continue
            if (start >= 0 && end >= start && end - start <= 1000) {
                for (i in start..end) out += i
            }
        } else {
            part.toIntOrNull()?.takeIf { it >= 0 }?.let { out += it }
        }
    }
    return out.toList()
}

internal fun parseMagnetPreview(uri: String): MagnetPreview? {
    val q = uri.substringAfter("magnet:?", "").takeIf { it.isNotEmpty() } ?: return null
    var hash = ""
    var sawBtmh = false
    var dn = ""
    val trackers = ArrayList<String>()
    val soIndices = LinkedHashSet<Int>()
    for (part in q.split('&')) {
        val k = part.substringBefore('=')
        val v = urlDecode(part.substringAfter('=', ""))
        when (k.lowercase()) {
            "xt" -> when {
                v.startsWith("urn:btih:", ignoreCase = true) -> {
                    val rawHash = v.substring(9).trim()
                    val normalized = when {
                        HEX40_REGEX.matches(rawHash) -> rawHash.lowercase()
                        else -> base32ToHex(rawHash)
                    }
                    if (normalized != null) hash = normalized
                }
                v.startsWith("urn:btmh:", ignoreCase = true) -> sawBtmh = true
            }
            "dn" -> if (v.isNotBlank()) dn = v
            "tr" -> if (v.isNotBlank()) trackers += v
            "so" -> soIndices.addAll(parseSelectOnly(v))
        }
    }
    if (hash.isEmpty()) {
        return if (sawBtmh) MagnetPreview("", dn, trackers.distinct(), soIndices.toList(), isV2Only = true) else null
    }
    return MagnetPreview(hash, dn.ifBlank { hash.take(12) }, trackers.distinct(), soIndices.toList())
}

/** Parses a bencoded `.torrent` byte array to check `info.private == 1` cleanly. */
internal fun isPrivateTorrent(bytes: ByteArray): Boolean {
    if (bytes.isEmpty() || bytes[0] != 'd'.code.toByte()) return false
    var pos = 0

    fun readBytes(): ByteArray? {
        val colon = (pos until bytes.size).firstOrNull { bytes[it] == ':'.code.toByte() } ?: return null
        val len = bytes.decodeToString(pos, colon).toIntOrNull() ?: return null
        if (len < 0) return null
        val start = colon + 1
        if (start + len > bytes.size) return null
        pos = start + len
        return bytes.copyOfRange(start, pos)
    }

    fun readInt(): Long? {
        if (pos >= bytes.size || bytes[pos] != 'i'.code.toByte()) return null
        pos++
        val end = (pos until bytes.size).firstOrNull { bytes[it] == 'e'.code.toByte() } ?: return null
        val v = bytes.decodeToString(pos, end).toLongOrNull() ?: return null
        pos = end + 1
        return v
    }

    fun skipValue(): Boolean {
        if (pos >= bytes.size) return false
        return when (bytes[pos].toInt().toChar()) {
            'i' -> readInt() != null
            'l' -> {
                pos++
                while (pos < bytes.size && bytes[pos] != 'e'.code.toByte()) {
                    if (!skipValue()) return false
                }
                if (pos >= bytes.size) return false
                pos++
                true
            }
            'd' -> {
                pos++
                while (pos < bytes.size && bytes[pos] != 'e'.code.toByte()) {
                    if (readBytes() == null) return false
                    if (!skipValue()) return false
                }
                if (pos >= bytes.size) return false
                pos++
                true
            }
            in '0'..'9' -> readBytes() != null
            else -> false
        }
    }

    pos++ // enter top-level dict
    while (pos < bytes.size && bytes[pos] != 'e'.code.toByte()) {
        val key = readBytes()?.decodeToString() ?: return false
        if (key == "info") {
            if (pos >= bytes.size || bytes[pos] != 'd'.code.toByte()) return false
            pos++ // enter info dict
            while (pos < bytes.size && bytes[pos] != 'e'.code.toByte()) {
                val infoKey = readBytes()?.decodeToString() ?: return false
                if (infoKey == "private") {
                    return readInt() == 1L
                }
                if (!skipValue()) return false
            }
            return false
        }
        if (!skipValue()) return false
    }
    return false
}

private fun urlDecode(s: String): String {
    val bytes = ArrayList<Byte>(s.length)
    var i = 0
    while (i < s.length) {
        val c = s[i]
        when {
            c == '+' -> { bytes.add(' '.code.toByte()); i++ }
            c == '%' && i + 2 < s.length -> {
                val b = s.substring(i + 1, i + 3).toIntOrNull(16)
                if (b != null) { bytes.add(b.toByte()); i += 3 } else { bytes.add(c.code.toByte()); i++ }
            }
            else -> {
                c.toString().encodeToByteArray().forEach { bytes.add(it) }
                i++
            }
        }
    }
    return bytes.toByteArray().decodeToString()
}

/** Hosted inside `AddonHost`: displays whenever a `magnet:` URI or `.torrent` file arrives. */
@Composable
fun AddTorrentSheet(app: AppViewModel) {
    val incoming by AppLinks.pendingTorrent.collectAsStateWithLifecycle()
    val torrentPrefs by app.torrentPrefs.collectAsStateWithLifecycle()
    val request = incoming ?: return

    var loading by remember(request) { mutableStateOf(true) }
    var fetchingFiles by remember(request) { mutableStateOf(false) }
    var filesError by remember(request) { mutableStateOf<String?>(null) }
    var fetchAttempt by remember(request) { mutableStateOf(0) }
    var error by remember(request) { mutableStateOf<String?>(null) }
    var meta by remember(request) { mutableStateOf<TorrentMeta?>(null) }
    var magnet by remember(request) { mutableStateOf<MagnetPreview?>(null) }
    var nameInput by remember(request) { mutableStateOf("") }
    var collectionInput by remember(request) { mutableStateOf("") }
    var parsedYear by remember(request) { mutableStateOf<Int?>(null) }
    var isSeries by remember(request) { mutableStateOf(false) }
    val selectedIdx = remember(request) { mutableStateListOf<Int>() }
    val scope = rememberCoroutineScope()

    fun applyMetaDefaults(parsed: TorrentMeta, preselectIndices: List<Int> = emptyList()) {
        meta = parsed
        val media = LocalMediaParser.parse(parsed.name)
        val cleanTitle = media.title.ifBlank { parsed.name }
        if (nameInput.isBlank() || nameInput == magnet?.displayName) nameInput = cleanTitle
        if (parsedYear == null) parsedYear = media.year
        val videoFiles = parsed.files.filter { it.isVideo }
        isSeries = media.isSeries || videoFiles.count { LocalMediaParser.parse(it.path, it.path).isSeries } >= 2
        val preselected = if (preselectIndices.isNotEmpty()) {
            val idxSet = preselectIndices.toSet()
            parsed.files.filter { it.index in idxSet }
        } else emptyList()
        val defaults = when {
            preselected.isNotEmpty() -> preselected
            videoFiles.isNotEmpty() -> videoFiles
            else -> parsed.files.take(1)
        }
        selectedIdx.clear()
        selectedIdx.addAll(defaults.map { it.index })
        if (collectionInput.isBlank()) {
            collectionInput = when {
                isSeries -> ""
                defaults.size > 1 -> cleanTitle
                else -> MovieCollections.detectSingle(cleanTitle, parsedYear).orEmpty()
            }
        }
    }

    LaunchedEffect(request) {
        loading = true
        error = null
        filesError = null
        meta = null
        selectedIdx.clear()
        when (request) {
            is IncomingTorrent.Magnet -> {
                val parsed = parseMagnetPreview(request.uri)
                when {
                    parsed == null -> error = "This magnet link does not contain a valid info hash."
                    parsed.isV2Only -> error = "BitTorrent v2-only magnets (urn:btmh) are not supported yet; use a v1/hybrid btih magnet or .torrent file."
                    else -> {
                        magnet = parsed
                        val media = LocalMediaParser.parse(parsed.displayName)
                        val cleanTitle = media.title.ifBlank { parsed.displayName }
                        nameInput = cleanTitle
                        parsedYear = media.year
                        isSeries = media.isSeries
                        collectionInput = if (!media.isSeries) MovieCollections.detectSingle(cleanTitle, media.year).orEmpty() else ""
                    }
                }
                loading = false
            }
            is IncomingTorrent.TorrentFile -> {
                try {
                    val core = CoreProvider.await()
                    val parsed = withContext(ioDispatcher) { core.inspectAndCacheTorrent(request.bytes) }
                    applyMetaDefaults(parsed)
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    error = t.userMessage()
                }
                loading = false
            }
        }
    }

    LaunchedEffect(request, fetchAttempt) {
        if (request !is IncomingTorrent.Magnet || meta != null) return@LaunchedEffect
        val parsed = parseMagnetPreview(request.uri)?.takeIf { !it.isV2Only } ?: return@LaunchedEffect
        fetchingFiles = true
        filesError = null
        try {
            val core = CoreProvider.await()
            val extra = if (torrentPrefs.injectCuratedTrackers) torrentPrefs.mergedTrackers() else emptyList()
            val fetched = withContext(ioDispatcher) { core.inspectMagnet(request.uri, extra) }
            applyMetaDefaults(fetched, preselectIndices = parsed.fileIndices)
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            filesError = t.userMessage()
        }
        fetchingFiles = false
    }

    val isPrivate = remember(request) {
        (request as? IncomingTorrent.TorrentFile)?.let { isPrivateTorrent(it.bytes) } == true
    }
    val boostCount = torrentPrefs.mergedTrackers().size
    val displayTitle = nameInput.trim().ifBlank { meta?.name ?: magnet?.displayName ?: "Torrent" }
    val cleanCollection = collectionInput.trim().takeIf { !isSeries && it.isNotEmpty() }
    val isPackTorrent = meta != null && selectedIdx.size > 1 &&
        meta!!.files.any { it.index in selectedIdx && it.path.contains('/') }
    val packRoot = meta?.files
        ?.firstOrNull { it.index in selectedIdx && it.path.contains('/') }
        ?.path?.substringBefore('/')
    val categoryHint = when {
        isPackTorrent && !packRoot.isNullOrBlank() -> "$packRoot/ (pack structure kept)"
        isSeries -> "Shows/${MovieCollections.titleFolderName(displayTitle, parsedYear)}/Season XX/"
        cleanCollection != null && meta != null && selectedIdx.size > 1 -> "Movies/${MovieCollections.sanitizeSegment(cleanCollection)}/"
        cleanCollection != null -> "Movies/${MovieCollections.sanitizeSegment(cleanCollection)}/"
        else -> "Movies/${MovieCollections.titleFolderName(displayTitle, parsedYear)}/"
    }

    AlertDialog(
        onDismissRequest = { AppLinks.clearTorrent() },
        containerColor = Palette.DialogSurface,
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
                                append(
                                    when {
                                        isPrivate -> "$rawTrackers trackers (private)"
                                        torrentPrefs.injectCuratedTrackers && boostCount > 0 -> "$rawTrackers + $boostCount curated trackers"
                                        else -> "$rawTrackers trackers"
                                    },
                                )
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
                        if (!isSeries && !isPackTorrent) {
                            OutlinedTextField(
                                value = collectionInput,
                                onValueChange = { collectionInput = it },
                                label = { Text("Collection (optional)") },
                                placeholder = { Text("e.g. Dune Collection") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Text("Save to: $categoryHint", style = MaterialTheme.typography.bodySmall, color = Palette.Amber, maxLines = 1, overflow = TextOverflow.Ellipsis)

                        if (fetchingFiles && meta == null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(vertical = 4.dp),
                            ) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp), color = Palette.Amber)
                                Text(
                                    "Fetching file list from peers so you can pick files…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Palette.TextDim,
                                )
                            }
                        } else if (filesError != null && meta == null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    filesError.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Palette.TextDim,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                TextButton(onClick = { fetchAttempt++ }) { Text("Retry") }
                            }
                        }

                        val files = meta?.files.orEmpty()
                        if (files.isNotEmpty()) {
                            if (files.size > 1) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    FilterChip(
                                        selected = selectedIdx.size == files.size,
                                        onClick = { selectedIdx.clear(); selectedIdx.addAll(files.map { it.index }) },
                                        label = { Text("All", maxLines = 1) },
                                    )
                                    val videoOnly = files.filter { it.isVideo }
                                    if (videoOnly.isNotEmpty() && videoOnly.size < files.size) {
                                        FilterChip(
                                            selected = selectedIdx.size == videoOnly.size && videoOnly.all { it.index in selectedIdx },
                                            onClick = { selectedIdx.clear(); selectedIdx.addAll(videoOnly.map { it.index }) },
                                            label = { Text("Videos", maxLines = 1) },
                                        )
                                    }
                                    FilterChip(
                                        selected = selectedIdx.isEmpty(),
                                        onClick = { selectedIdx.clear() },
                                        label = { Text("None", maxLines = 1) },
                                    )
                                    Spacer(Modifier.weight(1f))
                                    Text("${selectedIdx.size}/${files.size}", style = MaterialTheme.typography.labelSmall, color = Palette.TextDim)
                                }
                            }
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
                    val hasSelection = meta == null || selectedIdx.isNotEmpty()
                    TextButton(enabled = hasSelection, onClick = {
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
                val hasSelection = meta == null || selectedIdx.isNotEmpty()
                Button(enabled = hasSelection, onClick = {
                    val hash = meta?.infoHash ?: magnet?.infoHash ?: return@Button
                    val trackers = (meta?.trackers ?: magnet?.trackers).orEmpty()
                    val pickedFiles = if (meta != null) {
                        meta!!.files.filter { it.index in selectedIdx }
                    } else emptyList()

                    if (pickedFiles.isNotEmpty()) {
                        var queuedCount = 0
                        pickedFiles.forEachIndexed { pos, f ->
                            val fileName = f.path.substringAfterLast('/')
                            val media = LocalMediaParser.parse(fileName, f.path)
                            val epSeason = if (isSeries) (media.season ?: 1) else null
                            val epNum = if (isSeries) (media.episode ?: (pos + 1)) else null
                            val moviePackItem = !isSeries && pickedFiles.size > 1
                            val itemTitle = if (moviePackItem) media.title.ifBlank { displayTitle } else displayTitle
                            val itemYear = media.year ?: if (!moviePackItem) parsedYear else null
                            val itemCollection = if (isSeries) null else cleanCollection ?: if (moviePackItem) displayTitle else null
                            val snap = MetaSnapshot(
                                metaId = if (moviePackItem) "torrent:$hash:${f.index}" else "torrent:$hash",
                                kind = if (isSeries) "series" else "movie",
                                name = itemTitle,
                                year = itemYear,
                                poster = null,
                                background = null,
                                description = null,
                                videoId = if (isSeries) "torrent:$hash:${epSeason}:${epNum}" else "torrent:$hash:${f.index}",
                                season = epSeason,
                                episode = epNum,
                                episodeTitle = if (isSeries) extractEpisodeTitle(fileName, displayTitle) else null,
                                episodeOverview = null,
                                episodeThumbnail = null,
                                collection = itemCollection,
                            )
                            val stream = StreamItem(
                                id = "ext:$hash:${f.index}",
                                name = itemTitle,
                                description = f.path,
                                source = StreamSource.Torrent(hash, f.index, trackers),
                                filename = fileName,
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
                            year = media.year ?: parsedYear,
                            poster = null,
                            background = null,
                            description = null,
                            videoId = "torrent:$hash:${m.fileIdx ?: 0}",
                            season = if (isSeries) (media.season ?: 1) else null,
                            episode = if (isSeries) (media.episode ?: 1) else null,
                            episodeTitle = if (isSeries) extractEpisodeTitle(m.displayName, displayTitle) else null,
                            episodeOverview = null,
                            episodeThumbnail = null,
                            collection = cleanCollection,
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
                }) {
                    val label = if (meta != null && selectedIdx.isNotEmpty()) "Download (${selectedIdx.size})" else "Download"
                    Text(label)
                }
            }
        },
    )
}

private val EP_TITLE_AFTER_SE = Regex("""(?i)\bS\d{1,2}[\s._-]*E\d{1,3}\b[\s._\-–]+(.+)""")
private val EP_TITLE_CUT = Regex(
    """(?i)\b(?:2160p|1440p|1080p|720p|480p|4k|web[\s._-]*dl|webrip|bluray|blu[\s._-]*ray|bdrip|brrip|hdtv|x264|x265|hevc|av1|aac|ac3|eac3|ddp?5\.?1|dts|10bit|repack|proper|multi|dual[\s._-]*audio)\b""",
)

private fun extractEpisodeTitle(fileName: String, showTitle: String): String? {
    val noExt = fileName.substringBeforeLast('.')
    val tail = EP_TITLE_AFTER_SE.find(noExt)?.groupValues?.get(1) ?: return null
    val cut = EP_TITLE_CUT.find(tail)?.range?.first
    val raw = (if (cut != null && cut > 0) tail.substring(0, cut) else tail)
        .replace('.', ' ')
        .replace('_', ' ')
        .replace(Regex("""\[.*?]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim(' ', '-', '_', '–')
    return raw.takeIf { it.length >= 2 && !it.equals(showTitle, ignoreCase = true) }
}
