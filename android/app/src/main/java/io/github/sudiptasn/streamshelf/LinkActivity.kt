package io.github.sudiptasn.streamshelf

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import io.github.sudiptasn.streamshelf.ui.addons.AppLinks

/**
 * Handles `stremio://` links, `magnet:` URIs, and `.torrent` files tapped in the browser or a file
 * manager. It has no screen of its own: it reads/hands the request to the shared UI, brings
 * [MainActivity] forward without creating duplicate tasks, and finishes immediately.
 *
 * Links and hashes are never logged.
 */
class LinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.data
        var handled = false
        if (savedInstanceState == null && uri != null) {
            val scheme = uri.scheme?.lowercase()
            val mime = intent?.type?.lowercase()
            val path = uri.path?.lowercase().orEmpty()
            when {
                scheme == "stremio" -> {
                    AppLinks.open(uri.toString())
                    handled = true
                }
                scheme == "magnet" -> {
                    AppLinks.openMagnet(uri.toString())
                    handled = true
                }
                mime == "application/x-bittorrent" || path.endsWith(".torrent") || uri.toString().lowercase().contains(".torrent") -> {
                    val bytes = readTorrentBytes(uri)
                    if (bytes != null && bytes.isNotEmpty()) {
                        AppLinks.openTorrentFile(displayNameOf(uri), bytes)
                        handled = true
                    }
                }
            }
            if (handled) {
                packageManager.getLaunchIntentForPackage(packageName)?.let { app ->
                    app.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    startActivity(app)
                }
            }
        }
        finish() // before onResume: Theme.NoDisplay asks for it
    }

    private fun readTorrentBytes(uri: Uri): ByteArray? = runCatching {
        contentResolver.openInputStream(uri)?.use { input ->
            // Guard against accidental huge files: .torrent files are well under 16 MB.
            val maxBytes = 16 * 1024 * 1024
            val buffer = ByteArray(8192)
            val out = java.io.ByteArrayOutputStream()
            var total = 0
            while (true) {
                val n = input.read(buffer)
                if (n <= 0) break
                total += n
                if (total > maxBytes) return null
                out.write(buffer, 0, n)
            }
            out.toByteArray()
        }
    }.getOrNull()

    private fun displayNameOf(uri: Uri): String {
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val name = c.getString(0)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "download.torrent"
    }
}
