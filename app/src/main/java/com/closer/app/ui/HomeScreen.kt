package com.closer.app.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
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
import com.closer.app.location.DistanceMath
import com.closer.app.ui.components.AmbientGlassBackground
import com.closer.app.ui.components.CircleIconButton
import com.closer.app.ui.components.CloserCard
import com.closer.app.ui.components.CloserMark
import com.closer.app.ui.components.Eyebrow
import com.closer.app.ui.components.FrostedButton
import com.closer.app.ui.components.GlowButton
import com.closer.app.ui.components.PulseDot
import com.closer.app.ui.components.Reveal
import com.closer.app.ui.components.SpectaclesVisual
import com.closer.app.ui.components.StylizedCodeDisplay
import com.closer.app.ui.components.shareCoupleInvite
import com.closer.app.ui.theme.CloserColors
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: AppViewModel) {
    val couple by vm.couple.collectAsState()
    val hasPairing by vm.hasPairing.collectAsState()
    val refreshing by vm.refreshing.collectAsState()
    val mode by vm.mode.collectAsState()
    val error by vm.lastError.collectAsState()
    var showSettings by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(error, showSettings) {
        // Errors raised by the settings sheet are shown inline there; once it
        // closes (or for any other error), surface them as a Home snackbar.
        val message = error
        if (!showSettings && message != null) {
            snackbarHostState.showSnackbar(message)
            vm.clearError()
        }
    }

    AmbientGlassBackground {
        Box(modifier = Modifier.fillMaxSize()) {
            val pullState = rememberPullToRefreshState()
            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = { vm.refresh() },
                state = pullState,
                modifier = Modifier.fillMaxSize(),
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = pullState,
                        isRefreshing = refreshing,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = 8.dp),
                        containerColor = CloserColors.SurfaceRaised,
                        color = CloserColors.RoseSoft,
                    )
                },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .statusBarsPadding(),
                ) {
                    val state = couple
                    HomeHeader(
                        paired = hasPairing == true && state?.partner != null,
                        mode = mode,
                        onSettings = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            showSettings = true
                        },
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    ) {
                        when {
                            hasPairing == false -> NotPairedContent(vm)
                            state == null -> ConnectingContent(vm, refreshing)
                            state.partner == null -> WaitingContent(vm, state)
                            else -> PairedContent(vm, state, state.partner, refreshing, mode)
                        }
                        Spacer(Modifier.height(26.dp))
                        TrustFooter()
                        Spacer(Modifier.navigationBarsPadding().height(24.dp))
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
        SettingsSheet(vm) { showSettings = false }
    }
}

@Composable
private fun CloserSnackbar(message: String) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xF21B1F2A))
            .border(1.dp, CloserColors.StrokeStrong, shape)
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Text(
            text = message,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = CloserColors.TextPrimary,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
private fun HomeHeader(
    paired: Boolean,
    mode: ShareMode,
    onSettings: () -> Unit,
) {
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
            color = CloserColors.TextPrimary,
        )
        Spacer(Modifier.weight(1f))
        if (paired) {
            ModeChip(mode = mode)
            Spacer(Modifier.width(10.dp))
        }
        CircleIconButton(
            icon = Icons.Rounded.Settings,
            contentDescription = "Open settings",
            onClick = onSettings,
        )
    }
}

@Composable
private fun ModeChip(mode: ShareMode) {
    val shape = RoundedCornerShape(50)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(shape)
            .background(Color(0xCC161922))
            .border(1.dp, CloserColors.Stroke, shape)
            .height(36.dp)
            .padding(start = 8.dp, end = 12.dp),
    ) {
        if (mode == ShareMode.LIVE) {
            PulseDot(color = CloserColors.Mint, size = 6.dp)
            Spacer(Modifier.width(1.dp))
        } else {
            Icon(
                imageVector = Icons.Rounded.Eco,
                contentDescription = null,
                tint = CloserColors.MintSoft,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = if (mode == ShareMode.LIVE) "Live" else "Eco",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = CloserColors.TextPrimary,
            maxLines = 1,
        )
    }
}

@Composable
internal fun TrustFooter() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = null,
            tint = CloserColors.TextTertiary,
            modifier = Modifier.size(12.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "Sealed end-to-end · No location history",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = CloserColors.TextTertiary,
        )
    }
}

@Composable
private fun WaitingContent(vm: AppViewModel, state: CoupleState) {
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
                    color = CloserColors.TextPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Share your private code or invite link. The moment they join, your live distance appears right here.",
                    fontSize = 14.sp,
                    color = CloserColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    lineHeight = 21.sp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                )
            }
        }

        Reveal(delayMillis = 80) {
            CloserCard(modifier = Modifier.fillMaxWidth(), contentPadding = 20.dp) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Eyebrow("Your pairing code")
                    Spacer(Modifier.height(14.dp))
                    StylizedCodeDisplay(code = state.code)
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = CloserColors.TextTertiary,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Code expires 24 hours after creation",
                            fontSize = 12.sp,
                            color = CloserColors.TextTertiary,
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    GlowButton(
                        text = "Share invite link",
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
                        tint = if (copied) CloserColors.MintSoft else CloserColors.TextPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun NotPairedContent(vm: AppViewModel) {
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
                color = CloserColors.TextPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "This device isn't paired with anyone right now. Pair again to get back to your person.",
                fontSize = 14.sp,
                color = CloserColors.TextSecondary,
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
                distanceText = distanceM?.let { DistanceMath.formatDistance(it) } ?: "connecting",
                nearby = cached.nearby,
                refreshing = true,
                makingTracks = true,
                partnerWaiting = !cached.paired,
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
                color = CloserColors.TextPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Fetching the latest distance. Cached coordinates are kept if you're offline.",
                fontSize = 13.sp,
                color = CloserColors.TextSecondary,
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
