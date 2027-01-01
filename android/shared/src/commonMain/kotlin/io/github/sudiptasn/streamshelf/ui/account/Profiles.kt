package io.github.sudiptasn.streamshelf.ui.account

import io.github.sudiptasn.streamshelf.bridge.CoreException
import io.github.sudiptasn.streamshelf.bridge.Profile
import io.github.sudiptasn.streamshelf.bridge.ProfileDraft
import io.github.sudiptasn.streamshelf.core.CoreProvider
import io.github.sudiptasn.streamshelf.core.StreamCore
import io.github.sudiptasn.streamshelf.core.ioDispatcher
import io.github.sudiptasn.streamshelf.core.userMessage
import io.github.sudiptasn.streamshelf.platform.IncognitoState
import io.github.sudiptasn.streamshelf.platform.KeyValueStore
import io.github.sudiptasn.streamshelf.platform.Platform
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Stremio profile PIN length. */
internal const val PIN_LENGTH = 4

/** Active edit session for [profile] (`null` = create new profile). */
class ProfileEdit(val profile: Profile?)

data class ProfilesState(
    /** All profiles of the signed-in account, main first. */
    val all: List<Profile> = emptyList(),
    /** Profile currently being switched into. */
    val opening: String? = null,
    /** Last switch or edit error message. */
    val problem: String? = null,
    /** Monotonic counter bumped on wrong PIN attempts so the PIN input clears cleanly. */
    val wrongPins: Int = 0,
    /** True while saving or deleting a profile on Stremio. */
    val saving: Boolean = false,
) {
    val open: Profile? get() = all.firstOrNull { it.`open` }
    val several: Boolean get() = all.size > 1
    /** Only the main profile can create, edit, or delete profiles. */
    val mayEdit: Boolean get() = all.isEmpty() || open?.main == true
}

/**
 * Coordinates Stremio account profiles, cold-launch PIN locking, and switching.
 * Scoped to the app view model so a switch never cancels halfway when a sheet closes.
 */
class Profiles(private val scope: CoroutineScope, private val prefs: KeyValueStore) {
    private val _state = MutableStateFlow(ProfilesState())
    val state: StateFlow<ProfilesState> = _state

    /** True on cold start when the active profile requires its PIN before showing data. */
    private val _locked = MutableStateFlow(prefs.getBoolean(HAS_PIN, false))
    val locked: StateFlow<Boolean> = _locked

    /** Triggers navigation to the full-screen profile picker / PIN prompt for this profile ID. */
    val asked = MutableStateFlow<String?>(null)

    /** Currently open profile editor sheet, if any. */
    val edited = MutableStateFlow<ProfileEdit?>(null)

    suspend fun read(core: StreamCore) {
        val (all, locked) = withContext(ioDispatcher) { core.profiles() to (core.pinNeeded() != null) }
        _state.update { it.copy(all = all) }
        _locked.value = locked
        val hasPin = all.any { it.`open` && it.needsPin }
        if (prefs.getBoolean(HAS_PIN, false) != hasPin) prefs.putBoolean(HAS_PIN, hasPin)
    }

    fun unknown() {
        _locked.value = false
    }

    /** Silently refreshes the profile list from Stremio (ignoring offline network errors). */
    fun refresh(ask: suspend () -> Unit = { CoreProvider.await().refreshProfiles() }) {
        scope.launch {
            try {
                ask()
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                if (t !is CoreException.Network) _state.update { it.copy(problem = t.userMessage()) }
            }
        }
    }

    /** Handles tapping a profile row: opens directly or requests its PIN on [WhoPage]. */
    fun choose(profile: Profile, onProblem: (String) -> Unit = {}) {
        if (profile.`open`) {
            IncognitoState.setEnabled(false)
            return
        }
        if (profile.needsPin && !profile.locked) {
            asked.value = profile.id
        } else {
            open(profile.id, onProblem = onProblem)
        }
    }

    fun open(id: String, pin: String? = null, onProblem: (String) -> Unit = {}) {
        if (_state.value.opening != null) return
        _state.update { it.copy(opening = id, problem = null) }
        scope.launch {
            try {
                Platform.current.listening?.stop()
                CoreProvider.await().switchProfile(id, pin)
                io.github.sudiptasn.streamshelf.ui.detail.TitleCache.clear()
                IncognitoState.setEnabled(false)
                _state.update { it.copy(opening = null) }
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        opening = null,
                        problem = if (t is CancellationException) null else t.userMessage(),
                        wrongPins = it.wrongPins + if (t is CoreException.WrongPin && pin != null) 1 else 0,
                    )
                }
                if (t is CancellationException) throw t
                onProblem(t.userMessage())
            }
        }
    }

    fun add(onFull: (Int) -> Unit) {
        scope.launch {
            val most = withContext(ioDispatcher) { CoreProvider.await().profileLimit() }.toInt()
            if (most > 1 && _state.value.all.size >= most) onFull(most) else edit(null)
        }
    }

    fun edit(profile: Profile?) {
        clearProblem()
        edited.value = ProfileEdit(profile)
    }

    fun save(id: String?, draft: ProfileDraft) = change { it.saveProfile(id, draft) }

    fun delete(id: String) = change { it.deleteProfile(id) }

    private fun change(work: suspend (StreamCore) -> Unit) {
        if (_state.value.saving) return
        _state.update { it.copy(saving = true, problem = null) }
        scope.launch {
            try {
                work(CoreProvider.await())
                _state.update { it.copy(saving = false) }
                edited.value = null
            } catch (t: Throwable) {
                _state.update { it.copy(saving = false, problem = if (t is CancellationException) null else t.userMessage()) }
                if (t is CancellationException) throw t
            }
        }
    }

    fun clearProblem() = _state.update { it.copy(problem = null) }

    private companion object {
        const val HAS_PIN = "profile_has_pin"
    }
}
