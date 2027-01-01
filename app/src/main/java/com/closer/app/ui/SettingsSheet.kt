package com.closer.app.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.closer.app.backend.AuthState
import com.closer.app.data.AppThemeMode
import com.closer.app.location.DistanceMath
import com.closer.app.ui.components.AvatarBadgePicker
import com.closer.app.ui.components.CircleIconButton
import com.closer.app.ui.components.CloserCard
import com.closer.app.ui.components.CloserSwitch
import com.closer.app.ui.components.CloserTextField
import com.closer.app.ui.components.ColorSwatchRow
import com.closer.app.ui.components.Eyebrow
import com.closer.app.ui.components.FrostedButton
import com.closer.app.ui.components.GhostButton
import com.closer.app.ui.components.GlowButton
import com.closer.app.ui.components.LensAvatar
import com.closer.app.ui.components.SegmentedOptions
import com.closer.app.ui.components.SpectaclesVisual
import com.closer.app.ui.theme.CloserThemeDefaults
import com.closer.app.ui.theme.Palette

private val QUIET_OPTIONS = listOf(
    (0 to 0) to "Off",
    (23 to 7) to "23–7",
    (22 to 8) to "22–8",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    vm: AppViewModel,
    onOpenDiagnostics: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val c = CloserThemeDefaults.colors
    val name by vm.myName.collectAsState()
    val color by vm.myColorIndex.collectAsState()
    val avatarId by vm.myAvatarId.collectAsState()
    val themeMode by vm.themeMode.collectAsState()
    val authState by vm.authState.collectAsState()
    val nearAlerts by vm.nearAlerts.collectAsState()
    val quietFrom by vm.quietFrom.collectAsState()
    val quietTo by vm.quietTo.collectAsState()
    val couple by vm.couple.collectAsState()
    val health by vm.connectionHealth.collectAsState()
    val availableUpdate by vm.availableUpdate.collectAsState()
    val checkingUpdate by vm.checkingUpdate.collectAsState()

    var editName by rememberSaveable { mutableStateOf(name) }
    var editColor by rememberSaveable { mutableIntStateOf(color) }
    var editAvatar by rememberSaveable { mutableStateOf(avatarId) }
    var confirmUnpair by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }

    val error by vm.lastError.collectAsState()
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dirty = editName.trim() != name || editColor != color || editAvatar != avatarId
    androidx.compose.runtime.LaunchedEffect(name, color, avatarId) {
        if (!dirty) {
            editName = name
            editColor = color
            editAvatar = avatarId
        }
    }
    val accent = Palette.accent(editColor)

    val saveProfile: () -> Unit = {
        val cleanName = editName.trim()
        if (cleanName.isNotEmpty()) {
            keyboard?.hide()
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            editName = cleanName
            vm.updateProfile(cleanName, editColor, editAvatar) { ok ->
                if (ok) Toast.makeText(context, "Profile saved", Toast.LENGTH_SHORT).show()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!deleting) onDismiss() },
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
                .imePadding(),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(c.strokeStrong),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Settings", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.7).sp, color = c.textPrimary)
                        Spacer(Modifier.height(2.dp))
                        Text("Make Closer feel like yours", fontSize = 13.sp, color = c.textSecondary)
                    }
                    CircleIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Close settings",
                        onClick = onDismiss,
                        size = 42.dp,
                        iconSize = 19.dp,
                    )
                }
                Spacer(Modifier.height(12.dp))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 6.dp, bottom = 26.dp),
            ) {

            // ---- Appearance / Dual Theme ----
            Eyebrow("Appearance", color = c.textTertiary, modifier = Modifier.padding(start = 4.dp))
            Spacer(Modifier.height(9.dp))
            CloserCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(icon = Icons.Rounded.Palette, tint = c.roseSoft, size = 38.dp, iconSize = 19.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Theme & widget style", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                        Text("Syncs Blush light or Afterglow dark across app & widgets", fontSize = 12.sp, color = c.textSecondary, lineHeight = 16.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                SegmentedOptions(
                    options = AppThemeMode.entries.map { it to it.label },
                    selected = themeMode,
                    onSelect = { vm.setThemeMode(it) },
                    accent = c.roseDeep,
                )
            }

            Spacer(Modifier.height(18.dp))

            // ---- Widget card with live preview ----
            val partner = couple?.partner
            val myLoc = couple?.me?.lastLocation
            val theirLoc = partner?.lastLocation
            val distance = if (myLoc != null && theirLoc != null) {
                DistanceMath.haversineM(myLoc.point, theirLoc.point)
            } else null
            val radius = couple?.radiusM ?: 200
            CloserCard(modifier = Modifier.fillMaxWidth(), accent = true, contentPadding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(icon = Icons.Rounded.Widgets, tint = c.roseSoft, size = 38.dp, iconSize = 19.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Home screen widget", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                        Text("Matches your chosen theme automatically", fontSize = 12.sp, color = c.textSecondary)
                    }
                }
                Spacer(Modifier.height(14.dp))
                val previewShape = RoundedCornerShape(22.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(previewShape)
                        .background(Brush.verticalGradient(listOf(c.heroTop, c.heroBottom)))
                        .border(1.dp, c.stroke, previewShape)
                        .padding(vertical = 8.dp),
                ) {
                    SpectaclesVisual(
                        myInitial = editName.ifBlank { name.ifBlank { "?" } },
                        partnerInitial = partner?.initial ?: "?",
                        myColorIndex = editColor,
                        partnerColorIndex = partner?.colorIndex ?: 5,
                        myAvatarId = editAvatar,
                        partnerAvatarId = partner?.avatarId,
                        partnerBatteryPct = partner?.battery,
                        partnerIsCharging = partner?.charging,
                        distanceText = distance?.let { DistanceMath.formatDistance(it) } ?: "no fix",
                        nearby = distance != null && distance <= radius,
                        refreshing = false,
                        partnerWaiting = partner == null,
                        showBead = partner != null,
                        myLabel = "You",
                        partnerLabel = partner?.name?.ifBlank { "Partner" } ?: "Your partner",
                        partnerDimmed = partner != null && !partner.sharingOn,
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                    )
                }
                Spacer(Modifier.height(14.dp))
                FrostedButton(
                    text = "Add widget to home screen",
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (!vm.pinWidget()) {
                            Toast.makeText(context, "This launcher doesn't support pinning widgets", Toast.LENGTH_SHORT).show()
                        }
                    },
                    icon = Icons.Rounded.Widgets,
                    height = 50.dp,
                    tint = c.roseSoft,
                )
            }

            Spacer(Modifier.height(22.dp))

            // ---- Profile card ----
            Eyebrow("Your profile", color = c.textTertiary, modifier = Modifier.padding(start = 4.dp))
            Spacer(Modifier.height(9.dp))
            CloserCard(modifier = Modifier.fillMaxWidth(), contentPadding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LensAvatar(initial = editName.ifBlank { "?" }, colorIndex = editColor, avatarId = editAvatar, size = 52.dp, glow = true)
                    Spacer(Modifier.width(13.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(editName.ifBlank { "Your name" }, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${accent.name} lenses · how your partner sees you", fontSize = 12.sp, color = c.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.height(16.dp))
                CloserTextField(
                    value = editName,
                    onValueChange = {
                        editName = it.take(20)
                        if (error != null) vm.clearError()
                    },
                    label = "Display name",
                    placeholder = "What should they call you?",
                    accent = accent.start,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (dirty) saveProfile() }),
                )
                Spacer(Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Lens color", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.textSecondary, modifier = Modifier.weight(1f))
                    Box(modifier = Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(Brush.linearGradient(listOf(accent.start, accent.end))))
                    Spacer(Modifier.width(6.dp))
                    Text(accent.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                }
                Spacer(Modifier.height(10.dp))
                ColorSwatchRow(
                    selectedIndex = editColor,
                    onSelect = {
                        editColor = it
                        if (error != null) vm.clearError()
                    },
                    maxSwatchSize = 42.dp,
                )
                Spacer(Modifier.height(16.dp))
                Text("Lens badge", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.textSecondary)
                Spacer(Modifier.height(10.dp))
                AvatarBadgePicker(
                    name = editName,
                    colorIndex = editColor,
                    selectedAvatarId = editAvatar,
                    onSelect = { editAvatar = it },
                )
                Spacer(Modifier.height(18.dp))
                GlowButton(
                    text = "Save profile",
                    onClick = saveProfile,
                    enabled = dirty && editName.trim().isNotEmpty(),
                    icon = Icons.Rounded.Check,
                    height = 52.dp,
                )
                AnimatedVisibility(
                    visible = error != null,
                    enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                    exit = fadeOut(tween(120)) + shrinkVertically(tween(160)),
                ) {
                    val message = error.orEmpty()
                    if (message.isNotEmpty()) {
                        Column {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = message,
                                color = c.dangerSoft,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(22.dp))

            // ---- Alerts & diagnostics ----
            Eyebrow("Alerts & reliability", color = c.textTertiary, modifier = Modifier.padding(start = 4.dp))
            Spacer(Modifier.height(9.dp))
            CloserCard(modifier = Modifier.fillMaxWidth(), contentPadding = 18.dp) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = nearAlerts,
                            role = Role.Switch,
                            onValueChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                vm.setNearAlerts(it)
                            },
                        ),
                ) {
                    IconTile(icon = Icons.Rounded.NotificationsActive, tint = c.roseSoft, size = 38.dp, iconSize = 19.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Nearby alerts", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                        Text("A sweet nudge when you're close", fontSize = 12.sp, color = c.textSecondary)
                    }
                    Spacer(Modifier.width(10.dp))
                    CloserSwitch(checked = nearAlerts, onCheckedChange = null)
                }

                AnimatedVisibility(visible = nearAlerts) {
                    Column {
                        Spacer(Modifier.height(16.dp))
                        RowDivider()
                        Spacer(Modifier.height(16.dp))
                        Text("Quiet hours", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                        Text("Silence nudges and nearby alerts while you sleep.", fontSize = 12.sp, color = c.textSecondary)
                        Spacer(Modifier.height(12.dp))
                        SegmentedOptions(
                            options = QUIET_OPTIONS,
                            selected = quietFrom to quietTo,
                            onSelect = { (from, to) -> vm.setQuietHours(from, to) },
                            accent = c.roseDeep,
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                RowDivider()
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = LocalIndication.current,
                            onClick = onOpenDiagnostics,
                        )
                        .padding(vertical = 6.dp),
                ) {
                    IconTile(icon = Icons.Rounded.HealthAndSafety, tint = c.mint, size = 38.dp, iconSize = 19.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Connection diagnostics", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                        Text("${health.overall.label} · ${health.linkState.label}", fontSize = 12.sp, color = c.textSecondary)
                    }
                    Text("Open", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.roseSoft)
                }
            }

            Spacer(Modifier.height(22.dp))

            // ---- Account hygiene: Sign out, Unpair, Delete account ----
            Eyebrow("Account", color = c.textTertiary, modifier = Modifier.padding(start = 4.dp))
            Spacer(Modifier.height(9.dp))
            CloserCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                val signedInUser = (authState as? AuthState.SignedIn)?.user
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(icon = Icons.Rounded.AccountCircle, tint = c.violetSoft, size = 38.dp, iconSize = 20.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = signedInUser?.email ?: "Ready on this phone",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = signedInUser?.provider?.label?.let { "Signed in with $it" }
                                ?: if (vm.firebaseAvailable) "Sign in to back up your pair" else "Just you and your partner · No account needed",
                            fontSize = 12.sp,
                            color = c.textSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                FrostedButton(
                    text = when {
                        signedInUser != null -> "Sign out"
                        vm.firebaseAvailable -> "Sign in"
                        else -> "Back to welcome"
                    },
                    onClick = {
                        if (signedInUser != null) vm.signOut() else vm.openSignInFromGuest()
                        onDismiss()
                    },
                    icon = Icons.AutoMirrored.Rounded.Logout,
                    height = 48.dp,
                )
            }

            Spacer(Modifier.height(16.dp))

            if (confirmUnpair) {
                ConfirmDangerCard(
                    title = "Unpair with your partner?",
                    body = "This removes your pairing link on this phone and resets the widget. You'll need a new code to link again.",
                    confirmLabel = "Unpair",
                    busy = false,
                    onCancel = { confirmUnpair = false },
                    onConfirm = {
                        vm.unpair()
                        onDismiss()
                    },
                )
            } else {
                GhostButton(
                    text = "Unpair couple…",
                    onClick = { confirmUnpair = true; confirmDelete = false },
                    icon = Icons.Rounded.DeleteOutline,
                    contentColor = c.dangerSoft,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(4.dp))

            if (confirmDelete) {
                ConfirmDangerCard(
                    title = "Delete your account?",
                    body = "Removes your account, profile, and pairing data permanently. You may need to sign in again first for security.",
                    confirmLabel = "Delete forever",
                    busy = deleting,
                    errorText = error,
                    onCancel = { if (!deleting) confirmDelete = false },
                    onConfirm = {
                        deleting = true
                        vm.deleteAccount { ok ->
                            deleting = false
                            if (ok) onDismiss()
                        }
                    },
                )
            } else {
                GhostButton(
                    text = "Delete account…",
                    onClick = { confirmDelete = true; confirmUnpair = false },
                    icon = Icons.Rounded.DeleteForever,
                    contentColor = c.dangerSoft,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(14.dp))

            // ---- App updates ----
            CloserCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                val update = availableUpdate
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(icon = Icons.Rounded.SystemUpdate, tint = if (update != null) c.roseSoft else c.violetSoft, size = 38.dp, iconSize = 19.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (update != null) "Update available · v${update.version}" else "Closer v${com.closer.app.BuildConfig.VERSION_NAME}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.textPrimary,
                        )
                        Text(
                            text = if (update != null) "Tap below to get the latest release" else "Checks GitHub Releases automatically",
                            fontSize = 12.sp,
                            color = c.textSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (update != null) {
                    GlowButton(
                        text = "Download v${update.version}",
                        onClick = { vm.openUpdate(update) },
                        icon = Icons.Rounded.SystemUpdate,
                        height = 46.dp,
                    )
                } else {
                    FrostedButton(
                        text = if (checkingUpdate) "Checking…" else "Check for updates",
                        enabled = !checkingUpdate,
                        onClick = {
                            vm.checkForUpdates { msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        },
                        height = 46.dp,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            TrustFooter()
            }
        }
    }
}

@Composable
private fun ConfirmDangerCard(
    title: String,
    body: String,
    confirmLabel: String,
    busy: Boolean,
    errorText: String? = null,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val c = CloserThemeDefaults.colors
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(c.dangerSurfaceTop, c.dangerSurfaceBottom)))
            .border(1.dp, c.danger.copy(alpha = 0.42f), shape)
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon = Icons.Rounded.WarningAmber, tint = c.dangerSoft, size = 38.dp, iconSize = 19.dp)
            Spacer(Modifier.width(12.dp))
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.dangerSoft)
        }
        Spacer(Modifier.height(10.dp))
        Text(body, fontSize = 13.sp, color = c.textSecondary, lineHeight = 19.sp)
        if (!errorText.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = errorText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = c.dangerSoft,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FrostedButton(text = "Cancel", onClick = onCancel, enabled = !busy, modifier = Modifier.weight(1f), height = 48.dp)
            GlowButton(
                text = confirmLabel,
                onClick = onConfirm,
                loading = busy,
                modifier = Modifier.weight(1f),
                height = 48.dp,
                gradient = Brush.linearGradient(listOf(c.danger, c.dangerSoft)),
            )
        }
    }
}
