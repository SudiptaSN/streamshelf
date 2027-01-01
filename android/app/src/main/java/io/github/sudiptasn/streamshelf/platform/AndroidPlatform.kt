package io.github.sudiptasn.streamshelf.platform

import android.app.Application
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.DialogWindowProvider
import androidx.datastore.preferences.core.edit
import coil3.ComponentRegistry
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.toBitmap
import io.github.sudiptasn.streamshelf.BuildConfig
import io.github.sudiptasn.streamshelf.R
import io.github.sudiptasn.streamshelf.bridge.Bridge
import io.github.sudiptasn.streamshelf.bridge.BridgeConfig
import io.github.sudiptasn.streamshelf.bridge.initLogging
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONObject
import io.github.sudiptasn.streamshelf.local.LocalMediaParser
import io.github.sudiptasn.streamshelf.local.MovieCollections
import io.github.sudiptasn.streamshelf.core.FakeCore
import io.github.sudiptasn.streamshelf.core.RustCore
import io.github.sudiptasn.streamshelf.core.StreamCore
import io.github.sudiptasn.streamshelf.data.AppStartup
import io.github.sudiptasn.streamshelf.data.Connectivity
import io.github.sudiptasn.streamshelf.data.SecureStore
import io.github.sudiptasn.streamshelf.listen.Listen
import io.github.sudiptasn.streamshelf.live.Listening
import io.github.sudiptasn.streamshelf.player.OtherPlayerActivity
import io.github.sudiptasn.streamshelf.player.PlayRequest
import io.github.sudiptasn.streamshelf.player.PlayerIntents
import io.github.sudiptasn.streamshelf.torrents.TorrentPrefsStore
import io.github.sudiptasn.streamshelf.ui.common.imageModel
import io.github.sudiptasn.streamshelf.work.DownloadNotifications
import io.github.sudiptasn.streamshelf.work.DownloadWork
import java.io.File
import java.nio.ByteBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The Android side of the shared UI ([AppPlatform]): the app's existing platform code. */
class AndroidPlatform(private val app: Application) : AppPlatform {
    override val appVersion: String = BuildConfig.VERSION_NAME
    override val isDebug: Boolean = BuildConfig.DEBUG
    override val name: String = "Android"
    override val isTv: Boolean = app.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

    override suspend fun sample(source: String, width: Int, height: Int): Sample? = withContext(Dispatchers.IO) {
        // Under a name of its own: it must not take the place of the full picture in memory.
        val request = ImageRequest.Builder(app).data(imageModel(source)).size(width, height).precision(Precision.EXACT).allowHardware(false).memoryCacheKey("sample|$width|$source").build()
        val image = (SingletonImageLoader.get(app).execute(request) as? SuccessResult)?.image ?: return@withContext null
        val bitmap = image.toBitmap()
        Sample(bitmap.width, bitmap.height, IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) })
    }

    override fun mask(width: Int, height: Int, alpha: ByteArray): ImageBitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8).apply { copyPixelsFromBuffer(ByteBuffer.wrap(alpha)) }.asImageBitmap()

    override fun clock(millis: Long): String = android.text.format.DateFormat.getTimeFormat(app).format(java.util.Date(millis))

    @OptIn(ExperimentalCoilApi::class)
    override fun clearMediaCache() {
        runCatching {
            val loader = SingletonImageLoader.get(app)
            loader.memoryCache?.clear()
            AppStartup.appScope.launch(Dispatchers.IO) {
                runCatching { loader.diskCache?.clear() }
            }
        }
    }

    @OptIn(ExperimentalCoilApi::class)
    override suspend fun clearAllCaches() = withContext(Dispatchers.IO) {
        runCatching {
            val loader = SingletonImageLoader.get(app)
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
        }
        addonCapsCache.clear()
        io.github.sudiptasn.streamshelf.local.LocalLibraryStore(settings(io.github.sudiptasn.streamshelf.local.LocalLibraryStore.NAME)).clearCaches()
        settings("intro_segments").clearAll()
        runCatching { io.github.sudiptasn.streamshelf.core.CoreProvider.await().clearCaches() }
        Unit
    }

    @Composable
    override fun Undimmed() {
        val view = LocalView.current
        LaunchedEffect(view) { (view.parent as? DialogWindowProvider)?.window?.setDimAmount(0f) }
    }

    @Composable
    override fun ApplySystemBars(darkIcons: Boolean) {
        val view = LocalView.current
        LaunchedEffect(view, darkIcons) {
            val activity = AppStartup.resumedActivity ?: (view.context as? android.app.Activity) ?: return@LaunchedEffect
            val controller = androidx.core.view.WindowCompat.getInsetsController(activity.window, view)
            controller.isAppearanceLightStatusBars = darkIcons
            controller.isAppearanceLightNavigationBars = darkIcons
        }
    }

    override val lettering: FontFamily? by lazy { if (isTv) family(R.font.albertsans, 400, 500, 600, 700) else null }
    override val posterLettering: FontFamily? by lazy { if (isTv) family(R.font.alumnisans, 400, 500, 600, 700, 800) else null }

    /** Both files hold every weight. */
    @OptIn(ExperimentalTextApi::class)
    private fun family(file: Int, vararg weights: Int) = FontFamily(weights.map { Font(file, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) })

    override fun isOnline(): Boolean = Connectivity.isOnline(app)
    override val networkKey: StateFlow<Long> get() = Connectivity.networkKey
    override fun observeOnline(): Flow<Boolean> = Connectivity.observe(app)
    override fun isMetered(): Boolean = Connectivity.isMetered(app)
    override val hasTorrentEngine: Boolean = true
    override fun ensureDownloadsRunning() {
        AppStartup.appScope.launch { library.askOnce() }
        DownloadWork.ensureRunning(app)
    }
    override fun cancelFinishedNotifications(downloadIds: List<String>) = DownloadNotifications.cancelFinished(app, downloadIds)

    // An activity when one is in front (the player starts in its task), else the application.
    override fun play(request: PlayRequest) = HomeNetwork.before(request.url) { PlayerIntents.start(AppStartup.resumedActivity ?: app, request) }

    override val homeNetworkAllowed: Boolean get() = HomeNetworkPermission.allowed(app)
    override suspend fun askHomeNetwork(): Boolean = HomeNetworkPermission.ask(app)

    override val listening: Listening = Listen.of(app)

    override val otherPlayerLabel: String = "Open in another app"
    override val otherPlayerTakesFiles: Boolean = true
    override suspend fun playElsewhere(request: PlayRequest, startMs: Long): String? = OtherPlayerActivity.open(request, startMs)

    override val canShare: Boolean = true
    override fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        AppStartup.resumedActivity?.startActivity(Intent.createChooser(send, null))
    }

    override fun shareVideo(request: PlayRequest): String? {
        val activity = AppStartup.resumedActivity ?: return null
        val video = try {
            addressForOthers(activity, request.url)
        } catch (e: IllegalArgumentException) {
            return "This file cannot be shared"
        }
        val send = Intent(Intent.ACTION_SEND).setType(videoType(request.url)).putExtra(Intent.EXTRA_STREAM, video)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, video)
        activity.startActivity(Intent.createChooser(send, null))
        return null
    }

    override val openDownloadsRequest: StateFlow<Boolean> get() = DownloadWork.openDownloadsRequest
    override fun downloadsShown() = DownloadWork.downloadsShown()

    override val imageCacheDir: String get() = app.cacheDir.absolutePath
    override val downloadsLocationText: String? = null

    private val pickedFiles = PickedFolderFiles(app)

    /** App-specific external storage: no permission needed, removed with the app. */
    private val ownDownloads: File by lazy { File(app.getExternalFilesDir(null) ?: app.filesDir, "Downloads") }
    private val library by lazy { LibraryFolder(app, ownDownloads, pickedFiles) }
    override val downloadFolder: DownloadFolder get() = library

    override fun picture(name: String): ByteArray? = runCatching { app.assets.open("pictures/$name.webp").use { it.readBytes() } }.getOrNull()
    override val licenceNotice: String =
        "GNU GPL, version 3. Uses librqbit by Igor Katson, modified (Apache License 2.0), " +
            "stremio-core (MIT), AndroidX (Apache License 2.0), FFmpeg through nextlib (GPL version 3), and on televisions the typefaces Alumni Sans and Albert Sans (SIL Open Font License 1.1)."

    private val totalRamBytes: Long by lazy {
        runCatching {
            android.app.ActivityManager.MemoryInfo()
                .also { app.getSystemService(android.app.ActivityManager::class.java)?.getMemoryInfo(it) }
                .totalMem
        }.getOrDefault(0L)
    }

    override val picturesAhead: Boolean by lazy { !isTv && totalRamBytes > 3L shl 30 }

    override val pictureMemory: Long? by lazy { (160L shl 20).takeIf { !isTv && totalRamBytes > 5L shl 30 } }

    override fun connectPictureHosts(addresses: List<String>) {
        connectForPictures(addresses)
    }

    override fun setUpPictures(parts: ComponentRegistry.Builder) {
        parts.add(pictureFetcher())
    }

    override fun settings(name: String): KeyValueStore = SharedPrefsStore(app, name)

    override fun utcOffsetSeconds(epochSeconds: Long): Int = java.util.TimeZone.getDefault().getOffset(epochSeconds * 1000) / 1000

    override fun nowMillis(): Long = System.currentTimeMillis()

    override fun hasAllFilesAccess(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

    override fun openAllFilesAccessSettings(): String? {
        val activity = AppStartup.resumedActivity ?: return "Open Android Settings to grant All files access."
        return runCatching {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${app.packageName}"))
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}"))
            }
            activity.startActivity(intent)
            null
        }.getOrElse {
            runCatching {
                activity.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                null
            }.getOrElse { "Could not open All files access settings." }
        }
    }

    override fun openDefaultAppsSettings(): String? {
        val activity = AppStartup.resumedActivity ?: return "Open Android Settings > Apps > StreamShelf."
        return runCatching {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, Uri.parse("package:${app.packageName}"))
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}"))
            }
            activity.startActivity(intent)
            null
        }.getOrElse { "Open Android Settings > Apps > StreamShelf > Set as default." }
    }

    override suspend fun fetchText(url: String, timeoutMs: Int): String? = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) return@withContext null
        val conn = (URL(url).openConnection() as? HttpURLConnection) ?: return@withContext null
        try {
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.requestMethod = "GET"
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "StreamShelf/${BuildConfig.VERSION_NAME} (Android)")
            if (conn.responseCode !in 200..299) return@withContext null
            val maxChars = 4 * 1024 * 1024
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                val sb = StringBuilder()
                val buf = CharArray(8192)
                while (sb.length < maxChars) {
                    val n = reader.read(buf)
                    if (n <= 0) break
                    sb.append(buf, 0, n)
                }
                sb.toString()
            }
        } catch (_: Throwable) {
            null
        } finally {
            conn.disconnect()
        }
    }

    override suspend fun postJson(url: String, jsonBody: String, timeoutMs: Int): Pair<Int, String>? = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) return@withContext null
        val conn = (URL(url).openConnection() as? HttpURLConnection) ?: return@withContext null
        try {
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "StreamShelf/${BuildConfig.VERSION_NAME} (Android)")
            val payload = jsonBody.toByteArray(Charsets.UTF_8)
            conn.outputStream.use { it.write(payload) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { s ->
                BufferedReader(InputStreamReader(s, Charsets.UTF_8)).use { reader ->
                    val sb = StringBuilder()
                    val buf = CharArray(8192)
                    val maxChars = 1024 * 1024
                    while (sb.length < maxChars) {
                        val n = reader.read(buf)
                        if (n <= 0) break
                        sb.append(buf, 0, n)
                    }
                    sb.toString()
                }
            }.orEmpty()
            code to body
        } catch (_: Throwable) {
            null
        } finally {
            conn.disconnect()
        }
    }

    override suspend fun probeTrackerLatencyMs(trackerUrl: String): Int? = withContext(Dispatchers.IO) {
        val parsed = runCatching { Uri.parse(trackerUrl) }.getOrNull() ?: return@withContext -1
        val host = parsed.host?.takeIf { it.isNotBlank() } ?: return@withContext -1
        val scheme = parsed.scheme?.lowercase() ?: return@withContext -1
        val port = parsed.port.takeIf { it in 1..65535 } ?: when (scheme) {
            "https" -> 443
            "http" -> 80
            "udp" -> 80
            else -> return@withContext -1
        }
        val start = System.nanoTime()
        return@withContext try {
            if (scheme == "udp") {
                // DNS resolution + UDP datagram connect check (does not flood announce endpoint).
                val addr = java.net.InetAddress.getByName(host)
                java.net.DatagramSocket().use { s ->
                    s.soTimeout = 700
                    s.connect(addr, port)
                }
                ((System.nanoTime() - start) / 1_000_000L).toInt().coerceAtLeast(1)
            } else {
                Socket().use { s ->
                    s.connect(InetSocketAddress(host, port), 900)
                }
                ((System.nanoTime() - start) / 1_000_000L).toInt().coerceAtLeast(1)
            }
        } catch (_: Throwable) {
            -1
        }
    }

    override suspend fun pickLocalFolder(): String? {
        val activity = AppStartup.frontActivity() ?: return null
        val tree = runCatching {
            activity.askFor("local_folder", ActivityResultContracts.OpenDocumentTree(), null)
        }.getOrNull() ?: return null
        return withContext(Dispatchers.IO) {
            try {
                app.contentResolver.takePersistableUriPermission(
                    tree,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            } catch (_: Throwable) {
                runCatching {
                    app.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)).toString()
        }
    }

    override suspend fun pickTorrentFile(): Pair<String, ByteArray>? {
        val activity = AppStartup.frontActivity() ?: return null
        val uri = runCatching {
            activity.askFor(
                "torrent_file",
                ActivityResultContracts.OpenDocument(),
                arrayOf("application/x-bittorrent", "application/octet-stream", "*/*"),
            )
        }.getOrNull() ?: return null
        return withContext(Dispatchers.IO) {
            val name = runCatching {
                app.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: "file.torrent"
            val bytes = runCatching {
                app.contentResolver.openInputStream(uri)?.use { input ->
                    val maxBytes = 10 * 1024 * 1024
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        if (out.size() + n > maxBytes) return@use null
                        out.write(buf, 0, n)
                    }
                    out.toByteArray()
                }
            }.getOrNull() ?: return@withContext null
            if (bytes.isEmpty()) null else name to bytes
        }
    }

    override suspend fun scanLocalFolder(root: String): List<ScannedVideo> = withContext(Dispatchers.IO) {
        val results = ArrayList<ScannedVideo>()
        if (root.startsWith("content://")) {
            val rootUri = Uri.parse(root)
            val treeId = runCatching { DocumentsContract.getTreeDocumentId(rootUri) }.getOrNull()
                ?: runCatching { DocumentsContract.getDocumentId(rootUri) }.getOrNull()
                ?: return@withContext emptyList()
            val rootDocId = runCatching { DocumentsContract.getDocumentId(rootUri) }.getOrDefault(treeId)
            fun walkSaf(docId: String, relPrefix: String, depth: Int) {
                if (depth > 6 || results.size >= 2000) return
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(rootUri, docId)
                val cols = arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                )
                runCatching {
                    app.contentResolver.query(childrenUri, cols, null, null, null)?.use { c ->
                        while (c.moveToNext() && results.size < 2000) {
                            val childId = c.getString(0) ?: continue
                            val name = c.getString(1) ?: continue
                            if (name.startsWith(".")) continue
                            val mime = c.getString(2).orEmpty()
                            val size = if (c.isNull(3)) 0L else c.getLong(3)
                            val mod = if (c.isNull(4)) 0L else c.getLong(4)
                            val rel = if (relPrefix.isEmpty()) name else "$relPrefix/$name"
                            if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                                walkSaf(childId, rel, depth + 1)
                            } else if (LocalMediaParser.isVideoFile(name) || mime.startsWith("video/")) {
                                val fileUri = DocumentsContract.buildDocumentUriUsingTree(rootUri, childId).toString()
                                results += ScannedVideo(fileUri, name, rel, size, mod, root)
                            }
                        }
                    }
                }
            }
            walkSaf(rootDocId, "", 0)
        } else {
            val base = File(root)
            if (!base.isDirectory) return@withContext emptyList()
            fun walkFile(dir: File, relPrefix: String, depth: Int) {
                if (depth > 6 || results.size >= 2000) return
                val entries = dir.listFiles() ?: return
                for (f in entries) {
                    if (results.size >= 2000) break
                    val name = f.name
                    if (name.startsWith(".")) continue
                    val rel = if (relPrefix.isEmpty()) name else "$relPrefix/$name"
                    if (f.isDirectory) walkFile(f, rel, depth + 1)
                    else if (f.isFile && LocalMediaParser.isVideoFile(name)) {
                        results += ScannedVideo(f.absolutePath, name, rel, f.length(), f.lastModified(), root)
                    }
                }
            }
            walkFile(base, "", 0)
        }
        results
    }

    override suspend fun matchCinemeta(query: String, isSeries: Boolean, year: Int?): CinemetaMatch? = withContext(Dispatchers.IO) {
        val kind = if (isSeries) "series" else "movie"
        val enc = URLEncoder.encode(query.trim(), "UTF-8")
        val body = fetchText("https://v3-cinemeta.strem.io/catalog/$kind/top/search=$enc.json", 10_000) ?: return@withContext null
        runCatching {
            val metas = JSONObject(body).optJSONArray("metas") ?: return@runCatching null
            var best: JSONObject? = null
            var bestScore = Int.MIN_VALUE
            val normQ = query.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
            for (i in 0 until minOf(metas.length(), 10)) {
                val m = metas.optJSONObject(i) ?: continue
                val name = m.optString("name").ifBlank { continue }
                val normN = name.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
                val mYear = m.optString("releaseInfo").take(4).toIntOrNull()
                var sc = if (normN == normQ) 100 else if (normN.startsWith(normQ) || normQ.startsWith(normN)) 60 else 20 - i
                if (year != null && mYear != null) {
                    val diff = kotlin.math.abs(year - mYear)
                    sc += if (diff == 0) 50 else if (diff == 1) 25 else -15
                }
                if (sc > bestScore) { bestScore = sc; best = m }
            }
            val chosen = best ?: return@runCatching null
            val id = chosen.optString("id").takeIf { it.startsWith("tt") } ?: return@runCatching null
            CinemetaMatch(
                id = id,
                kind = chosen.optString("type").ifBlank { kind },
                name = chosen.optString("name").ifBlank { query },
                year = chosen.optString("releaseInfo").take(4).toIntOrNull() ?: year,
                poster = chosen.optString("poster").takeIf { it.startsWith("http") },
                description = chosen.optString("description").takeIf { it.isNotBlank() },
            )
        }.getOrNull()
    }

    internal data class AddonEndpoint(val baseUrl: String, val query: String?) {
        fun url(path: String): String = "$baseUrl/${path.trimStart('/')}${query?.let { "?$it" }.orEmpty()}"
        val cacheKey: String get() = url("manifest.json")
    }

    internal data class SimilarCatalogSpec(val type: String, val catalogId: String, val extraName: String)
    internal data class AddonCaps(val servesMovieMeta: Boolean, val similarCatalogs: List<SimilarCatalogSpec>)

    private val addonCapsCache = ConcurrentHashMap<String, AddonCaps>()

    private suspend fun discoverAddonCaps(endpoint: AddonEndpoint): AddonCaps =
        discoverAddonCapsWith(endpoint, addonCapsCache) { url -> fetchText(url, 4_500) }

    private fun addonPriorityHint(root: String): Int {
        val low = root.lowercase()
        return when {
            low.contains("aiometadata") || low.contains("tmdb") -> 0
            low.contains("metadata") || low.contains("meta") || low.contains("trakt") || low.contains("imdb") -> 1
            else -> 2
        }
    }

    override suspend fun fetchSimilarTitles(
        metaId: String,
        kind: String,
        genres: List<String>,
        year: Int?,
        addonUrls: List<String>,
    ): List<SimilarItem> = withContext(Dispatchers.IO) {
        val type = if (kind == "series") "series" else "movie"
        // 1. Dynamically discover similar/recommendation catalogs on ANY installed addon (no hardcoded addon URLs/names).
        val endpoints = addonUrls
            .mapNotNull(::parseAddonEndpoint)
            .filter { !it.baseUrl.contains("v3-cinemeta.strem.io", ignoreCase = true) }
            .distinctBy { it.cacheKey }
            .sortedBy { addonPriorityHint(it.baseUrl) }
            .take(5)
        val encId = URLEncoder.encode(metaId, "UTF-8")
        for (endpoint in endpoints) {
            val caps = discoverAddonCaps(endpoint)
            for (spec in caps.similarCatalogs) {
                if (spec.type != type) continue
                val body = fetchText(endpoint.url("catalog/$type/${spec.catalogId}/${spec.extraName}=$encId.json"), 6_500)
                if (!body.isNullOrBlank()) {
                    val parsed = parseCatalogSimilar(body, type, metaId, limit = 24)
                    if (parsed.isNotEmpty()) return@withContext parsed
                }
            }
        }
        // 2. Universal zero-key Cinemeta fallback ranked by genre overlap + rating + year closeness (multi-genre & top.json fallback).
        val targetGenres = genres.map { it.lowercase() }.toSet()
        for (url in cinemetaSimilarUrls(type, genres)) {
            val body = fetchText(url, 10_000) ?: continue
            val parsed = runCatching {
                val metas = JSONObject(body).optJSONArray("metas") ?: return@runCatching emptyList()
                data class Scored(val item: SimilarItem, val score: Double)
                val list = ArrayList<Scored>()
                for (i in 0 until metas.length()) {
                    val m = metas.optJSONObject(i) ?: continue
                    val id = m.optString("id").takeIf { it.startsWith("tt") && it != metaId } ?: continue
                    val mGenres = m.optJSONArray("genres")
                    var overlap = 0
                    if (mGenres != null) {
                        for (g in 0 until mGenres.length()) {
                            if (mGenres.optString(g).lowercase() in targetGenres) overlap++
                        }
                    }
                    val ratingStr = m.optString("imdbRating").takeIf { it.isNotBlank() }
                    val rating = ratingStr?.toDoubleOrNull() ?: 6.0
                    val yrStr = m.optString("releaseInfo").take(4).takeIf { it.isNotBlank() }
                    val yr = yrStr?.toIntOrNull()
                    val yearBonus = if (year != null && yr != null) (12 - kotlin.math.abs(year - yr)).coerceAtLeast(0) * 0.25 else 0.0
                    val score = overlap * 10.0 + rating + yearBonus
                    list += Scored(
                        SimilarItem(
                            id = id,
                            kind = m.optString("type").ifBlank { type },
                            name = m.optString("name").ifBlank { id },
                            poster = m.optString("poster").takeIf { it.startsWith("http") },
                            year = yrStr,
                            rating = ratingStr,
                        ),
                        score,
                    )
                }
                list.sortedByDescending { it.score }.take(24).map { it.item }
            }.getOrDefault(emptyList())
            if (parsed.isNotEmpty()) return@withContext parsed
        }
        emptyList()
    }

    private fun parseCatalogSimilar(body: String, fallbackType: String, excludeId: String, limit: Int): List<SimilarItem> =
        runCatching {
            val metas = JSONObject(body).optJSONArray("metas") ?: return@runCatching emptyList()
            val out = ArrayList<SimilarItem>()
            for (i in 0 until metas.length()) {
                if (out.size >= limit) break
                val m = metas.optJSONObject(i) ?: continue
                val id = m.optString("id").trim().takeIf { it.isNotEmpty() && it != excludeId } ?: continue
                out += SimilarItem(
                    id = id,
                    kind = m.optString("type").ifBlank { fallbackType },
                    name = m.optString("name").ifBlank { id },
                    poster = m.optString("poster").takeIf { it.startsWith("http") },
                    year = m.optString("releaseInfo").take(4).takeIf { it.isNotBlank() },
                    rating = m.optString("imdbRating").takeIf { it.isNotBlank() },
                )
            }
            out
        }.getOrDefault(emptyList())

    override suspend fun fetchMovieCollection(
        metaId: String,
        title: String,
        addonUrls: List<String>,
        anchorYear: Int?,
    ): MovieCollectionInfo? = withContext(Dispatchers.IO) {
        var collectionName: String? = null
        var authoritativeParts = false
        val movies = LinkedHashMap<String, CollectionMovie>()

        // 1. Dynamically query ANY installed addon that serves movie metadata (prioritizing metadata addons first).
        val metaEndpoints = addonUrls
            .mapNotNull(::parseAddonEndpoint)
            .filter { !it.baseUrl.contains("v3-cinemeta.strem.io", ignoreCase = true) }
            .distinctBy { it.cacheKey }
            .sortedBy { addonPriorityHint(it.baseUrl) }
            .take(5)
        var probed = 0
        for (endpoint in metaEndpoints) {
            if (authoritativeParts || probed >= 3) break
            if (!discoverAddonCaps(endpoint).servesMovieMeta) continue
            probed++
            val body = fetchText(endpoint.url("meta/movie/${URLEncoder.encode(metaId, "UTF-8")}.json"), 5_500) ?: continue
            runCatching {
                val meta = JSONObject(body).optJSONObject("meta") ?: return@runCatching
                val colObj = meta.optJSONObject("belongs_to_collection") ?: meta.optJSONObject("collection")
                if (colObj != null) {
                    if (collectionName.isNullOrBlank()) {
                        collectionName = colObj.optString("name").takeIf { it.isNotBlank() }
                    }
                    val parts = colObj.optJSONArray("parts")
                    if (parts != null && parts.length() > 0) {
                        for (i in 0 until parts.length()) {
                            val p = parts.optJSONObject(i) ?: continue
                            val pId = p.optString("id").ifBlank { p.optString("imdb_id") }.takeIf { it.isNotBlank() } ?: continue
                            val pName = p.optString("name").ifBlank { p.optString("title") }.takeIf { it.isNotBlank() } ?: continue
                            val rel = p.optString("released").ifBlank { p.optString("release_date") }.takeIf { it.isNotBlank() }
                            val yr = rel?.take(4)?.toIntOrNull() ?: p.optInt("year").takeIf { it > 1900 }
                            movies[pId] = CollectionMovie(
                                id = pId,
                                kind = "movie",
                                name = pName,
                                year = yr,
                                poster = p.optString("poster").takeIf { it.startsWith("http") },
                                released = rel,
                            )
                        }
                        if (movies.isNotEmpty()) authoritativeParts = true
                    }
                } else if (collectionName.isNullOrBlank()) {
                    collectionName = meta.optString("collection").takeIf { it.isNotBlank() }
                }
                if (collectionName.isNullOrBlank()) {
                    val links = meta.optJSONArray("links")
                    if (links != null) {
                        for (i in 0 until links.length()) {
                            val l = links.optJSONObject(i) ?: continue
                            val cat = l.optString("category").lowercase()
                            if (cat == "collection" || cat == "collections") {
                                collectionName = l.optString("name").takeIf { it.isNotBlank() }
                                if (collectionName != null) break
                            }
                        }
                    }
                }
            }
        }

        // 2. Conservative local franchise / multi-part detection fallback (year-aware).
        val resolvedName = collectionName?.trim()?.takeIf { it.isNotEmpty() }
            ?: MovieCollections.detectSingle(title, anchorYear)
            ?: return@withContext null

        // 3. Only fall back to strict Cinemeta search when no authoritative addon `parts` were returned.
        if (!authoritativeParts && movies.size < 2) {
            val q = MovieCollections.searchQueryFor(resolvedName)
            if (q.length >= 3) {
                val enc = URLEncoder.encode(q, "UTF-8")
                val body = fetchText("https://v3-cinemeta.strem.io/catalog/movie/top/search=$enc.json", 8_000)
                if (!body.isNullOrBlank()) {
                    runCatching {
                        val metas = JSONObject(body).optJSONArray("metas") ?: return@runCatching
                        val candidates = ArrayList<MovieCollections.FallbackCandidate>()
                        for (i in 0 until metas.length()) {
                            val m = metas.optJSONObject(i) ?: continue
                            val mType = m.optString("type", "movie")
                            if (!mType.equals("movie", ignoreCase = true)) continue
                            val id = m.optString("id").takeIf { it.startsWith("tt") } ?: continue
                            val name = m.optString("name").takeIf { it.isNotBlank() } ?: continue
                            val rel = m.optString("released").ifBlank { m.optString("releaseInfo") }.takeIf { it.isNotBlank() }
                            val yr = m.optString("releaseInfo").take(4).toIntOrNull() ?: rel?.take(4)?.toIntOrNull()
                            candidates += MovieCollections.FallbackCandidate(
                                id = id,
                                name = name,
                                year = yr,
                                poster = m.optString("poster").takeIf { it.startsWith("http") },
                                released = rel,
                            )
                        }
                        val filtered = MovieCollections.filterFallbackCandidates(
                            candidates = candidates,
                            anchorId = metaId,
                            anchorYear = anchorYear,
                            collectionName = resolvedName,
                        )
                        for (c in filtered) {
                            movies.putIfAbsent(
                                c.id,
                                CollectionMovie(
                                    id = c.id,
                                    kind = "movie",
                                    name = c.name,
                                    year = c.year,
                                    poster = c.poster,
                                    released = c.released,
                                ),
                            )
                        }
                    }
                }
            }
        }

        if (movies.isEmpty()) return@withContext null
        val sorted = movies.values.sortedWith(compareBy({ it.year ?: 9999 }, { it.name.lowercase() }))
        MovieCollectionInfo(name = resolvedName, movies = sorted)
    }

    override suspend fun listLocalFolderEntries(root: String): List<LocalFolderEntry> = withContext(Dispatchers.IO) {
        val results = ArrayList<LocalFolderEntry>()
        if (root.startsWith("content://")) {
            val rootUri = Uri.parse(root)
            val treeId = runCatching { DocumentsContract.getTreeDocumentId(rootUri) }.getOrNull()
                ?: runCatching { DocumentsContract.getDocumentId(rootUri) }.getOrNull()
                ?: return@withContext emptyList()
            val rootDocId = runCatching { DocumentsContract.getDocumentId(rootUri) }.getOrDefault(treeId)
            fun walkSaf(docId: String, relPrefix: String, depth: Int) {
                if (depth > 6 || results.size >= 5000) return
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(rootUri, docId)
                val cols = arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE,
                )
                runCatching {
                    app.contentResolver.query(childrenUri, cols, null, null, null)?.use { c ->
                        while (c.moveToNext() && results.size < 5000) {
                            val childId = c.getString(0) ?: continue
                            val name = c.getString(1) ?: continue
                            if (name == ".staging" || name == ".torrents" || name == ".nomedia") continue
                            val mime = c.getString(2).orEmpty()
                            val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                            val size = if (isDir || c.isNull(3)) 0L else c.getLong(3)
                            val rel = if (relPrefix.isEmpty()) name else "$relPrefix/$name"
                            val entryUri = DocumentsContract.buildDocumentUriUsingTree(rootUri, childId).toString()
                            if (isDir) {
                                if (!name.startsWith(".")) {
                                    results += LocalFolderEntry(entryUri, name, rel, true, 0L, root)
                                    walkSaf(childId, rel, depth + 1)
                                }
                            } else {
                                results += LocalFolderEntry(entryUri, name, rel, false, size, root)
                            }
                        }
                    }
                }
            }
            walkSaf(rootDocId, "", 0)
        } else {
            val base = File(root)
            if (!base.isDirectory) return@withContext emptyList()
            fun walkFile(dir: File, relPrefix: String, depth: Int) {
                if (depth > 6 || results.size >= 5000) return
                val entries = dir.listFiles() ?: return
                for (f in entries) {
                    if (results.size >= 5000) break
                    val name = f.name
                    if (name == ".staging" || name == ".torrents" || name == ".nomedia") continue
                    val rel = if (relPrefix.isEmpty()) name else "$relPrefix/$name"
                    if (f.isDirectory) {
                        if (!name.startsWith(".")) {
                            results += LocalFolderEntry(f.absolutePath, name, rel, true, 0L, root)
                            walkFile(f, rel, depth + 1)
                        }
                    } else if (f.isFile) {
                        results += LocalFolderEntry(f.absolutePath, name, rel, false, f.length(), root)
                    }
                }
            }
            walkFile(base, "", 0)
        }
        results
    }

    override suspend fun moveLocalFile(
        root: String,
        sourceUri: String,
        sourceRel: String,
        targetRel: String,
    ): String? = withContext(Dispatchers.IO) {
        val cleanTarget = targetRel.replace('\\', '/').trim('/')
        val cleanSource = sourceRel.replace('\\', '/').trim('/')
        if (cleanTarget.isEmpty() || cleanTarget.split('/').any { it.isEmpty() || it == "." || it == ".." }) {
            return@withContext "Invalid destination path."
        }
        if (cleanSource == cleanTarget) return@withContext null
        val isCaseOnlyRename = cleanSource.equals(cleanTarget, ignoreCase = true)

        if (root.startsWith("content://")) {
            val resolver = app.contentResolver
            val rootUri = Uri.parse(root)
            val srcUri = Uri.parse(sourceUri)
            val dstDirParts = cleanTarget.split('/').dropLast(1)
            val dstName = cleanTarget.substringAfterLast('/')
            val srcDirParts = cleanSource.split('/').dropLast(1)
            try {
                fun findChild(parentUri: Uri, name: String): Triple<Uri, String, String>? {
                    val parentId = DocumentsContract.getDocumentId(parentUri)
                    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(rootUri, parentId)
                    val cols = arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE,
                    )
                    resolver.query(childrenUri, cols, null, null, null)?.use { c ->
                        while (c.moveToNext()) {
                            val id = c.getString(0) ?: continue
                            val display = c.getString(1) ?: continue
                            if (display.equals(name, ignoreCase = true)) {
                                val doc = DocumentsContract.buildDocumentUriUsingTree(rootUri, id)
                                return Triple(doc, c.getString(2).orEmpty(), display)
                            }
                        }
                    }
                    return null
                }
                fun ensureDir(parts: List<String>, create: Boolean): Uri? {
                    var cur = rootUri
                    for (segment in parts) {
                        val existing = findChild(cur, segment)
                        cur = when {
                            existing != null && existing.second == DocumentsContract.Document.MIME_TYPE_DIR -> {
                                if (create && existing.third != segment) {
                                    runCatching { DocumentsContract.renameDocument(resolver, existing.first, segment) }.getOrNull() ?: existing.first
                                } else {
                                    existing.first
                                }
                            }
                            existing != null -> return null
                            !create -> return null
                            else -> DocumentsContract.createDocument(resolver, cur, DocumentsContract.Document.MIME_TYPE_DIR, segment)
                                ?: return null
                        }
                    }
                    return cur
                }

                val dstParent = ensureDir(dstDirParts, create = true)
                    ?: return@withContext "Could not create destination folder. Re-add this folder with write access."
                val srcParent = ensureDir(srcDirParts, create = false) ?: rootUri
                val sameParent = DocumentsContract.getDocumentId(srcParent) == DocumentsContract.getDocumentId(dstParent)
                if (!sameParent && findChild(dstParent, dstName) != null) {
                    return@withContext "Destination already exists."
                }
                if (sameParent) {
                    if (!isCaseOnlyRename && findChild(dstParent, dstName) != null) {
                        return@withContext "Destination already exists."
                    }
                    val renamed = runCatching { DocumentsContract.renameDocument(resolver, srcUri, dstName) }.getOrNull()
                        ?: return@withContext "Could not rename file to $dstName."
                    return@withContext null
                }
                val movedUri = runCatching {
                    DocumentsContract.moveDocument(resolver, srcUri, srcParent, dstParent)
                }.getOrNull()
                if (movedUri != null) {
                    val currentName = runCatching {
                        resolver.query(movedUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
                            ?.use { if (it.moveToFirst()) it.getString(0) else null }
                    }.getOrNull()
                    if (currentName != null && currentName != dstName) {
                        val renamed = runCatching { DocumentsContract.renameDocument(resolver, movedUri, dstName) }.getOrNull()
                            ?: return@withContext "Moved file, but could not rename to $dstName."
                    }
                    return@withContext null
                }

                // Fallback: copy → verify size → delete source (never delete on failure).
                val srcSize = resolver.query(srcUri, arrayOf(DocumentsContract.Document.COLUMN_SIZE), null, null, null)
                    ?.use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else -1L } ?: -1L
                val created = DocumentsContract.createDocument(resolver, dstParent, "application/octet-stream", dstName)
                    ?: return@withContext "Could not create destination file."
                val copiedOk = runCatching {
                    val input = resolver.openInputStream(srcUri) ?: return@runCatching false
                    val output = resolver.openOutputStream(created, "w") ?: return@runCatching false
                    input.use { i -> output.use { o -> i.copyTo(o, 1024 * 1024) } }
                    val dstSize = resolver.query(created, arrayOf(DocumentsContract.Document.COLUMN_SIZE), null, null, null)
                        ?.use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else -1L } ?: -1L
                    srcSize <= 0L || dstSize == srcSize
                }.getOrDefault(false)
                if (!copiedOk) {
                    runCatching { DocumentsContract.deleteDocument(resolver, created) }
                    return@withContext "Copy verification failed; original file kept."
                }
                val deleted = runCatching { DocumentsContract.deleteDocument(resolver, srcUri) }.getOrDefault(false)
                if (!deleted) {
                    return@withContext "Copied file, but could not remove original."
                }
                null
            } catch (_: SecurityException) {
                "No write access. Re-add this folder or enable All files access."
            } catch (e: Exception) {
                e.message ?: "Move failed."
            }
        } else {
            val base = File(root)
            val src = File(sourceUri)
            val dst = File(base, cleanTarget)
            if (!src.isFile) return@withContext "Source file is missing."
            if (!isCaseOnlyRename && dst.exists()) return@withContext "Destination already exists."
            val parent = dst.parentFile ?: return@withContext "Invalid destination folder."
            if (!parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) {
                return@withContext "Could not create folder ${parent.name}."
            }
            if (isCaseOnlyRename && runCatching { src.canonicalPath == dst.canonicalPath }.getOrDefault(false)) {
                val tmp = File(parent, ".rename_${System.nanoTime()}_${dst.name}")
                if (src.renameTo(tmp) && tmp.renameTo(dst)) return@withContext null
                runCatching { if (tmp.exists() && !src.exists()) tmp.renameTo(src) }
                return@withContext "Could not rename file to ${dst.name}."
            }
            if (src.renameTo(dst)) return@withContext null
            // Cross-filesystem fallback: copy to temp .part, verify length, rename, then delete src.
            val part = File(parent, ".${dst.name}.part")
            val ok = runCatching {
                src.inputStream().use { input ->
                    part.outputStream().use { output ->
                        input.copyTo(output, 1024 * 1024)
                    }
                }
                part.length() == src.length() && part.renameTo(dst)
            }.getOrDefault(false)
            if (!ok) {
                runCatching { part.delete() }
                return@withContext "Could not move file (check storage space and All files access)."
            }
            if (!src.delete()) {
                return@withContext "Copied file, but could not remove original."
            }
            null
        }
    }

    override suspend fun deleteLocalFile(uri: String): Pair<Boolean, String?> = withContext(Dispatchers.IO) {
        try {
            if (uri.startsWith("content://")) {
                val parsed = Uri.parse(uri)
                val deleted = runCatching { DocumentsContract.deleteDocument(app.contentResolver, parsed) }.getOrDefault(false)
                if (deleted) true to null else false to "Could not delete file. Grant write access to this folder in Settings."
            } else {
                val path = uri.removePrefix("file://")
                val file = File(path)
                when {
                    !file.exists() -> true to null
                    file.delete() -> {
                        val parent = file.parentFile
                        if (parent != null && parent.isDirectory && parent.list().isNullOrEmpty()) {
                            runCatching { parent.delete() }
                        }
                        true to null
                    }
                    else -> false to "Could not delete ${file.name}."
                }
            }
        } catch (t: Throwable) {
            false to (t.message ?: "Could not delete file.")
        }
    }

    override suspend fun cleanupEmptyLocalDirs(root: String, relativeDirs: List<String>) = withContext(Dispatchers.IO) {
        val sorted = relativeDirs
            .map { it.replace('\\', '/').trim('/') }
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedByDescending { it.count { c -> c == '/' } }
        if (root.startsWith("content://")) {
            val resolver = app.contentResolver
            val rootUri = Uri.parse(root)
            for (rel in sorted) {
                runCatching {
                    var cur = rootUri
                    for (seg in rel.split('/')) {
                        val curId = DocumentsContract.getDocumentId(cur)
                        val children = DocumentsContract.buildChildDocumentsUriUsingTree(rootUri, curId)
                        var next: Uri? = null
                        resolver.query(
                            children,
                            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
                            null,
                            null,
                            null,
                        )?.use { c ->
                            while (c.moveToNext()) {
                                val id = c.getString(0) ?: continue
                                val name = c.getString(1) ?: continue
                                val mime = c.getString(2).orEmpty()
                                if (name.equals(seg, ignoreCase = true) && mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                                    next = DocumentsContract.buildDocumentUriUsingTree(rootUri, id)
                                    break
                                }
                            }
                        }
                        cur = next ?: return@runCatching
                    }
                    val dirId = DocumentsContract.getDocumentId(cur)
                    val children = DocumentsContract.buildChildDocumentsUriUsingTree(rootUri, dirId)
                    val empty = resolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)?.use { it.count == 0 } == true
                    if (empty) DocumentsContract.deleteDocument(resolver, cur)
                }
            }
        } else {
            val base = File(root)
            for (rel in sorted) {
                val dir = File(base, rel)
                if (dir.isDirectory && dir.canonicalPath != base.canonicalPath) {
                    val children = dir.list()
                    if (children != null && children.isEmpty()) {
                        runCatching { dir.delete() }
                    }
                }
            }
        }
    }

    override val canBackup: Boolean = true

    override fun readSettingsGroup(group: String): Map<String, BackupPrefValue> {
        val prefs = app.getSharedPreferences(group, Context.MODE_PRIVATE)
        val out = LinkedHashMap<String, BackupPrefValue>()
        for ((key, value) in prefs.all) {
            when (value) {
                is String -> out[key] = BackupPrefValue(type = "s", value = value)
                is Boolean -> out[key] = BackupPrefValue(type = "b", value = value.toString())
                is Int -> out[key] = BackupPrefValue(type = "i", value = value.toString())
                is Long -> out[key] = BackupPrefValue(type = "l", value = value.toString())
                is Float -> out[key] = BackupPrefValue(type = "f", value = value.toString())
                is Set<*> -> out[key] = BackupPrefValue(type = "ss", setValues = value.filterIsInstance<String>())
            }
        }
        return out
    }

    override fun writeSettingsGroup(group: String, entries: Map<String, BackupPrefValue>, replace: Boolean): Int {
        val prefs = app.getSharedPreferences(group, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        if (replace) editor.clear()
        var count = 0
        for ((key, entry) in entries) {
            when (entry.type) {
                "s" -> { editor.putString(key, entry.value); count++ }
                "b" -> { entry.value.toBooleanStrictOrNull()?.let { editor.putBoolean(key, it); count++ } }
                "i" -> { entry.value.toIntOrNull()?.let { editor.putInt(key, it); count++ } }
                "l" -> { entry.value.toLongOrNull()?.let { editor.putLong(key, it); count++ } }
                "f" -> { entry.value.toFloatOrNull()?.takeIf { it.isFinite() }?.let { editor.putFloat(key, it); count++ } }
                "ss" -> { editor.putStringSet(key, entry.setValues.toSet()); count++ }
            }
        }
        editor.commit()
        return count
    }

    override suspend fun saveBackupFile(suggestedName: String, content: String): Result<String?> {
        val activity = AppStartup.frontActivity()
            ?: return Result.failure(IllegalStateException("Open the app screen to save a backup."))
        val uri = runCatching {
            activity.askFor("backup_save", ActivityResultContracts.CreateDocument("application/json"), suggestedName)
        }.getOrElse { return Result.failure(it) } ?: return Result.success(null)
        return withContext(Dispatchers.IO) {
            runCatching {
                val out = app.contentResolver.openOutputStream(uri, "wt")
                    ?: error("Could not open destination file for writing.")
                out.use { it.write(content.toByteArray(Charsets.UTF_8)) }
                val name = runCatching {
                    app.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: suggestedName
                name
            }
        }
    }

    override suspend fun openBackupFile(): Result<Pair<String, String>?> {
        val activity = AppStartup.frontActivity()
            ?: return Result.failure(IllegalStateException("Open the app screen to restore a backup."))
        val uri = runCatching {
            activity.askFor(
                "backup_open",
                ActivityResultContracts.OpenDocument(),
                arrayOf("application/json", "text/plain", "*/*"),
            )
        }.getOrElse { return Result.failure(it) } ?: return Result.success(null)
        return withContext(Dispatchers.IO) {
            runCatching {
                val name = runCatching {
                    app.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: "backup.json"
                val bytes = app.contentResolver.openInputStream(uri)?.use { input ->
                    val maxBytes = 10 * 1024 * 1024
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        if (out.size() + n > maxBytes) error("Backup file exceeds 10 MB limit.")
                        out.write(buf, 0, n)
                    }
                    out.toByteArray()
                } ?: error("Could not read backup file.")
                if (bytes.isEmpty()) error("Backup file is empty.")
                name to bytes.toString(Charsets.UTF_8)
            }
        }
    }

    override val canInstallUpdates: Boolean = true

    override fun hasInstallPermission(): Boolean =
        runCatching { app.packageManager.canRequestPackageInstalls() }.getOrDefault(false)

    override fun openInstallPermissionSettings(): String? {
        val activity = AppStartup.resumedActivity ?: return "Open Android Settings > Apps > StreamShelf > Install unknown apps."
        return runCatching {
            activity.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}")),
            )
            null
        }.getOrElse { "Open Android Settings > Apps > StreamShelf > Install unknown apps." }
    }

    private val updateHttpClient: okhttp3.OkHttpClient by lazy {
        okhttp3.OkHttpClient.Builder()
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    override suspend fun downloadUpdateApk(
        url: String,
        expectedSizeBytes: Long,
        expectedSha256: String?,
        onProgress: (downloadedBytes: Long, totalBytes: Long, speedBytesPerSec: Long) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) {
            return@withContext Result.failure(IllegalArgumentException("Invalid update download URL."))
        }
        val updatesDir = File(app.cacheDir, "updates").apply { mkdirs() }
        // Only prune abandoned partial downloads older than 2 minutes so an overlapping retry never
        // deletes another live attempt's temp file.
        val cutoffMs = System.currentTimeMillis() - 120_000L
        updatesDir.listFiles()?.forEach { f ->
            if (f.name.endsWith(".part") && f.lastModified() < cutoffMs) {
                runCatching { f.delete() }
            }
        }
        val tempFile = File.createTempFile("streamshelf-update-", ".part", updatesDir)
        val finalTarget = File(updatesDir, "streamshelf-update.apk")
        val request = okhttp3.Request.Builder()
            .url(url)
            .header("User-Agent", "StreamShelf/${BuildConfig.VERSION_NAME} (Android)")
            .build()
        val call = updateHttpClient.newCall(request)
        val job = kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]
        // Abort the underlying TCP socket immediately on cancel so Retry/Cancel never hangs 20-30s.
        val cancelHandle = job?.invokeOnCompletion { cause ->
            if (cause != null) runCatching { call.cancel() }
        }
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Server returned HTTP ${response.code}."))
                }
                val body = response.body ?: return@withContext Result.failure(IllegalStateException("Empty update response."))
                val headerLen = body.contentLength().takeIf { it > 0L } ?: 0L
                val total = if (headerLen > 0L) headerLen else expectedSizeBytes.coerceAtLeast(0L)
                onProgress(0L, total, 0L)
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                val startNs = System.nanoTime()
                var lastEmitNs = 0L
                val buf = ByteArray(32 * 1024)
                body.byteStream().use { input ->
                    tempFile.outputStream().use { out ->
                        while (true) {
                            if (job != null && !job.isActive) throw kotlinx.coroutines.CancellationException()
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            digest.update(buf, 0, n)
                            downloaded += n
                            val nowNs = System.nanoTime()
                            if (nowNs - lastEmitNs >= 120_000_000L) {
                                val elapsedSec = ((nowNs - startNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                                onProgress(downloaded, total, (downloaded / elapsedSec).toLong())
                                lastEmitNs = nowNs
                            }
                        }
                    }
                }
                if (job != null && !job.isActive) throw kotlinx.coroutines.CancellationException()
                if (downloaded <= 0L) {
                    return@withContext Result.failure(IllegalStateException("Downloaded APK is empty."))
                }
                if (headerLen > 0L && downloaded < headerLen) {
                    return@withContext Result.failure(IllegalStateException("Download interrupted — please retry."))
                }
                onProgress(downloaded, downloaded, 0L)
                if (!expectedSha256.isNullOrBlank()) {
                    val actualHex = digest.digest().joinToString("") { "%02x".format(it) }
                    if (!actualHex.equals(expectedSha256.trim(), ignoreCase = true)) {
                        return@withContext Result.failure(IllegalStateException("SHA-256 checksum mismatch — download discarded."))
                    }
                }
                if (job != null && !job.isActive) throw kotlinx.coroutines.CancellationException()
                if (finalTarget.exists()) runCatching { finalTarget.delete() }
                if (!tempFile.renameTo(finalTarget)) {
                    tempFile.copyTo(finalTarget, overwrite = true)
                    runCatching { tempFile.delete() }
                }
                Result.success(finalTarget.absolutePath)
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            runCatching { tempFile.delete() }
            throw ce
        } catch (t: Throwable) {
            runCatching { tempFile.delete() }
            if (job != null && !job.isActive) throw kotlinx.coroutines.CancellationException()
            Result.failure(t)
        } finally {
            cancelHandle?.dispose()
            if (tempFile.exists()) runCatching { tempFile.delete() }
        }
    }

    override fun installUpdateApk(apkPath: String): String? {
        val file = File(apkPath)
        if (!file.isFile || file.length() <= 0L) return "Update APK file is missing."
        if (!hasInstallPermission()) return openInstallPermissionSettings() ?: "Allow \"Install unknown apps\" for StreamShelf, then tap Install now."
        return runCatching {
            val uri = androidx.core.content.FileProvider.getUriForFile(app, "${app.packageName}.files", file)
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            app.startActivity(intent)
            null
        }.getOrElse { t ->
            t.message ?: "Could not launch the Android package installer."
        }
    }

    /** The core of this process (CoreProvider.factory): FakeCore for -PskipRust builds. */
    fun createCore(): StreamCore {
        if (BuildConfig.FAKE_CORE) return FakeCore().also { it.setTorrentOptions(torrentPrefs().options()) }
        initLogging(BuildConfig.DEBUG)
        val config = config()
        return RustCore.create { listener -> Bridge.withFolders(config, listener, pickedFiles) }
    }

    private fun torrentPrefs() = TorrentPrefsStore(settings(TorrentPrefsStore.NAME)).load()

    /** The folders and settings passed to Rust at start-up. */
    private fun config(): BridgeConfig {
        return BridgeConfig(
            dataDir = app.filesDir.absolutePath,
            cacheDir = app.cacheDir.absolutePath,
            downloadsDir = ownDownloads.absolutePath,
            appVersion = BuildConfig.VERSION_NAME,
            deviceName = listOfNotNull(Build.MANUFACTURER, Build.MODEL).joinToString(" ").ifBlank { "Android" },
            online = runCatching { Connectivity.isOnline(app) }.getOrDefault(true),
            storageKey = runCatching { SecureStore.storageKey(app) }.getOrNull(),
            torrents = torrentPrefs().options(),
            downloadEngine = torrentPrefs().engineOptions(),
            metered = runCatching { Connectivity.isMetered(app) }.getOrDefault(true),
            libraryDir = library.dir(),
            libraryRoots = library.roots(),
        )
    }

    internal companion object {
        private val MANIFEST_SUFFIX = Regex("""/manifest\.json$""", RegexOption.IGNORE_CASE)

        internal fun parseAddonEndpoint(addonUrl: String): AddonEndpoint? {
            val trimmed = addonUrl.trim().substringBefore('#')
            if (!trimmed.startsWith("https://", ignoreCase = true) && !trimmed.startsWith("http://", ignoreCase = true)) {
                return null
            }
            val pathPart = trimmed.substringBefore('?')
            val query = trimmed.substringAfter('?', "").takeIf { it.isNotBlank() }
            val baseUrl = pathPart.trimEnd('/').replace(MANIFEST_SUFFIX, "").trimEnd('/')
            if (baseUrl.isBlank() || baseUrl.equals("https:/", ignoreCase = true) || baseUrl.equals("http:/", ignoreCase = true)) {
                return null
            }
            return AddonEndpoint(baseUrl = baseUrl, query = query)
        }

        private fun parseSimpleJson(src: String): Any? {
            var i = 0
            fun skipWs() {
                while (i < src.length && src[i].isWhitespace()) i++
            }
            fun parseString(): String {
                i++ // skip opening '"'
                val sb = StringBuilder()
                while (i < src.length) {
                    val ch = src[i++]
                    when (ch) {
                        '"' -> return sb.toString()
                        '\\' -> {
                            if (i >= src.length) throw IllegalArgumentException("eof")
                            when (val esc = src[i++]) {
                                '"', '\\', '/' -> sb.append(esc)
                                'b' -> sb.append('\b')
                                'f' -> sb.append('\u000C')
                                'n' -> sb.append('\n')
                                'r' -> sb.append('\r')
                                't' -> sb.append('\t')
                                'u' -> {
                                    if (i + 4 > src.length) throw IllegalArgumentException("unicode")
                                    sb.append(src.substring(i, i + 4).toInt(16).toChar())
                                    i += 4
                                }
                                else -> sb.append(esc)
                            }
                        }
                        else -> sb.append(ch)
                    }
                }
                throw IllegalArgumentException("unterminated string")
            }
            fun parseValue(): Any? {
                skipWs()
                if (i >= src.length) throw IllegalArgumentException("eof")
                return when (src[i]) {
                    '{' -> {
                        i++
                        val map = LinkedHashMap<String, Any?>()
                        skipWs()
                        if (i < src.length && src[i] == '}') { i++; return map }
                        while (true) {
                            skipWs()
                            if (i >= src.length || src[i] != '"') throw IllegalArgumentException("expected key")
                            val k = parseString()
                            skipWs()
                            if (i >= src.length || src[i] != ':') throw IllegalArgumentException("expected ':'")
                            i++
                            map[k] = parseValue()
                            skipWs()
                            if (i < src.length && src[i] == ',') { i++; continue }
                            if (i < src.length && src[i] == '}') { i++; return map }
                            throw IllegalArgumentException("expected ',' or '}'")
                        }
                    }
                    '[' -> {
                        i++
                        val list = ArrayList<Any?>()
                        skipWs()
                        if (i < src.length && src[i] == ']') { i++; return list }
                        while (true) {
                            list.add(parseValue())
                            skipWs()
                            if (i < src.length && src[i] == ',') { i++; continue }
                            if (i < src.length && src[i] == ']') { i++; return list }
                            throw IllegalArgumentException("expected ',' or ']'")
                        }
                    }
                    '"' -> parseString()
                    't' -> if (src.startsWith("true", i)) { i += 4; true } else throw IllegalArgumentException("literal")
                    'f' -> if (src.startsWith("false", i)) { i += 5; false } else throw IllegalArgumentException("literal")
                    'n' -> if (src.startsWith("null", i)) { i += 4; null } else throw IllegalArgumentException("literal")
                    else -> {
                        val start = i
                        while (i < src.length && src[i] !in charArrayOf(',', '}', ']', ' ', '\t', '\r', '\n')) i++
                        val numStr = src.substring(start, i)
                        numStr.toDoubleOrNull() ?: throw IllegalArgumentException("token: $numStr")
                    }
                }
            }
            val parsed = parseValue()
            skipWs()
            if (i != src.length) throw IllegalArgumentException("trailing data")
            return parsed
        }

        internal fun parseAddonCaps(body: String): AddonCaps? = runCatching {
            @Suppress("UNCHECKED_CAST")
            val manifest = parseSimpleJson(body) as? Map<String, Any?> ?: return@runCatching null
            val hasManifestShape = "id" in manifest || "resources" in manifest || "catalogs" in manifest
            if (!hasManifestShape) return@runCatching null
            val topTypes = (manifest["types"] as? List<*>)
                ?.mapNotNull { (it as? String)?.lowercase() }
                ?.toSet()
                .orEmpty()
            var servesMovieMeta = false
            val resources = manifest["resources"] as? List<*>
            if (resources != null) {
                for (r in resources) {
                    when (r) {
                        is String -> if (r.equals("meta", ignoreCase = true) && (topTypes.isEmpty() || "movie" in topTypes)) {
                            servesMovieMeta = true
                        }
                        is Map<*, *> -> {
                            val rName = r["name"] as? String ?: ""
                            if (rName.equals("meta", ignoreCase = true)) {
                                val rTypes = (r["types"] as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                                val hasMovie = if (rTypes.isEmpty()) {
                                    topTypes.isEmpty() || "movie" in topTypes
                                } else {
                                    rTypes.any { it.equals("movie", ignoreCase = true) }
                                }
                                if (hasMovie) servesMovieMeta = true
                            }
                        }
                    }
                }
            }
            val similarCatalogs = ArrayList<SimilarCatalogSpec>()
            val catalogs = manifest["catalogs"] as? List<*>
            if (catalogs != null) {
                for (entry in catalogs) {
                    val cat = entry as? Map<*, *> ?: continue
                    val catType = (cat["type"] as? String)?.lowercase()?.ifBlank { null } ?: continue
                    val catId = (cat["id"] as? String)?.ifBlank { null } ?: continue
                    val catName = (cat["name"] as? String).orEmpty().lowercase()
                    val isSimilarNamed = catId.contains("similar", ignoreCase = true) ||
                        catName.contains("similar") ||
                        catName.contains("recommend")
                    val extras = cat["extra"] as? List<*>
                    var extraName: String? = null
                    if (extras != null) {
                        for (j in extras) {
                            val exName = ((j as? Map<*, *>)?.get("name") as? String).orEmpty()
                            if (exName.equals("similar", ignoreCase = true) ||
                                exName.equals("recommendations", ignoreCase = true) ||
                                exName.equals("recommend", ignoreCase = true) ||
                                (isSimilarNamed && exName.equals("id", ignoreCase = true))
                            ) {
                                extraName = exName
                                break
                            }
                        }
                    }
                    if (extraName == null) {
                        val extraSupported = cat["extraSupported"] as? List<*>
                        if (extraSupported != null) {
                            for (j in extraSupported) {
                                val exName = j as? String ?: continue
                                if (exName.equals("similar", ignoreCase = true) ||
                                    exName.equals("recommendations", ignoreCase = true) ||
                                    exName.equals("recommend", ignoreCase = true) ||
                                    (isSimilarNamed && exName.equals("id", ignoreCase = true))
                                ) {
                                    extraName = exName
                                    break
                                }
                            }
                        }
                    }
                    if (extraName != null) {
                        similarCatalogs += SimilarCatalogSpec(catType, catId, extraName)
                    }
                }
            }
            AddonCaps(servesMovieMeta, similarCatalogs)
        }.getOrNull()

        internal suspend fun discoverAddonCapsWith(
            endpoint: AddonEndpoint,
            cache: MutableMap<String, AddonCaps>,
            fetch: suspend (String) -> String?,
        ): AddonCaps {
            cache[endpoint.cacheKey]?.let { return it }
            val body = fetch(endpoint.url("manifest.json")) ?: return AddonCaps(false, emptyList())
            val caps = parseAddonCaps(body) ?: return AddonCaps(false, emptyList())
            cache[endpoint.cacheKey] = caps
            return caps
        }

        internal fun cinemetaSimilarUrls(type: String, genres: List<String>): List<String> {
            val urls = LinkedHashSet<String>()
            val candidates = ArrayList<String>()
            for (raw in genres) {
                val g = raw.trim()
                if (g.isEmpty()) continue
                candidates += g
                when (g.lowercase()) {
                    "science fiction" -> candidates += "Sci-Fi"
                    "sci-fi & fantasy" -> { candidates += "Sci-Fi"; candidates += "Fantasy" }
                    "action & adventure" -> { candidates += "Action"; candidates += "Adventure" }
                    "war & politics" -> candidates += "War"
                }
                if ('&' in g || '/' in g) {
                    g.split('&', '/').map { it.trim() }.filter { it.isNotEmpty() }.forEach { candidates += it }
                }
            }
            for (g in candidates.distinct()) {
                urls += "https://v3-cinemeta.strem.io/catalog/$type/top/genre=${URLEncoder.encode(g, "UTF-8")}.json"
            }
            urls += "https://v3-cinemeta.strem.io/catalog/$type/top.json"
            return urls.toList()
        }
    }
}

/** Android SharedPreferences as the shared [KeyValueStore]. */
class SharedPrefsStore(context: Context, name: String) : KeyValueStore {
    private val prefs = context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE)
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String?) {
        prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    }
    override fun getBoolean(key: String, default: Boolean): Boolean = prefs.getBoolean(key, default)
    override fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }
    override fun clearKeysWithPrefix(prefix: String) {
        val keys = prefs.all.keys.filter { it.startsWith(prefix) }
        if (keys.isEmpty()) return
        prefs.edit().apply { keys.forEach(::remove) }.apply()
    }
    override fun clearAll() {
        prefs.edit().clear().apply()
    }
}
