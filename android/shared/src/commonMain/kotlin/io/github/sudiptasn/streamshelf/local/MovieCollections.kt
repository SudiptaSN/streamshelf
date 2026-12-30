package io.github.sudiptasn.streamshelf.local

/**
 * Pure Kotlin movie-collection detection and filesystem name sanitization.
 *
 * Keeps collection grouping conservative so standalone movies stay in
 * `Movies/<Movie (Year)>/<Movie (Year)>.<ext>`, while franchise entries and
 * multi-part releases group cleanly under `Movies/<Collection Name>/<Movie (Year)>.<ext>`.
 */
object MovieCollections {
    private const val MAX_NAME_BYTES = 120

    private val SEQUEL_MARKER = Regex(
        """(?i)(?:\s*[:\-–]\s*(?:part|pt\.?|chapter|ch\.?|vol\.?|volume|book)\s*(?:\d+|one|two|three|four|five|six|seven|eight|nine|ten|i{1,3}|iv|v|vi{0,3}|ix|x)\b.*$|\s+(?:part|pt\.?|chapter|ch\.?|vol\.?|volume|book)\s*(?:\d+|one|two|three|four|five|six|seven|eight|nine|ten|i{1,3}|iv|v|vi{0,3}|ix|x)\b.*$)""",
    )
    private val TRAILING_NUMBER = Regex("""(?i)\s+(?:[2-9]|1[0-9]|ii|iii|iv|vi|vii|viii|ix)(?:\s*[:\-–].*)?$""")
    private val COLON_SUBTITLE = Regex("""\s*[:\-–]\s+.+$""")
    private val NON_ALNUM = Regex("""[^a-z0-9]+""")
    private val NON_MOVIE_MARKERS = Regex(
        """(?i)\b(?:anniversary|making\s+of|behind\s+the\s+scenes|history\s+of|return\s+to|tribute|documentary|parody|in\s+concert|live\s+at|soundtrack|featurette|bloopers?|deleted\s+scenes|retrospective|reunion|special|creating\s+the\s+world|a\s+journey\s+into|the\s+story\s+of)\b""",
    )
    private val STRICT_SEQUEL_SUFFIX = Regex(
        """(?i)^(?:[2-9]|1[0-9]|20|ii|iii|iv|v|vi|vii|viii|ix|x)\b|^(?:part|pt|chapter|ch|vol|volume|book)\s+(?:\d+|one|two|three|four|five|six|seven|eight|nine|ten|i{1,3}|iv|v|vi{0,3}|ix|x)\b|^and\s+the\s+""",
    )
    private val BASE_DELIMITER_AFTER = Regex("""^\s*(?:[:\-–]|(?:\b(?:[2-9]|1[0-9]|20|ii|iii|iv|v|vi|vii|viii|ix|x|part|pt\.?|chapter|ch\.?|vol\.?|volume|book)\b))""", RegexOption.IGNORE_CASE)

    // Canonical unambiguous multi-movie franchises (matched on word boundaries at the start of a title).
    private val KNOWN_FRANCHISES: List<Pair<String, String>> = listOf(
        "harry potter" to "Harry Potter Collection",
        "fantastic beasts" to "Fantastic Beasts Collection",
        "the lord of the rings" to "The Lord of the Rings Collection",
        "lord of the rings" to "The Lord of the Rings Collection",
        "the hobbit" to "The Hobbit Collection",
        "star wars" to "Star Wars Collection",
        "dune" to "Dune Collection",
        "john wick" to "John Wick Collection",
        "the matrix" to "The Matrix Collection",
        "mission impossible" to "Mission Impossible Collection",
        "fast & furious" to "Fast & Furious Collection",
        "fast and furious" to "Fast & Furious Collection",
        "the fast and the furious" to "Fast & Furious Collection",
        "pirates of the caribbean" to "Pirates of the Caribbean Collection",
        "jurassic park" to "Jurassic Park Collection",
        "jurassic world" to "Jurassic World Collection",
        "the godfather" to "The Godfather Collection",
        "toy story" to "Toy Story Collection",
        "shrek" to "Shrek Collection",
        "despicable me" to "Despicable Me Collection",
        "minions" to "Despicable Me Collection",
        "kung fu panda" to "Kung Fu Panda Collection",
        "how to train your dragon" to "How to Train Your Dragon Collection",
        "ice age" to "Ice Age Collection",
        "indiana jones" to "Indiana Jones Collection",
        "back to the future" to "Back to the Future Collection",
        "the terminator" to "Terminator Collection",
        "terminator" to "Terminator Collection",
        "blade runner" to "Blade Runner Collection",
        "mad max" to "Mad Max Collection",
        "kill bill" to "Kill Bill Collection",
        "the hunger games" to "The Hunger Games Collection",
        "spider-man" to "Spider-Man Collection",
        "spider man" to "Spider-Man Collection",
        "the amazing spider-man" to "Spider-Man Collection",
        "the dark knight" to "The Dark Knight Collection",
        "iron man" to "Iron Man Collection",
        "captain america" to "Captain America Collection",
        "the avengers" to "The Avengers Collection",
        "avengers" to "The Avengers Collection",
        "guardians of the galaxy" to "Guardians of the Galaxy Collection",
        "deadpool" to "Deadpool Collection",
        "x-men" to "X-Men Collection",
        "planet of the apes" to "Planet of the Apes Collection",
        "rise of the planet of the apes" to "Planet of the Apes Collection",
        "dawn of the planet of the apes" to "Planet of the Apes Collection",
        "war for the planet of the apes" to "Planet of the Apes Collection",
        "kingdom of the planet of the apes" to "Planet of the Apes Collection",
        "transformers" to "Transformers Collection",
        "scream" to "Scream Collection",
        "the conjuring" to "The Conjuring Collection",
        "insidious" to "Insidious Collection",
        "a quiet place" to "A Quiet Place Collection",
        "top gun" to "Top Gun Collection",
        "gladiator" to "Gladiator Collection",
        "inside out" to "Inside Out Collection",
        "the incredibles" to "The Incredibles Collection",
        "incredibles" to "The Incredibles Collection",
        "frozen" to "Frozen Collection",
        "moana" to "Moana Collection",
        "paddington" to "Paddington Collection",
        "avatar" to "Avatar Collection",
        "bad boys" to "Bad Boys Collection",
        "men in black" to "Men in Black Collection",
        "ghostbusters" to "Ghostbusters Collection",
        "creed" to "Creed Collection",
        "die hard" to "Die Hard Collection",
        "lethal weapon" to "Lethal Weapon Collection",
        "ocean s eleven" to "Ocean's Collection",
        "ocean s twelve" to "Ocean's Collection",
        "ocean s thirteen" to "Ocean's Collection",
        "now you see me" to "Now You See Me Collection",
        "knives out" to "Knives Out Collection",
        "glass onion" to "Knives Out Collection",
        "kingsman" to "Kingsman Collection",
        "the bourne" to "Bourne Collection",
        "jason bourne" to "Bourne Collection",
        "twilight" to "Twilight Collection",
        "the twilight saga" to "Twilight Collection",
        "the chronicles of narnia" to "The Chronicles of Narnia Collection",
        "national treasure" to "National Treasure Collection",
        "night at the museum" to "Night at the Museum Collection",
        "final destination" to "Final Destination Collection",
        "evil dead" to "Evil Dead Collection",
        "venom" to "Venom Collection",
        "doctor strange" to "Doctor Strange Collection",
        "black panther" to "Black Panther Collection",
        "ant-man" to "Ant-Man Collection",
        "ant man" to "Ant-Man Collection",
        "sonic the hedgehog" to "Sonic the Hedgehog Collection",
        "zootopia" to "Zootopia Collection",
        "the equalizer" to "The Equalizer Collection",
        "the expendables" to "The Expendables Collection",
        "resident evil" to "Resident Evil Collection",
        "the maze runner" to "Maze Runner Collection",
        "maze runner" to "Maze Runner Collection",
        "divergent" to "Divergent Collection",
        "johnny english" to "Johnny English Collection",
        "shazam" to "Shazam Collection",
        "aquaman" to "Aquaman Collection",
        "wonder woman" to "Wonder Woman Collection",
        "thor" to "Thor Collection",
    ).sortedByDescending { it.first.length }

    private val GENERIC_ROOTS = setOf(
        "the", "a", "an", "my", "our", "new", "old", "big", "bad", "last", "one", "two", "man", "men", "war",
        "love", "life", "home", "day", "night", "dark", "red", "blue", "black", "white", "dead", "lost", "american",
    )

    /** Matches Rust's `offline::paths::sanitize` so Kotlin previews and Smart categorize match Rust downloads. */
    fun sanitizeSegment(name: String): String {
        val sb = StringBuilder(name.length)
        var lastSpace = true
        for (c in name) {
            val mapped = when {
                c in "<>:\"/\\|?*" || c.code < 32 || c.isWhitespace() -> ' '
                else -> c
            }
            if (mapped == ' ') {
                if (!lastSpace) sb.append(' ')
                lastSpace = true
            } else {
                sb.append(mapped)
                lastSpace = false
            }
        }
        var s = sb.toString().trim(' ', '.')
        if (s.encodeToByteArray().size > MAX_NAME_BYTES) {
            val cut = StringBuilder()
            var bytes = 0
            for (c in s) {
                val len = c.toString().encodeToByteArray().size
                if (bytes + len > MAX_NAME_BYTES) break
                cut.append(c)
                bytes += len
            }
            s = cut.toString().trimEnd(' ', '.')
        }
        return s.ifEmpty { "Untitled" }
    }

    /** Formats `"Show (2019)"` or `"Show"` when year is unknown. */
    fun titleFolderName(name: String, year: Int?): String =
        if (year != null && year > 0) "${sanitizeSegment(name)} ($year)" else sanitizeSegment(name)

    /**
     * Detects a collection name for a single movie title (used when no online collection metadata is available).
     * Returns `null` for standalone movies to avoid false grouping.
     */
    fun detectSingle(title: String): String? {
        val clean = title.trim()
        if (clean.length < 3) return null
        val norm = normalizeForMatch(clean)

        // 1. Curated unambiguous franchise list (boundary-matched at start).
        for ((prefix, collection) in KNOWN_FRANCHISES) {
            val pNorm = normalizeForMatch(prefix)
            if (norm == pNorm || norm.startsWith("$pNorm ")) {
                return collection
            }
        }

        // 2. Explicit multi-part/chapter/volume marker (e.g. "Foo: Part Two", "Bar Chapter 3", "Baz Vol. 1").
        val m = SEQUEL_MARKER.find(clean)
        if (m != null && m.range.first >= 3) {
            val base = clean.substring(0, m.range.first).trim(' ', ':', '-', '–')
            if (base.length >= 3 && normalizeForMatch(base) !in GENERIC_ROOTS) {
                return "${sanitizeSegment(base)} Collection"
            }
        }
        return null
    }

    /**
     * Extracts the franchise base name used to cluster multiple movie files together during
     * Smart categorize (e.g. `"Extraction 2"` + `"Extraction"` -> `"Extraction"`).
     */
    fun franchiseRoot(title: String): String? {
        val clean = title.trim()
        if (clean.length < 3) return null
        val single = detectSingle(clean)
        if (single != null) return single.removeSuffix(" Collection").trim()

        var base = clean
        SEQUEL_MARKER.find(base)?.let { if (it.range.first >= 3) base = base.substring(0, it.range.first) }
        COLON_SUBTITLE.find(base)?.let { if (it.range.first >= 4) base = base.substring(0, it.range.first) }
        TRAILING_NUMBER.find(base)?.let { if (it.range.first >= 3) base = base.substring(0, it.range.first) }
        base = base.trim(' ', ':', '-', '–')
        val norm = normalizeForMatch(base)
        if (norm.length < 4 || norm in GENERIC_ROOTS) return null
        return base
    }

    /**
     * Clusters a list of movie titles into collections whenever:
     * - a title hits [detectSingle], OR
     * - 2+ distinct movie titles share the same normalized [franchiseRoot].
     *
     * Returns a map from normalized title -> canonical collection name.
     */
    fun clusterByFranchise(titles: List<String>): Map<String, String> {
        val result = HashMap<String, String>()
        val byRoot = HashMap<String, MutableList<String>>()
        for (raw in titles) {
            val title = raw.trim()
            if (title.isEmpty()) continue
            val normTitle = normalizeForMatch(title)
            val known = detectSingle(title)
            if (known != null) {
                result[normTitle] = known
                continue
            }
            val root = franchiseRoot(title) ?: continue
            byRoot.getOrPut(normalizeForMatch(root)) { mutableListOf() }.add(title)
        }
        for ((_, group) in byRoot) {
            val distinctTitles = group.map { normalizeForMatch(it) }.distinct()
            if (distinctTitles.size >= 2) {
                val shortest = group.minByOrNull { it.length } ?: continue
                val rootName = franchiseRoot(shortest) ?: shortest
                val collectionName = "${sanitizeSegment(rootName)} Collection"
                for (t in group) {
                    result.putIfAbsent(normalizeForMatch(t), collectionName)
                }
            }
        }
        return result
    }

    /** Base search query to send to Cinemeta when finding sibling movies for a collection. */
    fun searchQueryFor(collectionName: String): String =
        collectionName.removeSuffix(" Collection").removeSuffix(" Saga").trim()

    /**
     * Strict check for whether [candidateTitle] belongs to [collectionName] (for Cinemeta fallback
     * lists). Rejects documentaries/specials/anniversaries and bare prefix collisions such as
     * `"Dune Drifter"`, `"Frozen River"`, or `"Avatar: The Last Airbender"`.
     */
    fun belongsTo(candidateTitle: String, collectionName: String): Boolean {
        val rawCand = candidateTitle.trim()
        val rawBase = searchQueryFor(collectionName).trim()
        val base = normalizeForMatch(rawBase)
        if (base.length < 3) return false
        val cand = normalizeForMatch(rawCand)
        if (cand == base) return true

        // Reject documentaries, anniversary specials, making-ofs, parodies, etc. unless the collection itself uses them.
        if (NON_MOVIE_MARKERS.containsMatchIn(rawCand) && !NON_MOVIE_MARKERS.containsMatchIn(rawBase)) {
            return false
        }

        // Known franchise cross-titles (e.g. "Glass Onion" -> "Knives Out Collection", "Minions" -> "Despicable Me Collection").
        val baseSingle = detectSingle(rawBase)
        val candSingle = detectSingle(rawCand)
        val sameKnown = candSingle != null && candSingle.equals(collectionName, ignoreCase = true)

        if (cand.startsWith("$base ")) {
            val restNorm = cand.removePrefix("$base ").trim()
            if (STRICT_SEQUEL_SUFFIX.containsMatchIn(restNorm)) return true
            // Allow colon/dash subtitle sequels (e.g. "Dune: Part Two", "John Wick: Chapter 4",
            // "Avatar: The Way of Water") while rejecting unrelated titles like "Dune Drifter".
            val rawLower = rawCand.lowercase()
            val afterBase = if (rawLower.startsWith(rawBase.lowercase())) {
                rawCand.substring(rawBase.length)
            } else {
                // Handle punctuation normalization differences cleanly (e.g. "Spider-Man" vs "Spider Man").
                val normPrefix = Regex(
                    "^" + base.split(' ').joinToString("""[^a-z0-9]+""") { Regex.escape(it) },
                    RegexOption.IGNORE_CASE,
                )
                normPrefix.find(rawCand)?.let { rawCand.substring(it.range.last + 1) }.orEmpty()
            }
            if (BASE_DELIMITER_AFTER.containsMatchIn(afterBase)) {
                // Guard against unrelated TV-series adaptations sharing a famous movie name.
                if (base == "avatar" && restNorm.contains("last airbender")) return false
                if (base == "harry potter" && restNorm.contains("hogwarts")) return false
                return true
            }
            // Reject loose prefix collisions like "Dune Drifter" / "Frozen River" / "Top Gunner".
            return false
        }

        // Allow alternate exact entries in the curated franchise list (e.g. "Minions" -> "Despicable Me Collection")
        // only when they don't trip non-movie markers and aren't unrelated prefix matches.
        if (sameKnown && baseSingle == null) return true
        return false
    }

    /** Normalizes a movie or collection title for matching. */
    fun normalizeForMatch(s: String): String =
        s.lowercase().replace(NON_ALNUM, " ").trim()
}
