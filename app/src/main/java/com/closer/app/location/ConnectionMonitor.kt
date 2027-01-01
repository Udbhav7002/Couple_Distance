package com.closer.app.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.closer.app.backend.BackendLinkState

enum class OverallHealth(val label: String) {
    GOOD("All good"),
    SYNCING("Reconnecting"),
    OFFLINE("Offline"),
    ACTION_NEEDED("Check setup"),
}

data class ConnectionHealth(
    val online: Boolean,
    val linkState: BackendLinkState,
    val gpsEnabled: Boolean,
    val locationGranted: Boolean,
    val backgroundLocationGranted: Boolean,
    val notificationsGranted: Boolean,
    val ignoringBatteryOptimizations: Boolean,
    val liveServiceRunning: Boolean,
    val usingFirebase: Boolean,
    val pendingOutboxCount: Int,
    val lastSyncAtMs: Long,
) {
    val overall: OverallHealth
        get() = when {
            !online || linkState == BackendLinkState.OFFLINE -> OverallHealth.OFFLINE
            !locationGranted || !gpsEnabled || !notificationsGranted -> OverallHealth.ACTION_NEEDED
            linkState == BackendLinkState.RECONNECTING ||
                linkState == BackendLinkState.CONNECTING ||
                linkState == BackendLinkState.RATE_LIMITED ||
                pendingOutboxCount > 0 -> OverallHealth.SYNCING
            else -> OverallHealth.GOOD
        }

    val issueCount: Int
        get() = listOf(
            !online,
            !gpsEnabled,
            !locationGranted,
            !backgroundLocationGranted,
            !notificationsGranted,
            !ignoringBatteryOptimizations,
        ).count { it }
}

/** Lightweight point-in-time probe powering the header health pill and diagnostics sheet. */
object ConnectionMonitor {

    fun inspect(
        context: Context,
        linkState: BackendLinkState,
        usingFirebase: Boolean,
        pendingOutboxCount: Int,
        lastSyncAtMs: Long,
    ): ConnectionHealth {
        val online = isOnline(context)
        val gpsEnabled = LocationEngine.isLocationEnabled(context)
        val locationGranted = LocationEngine.hasPermission(context)
        val backgroundGranted = LocationEngine.hasBackgroundPermission(context)
        val notificationsGranted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        val ignoringBattery = isIgnoringBatteryOptimizations(context)

        return ConnectionHealth(
            online = online,
            linkState = linkState,
            gpsEnabled = gpsEnabled,
            locationGranted = locationGranted,
            backgroundLocationGranted = backgroundGranted,
            notificationsGranted = notificationsGranted,
            ignoringBatteryOptimizations = ignoringBattery,
            liveServiceRunning = LiveModeService.isRunning,
            usingFirebase = usingFirebase,
            pendingOutboxCount = pendingOutboxCount,
            lastSyncAtMs = lastSyncAtMs,
        )
    }

    fun isOnline(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return@runCatching true
        val network = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)

    fun isIgnoringBatteryOptimizations(context: Context): Boolean = runCatching {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return@runCatching true
        pm.isIgnoringBatteryOptimizations(context.packageName)
    }.getOrDefault(true)
}
