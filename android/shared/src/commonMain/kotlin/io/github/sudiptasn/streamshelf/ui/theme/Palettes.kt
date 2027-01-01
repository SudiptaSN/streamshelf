package io.github.sudiptasn.streamshelf.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import io.github.sudiptasn.streamshelf.platform.KeyValueStore
import io.github.sudiptasn.streamshelf.platform.Platform

/** Light / Dark / System appearance preference for phone/tablet UI. */
enum class AppearanceMode(val id: String, val label: String) {
    DARK("dark", "Dark"),
    LIGHT("light", "Light"),
    SYSTEM("system", "System"),
    ;

    companion object {
        fun fromId(id: String?): AppearanceMode = entries.firstOrNull { it.id == id } ?: DARK
    }
}

/** Complete color token set for a single mode (Dark or Light) of a palette. */
data class SchemeTokens(
    val isLight: Boolean,
    val ink: Color,
    val night: Color,
    val slate: Color,
    val slateHigh: Color,
    val surfaceHighest: Color,
    val line: Color,
    val outline: Color,
    val outlineVariant: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryDeep: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryContainer: Color,
    val mint: Color,
    val onMint: Color,
    val rose: Color,
    val onRose: Color,
    val roseContainer: Color,
    val text: Color,
    val textDim: Color,
    val textFaint: Color,
    val glassTop: Color,
    val glassBottom: Color,
    val glassDockTop: Color,
    val glassDockBottom: Color,
    val glassRimTop: Color,
    val glassRimBottom: Color,
    val cardTop: Color,
    val cardBottom: Color,
    val cardRimTop: Color,
    val cardRimBottom: Color,
    val glowTop: Color,
    val glowBottom: Color,
    val railSurface: Color,
    val sheetSurface: Color,
    val dialogSurface: Color,
    val insetSurface: Color,
    val trackBg: Color,
    val badgeBg: Color,
    val otherStorage: Color,
    val scrim: Color,
)

/**
 * Forces all near-black backgrounds/surfaces/cards/bars to pure `#000000` OLED black
 * when **True black (AMOLED)** is enabled in Dark mode, preserving crisp tinted rims.
 */
fun SchemeTokens.withAmoledBlack(): SchemeTokens {
    if (isLight) return this
    return copy(
        ink = Color(0xFF000000),
        night = Color(0xFF000000),
        slate = Color(0xFF070709),
        slateHigh = Color(0xFF101015),
        surfaceHighest = Color(0xFF17171E),
        line = Color(0x28FFFFFF),
        glassTop = Color(0xE8000000),
        glassBottom = Color(0xF5000000),
        glassDockTop = Color(0xEB040407),
        glassDockBottom = Color(0xF5000000),
        glassRimTop = primary.copy(alpha = 0.38f),
        glassRimBottom = Color(0x24FFFFFF),
        cardTop = Color(0xFF000000),
        cardBottom = Color(0xFF000000),
        cardRimTop = primary.copy(alpha = 0.28f),
        cardRimBottom = Color(0x1EFFFFFF),
        glowTop = Color.Transparent,
        glowBottom = Color.Transparent,
        railSurface = Color(0xF5000000),
        sheetSurface = Color(0xF7040406),
        dialogSurface = Color(0xFA060609),
        insetSurface = Color(0xFF000000),
        badgeBg = Color(0xE6000000),
        scrim = Color(0xD8000000),
    )
}

private fun darkTokens(
    ink: Long,
    night: Long,
    slate: Long,
    slateHigh: Long,
    primary: Long,
    onPrimary: Long,
    primaryDeep: Long,
    secondary: Long,
    mint: Long,
    rose: Long,
    text: Long,
    textDim: Long,
    textFaint: Long,
    glowTop: Long,
    glowBottom: Long,
): SchemeTokens {
    val pri = Color(primary)
    val n = Color(night)
    val sl = Color(slate)
    return SchemeTokens(
        isLight = false,
        ink = Color(ink),
        night = n,
        slate = sl,
        slateHigh = Color(slateHigh),
        surfaceHighest = Color(slateHigh).copy(alpha = 0.92f).let {
            Color(
                red = (it.red + 0.04f).coerceAtMost(1f),
                green = (it.green + 0.04f).coerceAtMost(1f),
                blue = (it.blue + 0.05f).coerceAtMost(1f),
                alpha = 1f,
            )
        },
        line = Color(0x21E8EEF8),
        outline = Color(0x56A0B0CF),
        outlineVariant = Color(0x36A0B0CF),
        primary = pri,
        onPrimary = Color(onPrimary),
        primaryDeep = Color(primaryDeep),
        secondary = Color(secondary),
        onSecondary = Color(onPrimary),
        secondaryContainer = Color(slateHigh),
        mint = Color(mint),
        onMint = Color(0xFF032116),
        rose = Color(rose),
        onRose = Color(0xFF280510),
        roseContainer = Color(0xFF3A1422),
        text = Color(text),
        textDim = Color(textDim),
        textFaint = Color(textFaint),
        glassTop = Color(slateHigh).copy(alpha = 0.72f),
        glassBottom = n.copy(alpha = 0.68f),
        glassDockTop = sl.copy(alpha = 0.88f),
        glassDockBottom = Color(ink).copy(alpha = 0.90f),
        glassRimTop = pri.copy(alpha = 0.34f),
        glassRimBottom = Color(0x16FFFFFF),
        cardTop = sl.copy(alpha = 0.86f),
        cardBottom = n.copy(alpha = 0.82f),
        cardRimTop = pri.copy(alpha = 0.24f),
        cardRimBottom = Color(0x12FFFFFF),
        glowTop = Color(glowTop),
        glowBottom = Color(glowBottom),
        railSurface = n.copy(alpha = 0.88f),
        sheetSurface = n.copy(alpha = 0.96f),
        dialogSurface = sl.copy(alpha = 0.97f),
        insetSurface = Color(ink).copy(alpha = 0.64f),
        trackBg = Color(0x2BFFFFFF),
        badgeBg = Color(ink).copy(alpha = 0.84f),
        otherStorage = Color(textFaint).copy(alpha = 0.72f),
        scrim = Color(0xCC020308),
    )
}

private fun lightTokens(
    ink: Long,
    night: Long,
    slate: Long,
    slateHigh: Long,
    primary: Long,
    onPrimary: Long,
    primaryDeep: Long,
    secondary: Long,
    mint: Long,
    rose: Long,
    text: Long,
    textDim: Long,
    textFaint: Long,
    glowTop: Long,
    glowBottom: Long,
): SchemeTokens {
    val pri = Color(primary)
    val inkC = Color(ink)
    val n = Color(night)
    val sl = Color(slate)
    return SchemeTokens(
        isLight = true,
        ink = inkC,
        night = n,
        slate = sl,
        slateHigh = Color(slateHigh),
        surfaceHighest = Color(slateHigh),
        line = Color(0x1C0D1A2E),
        outline = Color(0x4D3A4E6E),
        outlineVariant = Color(0x283A4E6E),
        primary = pri,
        onPrimary = Color(onPrimary),
        primaryDeep = Color(primaryDeep),
        secondary = Color(secondary),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(slateHigh),
        mint = Color(mint),
        onMint = Color(0xFFFFFFFF),
        rose = Color(rose),
        onRose = Color(0xFFFFFFFF),
        roseContainer = Color(0xFFFBE2E8),
        text = Color(text),
        textDim = Color(textDim),
        textFaint = Color(textFaint),
        glassTop = n.copy(alpha = 0.86f),
        glassBottom = sl.copy(alpha = 0.78f),
        glassDockTop = n.copy(alpha = 0.90f),
        glassDockBottom = n.copy(alpha = 0.84f),
        glassRimTop = pri.copy(alpha = 0.28f),
        glassRimBottom = Color(0x240D1A2E),
        cardTop = n.copy(alpha = 0.94f),
        cardBottom = sl.copy(alpha = 0.65f),
        cardRimTop = pri.copy(alpha = 0.18f),
        cardRimBottom = Color(0x140D1A2E),
        glowTop = Color(glowTop),
        glowBottom = Color(glowBottom),
        railSurface = n.copy(alpha = 0.92f),
        sheetSurface = n.copy(alpha = 0.98f),
        dialogSurface = n.copy(alpha = 0.99f),
        insetSurface = sl.copy(alpha = 0.85f),
        trackBg = Color(0x220D1A2E),
        badgeBg = Color(0xF0FFFFFF),
        otherStorage = Color(textFaint).copy(alpha = 0.65f),
        scrim = Color(0x660A1020),
    )
}

/**
 * 8 curated palettes inspired by **Spicetify StarryNight** and **Noctalia** official/community
 * palettes. Every single palette ships verified high-contrast Dark and Light variants.
 */
enum class ThemePalette(
    val id: String,
    val label: String,
    val source: String,
    val dark: SchemeTokens,
    val light: SchemeTokens,
) {
    STARRY_NIGHT(
        id = "starry_night",
        label = "Starry Night",
        source = "Spicetify StarryNight",
        dark = darkTokens(
            ink = 0xFF060D1A, night = 0xFF0B1528, slate = 0xFF112038, slateHigh = 0xFF1A2E4E,
            primary = 0xFF7CC4FA, onPrimary = 0xFF061426, primaryDeep = 0xFF193556,
            secondary = 0xFF82D4E8, mint = 0xFF6CE5B1, rose = 0xFFFF7B93,
            text = 0xFFF0F5FF, textDim = 0xFFB4C6E2, textFaint = 0xFF8299BC,
            glowTop = 0x451A3B6B, glowBottom = 0x33163059,
        ),
        light = lightTokens(
            ink = 0xFFF4F8FF, night = 0xFFFFFFFF, slate = 0xFFE9F0FC, slateHigh = 0xFFDCE6F8,
            primary = 0xFF1E53A6, onPrimary = 0xFFFFFFFF, primaryDeep = 0xFFD5E4FB,
            secondary = 0xFF127A94, mint = 0xFF0E7A56, rose = 0xFFC42B4B,
            text = 0xFF0D1A2E, textDim = 0xFF3A4E6E, textFaint = 0xFF4F6382,
            glowTop = 0x267CC4FA, glowBottom = 0x1F82D4E8,
        ),
    ),
    ROSEY_AMOLED(
        id = "rosey_amoled",
        label = "Rosey AMOLED",
        source = "Noctalia Community",
        dark = darkTokens(
            ink = 0xFF000000, night = 0xFF090508, slate = 0xFF160C12, slateHigh = 0xFF24141D,
            primary = 0xFFFF8CB3, onPrimary = 0xFF1C050E, primaryDeep = 0xFF3B1525,
            secondary = 0xFFFFB3CC, mint = 0xFF8CE5BE, rose = 0xFFFF99B8,
            text = 0xFFFFE6EF, textDim = 0xFFD9A8BA, textFaint = 0xFFAB7B8E,
            glowTop = 0x28FF8CB3, glowBottom = 0x1A5A1A36,
        ),
        light = lightTokens(
            ink = 0xFFFFF5FA, night = 0xFFFFFFFF, slate = 0xFFFAEAF1, slateHigh = 0xFFF2D8E4,
            primary = 0xFFB02256, onPrimary = 0xFFFFFFFF, primaryDeep = 0xFFFBD4E3,
            secondary = 0xFFA81F55, mint = 0xFF137552, rose = 0xFFC02255,
            text = 0xFF2C1822, textDim = 0xFF5B3949, textFaint = 0xFF6B4557,
            glowTop = 0x24FF8CB3, glowBottom = 0x1EFFB3CC,
        ),
    ),
    NOCTALIA_CLASSIC(
        id = "noctalia_classic",
        label = "Noctalia Classic",
        source = "Noctalia Official",
        dark = darkTokens(
            ink = 0xFF070722, night = 0xFF0E0E30, slate = 0xFF151542, slateHigh = 0xFF20205A,
            primary = 0xFFA9AEFE, onPrimary = 0xFF0E0E43, primaryDeep = 0xFF252766,
            secondary = 0xFF9BFECE, mint = 0xFF9BFECE, rose = 0xFFFF6E88,
            text = 0xFFF3EFF7, textDim = 0xFFB6B9E4, textFaint = 0xFF888DC4,
            glowTop = 0x3D393CA8, glowBottom = 0x2220594E,
        ),
        light = lightTokens(
            ink = 0xFFECEEFF, night = 0xFFFFFFFF, slate = 0xFFE1E4FC, slateHigh = 0xFFD2D7FA,
            primary = 0xFF434BD6, onPrimary = 0xFFFFFFFF, primaryDeep = 0xFFD6DAFC,
            secondary = 0xFF157A5C, mint = 0xFF117354, rose = 0xFFB81E3E,
            text = 0xFF0E0E43, textDim = 0xFF353875, textFaint = 0xFF4D518F,
            glowTop = 0x26A9AEFE, glowBottom = 0x1F9BFECE,
        ),
    ),
    TOKYO_NIGHT_STORM(
        id = "tokyo_night_storm",
        label = "Tokyo Night Storm",
        source = "Noctalia Community",
        dark = darkTokens(
            ink = 0xFF161926, night = 0xFF1C2031, slate = 0xFF24293E, slateHigh = 0xFF2E3550,
            primary = 0xFF7AA2F7, onPrimary = 0xFF12182B, primaryDeep = 0xFF24345C,
            secondary = 0xFFBB9AF7, mint = 0xFF73DACA, rose = 0xFFF7768E,
            text = 0xFFD3DCFF, textDim = 0xFFA4B0D6, textFaint = 0xFF939EC4,
            glowTop = 0x36365394, glowBottom = 0x26483675,
        ),
        light = lightTokens(
            ink = 0xFFF1F4FA, night = 0xFFFFFFFF, slate = 0xFFE3E8F4, slateHigh = 0xFFD4DCF0,
            primary = 0xFF2F56B0, onPrimary = 0xFFFFFFFF, primaryDeep = 0xFFD7E2FA,
            secondary = 0xFF6B3FA0, mint = 0xFF1B7366, rose = 0xFFB5223C,
            text = 0xFF1A2238, textDim = 0xFF3E4968, textFaint = 0xFF4C5775,
            glowTop = 0x227AA2F7, glowBottom = 0x1CBB9AF7,
        ),
    ),
    CATPPUCCIN_LAVENDER(
        id = "catppuccin_lavender",
        label = "Catppuccin Lavender",
        source = "Noctalia Community",
        dark = darkTokens(
            ink = 0xFF141421, night = 0xFF1B1B2B, slate = 0xFF252538, slateHigh = 0xFF313248,
            primary = 0xFFB4BEFE, onPrimary = 0xFF15162A, primaryDeep = 0xFF31355C,
            secondary = 0xFFF5C2E7, mint = 0xFFA6E3A1, rose = 0xFFF38BA8,
            text = 0xFFDCE2FA, textDim = 0xFFAEB6D6, textFaint = 0xFF959DBE,
            glowTop = 0x33404885, glowBottom = 0x24593757,
        ),
        light = lightTokens(
            ink = 0xFFF3F5FA, night = 0xFFFFFFFF, slate = 0xFFE6E9F2, slateHigh = 0xFFD8DCEA,
            primary = 0xFF3D4DCD, onPrimary = 0xFFFFFFFF, primaryDeep = 0xFFDAE0FC,
            secondary = 0xFFB0308A, mint = 0xFF237533, rose = 0xFFC4163D,
            text = 0xFF23263B, textDim = 0xFF494E6B, textFaint = 0xFF515775,
            glowTop = 0x24B4BEFE, glowBottom = 0x20F5C2E7,
        ),
    ),
    ROSE_PINE_MOON(
        id = "rose_pine_moon",
        label = "Rosé Pine Moon",
        source = "Noctalia Community",
        dark = darkTokens(
            ink = 0xFF1B192B, night = 0xFF232136, slate = 0xFF2D2A45, slateHigh = 0xFF393552,
            primary = 0xFFEA9A97, onPrimary = 0xFF241517, primaryDeep = 0xFF4B2B39,
            secondary = 0xFF9CCFD8, mint = 0xFF9CCFD8, rose = 0xFFEB6F92,
            text = 0xFFECEAFA, textDim = 0xFFB9B4D4, textFaint = 0xFFA29DC2,
            glowTop = 0x305C3649, glowBottom = 0x242A5463,
        ),
        light = lightTokens(
            ink = 0xFFFAF4EE, night = 0xFFFFFDF9, slate = 0xFFF2E9E1, slateHigh = 0xFFE6DAD0,
            primary = 0xFF9E3A3A, onPrimary = 0xFFFFFFFF, primaryDeep = 0xFFF6DCD9,
            secondary = 0xFF24667C, mint = 0xFF226877, rose = 0xFFA83A5E,
            text = 0xFF2B2645, textDim = 0xFF554F73, textFaint = 0xFF595278,
            glowTop = 0x24EA9A97, glowBottom = 0x1F9CCFD8,
        ),
    ),
    LILAC_AMOLED(
        id = "lilac_amoled",
        label = "Lilac AMOLED",
        source = "Noctalia Community",
        dark = darkTokens(
            ink = 0xFF000000, night = 0xFF08060D, slate = 0xFF130E1D, slateHigh = 0xFF201830,
            primary = 0xFFB58FFF, onPrimary = 0xFF120624, primaryDeep = 0xFF2B1C4A,
            secondary = 0xFFD8B4FF, mint = 0xFF7EE7C2, rose = 0xFFFF7BA3,
            text = 0xFFEDE0FF, textDim = 0xFFBEA8DE, textFaint = 0xFF947DB5,
            glowTop = 0x26B58FFF, glowBottom = 0x1A3D236B,
        ),
        light = lightTokens(
            ink = 0xFFFAF7FF, night = 0xFFFFFFFF, slate = 0xFFEFE8FB, slateHigh = 0xFFE2D6F7,
            primary = 0xFF6E36BF, onPrimary = 0xFFFFFFFF, primaryDeep = 0xFFE8D8FF,
            secondary = 0xFF833AB4, mint = 0xFF137558, rose = 0xFFBE2458,
            text = 0xFF1A1428, textDim = 0xFF473A63, textFaint = 0xFF665885,
            glowTop = 0x24B58FFF, glowBottom = 0x1ED8B4FF,
        ),
    ),
    AURA(
        id = "aura",
        label = "Aura",
        source = "Noctalia Community",
        dark = darkTokens(
            ink = 0xFF111017, night = 0xFF15141B, slate = 0xFF201E2C, slateHigh = 0xFF2B273C,
            primary = 0xFFA277FF, onPrimary = 0xFF120B24, primaryDeep = 0xFF2D204D,
            secondary = 0xFF61FFCA, mint = 0xFF61FFCA, rose = 0xFFFF6E6E,
            text = 0xFFF0EEF5, textDim = 0xFFB8B3C9, textFaint = 0xFF968FAB,
            glowTop = 0x334D328A, glowBottom = 0x221B5E4B,
        ),
        light = lightTokens(
            ink = 0xFFF8F7FC, night = 0xFFFFFFFF, slate = 0xFFEEEAF6, slateHigh = 0xFFE1DAEF,
            primary = 0xFF633BB0, onPrimary = 0xFFFFFFFF, primaryDeep = 0xFFE7DDFF,
            secondary = 0xFF0F7054, mint = 0xFF0D6E52, rose = 0xFFB82528,
            text = 0xFF171422, textDim = 0xFF48405C, textFaint = 0xFF645B7A,
            glowTop = 0x22A277FF, glowBottom = 0x1D61FFCA,
        ),
    ),
    ;

    companion object {
        fun fromId(id: String?): ThemePalette = entries.firstOrNull { it.id == id } ?: STARRY_NIGHT
    }
}

data class ThemePrefs(
    val paletteId: String = ThemePalette.STARRY_NIGHT.id,
    val mode: AppearanceMode = AppearanceMode.DARK,
    val amoledBlack: Boolean = false,
) {
    val palette: ThemePalette get() = ThemePalette.fromId(paletteId)
}

/** Reactive app theme state backed by [KeyValueStore] (`"theme"`). */
object ThemeState {
    private const val KEY_PALETTE = "palette_id"
    private const val KEY_MODE = "appearance_mode"
    private const val KEY_AMOLED = "amoled_black"

    private var loaded = false
    private var lastSystemDark = true

    var prefs by mutableStateOf(ThemePrefs())
        private set

    var tokens by mutableStateOf(ThemePalette.STARRY_NIGHT.dark)
        private set

    fun ensureLoaded(systemDark: Boolean = lastSystemDark) {
        lastSystemDark = systemDark
        if (loaded) return
        loaded = true
        val store = runCatching { Platform.current.settings("theme") }.getOrNull()
        if (store != null) {
            prefs = ThemePrefs(
                paletteId = store.getString(KEY_PALETTE) ?: ThemePalette.STARRY_NIGHT.id,
                mode = AppearanceMode.fromId(store.getString(KEY_MODE)),
                amoledBlack = store.getBoolean(KEY_AMOLED, false),
            )
        }
        tokens = resolve(systemDark)
    }

    fun reload() {
        loaded = false
        ensureLoaded(lastSystemDark)
    }

    fun syncSystemDark(systemDark: Boolean) {
        lastSystemDark = systemDark
        val next = resolve(systemDark)
        if (tokens != next) tokens = next
    }

    fun update(next: ThemePrefs) {
        prefs = next
        loaded = true
        tokens = resolve(lastSystemDark)
        runCatching { Platform.current.settings("theme") }.getOrNull()?.let { store ->
            store.putString(KEY_PALETTE, next.paletteId)
            store.putString(KEY_MODE, next.mode.id)
            store.putBoolean(KEY_AMOLED, next.amoledBlack)
        }
    }

    fun resolve(systemDark: Boolean): SchemeTokens {
        val effectiveDark = when (prefs.mode) {
            AppearanceMode.DARK -> true
            AppearanceMode.LIGHT -> false
            AppearanceMode.SYSTEM -> systemDark
        }
        val base = if (effectiveDark) prefs.palette.dark else prefs.palette.light
        return if (effectiveDark && prefs.amoledBlack) base.withAmoledBlack() else base
    }
}
