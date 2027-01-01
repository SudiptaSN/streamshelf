package io.github.sudiptasn.streamshelf.player

import io.github.sudiptasn.streamshelf.platform.KeyValueStore

/** Subtitle text size, as a factor of Media3's default size (kept for legacy migration & TV/iOS). */
enum class SubtitleSize(val label: String, val scale: Float, val spoken: String, val defaultSp: Int) {
    S("S", 0.75f, "small", 15),
    M("M", 1f, "medium", 20),
    L("L", 1.3f, "large", 26),
    XL("XL", 1.65f, "extra large", 33);

    companion object {
        fun nearest(sp: Int): SubtitleSize = entries.minByOrNull { kotlin.math.abs(it.defaultSp - sp) } ?: M
    }
}

/** Subtitle text color presets matching Stremio Android. */
enum class SubtitleColor(val label: String, val argb: Long) {
    WHITE("White", 0xFFFFFFFF),
    YELLOW("Yellow", 0xFFFFE566),
    CYAN("Cyan", 0xFF7CE8FF),
    GREEN("Green", 0xFF8CFF9E),
}

/** Subtitle backdrop style presets. */
enum class SubtitleBgStyle(val label: String) {
    OUTLINE("Outline"),
    SHADOW_BOX("Box"),
    SOLID_BOX("Solid"),
}

/**
 * How subtitles are drawn. [background] is kept for TV/iOS compatibility and mirrors
 * `bgStyle != SubtitleBgStyle.OUTLINE`.
 */
data class SubtitleStyle(
    val size: SubtitleSize = SubtitleSize.M,
    val background: Boolean = false,
    val color: SubtitleColor = SubtitleColor.WHITE,
    val bgStyle: SubtitleBgStyle = if (background) SubtitleBgStyle.SHADOW_BOX else SubtitleBgStyle.OUTLINE,
    val bold: Boolean = false,
    val bottomOffsetPct: Int = 5,
    val fontSizeSp: Int = size.defaultSp,
) {
    companion object {
        const val MIN_FONT_SP = 1
        const val MAX_FONT_SP = 40
        const val DEFAULT_FONT_SP = 20
    }
}

/** What the player remembers between videos (the app's private preferences; nothing secret). */
class PlayerPrefs(private val prefs: KeyValueStore) {

    var subtitleStyle: SubtitleStyle
        get() {
            val bgFallback = prefs.getBoolean(KEY_BACKGROUND, false)
            val bgStyle = SubtitleBgStyle.entries.firstOrNull { it.name == prefs.getString(KEY_BG_STYLE) }
                ?: if (bgFallback) SubtitleBgStyle.SHADOW_BOX else SubtitleBgStyle.OUTLINE
            val legacySize = SubtitleSize.entries.firstOrNull { it.name == prefs.getString(KEY_SIZE) } ?: SubtitleSize.M
            val fontSizeSp = (prefs.getString(KEY_FONT_SIZE_SP)?.toIntOrNull() ?: legacySize.defaultSp)
                .coerceIn(SubtitleStyle.MIN_FONT_SP, SubtitleStyle.MAX_FONT_SP)
            return SubtitleStyle(
                size = SubtitleSize.nearest(fontSizeSp),
                background = bgStyle != SubtitleBgStyle.OUTLINE,
                color = SubtitleColor.entries.firstOrNull { it.name == prefs.getString(KEY_COLOR) } ?: SubtitleColor.WHITE,
                bgStyle = bgStyle,
                bold = prefs.getBoolean(KEY_BOLD, false),
                bottomOffsetPct = (prefs.getString(KEY_OFFSET)?.toIntOrNull() ?: 5).coerceIn(0, 25),
                fontSizeSp = fontSizeSp,
            )
        }
        set(value) {
            val effectiveBg = if (value.background && value.bgStyle == SubtitleBgStyle.OUTLINE) {
                SubtitleBgStyle.SHADOW_BOX
            } else {
                value.bgStyle
            }
            val clampedSp = value.fontSizeSp.coerceIn(SubtitleStyle.MIN_FONT_SP, SubtitleStyle.MAX_FONT_SP)
            prefs.putString(KEY_FONT_SIZE_SP, clampedSp.toString())
            prefs.putString(KEY_SIZE, SubtitleSize.nearest(clampedSp).name)
            prefs.putBoolean(KEY_BACKGROUND, effectiveBg != SubtitleBgStyle.OUTLINE)
            prefs.putString(KEY_BG_STYLE, effectiveBg.name)
            prefs.putString(KEY_COLOR, value.color.name)
            prefs.putBoolean(KEY_BOLD, value.bold)
            prefs.putString(KEY_OFFSET, value.bottomOffsetPct.coerceIn(0, 25).toString())
        }

    /**
     * When true (default), every new video starts with subtitles OFF while keeping ALL built-in
     * and addon subtitle tracks enabled and selectable in the CC menu. Picking a subtitle inside
     * a video only applies to that playback session instead of overwriting this default.
     */
    var subtitlesOffByDefault: Boolean
        get() = prefs.getBoolean(KEY_SUBS_OFF_DEFAULT, true)
        set(value) {
            prefs.putBoolean(KEY_SUBS_OFF_DEFAULT, value)
        }

    /**
     * The subtitle choice made last in the player's subtitle menu:
     * `""` (default) = subtitles off (picker stays fully enabled), else language code ("en", "bn", ...).
     */
    var subtitleLanguage: String?
        get() = prefs.getString(KEY_LANGUAGE) ?: ""
        set(value) {
            prefs.putString(KEY_LANGUAGE, value)
        }

    /** Settings: when an episode ends, the next one starts by itself. */
    var autoplayNext: Boolean
        get() = prefs.getBoolean(KEY_AUTOPLAY, true)
        set(value) {
            prefs.putBoolean(KEY_AUTOPLAY, value)
        }

    /** Prefer FFmpeg software decoders over hardware MediaCodec (useful for problematic 10-bit/HDR streams). */
    var preferSoftwareDecoder: Boolean
        get() = prefs.getBoolean(KEY_SW_DECODER, false)
        set(value) {
            prefs.putBoolean(KEY_SW_DECODER, value)
        }

    /** Remembered resize mode ordinal (`0` = Fit, `1` = Fill/Crop, `2` = Stretch). */
    var resizeModeOrdinal: Int
        get() = (prefs.getString(KEY_RESIZE)?.toIntOrNull() ?: 0).coerceIn(0, 2)
        set(value) {
            prefs.putString(KEY_RESIZE, value.coerceIn(0, 2).toString())
        }

    /** Show an animated equalizer/wave visualizer when the player checks local files & fallback sources. */
    var showSourceVisualizer: Boolean
        get() = prefs.getBoolean(KEY_SOURCE_VISUALIZER, true)
        set(value) {
            prefs.putBoolean(KEY_SOURCE_VISUALIZER, value)
        }

    /** Preferred audio language ISO-639 code (`""` = device default). */
    var preferredAudioLanguage: String
        get() = prefs.getString(KEY_AUDIO_LANG).orEmpty()
        set(value) {
            prefs.putString(KEY_AUDIO_LANG, value)
        }

    /** Rewind / fast-forward step in seconds (`5`, `10`, `15`, `20`, `30`, or custom `1..120`). */
    var seekStepSecs: Int
        get() = (prefs.getString(KEY_SEEK_STEP)?.toIntOrNull() ?: 10).coerceIn(1, 120)
        set(value) {
            prefs.putString(KEY_SEEK_STEP, value.coerceIn(1, 120).toString())
        }

    /** Default playback speed applied when opening a video. */
    var defaultSpeed: Float
        get() = (prefs.getString(KEY_DEFAULT_SPEED)?.toFloatOrNull() ?: 1f).coerceIn(0.5f, 2f)
        set(value) {
            prefs.putString(KEY_DEFAULT_SPEED, value.coerceIn(0.5f, 2f).toString())
        }

    /** Hardware-tunneled playback for 4K/HDR smoothness on supported devices (off by default). */
    var tunnelingEnabled: Boolean
        get() = prefs.getBoolean(KEY_TUNNELING, false)
        set(value) {
            prefs.putBoolean(KEY_TUNNELING, value)
        }

    /** Match display refresh rate to the playing video's frame rate (API 30+; off by default). */
    var matchFrameRate: Boolean
        get() = prefs.getBoolean(KEY_MATCH_FRAME_RATE, false)
        set(value) {
            prefs.putBoolean(KEY_MATCH_FRAME_RATE, value)
        }

    /** Always hand playback off to an external player when one is available. */
    var alwaysExternalPlayer: Boolean
        get() = prefs.getBoolean(KEY_ALWAYS_EXTERNAL, false)
        set(value) {
            prefs.putBoolean(KEY_ALWAYS_EXTERNAL, value)
        }

    /** Decode surround audio into PCM inside the app instead of passing bitstreams to TV/AVR. */
    var decodeSound: Boolean
        get() = prefs.getBoolean(KEY_DECODE_SOUND, false)
        set(value) {
            prefs.putBoolean(KEY_DECODE_SOUND, value)
        }

    /** Remembered display frame rate for [metaId], or `null` if unknown. */
    fun rateOf(metaId: String): Float? = rates().firstOrNull { it.first == metaId }?.second

    /** Remembers [fps] for [metaId] so display rate switching starts before the first frame. */
    fun keepRate(metaId: String, fps: Float) {
        if (metaId.isBlank() || fps <= 1f || rateOf(metaId) == fps) return
        val kept = rates().filterNot { it.first == metaId }.takeLast(RATES_KEPT - 1) + (metaId to fps)
        prefs.putString(KEY_RATES, kept.joinToString("\n") { (id, rate) -> "$id\t$rate" })
    }

    private fun rates(): List<Pair<String, Float>> =
        prefs.getString(KEY_RATES)?.lineSequence()?.mapNotNull { line ->
            val tab = line.indexOf('\t')
            if (tab <= 0) null else line.substring(0, tab) to (line.substring(tab + 1).toFloatOrNull() ?: return@mapNotNull null)
        }?.toList().orEmpty()

    companion object {
        val SEEK_STEP_CHOICES = listOf(5, 10, 15, 20, 30)
        val SPEED_CHOICES = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
        val LANGUAGE_CHOICES = listOf(
            "" to "Device default",
            "en" to "English",
            "hi" to "Hindi",
            "bn" to "Bengali",
            "es" to "Spanish",
            "fr" to "French",
            "de" to "German",
            "ja" to "Japanese",
            "ko" to "Korean",
            "pt" to "Portuguese",
            "it" to "Italian",
            "ru" to "Russian",
            "ar" to "Arabic",
        )

        private const val KEY_AUTOPLAY = "autoplay_next"
        private const val KEY_SIZE = "subtitle_size"
        private const val KEY_FONT_SIZE_SP = "subtitle_font_size_sp"
        private const val KEY_BACKGROUND = "subtitle_background"
        private const val KEY_BG_STYLE = "subtitle_bg_style"
        private const val KEY_COLOR = "subtitle_color"
        private const val KEY_BOLD = "subtitle_bold"
        private const val KEY_OFFSET = "subtitle_offset_pct"
        private const val KEY_SUBS_OFF_DEFAULT = "subtitles_off_by_default"
        private const val KEY_LANGUAGE = "subtitle_language"
        private const val KEY_SW_DECODER = "prefer_software_decoder"
        private const val KEY_RESIZE = "resize_mode_ordinal"
        private const val KEY_SOURCE_VISUALIZER = "show_source_visualizer"
        private const val KEY_AUDIO_LANG = "preferred_audio_language"
        private const val KEY_SEEK_STEP = "seek_step_secs"
        private const val KEY_DEFAULT_SPEED = "default_speed"
        private const val KEY_TUNNELING = "tunneling_enabled"
        private const val KEY_MATCH_FRAME_RATE = "match_frame_rate"
        private const val KEY_ALWAYS_EXTERNAL = "always_external_player"
        private const val KEY_DECODE_SOUND = "decode_sound"
        private const val KEY_RATES = "rates"
        private const val RATES_KEPT = 200
    }
}
