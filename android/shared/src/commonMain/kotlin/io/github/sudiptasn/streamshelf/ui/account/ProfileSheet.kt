package io.github.sudiptasn.streamshelf.ui.account

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.sudiptasn.streamshelf.bridge.Profile
import io.github.sudiptasn.streamshelf.bridge.ProfileDraft
import io.github.sudiptasn.streamshelf.ui.AppViewModel
import io.github.sudiptasn.streamshelf.ui.common.AlertDialog
import io.github.sudiptasn.streamshelf.ui.common.Button
import io.github.sudiptasn.streamshelf.ui.common.ModalBottomSheet
import io.github.sudiptasn.streamshelf.ui.common.SheetTop
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.common.onTv
import io.github.sudiptasn.streamshelf.ui.common.shade
import io.github.sudiptasn.streamshelf.ui.common.sheetHandle
import io.github.sudiptasn.streamshelf.ui.theme.Palette

private const val MAX_PROFILE_NAME = 40

/** Modal sheet for creating, editing, PIN-protecting, or deleting a Stremio profile. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ProfileSheet(app: AppViewModel, profile: Profile?, onClose: () -> Unit) {
    val state by app.profiles.state.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf(profile?.name.orEmpty()) }
    var avatar by rememberSaveable {
        mutableStateOf(profile?.avatar ?: (state.all.size.coerceAtLeast(1) % 12))
    }
    var hasPin by rememberSaveable { mutableStateOf(profile?.needsPin == true) }
    var changingPin by rememberSaveable { mutableStateOf(profile?.needsPin != true) }
    var pin by rememberSaveable { mutableStateOf("") }
    var managesAddons by rememberSaveable { mutableStateOf(profile?.managesAddons ?: true) }
    var copyAddons by rememberSaveable { mutableStateOf(true) }
    var confirmDelete by remember { mutableStateOf(false) }

    val typingPin = hasPin && changingPin
    val ready = name.trim().isNotEmpty() && (!typingPin || pin.length == PIN_LENGTH)
    val save = {
        app.profiles.save(
            id = profile?.id,
            draft = ProfileDraft(
                name = name.trim(),
                avatar = avatar,
                pin = when {
                    !hasPin -> ""
                    changingPin -> pin
                    else -> null
                },
                managesAddons = if (profile?.main == true) true else managesAddons,
                copyAddons = copyAddons,
            ),
        )
    }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetGesturesEnabled = !onTv,
        dragHandle = sheetHandle(),
        containerColor = Palette.Night,
    ) {
        SheetTop()
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                if (profile == null) "New profile" else "Edit profile",
                style = MaterialTheme.typography.titleLarge,
                color = Palette.Text,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                ProfileFace(name, profile?.let(::profilePictureOf), avatar, 60.dp)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(MAX_PROFILE_NAME) },
                    label = { Text("Name") },
                    singleLine = true,
                    enabled = !state.saving,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    modifier = Modifier.weight(1f),
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ProfileAvatarIndices.forEach { n ->
                    ProfileFace(
                        name = name.ifBlank { (n + 1).toString() },
                        picture = null,
                        colorIndex = n,
                        size = 40.dp,
                        modifier = Modifier
                            .semantics {
                                contentDescription = "Color ${n + 1}"
                                selected = n == avatar
                            }
                            .border(2.dp, if (n == avatar) Palette.Amber else Color.Transparent, CircleShape)
                            .padding(3.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !state.saving, role = Role.RadioButton) { avatar = n },
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ProfileToggle("Require 4-digit PIN", hasPin, !state.saving) {
                    hasPin = it
                    if (it && profile?.needsPin != true) changingPin = true
                }
                if (typingPin) {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { typed -> pin = typed.filter { it in '0'..'9' }.take(PIN_LENGTH) },
                        label = { Text("4-digit PIN") },
                        singleLine = true,
                        enabled = !state.saving,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (hasPin) {
                    TextButton(onClick = { changingPin = true }) {
                        Text("Change PIN", color = Palette.Amber)
                    }
                }
                if (profile?.main != true) {
                    ProfileToggle("Can manage addons", managesAddons, !state.saving) { managesAddons = it }
                }
                if (profile == null) {
                    ProfileToggle("Copy addons from main profile", copyAddons, !state.saving) { copyAddons = it }
                }
            }
            state.problem?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.Rose,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Button(
                onClick = save,
                enabled = ready && !state.saving,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (state.saving) CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                else Text(if (profile == null) "Add profile" else "Save")
            }
            if (profile?.main == false) {
                TextButton(
                    onClick = { confirmDelete = true },
                    enabled = !state.saving,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Delete profile", color = shade(Palette.Rose))
                }
            }
        }
    }

    if (confirmDelete && profile != null) {
        val mainName = state.all.firstOrNull { it.main }?.name ?: "the main profile"
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${profile.name}?") },
            text = { Text("Its library and addons are removed across all devices. Its downloads move to $mainName.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    app.profiles.delete(profile.id)
                }) { Text("Delete", color = shade(Palette.Rose)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Keep", color = shade(Palette.TextDim)) }
            },
            containerColor = Palette.Slate,
        )
    }
}

@Composable
private fun ProfileToggle(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Palette.Text, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Palette.Ink, checkedTrackColor = Palette.Amber),
        )
    }
}
