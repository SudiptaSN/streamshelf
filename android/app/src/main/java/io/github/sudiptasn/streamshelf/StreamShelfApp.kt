package io.github.sudiptasn.streamshelf

import android.app.Application
import io.github.sudiptasn.streamshelf.data.AppStartup

class StreamShelfApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Notification channel, connectivity -> core.setOnline(...),
        // background work for a download queue that was running.
        AppStartup.init(this)
    }
}
