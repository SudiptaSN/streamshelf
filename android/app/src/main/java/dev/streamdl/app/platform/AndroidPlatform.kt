package dev.streamdl.app.platform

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
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.toBitmap
import dev.streamdl.app.BuildConfig
import dev.streamdl.app.R
import dev.streamdl.app.bridge.Bridge
import dev.streamdl.app.bridge.BridgeConfig
import dev.streamdl.app.bridge.initLogging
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
import org.json.JSONObject
import dev.streamdl.app.local.LocalMediaParser
import dev.streamdl.app.core.FakeCore
import dev.streamdl.app.core.RustCore
import dev.streamdl.app.core.StreamCore
import dev.streamdl.app.data.AppStartup
import dev.streamdl.app.data.Connectivity
import dev.streamdl.app.data.SecureStore
import dev.streamdl.app.listen.Listen
import dev.streamdl.app.live.Listening
import dev.streamdl.app.player.OtherPlayerActivity
import dev.streamdl.app.player.PlayRequest
import dev.streamdl.app.player.PlayerIntents
import dev.streamdl.app.torrents.TorrentPrefsStore
import dev.streamdl.app.ui.common.imageModel
import dev.streamdl.app.work.DownloadNotifications
import dev.streamdl.app.work.DownloadWork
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
        val activity = AppStartup.resumedActivity ?: return "Open Android Settings > Apps > VeloDL."
        return runCatching {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, Uri.parse("package:${app.packageName}"))
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}"))
            }
            activity.startActivity(intent)
            null
        }.getOrElse { "Open Android Settings > Apps > VeloDL > Set as default." }
    }

    override suspend fun fetchText(url: String, timeoutMs: Int): String? = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) return@withContext null
        val conn = (URL(url).openConnection() as? HttpURLConnection) ?: return@withContext null
        try {
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.requestMethod = "GET"
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "VeloDL/${BuildConfig.VERSION_NAME} (Android)")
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
            runCatching {
                app.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)).toString()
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

    override suspend fun fetchSimilarTitles(
        metaId: String,
        kind: String,
        genres: List<String>,
        year: Int?,
        addonUrls: List<String>,
    ): List<SimilarItem> = withContext(Dispatchers.IO) {
        val type = if (kind == "series") "series" else "movie"
        // 1. Auto-detect installed AIO Metadata addon (zero hardcoded private URLs in repo).
        val aiomRoot = addonUrls
            .firstOrNull { it.contains("aiometadata", ignoreCase = true) }
            ?.substringBefore("/manifest.json")
            ?.trimEnd('/')
        if (!aiomRoot.isNullOrBlank() && metaId.startsWith("tt")) {
            val aiomBody = fetchText("$aiomRoot/catalog/$type/aiom.similar/similar=${URLEncoder.encode(metaId, "UTF-8")}.json", 10_000)
            if (!aiomBody.isNullOrBlank()) {
                val parsed = parseCatalogSimilar(aiomBody, type, metaId, limit = 24)
                if (parsed.isNotEmpty()) return@withContext parsed
            }
        }
        // 2. Universal zero-key Cinemeta fallback ranked by genre overlap + rating + year closeness.
        val targetGenres = genres.map { it.lowercase() }.toSet()
        val primaryGenre = genres.firstOrNull()?.takeIf { it.isNotBlank() }
        val url = if (primaryGenre != null) {
            "https://v3-cinemeta.strem.io/catalog/$type/top/genre=${URLEncoder.encode(primaryGenre, "UTF-8")}.json"
        } else {
            "https://v3-cinemeta.strem.io/catalog/$type/top.json"
        }
        val body = fetchText(url, 10_000) ?: return@withContext emptyList()
        runCatching {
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
    }

    private fun parseCatalogSimilar(body: String, fallbackType: String, excludeId: String, limit: Int): List<SimilarItem> =
        runCatching {
            val metas = JSONObject(body).optJSONArray("metas") ?: return@runCatching emptyList()
            val out = ArrayList<SimilarItem>()
            for (i in 0 until metas.length()) {
                if (out.size >= limit) break
                val m = metas.optJSONObject(i) ?: continue
                val id = m.optString("id").takeIf { it.startsWith("tt") && it != excludeId } ?: continue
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
}
