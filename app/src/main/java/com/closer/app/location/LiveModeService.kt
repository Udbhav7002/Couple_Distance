package com.closer.app.location

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.Looper
import com.closer.app.data.GeoPoint
import com.closer.app.data.LocationSample
import com.closer.app.data.WidgetSnapshot
import com.closer.app.di.Locator
import com.closer.app.notify.Notifier
import com.closer.app.notify.ProximityChecker
import com.closer.app.refresh.Refresher
import com.closer.app.util.suspendRunCatching
import com.closer.app.widget.WidgetMapper
import com.closer.app.widget.WidgetUpdater
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Adaptive Live mode foreground service owning a single shared backend observer
 * while active (published to [CoupleHub]).
 */
class LiveModeService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var client: FusedLocationProviderClient
    private var lastPushedAt = 0L
    private var lastPushed: LocationSample? = null
    private val recentSamples = ArrayDeque<LocationSample>(4)
    private var lastNotifiedPartnerName: String = ""
    private var activeCallback: LocationCallback? = null
    @Volatile private var observerJob: Job? = null
    private var stationarySince = 0L
    private var usingLowPower = false

    override fun onCreate() {
        super.onCreate()
        client = LocationServices.getFusedLocationProviderClient(this)
        isRunning = true
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || !LocationEngine.hasPermission(this)) {
            isRunning = false
            stopSelf()
            return START_NOT_STICKY
        }
        val container = Locator.init(this)
        val initialPartner = partnerNameForNotification()
        lastNotifiedPartnerName = initialPartner
        try {
            startForeground(Notifier.ID_LIVE, container.notifier.live(initialPartner))
        } catch (_: RuntimeException) {
            // Android 14+ may deny location FGS if permissions changed mid-transition.
            isRunning = false
            stopSelf()
            return START_NOT_STICKY
        }
        isRunning = true
        startIfEligible(container)
        return START_STICKY
    }

    private fun startIfEligible(container: com.closer.app.di.AppContainer) {
        scope.launch {
            val pairing = container.settings.snapshotPairing()
            val sharingOn = container.settings.sharingOn.first()
            val currentState = pairing?.let { container.coupleHub.current(it.coupleId) }
            val hasPartner = if (currentState != null) {
                currentState.partner != null
            } else {
                hasCachedPartner(container.snapshots.load())
            }
            if (pairing == null || !sharingOn || !hasPartner) {
                if (pairing == null) container.coupleHub.clear()
                isRunning = false
                stopSelf()
                return@launch
            }
            withContext(Dispatchers.Main) {
                if (isRunning) {
                    startTracking()
                    startCoupleObserver()
                }
            }
        }
    }

    private fun partnerNameForNotification(): String {
        val snap = Locator.currentOrNull()?.snapshots?.load() ?: return "your partner"
        return snap.partnerName.trim().takeUnless { it.isEmpty() || it == "?" } ?: "your partner"
    }

    private fun refreshLiveNotificationIfNeeded(container: com.closer.app.di.AppContainer, rawName: String?) {
        val resolved = rawName?.trim()?.takeUnless { it.isEmpty() || it == "?" } ?: return
        if (resolved == lastNotifiedPartnerName) return
        if (Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.POST_NOTIFICATIONS,
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        lastNotifiedPartnerName = resolved
        try {
            androidx.core.app.NotificationManagerCompat.from(this)
                .notify(Notifier.ID_LIVE, container.notifier.live(resolved))
        } catch (_: SecurityException) {
            // Permission revoked mid-session.
        }
    }

    private fun startCoupleObserver() {
        if (observerJob?.isActive == true) return
        val container = Locator.init(this)
        observerJob = scope.launch {
            container.coupleHub.setObserverActive(true)
            try {
                while (isActive) {
                    val pairing = container.settings.snapshotPairing()
                    if (pairing == null) {
                        container.coupleHub.clear()
                        isRunning = false
                        stopSelf()
                        return@launch
                    }
                    if (!container.settings.sharingOn.first()) {
                        isRunning = false
                        stopSelf()
                        return@launch
                    }
                    suspendRunCatching {
                        container.backend.observeCouple(pairing.coupleId, pairing.uid)
                            .catch { /* retried below */ }
                            .collect { state ->
                                container.coupleHub.publish(state)
                                if (state != null) {
                                    if (state.partner == null) {
                                        val snap = WidgetMapper.fromState(state, isLive = false)
                                        container.snapshots.save(snap)
                                        WidgetUpdater.renderAll(this@LiveModeService, snap)
                                        isRunning = false
                                        stopSelf()
                                        return@collect
                                    }
                                    val snap = WidgetMapper.fromState(state, isLive = true)
                                    container.snapshots.save(snap)
                                    WidgetUpdater.renderAll(this@LiveModeService, snap)
                                    ProximityChecker.check(container, state, snap)
                                }
                            }
                    }
                    if (!isRunning) return@launch
                    delay(2_000)
                }
            } finally {
                container.coupleHub.setObserverActive(false)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startTracking() {
        if (!LocationEngine.hasPermission(this)) {
            stopSelf()
            return
        }
        track(Priority.PRIORITY_HIGH_ACCURACY, ACTIVE_INTERVAL_MS, lowPower = false)
    }

    @SuppressLint("MissingPermission")
    private fun track(priority: Int, intervalMs: Long, lowPower: Boolean) {
        activeCallback?.let { previous -> runCatching { client.removeLocationUpdates(previous) } }
        usingLowPower = lowPower

        val request = LocationRequest.Builder(priority, intervalMs)
            .setMinUpdateIntervalMillis(intervalMs / 2)
            .setMinUpdateDistanceMeters(if (lowPower) 20f else 2f)
            .setWaitForAccurateLocation(false)
            .build()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                val battery = BatteryReader.read(this@LiveModeService)
                val rawSample = LocationSample(
                    point = GeoPoint(loc.latitude, loc.longitude),
                    accuracyM = loc.accuracy,
                    timestampMs = loc.time,
                    batteryPct = battery.percent,
                    isCharging = battery.isCharging,
                )
                val now = System.currentTimeMillis()
                // Drop stale/backward fixes and coarse indoor cell/Wi-Fi spikes when we hold a recent accurate fix.
                val prev = lastPushed
                if (prev != null && rawSample.timestampMs < prev.timestampMs) return
                if (prev != null && (now - rawSample.timestampMs) > STALE_FIX_MS) return
                val isCoarseJump = prev != null &&
                    rawSample.accuracyM > COARSE_SPIKE_M &&
                    prev.accuracyM <= GOOD_FIX_M &&
                    (now - prev.timestampMs) < GOOD_FIX_TTL_MS
                if (isCoarseJump) return

                recentSamples.addLast(rawSample)
                while (recentSamples.size > 3) recentSamples.removeFirst()
                val sample = DistanceMath.smooth(recentSamples.toList()) ?: rawSample
                val moved = prev == null || DistanceMath.movedEnough(prev, sample, MIN_MOVE_M)
                if (moved || now - lastPushedAt > MIN_INTERVAL_MS) {
                    lastPushed = sample
                    lastPushedAt = now
                    stationarySince = if (moved) 0L else (stationarySince.takeIf { it > 0L } ?: now)
                    scope.launch {
                        val c = Locator.init(this@LiveModeService)
                        val pairing = c.settings.snapshotPairing() ?: return@launch
                        val sharingOn = c.settings.sharingOn.first()
                        val state = c.coupleHub.current(pairing.coupleId)
                        val hasPartner = if (state != null) state.partner != null else hasCachedPartner(c.snapshots.load())
                        if (!sharingOn || !hasPartner) {
                            stopSelf()
                            return@launch
                        }
                        suspendRunCatching { c.backend.pushLocation(pairing.coupleId, pairing.uid, sample) }
                        if (observerJob?.isActive != true) {
                            Refresher.sync(this@LiveModeService, pairing = pairing, sample = null, isLive = true)
                        }
                    }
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
        isRunning = false
        observerJob?.cancel()
        observerJob = null
        Locator.currentOrNull()?.coupleHub?.setObserverActive(false)
        activeCallback?.let { runCatching { client.removeLocationUpdates(it) } }
        activeCallback = null
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.closer.app.LIVE_STOP"

        @Volatile
        var isRunning: Boolean = false
            private set

        private const val MIN_MOVE_M = 5.0
        private const val MIN_INTERVAL_MS = 30_000L
        private const val ACTIVE_INTERVAL_MS = 10_000L
        private const val IDLE_INTERVAL_MS = 60_000L
        private const val STATIONARY_SWITCH_MS = 5 * 60_000L
        private const val COARSE_SPIKE_M = 50f
        private const val GOOD_FIX_M = 25f
        private const val GOOD_FIX_TTL_MS = 2 * 60_000L
        private const val STALE_FIX_MS = 2 * 60_000L

        /** True only when a real partner has actually joined (not just a solo invite room). */
        fun hasCachedPartner(snap: WidgetSnapshot): Boolean =
            snap.paired && (snap.partnerName.isNotBlank() || (snap.partnerInitial.isNotBlank() && snap.partnerInitial != "?"))

        fun start(context: Context): Boolean {
            if (!LocationEngine.hasPermission(context)) return false
            return try {
                val intent = Intent(context, LiveModeService::class.java)
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent)
                else context.startService(intent)
                true
            } catch (_: RuntimeException) {
                false
            }
        }

        fun stop(context: Context) {
            isRunning = false
            runCatching {
                context.stopService(Intent(context, LiveModeService::class.java))
            }
        }
    }
}
