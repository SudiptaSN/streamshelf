package io.github.sudiptasn.stremshelf.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import io.github.sudiptasn.stremshelf.core.CoreProvider
import io.github.sudiptasn.stremshelf.data.AppStartup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** The Pause / Cancel / Resume buttons of the download notifications. */
class DownloadActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val app = context.applicationContext
        val pending = goAsync()
        AppStartup.appScope.launch(Dispatchers.IO) {
            try {
                val core = CoreProvider.get()
                when (action) {
                    ACTION_PAUSE -> core.pauseAllDownloads()
                    // Cancel = what the notification shows: everything queued, preparing or running.
                    // Paused and failed items stay in the queue.
                    ACTION_CANCEL -> core.downloads().filter(DownloadNotifications::isActive).forEach { core.cancelDownload(it.id) }
                    ACTION_STOP_MOVING -> core.stopMovingLibrary()
                    // Resume = the button of the "Paused" notification: everything that is paused.
                    ACTION_RESUME -> {
                        core.resumeAllDownloads()
                        DownloadWork.ensureRunning(app)
                    }
                }
                when {
                    // The service that starts now shows them.
                    action == ACTION_RESUME -> DownloadNotifications.cancelStatus(app)
                    // With no job or service alive nobody else brings the notification up to date
                    // (paused now, or nothing left). A running one does it itself.
                    !DownloadWork.running.get() -> DownloadNotifications.showStatus(app, core.downloads())
                }
            } catch (t: Throwable) {
                Log.w("StremShelf", "download action failed: ${t.javaClass.simpleName}")
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_PAUSE = "io.github.sudiptasn.stremshelf.action.DOWNLOADS_PAUSE"
        const val ACTION_CANCEL = "io.github.sudiptasn.stremshelf.action.DOWNLOADS_CANCEL"
        const val ACTION_STOP_MOVING = "io.github.sudiptasn.stremshelf.action.MOVING_STOP"
        const val ACTION_RESUME = "io.github.sudiptasn.stremshelf.action.DOWNLOADS_RESUME"
    }
}
