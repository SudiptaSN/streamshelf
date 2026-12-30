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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import io.github.sudiptasn.streamshelf.bridge.CoreException
import io.github.sudiptasn.streamshelf.bridge.User
import io.github.sudiptasn.streamshelf.core.CoreProvider
import io.github.sudiptasn.streamshelf.core.StreamCore
import io.github.sudiptasn.streamshelf.core.userMessage
import io.github.sudiptasn.streamshelf.platform.IncognitoState
import io.github.sudiptasn.streamshelf.ui.AppViewModel
import io.github.sudiptasn.streamshelf.ui.common.AlertDialog
import io.github.sudiptasn.streamshelf.ui.common.ModalBottomSheet
import io.github.sudiptasn.streamshelf.ui.common.OutlinedButton
import io.github.sudiptasn.streamshelf.ui.common.SheetTop
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.common.TextScale
import io.github.sudiptasn.streamshelf.ui.common.markIn
import io.github.sudiptasn.streamshelf.ui.common.onTv
import io.github.sudiptasn.streamshelf.ui.common.shade
import io.github.sudiptasn.streamshelf.ui.common.sheetHandle
import io.github.sudiptasn.streamshelf.ui.icons.Add
import io.github.sudiptasn.streamshelf.ui.icons.Check
import io.github.sudiptasn.streamshelf.ui.icons.Icons
import io.github.sudiptasn.streamshelf.ui.icons.KeyboardArrowRight
import io.github.sudiptasn.streamshelf.ui.icons.Person
import io.github.sudiptasn.streamshelf.ui.icons.VisibilityOff
import io.github.sudiptasn.streamshelf.ui.theme.Overline
import io.github.sudiptasn.streamshelf.ui.theme.Palette
import kotlin.math.sign
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class AccountState(
    val busy: Boolean = false,
    val error: String? = null,
    /** "Sync now" succeeded since this was opened. */
    val synced: Boolean = false,
    /** Stremio's page is about to open. */
    val opening: Boolean = false,
    /** Waiting until the user has signed in on Stremio's page. */
    val page: BrowserPage? = null,
    /** What went wrong on the way through the browser. */
    val pageError: String? = null,
    /** Just signed in: the page that asked can go, once it is in front again ([AccountViewModel.left]). */
    val signedIn: User? = null,
)

/** Stremio's page in the browser: its address, and a short one to type on another device. */
class BrowserPage(val url: String, val short: String)

/** Signing in and out, and "Sync now": for the sign-in page, the account sheet and Settings. Who is signed in: [AppViewModel.user]. */
class AccountViewModel : ViewModel() {
    private val _state = MutableStateFlow(AccountState())
    val state: StateFlow<AccountState> = _state

    /** The password is not kept. */
    fun login(email: String, password: String) {
        if (email.isBlank() || password.isEmpty()) {
            _state.update { it.copy(error = "Enter your email and password", pageError = null) }
            return
        }
        run {
            val user = try {
                it.login(email.trim(), password)
            } catch (e: CoreException.Auth) {
                // Stremio's own words are "Wrong passphrase" or "User not found".
                throw CoreException.Auth("Wrong email or password")
            }
            _state.update { state -> state.copy(signedIn = user) }
        }
    }

    private var browsing: Job? = null

    /**
     * Signing in on Stremio's own page, also with Facebook or Apple; with [register], making an
     * account there first. [open] shows the page in the browser. The app asks Stremio until the
     * user is done, also while it is behind the browser; [stopBrowser] ends that.
     */
    fun loginInBrowser(register: Boolean, open: (String) -> Boolean) {
        if (_state.value.busy || browsing?.isActive == true) return
        _state.update { it.copy(opening = true, error = null, pageError = null) }
        browsing = viewModelScope.launch {
            try {
                val core = CoreProvider.await()
                val login = core.startBrowserLogin()
                val page = BrowserPage(if (register) login.registerPage else login.loginPage, "link.stremio.com/${login.code}")
                _state.update { it.copy(opening = false, page = page, pageError = if (open(page.url)) null else NO_BROWSER) }
                val user = core.finishBrowserLogin(login.code)
                // [page] stays: the way out is from the waiting, not over the choice.
                _state.update { it.copy(pageError = null, signedIn = user) }
            } catch (t: Throwable) {
                // (One that was ended says nothing any more: another may have begun.)
                currentCoroutineContext().ensureActive()
                val why = if (t is CoreException.Auth) "Stremio did not accept the sign-in." else t.userMessage()
                _state.update { it.copy(opening = false, page = null, pageError = why) }
            }
        }
    }

    /**
     * The same on a television, where the browser is the one of a phone: it reads the address off the screen. No
     * password is typed with a remote, and none is seen here. Another code replaces the one that is shown.
     */
    fun loginOnPhone(register: Boolean = false) {
        browsing?.cancel()
        browsing = null
        _state.update { it.copy(page = null) }
        loginInBrowser(register) { true }
    }

    fun openAgain(open: (String) -> Boolean) {
        val page = _state.value.page ?: return
        _state.update { it.copy(pageError = if (open(page.url)) null else NO_BROWSER) }
    }

    /** The user goes back to the choice. */
    fun stopBrowser() {
        browsing?.cancel()
        _state.update { it.copy(opening = false, page = null, pageError = null) }
    }

    /** The sign-in page has gone, or is about to. */
    fun left() = _state.update { it.copy(signedIn = null) }

    fun logout(onDone: () -> Unit = {}) = run {
        it.logout()
        onDone()
    }

    fun sync() = run {
        it.sync()
        _state.update { state -> state.copy(synced = true) }
    }

    /** The user is typing again: what was wrong with the last try is no longer said. */
    fun clearError() = _state.update { it.copy(error = null, pageError = null) }

    private fun run(block: suspend (StreamCore) -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null, pageError = null, synced = false) }
        viewModelScope.launch {
            try {
                block(CoreProvider.await())
                _state.update { it.copy(busy = false) }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                _state.update { it.copy(busy = false, error = t.userMessage()) }
            }
        }
    }
}

private const val NO_BROWSER = "No browser found."

/**
 * The account in the bar at the top: who is signed in (a circle with their picture or first
 * letter), or "Sign in" for a guest. A tap opens the account, or [onSignIn].
 */
@Composable
fun AccountButton(app: AppViewModel, onSignIn: () -> Unit) {
    val user by app.user.collectAsStateWithLifecycle()
    val known by app.userKnown.collectAsStateWithLifecycle()
    val profiles by app.profiles.state.collectAsStateWithLifecycle()
    val incognito by IncognitoState.enabled.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    val current = user
    val activeProfile = profiles.open
    when {
        // The first moment of the app: neither is said before it is known.
        !known -> Spacer(Modifier.size(48.dp))
        incognito -> {
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .clickable(interactionSource = null, indication = markIn(CircleShape), role = Role.Button, onClickLabel = "Incognito mode active") { open = true }
                    .semantics { contentDescription = "Incognito mode active" },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(Palette.SlateHigh).border(1.2.dp, Palette.Amber, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = Palette.Amber, modifier = Modifier.size(20.dp))
                }
            }
            if (open) {
                if (current != null) AccountSheet(app, current, onDismiss = { open = false })
                else IncognitoGuestSheet(onSignIn = { open = false; onSignIn() }, onDismiss = { open = false })
            }
        }
        current != null -> {
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .clickable(interactionSource = null, indication = markIn(CircleShape), role = Role.Button, onClickLabel = "Open your account") { open = true }
                    .semantics { contentDescription = "Signed in as ${current.email}" },
                contentAlignment = Alignment.Center,
            ) {
                if (activeProfile != null) {
                    ProfileFace(activeProfile.name, profilePictureOf(activeProfile), activeProfile.avatar ?: 0, 36.dp)
                } else {
                    Avatar(current, 36.dp)
                }
            }
            if (open) AccountSheet(app, current, onDismiss = { open = false })
        }
        else -> Box(
            Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(interactionSource = null, indication = markIn(CircleShape), role = Role.Button, onClick = onSignIn),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier.padding(horizontal = 4.dp).clip(CircleShape).background(Palette.Slate)
                    .border(1.dp, Palette.Outline, CircleShape).padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.Person, contentDescription = null, tint = Palette.Amber, modifier = Modifier.size(18.dp))
                TextScale { Text("Sign in", style = MaterialTheme.typography.labelLarge, color = Palette.Text, maxLines = 1, softWrap = false) }
            }
        }
    }
}

/** The account's picture, or the first letter of its address. Says nothing by itself. */
@Composable
fun Avatar(user: User, size: Dp) {
    Box(Modifier.size(size).clip(CircleShape).background(Palette.Amber).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, 1f)) {
            Text(initialOf(user.email), color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.46f).sp)
        }
        // Over the letter: it stays when there is no picture, or none can be loaded.
        val picture = user.avatar
        if (picture != null) AsyncImage(picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

internal fun initialOf(email: String): String = email.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?"

/** Who is signed in, what that does, "Sync now" and "Sign out". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSheet(app: AppViewModel, user: User, onDismiss: () -> Unit) {
    val profiles by app.profiles.state.collectAsStateWithLifecycle()
    val activeProfile = profiles.open
    LaunchedEffect(Unit) { app.profiles.refresh() }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetGesturesEnabled = !onTv,
        dragHandle = sheetHandle(),
        containerColor = Palette.Night,
    ) {
        SheetTop()
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (activeProfile != null) {
                    ProfileFace(activeProfile.name, profilePictureOf(activeProfile), activeProfile.avatar ?: 0, 52.dp)
                } else {
                    Avatar(user, 52.dp)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        activeProfile?.name ?: user.email,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (activeProfile != null) {
                        Text(user.email, style = MaterialTheme.typography.bodySmall, color = Palette.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (profiles.all.isNotEmpty() || profiles.mayEdit) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("PROFILES", style = Overline, color = Palette.Amber, modifier = Modifier.weight(1f))
                        if (profiles.several) {
                            TextButton(onClick = {
                                onDismiss()
                                app.profiles.asked.value = activeProfile?.id ?: profiles.all.firstOrNull()?.id
                            }) { Text("Switch all", color = Palette.Amber) }
                        }
                    }
                    profiles.all.forEachIndexed { idx, profile ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (profile.`open`) Palette.SlateHigh else Palette.Slate)
                                .border(0.75.dp, if (profile.`open`) Palette.Amber.copy(alpha = 0.7f) else Palette.Outline, RoundedCornerShape(14.dp))
                                .clickable(enabled = !profile.locked && profiles.opening == null) {
                                    if (!profile.`open`) {
                                        onDismiss()
                                        app.profiles.choose(profile) { app.say(it) }
                                    } else {
                                        IncognitoState.setEnabled(false)
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ProfileFace(profile.name, profilePictureOf(profile), profile.avatar ?: idx, 36.dp)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(profile.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val tags = buildList {
                                    if (profile.main) add("Main")
                                    if (profile.needsPin) add("PIN")
                                    if (profile.locked) add("Locked")
                                }
                                if (tags.isNotEmpty()) Text(tags.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = Palette.TextDim)
                            }
                            if (profile.`open`) Icon(Icons.Rounded.Check, contentDescription = "Active", tint = Palette.Amber, modifier = Modifier.size(18.dp))
                            if (profiles.mayEdit) {
                                TextButton(onClick = {
                                    onDismiss()
                                    app.profiles.edit(profile)
                                }) { Text("Edit", color = Palette.TextDim) }
                            }
                        }
                    }
                    if (profiles.mayEdit) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Palette.Slate)
                                .border(0.75.dp, Palette.Outline, RoundedCornerShape(14.dp))
                                .clickable {
                                    onDismiss()
                                    app.profiles.add { most -> app.say("Your account allows up to $most profiles.") }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = Palette.Amber, modifier = Modifier.size(20.dp))
                            Text("Add profile", style = MaterialTheme.typography.bodyMedium, color = Palette.Text, modifier = Modifier.weight(1f))
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Palette.TextDim, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            IncognitoToggleCard()
            AccountActions(app, user, onSignedOut = onDismiss)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IncognitoGuestSheet(onSignIn: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetGesturesEnabled = !onTv,
        dragHandle = sheetHandle(),
        containerColor = Palette.Night,
    ) {
        SheetTop()
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            IncognitoToggleCard()
            OutlinedButton(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) {
                Text("Sign in")
            }
        }
    }
}

@Composable
private fun IncognitoToggleCard() {
    val incognito by IncognitoState.enabled.collectAsStateWithLifecycle()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(if (incognito) Palette.SlateHigh else Palette.Slate)
            .border(0.75.dp, if (incognito) Palette.Amber.copy(alpha = 0.7f) else Palette.Outline, MaterialTheme.shapes.medium)
            .clickable { IncognitoState.toggle() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            Icons.Rounded.VisibilityOff,
            contentDescription = null,
            tint = if (incognito) Palette.Amber else Palette.TextDim,
            modifier = Modifier.size(22.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (incognito) "Anonymous browsing (On)" else "Anonymous browsing",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Palette.Text,
            )
            Text(
                "All addons stay active · pauses history, progress, watched marks & searches",
                style = MaterialTheme.typography.labelSmall,
                color = Palette.TextDim,
            )
        }
        Switch(
            checked = incognito,
            onCheckedChange = { IncognitoState.setEnabled(it) },
            colors = SwitchDefaults.colors(checkedThumbColor = Palette.Ink, checkedTrackColor = Palette.Amber),
        )
    }
}

/** "Sync now" and "Sign out" (which asks first), with what came of it. */
@Composable
private fun AccountActions(app: AppViewModel, user: User, onSignedOut: () -> Unit = {}, vm: AccountViewModel = viewModel(key = "account") { AccountViewModel() }) {
    val state by vm.state.collectAsStateWithLifecycle()
    // Asked first: it takes the account's addons and library off this device.
    var signingOut by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = { vm.sync() }, enabled = !state.busy, modifier = Modifier.weight(1f)) {
            if (state.busy) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("One moment")
            } else {
                Text("Sync now")
            }
        }
        TextButton(onClick = { signingOut = true }, enabled = !state.busy) { Text("Sign out", color = shade(Palette.Rose)) }
    }
    if (state.synced) Text("Up to date.", style = MaterialTheme.typography.bodySmall, color = Palette.Mint)
    state.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Rose) }

    if (signingOut) {
        AlertDialog(
            onDismissRequest = { signingOut = false },
            title = { Text("Sign out?") },
            text = {
                Text(
                    "Your downloads stay on this device.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    signingOut = false
                    vm.logout {
                        app.say("Signed out")
                        onSignedOut()
                    }
                }) { Text("Sign out", color = shade(Palette.Rose)) }
            },
            dismissButton = { TextButton(onClick = { signingOut = false }) { Text("Stay signed in", color = shade(Palette.TextDim)) } },
            containerColor = Palette.Slate,
        )
    }
}
