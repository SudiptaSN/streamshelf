package io.github.sudiptasn.streamshelf.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.sudiptasn.streamshelf.core.SyncMap
import io.github.sudiptasn.streamshelf.local.LocalLibraryState
import io.github.sudiptasn.streamshelf.local.MovieCollections
import io.github.sudiptasn.streamshelf.platform.CollectionMovie
import io.github.sudiptasn.streamshelf.platform.MovieCollectionInfo
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import io.github.sudiptasn.streamshelf.ui.OfflineFile
import io.github.sudiptasn.streamshelf.ui.common.AlertDialog
import io.github.sudiptasn.streamshelf.ui.common.Artwork
import io.github.sudiptasn.streamshelf.ui.common.Button
import io.github.sudiptasn.streamshelf.ui.common.FilterChip
import io.github.sudiptasn.streamshelf.ui.common.PageSide
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.common.posterThumbUrl
import io.github.sudiptasn.streamshelf.ui.common.shade
import io.github.sudiptasn.streamshelf.ui.icons.CheckCircle
import io.github.sudiptasn.streamshelf.ui.icons.Icons
import io.github.sudiptasn.streamshelf.ui.offlineKey
import io.github.sudiptasn.streamshelf.ui.theme.Palette
import kotlin.time.Clock

/**
 * Remembers which collection a movie belongs to during this session so opening a movie from its
 * collection shelf and downloading it from the movie's own page preserves its collection folder.
 * Bounded to [MAX_ENTRIES] entries to keep memory bounded over long sessions.
 */
object CollectionContext {
    private const val MAX_ENTRIES = 500
    private val lock = SynchronizedObject()
    private val byMetaId = LinkedHashMap<String, String>()

    fun remember(metaId: String, collectionName: String) {
        val cleanId = metaId.trim()
        val cleanCol = collectionName.trim()
        if (cleanId.isNotEmpty() && cleanCol.isNotEmpty()) {
            synchronized(lock) {
                if (cleanId in byMetaId) byMetaId.remove(cleanId)
                byMetaId[cleanId] = cleanCol
                while (byMetaId.size > MAX_ENTRIES) {
                    val eldest = byMetaId.keys.firstOrNull() ?: break
                    byMetaId.remove(eldest)
                }
            }
        }
    }

    fun get(metaId: String): String? = synchronized(lock) { byMetaId[metaId.trim()] }

    fun clear() = synchronized(lock) { byMetaId.clear() }
}

private val ISO_DATE_PREFIX = Regex("""^\d{4}-\d{2}-\d{2}$""")

private fun todayUtcYearAndIso(): Pair<Int, String> {
    val epochDay = Clock.System.now().epochSeconds.floorDiv(86_400L)
    val z = epochDay + 719_468
    val era = z.floorDiv(146_097L)
    val doe = z - era * 146_097
    val yoe = (doe - doe / 1_460 + doe / 36_524 - doe / 146_096) / 365
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val day = (doy - (153 * mp + 2) / 5 + 1).toInt()
    val month = (if (mp < 10) mp + 3 else mp - 9).toInt()
    val year = (yoe + era * 400 + if (month <= 2) 1 else 0).toInt()
    val mStr = month.toString().padStart(2, '0')
    val dStr = day.toString().padStart(2, '0')
    return year to "$year-$mStr-$dStr"
}

/** Checks whether a collection movie appears released relative to [nowYear] and optional [todayIso] (`YYYY-MM-DD`). */
internal fun CollectionMovie.isReleased(nowYear: Int, todayIso: String? = null): Boolean {
    val isoDate = released?.trim()?.take(10)?.takeIf { ISO_DATE_PREFIX.matches(it) }
    if (isoDate != null && todayIso != null) return isoDate <= todayIso
    val relYear = released?.take(4)?.toIntOrNull() ?: year ?: return true
    return relYear <= nowYear
}

/**
 * Movie collection shelf shown on movie and collection pages with synced watched tags and a
 * per-movie checkbox **Download collection** dialog saving into
 * `Movies/<Collection Name>/<source filename>`.
 */
@Composable
fun MovieCollectionSection(
    collection: MovieCollectionInfo,
    currentMetaId: String,
    offlineFiles: Map<String, OfflineFile>,
    localLibrary: LocalLibraryState,
    queuedMetaIds: Set<String>,
    watchedMetaIds: Set<String> = emptySet(),
    busy: Boolean,
    onOpenMovie: (kind: String, metaId: String) -> Unit,
    onDownloadCollection: (List<CollectionMovie>) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (collection.movies.isEmpty()) return
    remember(collection.name, collection.movies) {
        collection.movies.forEach { CollectionContext.remember(it.id, collection.name) }
    }
    var showConfirm by remember(collection.name) { mutableStateOf(false) }

    val (nowYear, todayIso) = remember { todayUtcYearAndIso() }
    val downloadedCount = remember(collection.movies, offlineFiles, localLibrary) {
        collection.movies.count { m ->
            offlineKey(m.id, m.id) in offlineFiles ||
                localLibrary.findMatch(metaId = m.id, title = m.name, isSeries = false, year = m.year) != null
        }
    }
    val watchedCount = remember(collection.movies, watchedMetaIds) {
        collection.movies.count { it.id in watchedMetaIds }
    }
    val queuedCount = remember(collection.movies, queuedMetaIds) {
        collection.movies.count { it.id in queuedMetaIds }
    }
    val pendingMovies = remember(collection.movies, offlineFiles, localLibrary, queuedMetaIds, nowYear, todayIso) {
        collection.movies.filter { m ->
            m.isReleased(nowYear, todayIso) &&
                offlineKey(m.id, m.id) !in offlineFiles &&
                m.id !in queuedMetaIds &&
                localLibrary.findMatch(metaId = m.id, title = m.name, isSeries = false, year = m.year) == null
        }
    }
    val unreleasedCount = remember(collection.movies, nowYear, todayIso) {
        collection.movies.count { !it.isReleased(nowYear, todayIso) }
    }
    val safeFolderName = remember(collection.name) { MovieCollections.sanitizeSegment(collection.name) }

    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = PageSide),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    collection.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Palette.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    buildString {
                        append("${collection.movies.size} ${if (collection.movies.size == 1) "movie" else "movies"}")
                        if (watchedCount > 0) append(" · $watchedCount watched")
                        if (downloadedCount > 0) append(" · $downloadedCount local")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextDim,
                    maxLines = 1,
                )
            }
            if (pendingMovies.isNotEmpty() || busy) {
                FilterChip(
                    selected = false,
                    enabled = !busy,
                    onClick = { showConfirm = true },
                    label = {
                        Text(
                            if (busy) "Queuing…" else "↓ Download collection",
                            maxLines = 1,
                        )
                    },
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = PageSide),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(collection.movies, key = { it.id }) { movie ->
                val isCurrent = movie.id == currentMetaId
                val isLocal = offlineKey(movie.id, movie.id) in offlineFiles ||
                    localLibrary.findMatch(metaId = movie.id, title = movie.name, isSeries = false, year = movie.year) != null
                val isQueued = movie.id in queuedMetaIds
                val isWatched = movie.id in watchedMetaIds
                val isUnreleased = !movie.isReleased(nowYear)
                Column(
                    modifier = Modifier.width(106.dp).clickable(enabled = !isCurrent) {
                        CollectionContext.remember(movie.id, collection.name)
                        onOpenMovie(movie.kind, movie.id)
                    },
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.linearGradient(listOf(Palette.SlateHigh, Palette.Slate)))
                            .border(
                                width = if (isCurrent) 1.5.dp else 0.65.dp,
                                color = if (isCurrent) Palette.Amber else Palette.CardRimTop,
                                shape = RoundedCornerShape(12.dp),
                            ),
                    ) {
                        if (!movie.poster.isNullOrBlank()) {
                            Artwork(
                                source = posterThumbUrl(movie.poster),
                                title = movie.name,
                                modifier = Modifier.fillMaxSize(),
                                showTitle = false,
                                fallbackSource = movie.poster,
                            )
                        }
                        if (isWatched) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(5.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Palette.BadgeBg)
                                    .padding(3.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = "Watched",
                                    tint = Palette.Mint,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                        val badge = when {
                            isLocal -> "LOCAL"
                            isQueued -> "QUEUED"
                            isUnreleased -> "SOON"
                            isCurrent -> "HERE"
                            else -> null
                        }
                        if (badge != null) {
                            Text(
                                badge,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isLocal || isCurrent) Palette.Amber else Palette.Text,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(5.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Palette.BadgeBg)
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                    Column(Modifier.padding(horizontal = 2.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            movie.name,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = if (isCurrent) Palette.Amber else Palette.Text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        movie.year?.let { yr ->
                            Text(
                                if (isWatched) "$yr · Watched" else "$yr",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isWatched) Palette.Mint else Palette.TextDim,
                                maxLines = 1,
                            )
                        } ?: if (isWatched) {
                            Text(
                                "Watched",
                                style = MaterialTheme.typography.labelSmall,
                                color = Palette.Mint,
                                maxLines = 1,
                            )
                        } else Unit
                    }
                }
            }
        }
    }

    if (showConfirm) {
        val selectedIds = remember(collection.name, pendingMovies) {
            mutableStateListOf<String>().apply { addAll(pendingMovies.map { it.id }) }
        }
        val chosenMovies = pendingMovies.filter { it.id in selectedIds }
        val hasWatchedPending = pendingMovies.any { it.id in watchedMetaIds }
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            containerColor = Palette.DialogSurface,
            title = { Text("Download collection?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Pick the movies to queue. Saves directly to:",
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.TextDim,
                    )
                    Text(
                        "Movies/$safeFolderName/",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Palette.Amber,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = selectedIds.size == pendingMovies.size,
                            onClick = {
                                selectedIds.clear()
                                selectedIds.addAll(pendingMovies.map { it.id })
                            },
                            label = { Text("All", maxLines = 1) },
                        )
                        if (hasWatchedPending) {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    selectedIds.clear()
                                    selectedIds.addAll(pendingMovies.filter { it.id !in watchedMetaIds }.map { it.id })
                                },
                                label = { Text("Unwatched", maxLines = 1) },
                            )
                        }
                        FilterChip(
                            selected = selectedIds.isEmpty(),
                            onClick = { selectedIds.clear() },
                            label = { Text("None", maxLines = 1) },
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        pendingMovies.forEach { m ->
                            val checked = m.id in selectedIds
                            val watched = m.id in watchedMetaIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        if (checked) selectedIds.remove(m.id) else selectedIds.add(m.id)
                                    }
                                    .padding(vertical = 2.dp, horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { on ->
                                        if (on && m.id !in selectedIds) selectedIds.add(m.id)
                                        else if (!on) selectedIds.remove(m.id)
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = Palette.Amber),
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        m.name,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = Palette.Text,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val sub = listOfNotNull(m.year?.toString(), if (watched) "Watched" else null).joinToString(" · ")
                                    if (sub.isNotBlank()) {
                                        Text(
                                            sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (watched) Palette.Mint else Palette.TextDim,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    val skippedNotes = buildList {
                        if (downloadedCount > 0) add("$downloadedCount already downloaded")
                        if (queuedCount > 0) add("$queuedCount already queued")
                        if (unreleasedCount > 0) add("$unreleasedCount unreleased")
                    }
                    if (skippedNotes.isNotEmpty()) {
                        Text(
                            "Already skipped: ${skippedNotes.joinToString(", ")}.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Palette.TextFaint,
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) {
                    Text("Cancel", color = shade(Palette.TextDim))
                }
            },
            confirmButton = {
                Button(
                    enabled = chosenMovies.isNotEmpty(),
                    onClick = {
                        showConfirm = false
                        onDownloadCollection(chosenMovies)
                    },
                ) {
                    Text("Download ${chosenMovies.size}")
                }
            },
        )
    }
}
