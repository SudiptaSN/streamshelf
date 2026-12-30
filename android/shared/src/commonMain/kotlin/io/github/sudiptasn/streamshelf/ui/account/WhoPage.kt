package io.github.sudiptasn.streamshelf.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.sudiptasn.streamshelf.bridge.Profile
import io.github.sudiptasn.streamshelf.platform.IncognitoState
import io.github.sudiptasn.streamshelf.ui.AppViewModel
import io.github.sudiptasn.streamshelf.ui.common.AlertDialog
import io.github.sudiptasn.streamshelf.ui.common.IconButton
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.common.shade
import io.github.sudiptasn.streamshelf.ui.icons.ArrowBack
import io.github.sudiptasn.streamshelf.ui.icons.Icons
import io.github.sudiptasn.streamshelf.ui.icons.VisibilityOff
import io.github.sudiptasn.streamshelf.ui.theme.Palette
import io.github.sudiptasn.streamshelf.ui.theme.royalCard

/**
 * Full-screen profile switcher & PIN prompt.
 * When [onBack] is `null`, the app launched into a PIN-protected profile and keeps everything hidden
 * until unlocked, switched to another profile, or signed out.
 */
@Composable
internal fun WhoPage(app: AppViewModel, first: String?, onBack: (() -> Unit)?) {
    val profiles by app.profiles.state.collectAsStateWithLifecycle()
    val incognito by IncognitoState.enabled.collectAsStateWithLifecycle()
    var chosenId by rememberSaveable { mutableStateOf(first) }
    var pin by rememberSaveable(chosenId) { mutableStateOf("") }
    var signingOut by remember { mutableStateOf(false) }
    val accountVm: AccountViewModel = viewModel(key = "account") { AccountViewModel() }
    val accountState by accountVm.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { app.profiles.clearProblem() }
    LaunchedEffect(profiles.wrongPins) { if (profiles.wrongPins > 0) pin = "" }

    val selected = profiles.all.firstOrNull { it.id == chosenId } ?: profiles.open

    Box(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding(),
    ) {
        Column(
            Modifier
                .align(Alignment.Center)
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 64.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                if (onBack == null) "Enter profile PIN" else "Who's watching?",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = Palette.Text,
            )
            Text(
                if (onBack == null) "Unlock your profile or switch to another one." else "Switch profiles or browse privately as a guest.",
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.TextDim,
            )
            Spacer(Modifier.height(6.dp))

            profiles.all.forEachIndexed { idx, profile ->
                val isSelected = profile.id == selected?.id
                val busy = profiles.opening == profile.id
                ProfilePickerRow(
                    profile = profile,
                    colorIndex = profile.avatar ?: idx,
                    selected = isSelected,
                    busy = busy,
                    onClick = {
                        chosenId = profile.id
                        app.profiles.clearProblem()
                        if (profile.locked) return@ProfilePickerRow
                        if (profile.`open` && onBack != null) {
                            IncognitoState.setEnabled(false)
                            onBack()
                        } else if (!profile.needsPin) {
                            app.profiles.open(profile.id)
                        }
                    },
                )
                if (isSelected && profile.needsPin && !profile.locked) {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { raw ->
                            val digits = raw.filter { it in '0'..'9' }.take(PIN_LENGTH)
                            pin = digits
                            if (digits.length == PIN_LENGTH) app.profiles.open(profile.id, digits)
                        },
                        label = { Text("4-digit PIN") },
                        singleLine = true,
                        enabled = !busy,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    )
                }
                if (isSelected && profiles.problem != null) {
                    Text(
                        profiles.problem.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.Rose,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }

            if (onBack != null) {
                Spacer(Modifier.height(4.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .royalCard(RoundedCornerShape(18.dp))
                        .then(if (incognito) Modifier.border(1.2.dp, Palette.Amber, RoundedCornerShape(18.dp)) else Modifier)
                        .clickable {
                            IncognitoState.toggle()
                            onBack()
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).background(Palette.SlateHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = Palette.Amber, modifier = Modifier.size(22.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            if (incognito) "Guest / Private (On — tap to exit)" else "Guest / Private",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Palette.Text,
                        )
                        Text(
                            "All addons active · pauses history, progress & searches",
                            style = MaterialTheme.typography.labelSmall,
                            color = Palette.TextDim,
                        )
                    }
                }
            }
        }

        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = 8.dp),
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Palette.Text)
            }
        } else {
            TextButton(
                onClick = { signingOut = true },
                enabled = !accountState.busy,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
            ) {
                Text("Sign out", color = shade(Palette.Rose))
            }
        }
    }

    if (signingOut) {
        AlertDialog(
            onDismissRequest = { signingOut = false },
            title = { Text("Sign out?") },
            text = { Text("Your downloads stay on this device.") },
            confirmButton = {
                TextButton(onClick = {
                    signingOut = false
                    accountVm.logout { app.say("Signed out") }
                }) { Text("Sign out", color = shade(Palette.Rose)) }
            },
            dismissButton = {
                TextButton(onClick = { signingOut = false }) { Text("Cancel", color = shade(Palette.TextDim)) }
            },
            containerColor = Palette.Slate,
        )
    }
}

@Composable
private fun ProfilePickerRow(
    profile: Profile,
    colorIndex: Int,
    selected: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (profile.locked) 0.55f else 1f)
            .royalCard(RoundedCornerShape(18.dp))
            .then(if (selected) Modifier.border(1.4.dp, Palette.Amber, RoundedCornerShape(18.dp)) else Modifier)
            .clickable(enabled = !busy && !profile.locked, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ProfileFace(profile.name, profilePictureOf(profile), colorIndex, 48.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                profile.name,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Palette.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val tags = buildList {
                if (profile.main) add("Main")
                if (profile.`open`) add("Active")
                if (profile.needsPin) add("PIN")
                if (profile.locked) add("Locked")
            }
            if (tags.isNotEmpty()) {
                Text(tags.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = Palette.TextDim)
            }
        }
        if (busy) CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp), color = Palette.Amber)
    }
}
