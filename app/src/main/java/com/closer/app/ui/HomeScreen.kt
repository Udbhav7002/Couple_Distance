package com.closer.app.ui

import android.widget.Toast
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.closer.app.data.CoupleState
import com.closer.app.data.ShareMode
import com.closer.app.data.SnapshotStore
import com.closer.app.location.ConnectionHealth
import com.closer.app.location.DistanceMath
import com.closer.app.location.OverallHealth
import com.closer.app.ui.components.AmbientGlassBackground
import com.closer.app.ui.components.CircleIconButton
import com.closer.app.ui.components.CloserCard
import com.closer.app.ui.components.CloserMark
import com.closer.app.ui.components.Eyebrow
import com.closer.app.ui.components.FrostedButton
import com.closer.app.ui.components.GhostButton
import com.closer.app.ui.components.GlowButton
import com.closer.app.ui.components.PulseDot
import com.closer.app.ui.components.Reveal
import com.closer.app.ui.components.SpectaclesVisual
import com.closer.app.ui.components.StylizedCodeDisplay
import com.closer.app.ui.components.shareCoupleInvite
import com.closer.app.ui.theme.CloserThemeDefaults
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: AppViewModel) {
    val c = CloserThemeDefaults.colors
    val couple by vm.couple.collectAsState()
    val hasPairing by vm.hasPairing.collectAsState()
    val refreshing by vm.refreshing.collectAsState()
    val mode by vm.mode.collectAsState()
    val widgetPromptDismissed by vm.widgetPromptDismissed.collectAsState()
    val error by vm.lastError.collectAsState()
    val notice by vm.statusNotice.collectAsState()
    val health by vm.connectionHealth.collectAsState()
    val availableUpdate by vm.availableUpdate.collectAsState()
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showDiagnostics by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(error, showSettings, showDiagnostics) {
        val message = error
        if (!showSettings && !showDiagnostics && message != null) {
            snackbarHostState.showSnackbar(message)
            vm.clearError()
        }
    }

    LaunchedEffect(notice, showSettings, showDiagnostics) {
        val msg = notice
        if (!showSettings && !showDiagnostics && msg != null) {
            snackbarHostState.showSnackbar(msg)
            vm.clearNotice()
        }
    }

    AmbientGlassBackground {
        Box(modifier = Modifier.fillMaxSize()) {
            val state = couple
            val pullState = rememberPullToRefreshState()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                HomeHeader(
                    health = health,
                    onDiagnostics = {
                        vm.refreshDiagnostics()
                        showDiagnostics = true
                    },
                    onSettings = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        showSettings = true
                    },
                )
                PullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = { vm.refresh() },
                    state = pullState,
                    modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
                    indicator = {
                        PullToRefreshDefaults.Indicator(
                            state = pullState,
                            isRefreshing = refreshing,
                            modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp),
                            containerColor = c.surfaceRaised,
                            color = c.roseSoft,
                        )
                    },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp),
                    ) {
                        val update = availableUpdate
                        if (update != null) {
                            UpdateAvailableBanner(
                                version = update.version,
                                onUpdate = { vm.openUpdate(update) },
                                onLater = { vm.dismissUpdate() },
                            )
                            Spacer(Modifier.height(14.dp))
                        }
                        when {
                            hasPairing == false -> NotPairedContent(vm)
                            state == null -> ConnectingContent(vm, refreshing)
                            state.partner == null -> WaitingContent(vm, state)
                            else -> PairedContent(
                                vm = vm,
                                state = state,
                                partner = state.partner,
                                refreshing = refreshing,
                                mode = mode,
                                widgetPromptDismissed = widgetPromptDismissed,
                            )
                        }
                        Spacer(Modifier.height(26.dp))
                        TrustFooter()
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) { data ->
                CloserSnackbar(message = data.visuals.message)
            }
        }
    }

    if (showSettings) {
        SettingsSheet(
            vm = vm,
            onOpenDiagnostics = {
                showSettings = false
                vm.refreshDiagnostics()
                showDiagnostics = true
            },
            onDismiss = { showSettings = false },
        )
    }

    if (showDiagnostics) {
        DiagnosticsSheet(vm = vm, onDismiss = { showDiagnostics = false })
    }
}

@Composable
private fun CloserSnackbar(message: String) {
    val c = CloserThemeDefaults.colors
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.snackbarBg)
            .border(1.dp, c.strokeStrong, shape)
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Text(
            text = message,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
private fun UpdateAvailableBanner(
    version: String,
    onUpdate: () -> Unit,
    onLater: () -> Unit,
) {
    val c = CloserThemeDefaults.colors
    CloserCard(modifier = Modifier.fillMaxWidth(), accent = true, contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon = Icons.Rounded.SystemUpdate, tint = c.roseSoft, size = 38.dp, iconSize = 19.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Update available · v$version",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                )
                Text(
                    text = "Tap Update to download the latest APK",
                    fontSize = 12.sp,
                    color = c.textSecondary,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton(
                text = "Later",
                onClick = onLater,
                contentColor = c.textSecondary,
                modifier = Modifier.weight(1f),
            )
            GlowButton(
                text = "Update",
                onClick = onUpdate,
                icon = Icons.Rounded.SystemUpdate,
                height = 44.dp,
                modifier = Modifier.weight(1.3f),
            )
        }
    }
}

@Composable
private fun HomeHeader(
    health: ConnectionHealth,
    onDiagnostics: () -> Unit,
    onSettings: () -> Unit,
) {
    val c = CloserThemeDefaults.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 14.dp, top = 10.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CloserMark(size = 28.dp)
        Spacer(Modifier.width(9.dp))
        Text(
            text = "Closer",
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.7).sp,
            color = c.textPrimary,
        )
        Spacer(Modifier.weight(1f))
        HealthPill(health = health, onClick = onDiagnostics)
        Spacer(Modifier.width(10.dp))
        CircleIconButton(
            icon = Icons.Rounded.Settings,
            contentDescription = "Open settings",
            onClick = onSettings,
        )
    }
}

@Composable
private fun HealthPill(health: ConnectionHealth, onClick: () -> Unit) {
    val c = CloserThemeDefaults.colors
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    val (label, dotColor, pulsing) = when (health.overall) {
        OverallHealth.GOOD -> Triple("Connected", c.mint, true)
        OverallHealth.SYNCING -> Triple("Syncing", c.amber, true)
        OverallHealth.OFFLINE -> Triple("Offline", c.danger, false)
        OverallHealth.ACTION_NEEDED -> Triple("Setup", c.amber, false)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(shape)
            .background(c.chipSurface)
            .border(1.dp, c.stroke, shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = "Open connection diagnostics",
                onClick = onClick,
            )
            .height(36.dp)
            .padding(start = 6.dp, end = 12.dp),
    ) {
        PulseDot(color = dotColor, size = 6.dp, pulsing = pulsing)
        Spacer(Modifier.width(1.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary, maxLines = 1)
    }
}

@Composable
internal fun TrustFooter() {
    val c = CloserThemeDefaults.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Lock, contentDescription = null, tint = c.textTertiary, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = "Private to you two · No location history",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = c.textTertiary,
        )
    }
}

@Composable
private fun WaitingContent(vm: AppViewModel, state: CoupleState) {
    val c = CloserThemeDefaults.colors
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2000)
            copied = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Reveal(delayMillis = 0) {
            CloserCard(modifier = Modifier.fillMaxWidth(), accent = true, contentPadding = 18.dp) {
                SpectaclesVisual(
                    myInitial = state.me.initial,
                    partnerInitial = "?",
                    myColorIndex = state.me.colorIndex,
                    partnerColorIndex = 5,
                    myAvatarId = state.me.avatarId,
                    distanceText = "",
                    nearby = false,
                    refreshing = false,
                    partnerWaiting = true,
                    showBead = false,
                    myLabel = "You",
                    partnerLabel = "Your partner",
                    modifier = Modifier.fillMaxWidth().height(134.dp),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Bring them closer",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.6).sp,
                    color = c.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Send your pairing code. The moment they enter it, your live distance lights up here.",
                    fontSize = 14.sp,
                    color = c.textSecondary,
                    textAlign = TextAlign.Center,
                    lineHeight = 21.sp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                )
            }
        }

        Reveal(delayMillis = 80) {
            CloserCard(modifier = Modifier.fillMaxWidth(), contentPadding = 20.dp) {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Eyebrow("Your pairing code")
                    Spacer(Modifier.height(14.dp))
                    StylizedCodeDisplay(code = state.code)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = c.textTertiary, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Code stays open for 24 hours", fontSize = 12.sp, color = c.textTertiary)
                    }
                    Spacer(Modifier.height(20.dp))
                    GlowButton(
                        text = "Share code",
                        onClick = { shareCoupleInvite(context, state.code) },
                        icon = Icons.Rounded.Share,
                    )
                    Spacer(Modifier.height(10.dp))
                    FrostedButton(
                        text = if (copied) "Code copied" else "Copy code",
                        onClick = {
                            clipboard.setText(AnnotatedString(state.code))
                            copied = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            Toast.makeText(context, "Code copied", Toast.LENGTH_SHORT).show()
                        },
                        icon = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        tint = if (copied) c.mintSoft else c.textPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun NotPairedContent(vm: AppViewModel) {
    val c = CloserThemeDefaults.colors
    Reveal(delayMillis = 0) {
        CloserCard(modifier = Modifier.fillMaxWidth(), accent = true, contentPadding = 18.dp) {
            SpectaclesVisual(
                myInitial = "?",
                partnerInitial = "?",
                myColorIndex = 0,
                partnerColorIndex = 5,
                distanceText = "",
                nearby = false,
                refreshing = false,
                partnerWaiting = true,
                showBead = false,
                modifier = Modifier.fillMaxWidth().height(124.dp),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Your link is missing",
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.6).sp,
                color = c.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "This device isn't paired with anyone right now. Pair again to get back to your person.",
                fontSize = 14.sp,
                color = c.textSecondary,
                textAlign = TextAlign.Center,
                lineHeight = 21.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(20.dp))
            GlowButton(
                text = "Pair again",
                onClick = { vm.repairPairing() },
                icon = Icons.Rounded.Favorite,
            )
        }
    }
}

@Composable
private fun ConnectingContent(vm: AppViewModel, refreshing: Boolean) {
    val c = CloserThemeDefaults.colors
    val context = LocalContext.current
    val cached = remember { SnapshotStore(context).load() }
    val myInitial = if (cached.paired) cached.myInitial else "…"
    val partnerInitial = if (cached.paired) cached.partnerInitial else "?"
    val distanceM = if (cached.paired) cached.distanceM else null

    Reveal(delayMillis = 0) {
        CloserCard(modifier = Modifier.fillMaxWidth(), contentPadding = 18.dp) {
            SpectaclesVisual(
                myInitial = myInitial,
                partnerInitial = partnerInitial,
                myColorIndex = cached.myColorIndex,
                partnerColorIndex = cached.partnerColorIndex,
                myAvatarId = cached.myAvatarId,
                partnerAvatarId = cached.partnerAvatarId,
                distanceText = distanceM?.let { DistanceMath.formatDistance(it) } ?: "connecting",
                nearby = cached.nearby,
                refreshing = true,
                makingTracks = true,
                partnerWaiting = !com.closer.app.location.LiveModeService.hasCachedPartner(cached),
                myLabel = "You",
                partnerLabel = cached.partnerName.ifBlank { "Partner" },
                partnerDimmed = cached.paused,
                modifier = Modifier.fillMaxWidth().height(140.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Catching up",
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
                color = c.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Fetching the latest distance. Cached coordinates stay ready if you're offline.",
                fontSize = 13.sp,
                color = c.textSecondary,
                textAlign = TextAlign.Center,
                lineHeight = 19.sp,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(18.dp))
            GlowButton(
                text = if (refreshing) "Connecting…" else "Retry refresh",
                onClick = { vm.refresh() },
                loading = refreshing,
                icon = Icons.Rounded.Refresh,
            )
        }
    }
}
