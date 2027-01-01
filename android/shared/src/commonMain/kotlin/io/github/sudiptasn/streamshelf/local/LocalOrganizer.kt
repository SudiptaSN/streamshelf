package io.github.sudiptasn.streamshelf.local

import io.github.sudiptasn.streamshelf.platform.CinemetaMatch
import io.github.sudiptasn.streamshelf.platform.LocalFolderEntry

enum class OrganizedCategory {
    SHOW,
    COLLECTION,
    MOVIE,
}

data class FileMove(
    val sourceUri: String,
    val sourceRel: String,
    val targetRel: String,
    val sizeBytes: Long,
    val isSidecar: Boolean = false,
)

data class OrganizeItem(
    val category: OrganizedCategory,
    val title: String,
    val folderLabel: String,
    val videoMove: FileMove,
    val sidecarMoves: List<FileMove> = emptyList(),
    val isPack: Boolean = false,
    val packVideoCount: Int = 0,
) {
    val totalMoves: Int get() = 1 + sidecarMoves.size
}

data class OrganizePlan(
    val root: String,
    val items: List<OrganizeItem>,
    val alreadyOrganized: Int,
    val skippedUnrecognized: Int,
    val skippedAppManaged: Int,
    val skippedPacks: Int,
    val skippedCollisions: Int,
) {
    val showCount: Int get() = items.count { it.category == OrganizedCategory.SHOW && !it.isPack }
    val collectionCount: Int get() = items.count { it.category == OrganizedCategory.COLLECTION && !it.isPack }
    val movieCount: Int get() = items.count { it.category == OrganizedCategory.MOVIE && !it.isPack }
    val packCount: Int get() = items.count { it.isPack }
    val subtitleCount: Int get() = items.sumOf { it.sidecarMoves.count { m -> m.isSidecar } }
    val totalFilesToMove: Int get() = items.sumOf { it.totalMoves }
    val totalSkipped: Int get() = skippedUnrecognized + skippedAppManaged + skippedPacks + skippedCollisions
}

data class OrganizeResult(
    val movedFiles: Int,
    val skippedFiles: Int,
    val failedFiles: Int,
    val firstError: String? = null,
)

/**
 * Pure Kotlin planner for Settings → Local & Pre-downloaded Library → Smart categorize.
 *
 * Target layout (matches Rust's `offline::paths`):
 * - TV Shows: `Shows/<Show (Year)>/Season XX/<original filename>`
 * - Movie Collections: `Movies/<Collection Name>/<original filename>`
 * - Standalone Movies: `Movies/<Movie (Year)>/<original filename>`
 *
 * Matching subtitle sidecars (`.srt`, `.ass`, `.ssa`, `.vtt`, `.sub`, `.idx`) move right beside
 * their video file. App-managed folders containing `.streamshelf*.json` are skipped so the offline
 * SQLite database stays consistent. Never overwrites existing files.
 */
object LocalOrganizer {
    val SUBTITLE_EXTENSIONS = setOf("srt", "ass", "ssa", "vtt", "sub", "idx")

    private val CAMERA_OR_JUNK = Regex(
        """(?i)^(?:vid[_-]\d{6,}|img[_-]\d{4,}|pxl[_-]\d{6,}|screen[\s_-]?recorder|screenshot|whatsapp[\s_-]?video|sample|trailer)""",
    )
    private val PACK_KEYWORDS = Regex(
        """(?i)\b(?:complete|full[\s._-]*series|seasons?[\s._-]*\d{1,2}[\s._-]*(?:to|-)[\s._-]*\d{1,2}|s\d{1,2}[\s._-]*-[\s._-]*s?\d{1,2}|collection|trilogy|quadrilogy|duology|anthology|box[\s._-]*set|saga|pack)\b""",
    )
    private val DISTINCT_PACK_KEYWORDS = Regex(
        """(?i)\b(?:trilogy|quadrilogy|duology|anthology|box[\s._-]*set|saga|full[\s._-]*series|complete[\s._-]*series)\b""",
    )
    private val GENERIC_FOLDER_WORDS = setOf(
        "movie", "movies", "film", "films", "show", "shows", "tv", "series", "video", "videos", "media",
        "all", "my", "the", "a", "an", "best", "top", "new", "old", "favorite", "favorites", "favourite",
        "favourites", "downloaded", "downloads", "download", "unsorted", "misc", "other", "temp", "library",
        "complete", "full", "collection", "collections", "pack", "packs", "box", "set", "boxset", "anthology",
        "saga", "trilogy", "duology", "quadrilogy",
        "action", "comedy", "horror", "drama", "thriller", "scifi", "sci", "fi", "fantasy", "anime", "kids",
        "family", "documentary", "documentaries", "romance",
    )
    private val SEASON_PACK_DIR = Regex("""(?i)\b(?:season[\s._-]*\d{1,2}|s\d{1,2})\b(?!\s*e\d)""")
    private val PLAIN_SEASON_FOLDER = Regex("""(?i)^season\s+\d{1,2}$""")
    private val RELEASE_HINT = Regex(
        """(?i)\b(?:2160p|1440p|1080p|720p|480p|4k|uhd|web[\s._-]*dl|webrip|bluray|blu[\s._-]*ray|bdrip|brrip|hdtv|x264|x265|hevc|av1|aac|ddp|10bit|hdr|repack|proper|multi|dual[\s._-]*audio)\b""",
    )

    private val MULTI_SEASON_MARKER = Regex(
        """(?i)\b(?:complete|full[\s._-]*series|seasons?[\s._-]*\d{1,2}[\s._-]*(?:to|-)[\s._-]*\d{1,2}|s\d{1,2}[\s._-]*-[\s._-]*s?\d{1,2})\b""",
    )
    private val SINGLE_SEASON_NUM = Regex("""(?i)\b(?:season[\s._-]*(\d{1,2})|s(\d{1,2}))\b(?!\s*e\d)""")

    private fun extractPackSingleSeason(packDirName: String): Int? {
        if (MULTI_SEASON_MARKER.containsMatchIn(packDirName)) return null
        val m = SINGLE_SEASON_NUM.find(packDirName) ?: return null
        return (m.groupValues[1].ifEmpty { m.groupValues[2] }).toIntOrNull()
    }

    internal fun isPackFolderName(name: String): Boolean {
        val clean = name.trim()
        if (clean.equals("Movies", ignoreCase = true) || clean.equals("Shows", ignoreCase = true)) return false
        if (PLAIN_SEASON_FOLDER.matches(clean)) return false
        if (SEASON_PACK_DIR.containsMatchIn(clean) && RELEASE_HINT.containsMatchIn(clean)) return true
        if (MULTI_SEASON_MARKER.containsMatchIn(clean)) {
            val remainder = clean.replace(MULTI_SEASON_MARKER, " ").replace(RELEASE_HINT, " ")
                .lowercase().split(Regex("""[^a-z0-9]+""")).filter { it.isNotEmpty() && it !in GENERIC_FOLDER_WORDS }
            return remainder.isNotEmpty()
        }
        if (!PACK_KEYWORDS.containsMatchIn(clean)) return false
        val tokens = clean.replace(RELEASE_HINT, " ")
            .lowercase()
            .split(Regex("""[^a-z0-9]+"""))
            .filter { it.isNotEmpty() && it !in GENERIC_FOLDER_WORDS }
        // Require a specific franchise/title token (so "Movie Collection", "Complete Shows", "TV Pack" are never treated as packs).
        return tokens.isNotEmpty()
    }

    fun isSubtitleFile(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext.isNotEmpty() && ext != name.lowercase() && ext in SUBTITLE_EXTENSIONS
    }

    fun isAppInfoFile(name: String): Boolean =
        (name.startsWith(".streamshelf") || name.startsWith(".stremshelf") || name.startsWith(".velodl") || name.startsWith(".streamdl")) && name.endsWith(".json")

    fun plan(
        root: String,
        entries: List<LocalFolderEntry>,
        metadataByRel: Map<String, CinemetaMatch> = emptyMap(),
        collectionByTitle: Map<String, String> = emptyMap(),
        skipPacks: Boolean = false,
    ): OrganizePlan {
        val files = entries.filter { !it.isDir }.map {
            it.copy(relativePath = normalizeRel(it.relativePath))
        }
        val appManagedDirs = files
            .filter { isAppInfoFile(it.name) }
            .map { parentOf(it.relativePath).lowercase() }
            .toSet()

        fun isUnderAppManaged(rel: String): Boolean {
            if (appManagedDirs.isEmpty()) return false
            if ("" in appManagedDirs) return true
            var cur = parentOf(rel).lowercase()
            while (cur.isNotEmpty()) {
                if (cur in appManagedDirs) return true
                cur = parentOf(cur)
            }
            return false
        }

        val videos = files.filter { !it.name.startsWith(".") && LocalMediaParser.isVideoFile(it.name) }
        val subtitlesByDir = files
            .filter { !it.name.startsWith(".") && isSubtitleFile(it.name) }
            .groupBy { parentOf(it.relativePath).lowercase() }

        // Detect pack folders (2+ videos inside a season-pack, full-series, or collection/trilogy folder)
        // and leave their existing folder structure and filenames completely untouched.
        val videoCountsByDir = HashMap<String, Int>()
        for (v in videos) {
            var cur = parentOf(v.relativePath).lowercase()
            while (cur.isNotEmpty()) {
                videoCountsByDir[cur] = (videoCountsByDir[cur] ?: 0) + 1
                cur = parentOf(cur)
            }
        }
        val packDirs = videoCountsByDir
            .filter { (dir, count) ->
                if (count < 2) return@filter false
                val dirName = dir.substringAfterLast('/')
                if (!isPackFolderName(dirName)) return@filter false
                // Guard against loose user folders like "My Collection/" containing unrelated movies unless
                // it has release/season/distinct-pack hints or coherent franchise/series files inside.
                val videosInside = videos.filter { parentOf(it.relativePath).lowercase() == dir || parentOf(it.relativePath).lowercase().startsWith("$dir/") }
                val hasStrongPackMarker = RELEASE_HINT.containsMatchIn(dirName) ||
                    MULTI_SEASON_MARKER.containsMatchIn(dirName) ||
                    SEASON_PACK_DIR.containsMatchIn(dirName) ||
                    DISTINCT_PACK_KEYWORDS.containsMatchIn(dirName)
                if (hasStrongPackMarker) return@filter true
                val parsedInside = videosInside.map { LocalMediaParser.parse(it.name, it.relativePath) }
                if (parsedInside.any { it.isSeries } || videosInside.any { metadataByRel[it.relativePath]?.kind == "series" }) {
                    return@filter true
                }
                val movieCols = videosInside.mapNotNull { v ->
                    val m = metadataByRel[v.relativePath]
                    val p = LocalMediaParser.parse(v.name, v.relativePath)
                    val t = (m?.name ?: p.title).trim()
                    val norm = MovieCollections.normalizeForMatch(t)
                    collectionByTitle[norm]?.takeIf { it.isNotBlank() }
                        ?: collectionByTitle[m?.id.orEmpty()]?.takeIf { it.isNotBlank() }
                        ?: MovieCollections.detectSingle(t, m?.year ?: p.year)
                }
                val distinctCols = movieCols.map { it.lowercase() }.distinct()
                distinctCols.size == 1 && movieCols.size == videosInside.size
            }
            .keys

        fun isUnderPack(rel: String): Boolean {
            if (packDirs.isEmpty()) return false
            var cur = parentOf(rel).lowercase()
            while (cur.isNotEmpty()) {
                if (cur in packDirs) return true
                cur = parentOf(cur)
            }
            return false
        }

        // Keep only the outermost pack directories so nested packs move together as one intact folder.
        val topPackDirs = packDirs
            .filter { dir ->
                var cur = parentOf(dir)
                var hasPackAncestor = false
                while (cur.isNotEmpty()) {
                    if (cur in packDirs) {
                        hasPackAncestor = true
                        break
                    }
                    cur = parentOf(cur)
                }
                !hasPackAncestor
            }
            .sortedBy { it.lowercase() }

        fun topPackOf(rel: String): String? {
            if (topPackDirs.isEmpty()) return null
            var cur = parentOf(rel).lowercase()
            while (cur.isNotEmpty()) {
                if (cur in topPackDirs) return cur
                cur = parentOf(cur)
            }
            return null
        }

        val packFilesByDir = LinkedHashMap<String, MutableList<LocalFolderEntry>>()
        for (f in files) {
            if (f.name.startsWith(".")) continue
            val pk = topPackOf(f.relativePath) ?: continue
            packFilesByDir.getOrPut(pk) { mutableListOf() }.add(f)
        }

        // First pass: parse all non-app-managed, non-pack videos so we can cluster sibling franchise movies.
        data class Candidate(
            val entry: LocalFolderEntry,
            val parsed: ParsedMedia,
            val match: CinemetaMatch?,
            val isSeries: Boolean,
            val title: String,
            val year: Int?,
        )

        val eligible = ArrayList<Candidate>()
        var skippedAppManaged = 0
        var skippedPacks = 0
        var skippedUnrecognized = 0

        for (v in videos) {
            if (isUnderAppManaged(v.relativePath)) {
                skippedAppManaged++
                continue
            }
            if (topPackOf(v.relativePath) != null) {
                continue
            }
            val parsed = LocalMediaParser.parse(v.name, v.relativePath)
            val match = metadataByRel[v.relativePath]
            val title = (match?.name ?: parsed.title).trim()
            val year = match?.year ?: parsed.year
            val isSeries = parsed.isSeries || match?.kind == "series"
            val stem = v.name.substringBeforeLast('.')
            if (title.length < 2 || CAMERA_OR_JUNK.containsMatchIn(stem)) {
                skippedUnrecognized++
                continue
            }
            eligible += Candidate(v, parsed, match, isSeries, title, year)
        }

        val movieTitles = eligible.filter { !it.isSeries }.map { it.title }
        val clusteredCollections = MovieCollections.clusterByFranchise(movieTitles)

        val existingPaths = files.map { it.relativePath.lowercase() }.toMutableSet()
        val plannedTargets = HashSet<String>()
        val claimedSidecars = HashSet<String>()
        val items = ArrayList<OrganizeItem>()
        var alreadyOrganized = 0
        var skippedCollisions = 0

        // Plan whole-pack moves first so multi-video torrent packs stay completely intact inside
        // Shows/<Show (Year)>/[Season XX/]<pack folder>/ or Movies/<Collection>/<pack folder>/.
        for (packKey in topPackDirs) {
            val packFiles = packFilesByDir[packKey].orEmpty()
            val packVideos = packFiles.filter { LocalMediaParser.isVideoFile(it.name) }
            if (packVideos.isEmpty()) continue
            val firstVideo = packVideos.first()
            // Recover original-case pack relative path from any file inside it.
            val sampleRel = firstVideo.relativePath
            val packRel = sampleRel.substring(0, packKey.length)
            if (packFiles.any { isUnderAppManaged(it.relativePath) }) {
                skippedAppManaged += packVideos.size
                continue
            }
            if (skipPacks) {
                skippedPacks += packVideos.size
                continue
            }
            val packDirName = packRel.substringAfterLast('/')
            val parsedPack = LocalMediaParser.parse(packDirName, packRel)
            val parsedVideos = packVideos.map { v -> v to LocalMediaParser.parse(v.name, v.relativePath) }
            val matchedVideo = packVideos.firstNotNullOfOrNull { metadataByRel[it.relativePath] }
            val isShowPack = MULTI_SEASON_MARKER.containsMatchIn(packDirName) ||
                SINGLE_SEASON_NUM.containsMatchIn(packDirName) ||
                matchedVideo?.kind == "series" ||
                parsedVideos.any { it.second.isSeries }

            val (category, targetBaseDir, packTitle) = if (isShowPack) {
                val showTitle = (matchedVideo?.name ?: parsedPack.title.ifBlank { parsedVideos.firstOrNull()?.second?.title.orEmpty() })
                    .replace(Regex("""(?i)\s*\b(?:complete|full\s*series|seasons?\s*\d.*|s\d{1,2}.*)\b.*$"""), "")
                    .trim()
                if (showTitle.length < 2) {
                    skippedUnrecognized += packVideos.size
                    continue
                }
                val showYear = matchedVideo?.year ?: parsedPack.year
                val showFolder = MovieCollections.titleFolderName(showTitle, showYear)
                val singleSeason = extractPackSingleSeason(packDirName)
                val dest = if (singleSeason != null && singleSeason >= 0) {
                    "Shows/$showFolder/Season ${singleSeason.toString().padStart(2, '0')}/$packDirName"
                } else {
                    "Shows/$showFolder/$packDirName"
                }
                Triple(OrganizedCategory.SHOW, dest, showTitle)
            } else {
                val colTitle = packVideos.firstNotNullOfOrNull { v ->
                    val m = metadataByRel[v.relativePath]
                    val p = LocalMediaParser.parse(v.name, v.relativePath)
                    val t = (m?.name ?: p.title).trim()
                    val norm = MovieCollections.normalizeForMatch(t)
                    collectionByTitle[norm]?.takeIf { it.isNotBlank() }
                        ?: collectionByTitle[m?.id.orEmpty()]?.takeIf { it.isNotBlank() }
                        ?: MovieCollections.detectSingle(t)
                } ?: MovieCollections.detectSingle(parsedPack.title)
                    ?: parsedPack.title.trim().takeIf { it.length >= 2 }
                    ?: run {
                        skippedUnrecognized += packVideos.size
                        continue
                    }
                val colFolder = MovieCollections.sanitizeSegment(colTitle)
                Triple(OrganizedCategory.COLLECTION, "Movies/$colFolder/$packDirName", colTitle)
            }

            if (targetBaseDir.equals(packRel, ignoreCase = true)) {
                alreadyOrganized += packVideos.size
                continue
            }

            val moves = packFiles.map { f ->
                val innerRel = f.relativePath.removePrefix("$packRel/").removePrefix(packRel)
                val fTarget = "$targetBaseDir/${innerRel.trimStart('/')}"
                FileMove(
                    sourceUri = f.uri,
                    sourceRel = f.relativePath,
                    targetRel = fTarget,
                    sizeBytes = f.sizeBytes,
                    isSidecar = isSubtitleFile(f.name),
                )
            }
            val hasCollision = moves.any { mv ->
                val key = mv.targetRel.lowercase()
                key in existingPaths || key in plannedTargets
            }
            if (hasCollision) {
                skippedCollisions += packVideos.size
                continue
            }
            moves.forEach { plannedTargets += it.targetRel.lowercase() }
            val primaryMove = moves.firstOrNull { LocalMediaParser.isVideoFile(it.sourceRel.substringAfterLast('/')) }
                ?: moves.first()
            val restMoves = moves.filter { it !== primaryMove }
            items += OrganizeItem(
                category = category,
                title = packTitle,
                folderLabel = targetBaseDir,
                videoMove = primaryMove,
                sidecarMoves = restMoves,
                isPack = true,
                packVideoCount = packVideos.size,
            )
        }

        for (c in eligible) {
            val v = c.entry
            val (category, targetDir) = if (c.isSeries) {
                val showFolder = MovieCollections.titleFolderName(c.title, c.year)
                val dir = if (c.parsed.season != null && c.parsed.season >= 0) {
                    "Shows/$showFolder/Season ${c.parsed.season.toString().padStart(2, '0')}"
                } else {
                    "Shows/$showFolder"
                }
                OrganizedCategory.SHOW to dir
            } else {
                val normTitle = MovieCollections.normalizeForMatch(c.title)
                val explicitCol = collectionByTitle[normTitle]?.takeIf { it.isNotBlank() }
                    ?: collectionByTitle[c.match?.id.orEmpty()]?.takeIf { it.isNotBlank() }
                val col = explicitCol ?: clusteredCollections[normTitle]
                if (col != null) {
                    OrganizedCategory.COLLECTION to "Movies/${MovieCollections.sanitizeSegment(col)}"
                } else {
                    OrganizedCategory.MOVIE to "Movies/${MovieCollections.titleFolderName(c.title, c.year)}"
                }
            }

            val targetRel = "$targetDir/${v.name}"
            if (targetRel.equals(v.relativePath, ignoreCase = true)) {
                alreadyOrganized++
                continue
            }
            val targetKey = targetRel.lowercase()
            if (targetKey in existingPaths || targetKey in plannedTargets) {
                skippedCollisions++
                continue
            }

            val videoStem = v.name.substringBeforeLast('.').lowercase()
            val srcDir = parentOf(v.relativePath).lowercase()
            val sidecarMoves = ArrayList<FileMove>()
            for (sub in subtitlesByDir[srcDir].orEmpty()) {
                val subKey = sub.relativePath.lowercase()
                if (subKey in claimedSidecars) continue
                val subStem = sub.name.substringBeforeLast('.').lowercase()
                if (subStem == videoStem || subStem.startsWith("$videoStem.")) {
                    val subTarget = "$targetDir/${sub.name}"
                    val subTargetKey = subTarget.lowercase()
                    if (subTargetKey !in existingPaths && subTargetKey !in plannedTargets && !subTarget.equals(sub.relativePath, ignoreCase = true)) {
                        sidecarMoves += FileMove(
                            sourceUri = sub.uri,
                            sourceRel = sub.relativePath,
                            targetRel = subTarget,
                            sizeBytes = sub.sizeBytes,
                            isSidecar = true,
                        )
                        claimedSidecars += subKey
                        plannedTargets += subTargetKey
                    }
                }
            }

            plannedTargets += targetKey
            items += OrganizeItem(
                category = category,
                title = c.title,
                folderLabel = targetDir,
                videoMove = FileMove(
                    sourceUri = v.uri,
                    sourceRel = v.relativePath,
                    targetRel = targetRel,
                    sizeBytes = v.sizeBytes,
                ),
                sidecarMoves = sidecarMoves,
            )
        }

        return OrganizePlan(
            root = root,
            items = items.sortedWith(compareBy({ it.category.ordinal }, { it.folderLabel.lowercase() }, { it.videoMove.sourceRel.lowercase() })),
            alreadyOrganized = alreadyOrganized,
            skippedUnrecognized = skippedUnrecognized,
            skippedAppManaged = skippedAppManaged,
            skippedPacks = skippedPacks,
            skippedCollisions = skippedCollisions,
        )
    }

    /** Unique parent directory paths (deepest first) from which files were moved, for empty-folder cleanup. */
    fun sourceDirsDeepestFirst(items: List<OrganizeItem>): List<String> {
        val dirs = HashSet<String>()
        for (item in items) {
            var cur = parentOf(item.videoMove.sourceRel)
            while (cur.isNotEmpty()) {
                dirs += cur
                cur = parentOf(cur)
            }
            for (sc in item.sidecarMoves) {
                var s = parentOf(sc.sourceRel)
                while (s.isNotEmpty()) {
                    dirs += s
                    s = parentOf(s)
                }
            }
        }
        return dirs.sortedByDescending { it.count { ch -> ch == '/' } }
    }

    private fun normalizeRel(rel: String): String =
        rel.replace('\\', '/').trim('/')

    internal fun parentOf(rel: String): String =
        rel.substringBeforeLast('/', missingDelimiterValue = "")
}
