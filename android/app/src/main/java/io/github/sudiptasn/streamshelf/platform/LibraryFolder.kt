package io.github.sudiptasn.streamshelf.platform

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.activity.result.contract.ActivityResultContracts
import io.github.sudiptasn.streamshelf.core.CoreProvider
import io.github.sudiptasn.streamshelf.data.AppStartup
import io.github.sudiptasn.streamshelf.platform.DownloadFolder.Now
import io.github.sudiptasn.streamshelf.platform.DownloadFolder.Usual
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The folder finished downloads go to: Download/StreamShelf, where every file manager finds them, one
 * the user picked, or the app's own. Unfinished ones are always in the app's own ([ownDir]).
 */
internal class LibraryFolder(private val app: Context, private val ownDir: File, private val files: PickedFolderFiles) : DownloadFolder {
    private val prefs = app.getSharedPreferences("library", Context.MODE_PRIVATE)

    @Suppress("DEPRECATION") // plain paths work there on every version, without a permission from Android 11 on
    private val publicDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), NAME)

    @Suppress("DEPRECATION")
    private val legacyPublicDirs = LEGACY_NAMES.map { File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), it) }

    /** [PUBLIC], [OWN], or the address of a picked folder. */
    private var chosen: String
        get() = prefs.getString(KEY_CHOSEN, null) ?: PUBLIC
        set(value) = prefs.edit().putString(KEY_CHOSEN, value).apply()

    /** Picked folders that are not used any more, and can still hold downloads. */
    private val before: List<String> get() = prefs.getStringSet(KEY_BEFORE, null).orEmpty().toList()

    private val _now = MutableStateFlow(look())
    override val now: StateFlow<Now> get() = _now

    /** For `BridgeConfig.libraryDir`. */
    fun dir(): String = when (val it = chosen) {
        PUBLIC -> if (mayWritePublic() && makePublic()) publicDir.path.also { _now.value = look() } else ownDir.path
        OWN -> ownDir.path
        else -> it
    }

    /** For `BridgeConfig.libraryRoots`. Keeps legacy Download/VeloDL and Download/StreamDL so older downloads remain discoverable. */
    fun roots(): List<String> = (listOf(publicDir.path) + legacyPublicDirs.map { it.path } + before).distinct()

    private fun mayWritePublic(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R || app.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    private fun makePublic(): Boolean {
        val there = publicDir.isDirectory
        // Before the app makes it: what is in it then is from an earlier installation.
        if (!prefs.contains(KEY_OLDER)) {
            val hasAnyOlder = (listOf(publicDir) + legacyPublicDirs).any { dir ->
                File(dir, "Movies").exists() || File(dir, "Shows").exists()
            }
            prefs.edit().putBoolean(KEY_OLDER, hasAnyOlder).apply()
        }
        if (!there && !publicDir.mkdirs() && !publicDir.isDirectory) return false
        // The gallery leaves the folder alone; file managers and players show it.
        runCatching { File(publicDir, NO_MEDIA).createNewFile() }
        return true
    }

    private fun look(): Now = when (val it = chosen) {
        PUBLIC -> {
            val usable = mayWritePublic()
            Now(nameOf(if (usable) Usual.PUBLIC else Usual.APP_ONLY), if (usable) Usual.PUBLIC else Usual.APP_ONLY, canOpen = usable, hasOlder = usable && prefs.getBoolean(KEY_OLDER, false))
        }
        OWN -> Now(nameOf(Usual.APP_ONLY), Usual.APP_ONLY, canOpen = false)
        else -> Now(PickedFolderFiles.nameOf(DocumentsContract.getDocumentId(Uri.parse(it))), null, canOpen = true)
    }

    override fun nameOf(usual: Usual): String = when (usual) {
        Usual.PUBLIC -> "Download/$NAME"
        Usual.APP_ONLY -> "Only in the app"
    }

    /** Android 8 to 10 ask before an app may write to the public folder: once, when there is something to download. */
    suspend fun askOnce() {
        if (chosen != PUBLIC || mayWritePublic() || prefs.getBoolean(KEY_ASKED, false)) return
        AppStartup.frontActivity() ?: return
        prefs.edit().putBoolean(KEY_ASKED, true).apply()
        if (ask()) apply(PUBLIC)
    }

    private suspend fun ask(): Boolean {
        val activity = AppStartup.frontActivity() ?: return false
        return activity.askFor("storage", ActivityResultContracts.RequestPermission(), Manifest.permission.WRITE_EXTERNAL_STORAGE) == true
    }

    override suspend fun use(usual: Usual): String? {
        if (usual == Usual.PUBLIC && !mayWritePublic() && !ask()) return "StreamShelf may not write to ${nameOf(usual)}. Allow it in Android's settings."
        apply(if (usual == Usual.PUBLIC) PUBLIC else OWN)
        return null
    }

    override suspend fun pick(older: Boolean): String? {
        val activity = AppStartup.frontActivity() ?: return null
        val at = if (older) publicDocument() else (chosen.takeIf { it.startsWith("content://") }?.let(Uri::parse) ?: publicDocument())
        val tree = try {
            activity.askFor("folder", ActivityResultContracts.OpenDocumentTree(), at) ?: return null
        } catch (e: ActivityNotFoundException) {
            return "This device has no folder picker"
        }
        if (tree.authority != PickedFolderFiles.PROVIDER) return "Choose a folder on this device or its SD card"
        return withContext(Dispatchers.IO) {
            try {
                app.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            } catch (e: SecurityException) {
                return@withContext "This folder cannot be used"
            }
            val docUri = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val docId = runCatching { DocumentsContract.getDocumentId(docUri) }.getOrNull().orEmpty()
            val publicDocId = "primary:${Environment.DIRECTORY_DOWNLOADS}/$NAME"
            if (docId.equals(publicDocId, ignoreCase = true) && mayWritePublic()) {
                apply(PUBLIC)
                return@withContext null
            }
            val root = rootIn(docUri.toString()) ?: return@withContext "This folder cannot be written to"
            apply(root)
            null
        }
    }

    /**
     * Uses the folder the user explicitly picked without nesting an extra `StreamShelf`/`StreamShelf`
     * directory inside it. Ensures `.nomedia` exists (best-effort) only to check writability.
     */
    private fun rootIn(picked: String): String? {
        val hasMark = files.list(picked)?.any { it.name == NO_MEDIA } == true
        return picked.takeIf { hasMark || files.write(picked, NO_MEDIA, ByteArray(0)) }
    }

    private suspend fun apply(choice: String) {
        val old = chosen
        if (old.startsWith("content://") && old != choice) prefs.edit().putStringSet(KEY_BEFORE, (before + old).toSet()).apply()
        chosen = choice
        // Given back, or decided against.
        if (choice != PUBLIC) prefs.edit().putBoolean(KEY_OLDER, false).apply()
        withContext(Dispatchers.IO) { CoreProvider.await().setLibraryDir(dir()) }
        _now.value = look()
    }

    override fun open(): String? {
        val activity = AppStartup.resumedActivity ?: return null
        val view = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val folder = if (chosen == PUBLIC) publicDocument() else Uri.parse(chosen)
            val document = DocumentsContract.buildDocumentUri(PickedFolderFiles.PROVIDER, DocumentsContract.getDocumentId(folder))
            Intent(Intent.ACTION_VIEW).setDataAndType(document, Document.MIME_TYPE_DIR)
        } else {
            // The file manager of older versions stops when it is given a folder: it takes only the top ones, such as Downloads.
            if (chosen != PUBLIC) return "Open your file manager and go to ${now.value.name}"
            Intent(Intent.ACTION_VIEW).setDataAndType(DocumentsContract.buildRootUri(DOWNLOADS_PROVIDER, "downloads"), ROOT_TYPE)
        }
        return try {
            activity.startActivity(view)
            null
        } catch (e: ActivityNotFoundException) {
            "Open your file manager and go to ${now.value.name}"
        } catch (e: SecurityException) {
            "Open your file manager and go to ${now.value.name}"
        }
    }

    private fun publicDocument(): Uri = DocumentsContract.buildDocumentUri(PickedFolderFiles.PROVIDER, "primary:${Environment.DIRECTORY_DOWNLOADS}/$NAME")

    private companion object {
        const val NAME = "StreamShelf"
        val LEGACY_NAMES = listOf("StremShelf", "VeloDL", "StreamDL")
        const val DOWNLOADS_PROVIDER = "com.android.providers.downloads.documents"
        const val ROOT_TYPE = "vnd.android.document/root"
        const val NO_MEDIA = ".nomedia"
        const val PUBLIC = "public"
        const val OWN = "own"
        const val KEY_CHOSEN = "folder"
        const val KEY_BEFORE = "before"
        const val KEY_ASKED = "asked"
        const val KEY_OLDER = "older"
    }
}
