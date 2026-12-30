package io.github.sudiptasn.streamshelf.platform

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Reddit-style Incognito / Anonymous Browsing mode.
 *
 * Keeps all addons, search, metadata, and playback fully functional while skipping
 * tracking writes (playback progress, watched marks, remembered streams, new-episode
 * seen markers, and recent search history).
 */
object IncognitoState {
    private const val STORE_NAME = "privacy"
    private const val KEY_ENABLED = "incognito_enabled"

    @kotlin.concurrent.Volatile
    private var loaded = false

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        val saved = runCatching { Platform.current.settings(STORE_NAME).getBoolean(KEY_ENABLED, false) }.getOrDefault(false)
        _enabled.value = saved
    }

    fun reload() {
        loaded = false
        ensureLoaded()
    }

    fun isEnabled(): Boolean {
        ensureLoaded()
        return _enabled.value
    }

    fun setEnabled(value: Boolean) {
        loaded = true
        _enabled.value = value
        runCatching { Platform.current.settings(STORE_NAME).putBoolean(KEY_ENABLED, value) }
    }

    fun toggle() = setEnabled(!isEnabled())
}
