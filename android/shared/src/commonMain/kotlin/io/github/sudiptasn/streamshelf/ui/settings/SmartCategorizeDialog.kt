package io.github.sudiptasn.streamshelf.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.sudiptasn.streamshelf.local.OrganizeItem
import io.github.sudiptasn.streamshelf.local.OrganizePlan
import io.github.sudiptasn.streamshelf.local.OrganizedCategory
import io.github.sudiptasn.streamshelf.ui.AppViewModel
import io.github.sudiptasn.streamshelf.ui.common.AlertDialog
import io.github.sudiptasn.streamshelf.ui.common.Button
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.common.shade
import io.github.sudiptasn.streamshelf.ui.theme.Palette
import kotlinx.coroutines.launch

/**
 * Preview-and-confirm modal for **Smart categorize**:
 * - Scans configured local library folders (skipping app-managed `.streamshelf*.json` folders).
 * - Shows counts and exact `from → to` preview moves before touching any file.
 * - Moves videos and paired subtitle sidecars on confirm, cleans empty folders, and rescans.
 */
@Composable
internal fun SmartCategorizeDialog(
    app: AppViewModel,
    addonUrls: List<String>,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var analyzing by remember { mutableStateOf(true) }
    var moving by remember { mutableStateOf(false) }
    var progressDone by remember { mutableIntStateOf(0) }
    var progressTotal by remember { mutableIntStateOf(0) }
    var plans by remember { mutableStateOf<List<OrganizePlan>>(emptyList()) }

    LaunchedEffect(Unit) {
        analyzing = true
        plans = app.previewSmartCategorize(addonUrls)
        analyzing = false
    }

    val allItems = remember(plans) { plans.flatMap { it.items } }
    val showCount = remember(plans) { plans.sumOf { it.showCount } }
    val colCount = remember(plans) { plans.sumOf { it.collectionCount } }
    val movieCount = remember(plans) { plans.sumOf { it.movieCount } }
    val packCount = remember(plans) { plans.sumOf { it.packCount } }
    val subCount = remember(plans) { plans.sumOf { it.subtitleCount } }
    val alreadyCount = remember(plans) { plans.sumOf { it.alreadyOrganized } }
    val skippedPacks = remember(plans) { plans.sumOf { it.skippedPacks } }
    val skippedCount = remember(plans) { plans.sumOf { it.totalSkipped } }
    val totalMoves = remember(plans) { plans.sumOf { it.totalFilesToMove } }

    AlertDialog(
        onDismissRequest = { if (!moving) onDismiss() },
        containerColor = Palette.DialogSurface,
        title = { Text("Smart categorize") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                when {
                    analyzing -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 8.dp),
                        ) {
                            CircularProgressIndicator(strokeWidth = 2.dp, color = Palette.Amber, modifier = Modifier.size(20.dp))
                            Text("Scanning folders for Shows, Collections & Movies…", style = MaterialTheme.typography.bodySmall, color = Palette.TextDim)
                        }
                    }
                    moving -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 8.dp),
                        ) {
                            CircularProgressIndicator(strokeWidth = 2.dp, color = Palette.Amber, modifier = Modifier.size(20.dp))
                            Text(
                                "Organizing $progressDone / $progressTotal files…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Palette.Text,
                            )
                        }
                    }
                    allItems.isEmpty() -> {
                        Text(
                            if (alreadyCount > 0) "Everything recognizable is already neatly organized ($alreadyCount files in place)."
                            else "No movable movie or show files found in your configured folders.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Palette.TextDim,
                        )
                        if (skippedCount > 0) {
                            Text(
                                buildList {
                                    if (skippedPacks > 0) add("$skippedPacks pack files left as-is")
                                    val other = skippedCount - skippedPacks
                                    if (other > 0) add("$other skipped (unrecognized, app-managed, or already exists)")
                                }.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = Palette.TextFaint,
                            )
                        }
                    }
                    else -> {
                        Text(
                            buildString {
                                val parts = buildList {
                                    if (showCount > 0) add("$showCount show")
                                    if (colCount > 0) add("$colCount collection")
                                    if (movieCount > 0) add("$movieCount movie")
                                    if (packCount > 0) add("$packCount pack")
                                    if (subCount > 0) add("$subCount subtitle")
                                }
                                append(parts.joinToString(" · "))
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Palette.Amber,
                        )
                        if (alreadyCount > 0 || skippedCount > 0) {
                            Text(
                                buildList {
                                    if (alreadyCount > 0) add("$alreadyCount already organized")
                                    if (skippedPacks > 0) add("$skippedPacks pack files left as-is")
                                    val other = skippedCount - skippedPacks
                                    if (other > 0) add("$other skipped")
                                }.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = Palette.TextFaint,
                            )
                        }
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(allItems, key = { "${it.videoMove.sourceUri}|${it.videoMove.targetRel}" }) { item ->
                                OrganizePreviewRow(item)
                            }
                        }
                        Text(
                            "Moves files into Shows/<Show>/Season XX/, Movies/<Collection>/, and Movies/<Movie>/. Multi-video packs move intact. Existing files are never overwritten.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Palette.TextFaint,
                        )
                    }
                }
            }
        },
        dismissButton = {
            if (!moving && allItems.isNotEmpty() && !analyzing) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = shade(Palette.TextDim))
                }
            }
        },
        confirmButton = {
            when {
                analyzing || moving -> Unit
                allItems.isEmpty() -> Button(onClick = onDismiss) { Text("Done") }
                else -> Button(onClick = {
                    moving = true
                    progressDone = 0
                    progressTotal = totalMoves
                    scope.launch {
                        val res = app.executeSmartCategorize(plans) { done, total ->
                            progressDone = done
                            progressTotal = total
                        }
                        moving = false
                        val summary = buildString {
                            append("Organized ${res.movedFiles} ${if (res.movedFiles == 1) "file" else "files"}")
                            if (res.skippedFiles > 0) append(" · ${res.skippedFiles} skipped")
                            if (res.failedFiles > 0) append(" · ${res.failedFiles} failed")
                            if (res.failedFiles > 0 && !res.firstError.isNullOrBlank()) append(" (${res.firstError})")
                        }
                        app.say(summary)
                        onDismiss()
                    }
                }) { Text("Move $totalMoves") }
            }
        },
    )
}

@Composable
private fun OrganizePreviewRow(item: OrganizeItem) {
    val label = when {
        item.isPack -> "PACK"
        item.category == OrganizedCategory.SHOW -> "SHOW"
        item.category == OrganizedCategory.COLLECTION -> "COLLECTION"
        else -> "MOVIE"
    }
    val displayName = if (item.isPack) {
        item.folderLabel.substringAfterLast('/') + "/ (${item.packVideoCount} videos)"
    } else {
        item.videoMove.sourceRel.substringAfterLast('/')
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Palette.InsetSurface)
            .border(0.6.dp, Palette.Line, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = Palette.Amber,
            )
            Text(
                displayName,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = Palette.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            "→ ${item.folderLabel}/",
            style = MaterialTheme.typography.labelSmall,
            color = Palette.TextDim,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!item.isPack && item.sidecarMoves.isNotEmpty()) {
            Text(
                "+ ${item.sidecarMoves.size} subtitle ${if (item.sidecarMoves.size == 1) "file" else "files"}",
                style = MaterialTheme.typography.labelSmall,
                color = Palette.TextFaint,
            )
        } else if (item.isPack && item.totalMoves > item.packVideoCount) {
            val extra = item.totalMoves - item.packVideoCount
            Text(
                "+ $extra companion ${if (extra == 1) "file" else "files"} moved together",
                style = MaterialTheme.typography.labelSmall,
                color = Palette.TextFaint,
            )
        }
    }
}
