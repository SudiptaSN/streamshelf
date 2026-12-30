package io.github.sudiptasn.streamshelf.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.sudiptasn.streamshelf.core.CoreProvider
import io.github.sudiptasn.streamshelf.core.userMessage
import io.github.sudiptasn.streamshelf.platform.Platform
import io.github.sudiptasn.streamshelf.ui.AppViewModel
import io.github.sudiptasn.streamshelf.ui.common.AlertDialog
import io.github.sudiptasn.streamshelf.ui.common.Button
import io.github.sudiptasn.streamshelf.ui.common.OutlinedButton
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.common.shade
import io.github.sudiptasn.streamshelf.ui.theme.Palette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Interactive wizard that creates a brand-new AIOStreams configuration mimicking StreamShelf's clean
 * 1080p unified setup (no F1, no Sports, no Anime Kitsu, no Rwind).
 *
 * Prompts the user to create their own password, sends `POST /api/v1/user`, shows the generated
 * **UUID** clearly to save for future edits, and offers one-tap install into Stremio.
 * Also includes a **Copy Config JSON** button so the preset works even on instances that require
 * manual web import or login.
 */
@Composable
internal fun AioStreamsPresetDialog(
    app: AppViewModel,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var instanceInput by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var includeHttp by remember { mutableStateOf(true) }
    var includeFamily by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var installing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var created by remember { mutableStateOf<AioStreamsPreset.CreatedAccount?>(null) }

    AlertDialog(
        onDismissRequest = { if (!busy && !installing) onDismiss() },
        containerColor = Palette.DialogSurface,
        title = { Text(if (created == null) "AIOStreams Auto Preset" else "Save Your AIOStreams UUID") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val account = created
                if (account != null) {
                    Text(
                        "Your preset configuration was created! Save BOTH your UUID and password below — AIOStreams encrypts configs and cannot recover lost passwords.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.Amber,
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Palette.Night)
                            .border(0.8.dp, Palette.Amber.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("UUID (save this!)", style = MaterialTheme.typography.labelSmall, color = Palette.TextDim)
                        Text(
                            account.uuid,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = Palette.Text,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(account.uuid))
                                app.say("UUID copied")
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Copy UUID", maxLines = 1) }
                        if (account.manifestUrl != null) {
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(account.manifestUrl))
                                    app.say("Manifest URL copied")
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text("Copy URL", maxLines = 1) }
                        }
                    }
                    Text(
                        "Configure later at: ${account.configureUrl}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.TextFaint,
                    )
                    error?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Rose)
                    }
                    if (account.manifestUrl != null) {
                        Button(
                            enabled = !installing,
                            onClick = {
                                installing = true
                                error = null
                                scope.launch {
                                    try {
                                        CoreProvider.await().installAddon(account.manifestUrl)
                                        app.say("StreamShelf Unified preset installed in Stremio")
                                        onDismiss()
                                    } catch (t: Throwable) {
                                        if (t is CancellationException) throw t
                                        error = t.userMessage()
                                    } finally {
                                        installing = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (installing) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(8.dp))
                                Text("Installing…")
                            } else {
                                Text("Install in Stremio")
                            }
                        }
                    }
                } else {
                    Text(
                        "Creates a clean 1080p English/Original AIOStreams config (TorrentsDB, Meteor, STorz, MediaFusion, TMDB, Streaming Catalogs, OpenSubtitles V3+). No F1, Sports, Anime Kitsu, or Rwind.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.TextDim,
                    )
                    OutlinedTextField(
                        value = instanceInput,
                        onValueChange = { instanceInput = it; error = null },
                        label = { Text("AIOStreams Instance URL") },
                        placeholder = { Text("https://your-instance.example") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Tip: use a P2P-enabled community AIOStreams instance (commercial instances like ElfHosted disable P2P/HTTP).",
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.TextFaint,
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it; error = null },
                        label = { Text("Create config password") },
                        placeholder = { Text("At least 6 characters") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it; error = null },
                        label = { Text("Confirm password") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { includeHttp = !includeHttp }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Include HTTP fallback (HdHub)", style = MaterialTheme.typography.bodySmall, color = Palette.Text, modifier = Modifier.weight(1f))
                        Switch(
                            checked = includeHttp,
                            onCheckedChange = { includeHttp = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = Palette.Ink, checkedTrackColor = Palette.Amber),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { includeFamily = !includeFamily }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Include Family variant (Hindi/Bengali)", style = MaterialTheme.typography.bodySmall, color = Palette.Text, modifier = Modifier.weight(1f))
                        Switch(
                            checked = includeFamily,
                            onCheckedChange = { includeFamily = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = Palette.Ink, checkedTrackColor = Palette.Amber),
                        )
                    }
                    Text(
                        "You will be shown your generated UUID right after creation — save it with your password so you can edit your config in AIOStreams later.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.TextFaint,
                    )
                    OutlinedButton(
                        onClick = {
                            val json = AioStreamsPreset.buildConfigJson(includeHttp, includeFamily)
                            clipboard.setText(AnnotatedString(json))
                            app.say("Preset JSON copied — import it in any AIOStreams configure page")
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Copy preset JSON (manual import)") }
                    error?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Rose)
                    }
                }
            }
        },
        dismissButton = {
            if (!busy && !installing) {
                TextButton(onClick = onDismiss) {
                    Text(if (created == null) "Cancel" else "Done", color = shade(Palette.TextDim))
                }
            }
        },
        confirmButton = {
            if (created == null) {
                Button(
                    enabled = !busy,
                    onClick = {
                        val base = AioStreamsPreset.normalizeInstanceUrl(instanceInput)
                        when {
                            base == null -> error = "Enter a valid http(s) AIOStreams instance URL."
                            password.length < 6 -> error = "Choose a password with at least 6 characters."
                            password != confirmPassword -> error = "Passwords do not match."
                            else -> {
                                busy = true
                                error = null
                                scope.launch {
                                    val body = AioStreamsPreset.buildCreateUserRequestBody(password, includeHttp, includeFamily)
                                    val resp = Platform.current.postJson("$base/api/v1/user", body, timeoutMs = 20_000)
                                    busy = false
                                    if (resp == null) {
                                        error = "Could not reach $base. Check the URL or use Copy preset JSON."
                                        return@launch
                                    }
                                    val (code, text) = resp
                                    if (code in 200..299) {
                                        val parsed = AioStreamsPreset.parseCreateUserResponse(base, text)
                                        if (parsed != null) {
                                            created = parsed
                                        } else {
                                            error = "Created response missing UUID. You can also import the preset JSON manually."
                                        }
                                    } else {
                                        error = "${AioStreamsPreset.parseErrorMessage(text, code)}. You can copy the preset JSON and import it manually."
                                    }
                                }
                            }
                        }
                    },
                ) {
                    if (busy) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Creating…")
                    } else {
                        Text("Create preset")
                    }
                }
            }
        },
    )
}
