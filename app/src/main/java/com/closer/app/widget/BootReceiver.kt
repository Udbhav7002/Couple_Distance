package com.closer.app.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.closer.app.refresh.PeriodicWorker

/**
 * Handles device boot completion: re-ensures the 15-minute background worker
 * and renders all home screen widgets from cached state.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            PeriodicWorker.ensure(context)
            WidgetUpdater.renderAll(context)
        }
    }
}
