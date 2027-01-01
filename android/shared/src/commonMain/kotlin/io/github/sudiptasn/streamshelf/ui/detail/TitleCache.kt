package io.github.sudiptasn.streamshelf.ui.detail

import io.github.sudiptasn.streamshelf.bridge.LibraryItem
import io.github.sudiptasn.streamshelf.bridge.MetaDetail
import io.github.sudiptasn.streamshelf.bridge.MetaPreview
import io.github.sudiptasn.streamshelf.platform.monotonicMillis
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

/**
 * What the app knows of a title before its addons are asked: the poster that was tapped (name,
 * picture, year), or the details loaded a while ago. A title's page opens with that and fills in
 * the rest. In memory only; synchronized for shared access from [io.github.sudiptasn.streamshelf.player.CoreNextUpSource].
 */
object TitleCache {
    private const val MAX_HINTS = 40
    private const val MAX_DETAILS = 20

    /** New episodes and changed pages come through on every visit anyway; this only limits what is shown for a moment. */
    private const val DETAILS_MS = 60 * 60_000L

    private class Loaded(val meta: MetaDetail, val at: Long)

    private val lock = SynchronizedObject()

    /** Oldest first (LRU via remove + re-insert on read). */
    private val hints = LinkedHashMap<String, MetaDetail>()
    private val details = LinkedHashMap<String, Loaded>()

    private fun key(kind: String, id: String) = "$kind|$id"

    /** A poster was tapped. */
    fun tapped(item: MetaPreview) = hint(
        MetaDetail(
            id = item.id, kind = item.kind, name = item.name, poster = item.poster, background = item.background, logo = item.logo,
            description = item.description, releaseInfo = item.releaseInfo, year = item.year, runtime = null,
            imdbRating = item.imdbRating, genres = item.genres, cast = emptyList(), directors = emptyList(),
            videos = emptyList(), defaultVideoId = null, inLibrary = false, watched = false,
            resumeVideoId = null, resumePositionMs = 0,
        ),
    )

    /** A poster of the library or of Continue watching was tapped. */
    fun tapped(item: LibraryItem) = hint(
        MetaDetail(
            id = item.id, kind = item.kind, name = item.name, poster = item.poster, background = null, logo = null,
            description = null, releaseInfo = null, year = null, runtime = null,
            imdbRating = null, genres = emptyList(), cast = emptyList(), directors = emptyList(),
            videos = emptyList(), defaultVideoId = null, inLibrary = false, watched = false,
            resumeVideoId = null, resumePositionMs = 0,
        ),
    )

    private fun hint(meta: MetaDetail) = synchronized(lock) {
        val key = key(meta.kind, meta.id)
        hints.remove(key)
        hints[key] = meta
        while (hints.size > MAX_HINTS) hints.remove(hints.keys.first())
    }

    /** What the tapped poster said of the title: enough for the top of its page, nothing to play. */
    fun hint(kind: String, id: String): MetaDetail? = synchronized(lock) {
        val k = key(kind, id)
        val found = hints.remove(k) ?: return@synchronized null
        hints[k] = found
        found
    }

    /** The title's details were loaded. */
    fun loaded(kind: String, id: String, meta: MetaDetail) = synchronized(lock) {
        val key = key(kind, id)
        details.remove(key)
        details[key] = Loaded(meta, monotonicMillis())
        while (details.size > MAX_DETAILS) details.remove(details.keys.first())
    }

    /** The details as they were loaded last, if that was not long ago (promotes entry for true LRU). */
    fun details(kind: String, id: String): MetaDetail? = synchronized(lock) {
        val k = key(kind, id)
        val entry = details.remove(k) ?: return@synchronized null
        if (monotonicMillis() - entry.at >= DETAILS_MS) return@synchronized null
        details[k] = entry
        entry.meta
    }

    /** Drops all in-memory hints and cached title details. */
    fun clear() = synchronized(lock) {
        hints.clear()
        details.clear()
    }
}
