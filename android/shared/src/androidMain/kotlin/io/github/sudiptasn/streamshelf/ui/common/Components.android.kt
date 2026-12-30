package io.github.sudiptasn.streamshelf.ui.common

import androidx.compose.material3.Typography
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import java.io.File

actual fun localImageModel(path: String): Any = File(path)

/** Enables Android font padding so curved/tall custom system fonts never clip vertically. */
actual fun withFontPadding(typography: Typography): Typography {
    fun pad(s: TextStyle): TextStyle = s.copy(platformStyle = PlatformTextStyle(includeFontPadding = true))
    return typography.copy(
        displayLarge = pad(typography.displayLarge),
        displayMedium = pad(typography.displayMedium),
        displaySmall = pad(typography.displaySmall),
        headlineLarge = pad(typography.headlineLarge),
        headlineMedium = pad(typography.headlineMedium),
        headlineSmall = pad(typography.headlineSmall),
        titleLarge = pad(typography.titleLarge),
        titleMedium = pad(typography.titleMedium),
        titleSmall = pad(typography.titleSmall),
        bodyLarge = pad(typography.bodyLarge),
        bodyMedium = pad(typography.bodyMedium),
        bodySmall = pad(typography.bodySmall),
        labelLarge = pad(typography.labelLarge),
        labelMedium = pad(typography.labelMedium),
        labelSmall = pad(typography.labelSmall),
    )
}
