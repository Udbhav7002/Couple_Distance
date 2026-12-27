package com.closer.app.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsActive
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
import com.closer.app.location.DistanceMath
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
import com.closer.app.ui.theme.CloserColors
import com.closer.app.ui.theme.Palette

private val QUIET_OPTIONS = listOf(
    (0 to 0) to "Off",
    (23 to 7) to "23–7",
    (22 to 8) to "22–8",
)

/**
 * Settings presented as a calm, dimmed sheet: your identity, the home-screen
 * widget, nearby alerts and the unpair escape hatch. Mirrors every original
 * ViewModel call while adding a live widget preview and dirty-state saving.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(vm: AppViewModel, onDismiss: () -> Unit) {
    val name by vm.myName.collectAsState()
    val color by vm.myColorIndex.collectAsState()
    val nearAlerts by vm.nearAlerts.collectAsState()
    val quietFrom by vm.quietFrom.collectAsState()
    val quietTo by vm.quietTo.collectAsState()
    val couple by vm.couple.collectAsState()

    var editName by remember { mutableStateOf(name) }
    var editColor by remember { mutableIntStateOf(color) }
    var confirmUnpair by remember { mutableStateOf(false) }
    val error by vm.lastError.collectAsState()
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dirty = editName.trim() != name || editColor != color
    val accent = Palette.accent(editColor)

    val saveProfile: () -> Unit = {
        val cleanName = editName.trim()
        if (cleanName.isNotEmpty()) {
            keyboard?.hide()
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            editName = cleanName
            vm.updateProfile(cleanName, editColor)
            Toast.makeText(context, "Profile saved", Toast.LENGTH_SHORT).show()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0B0D13),
        contentColor = CloserColors.TextPrimary,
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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
        ) {
            SheetHandle()
            Spacer(Modifier.height(10.dp))
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Settings",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.7).sp,
                        color = CloserColors.TextPrimary,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Make Closer feel like yours",
                        fontSize = 13.sp,
                        color = CloserColors.TextSecondary,
                    )
                }
                CircleIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close settings",
                    onClick = onDismiss,
                    size = 42.dp,
                    iconSize = 19.dp,
                )
            }

            Spacer(Modifier.height(20.dp))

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
                    IconTile(
                        icon = Icons.Rounded.Widgets,
                        tint = CloserColors.RoseSoft,
                        size = 38.dp,
                        iconSize = 19.dp,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Home screen widget",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CloserColors.TextPrimary,
                        )
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = "Your spectacles, always a glance away",
                            fontSize = 12.sp,
                            color = CloserColors.TextSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                val previewShape = RoundedCornerShape(20.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(previewShape)
                        .background(Brush.verticalGradient(listOf(Color(0xFF191D2A), Color(0xFF0C0E15))))
                        .border(1.dp, CloserColors.Stroke, previewShape)
                        .padding(vertical = 8.dp),
                ) {
                    SpectaclesVisual(
                        myInitial = editName.ifBlank { name.ifBlank { "?" } },
                        partnerInitial = partner?.initial ?: "?",
                        myColorIndex = editColor,
                        partnerColorIndex = partner?.colorIndex ?: 5,
                        distanceText = distance?.let { DistanceMath.formatDistance(it) } ?: "no fix",
                        nearby = distance != null && distance <= radius,
                        refreshing = false,
                        partnerWaiting = partner == null,
                        showBead = partner != null,
                        myLabel = "You",
                        partnerLabel = partner?.name?.ifBlank { "Partner" } ?: "Your partner",
                        partnerDimmed = partner != null && !partner.sharingOn,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                    )
                }
                Spacer(Modifier.height(14.dp))
                FrostedButton(
                    text = "Add widget to home screen",
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (!vm.pinWidget()) {
                            Toast.makeText(
                                context,
                                "This launcher doesn't support pinning widgets",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    icon = Icons.Rounded.Widgets,
                    height = 50.dp,
                    tint = CloserColors.RoseSoft,
                )
            }

            Spacer(Modifier.height(24.dp))

            // ---- Profile card ----
            Eyebrow("Your profile", color = CloserColors.TextTertiary, modifier = Modifier.padding(start = 4.dp))
            Spacer(Modifier.height(9.dp))
            CloserCard(modifier = Modifier.fillMaxWidth(), contentPadding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LensAvatar(
                        initial = editName.ifBlank { "?" },
                        colorIndex = editColor,
                        size = 52.dp,
                        glow = true,
                    )
                    Spacer(Modifier.width(13.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = editName.ifBlank { "Your name" },
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = CloserColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${accent.name} lenses · how your partner sees you",
                            fontSize = 12.sp,
                            color = CloserColors.TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Lens color",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CloserColors.TextSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Brush.linearGradient(listOf(accent.start, accent.end))),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = accent.name,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CloserColors.TextPrimary,
                    )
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
                    Column {
                        Spacer(Modifier.height(10.dp))
                        val message = error.orEmpty()
                        if (message.isNotEmpty()) {
                            Text(
                                text = message,
                                color = CloserColors.DangerSoft,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            // ---- Alerts & quiet hours ----
            Eyebrow("Alerts & quiet hours", color = CloserColors.TextTertiary, modifier = Modifier.padding(start = 4.dp))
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
                    IconTile(
                        icon = Icons.Rounded.NotificationsActive,
                        tint = CloserColors.RoseSoft,
                        size = 38.dp,
                        iconSize = 19.dp,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Nearby alerts",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CloserColors.TextPrimary,
                        )
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = "A gentle nudge when you're close",
                            fontSize = 12.sp,
                            color = CloserColors.TextSecondary,
                            lineHeight = 16.sp,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    CloserSwitch(checked = nearAlerts, onCheckedChange = null)
                }

                AnimatedVisibility(
                    visible = nearAlerts,
                    enter = fadeIn(tween(200)) + expandVertically(tween(260)),
                    exit = fadeOut(tween(140)) + shrinkVertically(tween(200)),
                ) {
                    Column {
                        Spacer(Modifier.height(16.dp))
                        RowDivider()
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "Quiet hours",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CloserColors.TextPrimary,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "Silence nearby alerts while you sleep.",
                            fontSize = 12.sp,
                            color = CloserColors.TextSecondary,
                        )
                        Spacer(Modifier.height(12.dp))
                        SegmentedOptions(
                            options = QUIET_OPTIONS,
                            selected = quietFrom to quietTo,
                            onSelect = { (from, to) -> vm.setQuietHours(from, to) },
                            accent = CloserColors.RoseDeep,
                        )
                    }
                }
            }

            Spacer(Modifier.height(22.dp))

            // ---- Unpair ----
            if (confirmUnpair) {
                val dangerShape = RoundedCornerShape(24.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(dangerShape)
                        .background(Brush.verticalGradient(listOf(Color(0xFF241317), Color(0xFF120C0F))))
                        .border(1.dp, CloserColors.Danger.copy(alpha = 0.42f), dangerShape)
                        .padding(18.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconTile(
                            icon = Icons.Rounded.WarningAmber,
                            tint = CloserColors.DangerSoft,
                            size = 38.dp,
                            iconSize = 19.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Unpair with your partner?",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = CloserColors.DangerSoft,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "This removes the pairing link from this phone. You'll need a new code to connect again, and your widget will reset.",
                        fontSize = 13.sp,
                        color = CloserColors.TextSecondary,
                        lineHeight = 19.sp,
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FrostedButton(
                            text = "Cancel",
                            onClick = { confirmUnpair = false },
                            modifier = Modifier.weight(1f),
                            height = 50.dp,
                        )
                        GlowButton(
                            text = "Unpair",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                vm.unpair()
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f),
                            height = 50.dp,
                            gradient = Brush.linearGradient(
                                listOf(Color(0xFFE5484D), Color(0xFFBE2F35)),
                            ),
                        )
                    }
                }
            } else {
                GhostButton(
                    text = "Unpair couple…",
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        confirmUnpair = true
                    },
                    icon = Icons.Rounded.DeleteOutline,
                    contentColor = CloserColors.DangerSoft,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(16.dp))
            TrustFooter()
        }
    }
}

@Composable
private fun SheetHandle() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .width(42.dp)
                .height(5.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.18f)),
        )
    }
}
