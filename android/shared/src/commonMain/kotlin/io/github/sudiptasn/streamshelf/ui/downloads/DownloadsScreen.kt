package io.github.sudiptasn.streamshelf.ui.downloads

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.sudiptasn.streamshelf.bridge.DownloadItem
import io.github.sudiptasn.streamshelf.bridge.DownloadState
import io.github.sudiptasn.streamshelf.bridge.MetaDetail
import io.github.sudiptasn.streamshelf.bridge.OfflineEpisode
import io.github.sudiptasn.streamshelf.bridge.OfflineMovie
import io.github.sudiptasn.streamshelf.bridge.OfflineShow
import io.github.sudiptasn.streamshelf.bridge.StorageStats
import io.github.sudiptasn.streamshelf.ui.detail.TitleCache
import io.github.sudiptasn.streamshelf.platform.Platform
import io.github.sudiptasn.streamshelf.player.OtherPlayer
import io.github.sudiptasn.streamshelf.player.PlayRequest
import io.github.sudiptasn.streamshelf.player.PlayerLauncher
import io.github.sudiptasn.streamshelf.ui.AppViewModel
import io.github.sudiptasn.streamshelf.ui.addons.AppLinks
import androidx.compose.material3.OutlinedTextField
import io.github.sudiptasn.streamshelf.ui.icons.Add
import io.github.sudiptasn.streamshelf.ui.common.AlertDialog
import io.github.sudiptasn.streamshelf.ui.common.Artwork
import io.github.sudiptasn.streamshelf.ui.common.Button
import io.github.sudiptasn.streamshelf.ui.common.EpisodeArtwork
import io.github.sudiptasn.streamshelf.ui.common.IconButton
import io.github.sudiptasn.streamshelf.ui.common.LoadingBox
import io.github.sudiptasn.streamshelf.ui.common.LocalFloatingBarBottom
import io.github.sudiptasn.streamshelf.ui.common.MessageBox
import io.github.sudiptasn.streamshelf.ui.common.OutlinedButton
import io.github.sudiptasn.streamshelf.ui.common.PageSide
import io.github.sudiptasn.streamshelf.ui.common.RoundProgress
import io.github.sudiptasn.streamshelf.ui.common.RowAction
import io.github.sudiptasn.streamshelf.ui.common.RowMenu
import io.github.sudiptasn.streamshelf.ui.common.RowMenuButton
import io.github.sudiptasn.streamshelf.ui.common.ScreenHeader
import io.github.sudiptasn.streamshelf.ui.common.SectionLabel
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.common.ThinProgress
import io.github.sudiptasn.streamshelf.ui.common.clickableWithMenu
import io.github.sudiptasn.streamshelf.ui.common.episodeCode
import io.github.sudiptasn.streamshelf.ui.common.floatingHeaderPadding
import io.github.sudiptasn.streamshelf.ui.common.formatBytes
import io.github.sudiptasn.streamshelf.ui.common.formatEta
import io.github.sudiptasn.streamshelf.ui.common.formatSpeed
import io.github.sudiptasn.streamshelf.ui.common.onTv
import io.github.sudiptasn.streamshelf.ui.common.posterThumbUrl
import io.github.sudiptasn.streamshelf.ui.common.rememberRowMenu
import io.github.sudiptasn.streamshelf.ui.common.shade
import io.github.sudiptasn.streamshelf.ui.icons.CheckCircle
import io.github.sudiptasn.streamshelf.ui.icons.CheckCircleOutline
import io.github.sudiptasn.streamshelf.ui.icons.Close
import io.github.sudiptasn.streamshelf.ui.icons.DeleteOutline
import io.github.sudiptasn.streamshelf.ui.icons.Download
import io.github.sudiptasn.streamshelf.ui.icons.FolderOpen
import io.github.sudiptasn.streamshelf.ui.icons.House
import io.github.sudiptasn.streamshelf.ui.icons.Icons
import io.github.sudiptasn.streamshelf.ui.icons.KeyboardArrowRight
import io.github.sudiptasn.streamshelf.ui.icons.Pause
import io.github.sudiptasn.streamshelf.ui.icons.PlayArrow
import io.github.sudiptasn.streamshelf.ui.icons.Refresh
import io.github.sudiptasn.streamshelf.ui.theme.Overline
import io.github.sudiptasn.streamshelf.ui.theme.Palette
import io.github.sudiptasn.streamshelf.ui.theme.royalCard
import io.github.sudiptasn.streamshelf.ui.theme.royalGlass
import io.github.sudiptasn.streamshelf.ui.tv.episodeWords
import kotlin.coroutines.resume
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** What a confirmation dialog is about to delete. */
private class PendingDelete(val title: String, val text: String, val confirm: String = "Delete", val run: () -> Unit)

@Composable
private fun ConfirmDelete(pending: PendingDelete?, onDone: () -> Unit) {
    if (pending == null) return
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(pending.title) },
        text = { Text(pending.text) },
        confirmButton = {
            TextButton(onClick = { pending.run(); onDone() }) { Text(pending.confirm, color = shade(Palette.Rose)) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Keep", color = shade(Palette.TextDim)) } },
        containerColor = Palette.Slate,
    )
}

@Composable
fun DownloadsScreen(
    app: AppViewModel,
    onOpenShow: (metaId: String) -> Unit,
    onBrowse: () -> Unit,
    /** The title's page. "Choose another stream" on a failed download opens it with the streams of that video. */
    onOpenTitle: (kind: String, metaId: String) -> Unit,
) {
    val downloads by app.downloads.collectAsStateWithLifecycle()
    val offline by app.offline.collectAsStateWithLifecycle()
    val localLib by app.localLibrary.collectAsStateWithLifecycle()
    val storage by app.storage.collectAsStateWithLifecycle()
    val online by app.online.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedLocalUris by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pending by remember { mutableStateOf<PendingDelete?>(null) }
    var showMagnetDialog by remember { mutableStateOf(false) }
    var magnetInput by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val expandedGroups = remember { mutableStateMapOf<String, Boolean>() }
    val queueEntries = remember(downloads) { groupActiveDownloads(downloads) }

    val library = offline
    val shows = library?.shows.orEmpty()
    val movies = library?.movies.orEmpty()
    val unifiedShows = remember(shows, localLib.shows) { unifyShows(shows, localLib.shows) }
    val unifiedMovies = remember(movies, localLib.movies) { unifyMovies(movies, localLib.movies) }
    val hasOffline = shows.isNotEmpty() || movies.isNotEmpty()
    val hasAnyMedia = unifiedShows.isNotEmpty() || unifiedMovies.isNotEmpty()
    val allOfflineIds = remember(shows, movies) {
        buildSet {
            for (s in shows) for (sn in s.seasons) for (ep in sn.episodes) add(ep.downloadId)
            for (m in movies) add(m.downloadId)
        }
    }
    val allLocalUris = remember(unifiedShows, unifiedMovies) {
        buildSet {
            for (s in unifiedShows) s.localShow?.episodes?.forEach { add(it.uri) }
            for (m in unifiedMovies) when (m) {
                is UnifiedMovieEntry.CollectionGroup -> m.localMovies.forEach { add(it.uri) }
                is UnifiedMovieEntry.LocalSingle -> add(m.movie.uri)
                is UnifiedMovieEntry.Single -> Unit
            }
        }
    }
    val totalSelected = selectedIds.size + selectedLocalUris.size
    val totalAvailable = allOfflineIds.size + allLocalUris.size
    val selectedBytes = remember(shows, movies, unifiedShows, unifiedMovies, selectedIds, selectedLocalUris) {
        if (totalSelected == 0) 0L else {
            var sum = 0L
            for (s in shows) for (sn in s.seasons) for (ep in sn.episodes) if (ep.downloadId in selectedIds) sum += ep.sizeBytes
            for (m in movies) if (m.downloadId in selectedIds) sum += m.sizeBytes
            if (selectedLocalUris.isNotEmpty()) {
                for (s in unifiedShows) s.localShow?.episodes?.forEach { if (it.uri in selectedLocalUris) sum += it.sizeBytes }
                for (m in unifiedMovies) when (m) {
                    is UnifiedMovieEntry.CollectionGroup -> m.localMovies.forEach { if (it.uri in selectedLocalUris) sum += it.sizeBytes }
                    is UnifiedMovieEntry.LocalSingle -> if (m.movie.uri in selectedLocalUris) sum += m.movie.sizeBytes
                    is UnifiedMovieEntry.Single -> Unit
                }
            }
            sum
        }
    }
    fun toggleSelection(offlineIds: Collection<String> = emptyList(), localUris: Collection<String> = emptyList()) {
        if (offlineIds.isEmpty() && localUris.isEmpty()) return
        val allIn = offlineIds.all { it in selectedIds } && localUris.all { it in selectedLocalUris }
        if (allIn) {
            if (offlineIds.isNotEmpty()) selectedIds = selectedIds - offlineIds.toSet()
            if (localUris.isNotEmpty()) selectedLocalUris = selectedLocalUris - localUris.toSet()
        } else {
            if (offlineIds.isNotEmpty()) selectedIds = selectedIds + offlineIds
            if (localUris.isNotEmpty()) selectedLocalUris = selectedLocalUris + localUris
        }
    }
    LaunchedEffect(hasAnyMedia, allOfflineIds, allLocalUris) {
        if (!hasAnyMedia) {
            editing = false
            selectedIds = emptySet()
            selectedLocalUris = emptySet()
        } else {
            if (selectedIds.isNotEmpty()) selectedIds = selectedIds.intersect(allOfflineIds)
            if (selectedLocalUris.isNotEmpty()) selectedLocalUris = selectedLocalUris.intersect(allLocalUris)
        }
    }
    LifecycleStartEffect(app) {
        app.refreshLibrary()
        onStopOrDispose { }
    }
    val folder = Platform.current.downloadFolder
    val folderNow = folder?.now?.collectAsStateWithLifecycle()?.value

    val otherStream = { item: DownloadItem ->
        // The page opens the streams sheet of this video (as "Other streams" in the player does).
        PlayerLauncher.requestOtherStreams(PlayRequest(url = "", title = item.title, subtitle = item.subtitle, kind = item.kind, metaId = item.metaId, videoId = item.videoId))
        onOpenTitle(item.kind, item.metaId)
    }
    val cancel = { item: DownloadItem ->
        // The X sits next to Pause: a slip must not throw away gigabytes.
        val what = listOf(item.title, item.subtitle).filter { it.isNotBlank() }.joinToString(" ")
        pending = PendingDelete("Cancel this download?", what, confirm = "Cancel download") { app.cancel(item.id) }
    }
    val deleteShow = { show: OfflineShow ->
        pending = PendingDelete("Delete ${show.name}?", "${show.episodeCount} ${if (show.episodeCount == 1) "episode" else "episodes"}, ${formatBytes(show.sizeBytes)}") { app.deleteTitle(show.metaId) }
    }
    val deleteMovie = { movie: OfflineMovie ->
        pending = PendingDelete("Delete ${movie.name}?", formatBytes(movie.sizeBytes)) { app.deleteOffline(listOf(movie.downloadId)) }
    }
    if (onTv) when {
        library == null -> LoadingBox()
        !hasOffline && downloads.isEmpty() -> MessageBox(House.download, "No downloads yet", detail = "Movies and episodes you download play without a connection.", actionLabel = if (online) "Browse" else null, onAction = if (online) onBrowse else null)
        else -> TvDownloads(app, downloads, shows, movies, storage, folderNow, onOpenShow, onOpenTitle, otherStream, cancel, deleteShow, deleteMovie) { delete, request -> fileActions(app, delete, request) }
    }
    else Box(Modifier.fillMaxSize()) {
        val barBottom = LocalFloatingBarBottom.current
        val topPad = floatingHeaderPadding()
        if (library == null) {
            LoadingBox()
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = topPad,
                    bottom = barBottom + if (editing) 88.dp else 24.dp,
                ),
            ) {
                val stats = storage
            if (stats != null) {
                item(key = "storage", contentType = "storage") { StorageBar(stats, online) }
                if (stats.moving) item(key = "moving", contentType = "moving") { MoveRow(app, stats, Modifier.padding(start = PageSide, end = PageSide - 12.dp)) }
            }
            if (folderNow?.hasOlder == true) {
                item(key = "older", contentType = "moving") {
                    Row(Modifier.fillMaxWidth().padding(start = PageSide, end = PageSide - 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Downloads from before in ${folderNow.name}", style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim, modifier = Modifier.weight(1f))
                        TextButton(onClick = { app.changeFolder { it.pick(older = true) } }) { Text("Add") }
                    }
                }
            }
            if (downloads.isNotEmpty()) {
                item(key = "downloading", contentType = "label") {
                    SectionLabel("Downloading") {
                        val anyRunning = downloads.any { it.state == DownloadState.DOWNLOADING || it.state == DownloadState.QUEUED || it.state == DownloadState.PREPARING }
                        val onlyFailed = !anyRunning && downloads.all { it.state == DownloadState.FAILED }
                        TextButton(onClick = { if (anyRunning) app.pauseAll() else app.resumeAll() }) {
                            Text(if (anyRunning) "Pause all" else if (onlyFailed) "Retry all" else "Resume all")
                        }
                    }
                }
                items(queueEntries, key = { it.key }, contentType = { if (it is QueueEntry.Group) "downloadGroup" else "download" }) { entry ->
                    when (entry) {
                        is QueueEntry.Single -> {
                            val item = entry.item
                            DownloadRow(
                                item, onOpen = { onOpenTitle(item.kind, item.metaId) }, onPlay = { app.playActiveDownload(item) }, onPause = { app.pause(item.id) }, onResume = { app.resume(item.id) }, onRetry = { app.retry(item.id) },
                                onOtherStream = { otherStream(item) },
                                onCancel = { cancel(item) },
                            )
                        }
                        is QueueEntry.Group -> {
                            val expanded = expandedGroups[entry.key] == true
                            ShowDownloadGroupCard(
                                group = entry,
                                expanded = expanded,
                                onToggleExpand = { expandedGroups[entry.key] = !expanded },
                                onOpenShow = {
                                    val first = entry.items.firstOrNull()
                                    if (first != null) onOpenTitle(first.kind, first.metaId)
                                    else onOpenTitle(entry.kind, entry.metaId)
                                },
                                onPauseAll = {
                                    entry.items.filter { it.state == DownloadState.DOWNLOADING || it.state == DownloadState.QUEUED || it.state == DownloadState.PREPARING }
                                        .forEach { app.pause(it.id) }
                                },
                                onResumeAll = {
                                    entry.items.forEach {
                                        when (it.state) {
                                            DownloadState.PAUSED -> app.resume(it.id)
                                            DownloadState.FAILED -> app.retry(it.id)
                                            else -> Unit
                                        }
                                    }
                                },
                                onCancelAll = {
                                    pending = PendingDelete(
                                        "Cancel ${entry.title} downloads?",
                                        "${entry.items.size} items in queue",
                                        confirm = "Cancel all",
                                    ) { entry.items.forEach { app.cancel(it.id) } }
                                },
                                onPlayItem = { app.playActiveDownload(it) },
                                onPauseItem = { app.pause(it.id) },
                                onResumeItem = { app.resume(it.id) },
                                onRetryItem = { app.retry(it.id) },
                                onOtherStreamItem = otherStream,
                                onCancelItem = cancel,
                                onOpenItem = { item -> onOpenTitle(item.kind, item.metaId) },
                            )
                        }
                    }
                }
            }
            if (hasAnyMedia) {
                item(key = "downloaded", contentType = "label") {
                    SectionLabel("Downloaded") {
                        if (localLib.prefs.folders.isNotEmpty()) {
                            TextButton(onClick = { app.scanLocalLibrary() }) { Text(if (localLib.scanning) "Scanning…" else "Rescan") }
                        }
                    }
                }
                items(unifiedShows, key = { it.key }, contentType = { "title" }) { entry ->
                    val offlineShow = entry.offlineShow
                    val localShow = entry.localShow
                    val showIds = remember(offlineShow) {
                        offlineShow?.seasons?.flatMap { sn -> sn.episodes.map { it.downloadId } }.orEmpty()
                    }
                    val showLocalUris = remember(localShow) {
                        localShow?.episodes?.map { it.uri }.orEmpty()
                    }
                    val hasAnyEp = showIds.isNotEmpty() || showLocalUris.isNotEmpty()
                    val showSelected = hasAnyEp &&
                        showIds.all { it in selectedIds } &&
                        showLocalUris.all { it in selectedLocalUris }
                    val line = buildString {
                        append("${entry.episodeCount} ${if (entry.episodeCount == 1) "episode" else "episodes"}")
                        append("  ·  ${formatBytes(entry.sizeBytes)}")
                        if (offlineShow == null && localShow != null) append("  ·  Local")
                        else if (entry.uniqueLocalCount > 0) append("  ·  +${entry.uniqueLocalCount} local")
                    }
                    val deleteEntry = {
                        pending = PendingDelete(
                            "Delete ${entry.name}?",
                            "${entry.episodeCount} ${if (entry.episodeCount == 1) "episode" else "episodes"}, ${formatBytes(entry.sizeBytes)}",
                        ) {
                            if (offlineShow != null) app.deleteTitle(offlineShow.metaId)
                            if (showLocalUris.isNotEmpty()) app.deleteLocalFiles(showLocalUris)
                        }
                    }
                    TitleRow(
                        poster = entry.poster,
                        name = entry.name,
                        line = line,
                        editing = editing && hasAnyEp,
                        selected = showSelected,
                        progress = null,
                        onClick = {
                            if (editing && hasAnyEp) {
                                toggleSelection(showIds, showLocalUris)
                                return@TitleRow
                            }
                            onOpenShow(offlineShow?.metaId ?: entry.key)
                        },
                        onDelete = deleteEntry,
                        chevron = true,
                    )
                }
                items(unifiedMovies, key = { it.key }, contentType = { if (it is UnifiedMovieEntry.CollectionGroup) "collectionGroup" else "title" }) { entry ->
                    when (entry) {
                        is UnifiedMovieEntry.CollectionGroup -> {
                            val expanded = expandedGroups[entry.key] == true
                            val chevronAngle by animateFloatAsState(if (expanded) 90f else 0f, label = "colChevron")
                            val colIds = remember(entry.movies) { entry.movies.map { it.downloadId } }
                            val colLocalUris = remember(entry.localMovies) { entry.localMovies.map { it.uri } }
                            val colHasAny = colIds.isNotEmpty() || colLocalUris.isNotEmpty()
                            val colSelected = colHasAny && colIds.all { it in selectedIds } && colLocalUris.all { it in selectedLocalUris }
                            val colPartial = !colSelected && (colIds.any { it in selectedIds } || colLocalUris.any { it in selectedLocalUris })
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = PageSide, vertical = 6.dp)
                                    .royalCard(RoundedCornerShape(20.dp))
                                    .then(
                                        if (editing && (colSelected || colPartial)) {
                                            Modifier.border(1.2.dp, Palette.Amber.copy(alpha = if (colSelected) 0.7f else 0.35f), RoundedCornerShape(20.dp))
                                        } else Modifier,
                                    ),
                            ) {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (editing && colHasAny) toggleSelection(colIds, colLocalUris)
                                            else expandedGroups[entry.key] = !expanded
                                        }
                                        .padding(start = 12.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (editing && colHasAny) {
                                        SelectBadge(selected = colSelected, partial = colPartial, modifier = Modifier.padding(end = 10.dp))
                                    }
                                    Artwork(
                                        posterThumbUrl(entry.poster),
                                        entry.name,
                                        Modifier.width(50.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)),
                                        showTitle = false,
                                        fallbackSource = entry.poster,
                                    )
                                    Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(entry.name, style = MaterialTheme.typography.titleSmall, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val info = buildList {
                                            add("${entry.count} ${if (entry.count == 1) "movie" else "movies"}")
                                            add(formatBytes(entry.sizeBytes))
                                            if (entry.watchedCount > 0) add("${entry.watchedCount} watched")
                                        }.joinToString("  ·  ")
                                        Text(info, style = MaterialTheme.typography.labelSmall, color = Palette.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(onClick = { expandedGroups[entry.key] = !expanded }) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = if (expanded) "Collapse" else "Expand",
                                            tint = Palette.TextDim,
                                            modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = chevronAngle },
                                        )
                                    }
                                }
                                AnimatedVisibility(visible = expanded) {
                                    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                                        entry.movies.forEach { movie ->
                                            val delete = { deleteMovie(movie) }
                                            val movieSelected = movie.downloadId in selectedIds
                                            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(0.6.dp).background(Palette.Line))
                                            TitleRow(
                                                poster = movie.posterPath,
                                                name = movie.name,
                                                line = listOfNotNull(movie.year?.toString(), formatBytes(movie.sizeBytes), if (movie.watched) "Watched" else null).joinToString("  ·  "),
                                                editing = editing,
                                                selected = movieSelected,
                                                progress = if (movie.durationMs > 0 && !movie.watched) movie.positionMs.toFloat() / movie.durationMs else null,
                                                onClick = {
                                                    if (editing) toggleSelection(offlineIds = listOf(movie.downloadId))
                                                    else PlayerLauncher.play(movie.playRequest())
                                                },
                                                menu = rememberRowMenu(listOf(RowAction("Open details") { onOpenTitle(movie.kind, movie.metaId) }) + fileActions(app, delete) { movie.playRequest() }),
                                                onDelete = delete,
                                                chevron = false,
                                            )
                                        }
                                        entry.localMovies.forEach { movie ->
                                            val localSelected = movie.uri in selectedLocalUris
                                            val deleteLocal = {
                                                pending = PendingDelete("Delete ${movie.displayTitle}?", formatBytes(movie.sizeBytes)) {
                                                    app.deleteLocalFiles(listOf(movie.uri))
                                                }
                                            }
                                            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(0.6.dp).background(Palette.Line))
                                            TitleRow(
                                                poster = movie.poster,
                                                name = movie.displayTitle,
                                                line = listOfNotNull(movie.year?.toString(), formatBytes(movie.sizeBytes), "Local").joinToString("  ·  "),
                                                editing = editing,
                                                selected = localSelected,
                                                progress = null,
                                                onClick = {
                                                    if (editing) {
                                                        toggleSelection(localUris = listOf(movie.uri))
                                                    } else {
                                                        PlayerLauncher.play(
                                                            PlayRequest(
                                                                url = movie.uri,
                                                                title = movie.displayTitle,
                                                                subtitle = movie.year?.toString(),
                                                                kind = "movie",
                                                                metaId = movie.metaId ?: movie.uri,
                                                                videoId = movie.videoId,
                                                                poster = movie.poster,
                                                            ),
                                                        )
                                                    }
                                                },
                                                menu = rememberRowMenu(
                                                    listOfNotNull(movie.metaId?.let { id -> RowAction("Open details") { onOpenTitle("movie", id) } }) +
                                                        listOf(RowAction("Delete", danger = true, icon = House.trash, run = deleteLocal)),
                                                ),
                                                onDelete = deleteLocal,
                                                chevron = false,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        is UnifiedMovieEntry.Single -> {
                            val movie = entry.movie
                            val delete = { deleteMovie(movie) }
                            val movieSelected = movie.downloadId in selectedIds
                            TitleRow(
                                poster = movie.posterPath,
                                name = movie.name,
                                line = listOfNotNull(movie.year?.toString(), formatBytes(movie.sizeBytes), if (movie.watched) "Watched" else null).joinToString("  ·  "),
                                editing = editing,
                                selected = movieSelected,
                                progress = if (movie.durationMs > 0 && !movie.watched) movie.positionMs.toFloat() / movie.durationMs else null,
                                onClick = {
                                    if (editing) toggleSelection(offlineIds = listOf(movie.downloadId))
                                    else PlayerLauncher.play(movie.playRequest())
                                },
                                menu = rememberRowMenu(listOf(RowAction("Open details") { onOpenTitle(movie.kind, movie.metaId) }) + fileActions(app, delete) { movie.playRequest() }),
                                onDelete = delete,
                                chevron = false,
                            )
                        }
                        is UnifiedMovieEntry.LocalSingle -> {
                            val movie = entry.movie
                            val localSelected = movie.uri in selectedLocalUris
                            val deleteLocal = {
                                pending = PendingDelete("Delete ${movie.displayTitle}?", formatBytes(movie.sizeBytes)) {
                                    app.deleteLocalFiles(listOf(movie.uri))
                                }
                            }
                            TitleRow(
                                poster = movie.poster,
                                name = movie.displayTitle,
                                line = listOfNotNull(movie.year?.toString(), formatBytes(movie.sizeBytes), "Local").joinToString("  ·  "),
                                editing = editing,
                                selected = localSelected,
                                progress = null,
                                onClick = {
                                    if (editing) {
                                        toggleSelection(localUris = listOf(movie.uri))
                                    } else {
                                        PlayerLauncher.play(
                                            PlayRequest(
                                                url = movie.uri,
                                                title = movie.displayTitle,
                                                subtitle = movie.year?.toString(),
                                                kind = "movie",
                                                metaId = movie.metaId ?: movie.uri,
                                                videoId = movie.videoId,
                                                poster = movie.poster,
                                            ),
                                        )
                                    }
                                },
                                menu = rememberRowMenu(
                                    listOfNotNull(movie.metaId?.let { id -> RowAction("Open details") { onOpenTitle("movie", id) } }) +
                                        listOf(RowAction("Delete", danger = true, icon = House.trash, run = deleteLocal)),
                                ),
                                onDelete = deleteLocal,
                                chevron = false,
                            )
                        }
                    }
                }
            }
            if (!hasAnyMedia && downloads.isEmpty()) {
                item(key = "empty") {
                    MessageBox(
                        Icons.Rounded.Download, "No downloads yet",
                        actionLabel = if (online) "Browse" else null, onAction = if (online) onBrowse else null,
                        modifier = Modifier.fillParentMaxHeight(0.7f),
                    )
                }
            }
        }
        }
        ScreenHeader(
            if (editing) (if (totalSelected == 0) "Select downloads" else "$totalSelected selected") else "Downloads",
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            if (!editing) {
                IconButton(onClick = { showMagnetDialog = true }) { Icon(Icons.Rounded.Add, contentDescription = "Add magnet or .torrent", tint = shade(Palette.Amber)) }
                if (localLib.prefs.folders.isNotEmpty()) {
                    IconButton(onClick = { app.scanLocalLibrary() }) { Icon(Icons.Rounded.Refresh, contentDescription = "Rescan local library", tint = shade(Palette.TextDim)) }
                }
                if (hasOffline && folderNow?.canOpen == true) IconButton(onClick = { app.changeFolder { it.open() } }) { Icon(Icons.Rounded.FolderOpen, contentDescription = "Open folder", tint = shade(Palette.TextDim)) }
                if (hasAnyMedia) TextButton(onClick = { editing = true; selectedIds = emptySet(); selectedLocalUris = emptySet() }) { Text("Select") }
            } else {
                val allSelected = totalAvailable > 0 && totalSelected == totalAvailable
                TextButton(onClick = {
                    if (allSelected) {
                        selectedIds = emptySet()
                        selectedLocalUris = emptySet()
                    } else {
                        selectedIds = allOfflineIds
                        selectedLocalUris = allLocalUris
                    }
                }) {
                    Text(if (allSelected) "None" else "All")
                }
                TextButton(onClick = { editing = false; selectedIds = emptySet(); selectedLocalUris = emptySet() }) { Text("Cancel") }
            }
        }
        AnimatedVisibility(
            visible = editing && hasAnyMedia,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 14.dp)
                .padding(bottom = barBottom + 8.dp),
        ) {
            val barShape = RoundedCornerShape(24.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .shadow(14.dp, barShape, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.35f))
                    .royalGlass(barShape, strong = true, accentRim = totalSelected > 0)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        if (totalSelected == 0) "Tap items to select" else "$totalSelected ${if (totalSelected == 1) "file" else "files"} selected",
                        style = MaterialTheme.typography.titleSmall,
                        color = Palette.Text,
                        maxLines = 1,
                    )
                    if (totalSelected > 0) {
                        Text(formatBytes(selectedBytes), style = MaterialTheme.typography.labelSmall, color = Palette.TextDim, maxLines = 1)
                    }
                }
                Button(
                    enabled = totalSelected > 0,
                    onClick = {
                        val ids = selectedIds.toList()
                        val uris = selectedLocalUris.toList()
                        val count = totalSelected
                        pending = PendingDelete(
                            "Delete $count selected ${if (count == 1) "item" else "items"}?",
                            "Frees ${formatBytes(selectedBytes)} from your device.",
                            confirm = "Delete $count",
                        ) {
                            if (ids.isNotEmpty()) app.deleteOffline(ids)
                            if (uris.isNotEmpty()) app.deleteLocalFiles(uris)
                            selectedIds = emptySet()
                            selectedLocalUris = emptySet()
                            editing = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Rose, contentColor = Color.White),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (totalSelected == 0) "Delete" else "Delete ($totalSelected)", maxLines = 1)
                }
            }
        }
    }
    if (showMagnetDialog) {
        AlertDialog(
            onDismissRequest = { showMagnetDialog = false },
            containerColor = Palette.DialogSurface,
            title = { Text("Add Magnet or .torrent") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = magnetInput,
                        onValueChange = { magnetInput = it },
                        placeholder = { Text("magnet:?xt=urn:btih:...") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val picked = Platform.current.pickTorrentFile() ?: return@launch
                                val (name, bytes) = picked
                                val looksLikeTorrent = name.endsWith(".torrent", ignoreCase = true) ||
                                    bytes.firstOrNull() == 'd'.code.toByte()
                                if (looksLikeTorrent) {
                                    magnetInput = ""
                                    showMagnetDialog = false
                                    AppLinks.openTorrentFile(name, bytes)
                                } else {
                                    app.say("Please choose a valid .torrent file")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Choose .torrent file")
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showMagnetDialog = false }) { Text("Cancel", color = shade(Palette.TextDim)) } },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = magnetInput.trim()
                    if (trimmed.startsWith("magnet:", ignoreCase = true)) {
                        AppLinks.openMagnet(trimmed)
                        magnetInput = ""
                        showMagnetDialog = false
                    } else {
                        app.say("Paste a valid magnet: link or choose a .torrent file")
                    }
                }) { Text("Open") }
            },
        )
    }
    ConfirmDelete(pending) { pending = null }
    folder?.let { MoveQuestion(app, it, storage) }
}

internal fun OfflineMovie.playRequest() = PlayRequest(
    url = filePath, title = name, subtitle = year?.toString(),
    kind = kind, metaId = metaId, videoId = videoId, poster = posterPath,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StorageBar(stats: StorageStats, online: Boolean) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PageSide, vertical = 6.dp)
            .royalCard(RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // The volume's size is not always known (0): then there are two figures and no bar.
        val known = stats.totalBytes > 0
        val otherBytes = (stats.totalBytes - stats.freeBytes - stats.downloadsBytes).coerceAtLeast(0)
        if (known) {
            val total = stats.totalBytes
            // A small download still gets a visible sliver.
            val app = (stats.downloadsBytes.toFloat() / total).coerceIn(0f, 1f).let { if (it > 0f) it.coerceAtLeast(0.01f) else 0f }
            val other = (otherBytes.toFloat() / total).coerceIn(0f, 1f - app)
            Row(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)).background(Palette.TrackBg)) {
                if (app > 0f) Box(Modifier.weight(app).height(7.dp).background(Palette.Amber))
                if (other > 0f) Box(Modifier.weight(other).height(7.dp).background(Palette.OtherStorage))
                val free = 1f - app - other
                if (free > 0f) Box(Modifier.weight(free).height(7.dp))
            }
        }
        // Wraps with large text: each figure stays whole on its line.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Legend(Palette.Amber, "StreamShelf ${formatBytes(stats.downloadsBytes)}")
            if (stats.othersBytes > 0) Legend(Palette.TextFaint, "Other profiles ${formatBytes(stats.othersBytes)}")
            if (known) Legend(Palette.OtherStorage, "Other ${formatBytes(otherBytes)}")
            Legend(Palette.TrackBg, "Free ${formatBytes(stats.freeBytes)}", outlined = true)
            if (!online) Text("OFFLINE", style = Overline, color = Palette.Rose)
        }
    }
}

@Composable
private fun Legend(color: Color, text: String, outlined: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        val dot = Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(color)
        Box(if (outlined) dot.border(1.dp, Palette.TextFaint, RoundedCornerShape(50)) else dot)
        Text(text, style = MaterialTheme.typography.labelSmall, color = Palette.TextDim, maxLines = 1)
    }
}

internal sealed class QueueEntry(val key: String) {
    data class Single(val item: DownloadItem) : QueueEntry("q:${item.id}")
    data class Group(
        val metaId: String,
        val title: String,
        val kind: String,
        val poster: String?,
        val items: List<DownloadItem>,
    ) : QueueEntry("qg:$metaId")
}

/**
 * Groups multiple queued/active items sharing the same movie collection (or same [DownloadItem.metaId]
 * for shows) into a single collapsible card, keeping standalone single downloads ungrouped.
 */
internal fun groupActiveDownloads(downloads: List<DownloadItem>): List<QueueEntry> {
    fun groupIdOf(item: DownloadItem): String? {
        val col = item.collection?.trim()?.takeIf { it.isNotEmpty() && item.kind != "series" }
        return when {
            col != null -> "col:$col"
            item.metaId.isNotBlank() -> item.metaId
            else -> null
        }
    }
    val counts = downloads.mapNotNull(::groupIdOf).groupingBy { it }.eachCount()
    val byGroup = downloads.mapNotNull { item -> groupIdOf(item)?.let { it to item } }.groupBy({ it.first }, { it.second })
    val emitted = mutableSetOf<String>()
    return buildList {
        for (item in downloads) {
            val gid = groupIdOf(item)
            val isExplicitCol = gid?.startsWith("col:") == true
            val count = if (gid == null) 1 else (counts[gid] ?: 1)
            if (count <= 1 && !isExplicitCol) {
                add(QueueEntry.Single(item))
            } else if (gid != null && emitted.add(gid)) {
                val groupItems = byGroup[gid].orEmpty()
                val title = if (isExplicitCol) gid.removePrefix("col:") else groupItems.firstOrNull { it.title.isNotBlank() }?.title ?: item.metaId
                add(
                    QueueEntry.Group(
                        metaId = if (isExplicitCol) groupItems.first().metaId else gid,
                        title = title,
                        kind = if (isExplicitCol) "collection" else item.kind,
                        poster = groupItems.firstOrNull { !it.poster.isNullOrBlank() }?.poster,
                        items = groupItems,
                    ),
                )
            }
        }
    }
}

internal data class GroupSummary(
    val downloadedBytes: Long,
    val totalBytes: Long?,
    val progress: Float,
    val speedBps: Long,
    val etaSecs: Long?,
    val activeCount: Int,
    val failedCount: Int,
    val pausedCount: Int,
    val anyRunning: Boolean,
    val allFailed: Boolean,
)

internal fun summarizeGroup(items: List<DownloadItem>): GroupSummary {
    val downloaded = items.sumOf { it.downloadedBytes }
    val allHaveTotals = items.all { (it.totalBytes ?: 0L) > 0L }
    val knownTotal = items.sumOf { it.totalBytes?.takeIf { b -> b > 0 } ?: 0L }
    val totalBytes = knownTotal.takeIf { allHaveTotals && it > 0L }
    val progress = when {
        totalBytes != null -> (downloaded.toFloat() / totalBytes).coerceIn(0f, 1f)
        items.isNotEmpty() -> (items.sumOf { it.progress.toDouble() } / items.size).toFloat().coerceIn(0f, 1f)
        else -> 0f
    }
    val activeCount = items.count { it.state == DownloadState.DOWNLOADING || it.state == DownloadState.QUEUED || it.state == DownloadState.PREPARING }
    val failedCount = items.count { it.state == DownloadState.FAILED }
    val pausedCount = items.count { it.state == DownloadState.PAUSED }
    val speed = items.filter { it.state == DownloadState.DOWNLOADING }.sumOf { it.speedBps }
    val remaining = if (totalBytes != null) (totalBytes - downloaded).coerceAtLeast(0L) else 0L
    val eta = if (speed > 0L && remaining > 0L) remaining / speed else null
    val anyRunning = activeCount > 0
    val allFailed = !anyRunning && failedCount == items.size
    return GroupSummary(downloaded, totalBytes, progress, speed, eta, activeCount, failedCount, pausedCount, anyRunning, allFailed)
}

@Composable
private fun ShowDownloadGroupCard(
    group: QueueEntry.Group,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpenShow: () -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onCancelAll: () -> Unit,
    onPlayItem: (DownloadItem) -> Unit,
    onPauseItem: (DownloadItem) -> Unit,
    onResumeItem: (DownloadItem) -> Unit,
    onRetryItem: (DownloadItem) -> Unit,
    onOtherStreamItem: (DownloadItem) -> Unit,
    onCancelItem: (DownloadItem) -> Unit,
    onOpenItem: (DownloadItem) -> Unit = { onOpenShow() },
) {
    val summary = remember(group.items) { summarizeGroup(group.items) }
    val chevronAngle by animateFloatAsState(if (expanded) 90f else 0f, label = "groupChevron")
    val barColor = when {
        summary.allFailed -> Palette.Rose
        summary.anyRunning -> Palette.Amber
        else -> Palette.TextFaint
    }
    val epLabel = when (group.kind) {
        "series" -> "${group.items.size} episodes"
        "collection" -> "${group.items.size} ${if (group.items.size == 1) "movie" else "movies"}"
        else -> "${group.items.size} files"
    }
    val stateParts = buildList {
        add(epLabel)
        if (summary.activeCount > 0) add("${summary.activeCount} active")
        if (summary.pausedCount > 0 && summary.activeCount == 0 && !summary.allFailed) add("${summary.pausedCount} paused")
        if (summary.failedCount > 0) add("${summary.failedCount} failed")
    }
    val sizeParts = buildList {
        if (summary.totalBytes != null) {
            add("${formatBytes(summary.downloadedBytes)}\u00A0of\u00A0${formatBytes(summary.totalBytes)}")
            add("${(summary.progress * 100).toInt()}%")
        } else if (summary.downloadedBytes > 0) {
            add(formatBytes(summary.downloadedBytes))
        }
    }
    val speedParts = buildList {
        if (summary.speedBps > 0) add(formatSpeed(summary.speedBps))
        summary.etaSecs?.let { add(formatEta(it)) }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PageSide, vertical = 6.dp)
            .royalCard(RoundedCornerShape(20.dp)),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = if (expanded) "Collapse ${group.title}" else "Expand ${group.title}", onClick = onToggleExpand)
                .padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(
                posterThumbUrl(group.poster),
                group.title,
                Modifier
                    .width(50.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClickLabel = "Open ${group.title}", onClick = onOpenShow),
                showTitle = false,
                fallbackSource = group.poster,
            )
            Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(group.title, style = MaterialTheme.typography.titleSmall, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stateParts.joinToString(SEP), style = MaterialTheme.typography.labelSmall, color = if (summary.failedCount > 0 && summary.activeCount == 0) Palette.Rose else Palette.Amber, maxLines = 1, overflow = TextOverflow.Ellipsis)
                RoundProgress(summary.progress, color = barColor)
                if (sizeParts.isNotEmpty()) StatusLine(sizeParts)
                if (speedParts.isNotEmpty()) StatusLine(speedParts)
            }
            if (summary.anyRunning) {
                IconButton(onClick = onPauseAll) { Icon(Icons.Rounded.Pause, contentDescription = "Pause group", tint = Palette.Text) }
            } else if (summary.allFailed) {
                IconButton(onClick = onResumeAll) { Icon(Icons.Rounded.Refresh, contentDescription = "Retry group", tint = Palette.Amber) }
            } else {
                IconButton(onClick = onResumeAll) { Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume group", tint = Palette.Amber) }
            }
            IconButton(onClick = onCancelAll) { Icon(Icons.Rounded.Close, contentDescription = "Cancel group", tint = shade(Palette.TextDim)) }
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = Palette.TextDim,
                modifier = Modifier.padding(end = 6.dp).size(20.dp).graphicsLayer { rotationZ = chevronAngle },
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                group.items.forEach { item ->
                    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(0.6.dp).background(Palette.Line))
                    DownloadRow(
                        item = item,
                        onOpen = { onOpenItem(item) },
                        onPlay = { onPlayItem(item) },
                        onPause = { onPauseItem(item) },
                        onResume = { onResumeItem(item) },
                        onRetry = { onRetryItem(item) },
                        onCancel = { onCancelItem(item) },
                        onOtherStream = { onOtherStreamItem(item) },
                        inGroup = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadRow(
    item: DownloadItem, onOpen: () -> Unit, onPlay: () -> Unit, onPause: () -> Unit, onResume: () -> Unit, onRetry: () -> Unit, onCancel: () -> Unit,
    onOtherStream: () -> Unit, inGroup: Boolean = false,
) {
    val failed = item.state == DownloadState.FAILED
    val canWatchNow = item.state == DownloadState.DOWNLOADING || (item.state == DownloadState.PAUSED && item.downloadedBytes > 0L)
    val startPad = if (inGroup) 18.dp else PageSide
    val endPad = if (inGroup) 4.dp else PageSide - 12.dp
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Open ${item.title}", onClick = onOpen).padding(start = startPad, end = endPad, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!inGroup) {
            Artwork(posterThumbUrl(item.poster), item.title, Modifier.width(54.dp).aspectRatio(2f / 3f).clip(MaterialTheme.shapes.extraSmall), showTitle = false, fallbackSource = item.poster)
        }
        Column(Modifier.weight(1f).padding(start = if (inGroup) 0.dp else 14.dp, end = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (inGroup) {
                Text(
                    item.subtitle.ifBlank { item.title },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (item.subtitle.isNotBlank()) {
                    Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = Palette.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            val fileName = item.fileName?.trim()?.takeIf { it.isNotEmpty() }
            if (fileName != null) {
                Text(
                    fileName,
                    style = MaterialTheme.typography.labelSmall,
                    color = Palette.TextDim,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val sourceInfo = item.sourceInfo?.trim()?.takeIf { it.isNotEmpty() }
            if (sourceInfo != null) {
                Text(
                    sourceInfo,
                    style = MaterialTheme.typography.labelSmall,
                    color = Palette.Sapphire,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // A download that failed before anything was saved has no bar: a full red one
            // would read as "100 %".
            if (!failed || item.downloadedBytes > 0) {
                RoundProgress(
                    item.progress,
                    color = when (item.state) {
                        DownloadState.FAILED, DownloadState.PAUSED -> Palette.TextFaint
                        else -> Palette.Amber
                    },
                )
            }
            if (failed) {
                // The whole reason, never cut short: it says what to do next.
                Text(item.error ?: "The download failed.", style = MaterialTheme.typography.bodySmall, color = Palette.Rose)
                TextButton(onClick = onOtherStream, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)) {
                    Text("Choose another stream")
                }
            } else {
                // Two short lines (how far; how fast or why it waits), so no separator is ever
                // left hanging at the end of a wrapped line.
                downloadLines(item).forEach { parts -> StatusLine(parts) }
                if (canWatchNow) {
                    TextButton(onClick = onPlay, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp), tint = shade(Palette.Amber))
                        Spacer(Modifier.width(4.dp))
                        Text("Play now", color = shade(Palette.Amber), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        when (item.state) {
            DownloadState.PAUSED -> IconButton(onClick = onResume) { Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume") }
            DownloadState.FAILED -> IconButton(onClick = onRetry) { Icon(Icons.Rounded.Refresh, contentDescription = "Retry") }
            DownloadState.COMPLETED -> Unit
            else -> IconButton(onClick = onPause) { Icon(Icons.Rounded.Pause, contentDescription = "Pause") }
        }
        IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, contentDescription = if (failed) "Remove download" else "Cancel download", tint = shade(Palette.TextDim)) }
    }
}

private const val SEP = "\u00A0\u00A0·\u00A0\u00A0"

/**
 * One line of a download's status, its parts joined by [SEP]. When they do not fit on one line
 * (the largest text sizes), each part takes a line of its own: nothing is cut short and no
 * separator is left at a line's end.
 */
@Composable
private fun StatusLine(parts: List<String>) {
    val style = MaterialTheme.typography.labelSmall
    Layout({
        parts.forEachIndexed { i, part ->
            if (i > 0) Text(SEP, style = style, color = Palette.TextFaint, maxLines = 1)
            Text(part, style = style, color = Palette.TextFaint)
        }
    }) { texts, constraints ->
        val width = texts.sumOf { it.maxIntrinsicWidth(Constraints.Infinity) }
        val placed = texts.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        if (parts.size == 1 || width <= constraints.maxWidth) {
            layout(placed.sumOf { it.width }, placed.maxOf { it.height }) {
                var x = 0
                placed.forEach { it.placeRelative(x, 0); x += it.width }
            }
        } else {
            val lines = placed.filterIndexed { i, _ -> i % 2 == 0 }
            layout(lines.maxOf { it.width }, lines.sumOf { it.height }) {
                var y = 0
                lines.forEach { it.placeRelative(0, y); y += it.height }
            }
        }
    }
}

/**
 * The status of a download that has not failed, as up to two lines of parts: how far it is
 * ("128 MB of 1.5 GB", "8%"), then how fast and how long ("1.5 MB/s", "15 min left") or why it
 * waits ("Paused", "Waiting for a network connection").
 */
internal fun downloadLines(item: DownloadItem): List<List<String>> {
    val total = item.totalBytes?.takeIf { it > 0 }
    val percent = "${(item.progress.coerceIn(0f, 1f) * 100).toInt()}%"
    val sizes = when {
        total != null -> listOf("${formatBytes(item.downloadedBytes)}\u00A0of\u00A0${formatBytes(total)}", percent)
        item.downloadedBytes > 0 -> listOf(formatBytes(item.downloadedBytes))
        else -> null
    }
    val status = when (item.state) {
        DownloadState.DOWNLOADING -> listOfNotNull(formatSpeed(item.speedBps), item.etaSecs?.let(::formatEta))
        DownloadState.QUEUED -> listOf(item.error ?: "Queued")
        DownloadState.PREPARING -> listOf(item.error ?: "Preparing")
        DownloadState.PAUSED -> listOf("Paused")
        DownloadState.FAILED -> listOf(item.error ?: "Failed")
        DownloadState.COMPLETED -> listOf("Finishing")
    }.filter { it.isNotBlank() }
    // A download that waits shows how far it got only when it got anywhere.
    val first = sizes.takeIf { item.downloadedBytes > 0 || item.state == DownloadState.DOWNLOADING }
    return listOfNotNull(first, status.takeIf { it.isNotEmpty() })
}

@Composable
private fun SelectBadge(selected: Boolean, partial: Boolean = false, modifier: Modifier = Modifier) {
    val tint = if (selected || partial) Palette.Amber else Palette.TextFaint
    Icon(
        imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.CheckCircleOutline,
        contentDescription = if (selected) "Selected" else if (partial) "Partially selected" else "Not selected",
        tint = tint,
        modifier = modifier.size(24.dp),
    )
}

@Composable
private fun TitleRow(
    poster: String?, name: String, line: String, editing: Boolean, progress: Float?,
    onClick: () -> Unit, onDelete: () -> Unit, chevron: Boolean,
    menu: RowMenu? = null,
    selected: Boolean = false,
) {
    val actions = menu ?: rememberRowMenu(emptyList())
    val rowModifier = if (editing) {
        Modifier
            .fillMaxWidth()
            .background(if (selected) Palette.Amber.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(onClick = onClick)
    } else {
        Modifier.fillMaxWidth().clickableWithMenu(actions, onClick = onClick)
    }
    Row(
        rowModifier.padding(start = PageSide, end = PageSide - 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (editing) {
            SelectBadge(selected = selected, modifier = Modifier.padding(end = 10.dp))
        }
        Box(Modifier.width(54.dp).aspectRatio(2f / 3f).clip(MaterialTheme.shapes.extraSmall)) {
            Artwork(posterThumbUrl(poster), name, Modifier.fillMaxSize(), showTitle = false, fallbackSource = poster)
            if (progress != null && progress > 0f) ThinProgress(progress, Modifier.align(Alignment.BottomCenter))
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(line, style = MaterialTheme.typography.bodySmall, color = Palette.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        when {
            editing -> IconButton(onClick = onDelete) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete $name", tint = shade(Palette.Rose)) }
            chevron -> Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Palette.TextFaint, modifier = Modifier.padding(end = 12.dp))
            else -> RowMenuButton(actions, name)
        }
    }
}

/** What can be done with a downloaded file. [delete] asks first. */
private fun fileActions(app: AppViewModel, delete: () -> Unit, request: () -> PlayRequest): List<RowAction> = listOfNotNull(
    OtherPlayer.labelForFile()?.let { RowAction(it, icon = House.external) { app.openElsewhere(request()) } },
    if (onTv) null else RowAction("Share") { app.shareVideo(request()) },
    RowAction("Delete", danger = true, icon = House.trash, run = delete),
)

/** One episode shown on the unified show preview screen (either StreamShelf offline or local file). */
private sealed class UnifiedEpisode {
    abstract val key: String
    abstract val display: ResolvedEpisodeDisplay

    data class Offline(val item: OfflineEpisode, override val display: ResolvedEpisodeDisplay) : UnifiedEpisode() {
        override val key get() = "ep:${item.downloadId}"
    }

    data class Local(val item: io.github.sudiptasn.streamshelf.local.LocalVideoItem, override val display: ResolvedEpisodeDisplay) : UnifiedEpisode() {
        override val key get() = "loc:${item.uri}"
    }
}

/** The downloaded AND local episodes of one show, by season. Works offline with local fallback when metadata is unavailable. */
@Composable
fun OfflineShowScreen(app: AppViewModel, metaId: String, onBack: () -> Unit, onOpenTitle: (kind: String, metaId: String) -> Unit) {
    val offline by app.offline.collectAsStateWithLifecycle()
    val localLib by app.localLibrary.collectAsStateWithLifecycle()
    val online by app.online.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<PendingDelete?>(null) }
    var resumeCount by remember { mutableStateOf(0) }
    var seenPause by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        if (seenPause) resumeCount++
        onPauseOrDispose { seenPause = true }
    }
    val library = offline
    val unifiedShows = remember(library?.shows, localLib.shows) {
        unifyShows(library?.shows.orEmpty(), localLib.shows)
    }
    val entry = remember(unifiedShows, metaId) {
        unifiedShows.firstOrNull { it.offlineShow?.metaId == metaId || it.key == metaId || it.metaId == metaId }
    }
    val show = entry?.offlineShow
    val localShow = entry?.localShow
    val lookupMetaId = show?.metaId ?: localShow?.metaId
    var resolvedMeta by remember(lookupMetaId, entry?.key) {
        mutableStateOf<MetaDetail?>(lookupMetaId?.let { TitleCache.details("series", it) })
    }
    LaunchedEffect(lookupMetaId, entry?.key, entry?.name, localShow?.year, online, localLib.prefs.matchMetadata, resumeCount) {
        val current = entry ?: return@LaunchedEffect
        app.loadShowMeta(
            metaId = lookupMetaId,
            fallbackName = current.name,
            fallbackYear = show?.year ?: localShow?.year,
            online = online,
            allowMatch = localLib.prefs.matchMetadata,
        ) { next -> resolvedMeta = next }
    }

    // The last episode was deleted: nothing left to show (leave once).
    var left by remember { mutableStateOf(false) }
    LaunchedEffect(library, entry) {
        if (library != null && entry == null && !left) {
            left = true
            onBack()
        }
    }

    if (onTv) {
        if (show == null) LoadingBox()
        else TvOfflineShow(
            show, onOpen = { onOpenTitle(show.kind, show.metaId) },
            onDeleteAll = { pending = PendingDelete("Delete ${show.name}?", "${show.episodeCount} ${if (show.episodeCount == 1) "episode" else "episodes"}, ${formatBytes(show.sizeBytes)}") { app.deleteTitle(show.metaId) } },
            onDelete = { episode -> pending = PendingDelete("Delete this episode?", "${episodeWords(episode.season, episode.episode)} ${episode.title}, ${formatBytes(episode.sizeBytes)}") { app.deleteOffline(listOf(episode.downloadId)) } },
        ) { delete, request -> fileActions(app, delete, request) }
    }
    else Box(Modifier.fillMaxSize()) {
        // The name is large at the top of the page: up here only when that has been scrolled away.
        val list = rememberLazyListState()
        val far = with(LocalDensity.current) { 40.dp.toPx() }
        val groupedSeasons = remember(show, localShow, resolvedMeta) {
            val all = ArrayList<UnifiedEpisode>()
            show?.seasons?.forEach { sn ->
                sn.episodes.forEach { ep ->
                    all += UnifiedEpisode.Offline(ep, resolveOfflineEpisodeDisplay(ep, resolvedMeta))
                }
            }
            localShow?.episodes?.forEach { item ->
                all += UnifiedEpisode.Local(item, resolveLocalEpisodeDisplay(item, resolvedMeta))
            }
            all.groupBy { it.display.season }
                .toList()
                .sortedWith(compareBy({ it.first == 0 }, { it.first }))
                .map { (season, eps) ->
                    season to eps.sortedWith(compareBy({ it.display.episode }, { it.display.title.lowercase() }))
                }
        }
        if (entry == null) {
            LoadingBox()
        } else {
            val summary = remember(entry, resolvedMeta) { resolveShowSummary(entry, resolvedMeta) }
            val openMetaId = lookupMetaId ?: resolvedMeta?.id
            LazyColumn(
                Modifier.fillMaxSize(),
                state = list,
                contentPadding = PaddingValues(top = floatingHeaderPadding(), bottom = 24.dp),
            ) {
                item(key = "summary", contentType = "summary") {
                    UnifiedShowSummary(
                        entry = entry,
                        poster = summary.poster,
                        year = summary.year,
                        description = summary.description,
                        canOpenOnline = openMetaId != null,
                        onOpen = { openMetaId?.let { onOpenTitle(show?.kind ?: "series", it) } },
                    )
                }
                groupedSeasons.forEach { (seasonNum, eps) ->
                    item(key = "season:$seasonNum", contentType = "label") {
                        val size = eps.sumOf { it.display.sizeBytes }
                        val seasonLabel = if (seasonNum == 0) "Specials" else "Season $seasonNum"
                        SectionLabel(seasonLabel) {
                            Text(
                                formatBytes(size),
                                style = MaterialTheme.typography.labelSmall,
                                color = Palette.TextFaint,
                                modifier = Modifier.padding(end = if (editing) 4.dp else 12.dp),
                            )
                            if (editing) {
                                val seasonOfflineIds = eps.filterIsInstance<UnifiedEpisode.Offline>().map { it.item.downloadId }
                                val seasonLocalUris = eps.filterIsInstance<UnifiedEpisode.Local>().map { it.item.uri }
                                TextButton(
                                    onClick = {
                                        pending = PendingDelete(
                                            "Delete $seasonLabel?",
                                            "${eps.size} ${if (eps.size == 1) "episode" else "episodes"}, ${formatBytes(size)}",
                                        ) {
                                            if (seasonOfflineIds.isNotEmpty()) app.deleteOffline(seasonOfflineIds)
                                            if (seasonLocalUris.isNotEmpty()) app.deleteLocalFiles(seasonLocalUris)
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete $seasonLabel",
                                        tint = shade(Palette.Rose),
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Delete", color = shade(Palette.Rose), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                }
                            }
                        }
                    }
                    items(eps, key = { it.key }, contentType = { "episode" }) { ep ->
                        val d = ep.display
                        when (ep) {
                            is UnifiedEpisode.Offline -> {
                                val episode = ep.item
                                val owner = show ?: return@items
                                val req = episode.playRequest(owner).copy(
                                    subtitle = "${episodeCode(d.season, d.episode)} - ${d.title}",
                                    poster = summary.poster ?: owner.posterPath,
                                )
                                val delete = {
                                    pending = PendingDelete("Delete this episode?", "${episodeCode(d.season, d.episode)} - ${d.title}, ${formatBytes(d.sizeBytes)}") {
                                        app.deleteOffline(listOf(episode.downloadId))
                                    }
                                }
                                ShowEpisodeRow(
                                    display = d,
                                    showPicture = summary.poster ?: owner.posterPath,
                                    editing = editing,
                                    onClick = { PlayerLauncher.play(req) },
                                    menu = rememberRowMenu(fileActions(app, delete) { req }),
                                    onDelete = delete,
                                )
                            }
                            is UnifiedEpisode.Local -> {
                                val item = ep.item
                                val code = episodeCode(d.season, d.episode.takeIf { d.showNumber })
                                val deleteLocal = {
                                    pending = PendingDelete("Delete this local episode?", "${code.orEmpty()} ${d.title}, ${formatBytes(d.sizeBytes)}".trim()) {
                                        app.deleteLocalFiles(listOf(item.uri))
                                    }
                                }
                                val req = PlayRequest(
                                    url = item.uri,
                                    title = entry.name,
                                    subtitle = listOfNotNull(code, d.title).joinToString(" - "),
                                    kind = "series",
                                    metaId = openMetaId ?: entry.key,
                                    videoId = d.videoId,
                                    poster = summary.poster,
                                    season = item.parsed.season,
                                    episode = item.parsed.episode,
                                )
                                ShowEpisodeRow(
                                    display = d,
                                    showPicture = summary.poster,
                                    editing = editing,
                                    onClick = { PlayerLauncher.play(req) },
                                    menu = rememberRowMenu(fileActions(app, deleteLocal) { req }),
                                    onDelete = deleteLocal,
                                )
                            }
                        }
                    }
                }
            }
        }
        ScreenHeader(
            entry?.name.orEmpty(),
            modifier = Modifier.align(Alignment.TopCenter),
            onBack = onBack,
            titleAlpha = {
                if (list.firstVisibleItemIndex > 0) 1f else (list.firstVisibleItemScrollOffset / far - 1f).coerceIn(0f, 1f)
            },
        ) {
            if (entry != null) {
                TextButton(onClick = { editing = !editing }) { Text(if (editing) "Done" else "Edit") }
            }
        }
    }
    ConfirmDelete(pending) { pending = null }
}

internal fun OfflineEpisode.playRequest(show: OfflineShow) = PlayRequest(
    url = filePath, title = show.name, subtitle = "${episodeCode(season, episode)} - $title",
    kind = show.kind, metaId = show.metaId, videoId = videoId, poster = show.posterPath,
    season = season, episode = episode,
)

@Composable
private fun UnifiedShowSummary(
    entry: UnifiedShowEntry,
    poster: String?,
    year: Int?,
    description: String?,
    canOpenOnline: Boolean,
    onOpen: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (canOpenOnline) Modifier.clickable(onClickLabel = "All episodes", onClick = onOpen) else Modifier)
            .padding(start = PageSide, end = PageSide - 8.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(posterThumbUrl(poster), entry.name, Modifier.width(92.dp).aspectRatio(2f / 3f).clip(MaterialTheme.shapes.small), showTitle = false, fallbackSource = poster)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(listOfNotNull(entry.name, year?.let { "($it)" }).joinToString(" "), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = buildString {
                append("${entry.episodeCount} ${if (entry.episodeCount == 1) "episode" else "episodes"}  ·  ${formatBytes(entry.sizeBytes)}")
                if (entry.offlineShow == null && entry.localShow != null) append("  ·  Local")
            }
            Text(meta, style = MaterialTheme.typography.labelSmall, color = Palette.TextDim)
            if (!description.isNullOrBlank()) {
                Text(description, style = MaterialTheme.typography.bodySmall, color = Palette.TextDim, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
        }
        if (canOpenOnline) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Palette.TextFaint)
        }
    }
}

@Composable
private fun ShowEpisodeRow(
    display: ResolvedEpisodeDisplay,
    showPicture: String?,
    editing: Boolean,
    onClick: () -> Unit,
    menu: RowMenu,
    onDelete: () -> Unit,
) {
    val label = if (display.showNumber) "${display.episode}. ${display.title}" else display.title
    val description = if (display.showNumber) "episode ${display.episode}, ${display.title}" else display.title
    Row(
        Modifier.fillMaxWidth().clickableWithMenu(menu, onClick = onClick).padding(start = PageSide, end = PageSide - 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(112.dp).aspectRatio(16f / 9f).clip(MaterialTheme.shapes.extraSmall)) {
            EpisodeArtwork(
                display.thumbnail,
                showPicture,
                display.title,
                Modifier.fillMaxSize(),
                number = if (display.showNumber) display.episode.toString() else null,
            )
            if (display.watched) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = "Watched", tint = Palette.Amber, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(16.dp))
            } else if (display.progress > 0f) {
                ThinProgress(display.progress, Modifier.align(Alignment.BottomCenter))
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                if (display.isLocal) "${formatBytes(display.sizeBytes)}  ·  Local" else formatBytes(display.sizeBytes),
                style = MaterialTheme.typography.labelSmall,
                color = Palette.TextFaint,
            )
        }
        if (editing) {
            IconButton(onClick = onDelete) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete $description", tint = shade(Palette.Rose)) }
        } else {
            RowMenuButton(menu, description)
        }
    }
}
