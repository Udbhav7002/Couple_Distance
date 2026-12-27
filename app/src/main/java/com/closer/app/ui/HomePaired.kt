package com.closer.app.ui

import android.content.Context
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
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
import com.closer.app.data.ShareMode
import com.closer.app.location.DistanceMath
import com.closer.app.location.DistanceMilestone
import com.closer.app.ui.components.CloserCard
import com.closer.app.ui.components.CloserSwitch
import com.closer.app.ui.components.FrostedButton
import com.closer.app.ui.components.GlowButton
import com.closer.app.ui.components.LensAvatar
import com.closer.app.ui.components.Reveal
import com.closer.app.ui.components.SegmentedOptions
import com.closer.app.ui.theme.CloserColors
import kotlinx.coroutines.delay

private val RADIUS_OPTIONS = listOf(100 to "100 m", 200 to "200 m", 500 to "500 m")

/**
 * Home content once both partners are linked. Keeps every behaviour of the
 * original screen (milestone celebration, nudges, radius, mode, sharing)
 * while presenting it as a designed, staggered story.
 */
@Composable
fun PairedContent(
    vm: AppViewModel,
    state: CoupleState,
    partner: MemberProfile,
    refreshing: Boolean,
    mode: ShareMode,
) {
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

    // Micro-celebrate when the two of you cross into a closer tier (same city,
    // within reach, same room): short rose glow + haptic + popping pill.
    // The highest celebrated tier is persisted per couple so it never repeats.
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
            delay(1800)
            celebrating = false
        }
    }

    // Keep "2m ago" labels honest even when no new state arrives (Eco mode).
    var nowTick by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            nowTick = System.currentTimeMillis()
        }
    }

    // Playful nudge: one tap sends a timestamp through the private couple channel.
    var nudgeCooldown by remember { mutableStateOf(false) }
    var nudgeBeat by remember { mutableIntStateOf(0) }
    LaunchedEffect(nudgeCooldown) {
        if (nudgeCooldown) {
            delay(2500)
            nudgeCooldown = false
        }
    }

    val makingTracks = refreshing || (mode == ShareMode.LIVE && state.me.sharingOn && partner.sharingOn)

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Reveal(delayMillis = 0) {
            HeroStage(
                myInitial = state.me.initial,
                myColorIndex = state.me.colorIndex,
                partnerInitial = partner.initial,
                partnerColorIndex = partner.colorIndex,
                partnerName = partner.name.ifBlank { "Partner" },
                distanceM = distance,
                nearby = nearby,
                celebrating = celebrating,
                refreshing = refreshing,
                makingTracks = makingTracks,
                milestone = milestone,
                bearing = bearing,
                mode = mode,
                mySharingOn = state.me.sharingOn,
                partnerSharingOn = partner.sharingOn,
                partnerUpdatedAtMs = theirs?.timestampMs,
                nowMs = nowTick,
                nudgeBeat = nudgeBeat,
            )
        }

        Reveal(delayMillis = 70) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlowButton(
                    text = if (nudgeCooldown) "Nudge sent" else "Send a nudge",
                    onClick = {
                        nudgeCooldown = true
                        nudgeBeat += 1
                        vm.sendNudge()
                    },
                    enabled = !nudgeCooldown,
                    icon = Icons.Rounded.Favorite,
                    iconBeat = nudgeCooldown,
                    modifier = Modifier.weight(1f),
                )
                FrostedButton(
                    text = if (refreshing) "Syncing…" else "Refresh",
                    onClick = { vm.refresh() },
                    enabled = !refreshing,
                    icon = Icons.Rounded.Refresh,
                    iconSpin = refreshing,
                    modifier = Modifier.weight(1f),
                )
            }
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
            timestampMs = state.me.lastLocation?.timestampMs,
            sharingOn = state.me.sharingOn,
            nowMs = nowMs,
            isMe = true,
        )
        RowDivider(Modifier.padding(horizontal = 12.dp))
        PresenceRow(
            name = partner.name.ifBlank { "Partner" },
            role = "Partner",
            initial = partner.initial,
            colorIndex = partner.colorIndex,
            timestampMs = partner.lastLocation?.timestampMs,
            sharingOn = partner.sharingOn,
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
    timestampMs: Long?,
    sharingOn: Boolean,
    nowMs: Long,
    isMe: Boolean,
) {
    val fresh = timestampMs != null && nowMs - timestampMs < 15 * 60_000L
    val dotColor = when {
        !sharingOn || timestampMs == null -> CloserColors.TextTertiary
        fresh -> CloserColors.Mint
        else -> CloserColors.Amber
    }
    val statusLine = when {
        !sharingOn -> if (isMe) "Sharing paused — they can't see you" else "Paused sharing their location"
        timestampMs == null -> "Waiting for a location fix"
        isMe -> "Sharing · updated ${DistanceMath.relativeTime(timestampMs, nowMs)}"
        fresh -> "Updated ${DistanceMath.relativeTime(timestampMs, nowMs)}"
        else -> "Last seen ${DistanceMath.relativeTime(timestampMs, nowMs)}"
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Box {
            LensAvatar(
                initial = initial,
                colorIndex = colorIndex,
                size = 46.dp,
                dimmed = !sharingOn,
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(15.dp)
                    .clip(CircleShape)
                    .background(CloserColors.Surface)
                    .padding(3.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(dotColor),
                )
            }
        }
        Spacer(Modifier.width(13.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = name,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (sharingOn) CloserColors.TextPrimary else CloserColors.TextSecondary,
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
                color = CloserColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RoleTag(role: String, isMe: Boolean) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (isMe) CloserColors.Rose.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text = role,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.3.sp,
            color = if (isMe) CloserColors.RoseSoft else CloserColors.TextTertiary,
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
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(26.dp)
    val borderBrush = if (sharingOn) {
        CloserColors.CardStrokeBrush
    } else {
        Brush.verticalGradient(listOf(CloserColors.Amber.copy(alpha = 0.45f), Color(0x08FFFFFF)))
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(CloserColors.CardBrush)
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
            tint = if (sharingOn) CloserColors.RoseSoft else CloserColors.Amber,
            size = 42.dp,
            iconSize = 20.dp,
        )
        Spacer(Modifier.width(13.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (sharingOn) "Sharing your location" else "Location sharing paused",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = CloserColors.TextPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (sharingOn) {
                    "Only $partnerName can see your live distance"
                } else {
                    "Nothing is shared until you turn it back on"
                },
                fontSize = 12.sp,
                color = CloserColors.TextSecondary,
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
    CloserCard(modifier = Modifier.fillMaxWidth(), contentPadding = 18.dp) {
        SectionHeader(
            icon = Icons.Rounded.NotificationsActive,
            tint = CloserColors.RoseSoft,
            title = "Nearby alert radius",
            caption = "You'll both get a gentle nudge when you're closer than this.",
        )
        Spacer(Modifier.height(12.dp))
        SegmentedOptions(
            options = RADIUS_OPTIONS,
            selected = radiusM,
            onSelect = onRadius,
            accent = CloserColors.RoseDeep,
        )

        Spacer(Modifier.height(18.dp))
        RowDivider()
        Spacer(Modifier.height(18.dp))

        SectionHeader(
            icon = Icons.Rounded.Bolt,
            tint = CloserColors.VioletSoft,
            title = "Update mode",
            caption = "How often your location stays fresh for each other.",
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ModeTile(
                selected = mode == ShareMode.ECO,
                icon = Icons.Rounded.Eco,
                accent = CloserColors.Mint,
                title = "Eco",
                subtitle = "On tap + every 15 min",
                onClick = { onMode(ShareMode.ECO) },
                modifier = Modifier.weight(1f),
            )
            ModeTile(
                selected = mode == ShareMode.LIVE,
                icon = Icons.Rounded.Bolt,
                accent = CloserColors.VioletSoft,
                title = "Live",
                subtitle = "Updates as you move",
                onClick = { onMode(ShareMode.LIVE) },
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = if (mode == ShareMode.LIVE) {
                "Keeps your widget fresh while you move, in a quiet foreground service."
            } else {
                "Battery-friendly: updates on tap, on open, and every 15 minutes."
            },
            fontSize = 12.sp,
            color = CloserColors.TextTertiary,
            lineHeight = 17.sp,
        )
    }
}

@Composable
private fun SectionHeader(
    icon: ImageVector,
    tint: Color,
    title: String,
    caption: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon = icon, tint = tint, size = 38.dp, iconSize = 19.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = CloserColors.TextPrimary,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = caption,
                fontSize = 12.sp,
                color = CloserColors.TextSecondary,
                lineHeight = 16.sp,
            )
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
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(18.dp)
    val borderColor by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.60f) else Color.White.copy(alpha = 0.07f),
        label = "mode-border",
    )
    Column(
        modifier = modifier
            .clip(shape)
            .background(
                if (selected) Brush.verticalGradient(listOf(accent.copy(alpha = 0.20f), accent.copy(alpha = 0.05f)))
                else Brush.verticalGradient(listOf(CloserColors.Field, CloserColors.Field)),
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
                    .border(
                        width = 1.5.dp,
                        color = if (selected) accent else Color.White.copy(alpha = 0.22f),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = CloserColors.InkOnLight,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = CloserColors.TextPrimary,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = subtitle,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = if (selected) CloserColors.TextSecondary else CloserColors.TextTertiary,
            lineHeight = 16.sp,
        )
    }
}
