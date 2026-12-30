package io.github.sudiptasn.streamshelf.ui.common

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.lazy.LazyListDefaults
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridDefaults
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.size.Precision
import io.github.sudiptasn.streamshelf.platform.Platform

/** Vertical lists/grids keep 0.85 screens ahead and 0.4 behind warm without flooding the host queue. */
@OptIn(ExperimentalFoundationApi::class)
private val VerticalAhead = LazyLayoutCacheWindow(aheadFraction = 0.85f, behindFraction = 0.4f)

/** Horizontal carousels keep peeking cards right off the edge ready before the user swipes. */
@OptIn(ExperimentalFoundationApi::class)
private val RowAhead = LazyLayoutCacheWindow(aheadFraction = 0.7f, behindFraction = 0.3f)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun picturesAheadList(state: LazyListState): LazyLayoutCacheWindow =
    if (Platform.current.picturesAhead) VerticalAhead else LazyListDefaults.cacheWindow(state)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun picturesAheadRow(state: LazyListState): LazyLayoutCacheWindow =
    if (Platform.current.picturesAhead) RowAhead else LazyListDefaults.cacheWindow(state)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun picturesAheadGrid(state: LazyGridState): LazyLayoutCacheWindow =
    if (Platform.current.picturesAhead) VerticalAhead else LazyGridDefaults.cacheWindow(state)

private val MetahubBgTierRegex = Regex("""/background/(medium|large)/(?=[^/]+/img$)""", RegexOption.IGNORE_CASE)
private val TmdbBgTierRegex = Regex("""/t/p/(original|w1280|w780)/(?=[^/]+\.(?:jpg|jpeg|png|webp)$)""", RegexOption.IGNORE_CASE)

/** Tiny backdrop URL (~1/20th the bytes) used for touch-hold pre-warming before navigation finishes. */
internal fun smallBackdropOf(source: String): String? = when {
    MetahubBgTierRegex.containsMatchIn(source) -> source.replace(MetahubBgTierRegex, "/background/small/")
    TmdbBgTierRegex.containsMatchIn(source) -> source.replace(TmdbBgTierRegex, "/t/p/w300/")
    else -> null
}

/** Longer than a quick scroll flick stays stationary on a card. */
private const val HOLD_PREFETCH_MS = 40L

/**
 * Starts warming a title's poster thumbnail and tiny backdrop as soon as a finger rests on the
 * card for 40 ms — longer than a scroll flick, shorter than a tap release.
 */
@Composable
fun Modifier.expectPictures(poster: String?, background: String?): Modifier {
    val context = LocalPlatformContext.current
    return pointerInput(poster, background) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var lifted = false
            withTimeoutOrNull(HOLD_PREFETCH_MS) {
                waitForUpOrCancellation()
                lifted = true
            }
            if (!lifted) {
                val loader = runCatching { SingletonImageLoader.get(context) }.getOrNull() ?: return@awaitEachGesture
                posterThumbUrl(poster)?.takeIf { it.startsWith("http") }?.let { url ->
                    loader.enqueue(
                        ImageRequest.Builder(context)
                            .data(url)
                            .precision(Precision.INEXACT)
                            .build(),
                    )
                }
                background?.let(::smallBackdropOf)?.let { small ->
                    loader.enqueue(
                        ImageRequest.Builder(context)
                            .data(small)
                            .precision(Precision.INEXACT)
                            .build(),
                    )
                }
            }
        }
    }
}
