package com.closer.app.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.closer.app.location.ConnectionMonitor
import com.closer.app.location.LocationEngine
import com.closer.app.ui.components.CloserCard
import com.closer.app.ui.components.FrostedButton
import com.closer.app.ui.components.GhostButton
import com.closer.app.ui.components.GlowButton
import com.closer.app.ui.theme.CloserThemeDefaults

@Composable
internal fun PermissionsStep(onContinue: () -> Unit) {
    val c = CloserThemeDefaults.colors
    val context = LocalContext.current
    val activity = context as? Activity
    var locationGranted by remember { mutableStateOf(hasLocationPermission(context)) }
    var backgroundGranted by remember { mutableStateOf(LocationEngine.hasBackgroundPermission(context)) }
    var notificationGranted by remember { mutableStateOf(hasNotificationPermission(context)) }
    var batteryUnrestricted by remember { mutableStateOf(ConnectionMonitor.isIgnoringBatteryOptimizations(context)) }
    var locationRequested by rememberSaveable { mutableStateOf(false) }
    var autoAdvancing by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                locationGranted = hasLocationPermission(context)
                backgroundGranted = LocationEngine.hasBackgroundPermission(context)
                notificationGranted = hasNotificationPermission(context)
                batteryUnrestricted = ConnectionMonitor.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationGranted = granted || hasNotificationPermission(context)
        if (autoAdvancing && hasLocationPermission(context)) {
            autoAdvancing = false
            onContinue()
        } else {
            autoAdvancing = false
        }
    }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        locationRequested = true
        val granted = hasLocationPermission(context) || grants.values.any { it }
        locationGranted = granted
        backgroundGranted = LocationEngine.hasBackgroundPermission(context)
        if (granted && autoAdvancing) {
            if (Build.VERSION.SDK_INT >= 33 && !hasNotificationPermission(context)) {
                notificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                autoAdvancing = false
                onContinue()
            }
        } else {
            autoAdvancing = false
        }
    }

    val canShowLocationDialog = !locationRequested || activity == null ||
        ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_FINE_LOCATION) ||
        ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_COARSE_LOCATION)
    val permanentlyDenied = locationRequested && !locationGranted && !canShowLocationDialog

    val startGuidedGrant: () -> Unit = {
        when {
            !locationGranted && !permanentlyDenied -> {
                autoAdvancing = true
                locationLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    ),
                )
            }
            !locationGranted -> openAppDetails(context)
            Build.VERSION.SDK_INT >= 33 && !notificationGranted -> {
                autoAdvancing = true
                notificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            else -> onContinue()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
            .padding(bottom = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Stay in sync",
            fontSize = 30.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.8).sp,
            color = c.textPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "One quick tap lets Closer measure your distance and send sweet nudges.",
            fontSize = 14.sp,
            color = c.textSecondary,
            textAlign = TextAlign.Center,
            lineHeight = 21.sp,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        Spacer(Modifier.height(22.dp))

        CloserCard(modifier = Modifier.fillMaxWidth(), accent = locationGranted, contentPadding = 16.dp) {
            PermissionStatusRow(
                icon = Icons.Rounded.LocationOn,
                tint = c.mint,
                title = "Location",
                subtitle = "Measures your live distance",
                granted = locationGranted,
            )
            if (Build.VERSION.SDK_INT >= 33) {
                Spacer(Modifier.height(14.dp))
                RowDivider()
                Spacer(Modifier.height(14.dp))
                PermissionStatusRow(
                    icon = Icons.Rounded.Notifications,
                    tint = c.roseSoft,
                    title = "Nudges & alerts",
                    subtitle = "Sweet pings when they miss you or are nearby",
                    granted = notificationGranted,
                )
            }
        }

        if (permanentlyDenied) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Location was turned off. Open settings → Permissions → Location to turn it back on.",
                fontSize = 12.sp,
                color = c.amber,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp,
            )
        }

        // Optional extras shown gently without blocking progress.
        if ((locationGranted && !backgroundGranted && Build.VERSION.SDK_INT >= 29) || !batteryUnrestricted) {
            Spacer(Modifier.height(14.dp))
            CloserCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                Text(
                    text = "Optional for instant background updates",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textTertiary,
                )
                if (locationGranted && !backgroundGranted && Build.VERSION.SDK_INT >= 29) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconTile(icon = Icons.Rounded.LocationOn, tint = c.violetSoft, size = 34.dp, iconSize = 17.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Allow all the time", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                            Text("Keeps distance live while app is closed", fontSize = 12.sp, color = c.textSecondary)
                        }
                        GhostButton(text = "Open", onClick = { openAppDetails(context) }, contentColor = c.roseSoft)
                    }
                }
                if (!batteryUnrestricted) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconTile(icon = Icons.Rounded.BatteryChargingFull, tint = c.violetSoft, size = 34.dp, iconSize = 17.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Keep awake", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                            Text("Prevents Android from pausing updates", fontSize = 12.sp, color = c.textSecondary)
                        }
                        GhostButton(
                            text = "Allow",
                            onClick = { requestIgnoreBatteryOptimizations(context) },
                            contentColor = c.roseSoft,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(22.dp))

        if (permanentlyDenied) {
            FrostedButton(
                text = "Open app settings",
                onClick = { openAppDetails(context) },
                icon = Icons.Rounded.Settings,
            )
        } else {
            GlowButton(
                text = if (locationGranted && (Build.VERSION.SDK_INT < 33 || notificationGranted)) {
                    "Continue"
                } else {
                    "Allow & continue"
                },
                onClick = startGuidedGrant,
                icon = Icons.AutoMirrored.Rounded.ArrowForward,
            )
        }

        if (locationGranted && Build.VERSION.SDK_INT >= 33 && !notificationGranted) {
            Spacer(Modifier.height(6.dp))
            GhostButton(
                text = "Skip notifications for now",
                onClick = onContinue,
                contentColor = c.textTertiary,
            )
        }

        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = c.textTertiary, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Zero location history · Private to you two",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = c.textTertiary,
            )
        }
    }
}

@Composable
private fun PermissionStatusRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    granted: Boolean,
) {
    val c = CloserThemeDefaults.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon = icon, tint = tint, size = 42.dp, iconSize = 21.dp)
        Spacer(Modifier.width(13.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
            Text(subtitle, fontSize = 12.sp, color = c.textSecondary, lineHeight = 16.sp)
        }
        if (granted) {
            Spacer(Modifier.width(8.dp))
            GrantedPill()
        }
    }
}

@Composable
private fun GrantedPill() {
    val c = CloserThemeDefaults.colors
    val shape = RoundedCornerShape(50)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(shape)
            .background(c.mint.copy(alpha = 0.14f))
            .border(1.dp, c.mint.copy(alpha = 0.34f), shape)
            .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        Icon(Icons.Rounded.Check, contentDescription = null, tint = c.mintSoft, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(4.dp))
        Text("Ready", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.mintSoft, maxLines = 1)
    }
}

private fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

private fun hasNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
