package com.closer.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.closer.app.ui.components.CloserCard
import com.closer.app.ui.components.CodeEntryField
import com.closer.app.ui.components.Eyebrow
import com.closer.app.ui.components.GhostButton
import com.closer.app.ui.components.GlowButton
import com.closer.app.ui.components.LensAvatar
import com.closer.app.ui.components.SegmentedOptions
import com.closer.app.ui.theme.CloserColors
import com.closer.app.ui.theme.Palette

private enum class PairIntent(val label: String) {
    CREATE("Start a couple"),
    JOIN("Join with code"),
}

/**
 * Step 3: start a new couple or join with an 8-character private code.
 * Keeps every original ViewModel call and error surface, presented as a
 * focused choice with one clear action at a time.
 */
@Composable
internal fun PairStep(
    vm: AppViewModel,
    name: String,
    colorIndex: Int,
    joinCode: String,
    onJoinCodeChange: (String) -> Unit,
    onEditProfile: () -> Unit,
) {
    var intent by rememberSaveable { mutableStateOf(PairIntent.CREATE) }
    var creating by remember { mutableStateOf(false) }
    var joining by remember { mutableStateOf(false) }
    val error by vm.lastError.collectAsState()
    val keyboard = LocalSoftwareKeyboardController.current
    val haptic = LocalHapticFeedback.current
    val canJoin = joinCode.length == 8 && !joining && !creating
    val accent = Palette.accent(colorIndex)

    val submitJoin: () -> Unit = {
        if (canJoin) {
            keyboard?.hide()
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            joining = true
            vm.joinCouple(joinCode, name, colorIndex) { joining = false }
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
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Link up",
            fontSize = 30.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.8).sp,
            color = CloserColors.TextPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Start a private space together, or join with the code your partner sent you.",
            fontSize = 14.sp,
            color = CloserColors.TextSecondary,
            textAlign = TextAlign.Center,
            lineHeight = 21.sp,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        Spacer(Modifier.height(20.dp))

        // Who you'll appear as, with a quick way back to edit.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(CloserColors.Field)
                .border(1.dp, CloserColors.Stroke, RoundedCornerShape(18.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
        ) {
            LensAvatar(
                initial = name.ifBlank { "?" },
                colorIndex = colorIndex,
                size = 36.dp,
                glow = true,
            )
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name.ifBlank { "You" },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CloserColors.TextPrimary,
                    maxLines = 1,
                )
                Text(
                    text = "${accent.name} lenses",
                    fontSize = 12.sp,
                    color = CloserColors.TextTertiary,
                    maxLines = 1,
                )
            }
            GhostButton(
                text = "Edit",
                onClick = {
                    keyboard?.hide()
                    onEditProfile()
                },
                icon = Icons.Rounded.Edit,
                contentColor = CloserColors.RoseSoft,
            )
        }

        Spacer(Modifier.height(18.dp))

        SegmentedOptions(
            options = PairIntent.entries.map { it to it.label },
            selected = intent,
            onSelect = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                intent = it
                vm.clearError()
            },
            accent = CloserColors.RoseDeep,
        )

        Spacer(Modifier.height(16.dp))

        AnimatedContent(
            targetState = intent,
            transitionSpec = {
                val forward = targetState.ordinal > initialState.ordinal
                (fadeIn(tween(240)) + expandVertically(tween(280)))
                    .togetherWith(fadeOut(tween(140)) + shrinkVertically(tween(200)))
            },
            label = "pair-intent",
        ) { current ->
            when (current) {
                PairIntent.CREATE -> CreatePanel(
                    name = name,
                    colorIndex = colorIndex,
                    creating = creating,
                    otherBusy = joining,
                    onCreate = {
                        keyboard?.hide()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        creating = true
                        vm.createCouple(name, colorIndex) { creating = false }
                    },
                )
                PairIntent.JOIN -> JoinPanel(
                    joinCode = joinCode,
                    onJoinCodeChange = {
                        onJoinCodeChange(it)
                        if (error != null) vm.clearError()
                    },
                    joining = joining,
                    canJoin = canJoin,
                    onDone = submitJoin,
                    onJoin = submitJoin,
                )
            }
        }

        // Inline, polite error surface for pairing failures.
        AnimatedVisibility(
            visible = error != null,
            enter = fadeIn(tween(200)) + expandVertically(tween(240)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(180)),
        ) {
            Column {
                Spacer(Modifier.height(14.dp))
                val message = error.orEmpty()
                if (message.isNotEmpty()) {
                    val shape = RoundedCornerShape(16.dp)
                    Row(
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(CloserColors.Danger.copy(alpha = 0.12f))
                            .border(1.dp, CloserColors.Danger.copy(alpha = 0.36f), shape)
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = CloserColors.DangerSoft,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(9.dp))
                        Text(
                            text = message,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = CloserColors.DangerSoft,
                            lineHeight = 18.sp,
                        )
                    }
                }
            }
        }

    }
}

@Composable
private fun CreatePanel(
    name: String,
    colorIndex: Int,
    creating: Boolean,
    otherBusy: Boolean,
    onCreate: () -> Unit,
) {
    CloserCard(modifier = Modifier.fillMaxWidth(), accent = true, contentPadding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LensAvatar(initial = name, colorIndex = colorIndex, size = 40.dp)
            Spacer(Modifier.width(6.dp))
            BridgeDots()
            Spacer(Modifier.width(6.dp))
            LensAvatar(initial = "?", colorIndex = 5, size = 40.dp, dimmed = true)
            Spacer(Modifier.weight(1f))
            Eyebrow("New link")
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Start your private space",
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.3).sp,
            color = CloserColors.TextPrimary,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "We'll create a one-time pairing code. Share it with your partner and they'll join you in seconds.",
            fontSize = 13.sp,
            color = CloserColors.TextSecondary,
            lineHeight = 20.sp,
        )
        Spacer(Modifier.height(16.dp))
        PerkRow(Icons.Rounded.Lock, "Sealed end-to-end, just for you two")
        Spacer(Modifier.height(10.dp))
        PerkRow(Icons.Rounded.Schedule, "Your code stays open for 24 hours")
        Spacer(Modifier.height(10.dp))
        PerkRow(Icons.Rounded.VisibilityOff, "No location history is ever stored")
        Spacer(Modifier.height(20.dp))
        GlowButton(
            text = "Create our couple",
            onClick = onCreate,
            enabled = !otherBusy && !creating,
            loading = creating,
            icon = Icons.Rounded.Favorite,
        )
    }
}

@Composable
private fun JoinPanel(
    joinCode: String,
    onJoinCodeChange: (String) -> Unit,
    joining: Boolean,
    canJoin: Boolean,
    onDone: () -> Unit,
    onJoin: () -> Unit,
) {
    CloserCard(modifier = Modifier.fillMaxWidth(), contentPadding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Enter their code",
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
                color = CloserColors.TextPrimary,
                modifier = Modifier.weight(1f),
            )
            Eyebrow("8 characters", color = CloserColors.VioletSoft)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Type or paste the code from your partner's invite. Spaces and dashes are ignored.",
            fontSize = 13.sp,
            color = CloserColors.TextSecondary,
            lineHeight = 20.sp,
        )
        Spacer(Modifier.height(18.dp))
        CodeEntryField(
            value = joinCode,
            onValueChange = onJoinCodeChange,
            accent = CloserColors.Violet,
            onDone = onDone,
        )
        Spacer(Modifier.height(18.dp))
        GlowButton(
            text = "Join partner",
            onClick = onJoin,
            enabled = canJoin,
            loading = joining,
            icon = Icons.Rounded.Link,
            gradient = CloserColors.VioletGradient,
        )
    }
}

@Composable
private fun PerkRow(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = CloserColors.RoseSoft,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = CloserColors.TextSecondary,
            lineHeight = 18.sp,
        )
    }
}

@Composable
private fun BridgeDots() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        repeat(3) { index ->
            androidx.compose.foundation.layout.Box(
                modifier = Modifier
                    .size(if (index == 1) 5.dp else 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (index == 1) CloserColors.Rose else Color.White.copy(alpha = 0.22f),
                    ),
            )
        }
    }
}
