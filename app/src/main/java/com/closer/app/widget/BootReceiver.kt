package com.closer.app.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.closer.app.data.ShareMode
import com.closer.app.di.Locator
import com.closer.app.location.LiveModeService
import com.closer.app.location.LocationEngine
import com.closer.app.refresh.PeriodicWorker
import com.closer.app.util.suspendRunCatching
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Handles boot completion and package updates: re-ensures periodic sync,
 * refreshes widgets, and safely restarts adaptive Live mode where Android allows.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        PeriodicWorker.ensure(context)
        WidgetUpdater.renderAll(context)

        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(8_500L) {
                    suspendRunCatching {
                        val c = Locator.init(context)
                        val pairing = c.settings.snapshotPairing()
                        val live = c.settings.mode.first() == ShareMode.LIVE
                        val sharingOn = c.settings.sharingOn.first()
                        val hasPartner = LiveModeService.hasCachedPartner(c.snapshots.load())
                        if (pairing != null && live && sharingOn && hasPartner && LocationEngine.hasPermission(context)) {
                            if (LocationEngine.hasBackgroundPermission(context)) {
                                val started = LiveModeService.start(context)
                                if (!started) c.notifier.liveRestoreHint()
                            } else {
                                c.notifier.liveRestoreHint()
                            }
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
