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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.closer.app.data.DeepLinkParser
import com.closer.app.ui.components.CloserCard
import com.closer.app.ui.components.CodeEntryField
import com.closer.app.ui.components.Eyebrow
import com.closer.app.ui.components.GhostButton
import com.closer.app.ui.components.GlowButton
import com.closer.app.ui.components.LensAvatar
import com.closer.app.ui.components.SegmentedOptions
import com.closer.app.ui.theme.CloserThemeDefaults
import com.closer.app.ui.theme.Palette
import kotlinx.coroutines.delay

private enum class PairIntent(val label: String) {
    CREATE("Start a couple"),
    JOIN("Join with code"),
}

@Composable
internal fun PairStep(
    vm: AppViewModel,
    name: String,
    colorIndex: Int,
    avatarId: String?,
    joinCode: String,
    autoJoinTab: Boolean = false,
    onJoinCodeChange: (String) -> Unit,
    onEditProfile: () -> Unit,
) {
    val c = CloserThemeDefaults.colors
    var intent by rememberSaveable { mutableStateOf(if (autoJoinTab || joinCode.isNotEmpty()) PairIntent.JOIN else PairIntent.CREATE) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var joining by rememberSaveable { mutableStateOf(false) }
    var lastAutoSubmitted by rememberSaveable { mutableStateOf("") }
    var pasteHint by remember { mutableStateOf<String?>(null) }
    val error by vm.lastError.collectAsState()
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val haptic = LocalHapticFeedback.current
    val canJoin = joinCode.length == 8 && !joining && !creating
    val accent = Palette.accent(colorIndex)

    LaunchedEffect(autoJoinTab) {
        if (autoJoinTab) intent = PairIntent.JOIN
    }

    val submitJoin: () -> Unit = {
        if (canJoin) {
            keyboard?.hide()
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            joining = true
            pasteHint = null
            vm.joinCouple(joinCode, name, colorIndex, avatarId) { joining = false }
        }
    }

    // Automatically join once the 8th valid character is entered or pasted (without retry loops on error).
    LaunchedEffect(joinCode, intent, error, joining, creating) {
        if (joinCode.length < 8) {
            lastAutoSubmitted = ""
        } else if (intent == PairIntent.JOIN && !joining && !creating && error == null && lastAutoSubmitted != joinCode) {
            delay(180)
            lastAutoSubmitted = joinCode
            submitJoin()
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
            color = c.textPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Start a private space together, or enter your partner's 8-character code.",
            fontSize = 14.sp,
            color = c.textSecondary,
            textAlign = TextAlign.Center,
            lineHeight = 21.sp,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        Spacer(Modifier.height(20.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(c.field)
                .border(1.dp, c.stroke, RoundedCornerShape(18.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
        ) {
            LensAvatar(
                initial = name.ifBlank { "?" },
                colorIndex = colorIndex,
                avatarId = avatarId,
                size = 38.dp,
                glow = true,
            )
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name.ifBlank { "You" },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textPrimary,
                    maxLines = 1,
                )
                Text(
                    text = "${accent.name} lenses",
                    fontSize = 12.sp,
                    color = c.textTertiary,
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
                contentColor = c.roseSoft,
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
            accent = c.roseDeep,
        )

        Spacer(Modifier.height(16.dp))

        AnimatedContent(
            targetState = intent,
            transitionSpec = {
                (fadeIn(tween(240)) + expandVertically(tween(280)))
                    .togetherWith(fadeOut(tween(140)) + shrinkVertically(tween(200)))
            },
            label = "pair-intent",
        ) { current ->
            when (current) {
                PairIntent.CREATE -> CreatePanel(
                    name = name,
                    colorIndex = colorIndex,
                    avatarId = avatarId,
                    creating = creating,
                    otherBusy = joining,
                    onCreate = {
                        keyboard?.hide()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        creating = true
                        vm.createCouple(name, colorIndex, avatarId) { creating = false }
                    },
                )
                PairIntent.JOIN -> JoinPanel(
                    joinCode = joinCode,
                    pasteHint = pasteHint,
                    onJoinCodeChange = {
                        onJoinCodeChange(it)
                        pasteHint = null
                        if (error != null) vm.clearError()
                    },
                    onPaste = {
                        val raw = clipboard.getText()?.text
                        val extracted = DeepLinkParser.extractCodeFromText(raw)
                        if (extracted != null) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            pasteHint = null
                            if (error != null) vm.clearError()
                            onJoinCodeChange(extracted)
                        } else {
                            pasteHint = "No pairing code found on clipboard yet."
                        }
                    },
                    joining = joining,
                    canJoin = canJoin,
                    onDone = submitJoin,
                    onJoin = submitJoin,
                )
            }
        }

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
                            .background(c.danger.copy(alpha = 0.12f))
                            .border(1.dp, c.danger.copy(alpha = 0.36f), shape)
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = c.dangerSoft, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(9.dp))
                        Text(message, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = c.dangerSoft, lineHeight = 18.sp)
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
    avatarId: String?,
    creating: Boolean,
    otherBusy: Boolean,
    onCreate: () -> Unit,
) {
    val c = CloserThemeDefaults.colors
    CloserCard(modifier = Modifier.fillMaxWidth(), accent = true, contentPadding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LensAvatar(initial = name, colorIndex = colorIndex, avatarId = avatarId, size = 42.dp)
            Spacer(Modifier.width(6.dp))
            BridgeDots()
            Spacer(Modifier.width(6.dp))
            LensAvatar(initial = "?", colorIndex = 5, size = 42.dp, dimmed = true)
            Spacer(Modifier.weight(1f))
            Eyebrow("New link")
        }
        Spacer(Modifier.height(16.dp))
        Text("Start your private space", fontSize = 19.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp, color = c.textPrimary)
        Spacer(Modifier.height(6.dp))
        Text(
            "We'll make a short private code you can send on WhatsApp or text. The moment they enter it, you're connected.",
            fontSize = 13.sp,
            color = c.textSecondary,
            lineHeight = 20.sp,
        )
        Spacer(Modifier.height(16.dp))
        PerkRow(Icons.Rounded.Lock, "Private, just for the two of you")
        Spacer(Modifier.height(10.dp))
        PerkRow(Icons.Rounded.Schedule, "Invite stays open for 24 hours")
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
    pasteHint: String?,
    onJoinCodeChange: (String) -> Unit,
    onPaste: () -> Unit,
    joining: Boolean,
    canJoin: Boolean,
    onDone: () -> Unit,
    onJoin: () -> Unit,
) {
    val c = CloserThemeDefaults.colors
    CloserCard(modifier = Modifier.fillMaxWidth(), contentPadding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Enter their code",
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
                color = c.textPrimary,
                modifier = Modifier.weight(1f),
            )
            GhostButton(
                text = "Paste",
                onClick = onPaste,
                icon = Icons.Rounded.ContentPaste,
                contentColor = c.violetSoft,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Paste the whole message or type the 8 characters — we'll join automatically once it's filled in.",
            fontSize = 13.sp,
            color = c.textSecondary,
            lineHeight = 20.sp,
        )
        Spacer(Modifier.height(16.dp))
        CodeEntryField(
            value = joinCode,
            onValueChange = onJoinCodeChange,
            accent = c.violet,
            onDone = onDone,
        )
        if (!pasteHint.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(pasteHint, fontSize = 12.sp, color = c.amber, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(18.dp))
        GlowButton(
            text = if (joining) "Joining…" else "Join partner",
            onClick = onJoin,
            enabled = canJoin,
            loading = joining,
            icon = Icons.Rounded.Link,
            gradient = c.violetGradient,
        )
    }
}

@Composable
private fun PerkRow(icon: ImageVector, text: String) {
    val c = CloserThemeDefaults.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = c.roseSoft, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = c.textSecondary, lineHeight = 18.sp)
    }
}

@Composable
private fun BridgeDots() {
    val c = CloserThemeDefaults.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        repeat(3) { index ->
            Box(
                modifier = Modifier
                    .size(if (index == 1) 5.dp else 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (index == 1) c.rose else c.strokeStrong),
            )
        }
    }
}
