package io.github.sudiptasn.streamshelf

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.sudiptasn.streamshelf.listen.Listen
import io.github.sudiptasn.streamshelf.platform.tvScreen
import io.github.sudiptasn.streamshelf.ui.StreamShelfRoot
import io.github.sudiptasn.streamshelf.work.DownloadWork

/** The single activity: the whole app is Compose, in `ui/` (see [StreamShelfRoot]). */
class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        tvScreen(newBase)?.let(::applyOverrideConfiguration)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The app is always dark: light status and navigation bar icons, whatever the system theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // Opened by the installer or a link, then by the launcher icon: older Android puts a second one on top.
        if (!isTaskRoot && intent.action == Intent.ACTION_MAIN && (intent.hasCategory(Intent.CATEGORY_LAUNCHER) || intent.hasCategory(Intent.CATEGORY_LEANBACK_LAUNCHER))) return finish()
        // [platform] Opened from a download notification: the Downloads tab. Not for a restored activity.
        if (savedInstanceState == null) onIntent(intent)
        setContent { StreamShelfRoot() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        onIntent(intent)
    }

    private fun onIntent(intent: Intent?) {
        DownloadWork.onActivityIntent(intent)
        Listen.onActivityIntent(intent)
    }
}
