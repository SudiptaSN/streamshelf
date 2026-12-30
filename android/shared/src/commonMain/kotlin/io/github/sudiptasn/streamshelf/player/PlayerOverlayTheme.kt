package io.github.sudiptasn.streamshelf.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import io.github.sudiptasn.streamshelf.ui.theme.SchemeTokens
import io.github.sudiptasn.streamshelf.ui.theme.ThemeState
import io.github.sudiptasn.streamshelf.ui.theme.withAmoledBlack

/**
 * Cinema-dark overlay tokens derived dynamically from the active color palette
 * (including **True black (AMOLED)**), keeping strong contrast over video in both
 * Dark and Light app modes while preserving the chosen palette's accent hue and surfaces.
 */
object PlayerOverlayTheme {
    private val dark: SchemeTokens
        get() = ThemeState.prefs.palette.dark.let {
            if (ThemeState.prefs.amoledBlack) it.withAmoledBlack() else it
        }

    val accent: Color get() = dark.primary
    val onAccent: Color get() = dark.onPrimary
    val accentBg: Color get() = dark.primary.copy(alpha = 0.24f)
    val panelBg: Color get() = dark.night.copy(alpha = 0.92f)
    val cardBg: Color get() = dark.slate.copy(alpha = 0.56f)
    val cardActiveBg: Color get() = dark.primary.copy(alpha = 0.22f)
    val glassBg: Color get() = dark.ink.copy(alpha = 0.70f)
    val glassSolidBg: Color get() = dark.night.copy(alpha = 0.92f)
    val scrimBase: Color get() = dark.ink
    val rim: Color get() = dark.primary.copy(alpha = 0.22f).compositeOver(Color(0x26FFFFFF))
    val rimStrong: Color get() = dark.primary.copy(alpha = 0.34f).compositeOver(Color(0x30FFFFFF))
    val text: Color get() = dark.text
    val textDim: Color get() = dark.textDim
    val insetBg: Color get() = dark.slateHigh.copy(alpha = 0.74f)
    val buttonBase: Color get() = dark.slateHigh
    val creditsBg: Color get() = dark.text.copy(alpha = 0.16f)
    val playCircleBg: Color get() = dark.night.copy(alpha = 0.44f)
    val mint: Color get() = dark.mint
    val rose: Color get() = dark.rose
}
