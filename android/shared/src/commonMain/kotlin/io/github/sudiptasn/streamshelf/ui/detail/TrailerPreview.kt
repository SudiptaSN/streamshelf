package io.github.sudiptasn.streamshelf.ui.detail

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

private val YOUTUBE_ID_REGEX = Regex("""^[A-Za-z0-9_-]{6,20}$""")

/** Extracts a YouTube video ID from watch, short, share, shorts, or embed URLs. */
fun extractYouTubeId(url: String): String? {
    val clean = url.trim()
    if (clean.isEmpty()) return null
    val lower = clean.lowercase()
    val candidate = when {
        "youtu.be/" in lower -> {
            clean.substringAfter("youtu.be/", "")
                .substringBefore('?')
                .substringBefore('&')
                .substringBefore('/')
                .substringBefore('#')
        }
        "youtube.com/watch" in lower || "youtube-nocookie.com/watch" in lower -> {
            val query = clean.substringAfter('?', "").substringBefore('#')
            query.split('&')
                .firstOrNull { it.startsWith("v=", ignoreCase = true) }
                ?.substringAfter('=')
        }
        "youtube.com/embed/" in lower -> {
            clean.substringAfter("embed/", "")
                .substringBefore('?')
                .substringBefore('/')
                .substringBefore('#')
        }
        "youtube-nocookie.com/embed/" in lower -> {
            clean.substringAfter("embed/", "")
                .substringBefore('?')
                .substringBefore('/')
                .substringBefore('#')
        }
        "youtube.com/shorts/" in lower -> {
            clean.substringAfter("shorts/", "")
                .substringBefore('?')
                .substringBefore('/')
                .substringBefore('#')
        }
        else -> null
    }?.trim()
    return candidate?.takeIf { YOUTUBE_ID_REGEX.matches(it) }
}

/** Plays a YouTube trailer inline inside the detail page with close and external-app controls. */
@Composable
expect fun InlineTrailerPlayer(
    videoId: String,
    title: String,
    modifier: Modifier = Modifier,
    onClose: () -> Unit,
    onOpenOutside: () -> Unit,
)
