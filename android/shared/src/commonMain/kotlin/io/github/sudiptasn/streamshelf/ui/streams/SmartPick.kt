package io.github.sudiptasn.streamshelf.ui.streams

import io.github.sudiptasn.streamshelf.bridge.StreamItem
import io.github.sudiptasn.streamshelf.bridge.StreamSource
import io.github.sudiptasn.streamshelf.ui.common.formatBytes

// The choice behind single-video and whole-season smart downloads. Plain Kotlin (tested on host).
//
// Addons describe a stream in free text ("Examplio\n1080p", "Some.Show.S01E02.1080p.WEB-DL...",
// "👤 120 💾 4.1 GB"): everything here is read from that, and what is not said counts as unknown.

/** Default uploader priority preset (editable/clearable in Settings → Smart & Season Downloads). */
val DEFAULT_UPLOADER_ORDER = listOf(
    "EZTVx",
    "QxR",
    "NeoNoir",
    "KONTRAST",
    "ELiTE",
    "TGx",
    "YTS",
    "DHT",
)

/** What is asked of the stream to download. */
data class SmartWish(
    val title: String,
    val movie: Boolean,
    val limitBytes: Long?,
    val maxHeight: Int,
    val minutes: Int? = null,
    val languages: Set<String> = setOf("en"),
    val subtitles: Boolean = true,
    val worked: String? = null,
    /** Prefer Torrents (P2P) over HTTP direct links. */
    val preferTorrents: Boolean = true,
    /** Fall back to HTTP streams when no acceptable torrent is available. */
    val allowHttpFallback: Boolean = true,
    /** Seeders needed for an uploader to earn full priority boost. */
    val minPreferredSeeders: Int = 15,
    /** Editable uploader ranking list (highest priority first). */
    val uploaderOrder: List<String> = DEFAULT_UPLOADER_ORDER,
    /** Optional uploader pinned for a whole-season consistent download pass. */
    val preferredUploader: String? = null,
    /** Prefer matching season packs for whole-season downloads. */
    val preferSeasonPack: Boolean = false,
    /** Exclude season/collection packs entirely (useful for slow/small storage or single-episode grabs). */
    val skipPacks: Boolean = false,
    /** Target season number when evaluating season-pack matches. */
    val targetSeason: Int? = null,
)

/** The best of [streams] for [wish], or null when none is acceptable. */
fun pickStream(streams: List<StreamItem>, wish: SmartWish): StreamItem? = pickStreams(streams, wish).firstOrNull()

/**
 * The best of [streams] for [wish], then backups if the first turns out unusable.
 * Honors `preferTorrents`, `allowHttpFallback`, `uploaderOrder`, and `minPreferredSeeders`.
 */
fun pickStreams(streams: List<StreamItem>, wish: SmartWish): List<StreamItem> {
    val ranked = streams.mapNotNull { stream ->
        val facts = factsOf(stream, wish.title, wish.uploaderOrder)
        if (!isAcceptable(stream, facts, wish)) return@mapNotNull null
        val isTorrent = needsPeople(stream)
        if (!isTorrent && wish.preferTorrents && !wish.allowHttpFallback) return@mapNotNull null
        val people = if (isTorrent) peoplePoints(facts.seeders) else 0
        val sourceBonus = when {
            wish.preferTorrents && isTorrent -> TORRENT_PREF_POINTS
            wish.preferTorrents && !isTorrent -> -HTTP_FALLBACK_PENALTY
            !wish.preferTorrents && !isTorrent -> TORRENT_PREF_POINTS
            else -> 0
        }
        val uploaderBonus = uploaderPoints(facts.uploader, facts.seeders, isTorrent, wish)
        val isPack = isSeasonPack(stream, wish.targetSeason)
        val packBonus = when {
            wish.preferSeasonPack && isPack -> SEASON_PACK_POINTS
            !wish.preferSeasonPack && isPack -> -SEASON_PACK_POINTS
            else -> 0
        }
        val worked = if (wish.worked != null && stream.bingeGroup == wish.worked) WORKED_POINTS else 0
        stream to (score(facts, wish) + people + sourceBonus + uploaderBonus + packBonus + worked)
    }.sortedByDescending { it.second }

    val (best, bestScore) = ranked.firstOrNull() ?: return emptyList()
    // Keep same transport type when possible (Core only falls back torrent->torrent or http->http unless mixed).
    return ranked
        .filter { (stream, score) -> score >= bestScore - MUCH_WORSE && (needsPeople(best) || !needsPeople(stream)) }
        .take(1 + OTHERS)
        .map { it.first }
}

/** True if [stream] may be downloaded for [wish] at all. */
fun isAcceptable(stream: StreamItem, wish: SmartWish): Boolean = isAcceptable(stream, factsOf(stream, wish.title, wish.uploaderOrder), wish)

/** Detects which preferred uploader matches a stream (e.g. "EZTVx", "QxR", "TGx", "YTS", "DHT"). */
fun uploaderOf(stream: StreamItem, order: List<String> = DEFAULT_UPLOADER_ORDER): String? {
    val combined = " ${words(listOfNotNull(stream.name, stream.description, stream.filename).joinToString(" "))} "
    return order.firstOrNull { uploaderMatches(combined, it) }
}

private fun uploaderMatches(paddedWords: String, tag: String): Boolean {
    val key = tag.trim().lowercase()
    val aliases = when (key) {
        "eztvx" -> listOf("eztvx", "eztv", "eztvre", "eztv re", "eztvx to")
        "tgx" -> listOf("tgx", "galaxyrg", "galaxyrg265", "galaxy rg", "torrentgalaxy", "tgxgoodies")
        "yts" -> listOf("yts", "yify", "yts mx")
        "dht" -> listOf("dht")
        "qxr" -> listOf("qxr", "qx r")
        "neonoir" -> listOf("neonoir", "neo noir")
        "kontrast" -> listOf("kontrast")
        "elite" -> listOf("elite")
        else -> listOf(words(key))
    }
    return aliases.any { it.isNotBlank() && " $it " in paddedWords }
}

private fun uploaderPoints(uploader: String?, seeders: Int?, isTorrent: Boolean, wish: SmartWish): Int {
    if (uploader == null || wish.uploaderOrder.isEmpty()) return 0
    val idx = wish.uploaderOrder.indexOfFirst { it.equals(uploader, ignoreCase = true) }
    if (idx < 0) return 0
    val rank = wish.uploaderOrder.size - idx
    val pinBonus = if (wish.preferredUploader != null && uploader.equals(wish.preferredUploader, ignoreCase = true)) 400 else 0
    // Decisive tier gap so a healthy preferred uploader strictly beats unranked releases (REMUX/sub/cached extras)
    // and honors the exact configured uploader order.
    val healthy = !isTorrent || seeders == null || seeders >= wish.minPreferredSeeders
    val decent = !isTorrent || seeders == null || seeders >= 5
    return when {
        healthy -> 400 + rank * 140 + pinBonus
        decent -> rank * 45 + (pinBonus / 2)
        else -> rank * 15
    }
}

/** True when a stream looks like a whole-season or multi-part pack (torrent or HTTP cached). */
fun isSeasonPack(stream: StreamItem, targetSeason: Int? = null): Boolean {
    if (!stream.downloadable) return false
    val labelText = listOfNotNull(stream.description, stream.name).joinToString(" ").lowercase()
    val fullText = listOfNotNull(stream.filename, stream.description, stream.name).joinToString(" ").lowercase()
    val hasPackWord = PACK_WORDS.containsMatchIn(fullText) ||
        EP_RANGE.containsMatchIn(fullText) ||
        SEASON_RANGE.containsMatchIn(fullText)
    if (targetSeason != null) {
        val seasonMatch = Regex("""(?i)\b(?:s0?$targetSeason|season[\s._-]*0?$targetSeason)\b""").containsMatchIn(fullText)
        if (!seasonMatch && !hasPackWord) return false
    }
    if (hasPackWord) return true
    // Addons often attach an individual episode filename (`Show.S01E01.mkv`) even when the
    // description/name itself describes a season pack (`Show S01 1080p` without `E01`).
    val hasSingleEpInLabel = SINGLE_EP.containsMatchIn(labelText)
    return !hasSingleEpInLabel && SEASON_ONLY.containsMatchIn(labelText)
}

/** Info hash of a torrent stream (lowercase), or null for non-torrents. */
fun torrentHashOf(stream: StreamItem): String? =
    (stream.source as? StreamSource.Torrent)?.infoHash?.trim()?.lowercase()?.takeIf { it.length >= 32 }

/**
 * Why [pickStream] found nothing, for the user.
 */
fun whyNothingFits(streams: List<StreamItem>, wish: SmartWish, noTorrents: String? = null): String? {
    if (streams.isEmpty()) return null
    val usable = streams.filter { it.downloadable }
    if (usable.isEmpty()) {
        return if (noTorrents != null && streams.any { it.source is StreamSource.Torrent }) "$noTorrents."
        else "None of these streams can be downloaded."
    }
    if (wish.preferTorrents && !wish.allowHttpFallback && usable.none { it.source is StreamSource.Torrent }) {
        return "No torrent streams found (HTTP fallback is off)."
    }
    if (wish.skipPacks && usable.all { isSeasonPack(it, wish.targetSeason) }) {
        return "All available streams are packs (Skip packs is on)."
    }
    val limit = wish.limitBytes
    if (limit != null && usable.none { s -> factsOf(s, wish.title, wish.uploaderOrder).sizeBytes.let { it != null && it <= limit } }) {
        return "No stream under ${(limit + GB / 2) / GB}\u00A0GB. Pick one yourself."
    }
    if (usable.any { needsPeople(it) && isAcceptable(it, factsOf(it, wish.title, wish.uploaderOrder), wish, evenAlone = true) }) {
        return "No stream with seeders fits your settings. Pick one yourself."
    }
    return "No stream fits your settings. Pick one yourself."
}

/** "1080p · QxR · 3.2 GB": what was picked, for the message. */
fun describePick(stream: StreamItem, title: String, uploaderOrder: List<String> = DEFAULT_UPLOADER_ORDER): String {
    val facts = factsOf(stream, title, uploaderOrder)
    return listOfNotNull(
        facts.height?.let { if (it == 2160) "4K" else "${it}p" },
        facts.uploader,
        facts.sizeBytes?.let(::formatBytes),
    ).joinToString(" · ")
}

/** Minutes of a title's runtime as addons write it: "45 min", "1h 52min", "90 min (1h 30m)", "112". */
fun runtimeMinutes(runtime: String?): Int? {
    val raw = runtime?.trim() ?: return null
    if (raw.isEmpty()) return null
    // Parse explicit `1h 52min` / `90 min` first so `"90 min (1h 30m)"` is never double-counted.
    HM_DURATION.find(raw)?.let { m ->
        val h = m.groupValues[1].toIntOrNull() ?: return@let
        val min = m.groupValues[2].toIntOrNull() ?: 0
        val total = h * 60 + min
        if (total in 1..1000) return total
    }
    MIN_DURATION.find(raw)?.let { m ->
        val min = m.groupValues[1].toIntOrNull() ?: return@let
        if (min in 1..1000) return min
    }
    val lower = raw.lowercase()
    val hours = HOURS.find(lower)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    val minutes = (MINUTES.find(lower)?.groupValues?.get(1) ?: lower.takeIf { t -> t.all { it in '0'..'9' } })?.toIntOrNull() ?: 0
    return (hours * 60 + minutes).takeIf { it in 1..1000 }
}

/** Concise duration label: `45` -> `"45m"`, `112` -> `"1h 52m"`, `120` -> `"2h"`. */
fun formatDurationMinutes(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}

/** True when [text] already contains a recognizable duration expression. */
fun hasDurationText(text: String): Boolean = durationIn(text) != null

/**
 * Extracts duration from stream text (e.g. `"1h 52m"`, `"2h 05min"`, `"112 min"`, `"⏱ 45m"`,
 * `"01:52:10"`). Avoids bare `"10m"` / `"5M"` that often mean bitrate or release tags.
 */
private fun hasExplicitDurationPrefix(text: String, matchStart: Int): Boolean {
    val prefix = text.substring(0, matchStart)
    return DURATION_PREFIX.containsMatchIn(prefix)
}

private fun looksLikeTitleFollowUp(text: String, matchEnd: Int): Boolean {
    if (matchEnd >= text.length) return false
    return TITLE_WORD_FOLLOWUP.containsMatchIn(text.substring(matchEnd))
}

fun durationIn(text: String): String? {
    if (text.isBlank()) return null
    CLOCK_DURATION.find(text)?.let { m ->
        val h = m.groupValues[1].toIntOrNull() ?: return@let
        val min = m.groupValues[2].toIntOrNull() ?: return@let
        val total = h * 60 + min
        if (total in 1..600) return formatDurationMinutes(total)
    }
    for (m in HM_DURATION.findAll(text)) {
        val h = m.groupValues[1].toIntOrNull() ?: continue
        val minStr = m.groupValues[2]
        val min = minStr.toIntOrNull() ?: 0
        if (minStr.isEmpty() && !hasExplicitDurationPrefix(text, m.range.first) &&
            TITLE_HOUR_WORD.containsMatchIn(m.value) && looksLikeTitleFollowUp(text, m.range.last + 1)
        ) {
            continue
        }
        val total = h * 60 + min
        if (total in 1..600) return formatDurationMinutes(total)
    }
    for (m in MIN_DURATION.findAll(text)) {
        val min = m.groupValues[1].toIntOrNull() ?: continue
        if (!hasExplicitDurationPrefix(text, m.range.first) &&
            TITLE_MIN_WORD.containsMatchIn(m.value) && looksLikeTitleFollowUp(text, m.range.last + 1)
        ) {
            continue
        }
        if (min in 1..600) return formatDurationMinutes(min)
    }
    ICON_MIN_DURATION.find(text)?.let { m ->
        val min = m.groupValues[1].toIntOrNull() ?: return@let
        if (min in 1..600) return formatDurationMinutes(min)
    }
    return null
}

/** Best displayable duration for a [StreamItem]: parsed from stream metadata first, else [fallbackRuntime]. */
fun streamDurationText(stream: StreamItem, fallbackRuntime: String? = null): String? {
    val combined = listOfNotNull(stream.name, stream.description).joinToString("\n")
    durationIn(combined)?.let { return it }
    return runtimeMinutes(fallbackRuntime)?.let(::formatDurationMinutes)
}

/** Overload accepting numeric runtime in minutes ([fallbackMinutes]). */
fun streamDurationText(stream: StreamItem, fallbackMinutes: Int?): String? {
    val combined = listOfNotNull(stream.name, stream.description).joinToString("\n")
    durationIn(combined)?.let { return it }
    return fallbackMinutes?.takeIf { it in 1..1000 }?.let(::formatDurationMinutes)
}

private val HOURS = Regex("(\\d+)\\s*h")
private val MINUTES = Regex("(\\d+)\\s*m")
private val CLOCK_DURATION = Regex("""\b(\d{1,2}):([0-5]\d):([0-5]\d)\b""")
private val HM_DURATION = Regex("""\b(\d{1,2})\s*(?:h|hr|hrs|hour|hours)(?:\s*(\d{1,2})\s*(?:m|min|mins|minute|minutes)\b|\b)""", RegexOption.IGNORE_CASE)
private val MIN_DURATION = Regex("""\b(\d{1,3})\s*(?:min|mins|minute|minutes)\b""", RegexOption.IGNORE_CASE)
private val ICON_MIN_DURATION = Regex("""(?:⏱️?|🕒|⏳|duration\s*[:=-])\s*(\d{1,3})\s*m\b""", RegexOption.IGNORE_CASE)
private val SINGLE_EP = Regex("""\bs\d{1,2}[\s._-]*e\d{1,3}\b|\b\d{1,2}x\d{2,3}\b""")
private val EP_RANGE = Regex("""\bs\d{1,2}[\s._-]*e\d{1,3}[\s._-]*[-~][\s._-]*e?\d{1,3}\b|\be\d{2,3}[\s._-]*[-~][\s._-]*\d{2,3}\b""")
private val DURATION_PREFIX = Regex("(?:\\u23F1\\uFE0F?|\\uD83D\\uDD52|\\u23F3|duration|runtime|length)\\s*[:=-]?\\s*$", RegexOption.IGNORE_CASE)
private val TITLE_HOUR_WORD = Regex("""(?:hour|hours)$""", RegexOption.IGNORE_CASE)
private val TITLE_MIN_WORD = Regex("""(?:minute|minutes)$""", RegexOption.IGNORE_CASE)
private val TITLE_WORD_FOLLOWUP = Regex("""^\s+(?:[A-Za-z]\w*|(?:19|20)\d{2}\b)""")
private val SEASON_RANGE = Regex("""\bs\d{1,2}\s*[-–—~]\s*(?:s\d{1,2}|\d{1,2})\b|\bseasons?\s*\d{1,2}\s*[-–—~]\s*\d{1,2}\b""")
private val SEASON_ONLY = Regex("""\b(?:s\d{1,2}|season[\s._-]*\d{1,2})\b""")
private val PACK_WORDS = Regex("""\b(?:season[\s._-]*pack|complete[\s._-]*season|complete[\s._-]*series|complete[\s._-]*s\d{1,2}|s\d{1,2}[\s._-]*complete|full[\s._-]*season|all[\s._-]*episodes|pack|trilogy|quadrilogy|box[\s._-]*set|collection)\b|📦""")

// ------------------------------------------------------------------------------------------
// The choice
// ------------------------------------------------------------------------------------------

private fun isAcceptable(stream: StreamItem, facts: StreamFacts, wish: SmartWish, evenAlone: Boolean = false): Boolean {
    if (!stream.downloadable || facts.filmedOffScreen || facts.threeD) return false
    if (wish.skipPacks && isSeasonPack(stream, wish.targetSeason)) return false
    if (facts.height != null && facts.height > wish.maxHeight) return false
    if (facts.seeders == 0 && !evenAlone && needsPeople(stream)) return false
    val limit = wish.limitBytes ?: return true
    // Season packs often list the entire pack size, not a single episode's size.
    if (wish.preferSeasonPack && isSeasonPack(stream, wish.targetSeason)) return true
    return facts.sizeBytes != null && facts.sizeBytes <= limit
}

private fun score(facts: StreamFacts, wish: SmartWish): Int {
    var points = when (facts.height) {
        null -> 150
        2160 -> 400
        1440 -> 330
        1080 -> 300
        720 -> 200
        else -> 100
    }
    points += facts.made.points
    val size = facts.sizeBytes
    if (size != null) {
        val whole = wish.limitBytes ?: NO_LIMIT_SCALE
        points += (30 * (size.toDouble() / whole).coerceIn(0.0, 1.0)).toInt()
        val enough = when (facts.height) {
            2160 -> 8.0
            1440 -> 4.5
            1080 -> 2.5
            720 -> 1.2
            else -> null
        }
        if (enough != null) {
            val minutes = wish.minutes ?: if (wish.movie) 110 else 45
            val megabits = size * 8.0 / (minutes * 60) / 1_000_000
            if (megabits < enough) points -= (120 * (1 - megabits / enough)).toInt()
        }
    }
    if (facts.hevc) points += 10
    if (facts.av1) points -= 40
    if (facts.onlyDolbyVision) points -= 60
    if (wish.subtitles && facts.subtitles) points += 20
    when (facts.cached) {
        true -> points += 40
        false -> points -= 150
        null -> Unit
    }
    if (facts.cached != true && facts.seeders != null) {
        if (facts.seeders == 0) points -= 100 else if (facts.seeders < 4) points -= 40
    }
    if (facts.isForeignDub(wish.languages)) points -= 250
    if (facts.burntInSubtitles) points -= 200
    return points
}

private fun needsPeople(stream: StreamItem) = stream.source is StreamSource.Torrent

private fun peoplePoints(seeders: Int?): Int = when {
    seeders == null -> -60
    seeders < 3 -> -260
    seeders < 6 -> -160
    seeders < 12 -> -60
    seeders < 15 -> -25
    seeders < 25 -> -5
    else -> 10
}

private const val WORKED_POINTS = 60
private const val TORRENT_PREF_POINTS = 140
private const val HTTP_FALLBACK_PENALTY = 180
private const val SEASON_PACK_POINTS = 180
private const val MUCH_WORSE = 220
private const val OTHERS = 4
private const val NO_LIMIT_SCALE = 40_000_000_000L

// ------------------------------------------------------------------------------------------
// What a stream's texts say
// ------------------------------------------------------------------------------------------

internal enum class MadeFrom(val points: Int, vararg val names: String) {
    REMUX(60, "remux", "bdremux"),
    WEBRIP(35, "webrip", "web rip"),
    WEB(45, "web dl", "webdl", "web"),
    BLURAY(50, "bluray", "blu ray", "bdrip", "brrip", "bdmux"),
    HDTV(15, "hdtv", "pdtv", "tvrip", "hdtvrip"),
    DVD(5, "dvdrip", "dvd", "dvd5", "dvd9"),
    UNKNOWN(25),
}

internal class StreamFacts(
    val height: Int?,
    val sizeBytes: Long?,
    val made: MadeFrom,
    val filmedOffScreen: Boolean,
    val threeD: Boolean,
    val hevc: Boolean,
    val av1: Boolean,
    val onlyDolbyVision: Boolean,
    val cached: Boolean?,
    val seeders: Int?,
    val subtitles: Boolean,
    val burntInSubtitles: Boolean,
    val audio: Set<String>,
    val severalLanguages: Boolean,
    val uploader: String?,
) {
    fun isForeignDub(understood: Set<String>): Boolean =
        audio.isNotEmpty() && !severalLanguages && audio.none { it in understood || it in ORIGINAL_SOUND }

    private companion object {
        val ORIGINAL_SOUND = setOf("ja", "ko", "zh")
    }
}

internal fun factsOf(stream: StreamItem, title: String, uploaderOrder: List<String> = DEFAULT_UPLOADER_ORDER): StreamFacts {
    val name = stream.name.orEmpty()
    val description = stream.description.orEmpty()
    val titleWords = words(title)
    val label = words(name)
    val lines = (listOfNotNull(stream.filename) + description.lines()).map { aboutTheFile(it, titleWords) }
    val text = lines.joinToString(" ", prefix = " ", postfix = " ")
    val all = " $label$text"
    fun says(vararg names: String) = names.any { " $it " in all }

    val dolbyVision = says("dv", "dovi", "dolby vision")
    return StreamFacts(
        height = heightIn(" $label ") ?: heightIn(text),
        sizeBytes = stream.sizeBytes?.takeIf { it > 0 } ?: sizeIn(description) ?: sizeIn(name),
        made = MadeFrom.entries.firstOrNull { made -> made.names.any { " $it " in all } } ?: MadeFrom.UNKNOWN,
        filmedOffScreen = OFF_SCREEN.any { " $it " in text || (" $it " in " $label " && " $it " !in " $titleWords ") },
        threeD = says("3d", "hsbs", "h sbs", "half sbs", "hou", "half ou"),
        hevc = says("hevc", "x265", "h265", "h 265", "x 265"),
        av1 = says("av1"),
        onlyDolbyVision = dolbyVision && !says("hdr", "hdr10", "hdr10plus", "hdr10p"),
        cached = cachedIn(name) ?: cachedIn(description),
        seeders = SEEDERS.firstNotNullOfOrNull { it.find(description)?.groupValues?.get(1)?.toIntOrNull() },
        subtitles = stream.subtitles.isNotEmpty() || SUBTITLES.any { " $it " in all },
        burntInSubtitles = BURNT_IN.any { " $it " in text },
        audio = flagsIn(description) + flagsIn(name) + LANGUAGE_WORDS.filterKeys { " $it " in text }.values,
        severalLanguages = says("multi", "dual", "dual audio", "multi audio", "multi5", "multi6"),
        uploader = uploaderOf(stream, uploaderOrder),
    )
}

private fun words(text: String): String {
    val out = StringBuilder(text.length)
    for (c in text) {
        if (c.isLetterOrDigit()) out.append(c.lowercaseChar()) else if (out.isNotEmpty() && out.last() != ' ') out.append(' ')
    }
    return out.trimEnd().toString()
}

private fun aboutTheFile(line: String, titleWords: String): String {
    val text = words(line.trim().replace(FILE_ENDING, ""))
    val marker = AFTER_THE_TITLE.find(text)
    if (marker != null) return text.substring(marker.range.first)
    return if (titleWords.isNotEmpty() && (text == titleWords || text.startsWith("$titleWords "))) text.removePrefix(titleWords).trim() else text
}

private val FILE_ENDING = Regex("\\.(?:mkv|mp4|m4v|avi|ts|m2ts|mts|webm|mov|wmv|mpg)$", RegexOption.IGNORE_CASE)
private val AFTER_THE_TITLE = Regex("\\b(?:(?:19|20)\\d\\d|s\\d{1,2} ?e\\d{1,3}|s\\d{1,2}|\\d{1,2}x\\d{2,3}|season \\d{1,2}|2160p|1080p|720p|480p)\\b")

private fun heightIn(text: String): Int? {
    for ((height, names) in HEIGHTS) if (names.any { it in text }) return height
    return null
}

private val HEIGHTS = listOf(
    4320 to listOf(" 4320p "),
    2160 to listOf(" 2160p ", " 2160i ", "x2160 "),
    1440 to listOf(" 1440p "),
    1080 to listOf(" 1080p ", " 1080i ", "x1080 "),
    720 to listOf(" 720p ", " 720i ", "x720 "),
    576 to listOf(" 576p ", " 576i "),
    480 to listOf(" 480p ", " 480i "),
    360 to listOf(" 360p ", " 240p "),
    2160 to listOf(" 4k ", " uhd "),
    1440 to listOf(" 2k ", " qhd "),
    1080 to listOf(" fhd ", " full hd "),
)

private val OFF_SCREEN = listOf(
    "cam", "camrip", "hdcam", "ts", "hdts", "telesync", "tc", "hdtc", "telecine", "scr", "screener", "dvdscr", "webscreener",
    "predvd", "predvdrip", "r5",
)
private val SUBTITLES = listOf(
    "multi sub", "multi subs", "multisub", "multisubs", "msub", "msubs", "esub", "esubs", "engsub", "engsubs",
    "eng sub", "eng subs", "english sub", "english subs",
)
private val BURNT_IN = listOf("korsub", "hc", "hardsub", "hardsubs", "hardsubbed", "hardcoded", "vostfr", "subfrench")

private val SEEDERS = listOf(
    Regex("(?:👤|👥|🌱)\\s*(\\d+)"),
    Regex("\\bseed(?:er)?s?\\W{0,3}(\\d+)", RegexOption.IGNORE_CASE),
    Regex("\\b(\\d+)\\s*seed", RegexOption.IGNORE_CASE),
)

private const val SIZE = "(\\d+(?:[.,]\\d+)?)\\s?([KMGT])i?B\\b"
private val MARKED_SIZE = Regex("💾\\s*$SIZE", RegexOption.IGNORE_CASE)
private val ANY_SIZE = Regex("\\b$SIZE", RegexOption.IGNORE_CASE)

internal fun sizeIn(text: String): Long? {
    val match = MARKED_SIZE.find(text) ?: ANY_SIZE.find(text) ?: return null
    val number = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
    val unit = when (match.groupValues[2].uppercase()) {
        "K" -> 1L shl 10
        "M" -> 1L shl 20
        "G" -> 1L shl 30
        else -> 1L shl 40
    }
    return (number * unit).toLong().takeIf { it > 0 }
}

private val HAS_IT = Regex("\\[[A-Za-z]{2,3}\\+\\]|⚡|\\bcached\\b|\\binstant\\b", RegexOption.IGNORE_CASE)
private val HAS_TO_FETCH = Regex("\\bdownload\\]|⬇|⏳|\\buncached\\b|\\bnot cached\\b", RegexOption.IGNORE_CASE)

private fun cachedIn(text: String): Boolean? = when {
    HAS_TO_FETCH.containsMatchIn(text) -> false
    HAS_IT.containsMatchIn(text) -> true
    else -> null
}

private fun flagsIn(text: String): Set<String> {
    var out: MutableSet<String>? = null
    var i = 0
    while (i + 3 < text.length) {
        val first = indicator(text, i)
        val second = if (first == null) null else indicator(text, i + 2)
        if (first == null || second == null) {
            i++
            continue
        }
        val set = out ?: HashSet<String>().also { out = it }
        set += COUNTRY_LANGUAGE["$first$second"] ?: "?"
        i += 4
    }
    return out ?: emptySet()
}

private fun indicator(text: String, at: Int): Char? {
    if (text[at] != '\uD83C') return null
    val low = text[at + 1]
    return if (low in '\uDDE6'..'\uDDFF') 'A' + (low - '\uDDE6') else null
}

private val COUNTRY_LANGUAGE = mapOf(
    "GB" to "en", "US" to "en", "AU" to "en", "CA" to "en", "IE" to "en", "NZ" to "en",
    "FR" to "fr", "DE" to "de", "AT" to "de", "IT" to "it", "ES" to "es", "MX" to "es", "AR" to "es",
    "PT" to "pt", "BR" to "pt", "PL" to "pl", "NL" to "nl", "RU" to "ru", "UA" to "uk", "TR" to "tr",
    "IL" to "he", "SA" to "ar", "AE" to "ar", "EG" to "ar", "IN" to "hi", "JP" to "ja", "KR" to "ko",
    "CN" to "zh", "TW" to "zh", "HK" to "zh", "SE" to "sv", "NO" to "no", "DK" to "da", "FI" to "fi",
    "GR" to "el", "HU" to "hu", "CZ" to "cs", "RO" to "ro",
)

private val LANGUAGE_WORDS = mapOf(
    "english" to "en", "eng" to "en",
    "french" to "fr", "truefrench" to "fr", "vff" to "fr", "vfq" to "fr", "german" to "de",
    "italian" to "it", "ita" to "it", "spanish" to "es", "castellano" to "es", "latino" to "es",
    "portuguese" to "pt", "dublado" to "pt", "polish" to "pl", "pldub" to "pl", "lektor" to "pl",
    "dutch" to "nl", "russian" to "ru", "rus" to "ru", "ukrainian" to "uk", "ukr" to "uk", "turkish" to "tr",
    "hebrew" to "he", "arabic" to "ar", "hindi" to "hi", "tamil" to "hi", "telugu" to "hi",
    "japanese" to "ja", "korean" to "ko", "chinese" to "zh", "mandarin" to "zh",
    "hungarian" to "hu", "czech" to "cs",
)
