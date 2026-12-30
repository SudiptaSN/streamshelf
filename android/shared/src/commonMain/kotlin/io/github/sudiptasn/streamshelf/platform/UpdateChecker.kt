package io.github.sudiptasn.streamshelf.platform

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Checks GitHub Releases for newer StreamShelf versions, manages update preferences
 * (`check_on_launch` and `ignored_version`), and coordinates optional in-app APK
 * download, SHA-256 verification, and package-installer handoff.
 */
data class UpdateInfo(
    val tagName: String,
    val version: String,
    val title: String,
    val notes: String,
    val htmlUrl: String,
    val apkUrl: String? = null,
    val apkName: String? = null,
    val apkSizeBytes: Long = 0L,
    val apkSha256: String? = null,
)

data class UpdatePrefs(
    val checkOnLaunch: Boolean = true,
    val ignoredVersion: String = "",
)

sealed interface AppUpdatePhase {
    data object Idle : AppUpdatePhase
    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long,
    ) : AppUpdatePhase
    data object Verifying : AppUpdatePhase
    data class Ready(val apkPath: String) : AppUpdatePhase
    data class Installing(val apkPath: String) : AppUpdatePhase
    data class Failed(val message: String) : AppUpdatePhase
}

object UpdateChecker {
    const val RELEASES_API_URL = "https://api.github.com/repos/SudiptaSN/streamshelf/releases/latest"
    const val RELEASES_PAGE_URL = "https://github.com/SudiptaSN/streamshelf/releases"

    /** Splits a version/tag like `"v1.2.3-plus"` into `[1, 2, 3]`. */
    fun parseVersionParts(raw: String): List<Int> {
        val core = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
            .trim()
        if (core.isEmpty()) return emptyList()
        return core.split('.').mapNotNull { it.trim().toIntOrNull() }
    }

    /** Returns `true` when [latestRaw] is strictly newer than [currentRaw]. */
    fun isNewerVersion(latestRaw: String, currentRaw: String): Boolean {
        val a = parseVersionParts(latestRaw)
        val b = parseVersionParts(currentRaw)
        if (a.isEmpty() || b.isEmpty()) return false
        val len = maxOf(a.size, b.size)
        for (i in 0 until len) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av > bv
        }
        return false
    }

    /** Parses a GitHub `/releases/latest` JSON payload; returns `null` for drafts/prereleases or invalid data. */
    fun parseLatestReleaseJson(json: String): UpdateInfo? {
        val root = runCatching { MiniJson.parse(json) as? Map<*, *> }.getOrNull() ?: return null
        if (root["draft"] == true || root["prerelease"] == true) return null
        val tagName = (root["tag_name"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val version = tagName.removePrefix("v").removePrefix("V").substringBefore('-').trim()
        if (parseVersionParts(version).isEmpty()) return null
        val htmlUrl = (root["html_url"] as? String)?.trim()
            ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
            ?: RELEASES_PAGE_URL
        val title = (root["name"] as? String)?.trim().orEmpty().ifBlank { "StreamShelf $tagName" }
        val notes = (root["body"] as? String)?.trim().orEmpty()
        val assets = (root["assets"] as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }
        val apkAssets = assets.filter { (it["name"] as? String).orEmpty().endsWith(".apk", ignoreCase = true) }
        val pickedApk = apkAssets.firstOrNull { (it["name"] as? String).orEmpty().contains("arm64-v8a", ignoreCase = true) }
            ?: apkAssets.firstOrNull()
        val apkUrl = (pickedApk?.get("browser_download_url") as? String)?.trim()
            ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
        val apkName = (pickedApk?.get("name") as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val apkSizeBytes = (pickedApk?.get("size") as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
        val rawDigest = (pickedApk?.get("digest") as? String)?.trim()
        val apkSha256 = rawDigest?.removePrefix("sha256:")?.removePrefix("SHA256:")
            ?.lowercase()
            ?.takeIf { it.length == 64 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }

        return UpdateInfo(
            tagName = tagName,
            version = version,
            title = title,
            notes = notes,
            htmlUrl = htmlUrl,
            apkUrl = apkUrl,
            apkName = apkName,
            apkSizeBytes = apkSizeBytes,
            apkSha256 = apkSha256,
        )
    }

    internal fun shouldShowPrompt(
        info: UpdateInfo,
        currentVersion: String,
        ignoredVersion: String,
        manual: Boolean,
    ): Boolean {
        if (!isNewerVersion(info.version, currentVersion)) return false
        if (manual) return true
        return ignoredVersion.isBlank() ||
            (!ignoredVersion.equals(info.tagName, ignoreCase = true) &&
                !ignoredVersion.equals(info.version, ignoreCase = true))
    }

    /** Tiny RFC-8259 JSON parser for GitHub API responses (zero extra dependencies). */
    internal object MiniJson {
        fun parse(src: String): Any? = Parser(src).parseRoot()

        private class Parser(private val src: String) {
            private var pos = 0

            fun parseRoot(): Any? {
                if (src.isNotEmpty() && src[0] == '\uFEFF') pos = 1
                skipWs()
                val v = parseValue(0)
                skipWs()
                return v
            }

            private fun parseValue(depth: Int): Any? {
                require(depth <= 24) { "JSON too deep" }
                skipWs()
                require(pos < src.length) { "Unexpected EOF" }
                return when (src[pos]) {
                    '{' -> parseObject(depth + 1)
                    '[' -> parseArray(depth + 1)
                    '"' -> parseString()
                    't' -> literal("true", true)
                    'f' -> literal("false", false)
                    'n' -> literal("null", null)
                    '-', in '0'..'9' -> parseNumber()
                    else -> error("Unexpected char")
                }
            }

            private fun parseObject(depth: Int): Map<String, Any?> {
                pos++
                skipWs()
                val map = LinkedHashMap<String, Any?>()
                if (pos < src.length && src[pos] == '}') { pos++; return map }
                while (true) {
                    skipWs()
                    val key = parseString()
                    skipWs()
                    require(pos < src.length && src[pos] == ':')
                    pos++
                    map[key] = parseValue(depth)
                    skipWs()
                    require(pos < src.length)
                    when (src[pos++]) {
                        ',' -> continue
                        '}' -> return map
                        else -> error("Expected , or }")
                    }
                }
            }

            private fun parseArray(depth: Int): List<Any?> {
                pos++
                skipWs()
                val list = ArrayList<Any?>()
                if (pos < src.length && src[pos] == ']') { pos++; return list }
                while (true) {
                    list += parseValue(depth)
                    skipWs()
                    require(pos < src.length)
                    when (src[pos++]) {
                        ',' -> continue
                        ']' -> return list
                        else -> error("Expected , or ]")
                    }
                }
            }

            private fun parseString(): String {
                require(pos < src.length && src[pos] == '"')
                pos++
                val sb = StringBuilder()
                while (pos < src.length) {
                    val ch = src[pos++]
                    when (ch) {
                        '"' -> return sb.toString()
                        '\\' -> {
                            require(pos < src.length)
                            when (val e = src[pos++]) {
                                '"' -> sb.append('"')
                                '\\' -> sb.append('\\')
                                '/' -> sb.append('/')
                                'b' -> sb.append('\b')
                                'f' -> sb.append('\u000C')
                                'n' -> sb.append('\n')
                                'r' -> sb.append('\r')
                                't' -> sb.append('\t')
                                'u' -> {
                                    require(pos + 4 <= src.length)
                                    val code = src.substring(pos, pos + 4).toInt(16)
                                    pos += 4
                                    sb.append(code.toChar())
                                }
                                else -> sb.append(e)
                            }
                        }
                        else -> sb.append(ch)
                    }
                }
                error("Unterminated string")
            }

            private fun parseNumber(): Number {
                val start = pos
                if (src[pos] == '-') pos++
                while (pos < src.length && src[pos] in '0'..'9') pos++
                var isFloat = false
                if (pos < src.length && src[pos] == '.') {
                    isFloat = true
                    pos++
                    while (pos < src.length && src[pos] in '0'..'9') pos++
                }
                if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                    isFloat = true
                    pos++
                    if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
                    while (pos < src.length && src[pos] in '0'..'9') pos++
                }
                val token = src.substring(start, pos)
                return if (isFloat) token.toDouble() else token.toLong()
            }

            private fun literal(text: String, value: Any?): Any? {
                require(src.startsWith(text, pos))
                pos += text.length
                return value
            }

            private fun skipWs() {
                while (pos < src.length && (src[pos] == ' ' || src[pos] == '\t' || src[pos] == '\r' || src[pos] == '\n')) pos++
            }
        }
    }
}

/** Reactive in-process state for update preferences, checks, and Morphe-style in-app APK installs. */
object UpdateState {
    private const val STORE_NAME = "updates"
    private const val KEY_CHECK_ON_LAUNCH = "check_on_launch"
    private const val KEY_IGNORED_VERSION = "ignored_version"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = SynchronizedObject()
    private var downloadJob: Job? = null
    private var downloadAttempt = 0L
    private var activeTag: String? = null

    @kotlin.concurrent.Volatile
    private var loaded = false

    @kotlin.concurrent.Volatile
    private var launchChecked = false

    private val _prefs = MutableStateFlow(UpdatePrefs())
    val prefs: StateFlow<UpdatePrefs> = _prefs

    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking

    private val _available = MutableStateFlow<UpdateInfo?>(null)
    val available: StateFlow<UpdateInfo?> = _available

    private val _dialogRelease = MutableStateFlow<UpdateInfo?>(null)
    val dialogRelease: StateFlow<UpdateInfo?> = _dialogRelease

    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status

    private val _phase = MutableStateFlow<AppUpdatePhase>(AppUpdatePhase.Idle)
    val phase: StateFlow<AppUpdatePhase> = _phase

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        val store = runCatching { Platform.current.settings(STORE_NAME) }.getOrNull() ?: return
        _prefs.value = UpdatePrefs(
            checkOnLaunch = store.getBoolean(KEY_CHECK_ON_LAUNCH, true),
            ignoredVersion = store.getString(KEY_IGNORED_VERSION).orEmpty(),
        )
    }

    fun setCheckOnLaunch(enabled: Boolean) {
        ensureLoaded()
        val next = _prefs.value.copy(checkOnLaunch = enabled)
        _prefs.value = next
        runCatching { Platform.current.settings(STORE_NAME).putBoolean(KEY_CHECK_ON_LAUNCH, enabled) }
    }

    fun ignoreVersion(tagName: String) {
        ensureLoaded()
        cancelDownload()
        val next = _prefs.value.copy(ignoredVersion = tagName)
        _prefs.value = next
        _dialogRelease.value = null
        runCatching { Platform.current.settings(STORE_NAME).putString(KEY_IGNORED_VERSION, tagName) }
    }

    fun clearIgnoredVersion() {
        ensureLoaded()
        val next = _prefs.value.copy(ignoredVersion = "")
        _prefs.value = next
        runCatching { Platform.current.settings(STORE_NAME).putString(KEY_IGNORED_VERSION, null) }
    }

    fun dismissDialog() {
        _dialogRelease.value = null
    }

    fun showAvailableDialog() {
        _available.value?.let {
            syncReleaseTag(it.tagName)
            _dialogRelease.value = it
        }
    }

    private fun syncReleaseTag(tagName: String) = synchronized(lock) {
        if (activeTag != null && activeTag != tagName) {
            val isBusy = _phase.value is AppUpdatePhase.Downloading || _phase.value is AppUpdatePhase.Verifying
            if (!isBusy) {
                activeTag = tagName
                _phase.value = AppUpdatePhase.Idle
            }
        }
    }

    internal fun isCurrentAttempt(attempt: Long): Boolean = synchronized(lock) {
        attempt == downloadAttempt
    }

    fun startDownloadAndInstall(info: UpdateInfo) {
        val platform = Platform.current
        startDownloadInternal(
            info = info,
            downloader = { url, expectedSize, expectedSha, onProgress ->
                platform.downloadUpdateApk(
                    url = url,
                    expectedSizeBytes = expectedSize,
                    expectedSha256 = expectedSha,
                    onProgress = onProgress,
                )
            },
            hasPermission = { platform.hasInstallPermission() },
            installer = { path -> platform.installUpdateApk(path) },
        )
    }

    internal fun startDownloadInternal(
        info: UpdateInfo,
        downloader: suspend (
            url: String,
            expectedSizeBytes: Long,
            expectedSha256: String?,
            onProgress: (Long, Long, Long) -> Unit,
        ) -> Result<String>,
        hasPermission: () -> Boolean,
        installer: (String) -> String?,
        coroutineScope: CoroutineScope = scope,
    ): Job? {
        val url = info.apkUrl ?: run {
            synchronized(lock) {
                downloadAttempt++
                val prev = downloadJob
                downloadJob = null
                activeTag = info.tagName
                _phase.value = AppUpdatePhase.Failed("No APK asset attached to ${info.tagName}.")
                prev
            }?.cancel()
            return null
        }
        val (attempt, prevJob) = synchronized(lock) {
            val next = ++downloadAttempt
            val prev = downloadJob
            downloadJob = null
            activeTag = info.tagName
            _phase.value = AppUpdatePhase.Downloading(0L, info.apkSizeBytes, 0L)
            next to prev
        }
        prevJob?.cancel()
        val job = coroutineScope.launch {
            try {
                val res = downloader(
                    url,
                    info.apkSizeBytes,
                    info.apkSha256,
                ) { downloaded, total, speed ->
                    synchronized(lock) {
                        if (attempt != downloadAttempt) return@synchronized
                        _phase.value = if (total > 0L && downloaded >= total) {
                            AppUpdatePhase.Verifying
                        } else {
                            AppUpdatePhase.Downloading(downloaded, total, speed)
                        }
                    }
                }
                if (!isCurrentAttempt(attempt)) return@launch
                res.onSuccess { path ->
                    val shouldInstall = synchronized(lock) {
                        if (attempt != downloadAttempt) return@synchronized false
                        _phase.value = AppUpdatePhase.Ready(path)
                        true
                    }
                    if (shouldInstall && hasPermission() && isCurrentAttempt(attempt)) {
                        val err = installer(path)
                        synchronized(lock) {
                            if (attempt != downloadAttempt) return@synchronized
                            _phase.value = if (err != null) {
                                AppUpdatePhase.Failed(err)
                            } else {
                                AppUpdatePhase.Installing(path)
                            }
                        }
                    }
                }.onFailure { t ->
                    if (t is CancellationException) {
                        synchronized(lock) {
                            if (attempt == downloadAttempt) _phase.value = AppUpdatePhase.Idle
                        }
                    } else {
                        synchronized(lock) {
                            if (attempt == downloadAttempt) {
                                _phase.value = AppUpdatePhase.Failed(t.message ?: "Update download failed.")
                            }
                        }
                    }
                }
            } catch (ce: CancellationException) {
                synchronized(lock) {
                    if (attempt == downloadAttempt) _phase.value = AppUpdatePhase.Idle
                }
                throw ce
            } catch (t: Throwable) {
                synchronized(lock) {
                    if (attempt == downloadAttempt) {
                        _phase.value = AppUpdatePhase.Failed(t.message ?: "Update download failed.")
                    }
                }
            } finally {
                synchronized(lock) {
                    if (attempt == downloadAttempt) downloadJob = null
                }
            }
        }
        synchronized(lock) {
            if (attempt == downloadAttempt && job.isActive) {
                downloadJob = job
            }
        }
        return job
    }

    fun installDownloaded(apkPath: String) {
        val platform = Platform.current
        val err = platform.installUpdateApk(apkPath)
        synchronized(lock) {
            _phase.value = if (err != null) {
                AppUpdatePhase.Failed(err)
            } else {
                AppUpdatePhase.Installing(apkPath)
            }
        }
    }

    fun cancelDownload() {
        val prev = synchronized(lock) {
            downloadAttempt++
            val p = downloadJob
            downloadJob = null
            if (_phase.value is AppUpdatePhase.Downloading || _phase.value is AppUpdatePhase.Verifying) {
                _phase.value = AppUpdatePhase.Idle
            }
            p
        }
        prev?.cancel()
    }

    fun resetPhase() = synchronized(lock) {
        if (_phase.value is AppUpdatePhase.Failed) _phase.value = AppUpdatePhase.Idle
    }

    internal fun resetForTest() {
        val prev = synchronized(lock) {
            downloadAttempt++
            val p = downloadJob
            downloadJob = null
            activeTag = null
            _phase.value = AppUpdatePhase.Idle
            p
        }
        prev?.cancel()
    }

    suspend fun checkOnLaunchIfNeeded() {
        ensureLoaded()
        if (launchChecked || !_prefs.value.checkOnLaunch) return
        launchChecked = true
        if (!runCatching { Platform.current.isOnline() }.getOrDefault(false)) return
        checkNow(manual = false)
    }

    /** Queries GitHub Releases; returns a short status message for manual checks. */
    suspend fun checkNow(manual: Boolean = true): String {
        ensureLoaded()
        if (_checking.value) return "Checking..."
        _checking.value = true
        if (manual) _status.value = "Checking..."
        return try {
            val platform = Platform.current
            if (!runCatching { platform.isOnline() }.getOrDefault(true)) {
                val msg = "Offline — couldn't check for updates"
                if (manual) _status.value = msg
                return msg
            }
            val body = platform.fetchText(UpdateChecker.RELEASES_API_URL, timeoutMs = 10_000)
                ?: run {
                    val msg = "Couldn't reach GitHub Releases"
                    if (manual) _status.value = msg
                    return msg
                }
            val info = UpdateChecker.parseLatestReleaseJson(body)
                ?: run {
                    val msg = "No release info found"
                    if (manual) _status.value = msg
                    return msg
                }
            val current = platform.appVersion
            if (UpdateChecker.isNewerVersion(info.version, current)) {
                _available.value = info
                val msg = "${info.tagName} available"
                _status.value = msg
                if (UpdateChecker.shouldShowPrompt(info, current, _prefs.value.ignoredVersion, manual)) {
                    syncReleaseTag(info.tagName)
                    _dialogRelease.value = info
                }
                msg
            } else {
                _available.value = null
                val msg = "Up to date (v$current)"
                if (manual) _status.value = msg
                msg
            }
        } finally {
            _checking.value = false
        }
    }
}
