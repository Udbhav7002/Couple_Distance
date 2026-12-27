package com.closer.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.closer.app.ui.components.AmbientGlassBackground
import com.closer.app.ui.components.CircleIconButton
import com.closer.app.ui.components.CloserCard
import com.closer.app.ui.components.CloserTextField
import com.closer.app.ui.components.ColorSwatchRow
import com.closer.app.ui.components.GlowButton
import com.closer.app.ui.components.SpectaclesVisual
import com.closer.app.ui.theme.CloserColors
import com.closer.app.ui.theme.Palette

@Composable
fun OnboardingScreen(vm: AppViewModel) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    // Where the profile editor returns to: 1 = permissions, 2 = pairing.
    var profileReturnStep by rememberSaveable { mutableIntStateOf(1) }
    var name by rememberSaveable { mutableStateOf("") }
    var colorIndex by rememberSaveable { mutableIntStateOf(0) }
    var joinCode by rememberSaveable { mutableStateOf("") }
    val existingName by vm.myName.collectAsState()
    val existingColor by vm.myColorIndex.collectAsState()

    // Unpaired-but-onboarded (e.g. after unpair or rotation): reuse saved identity.
    LaunchedEffect(existingName, existingColor) {
        if (existingName.isNotEmpty() && name.isEmpty()) {
            name = existingName
            colorIndex = existingColor
        }
    }

    val isEdit = step == 0 && (existingName.isNotEmpty() || profileReturnStep == 2)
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
                step = step,
                editing = isEdit,
                onBack = if (showBack) goBack else null,
            )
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
                        isEdit = existingName.isNotEmpty() || profileReturnStep == 2,
                        onNameChange = { name = it.take(20) },
                        onColorChange = { colorIndex = it },
                        onContinue = {
                            name = name.trim()
                            step = profileReturnStep
                        },
                    )
                    1 -> PermissionsStep(
                        onContinue = {
                            // Once permissions are done, coming back to the profile
                            // editor returns straight to pairing.
                            profileReturnStep = 2
                            step = 2
                        },
                    )
                    else -> PairStep(
                        vm = vm,
                        name = name,
                        colorIndex = colorIndex,
                        joinCode = joinCode,
                        onJoinCodeChange = { joinCode = it },
                        onEditProfile = {
                            // Editing from the pairing screen must not send the user
                            // through the permissions walkthrough again.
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
    editing: Boolean,
    onBack: (() -> Unit)?,
) {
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
                container = Color(0x99161922),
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
                color = CloserColors.TextPrimary,
                modifier = Modifier.weight(1f),
            )
        } else {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (i in 0 until 3) {
                    val brush: Brush = when {
                        i == step -> Brush.horizontalGradient(listOf(CloserColors.RoseDeep, CloserColors.Coral))
                        i < step -> Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.55f)))
                        else -> Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.12f)))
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
                text = "${step + 1} of 3",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = CloserColors.TextTertiary,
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
    isEdit: Boolean,
    onNameChange: (String) -> Unit,
    onColorChange: (Int) -> Unit,
    onContinue: () -> Unit,
) {
    val accent = Palette.accent(colorIndex)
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
            distanceText = "",
            nearby = false,
            refreshing = false,
            partnerWaiting = true,
            showBead = false,
            modifier = Modifier.fillMaxWidth().height(126.dp),
        )
        Spacer(Modifier.height(14.dp))

        if (!isEdit) {
            Text(
                text = "Closer",
                fontFamily = com.closer.app.ui.theme.PlusJakarta,
                fontSize = 40.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-1.2).sp,
                color = CloserColors.TextPrimary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "The distance between you two, live on your home screen.",
                fontSize = 15.sp,
                color = CloserColors.TextSecondary,
                textAlign = TextAlign.Center,
                lineHeight = 22.sp,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        } else {
            Text(
                text = "Make it yours",
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.7).sp,
                color = CloserColors.TextPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Update how you appear to your partner.",
                fontSize = 14.sp,
                color = CloserColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(24.dp))

        CloserCard(modifier = Modifier.fillMaxWidth(), contentPadding = 18.dp) {
            Text(
                text = "Your name",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = CloserColors.TextSecondary,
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
            Spacer(Modifier.height(20.dp))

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
                        .size(9.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Brush.linearGradient(listOf(accent.start, accent.end))),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = accent.name,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CloserColors.TextPrimary,
                )
            }
            Spacer(Modifier.height(12.dp))
            ColorSwatchRow(
                selectedIndex = colorIndex,
                onSelect = onColorChange,
                maxSwatchSize = 46.dp,
            )
        }

        Spacer(Modifier.height(24.dp))

        GlowButton(
            text = if (isEdit) "Save profile" else "Continue",
            onClick = onContinue,
            enabled = name.trim().isNotEmpty(),
            icon = if (isEdit) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.ArrowForward,
        )

        if (!isEdit) {
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = CloserColors.TextTertiary,
                    modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Private by design — only you two can see it",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = CloserColors.TextTertiary,
                )
            }
        }
    }
}
