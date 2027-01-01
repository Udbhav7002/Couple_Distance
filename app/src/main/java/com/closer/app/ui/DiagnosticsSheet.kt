package com.closer.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.closer.app.location.DistanceMath
import com.closer.app.location.OverallHealth
import com.closer.app.ui.components.CircleIconButton
import com.closer.app.ui.components.CloserCard
import com.closer.app.ui.components.GhostButton
import com.closer.app.ui.components.GlowButton
import com.closer.app.ui.theme.CloserThemeDefaults

/**
 * Live Connection Health & Diagnostics sheet so couples can see at a glance
 * why sync is rock solid — or fix GPS, permissions, or battery limits in one tap.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsSheet(vm: AppViewModel, onDismiss: () -> Unit) {
    val c = CloserThemeDefaults.colors
    val context = LocalContext.current
    val health by vm.connectionHealth.collectAsState()
    val refreshing by vm.refreshing.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val lifecycle = LocalLifecycleOwner.current
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refreshDiagnostics()
        }
        lifecycle.lifecycle.addObserver(obs)
        onDispose { lifecycle.lifecycle.removeObserver(obs) }
    }

    val statusColor = when (health.overall) {
        OverallHealth.GOOD -> c.mint
        OverallHealth.SYNCING -> c.amber
        OverallHealth.OFFLINE -> c.danger
        OverallHealth.ACTION_NEEDED -> c.amber
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.sheet,
        contentColor = c.textPrimary,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        tonalElevation = 0.dp,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(c.strokeStrong),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Connection health",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.6).sp,
                        color = c.textPrimary,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (health.lastSyncAtMs > 0L) {
                            "Last synced ${DistanceMath.relativeTime(health.lastSyncAtMs)}"
                        } else {
                            "Checking your live link"
                        },
                        fontSize = 13.sp,
                        color = c.textSecondary,
                    )
                }
                CircleIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close diagnostics",
                    onClick = onDismiss,
                    size = 42.dp,
                    iconSize = 19.dp,
                )
            }

            Spacer(Modifier.height(16.dp))

            // Overall summary banner
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(statusColor.copy(alpha = if (c.isDark) 0.16f else 0.12f))
                    .border(1.dp, statusColor.copy(alpha = 0.36f), RoundedCornerShape(22.dp))
                    .padding(16.dp),
            ) {
                Icon(
                    imageVector = when (health.overall) {
                        OverallHealth.OFFLINE -> Icons.Rounded.WifiOff
                        OverallHealth.ACTION_NEEDED -> Icons.Rounded.WarningAmber
                        OverallHealth.SYNCING -> Icons.Rounded.Sync
                        OverallHealth.GOOD -> Icons.Rounded.CheckCircle
                    },
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(health.overall.label, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                    Text(
                        text = buildString {
                            append(if (health.usingFirebase) "Cloud sync" else "Private live link")
                            append(" · ")
                            append(health.linkState.label)
                            if (health.pendingOutboxCount > 0) {
                                append(" · ${health.pendingOutboxCount} queued")
                            }
                        },
                        fontSize = 12.sp,
                        color = c.textSecondary,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            CloserCard(modifier = Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                DiagRow(
                    icon = Icons.Rounded.Wifi,
                    title = "Internet",
                    detail = if (health.online) "Connected" else "No active internet",
                    ok = health.online,
                    actionLabel = if (!health.online) "Settings" else null,
                    onAction = { openSettings(context, Settings.ACTION_WIRELESS_SETTINGS) },
                )
                RowDivider(Modifier.padding(horizontal = 8.dp))
                val mode by vm.mode.collectAsState()
                DiagRow(
                    icon = Icons.Rounded.CloudDone,
                    title = "Live sync service",
                    detail = if (health.liveServiceRunning) "Running quietly" else if (mode == com.closer.app.data.ShareMode.ECO) "Eco mode (on-demand)" else "Idle until partner joins",
                    ok = health.liveServiceRunning || mode == com.closer.app.data.ShareMode.ECO,
                )
                RowDivider(Modifier.padding(horizontal = 8.dp))
                DiagRow(
                    icon = Icons.Rounded.GpsFixed,
                    title = "GPS / Location",
                    detail = if (health.gpsEnabled) "Turned on" else "Turned off",
                    ok = health.gpsEnabled,
                    actionLabel = if (!health.gpsEnabled) "Turn on" else null,
                    onAction = { openSettings(context, Settings.ACTION_LOCATION_SOURCE_SETTINGS) },
                )
                RowDivider(Modifier.padding(horizontal = 8.dp))
                DiagRow(
                    icon = Icons.Rounded.LocationOn,
                    title = "Location access",
                    detail = when {
                        health.locationGranted && health.backgroundLocationGranted -> "Always allowed"
                        health.locationGranted -> "While using app — pick Allow all the time in Permissions > Location"
                        else -> "Permission needed"
                    },
                    ok = health.locationGranted && health.backgroundLocationGranted,
                    actionLabel = if (!health.locationGranted || !health.backgroundLocationGranted) "Allow" else null,
                    onAction = { openAppDetails(context) },
                )
                RowDivider(Modifier.padding(horizontal = 8.dp))
                DiagRow(
                    icon = Icons.Rounded.Notifications,
                    title = "Notifications",
                    detail = if (health.notificationsGranted) "Allowed" else "Silenced by system",
                    ok = health.notificationsGranted,
                    actionLabel = if (!health.notificationsGranted) "Fix" else null,
                    onAction = { openNotificationSettings(context) },
                )
                RowDivider(Modifier.padding(horizontal = 8.dp))
                DiagRow(
                    icon = Icons.Rounded.BatteryChargingFull,
                    title = "Battery optimization",
                    detail = if (health.ignoringBatteryOptimizations) "Unrestricted (best)" else "Restricted — may pause updates",
                    ok = health.ignoringBatteryOptimizations,
                    actionLabel = if (!health.ignoringBatteryOptimizations) "Fix" else null,
                    onAction = { requestIgnoreBatteryOptimizations(context) },
                )
            }

            Spacer(Modifier.height(18.dp))
            GlowButton(
                text = if (refreshing) "Syncing…" else if (health.pendingOutboxCount > 0) "Send queued & sync" else "Sync now",
                onClick = { vm.flushOutboxAndRefresh() },
                loading = refreshing,
                icon = Icons.Rounded.Refresh,
            )
        }
    }
}

@Composable
private fun DiagRow(
    icon: ImageVector,
    title: String,
    detail: String,
    ok: Boolean,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = CloserThemeDefaults.colors
    val tint = if (ok) c.mint else c.amber
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
    ) {
        IconTile(icon = icon, tint = tint, size = 36.dp, iconSize = 18.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
            Text(detail, fontSize = 12.sp, color = c.textSecondary, lineHeight = 16.sp)
        }
        if (actionLabel != null && onAction != null) {
            GhostButton(
                text = actionLabel,
                onClick = onAction,
                contentColor = c.roseSoft,
            )
        } else if (ok) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = "OK", tint = c.mint, modifier = Modifier.size(18.dp))
        }
    }
}

internal fun openAppDetails(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    )
    runCatching { context.startActivity(intent) }
}

internal fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    runCatching { context.startActivity(intent) }.onFailure { openAppDetails(context) }
}

private fun openSettings(context: Context, action: String) {
    runCatching { context.startActivity(Intent(action)) }.onFailure { openAppDetails(context) }
}

@SuppressLint("BatteryLife")
internal fun requestIgnoreBatteryOptimizations(context: Context) {
    val direct = Intent(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Uri.parse("package:${context.packageName}"),
    )
    runCatching { context.startActivity(direct) }
        .onFailure { openSettings(context, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS) }
}
