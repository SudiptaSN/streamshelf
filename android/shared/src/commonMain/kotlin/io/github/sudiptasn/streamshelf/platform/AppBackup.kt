package io.github.sudiptasn.streamshelf.platform

/**
 * App-specific backup & restore (`streamshelf-backup` v1 JSON).
 *
 * Exports non-secret app settings across preference groups (and optionally installed addon URLs,
 * which the user must opt into because addon URLs may contain private debrid/API tokens).
 * Machine-bound secrets (Android Keystore keys, Stremio session tokens, WorkManager job IDs) are
 * never exported, and package-scoped SAF `content://` folder URIs are safely skipped on restore
 * so migrating to a different package name never breaks storage or local library scanning.
 */
object AppBackup {
    const val FORMAT = "streamshelf-backup"
    val ACCEPTED_FORMATS = setOf(FORMAT, "stremshelf-backup", "velodl-backup")
    const val VERSION = 1

    /** Preference groups included in app backups (excludes runtime WorkManager/Keystore stores). */
    val BACKUP_GROUPS = listOf(
        "app",
        "player",
        "theme",
        "feed",
        "downloads",
        "torrents",
        "local_library",
        "library",
        "privacy",
        "live",
        "intro_segments",
        "home_network",
    )

    private val KNOWN_GROUPS = BACKUP_GROUPS.toSet()
    private const val MAX_BACKUP_CHARS = 10 * 1024 * 1024
    private const val MAX_JSON_DEPTH = 16

    data class BackupBundle(
        val format: String = FORMAT,
        val version: Int = VERSION,
        val appVersion: String,
        val exportedAtMs: Long,
        val groups: Map<String, Map<String, BackupPrefValue>>,
        val addons: List<String> = emptyList(),
    )

    data class BackupSummary(
        val appVersion: String,
        val exportedAtMs: Long,
        val groupCount: Int,
        val prefCount: Int,
        val addonCount: Int,
        val safUriCount: Int,
    )

    data class RestoreResult(
        val groupsRestored: Int,
        val prefsRestored: Int,
        val skippedSafUris: Int,
        val addonsInstalled: Int = 0,
        val addonsAlreadyPresent: Int = 0,
        val addonsFailed: Int = 0,
    )

    fun suggestedFileName(appVersion: String): String {
        val clean = appVersion.replace(Regex("""[^A-Za-z0-9._-]"""), "_").ifBlank { "backup" }
        return "streamshelf-backup-$clean.json"
    }

    fun exportBackup(
        includeAddons: Boolean,
        addonUrls: List<String>,
        platform: AppPlatform,
    ): BackupBundle {
        val groups = LinkedHashMap<String, Map<String, BackupPrefValue>>()
        for (group in BACKUP_GROUPS) {
            val entries = platform.readSettingsGroup(group)
            if (entries.isNotEmpty()) {
                groups[group] = entries.entries.sortedBy { it.key }.associate { it.key to it.value }
            }
        }
        val cleanAddons = if (includeAddons) {
            addonUrls.map { it.trim() }.filter { it.startsWith("http://", true) || it.startsWith("https://", true) }.distinct()
        } else {
            emptyList()
        }
        return BackupBundle(
            format = FORMAT,
            version = VERSION,
            appVersion = platform.appVersion,
            exportedAtMs = platform.nowMillis(),
            groups = groups,
            addons = cleanAddons,
        )
    }

    /**
     * Strips package-scoped `content://` SAF URIs that cannot transfer across Android package names.
     * Plain filesystem paths and `"public"` / `"own"` folder modes are preserved verbatim.
     */
    fun sanitizeForRestore(
        group: String,
        entries: Map<String, BackupPrefValue>,
    ): Pair<Map<String, BackupPrefValue>, Int> {
        var skipped = 0
        val out = LinkedHashMap<String, BackupPrefValue>(entries.size)
        for ((key, pref) in entries) {
            when {
                group == "library" && key == "folder" && pref.type == "s" && pref.value.startsWith("content://", ignoreCase = true) -> {
                    skipped += 1
                }
                group == "library" && key == "before" && pref.type == "ss" -> {
                    val kept = pref.setValues.filterNot { it.startsWith("content://", ignoreCase = true) }
                    skipped += pref.setValues.size - kept.size
                    if (kept.isNotEmpty()) out[key] = pref.copy(setValues = kept)
                }
                group == "local_library" && key == "folders" && pref.type == "s" -> {
                    val lines = pref.value.lines().map { it.trim() }.filter { it.isNotEmpty() }
                    val kept = lines.filterNot { it.startsWith("content://", ignoreCase = true) }
                    skipped += lines.size - kept.size
                    if (kept.isNotEmpty()) {
                        out[key] = pref.copy(value = kept.joinToString("\n"))
                    }
                }
                else -> out[key] = pref
            }
        }
        return out to skipped
    }

    fun summarizeBackup(bundle: BackupBundle): BackupSummary {
        var prefCount = 0
        var safCount = 0
        for ((group, entries) in bundle.groups) {
            val (sanitized, skipped) = sanitizeForRestore(group, entries)
            prefCount += sanitized.size
            safCount += skipped
        }
        return BackupSummary(
            appVersion = bundle.appVersion,
            exportedAtMs = bundle.exportedAtMs,
            groupCount = bundle.groups.size,
            prefCount = prefCount,
            addonCount = bundle.addons.size,
            safUriCount = safCount,
        )
    }

    fun applySettingsFromBackup(bundle: BackupBundle, platform: AppPlatform): Triple<Int, Int, Int> {
        var groupsRestored = 0
        var prefsRestored = 0
        var skippedSaf = 0
        for ((group, rawEntries) in bundle.groups) {
            if (group !in KNOWN_GROUPS) continue
            val (sanitized, skipped) = sanitizeForRestore(group, rawEntries)
            skippedSaf += skipped
            if (sanitized.isEmpty()) continue
            val count = platform.writeSettingsGroup(group, sanitized, replace = false)
            if (count > 0) {
                groupsRestored += 1
                prefsRestored += count
            }
        }
        return Triple(groupsRestored, prefsRestored, skippedSaf)
    }

    suspend fun restoreAddons(
        backupAddonUrls: List<String>,
        existingAddonUrls: List<String>,
        install: suspend (String) -> Unit,
        arrange: suspend (List<String>) -> Unit,
    ): Triple<Int, Int, Int> {
        val existingSet = existingAddonUrls.toSet()
        var installed = 0
        var already = 0
        var failed = 0
        val succeededOrder = ArrayList<String>()
        for (raw in backupAddonUrls) {
            val url = raw.trim()
            if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
                failed += 1
                continue
            }
            if (url in existingSet) {
                already += 1
                succeededOrder += url
                continue
            }
            try {
                install(url)
                installed += 1
                succeededOrder += url
            } catch (_: Throwable) {
                failed += 1
            }
        }
        if (succeededOrder.isNotEmpty()) {
            val extras = existingAddonUrls.filterNot { it in succeededOrder.toSet() }
            runCatching { arrange(succeededOrder + extras) }
        }
        return Triple(installed, already, failed)
    }

    fun encodeBackup(bundle: BackupBundle): String {
        val sb = StringBuilder(4096)
        sb.append("{\n")
        sb.append("  \"format\": ").append(jsonString(bundle.format)).append(",\n")
        sb.append("  \"version\": ").append(bundle.version).append(",\n")
        sb.append("  \"appVersion\": ").append(jsonString(bundle.appVersion)).append(",\n")
        sb.append("  \"exportedAtMs\": ").append(bundle.exportedAtMs).append(",\n")
        sb.append("  \"prefs\": {")
        val groupEntries = bundle.groups.entries.toList()
        if (groupEntries.isNotEmpty()) sb.append('\n')
        groupEntries.forEachIndexed { gi, (group, prefs) ->
            sb.append("    ").append(jsonString(group)).append(": {")
            val entries = prefs.entries.toList()
            if (entries.isNotEmpty()) sb.append('\n')
            entries.forEachIndexed { ei, (key, pref) ->
                sb.append("      ").append(jsonString(key)).append(": ")
                if (pref.type == "ss") {
                    sb.append("{\"t\": \"ss\", \"v\": [")
                    pref.setValues.forEachIndexed { si, s ->
                        if (si > 0) sb.append(", ")
                        sb.append(jsonString(s))
                    }
                    sb.append("]}")
                } else {
                    sb.append("{\"t\": ").append(jsonString(pref.type))
                        .append(", \"v\": ").append(jsonString(pref.value)).append('}')
                }
                if (ei < entries.lastIndex) sb.append(',')
                sb.append('\n')
            }
            if (entries.isNotEmpty()) sb.append("    ")
            sb.append('}')
            if (gi < groupEntries.lastIndex) sb.append(',')
            sb.append('\n')
        }
        if (groupEntries.isNotEmpty()) sb.append("  ")
        sb.append("},\n")
        sb.append("  \"addons\": [")
        if (bundle.addons.isNotEmpty()) {
            sb.append('\n')
            bundle.addons.forEachIndexed { i, url ->
                sb.append("    ").append(jsonString(url))
                if (i < bundle.addons.lastIndex) sb.append(',')
                sb.append('\n')
            }
            sb.append("  ")
        }
        sb.append("]\n")
        sb.append("}\n")
        return sb.toString()
    }

    fun decodeBackup(raw: String): BackupBundle {
        if (raw.length > MAX_BACKUP_CHARS) {
            throw IllegalArgumentException("Backup file is too large.")
        }
        val parsed = JsonParser(raw).parseRoot() as? Map<*, *>
            ?: throw IllegalArgumentException("Backup file is not a valid JSON object.")
        val format = parsed["format"] as? String
            ?: throw IllegalArgumentException("Missing backup format identifier.")
        if (format !in ACCEPTED_FORMATS) {
            throw IllegalArgumentException("Unrecognized backup format: $format")
        }
        val versionNum = (parsed["version"] as? Number)?.toLong()
            ?: throw IllegalArgumentException("Missing backup version.")
        if (versionNum < 1 || versionNum > VERSION) {
            throw IllegalArgumentException("Unsupported backup version ($versionNum). Update the app to restore it.")
        }
        val appVersion = (parsed["appVersion"] as? String).orEmpty()
        val exportedAtMs = (parsed["exportedAtMs"] as? Number)?.toLong() ?: 0L

        val groupsObj = parsed["prefs"] as? Map<*, *>
            ?: throw IllegalArgumentException("Backup file is missing preferences data.")
        val groups = LinkedHashMap<String, Map<String, BackupPrefValue>>()
        for ((groupKey, groupVal) in groupsObj) {
            val group = groupKey as? String ?: continue
            if (group !in KNOWN_GROUPS) continue
            val entriesObj = groupVal as? Map<*, *> ?: continue
            val entries = LinkedHashMap<String, BackupPrefValue>()
            for ((k, v) in entriesObj) {
                val key = k as? String ?: continue
                val obj = v as? Map<*, *> ?: continue
                val t = obj["t"] as? String ?: continue
                when (t) {
                    "ss" -> {
                        val arr = obj["v"] as? List<*> ?: continue
                        val strings = arr.mapNotNull { it as? String }
                        entries[key] = BackupPrefValue(type = "ss", setValues = strings)
                    }
                    "s", "b", "i", "l", "f" -> {
                        val s = obj["v"] as? String ?: continue
                        entries[key] = BackupPrefValue(type = t, value = s)
                    }
                }
            }
            if (entries.isNotEmpty()) groups[group] = entries
        }

        val addonsRaw = parsed["addons"] as? List<*> ?: emptyList<Any?>()
        val addons = addonsRaw.mapNotNull { (it as? String)?.trim() }
            .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
            .distinct()

        return BackupBundle(
            format = format,
            version = versionNum.toInt(),
            appVersion = appVersion,
            exportedAtMs = exportedAtMs,
            groups = groups,
            addons = addons,
        )
    }

    internal fun jsonString(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) {
                    sb.append("\\u")
                    val hex = ch.code.toString(16).padStart(4, '0')
                    sb.append(hex)
                } else {
                    sb.append(ch)
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    private class JsonParser(private val src: String) {
        private var pos = 0

        fun parseRoot(): Any? {
            // Strip optional UTF-8 BOM
            if (src.isNotEmpty() && src[0] == '\uFEFF') pos = 1
            skipWs()
            val value = parseValue(0)
            skipWs()
            if (pos != src.length) {
                throw IllegalArgumentException("Unexpected trailing characters in backup JSON.")
            }
            return value
        }

        private fun parseValue(depth: Int): Any? {
            if (depth > MAX_JSON_DEPTH) {
                throw IllegalArgumentException("Backup JSON nesting is too deep.")
            }
            skipWs()
            if (pos >= src.length) throw IllegalArgumentException("Unexpected end of backup JSON.")
            return when (src[pos]) {
                '{' -> parseObject(depth + 1)
                '[' -> parseArray(depth + 1)
                '"' -> parseString()
                't' -> expectLiteral("true", true)
                'f' -> expectLiteral("false", false)
                'n' -> expectLiteral("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected character '${src[pos]}' at position $pos.")
            }
        }

        private fun parseObject(depth: Int): Map<String, Any?> {
            pos++ // '{'
            skipWs()
            val map = LinkedHashMap<String, Any?>()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWs()
                if (pos >= src.length || src[pos] != '"') {
                    throw IllegalArgumentException("Expected object key at position $pos.")
                }
                val key = parseString()
                skipWs()
                if (pos >= src.length || src[pos] != ':') {
                    throw IllegalArgumentException("Expected ':' after key at position $pos.")
                }
                pos++
                map[key] = parseValue(depth)
                skipWs()
                if (pos >= src.length) throw IllegalArgumentException("Unterminated JSON object.")
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at position $pos.")
                }
            }
        }

        private fun parseArray(depth: Int): List<Any?> {
            pos++ // '['
            skipWs()
            val list = ArrayList<Any?>()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list += parseValue(depth)
                skipWs()
                if (pos >= src.length) throw IllegalArgumentException("Unterminated JSON array.")
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at position $pos.")
                }
            }
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) throw IllegalArgumentException("Unterminated escape sequence.")
                        when (val esc = src[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) throw IllegalArgumentException("Invalid \\u escape at position $pos.")
                                val code = src.substring(pos, pos + 4).toIntOrNull(16)
                                    ?: throw IllegalArgumentException("Invalid hex escape at position $pos.")
                                pos += 4
                                sb.append(code.toChar())
                            }
                            else -> throw IllegalArgumentException("Invalid escape '\\$esc' at position $pos.")
                        }
                    }
                    else -> {
                        if (ch.code < 0x20) throw IllegalArgumentException("Unescaped control character in JSON string.")
                        sb.append(ch)
                    }
                }
            }
            throw IllegalArgumentException("Unterminated JSON string.")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (src[pos] == '-') pos++
            var hasDigits = false
            while (pos < src.length && src[pos] in '0'..'9') {
                pos++
                hasDigits = true
            }
            if (!hasDigits) throw IllegalArgumentException("Invalid number at position $start.")
            var isFloat = false
            if (pos < src.length && src[pos] == '.') {
                isFloat = true
                pos++
                var fracDigits = false
                while (pos < src.length && src[pos] in '0'..'9') {
                    pos++
                    fracDigits = true
                }
                if (!fracDigits) throw IllegalArgumentException("Invalid fraction at position $start.")
            }
            if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
                var expDigits = false
                while (pos < src.length && src[pos] in '0'..'9') {
                    pos++
                    expDigits = true
                }
                if (!expDigits) throw IllegalArgumentException("Invalid exponent at position $start.")
            }
            val token = src.substring(start, pos)
            return if (isFloat) {
                token.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid number '$token'.")
            } else {
                token.toLongOrNull() ?: token.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid number '$token'.")
            }
        }

        private fun expectLiteral(literal: String, value: Any?): Any? {
            if (!src.startsWith(literal, pos)) {
                throw IllegalArgumentException("Expected '$literal' at position $pos.")
            }
            pos += literal.length
            return value
        }

        private fun skipWs() {
            while (pos < src.length) {
                when (src[pos]) {
                    ' ', '\t', '\r', '\n' -> pos++
                    else -> return
                }
            }
        }
    }
}
