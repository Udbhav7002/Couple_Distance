package com.closer.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import com.closer.app.data.SnapshotStore
import com.closer.app.refresh.Refresher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Base provider for all Closer spectacles widget sizes (1x2, 1x3, 2x3, 4x3).
 * Handles periodic updates, option resizes, and asynchronous manual refresh broadcasts.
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
            ACTION_REFRESH, ACTION_NUDGE -> {
                val isNudge = intent.action == ACTION_NUDGE
                val pending = goAsync()
                val handler = CoroutineExceptionHandler { _, _ -> }
                CoroutineScope(SupervisorJob() + Dispatchers.IO + handler).launch {
                    try {
                        runCatching {
                            if (isNudge) Refresher.nudge(context) else Refresher.refresh(context)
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

        fun openAppPendingIntent(context: Context): PendingIntent =
            PendingIntent.getActivity(
                context, 0,
                context.packageManager.getLaunchIntentForPackage(context.packageName)
                    ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
    }
}
