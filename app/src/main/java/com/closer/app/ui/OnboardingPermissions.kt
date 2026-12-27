package com.closer.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.closer.app.ui.components.CloserCard
import com.closer.app.ui.components.FrostedButton
import com.closer.app.ui.components.GlowButton
import com.closer.app.ui.theme.CloserColors

@Composable
internal fun PermissionsStep(onContinue: () -> Unit) {
    val context = LocalContext.current
    var locationGranted by remember { mutableStateOf(hasLocationPermission(context)) }
    var notificationGranted by remember { mutableStateOf(hasNotificationPermission(context)) }
    var locationRequested by remember { mutableStateOf(false) }

    // Permissions can also be changed in system Settings; refresh when we come back.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                locationGranted = hasLocationPermission(context)
                notificationGranted = hasNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        locationRequested = true
        locationGranted = hasLocationPermission(context) || grants.values.any { it }
    }

    val notificationsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationGranted = granted || hasNotificationPermission(context)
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
            color = CloserColors.TextPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Two quick permissions keep your distance fresh and let you know when you're close.",
            fontSize = 14.sp,
            color = CloserColors.TextSecondary,
            textAlign = TextAlign.Center,
            lineHeight = 21.sp,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        Spacer(Modifier.height(24.dp))

        // Location
        CloserCard(
            modifier = Modifier.fillMaxWidth(),
            accent = locationGranted,
            contentPadding = 18.dp,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(
                    icon = Icons.Rounded.LocationOn,
                    tint = CloserColors.Mint,
                    size = 44.dp,
                    iconSize = 22.dp,
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Location",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CloserColors.TextPrimary,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Your live distance",
                        fontSize = 12.sp,
                        color = CloserColors.TextSecondary,
                        lineHeight = 17.sp,
                    )
                }
                if (locationGranted) {
                    Spacer(Modifier.width(8.dp))
                    GrantedPill()
                }
            }
            Spacer(Modifier.height(14.dp))
            when {
                locationGranted -> Unit
                locationRequested -> {
                    Text(
                        text = "Location is still off. Turn it on for Closer in App settings, then come back.",
                        fontSize = 12.sp,
                        color = CloserColors.Amber,
                        lineHeight = 18.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    FrostedButton(
                        text = "Open app settings",
                        onClick = { openAppSettings(context) },
                        icon = Icons.Rounded.Settings,
                    )
                }
                else -> {
                    FrostedButton(
                        text = "Allow location",
                        onClick = {
                            locationLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                ),
                            )
                        },
                        icon = Icons.Rounded.LocationOn,
                        tint = CloserColors.MintSoft,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Notifications (Android 13+)
        if (Build.VERSION.SDK_INT >= 33) {
            CloserCard(
                modifier = Modifier.fillMaxWidth(),
                accent = notificationGranted,
                contentPadding = 18.dp,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(
                        icon = Icons.Rounded.Notifications,
                        tint = CloserColors.RoseSoft,
                        size = 44.dp,
                        iconSize = 22.dp,
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Nearby alerts",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CloserColors.TextPrimary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Ping when you're close",
                            fontSize = 12.sp,
                            color = CloserColors.TextSecondary,
                            lineHeight = 17.sp,
                        )
                    }
                    if (notificationGranted) {
                        Spacer(Modifier.width(8.dp))
                        GrantedPill()
                    }
                }
                if (!notificationGranted) {
                    Spacer(Modifier.height(14.dp))
                    FrostedButton(
                        text = "Allow notifications",
                        onClick = { notificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        icon = Icons.Rounded.Notifications,
                        tint = CloserColors.RoseSoft,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        if (!locationGranted) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Location is required to measure distance.",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = CloserColors.Amber,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
        } else {
            Spacer(Modifier.height(8.dp))
        }

        GlowButton(
            text = "Continue",
            onClick = onContinue,
            enabled = locationGranted,
            icon = Icons.AutoMirrored.Rounded.ArrowForward,
        )
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = CloserColors.TextTertiary,
                modifier = Modifier.size(12.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Zero location history · Sealed end-to-end",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = CloserColors.TextTertiary,
            )
        }
    }
}

@Composable
private fun GrantedPill() {
    val shape = RoundedCornerShape(50)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(shape)
            .background(CloserColors.Mint.copy(alpha = 0.14f))
            .border(1.dp, CloserColors.Mint.copy(alpha = 0.32f), shape)
            .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            tint = CloserColors.MintSoft,
            modifier = Modifier.size(12.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = "Allowed",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = CloserColors.MintSoft,
            maxLines = 1,
        )
    }
}

private fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

private fun hasNotificationPermission(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= 33) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }

private fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    )
    context.startActivity(intent)
}
