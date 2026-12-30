package io.github.sudiptasn.streamshelf.ui.common

import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.size.Precision
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

/**
 * Lightweight, deduplicated image pre-warmer so posters and episode stills start downloading as
 * soon as metadata arrives instead of waiting for Compose layout inside lazy lists.
 */
object ImagePrefetch {
    private const val MAX_SEEN = 250
    private val lock = SynchronizedObject()
    private val seen = LinkedHashSet<String>()

    private fun markSeen(url: String): Boolean = synchronized(lock) {
        if (!seen.add(url)) return@synchronized false
        while (seen.size > MAX_SEEN) {
            val it = seen.iterator()
            if (it.hasNext()) {
                it.next()
                it.remove()
            }
        }
        true
    }

    fun warmPosters(context: PlatformContext, urls: List<String?>, limit: Int = 24) {
        if (urls.isEmpty()) return
        val loader = runCatching { SingletonImageLoader.get(context) }.getOrNull() ?: return
        var count = 0
        for (raw in urls) {
            if (count >= limit) break
            val sized = posterThumbUrl(raw)?.takeIf { it.startsWith("http") } ?: continue
            if (!markSeen(sized)) continue
            loader.enqueue(
                ImageRequest.Builder(context)
                    .data(sized)
                    .size(342, 513)
                    .precision(Precision.INEXACT)
                    .build(),
            )
            count++
        }
    }

    fun warmBackdrop(context: PlatformContext, url: String?) {
        val sized = backdropThumbUrl(url)?.takeIf { it.startsWith("http") } ?: return
        if (!markSeen(sized)) return
        val loader = runCatching { SingletonImageLoader.get(context) }.getOrNull() ?: return
        loader.enqueue(
            ImageRequest.Builder(context)
                .data(sized)
                .size(780, 439)
                .precision(Precision.INEXACT)
                .build(),
        )
    }

    fun warmEpisodes(context: PlatformContext, urls: List<String?>, limit: Int = 6) {
        if (urls.isEmpty()) return
        val loader = runCatching { SingletonImageLoader.get(context) }.getOrNull() ?: return
        var count = 0
        for (raw in urls) {
            if (count >= limit) break
            val sized = episodeThumbUrl(raw)?.takeIf { it.startsWith("http") } ?: continue
            if (!markSeen(sized)) continue
            loader.enqueue(
                ImageRequest.Builder(context)
                    .data(sized)
                    .size(300, 169)
                    .precision(Precision.INEXACT)
                    .build(),
            )
            count++
        }
    }
}
