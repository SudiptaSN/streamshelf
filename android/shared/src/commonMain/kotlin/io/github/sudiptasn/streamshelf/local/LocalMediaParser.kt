package io.github.sudiptasn.streamshelf.local

/** Parsed movie/episode identity extracted from a filename, relative path, or torrent/magnet name. */
data class ParsedMedia(
    val title: String,
    val year: Int? = null,
    val isSeries: Boolean = false,
    val season: Int? = null,
    val episode: Int? = null,
)

/**
 * Pure Kotlin filename/path parser used for both:
 * 1. Read-only pre-downloaded local library scanning (e.g. `Download/Movies`).
 * 2. Auto-categorizing raw `magnet:` and `.torrent` downloads into `Shows/<Show (Year)>/Season XX/`
 *    or `Movies/<Movie (Year)>/`.
 */
object LocalMediaParser {
    val VIDEO_EXTENSIONS = setOf("mkv", "mp4", "m4v", "avi", "mov", "webm", "ts", "m2ts", "mpg", "mpeg", "wmv", "divx")

    private val EPISODE_SE = Regex("""(?i)\bS(\d{1,2})[\s._-]*E(\d{1,3})\b""")
    private val EPISODE_X = Regex("""(?i)\b(\d{1,2})x(\d{2,3})\b""")
    private val EPISODE_ONLY = Regex("""(?i)(?:^|[\s._\-\[])E(\d{1,3})(?:[\s._\-\]]|$)""")
    private val SEASON_DIR = Regex("""(?i)\b(?:season|s)\s*(\d{1,2})\b""")
    private val SEASON_PACK = Regex("""(?i)\b(?:S(\d{1,2})|Season[\s._-]*(\d{1,2}))\b""")
    private val YEAR_REGEX = Regex("""(?<!\d)((?:19|20)\d{2})(?!\d)""")
    private val JUNK_CUT = Regex(
        """(?i)(?:\b(?:2160p|1440p|1080p|1080i|720p|576p|480p|4k|uhd|hdr10\+?|hdr|dv|dovi|web[\s._-]*dl|webrip|web[\s._-]*rip|bluray|blu[\s._-]*ray|bdrip|brrip|remux|hdtv|dvdrip|x264|x265|h\.?264|h\.?265|hevc|av1|aac|ac3|eac3|ddp?5\.?1|dts|truehd|atmos|flac|10bit|8bit|repack|proper|extended|unrated|directors[\s._-]*cut|dual[\s._-]*audio|multi|sub|subs|esub|hc|yts|yify|tgx|galaxyrg|eztvx?|qxr|neonoir|kontrast|elite|rarbg)\b|\[.*?\])""",
    )
    private val EXT_REGEX = Regex("""\.([A-Za-z0-9]{2,5})$""")

    fun isVideoFile(name: String): Boolean {
        val ext = EXT_REGEX.find(name)?.groupValues?.get(1)?.lowercase() ?: return false
        return ext in VIDEO_EXTENSIONS
    }

    fun parse(fileName: String, relativePath: String = ""): ParsedMedia {
        val withoutExt = fileName.replace(EXT_REGEX, "")
        val parentParts = relativePath.replace('\\', '/').split('/').dropLast(1).filter { it.isNotBlank() }
        val parentSeason = parentParts.asReversed().firstNotNullOfOrNull { SEASON_DIR.find(it)?.groupValues?.get(1)?.toIntOrNull() }

        val seMatch = EPISODE_SE.find(withoutExt)
        val xMatch = if (seMatch == null) EPISODE_X.find(withoutExt) else null
        val epOnlyMatch = if (seMatch == null && xMatch == null && parentSeason != null) EPISODE_ONLY.find(withoutExt) else null

        val season: Int?
        val episode: Int?
        val cutAt: Int?
        when {
            seMatch != null -> {
                season = seMatch.groupValues[1].toIntOrNull()
                episode = seMatch.groupValues[2].toIntOrNull()
                cutAt = seMatch.range.first
            }
            xMatch != null -> {
                season = xMatch.groupValues[1].toIntOrNull()
                episode = xMatch.groupValues[2].toIntOrNull()
                cutAt = xMatch.range.first
            }
            epOnlyMatch != null -> {
                season = parentSeason
                episode = epOnlyMatch.groupValues[1].toIntOrNull()
                cutAt = epOnlyMatch.range.first
            }
            else -> {
                val pack = SEASON_PACK.find(withoutExt)
                season = pack?.let { (it.groupValues[1].ifEmpty { it.groupValues[2] }).toIntOrNull() } ?: parentSeason
                episode = null
                cutAt = pack?.range?.first
            }
        }

        val isSeries = (season != null && episode != null) ||
            (season != null && (SEASON_PACK.containsMatchIn(withoutExt) || parentSeason != null))

        // Extract raw title segment before episode/season marker; fall back to parent show folder if filename is just "S01E02".
        var raw = if (cutAt != null && cutAt > 0) withoutExt.substring(0, cutAt) else withoutExt
        if (cleanWords(raw).isBlank() && parentParts.isNotEmpty()) {
            val candidateParent = parentParts.lastOrNull { !SEASON_DIR.matches(it.trim()) }
            if (!candidateParent.isNullOrBlank()) raw = candidateParent
        }

        // Prefer year right before quality junk (ignore 1920/20xx if it looks like part of title at index 0).
        val yearMatches = YEAR_REGEX.findAll(raw).toList()
        val yearMatch = yearMatches.lastOrNull { it.range.first > 0 }
        val year = yearMatch?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1900..2035 }
        if (yearMatch != null && year != null) {
            raw = raw.substring(0, yearMatch.range.first)
        } else if (yearMatch == null) {
            val fullYearMatches = YEAR_REGEX.findAll(withoutExt).toList()
            val fall = fullYearMatches.lastOrNull { it.range.first > 0 }
            if (fall != null) {
                val cut = JUNK_CUT.find(raw)?.range?.first
                if (cut != null && cut > 0) raw = raw.substring(0, cut)
                return ParsedMedia(
                    title = cleanWords(raw).ifBlank { cleanWords(withoutExt).ifBlank { withoutExt } },
                    year = fall.groupValues[1].toIntOrNull()?.takeIf { it in 1900..2035 },
                    isSeries = isSeries,
                    season = season,
                    episode = episode,
                )
            }
        }

        val junk = JUNK_CUT.find(raw)
        if (junk != null && junk.range.first > 0) {
            raw = raw.substring(0, junk.range.first)
        }
        val title = cleanWords(raw).ifBlank { cleanWords(withoutExt).ifBlank { withoutExt } }
        return ParsedMedia(
            title = title,
            year = year,
            isSeries = isSeries,
            season = season,
            episode = episode,
        )
    }

    private fun cleanWords(s: String): String =
        s.replace('.', ' ')
            .replace('_', ' ')
            .replace(Regex("""[\(\)\[\]{}]"""), " ")
            .replace(Regex("""\s*-\s*$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '-', '_')
}
