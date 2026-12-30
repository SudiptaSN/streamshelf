package io.github.sudiptasn.streamshelf.ui.common

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.decode.DataSource
import coil3.disk.DiskCache
import coil3.intercept.Interceptor
import coil3.memory.MemoryCache
import coil3.request.ImageResult
import coil3.request.SuccessResult
import coil3.request.crossfade
import coil3.size.pxOrElse
import io.github.sudiptasn.streamshelf.platform.Platform
import okio.Path.Companion.toPath

/**
 * Only a picture that had to be fetched fades in. One that is on the device is there in a moment, and
 * fading it in from an empty place at every visit looks like blinking. (Coil fades all but those it has in memory.)
 */
private object NoFadeFromDisk : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val result = chain.proceed()
        return if (result is SuccessResult && result.dataSource == DataSource.DISK) result.copy(dataSource = DataSource.MEMORY_CACHE) else result
    }
}

private val TmdbSizedRegex = Regex("""/t/p/(original|w\d+)(/[^/]+\.(?:jpg|jpeg|png|webp))$""", RegexOption.IGNORE_CASE)
private val MetahubEpSizedRegex = Regex("""(episodes\.metahub\.space/.*?/)(w\d+)(\.jpg)$""", RegexOption.IGNORE_CASE)
private val MetahubPosterRegex = Regex("""(metahub\.space/poster/)(large|medium)(/[^/]+/img)$""", RegexOption.IGNORE_CASE)
private val MetahubBgRegex = Regex("""(metahub\.space/background/)(large|medium)(/[^/]+/img)$""", RegexOption.IGNORE_CASE)
private val PosterWidths = listOf(185, 342, 500, 780, 1280)
private val LandscapeWidths = listOf(300, 500, 780, 1280)

/**
 * Picks the smallest CDN size that covers 90% of the actual rendered pixel dimensions.
 * Handles TMDB posters (`w342` tier!), TMDB/Metahub episode stills, and Metahub posters/backdrops.
 * Returns `null` when the URL already fits or isn't from a known multi-size CDN.
 */
internal fun fittedAddress(address: String, widthPx: Int, heightPx: Int): String? {
    if (widthPx <= 0 || heightPx <= 0) return null
    val isLandscape = heightPx < widthPx
    val effectiveWidth = if (isLandscape) maxOf(widthPx, heightPx * 16 / 9) else widthPx

    TmdbSizedRegex.find(address)?.let { m ->
        val currentToken = m.groupValues[1]
        val currentWidth = currentToken.drop(1).toIntOrNull() ?: Int.MAX_VALUE
        val ladder = if (isLandscape) LandscapeWidths else PosterWidths
        val chosen = ladder.firstOrNull { it * 10 >= effectiveWidth * 9 } ?: return null
        return if (chosen < currentWidth) address.replaceFirst("/t/p/$currentToken", "/t/p/w$chosen") else null
    }
    MetahubEpSizedRegex.find(address)?.let { m ->
        val currentToken = m.groupValues[2]
        val currentWidth = currentToken.drop(1).toIntOrNull() ?: Int.MAX_VALUE
        val chosen = LandscapeWidths.firstOrNull { it * 10 >= effectiveWidth * 9 } ?: return null
        return if (chosen < currentWidth) address.replaceRange(m.range, "${m.groupValues[1]}w$chosen${m.groupValues[3]}") else null
    }
    MetahubPosterRegex.find(address)?.let { m ->
        val currentTier = m.groupValues[2].lowercase()
        val chosen = when {
            effectiveWidth <= 420 -> "small"
            effectiveWidth <= 760 -> "medium"
            else -> return null
        }
        val rank = { t: String -> when (t) { "small" -> 1; "medium" -> 2; else -> 3 } }
        return if (rank(chosen) < rank(currentTier)) address.replaceRange(m.range, "${m.groupValues[1]}$chosen${m.groupValues[3]}") else null
    }
    MetahubBgRegex.find(address)?.let { m ->
        val currentTier = m.groupValues[2].lowercase()
        val chosen = when {
            effectiveWidth <= 480 -> "small"
            effectiveWidth <= 920 -> "medium"
            else -> return null
        }
        val rank = { t: String -> when (t) { "small" -> 1; "medium" -> 2; else -> 3 } }
        return if (rank(chosen) < rank(currentTier)) address.replaceRange(m.range, "${m.groupValues[1]}$chosen${m.groupValues[3]}") else null
    }
    return null
}

/**
 * Downsizes CDN URLs to match Coil's measured layout size at fetch time, automatically falling back
 * to the original URL if the resized variant is missing.
 */
private object Fitted : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val address = request.data as? String
        if (address == null || request.memoryCacheKey != null || (!address.startsWith("http://") && !address.startsWith("https://"))) {
            return chain.proceed()
        }
        val w = chain.size.width.pxOrElse { 0 }
        val h = chain.size.height.pxOrElse { 0 }
        val resized = fittedAddress(address, w, h) ?: return chain.proceed()
        val attempt = chain.withRequest(request.newBuilder().data(resized).build()).proceed()
        return if (attempt is SuccessResult) attempt else chain.proceed()
    }
}

/**
 * The app's one loader of pictures, with its cache on disk. It must be named before the first
 * picture is asked for, or Coil makes one of its own and later refuses this one: on Android the
 * player or the media controls can be the first (the system brings them back without the app's
 * main page), so the process names it when it starts.
 */
fun pictureLoader(context: PlatformContext): ImageLoader =
    ImageLoader.Builder(context)
        .crossfade(80)
        // Use a generous 160 MB RAM cache on >5 GB phones (otherwise 30% of heap class).
        .memoryCache {
            val fixed = Platform.current.pictureMemory
            MemoryCache.Builder().apply {
                if (fixed != null) maxSizeBytes(fixed) else maxSizePercent(context, 0.30)
            }.build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(Platform.current.imageCacheDir.toPath().resolve("posters"))
                .maxSizeBytes(512L * 1024 * 1024)
                .build()
        }
        .components {
            add(NoFadeFromDisk)
            add(Fitted)
            Platform.current.setUpPictures(this)
        }
        .build()
