package io.github.sudiptasn.streamshelf.ui.downloads

import io.github.sudiptasn.streamshelf.platform.KeyValueStore
import io.github.sudiptasn.streamshelf.platform.Platform
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Instant

/**
 * Pure ring-buffer store for download diagnostic events (no URLs, tokens, or secrets).
 * Persisted lightly so users can copy recent failures/stalls/system stops from Settings.
 */
class DownloadLogBuffer(
    private val maxEntries: Int = MAX_ENTRIES,
) {
    private val entries = ArrayDeque<String>()

    fun load(raw: String?) {
        entries.clear()
        if (raw.isNullOrBlank()) return
        raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
            .takeLast(maxEntries)
            .forEach { entries.addLast(it) }
    }

    fun add(timestampIso: String, tag: String, message: String) {
        val cleanTag = tag.trim().uppercase().take(10).ifEmpty { "INFO" }
        val cleanMsg = sanitize(message)
        if (cleanMsg.isEmpty()) return
        entries.addLast("$timestampIso [$cleanTag] $cleanMsg")
        while (entries.size > maxEntries) entries.removeFirst()
    }

    fun size(): Int = entries.size

    fun export(): String = entries.joinToString("\n")

    fun lines(): List<String> = entries.toList()

    fun clear() {
        entries.clear()
    }

    companion object {
        const val MAX_ENTRIES = 150
        private val URL_REGEX = Regex("""https?://\S+|magnet:\?\S+""", RegexOption.IGNORE_CASE)

        /** Strips URLs/magnet links so copied logs never leak tokens or private addon keys. */
        internal fun sanitize(raw: String): String =
            raw.replace('\n', ' ')
                .replace('\r', ' ')
                .replace(URL_REGEX, "[link]")
                .replace(Regex("""\s+"""), " ")
                .trim()
                .take(220)
    }
}

/** App-wide download diagnostic log accessible from core UI and Android background work. */
object DownloadLog {
    private const val STORE_NAME = "download_log"
    private const val KEY_LINES = "lines"

    private val lock = SynchronizedObject()
    private val buffer = DownloadLogBuffer()
    private var loaded = false

    private val _count = MutableStateFlow(0)
    val count: StateFlow<Int> = _count.asStateFlow()

    private fun store(): KeyValueStore? = runCatching { Platform.current.settings(STORE_NAME) }.getOrNull()

    private fun ensureLoadedLocked() {
        if (loaded) return
        loaded = true
        buffer.load(store()?.getString(KEY_LINES))
        _count.value = buffer.size()
    }

    fun ensureLoaded() = synchronized(lock) { ensureLoadedLocked() }

    fun record(tag: String, message: String) {
        val ts = runCatching {
            Instant.fromEpochMilliseconds(Platform.current.nowMillis()).toString().take(19).replace('T', ' ')
        }.getOrDefault("0000-00-00 00:00:00")
        val snapshot = synchronized(lock) {
            ensureLoadedLocked()
            buffer.add(ts, tag, message)
            _count.value = buffer.size()
            buffer.export()
        }
        runCatching { store()?.putString(KEY_LINES, snapshot) }
    }

    fun exportText(): String = synchronized(lock) {
        ensureLoadedLocked()
        if (buffer.size() == 0) "" else buffer.export()
    }

    fun entries(): List<String> = synchronized(lock) {
        ensureLoadedLocked()
        buffer.lines()
    }

    fun clear() {
        synchronized(lock) {
            ensureLoadedLocked()
            buffer.clear()
            _count.value = 0
        }
        runCatching { store()?.putString(KEY_LINES, null) }
    }
}
