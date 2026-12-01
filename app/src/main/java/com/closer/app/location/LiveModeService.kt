package com.closer.app.location

import android.Manifest
import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.IBinder
import android.os.Looper
import androidx.annotation.RequiresPermission
import androidx.core.app.ActivityCompat
import com.closer.app.data.GeoPoint
import com.closer.app.data.LocationSample
import com.closer.app.di.Locator
import com.closer.app.notify.Notifier
import com.closer.app.refresh.Refresher
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Live mode: foreground service that keeps your side fresh while you move
 * (pushes on ≥10 m of movement, or a 60 s heartbeat), so your partner's widget
 * and app are always current. While you sit still it drops to balanced-power
 * GPS, so leaving live mode on costs almost nothing.
 */
class LiveModeService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var client: FusedLocationProviderClient
    private var lastPushedAt = 0L
    private var lastPushed: LocationSample? = null
    private var activeCallback: LocationCallback? = null
    private var stationarySince = 0L
    private var usingLowPower = false

    override fun onCreate() {
        super.onCreate()
        client = LocationServices.getFusedLocationProviderClient(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!LocationEngine.hasPermission(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val container = Locator.init(this)
        startForeground(Notifier.ID_LIVE, container.notifier.live(partnerInitialForNotification()))
        startTracking()
        return START_STICKY
    }

    private fun partnerInitialForNotification(): String =
        Locator.container.snapshots.load().partnerInitial.ifBlank { "your partner" }

    @SuppressLint("MissingPermission")
    private fun startTracking() {
        if (!LocationEngine.hasPermission(this)) {
            stopSelf()
            return
        }
        track(Priority.PRIORITY_HIGH_ACCURACY, ACTIVE_INTERVAL_MS, lowPower = false)
    }

    /** (Re)registers the location listener; also the entry point for power-mode switches. */
    @SuppressLint("MissingPermission")
    private fun track(priority: Int, intervalMs: Long, lowPower: Boolean) {
        // Clean up previous callback to prevent listener leaks across restarts/mode switches
        activeCallback?.let { previous ->
            try {
                client.removeLocationUpdates(previous)
            } catch (_: SecurityException) {
                // Ignored
            }
        }
        usingLowPower = lowPower

        val request = LocationRequest.Builder(priority, intervalMs)
            .setMinUpdateIntervalMillis(intervalMs / 2)
            .setMinUpdateDistanceMeters(if (lowPower) 20f else 2f)
            .setWaitForAccurateLocation(false)
            .build()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
                val batteryPct = runCatching {
                    val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                    if (pct != null && pct in 0..100) pct else null
                }.getOrNull()
                val sample = LocationSample(
                    point = GeoPoint(loc.latitude, loc.longitude),
                    accuracyM = loc.accuracy,
                    timestampMs = loc.time,
                    batteryPct = batteryPct,
                )
                val now = System.currentTimeMillis()
                val moved = lastPushed == null ||
                    DistanceMath.movedEnough(lastPushed!!, sample, MIN_MOVE_M)
                if (moved || now - lastPushedAt > MIN_INTERVAL_MS) {
                    lastPushed = sample
                    lastPushedAt = now
                    stationarySince = if (moved) 0L else (stationarySince.takeIf { it > 0L } ?: now)
                    scope.launch { Refresher.sync(this@LiveModeService, sample = sample, isLive = true) }
                }
                adaptPower(moved)
            }
        }
        activeCallback = callback
        try {
            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (_: SecurityException) {
            stopSelf()
        }
    }

    /**
     * After a few minutes without movement, drop to balanced-power GPS so live mode
     * costs almost nothing while you sit still — and snap back the moment you move.
     */
    private fun adaptPower(moved: Boolean) {
        if (moved && usingLowPower) {
            track(Priority.PRIORITY_HIGH_ACCURACY, ACTIVE_INTERVAL_MS, lowPower = false)
        } else if (!moved && !usingLowPower &&
            stationarySince > 0L && System.currentTimeMillis() - stationarySince >= STATIONARY_SWITCH_MS
        ) {
            track(Priority.PRIORITY_BALANCED_POWER_ACCURACY, IDLE_INTERVAL_MS, lowPower = true)
        }
    }

    override fun onDestroy() {
        activeCallback?.let { runCatching { client.removeLocationUpdates(it) } }
        activeCallback = null
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.closer.app.LIVE_STOP"

        /** Push when you've moved this far since the last push. */
        private const val MIN_MOVE_M = 10.0

        /** …or at least this often, so "still here" stays believable. */
        private const val MIN_INTERVAL_MS = 60_000L

        /** GPS cadence while you're on the move. */
        private const val ACTIVE_INTERVAL_MS = 15_000L

        /** GPS cadence after you've been still for a while. */
        private const val IDLE_INTERVAL_MS = 60_000L

        /** Stillness duration before switching to low-power GPS. */
        private const val STATIONARY_SWITCH_MS = 5 * 60_000L

        fun start(context: Context) {
            context.startForegroundService(Intent(context, LiveModeService::class.java))
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, LiveModeService::class.java).setAction(ACTION_STOP)
            )
        }
    }
}
