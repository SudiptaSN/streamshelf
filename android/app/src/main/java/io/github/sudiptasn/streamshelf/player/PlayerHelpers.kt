package io.github.sudiptasn.streamshelf.player

internal const val MIN_AUDIO_DELAY_MS = -1_000L
internal const val MAX_AUDIO_DELAY_MS = 1_000L

/** Clamps user audio sync offset to [-1000ms, +1000ms]. */
internal fun clampAudioDelayMs(ms: Long): Long = ms.coerceIn(MIN_AUDIO_DELAY_MS, MAX_AUDIO_DELAY_MS)

/**
 * Scales ExoPlayer's target buffer size to device RAM & heap limit so 6–12 GB phones effortlessly
 * buffer high-bitrate 4K/local files without risking OOM on low-memory hardware.
 */
internal fun computeTargetBufferBytes(maxHeapBytes: Long, totalRamBytes: Long): Int {
    val mib = 1024L * 1024L
    val gib = 1024L * mib
    val raw = when {
        totalRamBytes >= 6L * gib && maxHeapBytes >= 256L * mib -> minOf(maxHeapBytes / 3L, 96L * mib)
        totalRamBytes >= 4L * gib -> minOf(maxHeapBytes / 3L, 64L * mib)
        else -> minOf(maxHeapBytes / 4L, 32L * mib)
    }
    return raw.coerceAtLeast(16L * mib).toInt()
}

internal data class SubtitleCandidate(
    val id: String?,
    val url: String?,
    val language: String?,
)

/**
 * Finds the next usable subtitle track in the same language as a failed subtitle URL.
 * Checks [loaded] first (instant switch) before falling back to [late] (reopens once).
 * Returns `(isLate, candidate)` or `null` when no alternative exists.
 */
internal fun pickFallbackSubtitle(
    failedUrl: String,
    failedLanguage: String?,
    loaded: List<SubtitleCandidate>,
    late: List<SubtitleCandidate>,
    alreadyFailed: Set<String>,
): Pair<Boolean, SubtitleCandidate>? {
    val targetLang = failedLanguage?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && it != "und" } ?: return null
    fun usable(candidate: SubtitleCandidate): Boolean {
        val lang = candidate.language?.trim()?.lowercase()
        if (lang != targetLang) return false
        val url = candidate.url
        return url == null || (url != failedUrl && url !in alreadyFailed)
    }
    loaded.firstOrNull(::usable)?.let { return false to it }
    late.firstOrNull(::usable)?.let { return true to it }
    return null
}
