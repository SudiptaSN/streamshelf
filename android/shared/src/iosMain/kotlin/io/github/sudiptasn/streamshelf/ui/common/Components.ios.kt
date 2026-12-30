package io.github.sudiptasn.streamshelf.ui.common

import androidx.compose.material3.Typography
import okio.Path.Companion.toPath

actual fun localImageModel(path: String): Any = path.toPath()

actual fun withFontPadding(typography: Typography): Typography = typography
