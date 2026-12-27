package dev.streamdl.app.player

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
import dev.streamdl.app.platform.Platform
import dev.streamdl.app.ui.common.onTv
import dev.streamdl.app.ui.icons.Icons
import dev.streamdl.app.ui.icons.SkipNext

/** Online intro & outro/credits markers returned by IntroDB (when embedded chapters are absent). */
data class EpisodeSegments(val intro: LongRange?, val outroStartMs: Long?)

private val INTRO_BLOCK = Regex(""""intro"\s*:\s*\{([^}]*)\}""")
private val OUTRO_BLOCK = Regex(""""outro"\s*:\s*\{([^}]*)\}""")
private val START_MS = Regex(""""start_ms"\s*:\s*(\d+)""")
private val END_MS = Regex(""""end_ms"\s*:\s*(\d+)""")

/** Parses IntroDB `/segments` JSON without adding a serialization dependency. */
internal fun parseEpisodeSegments(body: String): EpisodeSegments? {
    val intro = INTRO_BLOCK.find(body)?.groupValues?.getOrNull(1)?.let { block ->
        val start = START_MS.find(block)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: return@let null
        val end = END_MS.find(block)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: return@let null
        if (start >= 0L && end > start + 2_000L) start..end else null
    }
    val outroStart = OUTRO_BLOCK.find(body)?.groupValues?.getOrNull(1)?.let { block ->
        START_MS.find(block)?.groupValues?.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0L }
    }
    return if (intro == null && outroStart == null) null else EpisodeSegments(intro, outroStart)
}

private const val INTRO_SEGMENTS_STORE = "intro_segments"

private fun serializeSegments(seg: EpisodeSegments): String =
    "${seg.intro?.first ?: -1},${seg.intro?.last ?: -1}|${seg.outroStartMs ?: -1}"

private fun deserializeSegments(raw: String): EpisodeSegments? {
    val parts = raw.split('|')
    if (parts.size != 2) return null
    val introParts = parts[0].split(',')
    val intro = if (introParts.size == 2) {
        val s = introParts[0].toLongOrNull() ?: -1L
        val e = introParts[1].toLongOrNull() ?: -1L
        if (s >= 0L && e > s + 2_000L) s..e else null
    } else null
    val outro = parts[1].toLongOrNull()?.takeIf { it > 0L }
    return if (intro == null && outro == null) null else EpisodeSegments(intro, outro)
}

/**
 * Fetches community intro/outro timestamps from IntroDB (`api.introdb.app`) for IMDb episodes,
 * backed by an app-private offline cache so downloaded/local episodes still get Skip Intro and
 * credits Next Episode markers when watching offline.
 */
suspend fun fetchEpisodeSegments(metaId: String, season: Int?, episode: Int?): EpisodeSegments? {
    if (!metaId.startsWith("tt") || season == null || episode == null || season <= 0 || episode <= 0) return null
    val key = "$metaId:$season:$episode"
    val store = runCatching { Platform.current.settings(INTRO_SEGMENTS_STORE) }.getOrNull()
    store?.getString(key)?.let(::deserializeSegments)?.let { return it }
    if (!runCatching { Platform.current.isOnline() }.getOrDefault(true)) return null
    val url = "https://api.introdb.app/segments?imdb_id=$metaId&season=$season&episode=$episode"
    val body = runCatching { Platform.current.fetchText(url, timeoutMs = 5_000) }.getOrNull() ?: return null
    val parsed = parseEpisodeSegments(body) ?: return null
    store?.putString(key, serializeSegments(parsed))
    return parsed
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
        introOf(chapters, durationMs) ?: externalIntro?.takeIf { durationMs <= 0L || it.last < durationMs }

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
