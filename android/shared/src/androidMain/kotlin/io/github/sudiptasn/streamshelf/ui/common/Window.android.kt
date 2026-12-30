package io.github.sudiptasn.streamshelf.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration

@Composable
actual fun windowDp(): WindowDp {
    val c = LocalConfiguration.current
    return WindowDp(c.screenWidthDp, c.screenHeightDp)
}
