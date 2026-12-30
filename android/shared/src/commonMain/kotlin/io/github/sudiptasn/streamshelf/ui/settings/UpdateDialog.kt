package io.github.sudiptasn.streamshelf.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.sudiptasn.streamshelf.platform.AppUpdatePhase
import io.github.sudiptasn.streamshelf.platform.Platform
import io.github.sudiptasn.streamshelf.platform.UpdateInfo
import io.github.sudiptasn.streamshelf.platform.UpdateState
import io.github.sudiptasn.streamshelf.ui.common.AlertDialog
import io.github.sudiptasn.streamshelf.ui.common.Button
import io.github.sudiptasn.streamshelf.ui.common.OutlinedButton
import io.github.sudiptasn.streamshelf.ui.common.StreamShelfMark
import io.github.sudiptasn.streamshelf.ui.common.Tag
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.common.formatBytes
import io.github.sudiptasn.streamshelf.ui.common.openOutside
import io.github.sudiptasn.streamshelf.ui.theme.Palette
import io.github.sudiptasn.streamshelf.ui.theme.royalGlass

/**
 * In-app StreamShelf update dialog styled natively with StreamShelf's `Palette` & `royalGlass`.
 * Supports opt-in "Install from this source", live download progress/speed/ETA/Cancel,
 * SHA-256 verification against GitHub release asset digests, installer handoff, Retry,
 * and browser fallback.
 */
@Composable
fun UpdateAvailableDialog(
    info: UpdateInfo,
    currentVersion: String,
    onDismiss: () -> Unit,
    onIgnore: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val platform = Platform.current
    val phase by UpdateState.phase.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var canInstall by remember { mutableStateOf(platform.hasInstallPermission()) }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canInstall = platform.hasInstallPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val busy = phase is AppUpdatePhase.Downloading || phase is AppUpdatePhase.Verifying
    val preview = info.notes
        .lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .take(14)
        .joinToString("\n")
        .take(1000)

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StreamShelfMark(size = 34.dp)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Update available", style = MaterialTheme.typography.titleMedium, color = Palette.Text)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Tag("v$currentVersion → ${info.tagName}", Palette.Amber)
                        if (info.apkSizeBytes > 0L) {
                            Text(formatBytes(info.apkSizeBytes), style = MaterialTheme.typography.labelSmall, color = Palette.TextFaint)
                        }
                    }
                }
            }
        },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (preview.isNotBlank()) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .royalGlass(RoundedCornerShape(14.dp))
                            .border(0.8.dp, Palette.CardRimBottom, RoundedCornerShape(14.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text("What's new", style = MaterialTheme.typography.labelSmall, color = Palette.Amber)
                        Spacer(Modifier.height(4.dp))
                        Text(preview, style = MaterialTheme.typography.bodySmall, color = Palette.TextDim)
                    }
                }

                when (val s = phase) {
                    AppUpdatePhase.Idle -> {
                        if (platform.canInstallUpdates && !canInstall && info.apkUrl != null) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Palette.SlateHigh.copy(alpha = 0.65f))
                                    .border(0.8.dp, Palette.CardRimTop, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    "To install updates directly inside StreamShelf, allow \"Install from this source\".",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Palette.TextDim,
                                )
                                OutlinedButton(onClick = { platform.openInstallPermissionSettings() }) {
                                    Text("Allow in-app installs")
                                }
                            }
                        }
                    }

                    is AppUpdatePhase.Downloading -> {
                        val frac = if (s.totalBytes > 0L) (s.downloadedBytes.toFloat() / s.totalBytes.toFloat()).coerceIn(0f, 1f) else null
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .royalGlass(RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (frac != null) {
                                LinearProgressIndicator(
                                    progress = { frac },
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(999.dp)),
                                    color = Palette.Amber,
                                    trackColor = Palette.SlateHigh,
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(999.dp)),
                                    color = Palette.Amber,
                                    trackColor = Palette.SlateHigh,
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                val sizeText = if (s.totalBytes > 0L) {
                                    "${formatBytes(s.downloadedBytes)} / ${formatBytes(s.totalBytes)}"
                                } else {
                                    formatBytes(s.downloadedBytes)
                                }
                                Text(sizeText, style = MaterialTheme.typography.labelSmall, color = Palette.TextDim)
                                val speedText = buildString {
                                    if (s.speedBytesPerSec > 0L) append("${formatBytes(s.speedBytesPerSec)}/s")
                                    if (s.speedBytesPerSec > 0L && s.totalBytes > s.downloadedBytes) {
                                        val etaSec = (s.totalBytes - s.downloadedBytes) / s.speedBytesPerSec
                                        append(" · ${etaSec}s left")
                                    }
                                }
                                Text(speedText, style = MaterialTheme.typography.labelSmall, color = Palette.TextFaint)
                            }
                        }
                    }

                    AppUpdatePhase.Verifying -> {
                        Column(
                            Modifier.fillMaxWidth().royalGlass(RoundedCornerShape(12.dp)).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(999.dp)),
                                color = Palette.Amber,
                                trackColor = Palette.SlateHigh,
                            )
                            Text("Verifying SHA-256 checksum...", style = MaterialTheme.typography.labelSmall, color = Palette.TextDim)
                        }
                    }

                    is AppUpdatePhase.Ready, is AppUpdatePhase.Installing -> {
                        val note = if (s is AppUpdatePhase.Installing) {
                            "Installer opened. Tap Install on the Android prompt to finish updating."
                        } else if (!canInstall) {
                            "Verified and ready. Allow \"Install from this source\" to launch the installer."
                        } else {
                            "Verified and ready to install."
                        }
                        Text(note, style = MaterialTheme.typography.bodySmall, color = Palette.Mint)
                    }

                    is AppUpdatePhase.Failed -> {
                        Text(s.message, style = MaterialTheme.typography.bodySmall, color = Palette.Rose)
                    }
                }

                if (!busy) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = onIgnore) {
                            Text("Don't show again", color = Palette.TextFaint)
                        }
                        TextButton(onClick = { uriHandler.openOutside(info.htmlUrl) }) {
                            Text("GitHub", color = Palette.TextDim)
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (busy) {
                TextButton(onClick = { UpdateState.cancelDownload() }) { Text("Cancel") }
            } else {
                TextButton(onClick = onDismiss) { Text("Later") }
            }
        },
        confirmButton = {
            when (val s = phase) {
                is AppUpdatePhase.Downloading, AppUpdatePhase.Verifying -> Unit
                is AppUpdatePhase.Ready -> {
                    Button(onClick = {
                        if (canInstall) UpdateState.installDownloaded(s.apkPath)
                        else platform.openInstallPermissionSettings()
                    }) { Text(if (canInstall) "Install now" else "Allow installs") }
                }
                is AppUpdatePhase.Installing -> {
                    OutlinedButton(onClick = { UpdateState.installDownloaded(s.apkPath) }) { Text("Reopen installer") }
                }
                is AppUpdatePhase.Failed -> {
                    Button(onClick = {
                        if (info.apkUrl != null && platform.canInstallUpdates) {
                            UpdateState.resetPhase()
                            UpdateState.startDownloadAndInstall(info)
                        } else {
                            uriHandler.openOutside(info.apkUrl ?: info.htmlUrl)
                        }
                    }) { Text(if (info.apkUrl != null && platform.canInstallUpdates) "Retry" else "Open browser") }
                }
                AppUpdatePhase.Idle -> {
                    Button(onClick = {
                        if (info.apkUrl != null && platform.canInstallUpdates) {
                            UpdateState.startDownloadAndInstall(info)
                        } else {
                            uriHandler.openOutside(info.apkUrl ?: info.htmlUrl)
                            onDismiss()
                        }
                    }) {
                        Text(
                            when {
                                info.apkUrl == null || !platform.canInstallUpdates -> "Download"
                                canInstall -> "Download & Install"
                                else -> "Download APK"
                            },
                        )
                    }
                }
            }
        },
    )
}
