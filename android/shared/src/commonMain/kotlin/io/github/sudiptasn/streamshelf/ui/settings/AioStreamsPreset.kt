package io.github.sudiptasn.streamshelf.ui.settings

/**
 * Pure-Kotlin builder & parser for the clean, credential-free AIOStreams Auto Preset.
 *
 * Mimics StreamShelf's recommended free 1080p unified setup (P2P + optional HTTP + clean TMDB/Streaming
 * catalogs + OpenSubtitles V3+ + optional Hindi/Bengali Family variant) with **no F1**, **no Sports**,
 * **no Anime Kitsu**, **no Rwind**, and **zero** hardcoded personal UUIDs, passwords, or private URLs.
 */
object AioStreamsPreset {
    data class CreatedAccount(
        val instanceUrl: String,
        val uuid: String,
        val encryptedPassword: String?,
        val manifestUrl: String?,
        val configureUrl: String,
    )

    /** Normalizes a user-supplied AIOStreams base URL (strips `/stremio/...`, `/manifest.json`, query, trailing `/`). */
    fun normalizeInstanceUrl(raw: String): String? {
        val trimmed = raw.trim().substringBefore('?').substringBefore('#')
        if (!trimmed.startsWith("https://", ignoreCase = true) && !trimmed.startsWith("http://", ignoreCase = true)) {
            return null
        }
        val stripped = trimmed
            .trimEnd('/')
            .replace(Regex("""/stremio(?:/.*)?$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""/manifest\.json$""", RegexOption.IGNORE_CASE), "")
            .trimEnd('/')
        val authority = stripped.substringAfter("://").substringBefore('/').trim()
        if (authority.isEmpty() || authority.any { it.isWhitespace() }) return null
        val validIpv6 = authority.startsWith("[") && authority.contains(']')
        val validHost = validIpv6 ||
            authority.equals("localhost", ignoreCase = true) ||
            authority.startsWith("localhost:", ignoreCase = true) ||
            ('.' in authority && !authority.startsWith('.') && !authority.endsWith('.'))
        return stripped.takeIf { validHost }
    }

    /** Escapes a JSON string safely without pulling an extra serialization dependency into commonMain. */
    private fun jsonStr(s: String): String = buildString(s.length + 2) {
        append('"')
        for (ch in s) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) append("\\u${ch.code.toString(16).padStart(4, '0')}") else append(ch)
            }
        }
        append('"')
    }

    /** Builds the sanitized AIOStreams `config` JSON (no F1, no Sports, no Anime Kitsu, no Rwind). */
    fun buildConfigJson(
        includeHttpFallback: Boolean = true,
        includeFamilyVariant: Boolean = true,
    ): String {
        val presets = buildList {
            add("""{"type":"torrents-db","instanceId":"a15","enabled":true,"options":{"name":"TorrentsDB","timeout":5000,"resources":["stream"],"mediaTypes":[],"providers":[],"includeP2P":true,"useMultipleInstances":false}}""")
            add("""{"type":"meteor","instanceId":"064","enabled":true,"options":{"name":"Meteor","timeout":5000,"resources":["stream"],"includeP2P":true,"removeTrash":true,"useMultipleInstances":false,"mediaTypes":[]}}""")
            add("""{"type":"stremthruTorz","instanceId":"bb9","enabled":true,"options":{"name":"STorz","timeout":5000,"resources":["stream"],"mediaTypes":[],"includeP2P":true,"useMultipleInstances":false}}""")
            add("""{"type":"mediafusion","instanceId":"276","enabled":true,"options":{"name":"MediaFusion","timeout":5000,"resources":["stream"],"useCachedResultsOnly":false,"enableWatchlistCatalogs":false,"downloadViaBrowser":false,"contributorStreams":false,"certificationLevelsFilter":[],"nudityFilter":[],"mediaTypes":[]}}""")
            if (includeHttpFallback) {
                add("""{"type":"hdhub","instanceId":"29a","enabled":true,"options":{"name":"HdHub","timeout":5000,"resources":["stream"],"mediaTypes":[],"tb_only":false}}""")
            }
            add("""{"type":"opensubtitles-v3-plus","instanceId":"262","enabled":true,"options":{"name":"OpenSubtitles V3+","timeout":5000,"resources":["subtitles"],"language":["en"],"sources":"all","includeAiTranslated":false,"movieHashPlusAutoAdjustment":true}}""")
            add("""{"type":"cinemeta","instanceId":"c3e","enabled":true,"options":{"name":"Cinemeta","timeout":15000,"resources":["meta"]}}""")
            add("""{"type":"tmdb-addon","instanceId":"529","enabled":true,"options":{"name":"The Movie Database","timeout":20000,"resources":["catalog","meta"],"Enable Adult Content":false,"hideEpisodeThumbnails":false,"provideImdbId":true,"language":"en-US"}}""")
            add("""{"type":"tmdb-collections","instanceId":"b6c","enabled":true,"options":{"name":"TMDB Collections","timeout":20000,"resources":["catalog","meta","stream"],"enableAdultContent":false,"enableSearch":true,"enableCollectionFromMovie":false,"moveStreamLinkToTop":true,"language":"en"}}""")
            add("""{"type":"streaming-catalogs","instanceId":"0b6","enabled":true,"options":{"name":"Streaming Catalogs","timeout":20000,"resources":["catalog"],"catalogs":["nfx","hbm","dnp","amp","atp"]}}""")
        }.joinToString(",")

        val variantsJson = if (includeFamilyVariant) {
            val familyScript = "# Hindi, Bengali & Dual Audio streams without Home clutter.\n" +
                "set addonName = \"StreamShelf Family\"\n" +
                "set preferredLanguages = [\"Hindi\", \"Bengali\", \"Dual Audio\", \"Multi\", \"English\", \"Original\", \"Unknown\"]\n" +
                "set excludedLanguages = []"
            """[{"id":"family","name":"Family (Hindi/Bengali)","script":${jsonStr(familyScript)}}]"""
        } else {
            "[]"
        }

        val formatterName = "{stream.resolution::exists[\"{stream.resolution::replace('2160p','4K')::replace('1440p','2K')::replace('p','P')}\"||\"AUTO\"]} {stream.type::replace('p2p','P2P')::replace('http','HTTP')::replace('debrid','DEBRID')}"
        val formatterDesc = "{stream.quality} · {stream.encode} · {stream.size} · 👤 {stream.seeders}\n{stream.languages::join(' · ')} · {addon.name}"

        return """{
  "addonName": "StreamShelf Unified",
  "addonDescription": "Clean free 1080p English/Original AIOStreams preset powered by StreamShelf.",
  "presets": [$presets],
  "variants": $variantsJson,
  "sortCriteria": {
    "global": [
      {"key": "cached", "direction": "desc"},
      {"key": "resolution", "direction": "desc"},
      {"key": "quality", "direction": "desc"},
      {"key": "seeders", "direction": "desc"},
      {"key": "language", "direction": "desc"},
      {"key": "subtitle", "direction": "desc"},
      {"key": "encode", "direction": "desc"},
      {"key": "bitrate", "direction": "desc"}
    ],
    "series": [],
    "anime": [],
    "cached": [],
    "cachedMovies": []
  },
  "preferredResolutions": ["1080p", "720p", "1440p", "2160p", "Unknown"],
  "excludedResolutions": ["480p", "360p", "240p", "144p"],
  "preferredQualities": ["BluRay", "WEB-DL", "WEBRip", "HDRip", "HDTV", "DVDRip", "Unknown"],
  "excludedQualities": ["CAM", "TS", "TC", "SCR"],
  "preferredLanguages": ["English", "Original", "Dual Audio", "Multi", "Unknown"],
  "excludedLanguages": [],
  "preferredEncodes": ["HEVC", "AVC", "AV1", "VC-1", "Unknown"],
  "excludedEncodes": [],
  "preferredStreamTypes": ["p2p", "http"],
  "excludedStreamTypes": [],
  "deduplicator": {
    "enabled": true,
    "multiGroupBehaviour": "aggressive",
    "keys": ["filename", "infoHash", "smartDetect"],
    "cached": "single_result",
    "uncached": "single_result",
    "p2p": "single_result",
    "http": "per_addon"
  },
  "formatter": {
    "id": "custom",
    "definitions": {
      "custom": {
        "name": ${jsonStr(formatterName)},
        "description": ${jsonStr(formatterDesc)}
      }
    }
  },
  "hideErrors": true,
  "usePosterRedirectApi": false,
  "statistics": {"enabled": false}
}"""
    }

    /** Wraps the preset config + user-created password for `POST /api/v1/user`. */
    fun buildCreateUserRequestBody(
        password: String,
        includeHttpFallback: Boolean = true,
        includeFamilyVariant: Boolean = true,
    ): String {
        val config = buildConfigJson(includeHttpFallback, includeFamilyVariant)
        return """{"config":$config,"password":${jsonStr(password)}}"""
    }

    private val UUID_REGEX = Regex("""(?:^|[{,\s])"uuid"\s*:\s*"((?:\\.|[^"\\])+)"""")
    private val ENC_PASS_REGEX = Regex("""(?:^|[{,\s])"encryptedPassword"\s*:\s*"((?:\\.|[^"\\])+)"""")
    private val MANIFEST_REGEX = Regex("""(?:^|[{,\s])"manifest(?:Url)?"\s*:\s*"((?:\\.|[^"\\])+)"""")
    private val ERROR_MSG_REGEX = Regex("""(?:^|[{,\s])"(?:message|detail|error)"\s*:\s*"((?:\\.|[^"\\])*)"""")

    /** Parses the `POST /api/v1/user` JSON response without extra serialization deps. */
    fun parseCreateUserResponse(instanceUrl: String, responseBody: String): CreatedAccount? {
        val uuid = UUID_REGEX.find(responseBody)?.groupValues?.getOrNull(1)?.let(::unescapeJson)?.trim()?.takeIf { it.isNotEmpty() }
            ?: return null
        val encPass = ENC_PASS_REGEX.find(responseBody)?.groupValues?.getOrNull(1)?.let(::unescapeJson)?.trim()?.takeIf { it.isNotEmpty() }
        val explicitManifest = MANIFEST_REGEX.find(responseBody)?.groupValues?.getOrNull(1)
            ?.let(::unescapeJson)
            ?.trim()
            ?.takeIf { it.startsWith("http") }
        val manifestUrl = explicitManifest ?: encPass?.let { "$instanceUrl/stremio/$uuid/$it/manifest.json" }
        return CreatedAccount(
            instanceUrl = instanceUrl,
            uuid = uuid,
            encryptedPassword = encPass,
            manifestUrl = manifestUrl,
            configureUrl = "$instanceUrl/stremio/configure",
        )
    }

    internal fun unescapeJson(s: String): String = buildString(s.length) {
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '\\' && i + 1 < s.length) {
                when (val next = s[i + 1]) {
                    'n' -> append('\n')
                    'r' -> append('\r')
                    't' -> append('\t')
                    'b' -> append('\b')
                    'f' -> append('\u000C')
                    '"' -> append('"')
                    '\\' -> append('\\')
                    '/' -> append('/')
                    'u' -> if (i + 5 < s.length) {
                        val hex = s.substring(i + 2, i + 6).toIntOrNull(16)
                        if (hex != null) {
                            append(hex.toChar())
                            i += 6
                            continue
                        }
                        append('u')
                    } else {
                        append('u')
                    }
                    else -> append(next)
                }
                i += 2
            } else {
                append(ch)
                i++
            }
        }
    }

    fun parseErrorMessage(responseBody: String, statusCode: Int): String {
        val raw = ERROR_MSG_REGEX.find(responseBody)?.groupValues?.getOrNull(1)
        val detail = raw?.let(::unescapeJson)?.trim()?.take(600)
        return if (!detail.isNullOrBlank()) "$detail (HTTP $statusCode)" else "Server returned HTTP $statusCode"
    }
}
