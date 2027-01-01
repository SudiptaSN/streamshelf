package io.github.sudiptasn.streamshelf.ui.streams

import androidx.compose.ui.text.intl.Locale
import io.github.sudiptasn.streamshelf.bridge.CoreEvent
import io.github.sudiptasn.streamshelf.bridge.MetaSnapshot
import io.github.sudiptasn.streamshelf.bridge.StreamItem
import io.github.sudiptasn.streamshelf.core.StreamCore
import io.github.sudiptasn.streamshelf.core.ioDispatcher
import io.github.sudiptasn.streamshelf.core.newRequestId
import io.github.sudiptasn.streamshelf.platform.KeyValueStore
import io.github.sudiptasn.streamshelf.platform.monotonicMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Settings > Smart & Season Downloads. Tuned for 1080p torrent-first free setup by default. */
data class SmartPrefs(
    val episodeGb: Int = 5,
    val movieGb: Int = 12,
    /** 720, 1080 or 2160. */
    val maxHeight: Int = 1080,
    /** The language of the subtitles saved with every download ("en"); empty: none are saved. */
    val subtitles: String = "en",
    /** Optional extra subtitle languages to save offline alongside [subtitles] (up to 3 extras). */
    val extraSubtitleLanguages: List<String> = emptyList(),
    /** Prefer Torrents (P2P) over HTTP direct links. */
    val preferTorrents: Boolean = true,
    /** Allow HTTP fallback when no suitable torrent is available. */
    val allowHttpFallback: Boolean = true,
    /** Prefer season packs when downloading an entire season. */
    val preferSeasonPack: Boolean = true,
    /** Exclude season/multi-episode/franchise packs when smart-picking streams. */
    val skipPacks: Boolean = false,
    /** Skip already-watched episodes when tapping "Download Season X". */
    val skipWatchedInSeason: Boolean = true,
    /** Minimum seeders required for full uploader priority ranking. */
    val minPreferredSeeders: Int = 15,
    /** Editable uploader preference order (empty = rank any uploader purely by seeders & quality). */
    val uploaderOrder: List<String> = DEFAULT_UPLOADER_ORDER,
    /** Automatically remove watched downloaded episodes after [autoDeleteWatchedHours]. Off by default. */
    val autoDeleteWatched: Boolean = false,
    /** Retention delay in hours after an episode is marked/seen as watched (`0` = immediately). */
    val autoDeleteWatchedHours: Int = 72,
    /** Opt-in: also auto-delete matching pre-existing local library files. Off by default for safety. */
    val autoDeleteWatchedIncludeLocal: Boolean = false,
) {
    fun wishFor(
        video: MetaSnapshot,
        runtime: String?,
        deviceLanguage: String = Locale.current.language,
        preferredUploader: String? = null,
        preferPack: Boolean = false,
        targetSeason: Int? = null,
    ): SmartWish {
        val movie = video.season == null && video.episode == null
        val gb = if (movie) movieGb else episodeGb
        return SmartWish(
            title = video.name,
            movie = movie,
            limitBytes = if (gb > 0) gb * GB else null,
            maxHeight = maxHeight,
            minutes = runtimeMinutes(runtime),
            languages = setOf("en", deviceLanguage.lowercase()),
            subtitles = subtitles.isNotEmpty(),
            preferTorrents = preferTorrents,
            allowHttpFallback = allowHttpFallback,
            minPreferredSeeders = minPreferredSeeders,
            uploaderOrder = uploaderOrder,
            preferredUploader = preferredUploader,
            preferSeasonPack = preferPack && !skipPacks,
            skipPacks = skipPacks,
            targetSeason = targetSeason,
        )
    }

    /** Comma-separated primary + extra subtitle languages for offline saving (empty when off). */
    fun subtitleLanguageList(): String = buildList {
        if (subtitles.isNotBlank()) add(subtitles.trim().lowercase())
        extraSubtitleLanguages.forEach { raw ->
            val code = raw.trim().lowercase()
            if (code.isNotEmpty() && code !in this) add(code)
        }
    }.take(4).joinToString(",")

    companion object {
        val EPISODE_CHOICES = listOf(1, 2, 3, 5, 10, 0)
        val MOVIE_CHOICES = listOf(2, 3, 5, 10, 12, 20, 0)
        val HEIGHT_CHOICES = listOf(720, 1080, 2160)
        val SEEDER_CHOICES = listOf(5, 10, 15, 25, 50)
        val AUTO_DELETE_HOUR_CHOICES = listOf(0, 24, 72, 168, 720)

        val SUBTITLE_CHOICES = listOf(
            "" to "Off", "en" to "English", "es" to "Spanish", "fr" to "French", "de" to "German", "it" to "Italian",
            "pt" to "Portuguese", "pl" to "Polish", "nl" to "Dutch", "he" to "Hebrew", "ar" to "Arabic", "ru" to "Russian", "tr" to "Turkish",
        )
    }
}

class SmartPrefsStore(private val store: KeyValueStore) {
    fun load(): SmartPrefs {
        val usual = SmartPrefs()
        fun number(key: String, min: Int, default: Int) = store.getString(key)?.toIntOrNull()?.takeIf { it >= min } ?: default
        fun exact(key: String, choices: List<Int>, default: Int) = store.getString(key)?.toIntOrNull()?.takeIf { it in choices } ?: default
        // Preserve an intentionally cleared empty list ("") separately from an unset key (null).
        val rawUploaders = store.getString(KEY_UPLOADERS)
        val savedOrder = if (rawUploaders == null) {
            usual.uploaderOrder
        } else {
            rawUploaders
                .split(',')
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
        }
        return SmartPrefs(
            episodeGb = number(KEY_EPISODE, 0, usual.episodeGb),
            movieGb = number(KEY_MOVIE, 0, usual.movieGb),
            maxHeight = exact(KEY_HEIGHT, SmartPrefs.HEIGHT_CHOICES, usual.maxHeight),
            subtitles = store.getString(KEY_SUBTITLES)?.takeIf { saved -> SmartPrefs.SUBTITLE_CHOICES.any { it.first == saved } } ?: usual.subtitles,
            extraSubtitleLanguages = store.getString(KEY_EXTRA_SUBTITLES)
                .orEmpty()
                .split(',')
                .map { it.trim().lowercase() }
                .filter { code -> code.isNotEmpty() && SmartPrefs.SUBTITLE_CHOICES.any { it.first == code } }
                .distinct()
                .take(3),
            preferTorrents = store.getBoolean(KEY_PREFER_TORRENTS, usual.preferTorrents),
            allowHttpFallback = store.getBoolean(KEY_HTTP_FALLBACK, usual.allowHttpFallback),
            preferSeasonPack = store.getBoolean(KEY_SEASON_PACK, usual.preferSeasonPack),
            skipPacks = store.getBoolean(KEY_SKIP_PACKS, usual.skipPacks),
            skipWatchedInSeason = store.getBoolean(KEY_SKIP_WATCHED, usual.skipWatchedInSeason),
            minPreferredSeeders = number(KEY_MIN_SEEDERS, 0, usual.minPreferredSeeders),
            uploaderOrder = savedOrder,
            autoDeleteWatched = store.getBoolean(KEY_AUTO_DELETE_WATCHED, usual.autoDeleteWatched),
            autoDeleteWatchedHours = number(KEY_AUTO_DELETE_HOURS, 0, usual.autoDeleteWatchedHours),
            autoDeleteWatchedIncludeLocal = store.getBoolean(KEY_AUTO_DELETE_LOCAL, usual.autoDeleteWatchedIncludeLocal),
        )
    }

    fun save(prefs: SmartPrefs) {
        store.putString(KEY_EPISODE, prefs.episodeGb.toString())
        store.putString(KEY_MOVIE, prefs.movieGb.toString())
        store.putString(KEY_HEIGHT, prefs.maxHeight.toString())
        store.putString(KEY_SUBTITLES, prefs.subtitles)
        store.putString(KEY_EXTRA_SUBTITLES, prefs.extraSubtitleLanguages.distinct().take(3).joinToString(","))
        store.putBoolean(KEY_PREFER_TORRENTS, prefs.preferTorrents)
        store.putBoolean(KEY_HTTP_FALLBACK, prefs.allowHttpFallback)
        store.putBoolean(KEY_SEASON_PACK, prefs.preferSeasonPack)
        store.putBoolean(KEY_SKIP_PACKS, prefs.skipPacks)
        store.putBoolean(KEY_SKIP_WATCHED, prefs.skipWatchedInSeason)
        store.putString(KEY_MIN_SEEDERS, prefs.minPreferredSeeders.toString())
        store.putString(KEY_UPLOADERS, prefs.uploaderOrder.joinToString(","))
        store.putBoolean(KEY_AUTO_DELETE_WATCHED, prefs.autoDeleteWatched)
        store.putString(KEY_AUTO_DELETE_HOURS, prefs.autoDeleteWatchedHours.coerceAtLeast(0).toString())
        store.putBoolean(KEY_AUTO_DELETE_LOCAL, prefs.autoDeleteWatchedIncludeLocal)
    }

    private companion object {
        const val KEY_EPISODE = "smart_episode_gb"
        const val KEY_MOVIE = "smart_movie_gb"
        const val KEY_HEIGHT = "smart_max_height"
        const val KEY_SUBTITLES = "smart_subtitles"
        const val KEY_EXTRA_SUBTITLES = "smart_extra_subtitles"
        const val KEY_PREFER_TORRENTS = "smart_prefer_torrents"
        const val KEY_HTTP_FALLBACK = "smart_http_fallback"
        const val KEY_SEASON_PACK = "smart_season_pack"
        const val KEY_SKIP_PACKS = "smart_skip_packs"
        const val KEY_SKIP_WATCHED = "smart_skip_watched"
        const val KEY_MIN_SEEDERS = "smart_min_seeders"
        const val KEY_UPLOADERS = "smart_uploader_order"
        const val KEY_AUTO_DELETE_WATCHED = "smart_auto_delete_watched"
        const val KEY_AUTO_DELETE_HOURS = "smart_auto_delete_hours"
        const val KEY_AUTO_DELETE_LOCAL = "smart_auto_delete_local"
    }
}

internal suspend fun gatherStreams(
    core: StreamCore,
    video: MetaSnapshot,
    enough: (List<StreamItem>) -> Boolean = { false },
    graceMs: Long = GRACE_MS,
    acceptable: (StreamItem) -> Boolean,
): List<StreamItem> {
    val id = newRequestId()
    val found = ArrayList<StreamItem>()
    var finished = false
    try {
        coroutineScope {
            val answers = Channel<CoreEvent>(Channel.UNLIMITED)
            val listening = launch {
                core.events
                    .onSubscription { withContext(ioDispatcher) { core.requestStreams(id, video.kind, video.metaId, video.videoId) } }
                    .collect { event ->
                        if ((event is CoreEvent.StreamsLoaded && event.requestId == id) || (event is CoreEvent.StreamsFinished && event.requestId == id)) {
                            answers.send(event)
                        }
                    }
            }
            var until = monotonicMillis() + LIMIT_MS
            var hasOne = false
            while (!finished) {
                val left = until - monotonicMillis()
                val event = (if (left > 0) withTimeoutOrNull(left) { answers.receive() } else null) ?: break
                if (event is CoreEvent.StreamsLoaded) {
                    found += event.group.streams
                    if (enough(found)) break
                    if (!hasOne && event.group.streams.any(acceptable)) {
                        hasOne = true
                        until = minOf(until, monotonicMillis() + graceMs)
                    }
                } else {
                    finished = true
                }
            }
            listening.cancel()
        }
    } finally {
        if (!finished) CoroutineScope(ioDispatcher).launch { runCatching { core.cancelStreams(id) } }
    }
    return found
}

internal const val GB = 1L shl 30
private const val GRACE_MS = 12_000L
private const val LIMIT_MS = 60_000L
