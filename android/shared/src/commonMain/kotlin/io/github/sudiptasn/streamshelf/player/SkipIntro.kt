package io.github.sudiptasn.streamshelf.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.sudiptasn.streamshelf.platform.Platform
import io.github.sudiptasn.streamshelf.ui.common.onTv
import io.github.sudiptasn.streamshelf.ui.icons.Icons
import io.github.sudiptasn.streamshelf.ui.icons.SkipNext

/** Online intro & outro/credits markers returned by IntroDB (when embedded chapters are absent). */
data class EpisodeSegments(val intro: LongRange?, val outroStartMs: Long?)

private val INTRO_BLOCK = Regex(""""intro"\s*:\s*\{([^}]*)\}""")
private val OUTRO_BLOCK = Regex(""""outro"\s*:\s*\{([^}]*)\}""")
private val START_MS = Regex(""""start_ms"\s*:\s*(\d+(?:\.\d+)?)""")
private val END_MS = Regex(""""end_ms"\s*:\s*(\d+(?:\.\d+)?)""")
private val IH_START = Regex(""""start"\s*:\s*(\d+(?:\.\d+)?)""")
private val IH_END = Regex(""""end"\s*:\s*(\d+(?:\.\d+)?)""")
private val IH_LABEL = Regex(""""label"\s*:\s*"((?:\\.|[^"\\])*)"""")

/** Extracts balanced top-level `{...}` JSON objects (handling nested `{}` and escaped `\"`). */
private fun extractJsonObjects(body: String): List<String> {
    val objects = ArrayList<String>()
    var depth = 0
    var start = -1
    var inString = false
    var escaped = false
    for (i in body.indices) {
        val ch = body[i]
        if (escaped) {
            escaped = false
            continue
        }
        if (inString) {
            when (ch) {
                '\\' -> escaped = true
                '"' -> inString = false
            }
            continue
        }
        when (ch) {
            '"' -> inString = true
            '{' -> {
                if (depth == 0) start = i
                depth++
            }
            '}' -> {
                if (depth > 0) {
                    depth--
                    if (depth == 0 && start >= 0) {
                        objects += body.substring(start, i + 1)
                        start = -1
                    }
                }
            }
        }
    }
    return objects
}

/** Parses IntroDB `/segments` JSON without adding a serialization dependency. */
internal fun parseEpisodeSegments(body: String): EpisodeSegments? {
    val intro = INTRO_BLOCK.find(body)?.groupValues?.getOrNull(1)?.let { block ->
        val start = START_MS.find(block)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.toLong() ?: return@let null
        val end = END_MS.find(block)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.toLong() ?: return@let null
        if (start >= 0L && end > start + 2_000L) start..end else null
    }
    val outroStart = OUTRO_BLOCK.find(body)?.groupValues?.getOrNull(1)?.let { block ->
        START_MS.find(block)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.toLong()?.takeIf { it > 0L }
    }
    return if (intro == null && outroStart == null) null else EpisodeSegments(intro, outroStart)
}

/**
 * Parses IntroHater `/api/v1/segments/{imdbId}:{season}:{episode}` JSON array
 * (`[{"start":88,"end":127,"label":"Intro"}, {"start":1320,"end":1326,"label":"Credits"}]`).
 */
internal fun parseIntroHaterSegments(body: String): EpisodeSegments? {
    var intro: LongRange? = null
    var outroStartMs: Long? = null
    for (block in extractJsonObjects(body)) {
        val label = IH_LABEL.find(block)?.groupValues?.getOrNull(1)?.lowercase() ?: continue
        val startSec = IH_START.find(block)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: continue
        val endSec = IH_END.find(block)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        val startMs = (startSec * 1_000.0).toLong()
        val endMs = endSec?.let { (it * 1_000.0).toLong() }
        when {
            intro == null && (label.contains("intro") || label.contains("opening") || label.contains("theme")) -> {
                if (endMs != null && startMs >= 0L && endMs > startMs + 2_000L) {
                    intro = startMs..endMs
                }
            }
            outroStartMs == null && (label.contains("credit") || label.contains("outro") || label.contains("ending")) -> {
                if (startMs > 0L) outroStartMs = startMs
            }
        }
    }
    return if (intro == null && outroStartMs == null) null else EpisodeSegments(intro, outroStartMs)
}

/** Resolves `(season, episode)` from explicit fields or a Stremio `tt1234567:season:episode` videoId. */
fun resolveEpisodeNumbers(videoId: String, season: Int?, episode: Int?): Pair<Int, Int>? {
    if (season != null && episode != null && season > 0 && episode > 0) return season to episode
    val parts = videoId.split(':')
    if (parts.size >= 3) {
        val s = parts[parts.size - 2].toIntOrNull()
        val e = parts[parts.size - 1].toIntOrNull()
        if (s != null && e != null && s > 0 && e > 0) return s to e
    }
    return null
}

private const val INTRO_SEGMENTS_STORE = "intro_segments"

private fun serializeSegments(seg: EpisodeSegments?): String =
    "${seg?.intro?.first ?: -1},${seg?.intro?.last ?: -1}|${seg?.outroStartMs ?: -1}|1"

private fun deserializeSegments(raw: String): Pair<Boolean, EpisodeSegments?> {
    val parts = raw.split('|')
    if (parts.size < 2) return false to null
    val introParts = parts[0].split(',')
    val intro = if (introParts.size == 2) {
        val s = introParts[0].toLongOrNull() ?: -1L
        val e = introParts[1].toLongOrNull() ?: -1L
        if (s >= 0L && e > s + 2_000L) s..e else null
    } else null
    val outro = parts[1].toLongOrNull()?.takeIf { it > 0L }
    val seg = if (intro == null && outro == null) null else EpisodeSegments(intro, outro)
    val completeOrChecked = parts.size >= 3
    return completeOrChecked to seg
}

/**
 * Fetches community intro/outro timestamps from IntroDB (`api.introdb.app`) with an automatic
 * IntroHater (`introhater.com`) fallback/merge for IMDb episodes, backed by an app-private
 * offline cache so downloaded/local episodes still get Skip Intro and credits Next Episode markers.
 */
suspend fun fetchEpisodeSegments(metaId: String, season: Int?, episode: Int?): EpisodeSegments? {
    val imdbId = metaId.substringBefore(':').trim()
    if (!imdbId.startsWith("tt") || season == null || episode == null || season <= 0 || episode <= 0) return null
    val key = "$imdbId:$season:$episode"
    val store = runCatching { Platform.current.settings(INTRO_SEGMENTS_STORE) }.getOrNull()
    val raw = store?.getString(key)
    val (checked, cached) = if (raw != null) deserializeSegments(raw) else false to null
    if (checked || (cached != null && cached.intro != null && cached.outroStartMs != null)) return cached
    if (!runCatching { Platform.current.isOnline() }.getOrDefault(true)) return cached

    var hadResponse = false
    val dbUrl = "https://api.introdb.app/segments?imdb_id=$imdbId&season=$season&episode=$episode"
    val dbText = runCatching { Platform.current.fetchText(dbUrl, timeoutMs = 9_000) }.getOrNull()
    if (dbText != null) hadResponse = true
    val dbParsed = dbText?.let(::parseEpisodeSegments)

    val merged = if (dbParsed != null && dbParsed.intro != null && dbParsed.outroStartMs != null) {
        dbParsed
    } else {
        val ihUrl = "https://introhater.com/api/v1/segments/$imdbId:$season:$episode"
        val ihText = runCatching { Platform.current.fetchText(ihUrl, timeoutMs = 8_000) }.getOrNull()
        if (ihText != null) hadResponse = true
        val ihParsed = ihText?.let(::parseIntroHaterSegments)
        val intro = dbParsed?.intro ?: ihParsed?.intro ?: cached?.intro
        val outro = dbParsed?.outroStartMs ?: ihParsed?.outroStartMs ?: cached?.outroStartMs
        if (intro == null && outro == null) null else EpisodeSegments(intro, outro)
    }
    if (merged != null || hadResponse) {
        store?.putString(key, serializeSegments(merged ?: cached))
    }
    return merged ?: cached
}

/**
 * "Skip intro": prefers embedded file chapters ([introOf]) and falls back to online IntroDB
 * timestamps ([setExternalIntro]) so streams without chapters still get the button.
 * The player reports where it is ([onPosition]); main thread only.
 */
class SkipIntro {
    /** The video is inside the opening titles, and they were not skipped just now. */
    var offered by mutableStateOf(false)
        private set

    /** They have only just begun: the button shows by itself. Later it comes and goes with the controls. */
    var fresh by mutableStateOf(false)
        private set

    private var chapters: List<Chapter> = emptyList()
    private var externalIntro: LongRange? = null
    private var durationMs = 0L
    private var intro: LongRange? = null
    private var enteredAtMs: Long? = null

    /** Skipped, and the player is still on its way out of them. */
    private var skipping = false

    private fun resolveIntro(): LongRange? =
        introOf(chapters, durationMs) ?: externalIntro?.takeIf { durationMs <= 0L || it.last <= durationMs }

    /** Another video. */
    fun reset() {
        durationMs = 0
        externalIntro = null
        onChapters(emptyList())
        leave()
    }

    fun onChapters(chapters: List<Chapter>) {
        this.chapters = chapters
        intro = resolveIntro()
    }

    fun setExternalIntro(range: LongRange?) {
        externalIntro = range
        intro = resolveIntro()
    }

    fun onPosition(positionMs: Long, durationMs: Long) {
        if (durationMs != this.durationMs) {
            this.durationMs = durationMs
            intro = resolveIntro()
        }
        val intro = intro
        if (intro == null || positionMs !in intro) return leave()
        val entered = enteredAtMs ?: positionMs.also { enteredAtMs = it }
        fresh = positionMs - entered < SHOWN_MS
        // Not for the last moment: a jump that lands just before the end would bring it back.
        offered = !skipping && intro.last - positionMs >= LAST_MOMENT_MS
    }

    /** The button was tapped: the place to go on from. Null: there is nothing to skip any more. */
    fun skip(): Long? {
        val end = intro?.last?.plus(1) ?: return null
        if (!offered) return null
        skipping = true
        offered = false
        return end
    }

    private fun leave() {
        enteredAtMs = null
        skipping = false
        offered = false
        fresh = false
    }

    private companion object {
        const val SHOWN_MS = 10_000L
        const val LAST_MOMENT_MS = 2_000L
    }
}

/** Netflix-style dark glass "Skip Intro" button at the bottom right, above the controls/seek bar. */
@Composable
fun BoxScope.SkipIntroLayer(skipIntro: SkipIntro, controls: Boolean, onSeekTo: (Long) -> Unit, side: Dp = 0.dp, onGone: () -> Unit = {}) {
    if (onTv) return TvSkip(skipIntro, controls, onSeekTo, onGone)
    val shape = RoundedCornerShape(10.dp)
    AnimatedVisibility(
        visible = skipIntro.offered && (skipIntro.fresh || controls),
        enter = fadeIn() + slideInHorizontally { it / 4 },
        exit = fadeOut() + slideOutHorizontally { it / 4 },
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(horizontal = side)
            .padding(end = 20.dp, bottom = if (controls) 118.dp else 32.dp),
    ) {
        Row(
            modifier = Modifier
                .shadow(12.dp, shape, ambientColor = Color.Black.copy(alpha = 0.45f), spotColor = Color.Black.copy(alpha = 0.55f))
                .clip(shape)
                .background(PlayerOverlayTheme.glassSolidBg)
                .border(0.9.dp, PlayerOverlayTheme.rimStrong, shape)
                .clickable(role = Role.Button) { skipIntro.skip()?.let(onSeekTo) }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                "Skip Intro",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 1,
            )
            Icon(Icons.Rounded.SkipNext, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}
