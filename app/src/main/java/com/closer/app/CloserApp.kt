package com.closer.app

import android.app.Application
import android.content.res.Configuration
import com.closer.app.di.Locator
import com.closer.app.refresh.PeriodicWorker
import com.closer.app.widget.WidgetUpdater

class CloserApp : Application() {

    override fun onCreate() {
        super.onCreate()
        Locator.init(this)
        try {
            PeriodicWorker.ensure(this)
        } catch (_: Throwable) {
            // Safe in unit-test environments without WorkManager runtime
        }
    }

    /** Refreshes System-themed home-screen widgets when Android switches dark/light mode. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        runCatching { WidgetUpdater.renderAll(this) }
    }
}
