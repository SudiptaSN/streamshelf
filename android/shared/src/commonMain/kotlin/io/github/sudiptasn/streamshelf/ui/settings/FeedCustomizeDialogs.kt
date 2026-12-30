package io.github.sudiptasn.streamshelf.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.sudiptasn.streamshelf.ui.common.AlertDialog
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.common.shade
import io.github.sudiptasn.streamshelf.ui.theme.Palette

@Composable
internal fun HomeFeedCustomizeDialog(
    prefs: FeedPrefs,
    onChange: (FeedPrefs) -> Unit,
    onDismiss: () -> Unit,
) {
    val rows = remember(prefs.knownHomeRows, prefs.homeRowOrder) { orderedKnownHomeRows(prefs) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.DialogSurface,
        title = { Text("Customize Home Rows") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (rows.isEmpty()) {
                    Text(
                        "Open the Home tab once so StreamShelf can list your installed catalog rows here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.TextDim,
                    )
                } else {
                    Text(
                        "Uncheck rows to hide them from Home, or use ↑ / ↓ to reorder them.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.TextDim,
                    )
                    rows.forEachIndexed { idx, (rowId, title) ->
                        val visible = rowId !in prefs.hiddenHomeRows
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Palette.InsetSurface)
                                .clickable {
                                    val nextHidden = if (visible) prefs.hiddenHomeRows + rowId else prefs.hiddenHomeRows - rowId
                                    onChange(prefs.copy(hiddenHomeRows = nextHidden))
                                }
                                .padding(start = 4.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = visible,
                                onCheckedChange = { checked ->
                                    val nextHidden = if (checked) prefs.hiddenHomeRows - rowId else prefs.hiddenHomeRows + rowId
                                    onChange(prefs.copy(hiddenHomeRows = nextHidden))
                                },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = Palette.Amber,
                                    checkmarkColor = Palette.Ink,
                                ),
                            )
                            Text(
                                title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (visible) Palette.Text else Palette.TextFaint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                enabled = idx > 0,
                                onClick = {
                                    if (idx > 0) {
                                        val nextOrder = rows.map { it.first }.toMutableList()
                                        val moved = nextOrder.removeAt(idx)
                                        nextOrder.add(idx - 1, moved)
                                        onChange(prefs.copy(homeRowOrder = nextOrder))
                                    }
                                },
                            ) { Text("↑") }
                            TextButton(
                                enabled = idx < rows.lastIndex,
                                onClick = {
                                    if (idx < rows.lastIndex) {
                                        val nextOrder = rows.map { it.first }.toMutableList()
                                        val moved = nextOrder.removeAt(idx)
                                        nextOrder.add(idx + 1, moved)
                                        onChange(prefs.copy(homeRowOrder = nextOrder))
                                    }
                                },
                            ) { Text("↓") }
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (rows.isNotEmpty() && (prefs.hiddenHomeRows.isNotEmpty() || prefs.homeRowOrder.isNotEmpty())) {
                TextButton(onClick = { onChange(prefs.copy(hiddenHomeRows = emptySet(), homeRowOrder = emptyList())) }) {
                    Text("Reset", color = shade(Palette.TextDim))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}

@Composable
internal fun DiscoverCustomizeDialog(
    prefs: FeedPrefs,
    onChange: (FeedPrefs) -> Unit,
    onDismiss: () -> Unit,
) {
    val catalogs = prefs.knownDiscoverCatalogs
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.DialogSurface,
        title = { Text("Customize Discover Catalogs") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (catalogs.isEmpty()) {
                    Text(
                        "Open the Discover tab once so StreamShelf can list your installed catalogs here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.TextDim,
                    )
                } else {
                    Text(
                        "Choose which catalogs appear in Discover. If all are unchecked, all stay shown.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.TextDim,
                    )
                    catalogs.forEach { (key, label) ->
                        val visible = key !in prefs.hiddenDiscoverCatalogs
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Palette.InsetSurface)
                                .clickable {
                                    val nextHidden = if (visible) prefs.hiddenDiscoverCatalogs + key else prefs.hiddenDiscoverCatalogs - key
                                    onChange(prefs.copy(hiddenDiscoverCatalogs = nextHidden))
                                }
                                .padding(start = 4.dp, end = 12.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = visible,
                                onCheckedChange = { checked ->
                                    val nextHidden = if (checked) prefs.hiddenDiscoverCatalogs - key else prefs.hiddenDiscoverCatalogs + key
                                    onChange(prefs.copy(hiddenDiscoverCatalogs = nextHidden))
                                },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = Palette.Amber,
                                    checkmarkColor = Palette.Ink,
                                ),
                            )
                            Text(
                                label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (visible) Palette.Text else Palette.TextFaint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (prefs.hiddenDiscoverCatalogs.isNotEmpty()) {
                TextButton(onClick = { onChange(prefs.copy(hiddenDiscoverCatalogs = emptySet())) }) {
                    Text("Show all", color = shade(Palette.TextDim))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}
