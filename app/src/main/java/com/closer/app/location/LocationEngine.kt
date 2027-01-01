package com.closer.app.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import androidx.core.app.ActivityCompat
import com.closer.app.data.GeoPoint
import com.closer.app.data.LocationSample
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Single wrapper around FusedLocationProviderClient.
 * - [freshFix] waits up to 8 s for a high-accuracy fix (tap / app open).
 * - [lastKnown] is the instant fallback, displayed honestly with its age.
 * - [startPassive] piggybacks on other apps' GPS usage — effectively free updates.
 */
class LocationEngine(private val context: Context) {

    private val client = LocationServices.getFusedLocationProviderClient(context)

    fun hasPermission(): Boolean = hasPermission(context)

    @SuppressLint("MissingPermission")
    suspend fun lastKnown(): LocationSample? {
        if (!hasPermission()) return null
        return try {
            client.lastLocation.await()?.toSample()
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Exception) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun freshFix(
        timeoutMs: Long = 8_000,
        priority: Int = Priority.PRIORITY_HIGH_ACCURACY,
        waitForAccurate: Boolean = true,
    ): LocationSample? {
        if (!hasPermission()) return null
        val request = LocationRequest.Builder(priority, 1_000L)
            .setMinUpdateIntervalMillis(500)
            .setMaxUpdates(1)
            .setWaitForAccurateLocation(waitForAccurate)
            .build()
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                var callbackRef: LocationCallback? = null
                val callback = object : LocationCallback() {
                    override fun onLocationResult(result: LocationResult) {
                        result.lastLocation?.toSample()?.let { sample ->
                            callbackRef?.let { cb -> runCatching { client.removeLocationUpdates(cb) } }
                            if (cont.isActive) cont.resume(sample)
                        }
                    }
                }
                callbackRef = callback
                try {
                    client.requestLocationUpdates(request, callback, Looper.getMainLooper())
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                    return@suspendCancellableCoroutine
                }
                cont.invokeOnCancellation {
                    runCatching { client.removeLocationUpdates(callback) }
                }
            }
        }
    }

    /** Passive updates: zero extra power, fires when other apps get fixes. */
    @SuppressLint("MissingPermission")
    fun startPassive(onSample: (LocationSample) -> Unit): PassiveHandle? {
        if (!hasPermission()) return null
        val request = LocationRequest.Builder(Priority.PRIORITY_PASSIVE, 0L).build()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.toSample()?.let(onSample)
            }
        }
        return try {
            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
            PassiveHandle(client, callback)
        } catch (_: SecurityException) {
            null
        }
    }

    class PassiveHandle internal constructor(
        private val client: com.google.android.gms.location.FusedLocationProviderClient,
        private val callback: LocationCallback,
    ) {
        fun stop() = client.removeLocationUpdates(callback)
    }

    private fun Location.toSample(): LocationSample {
        val battery = BatteryReader.read(context)
        return LocationSample(
            point = GeoPoint(latitude, longitude),
            accuracyM = accuracy,
            timestampMs = time,
            batteryPct = battery.percent,
            isCharging = battery.isCharging,
        )
    }

    companion object {
        fun hasPermission(context: Context): Boolean =
            ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

        fun hasBackgroundPermission(context: Context): Boolean =
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                ActivityCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_BACKGROUND_LOCATION,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                hasPermission(context)
            }

        fun isLocationEnabled(context: Context): Boolean = runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return@runCatching true
            androidx.core.location.LocationManagerCompat.isLocationEnabled(lm)
        }.getOrDefault(true)
    }
}
