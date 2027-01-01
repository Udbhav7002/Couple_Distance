package com.closer.app.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.closer.app.data.CoupleState
import com.closer.app.data.MemberProfile
import com.closer.app.data.NudgeType
import com.closer.app.data.ShareMode
import com.closer.app.location.DistanceMath
import com.closer.app.location.DistanceMilestone
import com.closer.app.ui.components.CloserCard
import com.closer.app.ui.components.CloserSwitch
import com.closer.app.ui.components.FrostedButton
import com.closer.app.ui.components.GhostButton
import com.closer.app.ui.components.LensAvatar
import com.closer.app.ui.components.Reveal
import com.closer.app.ui.components.SegmentedOptions
import com.closer.app.ui.components.pressScale
import com.closer.app.ui.theme.CloserThemeDefaults
import kotlinx.coroutines.delay

private val RADIUS_OPTIONS = listOf(100 to "100 m", 200 to "200 m", 500 to "500 m")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PairedContent(
    vm: AppViewModel,
    state: CoupleState,
    partner: MemberProfile,
    refreshing: Boolean,
    mode: ShareMode,
    widgetPromptDismissed: Boolean = true,
) {
    val c = CloserThemeDefaults.colors
    val mine = state.me.lastLocation
    val theirs = partner.lastLocation
    val distance = if (mine != null && theirs != null) {
        DistanceMath.haversineM(mine.point, theirs.point)
    } else null
    val bearing = if (mine != null && theirs != null) DistanceMath.bearingDeg(mine.point, theirs.point) else null
    val nearby = distance != null && distance <= state.radiusM
    val milestone = DistanceMilestone.forDistance(distance, state.radiusM)
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val milestonePrefs = remember(context) {
        context.getSharedPreferences("closer_milestones", Context.MODE_PRIVATE)
    }
    val milestoneKey = "highest_${state.coupleId}"

    var lastMilestoneRank by rememberSaveable(state.coupleId) {
        mutableStateOf(milestonePrefs.getInt(milestoneKey, -1))
    }
    var celebrating by remember { mutableStateOf(false) }
    var celebrationToken by remember { mutableIntStateOf(0) }
    LaunchedEffect(state.coupleId, distance, milestone) {
        if (distance == null) return@LaunchedEffect
        val rank = milestone.rank
        val stored = maxOf(lastMilestoneRank, milestonePrefs.getInt(milestoneKey, -1))
        if (rank > stored) {
            if (rank > DistanceMilestone.FAR.rank) {
                celebrating = true
                celebrationToken += 1
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            milestonePrefs.edit().putInt(milestoneKey, rank).apply()
            lastMilestoneRank = rank
        } else if (stored != lastMilestoneRank) {
            lastMilestoneRank = stored
        }
    }
    LaunchedEffect(celebrationToken) {
        if (celebrationToken > 0) {
            delay(2000)
            celebrating = false
        }
    }

    var nowTick by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            nowTick = System.currentTimeMillis()
        }
    }

    var activeNudge by remember { mutableStateOf<NudgeType?>(null) }
    var nudgeBeat by remember { mutableIntStateOf(0) }
    LaunchedEffect(nudgeBeat) {
        if (nudgeBeat > 0) {
            delay(1200)
            activeNudge = null
        }
    }

    val accuracyNote = if (mine != null && theirs != null && distance != null && distance <= 25.0) {
        val worstAcc = maxOf(mine.accuracyM, theirs.accuracyM).toInt()
        if (worstAcc >= 3) "GPS varies ~±$worstAcc m indoors" else null
    } else null

    val makingTracks = refreshing || (mode == ShareMode.LIVE && state.me.sharingOn && partner.sharingOn)

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Reveal(delayMillis = 0) {
            HeroStage(
                myInitial = state.me.initial,
                myColorIndex = state.me.colorIndex,
                myAvatarId = state.me.avatarId,
                partnerInitial = partner.initial,
                partnerColorIndex = partner.colorIndex,
                partnerAvatarId = partner.avatarId,
                partnerName = partner.name.ifBlank { "Partner" },
                partnerBatteryPct = partner.battery,
                partnerIsCharging = partner.charging,
                distanceM = distance,
                nearby = nearby,
                celebrating = celebrating,
                refreshing = refreshing,
                makingTracks = makingTracks,
                milestone = milestone,
                accuracyNote = accuracyNote,
                bearing = bearing,
                mode = mode,
                mySharingOn = state.me.sharingOn,
                partnerSharingOn = partner.sharingOn,
                partnerUpdatedAtMs = theirs?.timestampMs,
                nowMs = nowTick,
                nudgeBeat = nudgeBeat,
                celebrationToken = celebrationToken,
            )
        }

        // Sweet quick-reaction nudge tray
        Reveal(delayMillis = 60) {
            CloserCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Send a sweet nudge",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    if (activeNudge != null) {
                        Text(
                            text = "${activeNudge?.label} sent!",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.roseSoft,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    NudgeType.entries.forEach { type ->
                        NudgeReactionPill(
                            type = type,
                            active = activeNudge == type,
                            enabled = activeNudge == null,
                            onClick = {
                                activeNudge = type
                                nudgeBeat += 1
                                playNudgeHaptic(context, type.hapticPatternMs)
                                vm.sendNudge(type)
                            },
                        )
                    }
                }
            }
        }

        if (!widgetPromptDismissed) {
            Reveal(delayMillis = 80) {
                WidgetPromptCard(
                    onPin = {
                        if (!vm.pinWidget()) {
                            Toast.makeText(context, "Long-press your home screen to add Closer", Toast.LENGTH_SHORT).show()
                        }
                        vm.dismissWidgetPrompt()
                    },
                    onDismiss = { vm.dismissWidgetPrompt() },
                )
            }
        }

        Reveal(delayMillis = 100) {
            FrostedButton(
                text = if (refreshing) "Syncing live distance…" else "Refresh distance",
                onClick = { vm.refresh() },
                enabled = !refreshing,
                icon = Icons.Rounded.Refresh,
                iconSpin = refreshing,
                height = 50.dp,
            )
        }

        Reveal(delayMillis = 140) {
            PresenceCard(state = state, partner = partner, nowMs = nowTick)
        }

        Reveal(delayMillis = 200) {
            SharingCard(
                sharingOn = state.me.sharingOn,
                partnerName = partner.name.ifBlank { "your partner" },
                onToggle = { vm.setSharing(it) },
            )
        }

        Reveal(delayMillis = 260) {
            PreferencesCard(
                radiusM = state.radiusM,
                mode = mode,
                onRadius = { vm.setRadius(it) },
                onMode = { vm.setMode(it) },
            )
        }
    }
}

@Composable
private fun WidgetPromptCard(
    onPin: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = CloserThemeDefaults.colors
    CloserCard(modifier = Modifier.fillMaxWidth(), accent = true, contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon = Icons.Rounded.Widgets, tint = c.roseSoft, size = 40.dp, iconSize = 20.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "See each other at a glance",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                )
                Text(
                    text = "Add the cute widget to your home screen.",
                    fontSize = 12.sp,
                    color = c.textSecondary,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FrostedButton(
                text = "Add widget",
                onClick = onPin,
                icon = Icons.Rounded.Widgets,
                tint = c.roseSoft,
                height = 46.dp,
                modifier = Modifier.weight(1f),
            )
            GhostButton(
                text = "Not now",
                onClick = onDismiss,
                contentColor = c.textTertiary,
            )
        }
    }
}

@Composable
private fun NudgeReactionPill(
    type: NudgeType,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val c = CloserThemeDefaults.colors
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(18.dp)
    val icon = when (type) {
        NudgeType.MISS_YOU -> Icons.Rounded.Favorite
        NudgeType.HUG -> Icons.Rounded.VolunteerActivism
        NudgeType.KISS -> Icons.Rounded.AutoAwesome
        NudgeType.ON_MY_WAY -> Icons.AutoMirrored.Rounded.DirectionsRun
        NudgeType.HEARTBEAT -> Icons.Rounded.MonitorHeart
    }
    val accent = when (type) {
        NudgeType.MISS_YOU -> c.rose
        NudgeType.HUG -> c.coral
        NudgeType.KISS -> c.roseSoft
        NudgeType.ON_MY_WAY -> c.mint
        NudgeType.HEARTBEAT -> c.violet
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .pressScale(interaction, 0.93f)
            .clip(shape)
            .background(
                if (active) accent else accent.copy(alpha = if (c.isDark) 0.16f else 0.12f),
            )
            .border(1.dp, accent.copy(alpha = if (active) 0.9f else 0.34f), shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = "Send ${type.label}",
                onClick = onClick,
            )
            .padding(horizontal = 13.dp, vertical = 10.dp),
    ) {
        Icon(
            imageVector = if (active) Icons.Rounded.FavoriteBorder else icon,
            contentDescription = null,
            tint = if (active) Color.White else accent,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = type.label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (active) Color.White else c.textPrimary,
            maxLines = 1,
        )
    }
}

private fun playNudgeHaptic(context: Context, pattern: LongArray) {
    runCatching {
        val vibrator = if (Build.VERSION.SDK_INT >= 31) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
    }
}

@Composable
private fun PresenceCard(
    state: CoupleState,
    partner: MemberProfile,
    nowMs: Long,
) {
    CloserCard(modifier = Modifier.fillMaxWidth(), contentPadding = 8.dp) {
        PresenceRow(
            name = state.me.name.ifBlank { "You" },
            role = "You",
            initial = state.me.initial,
            colorIndex = state.me.colorIndex,
            avatarId = state.me.avatarId,
            timestampMs = state.me.lastLocation?.timestampMs,
            sharingOn = state.me.sharingOn,
            batteryPct = state.me.battery,
            isCharging = state.me.charging,
            nowMs = nowMs,
            isMe = true,
        )
        RowDivider(Modifier.padding(horizontal = 12.dp))
        PresenceRow(
            name = partner.name.ifBlank { "Partner" },
            role = "Partner",
            initial = partner.initial,
            colorIndex = partner.colorIndex,
            avatarId = partner.avatarId,
            timestampMs = partner.lastLocation?.timestampMs,
            sharingOn = partner.sharingOn,
            batteryPct = partner.battery,
            isCharging = partner.charging,
            nowMs = nowMs,
            isMe = false,
        )
    }
}

@Composable
private fun PresenceRow(
    name: String,
    role: String,
    initial: String,
    colorIndex: Int,
    avatarId: String?,
    timestampMs: Long?,
    sharingOn: Boolean,
    batteryPct: Int?,
    isCharging: Boolean?,
    nowMs: Long,
    isMe: Boolean,
) {
    val c = CloserThemeDefaults.colors
    val fresh = timestampMs != null && nowMs - timestampMs < 15 * 60_000L
    val dotColor = when {
        !sharingOn || timestampMs == null -> c.textTertiary
        fresh -> c.mint
        else -> c.amber
    }
    val battNote = when {
        isCharging == true && batteryPct != null -> " · charging $batteryPct%"
        isCharging == true -> " · charging"
        batteryPct != null && batteryPct in 0..20 -> " · $batteryPct% battery"
        else -> ""
    }
    val statusLine = when {
        !sharingOn -> if (isMe) "Sharing paused — they can't see you" else "Paused sharing their location"
        timestampMs == null -> "Waiting for a location fix"
        isMe -> "Sharing · ${DistanceMath.relativeTime(timestampMs, nowMs)}$battNote"
        fresh -> "Updated ${DistanceMath.relativeTime(timestampMs, nowMs)}$battNote"
        else -> "Last seen ${DistanceMath.relativeTime(timestampMs, nowMs)}$battNote"
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Box {
            LensAvatar(initial = initial, colorIndex = colorIndex, avatarId = avatarId, size = 46.dp, dimmed = !sharingOn)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(15.dp)
                    .clip(CircleShape)
                    .background(c.surface)
                    .padding(3.dp),
            ) {
                Box(modifier = Modifier.fillMaxSize().clip(CircleShape).background(dotColor))
            }
        }
        Spacer(Modifier.width(13.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = name,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (sharingOn) c.textPrimary else c.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(8.dp))
                RoleTag(role, isMe)
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = statusLine,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = c.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RoleTag(role: String, isMe: Boolean) {
    val c = CloserThemeDefaults.colors
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (isMe) c.rose.copy(alpha = 0.14f) else c.field)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text = role,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.3.sp,
            color = if (isMe) c.roseSoft else c.textTertiary,
            maxLines = 1,
        )
    }
}

@Composable
private fun SharingCard(
    sharingOn: Boolean,
    partnerName: String,
    onToggle: (Boolean) -> Unit,
) {
    val c = CloserThemeDefaults.colors
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(28.dp)
    val borderBrush = if (sharingOn) c.cardStrokeBrush else Brush.verticalGradient(
        listOf(c.amber.copy(alpha = 0.48f), c.amber.copy(alpha = 0.10f)),
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.cardBrush)
            .border(1.dp, borderBrush, shape)
            .toggleable(
                value = sharingOn,
                role = Role.Switch,
                onValueChange = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggle(it)
                },
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        IconTile(
            icon = if (sharingOn) Icons.Rounded.MyLocation else Icons.Rounded.LocationOff,
            tint = if (sharingOn) c.roseSoft else c.amber,
            size = 42.dp,
            iconSize = 20.dp,
        )
        Spacer(Modifier.width(13.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (sharingOn) "Sharing your location" else "Location sharing paused",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.textPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (sharingOn) "Only $partnerName can see your live distance" else "Nothing is shared until you turn it back on",
                fontSize = 12.sp,
                color = c.textSecondary,
                lineHeight = 17.sp,
            )
        }
        Spacer(Modifier.width(10.dp))
        CloserSwitch(checked = sharingOn, onCheckedChange = null)
    }
}

@Composable
private fun PreferencesCard(
    radiusM: Int,
    mode: ShareMode,
    onRadius: (Int) -> Unit,
    onMode: (ShareMode) -> Unit,
) {
    val c = CloserThemeDefaults.colors
    CloserCard(modifier = Modifier.fillMaxWidth(), contentPadding = 18.dp) {
        SectionHeader(
            icon = Icons.Rounded.NotificationsActive,
            tint = c.roseSoft,
            title = "Nearby alert radius",
            caption = "You'll both get a sweet nudge when you're closer than this.",
        )
        Spacer(Modifier.height(12.dp))
        SegmentedOptions(options = RADIUS_OPTIONS, selected = radiusM, onSelect = onRadius, accent = c.roseDeep)

        Spacer(Modifier.height(18.dp))
        RowDivider()
        Spacer(Modifier.height(18.dp))

        SectionHeader(
            icon = Icons.Rounded.Bolt,
            tint = c.violetSoft,
            title = "Update mode",
            caption = "Adaptive Live keeps you instantly in sync while saving battery when still.",
        )
        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ModeTile(
                selected = mode == ShareMode.LIVE,
                icon = Icons.Rounded.Bolt,
                accent = c.violetSoft,
                title = "Live",
                subtitle = "Instant & adaptive",
                onClick = { onMode(ShareMode.LIVE) },
                modifier = Modifier.weight(1f),
            )
            ModeTile(
                selected = mode == ShareMode.ECO,
                icon = Icons.Rounded.Eco,
                accent = c.mint,
                title = "Eco",
                subtitle = "On tap + 15 min",
                onClick = { onMode(ShareMode.ECO) },
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = if (mode == ShareMode.LIVE) {
                "Recommended: keeps your distance and nudges instant via a quiet service that powers down when you stay still."
            } else {
                "Extra battery saving: refreshes on tap, on open, and every 15 minutes."
            },
            fontSize = 12.sp,
            color = c.textTertiary,
            lineHeight = 17.sp,
        )
    }
}

@Composable
private fun SectionHeader(icon: ImageVector, tint: Color, title: String, caption: String) {
    val c = CloserThemeDefaults.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon = icon, tint = tint, size = 38.dp, iconSize = 19.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
            Spacer(Modifier.height(1.dp))
            Text(caption, fontSize = 12.sp, color = c.textSecondary, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun ModeTile(
    selected: Boolean,
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = CloserThemeDefaults.colors
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(20.dp)
    val borderColor by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.65f) else c.stroke,
        label = "mode-border",
    )
    Column(
        modifier = modifier
            .clip(shape)
            .background(
                if (selected) Brush.verticalGradient(listOf(accent.copy(alpha = 0.22f), accent.copy(alpha = 0.06f)))
                else Brush.verticalGradient(listOf(c.field, c.field)),
            )
            .border(1.dp, borderColor, shape)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                },
            )
            .padding(13.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon = icon, tint = accent, size = 34.dp, iconSize = 18.dp)
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (selected) accent else Color.Transparent)
                    .border(1.5.dp, if (selected) accent else c.strokeStrong, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
        Spacer(Modifier.height(2.dp))
        Text(subtitle, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = if (selected) c.textSecondary else c.textTertiary)
    }
}
