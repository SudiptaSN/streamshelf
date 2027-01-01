package io.github.sudiptasn.streamshelf.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertTrue

class PalettesContrastTest {
    private fun compositeOver(fg: Color, bg: Color): Color {
        val a = fg.alpha
        return Color(
            red = fg.red * a + bg.red * (1f - a),
            green = fg.green * a + bg.green * (1f - a),
            blue = fg.blue * a + bg.blue * (1f - a),
            alpha = 1f,
        )
    }

    private fun linear(channel: Float): Double {
        val c = channel.toDouble()
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(color: Color): Double =
        0.2126 * linear(color.red) + 0.7152 * linear(color.green) + 0.0722 * linear(color.blue)

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val bgOpaque = if (bg.alpha < 1f) compositeOver(bg, Color.Black) else bg
        val fgComp = if (fg.alpha < 1f) compositeOver(fg, bgOpaque) else fg
        val l1 = luminance(fgComp)
        val l2 = luminance(bgOpaque)
        val bright = maxOf(l1, l2)
        val dark = minOf(l1, l2)
        return (bright + 0.05) / (dark + 0.05)
    }

    private fun assertWcagAA(label: String, fg: Color, bg: Color, minRatio: Double = 4.5) {
        val ratio = contrastRatio(fg, bg)
        assertTrue(ratio >= minRatio, "$label contrast $ratio < $minRatio")
    }

    @Test
    fun allPalettesMeetWcagAaTextContrastAcrossDarkLightAndAmoled() {
        for (palette in ThemePalette.entries) {
            val variants = listOf(
                "${palette.id}-dark" to palette.dark,
                "${palette.id}-amoled" to palette.dark.withAmoledBlack(),
                "${palette.id}-light" to palette.light,
            )
            for ((name, s) in variants) {
                assertWcagAA("$name text/night", s.text, s.night)
                assertWcagAA("$name text/slate", s.text, s.slate)
                assertWcagAA("$name text/slateHigh", s.text, s.slateHigh)
                assertWcagAA("$name textDim/slateHigh", s.textDim, s.slateHigh)
                assertWcagAA("$name textFaint/slateHigh", s.textFaint, s.slateHigh)
                assertWcagAA("$name onPrimary/primary", s.onPrimary, s.primary)
                assertWcagAA("$name primary/primaryDeep", s.primary, s.primaryDeep)
                assertWcagAA("$name primary/slateHigh", s.primary, s.slateHigh)
                assertWcagAA("$name rose/slate", s.rose, s.slate)
                assertWcagAA("$name rose/roseContainer", s.rose, s.roseContainer)
            }
        }
    }
}
