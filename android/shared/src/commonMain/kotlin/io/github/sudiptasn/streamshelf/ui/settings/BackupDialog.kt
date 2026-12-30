package io.github.sudiptasn.streamshelf.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.sudiptasn.streamshelf.platform.AppBackup
import io.github.sudiptasn.streamshelf.platform.Platform
import io.github.sudiptasn.streamshelf.ui.AppViewModel
import io.github.sudiptasn.streamshelf.ui.common.AlertDialog
import io.github.sudiptasn.streamshelf.ui.common.OutlinedButton
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.theme.Palette
import kotlinx.coroutines.launch

@Composable
internal fun BackupExportDialog(
    addonUrls: List<String>,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var includeAddons by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Back up app data") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Saves themes, Home & Discover layout, player/subtitle settings, download & torrent prefs, tracker lists, uploader priority, offline intro cache, and plain local folder paths into a portable JSON file.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextDim,
                )
                Text(
                    "Stremio passwords and Keystore keys are never exported. After moving to a new build, sign in once to sync your account history.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Palette.TextFaint,
                )
                if (addonUrls.isNotEmpty()) {
                    SwitchRow("Include installed addon URLs (${addonUrls.size})", includeAddons) {
                        includeAddons = it
                    }
                    if (includeAddons) {
                        Text(
                            "Warning: addon URLs may contain private debrid or API tokens. Keep this backup file private.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Palette.Amber,
                        )
                    }
                }
                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Rose)
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") }
        },
        confirmButton = {
            OutlinedButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        val platform = Platform.current
                        val res = runCatching {
                            val bundle = AppBackup.exportBackup(
                                includeAddons = includeAddons,
                                addonUrls = addonUrls,
                                platform = platform,
                            )
                            val json = AppBackup.encodeBackup(bundle)
                            platform.saveBackupFile(AppBackup.suggestedFileName(platform.appVersion), json).getOrThrow()
                        }
                        busy = false
                        res.onSuccess { savedName ->
                            if (savedName != null) {
                                onMessage("Backup saved: $savedName")
                                onDismiss()
                            }
                        }.onFailure { t ->
                            error = t.message ?: "Could not save backup file."
                        }
                    }
                },
            ) {
                Text(if (busy) "Saving..." else "Export JSON")
            }
        },
    )
}

@Composable
internal fun BackupRestoreDialog(
    fileName: String,
    bundle: AppBackup.BackupBundle,
    app: AppViewModel,
    onRestored: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val summary = remember(bundle) { AppBackup.summarizeBackup(bundle) }
    var restoreAddons by remember(bundle) { mutableStateOf(summary.addonCount > 0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Restore backup?") },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "File: $fileName",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Text,
                )
                val from = summary.appVersion.takeIf { it.isNotBlank() }?.let { " from v$it" }.orEmpty()
                Text(
                    "Contains ${summary.prefCount} settings across ${summary.groupCount} groups$from.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextDim,
                )
                if (summary.safUriCount > 0) {
                    Text(
                        "${summary.safUriCount} system folder permission(s) are tied to the original app package and will be skipped — re-pick those folders after restore if needed.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.Amber,
                    )
                }
                if (summary.addonCount > 0) {
                    SwitchRow("Restore ${summary.addonCount} addon URL(s)", restoreAddons) {
                        restoreAddons = it
                    }
                }
                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Rose)
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") }
        },
        confirmButton = {
            OutlinedButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        val res = runCatching {
                            val (groups, prefs, skippedSaf) = AppBackup.applySettingsFromBackup(bundle, Platform.current)
                            app.reloadAfterRestore()
                            var installed = 0
                            var already = 0
                            var failed = 0
                            if (restoreAddons && bundle.addons.isNotEmpty()) {
                                val addonRes = app.restoreAddonsFromBackup(bundle.addons)
                                installed = addonRes.first
                                already = addonRes.second
                                failed = addonRes.third
                            }
                            AppBackup.RestoreResult(
                                groupsRestored = groups,
                                prefsRestored = prefs,
                                skippedSafUris = skippedSaf,
                                addonsInstalled = installed,
                                addonsAlreadyPresent = already,
                                addonsFailed = failed,
                            )
                        }
                        busy = false
                        res.onSuccess { r ->
                            val parts = ArrayList<String>()
                            parts += "Restored ${r.prefsRestored} settings"
                            if (r.skippedSafUris > 0) parts += "${r.skippedSafUris} SAF folder(s) skipped"
                            if (restoreAddons && bundle.addons.isNotEmpty()) {
                                val addonParts = mutableListOf<String>()
                                if (r.addonsInstalled > 0) addonParts += "${r.addonsInstalled} added"
                                if (r.addonsAlreadyPresent > 0) addonParts += "${r.addonsAlreadyPresent} already installed"
                                if (r.addonsFailed > 0) addonParts += "${r.addonsFailed} failed"
                                if (addonParts.isNotEmpty()) parts += "addons: ${addonParts.joinToString(", ")}"
                            }
                            app.say(parts.joinToString(" · "))
                            onRestored()
                        }.onFailure { t ->
                            error = t.message ?: "Restore failed."
                        }
                    }
                },
            ) {
                Text(if (busy) "Restoring..." else "Restore")
            }
        },
    )
}
