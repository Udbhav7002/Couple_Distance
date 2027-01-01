package com.closer.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import com.closer.app.MainActivity
import com.closer.app.data.SnapshotStore
import com.closer.app.refresh.Refresher
import com.closer.app.util.suspendRunCatching
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Base provider for all Closer spectacles widget sizes (1x2, 1x3, 2x3, 4x3).
 * Bounds `goAsync()` strictly below Android's 10 s broadcast ANR ceiling and
 * always provides a non-null fallback launch intent.
 */
abstract class BaseSpectaclesWidgetProvider(
    private val defaultSize: WidgetSize,
) : AppWidgetProvider() {

    override fun onUpdate(context: Context, mgr: AppWidgetManager, appWidgetIds: IntArray) {
        val snapshot = SnapshotStore(context).load()
        for (id in appWidgetIds) {
            val options = mgr.getAppWidgetOptions(id)
            val size = WidgetUpdater.resolveSize(options, defaultSize)
            mgr.updateAppWidget(id, WidgetRenderer.remoteViews(context, snapshot, size))
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        mgr: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle,
    ) {
        val snapshot = SnapshotStore(context).load()
        val size = WidgetUpdater.resolveSize(newOptions, defaultSize)
        mgr.updateAppWidget(appWidgetId, WidgetRenderer.remoteViews(context, snapshot, size))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_CONFIGURATION_CHANGED -> WidgetUpdater.renderAll(context)
            ACTION_REFRESH, ACTION_NUDGE -> {
                val isNudge = intent.action == ACTION_NUDGE
                val pending = goAsync()
                val handler = CoroutineExceptionHandler { _, _ -> }
                CoroutineScope(SupervisorJob() + Dispatchers.IO + handler).launch {
                    try {
                        // Stay safely under BroadcastReceiver's 10 s ANR ceiling.
                        withTimeoutOrNull(BROADCAST_TIMEOUT_MS) {
                            suspendRunCatching {
                                if (isNudge) Refresher.nudge(context) else Refresher.refresh(context, fastFix = true)
                            }
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.closer.app.WIDGET_REFRESH"
        const val ACTION_NUDGE = "com.closer.app.WIDGET_NUDGE"
        private const val BROADCAST_TIMEOUT_MS = 8_500L

        fun refreshPendingIntent(context: Context): PendingIntent =
            PendingIntent.getBroadcast(
                context, 0,
                Intent(context, SpectaclesWidgetProvider::class.java).setAction(ACTION_REFRESH),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        fun nudgePendingIntent(context: Context): PendingIntent =
            PendingIntent.getBroadcast(
                context, 3,
                Intent(context, SpectaclesWidgetProvider::class.java).setAction(ACTION_NUDGE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        fun openAppPendingIntent(context: Context): PendingIntent {
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?: Intent(context, MainActivity::class.java)
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return PendingIntent.getActivity(
                context,
                0,
                launch,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
