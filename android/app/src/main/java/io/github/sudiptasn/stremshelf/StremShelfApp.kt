package io.github.sudiptasn.stremshelf

import android.app.Application
import io.github.sudiptasn.stremshelf.data.AppStartup

class StremShelfApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Notification channel, connectivity -> core.setOnline(...),
        // background work for a download queue that was running.
        AppStartup.init(this)
    }
}
