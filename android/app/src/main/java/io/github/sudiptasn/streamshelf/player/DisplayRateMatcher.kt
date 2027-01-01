package io.github.sudiptasn.streamshelf.player

import android.os.Build
import android.view.Display
import androidx.activity.ComponentActivity
import kotlin.math.abs

/** Physical display mode descriptor (pure data so mode-selection logic is unit-testable). */
internal data class DisplayModeInfo(
    val id: Int,
    val width: Int,
    val height: Int,
    val hz: Float,
)

private const val EXACT_TOLERANCE_HZ = 0.15f
private const val MULTIPLE_TOLERANCE_HZ = 0.30f
private const val MAX_MULTIPLE = 5

/**
 * Picks the best same-resolution display mode for [videoFps], or `null` if [current] already
 * matches an exact or clean integer multiple (avoiding unnecessary black-screen mode switches).
 */
internal fun chooseBestDisplayMode(
    videoFps: Float,
    current: DisplayModeInfo,
    modes: List<DisplayModeInfo>,
): DisplayModeInfo? {
    if (videoFps <= 1f || modes.isEmpty()) return null
    if (nearestMultipleError(current.hz, videoFps) <= EXACT_TOLERANCE_HZ) return null

    val sameSize = modes.filter { it.width == current.width && it.height == current.height && it.hz > 1f }
    var best: DisplayModeInfo? = null
    var bestMultiple = Int.MAX_VALUE
    var bestError = Float.MAX_VALUE

    for (mode in sameSize) {
        for (k in 1..MAX_MULTIPLE) {
            val err = abs(mode.hz - videoFps * k)
            val limit = if (k == 1) EXACT_TOLERANCE_HZ else MULTIPLE_TOLERANCE_HZ
            if (err > limit) continue
            val better = when {
                best == null -> true
                k == 1 && bestMultiple > 1 -> true
                k > 1 && bestMultiple == 1 -> false
                err + 0.01f < bestError -> true
                abs(err - bestError) <= 0.01f && k < bestMultiple -> true
                else -> false
            }
            if (better) {
                best = mode
                bestMultiple = k
                bestError = err
            }
        }
    }
    return best?.takeIf { it.id != current.id }
}

private fun nearestMultipleError(hz: Float, fps: Float): Float {
    var minErr = Float.MAX_VALUE
    for (k in 1..MAX_MULTIPLE) {
        val err = abs(hz - fps * k)
        if (err < minErr) minErr = err
    }
    return minErr
}

/**
 * Optionally matches the window's preferred display refresh rate to the playing video's frame rate
 * (exact or integer multiple, same physical resolution) and restores the default mode when stopped.
 */
internal class DisplayRateMatcher(
    private val activity: ComponentActivity,
    private val enabled: () -> Boolean,
    private val rateOf: (String) -> Float? = { null },
    private val keepRate: (String, Float) -> Unit = { _, _ -> },
) {
    private var lastFps: Float = 0f
    private var currentMetaId: String? = null

    fun begin(metaId: String?) {
        currentMetaId = metaId?.takeIf { it.isNotBlank() }
        lastFps = 0f
        if (!enabled()) return
        val remembered = currentMetaId?.let(rateOf) ?: return
        if (remembered > 1f) {
            lastFps = remembered
            apply(remembered)
        }
    }

    fun onVideoFrameRate(fps: Float) {
        if (fps <= 1f) return
        lastFps = fps
        currentMetaId?.let { keepRate(it, fps) }
        if (enabled()) apply(fps)
    }

    fun reapply() {
        if (enabled() && lastFps > 1f) apply(lastFps) else restore()
    }

    fun restore() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val window = activity.window ?: return
        if (window.attributes.preferredDisplayModeId != 0) {
            window.attributes = window.attributes.apply { preferredDisplayModeId = 0 }
        }
    }

    private fun apply(fps: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val display: Display = activity.display ?: return
        val current = display.mode.toInfo()
        val target = chooseBestDisplayMode(fps, current, display.supportedModes.map { it.toInfo() })
        val window = activity.window ?: return
        val desiredId = target?.id ?: 0
        if (desiredId != 0 && window.attributes.preferredDisplayModeId != desiredId) {
            window.attributes = window.attributes.apply { preferredDisplayModeId = desiredId }
        }
    }

    private fun Display.Mode.toInfo() = DisplayModeInfo(
        id = modeId,
        width = physicalWidth,
        height = physicalHeight,
        hz = refreshRate,
    )
}
