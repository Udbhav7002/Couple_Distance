package com.closer.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.closer.app.ui.components.AmbientGlassBackground
import com.closer.app.ui.components.AvatarBadgePicker
import com.closer.app.ui.components.CircleIconButton
import com.closer.app.ui.components.CloserCard
import com.closer.app.ui.components.CloserTextField
import com.closer.app.ui.components.ColorSwatchRow
import com.closer.app.ui.components.GlowButton
import com.closer.app.ui.components.SpectaclesVisual
import com.closer.app.ui.theme.CloserThemeDefaults
import com.closer.app.ui.theme.Palette
import com.closer.app.ui.theme.PlusJakarta

@Composable
fun OnboardingScreen(vm: AppViewModel) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var profileReturnStep by rememberSaveable { mutableIntStateOf(1) }
    var hasAutoSkippedProfile by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var colorIndex by rememberSaveable { mutableIntStateOf(0) }
    var avatarId by rememberSaveable { mutableStateOf<String?>(null) }
    var joinCode by rememberSaveable { mutableStateOf("") }

    val existingName by vm.myName.collectAsState()
    val existingColor by vm.myColorIndex.collectAsState()
    val existingAvatar by vm.myAvatarId.collectAsState()
    val deepLinkCode by vm.pendingDeepLinkCode.collectAsState()

    LaunchedEffect(existingName, existingColor, existingAvatar) {
        if (existingName.isNotEmpty() && name.isEmpty()) {
            name = existingName
            colorIndex = existingColor
            avatarId = existingAvatar
        }
        // Skip the extra profile screen when the user already entered their name (or Google supplied one).
        if (!hasAutoSkippedProfile && existingName.isNotBlank() && step == 0) {
            hasAutoSkippedProfile = true
            profileReturnStep = 1
            step = 1
        }
    }

    LaunchedEffect(deepLinkCode) {
        val code = deepLinkCode
        if (!code.isNullOrBlank()) {
            joinCode = code
            vm.consumeDeepLinkCode()
        }
    }

    val isEdit = step == 0 && (hasAutoSkippedProfile || profileReturnStep == 2)
    val totalSteps = if (hasAutoSkippedProfile) 2 else 3
    val displayStep = if (hasAutoSkippedProfile) (step - 1).coerceAtLeast(0) else step
    val showBack = step > 0 || isEdit
    val goBack: () -> Unit = {
        vm.clearError()
        step = if (step == 0) profileReturnStep else step - 1
    }

    AmbientGlassBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            OnboardingTopBar(
                step = displayStep,
                totalSteps = totalSteps,
                editing = isEdit,
                onBack = if (showBack) goBack else null,
            )
            AnimatedVisibility(visible = !deepLinkCode.isNullOrBlank() && step < 2) {
                val code = deepLinkCode.orEmpty()
                if (code.isNotEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        InviteReadyBanner(code = code)
                    }
                }
            }
            AnimatedContent(
                targetState = step,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    val forward = targetState >= initialState
                    val enter = slideInHorizontally(tween(320)) { if (forward) it / 3 else -it / 3 } + fadeIn(tween(260))
                    val exit = slideOutHorizontally(tween(220)) { if (forward) -it / 4 else it / 4 } + fadeOut(tween(180))
                    enter togetherWith exit
                },
                label = "onboarding-step",
            ) { current ->
                when (current) {
                    0 -> ProfileStep(
                        name = name,
                        colorIndex = colorIndex,
                        avatarId = avatarId,
                        isEdit = isEdit,
                        onNameChange = { name = it.take(20) },
                        onColorChange = { colorIndex = it },
                        onAvatarChange = { avatarId = it },
                        onContinue = {
                            name = name.trim()
                            step = profileReturnStep
                        },
                    )
                    1 -> PermissionsStep(
                        onContinue = {
                            profileReturnStep = 2
                            step = 2
                        },
                    )
                    else -> PairStep(
                        vm = vm,
                        name = name,
                        colorIndex = colorIndex,
                        avatarId = avatarId,
                        joinCode = joinCode,
                        autoJoinTab = !deepLinkCode.isNullOrBlank() || joinCode.length == 8,
                        onJoinCodeChange = {
                            joinCode = it
                            if (!deepLinkCode.isNullOrBlank()) vm.consumeDeepLinkCode()
                        },
                        onEditProfile = {
                            vm.clearError()
                            profileReturnStep = 2
                            step = 0
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingTopBar(
    step: Int,
    totalSteps: Int,
    editing: Boolean,
    onBack: (() -> Unit)?,
) {
    val c = CloserThemeDefaults.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            CircleIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Go back",
                onClick = onBack,
                size = 44.dp,
                iconSize = 19.dp,
            )
        } else {
            Spacer(Modifier.size(44.dp))
        }
        Spacer(Modifier.width(14.dp))
        if (editing) {
            Text(
                text = "Edit profile",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.textPrimary,
                modifier = Modifier.weight(1f),
            )
        } else {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (i in 0 until totalSteps) {
                    val brush: Brush = when {
                        i == step -> Brush.horizontalGradient(listOf(c.roseDeep, c.coral))
                        i < step -> Brush.horizontalGradient(listOf(c.roseSoft.copy(alpha = 0.65f), c.roseSoft.copy(alpha = 0.65f)))
                        else -> Brush.horizontalGradient(listOf(c.strokeStrong, c.strokeStrong))
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(brush),
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Text(
                text = "${step + 1} of $totalSteps",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.textTertiary,
                textAlign = TextAlign.End,
                modifier = Modifier.width(40.dp),
            )
        }
    }
}

@Composable
private fun ProfileStep(
    name: String,
    colorIndex: Int,
    avatarId: String?,
    isEdit: Boolean,
    onNameChange: (String) -> Unit,
    onColorChange: (Int) -> Unit,
    onAvatarChange: (String?) -> Unit,
    onContinue: () -> Unit,
) {
    val c = CloserThemeDefaults.colors
    val accent = Palette.accent(colorIndex)
    var showCustomize by rememberSaveable { mutableStateOf(isEdit) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
            .padding(bottom = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(4.dp))
        SpectaclesVisual(
            myInitial = name,
            partnerInitial = "?",
            myColorIndex = colorIndex,
            partnerColorIndex = 5,
            myAvatarId = avatarId,
            distanceText = "",
            nearby = false,
            refreshing = false,
            partnerWaiting = true,
            showBead = false,
            modifier = Modifier.fillMaxWidth().height(120.dp),
        )
        Spacer(Modifier.height(10.dp))

        if (!isEdit) {
            Text(
                text = "What's your name?",
                fontFamily = PlusJakarta,
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.9).sp,
                color = c.textPrimary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "That's how you'll appear on your partner's screen.",
                fontSize = 14.sp,
                color = c.textSecondary,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        } else {
            Text(
                text = "Edit your lens",
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.7).sp,
                color = c.textPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Update how you appear to your partner.",
                fontSize = 14.sp,
                color = c.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(20.dp))

        CloserCard(modifier = Modifier.fillMaxWidth(), contentPadding = 18.dp) {
            Text(
                text = "Your name",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.textSecondary,
            )
            Spacer(Modifier.height(8.dp))
            CloserTextField(
                value = name,
                onValueChange = onNameChange,
                placeholder = "What should they call you?",
                accent = accent.start,
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                    onDone = { if (name.trim().isNotEmpty()) onContinue() },
                ),
            )
            Spacer(Modifier.height(12.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = LocalIndication.current,
                    ) { showCustomize = !showCustomize }
                    .padding(vertical = 8.dp, horizontal = 2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Brush.linearGradient(listOf(accent.start, accent.end))),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (showCustomize) "Hide color & badge" else "Customize color & badge (optional)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textSecondary,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (showCustomize) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = c.textTertiary,
                    modifier = Modifier.size(18.dp),
                )
            }

            AnimatedVisibility(
                visible = showCustomize,
                enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                exit = fadeOut(tween(120)) + shrinkVertically(tween(180)),
            ) {
                Column {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Lens color",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.textSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = accent.name,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.textPrimary,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    ColorSwatchRow(
                        selectedIndex = colorIndex,
                        onSelect = onColorChange,
                        maxSwatchSize = 44.dp,
                    )
                    Spacer(Modifier.height(16.dp))

                    Text(
                        text = "Lens badge",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    AvatarBadgePicker(
                        name = name,
                        colorIndex = colorIndex,
                        selectedAvatarId = avatarId,
                        onSelect = onAvatarChange,
                    )
                }
            }
        }

        Spacer(Modifier.height(22.dp))

        GlowButton(
            text = if (isEdit) "Save profile" else "Continue",
            onClick = onContinue,
            enabled = name.trim().isNotEmpty(),
            icon = if (isEdit) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.ArrowForward,
        )

        if (!isEdit) {
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = c.textTertiary, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Private by design — only you two can see it",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = c.textTertiary,
                )
            }
        }
    }
}
