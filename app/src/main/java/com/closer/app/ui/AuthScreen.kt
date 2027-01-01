package com.closer.app.ui

import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.closer.app.backend.AuthValidator
import com.closer.app.ui.components.AmbientGlassBackground
import com.closer.app.ui.components.CloserCard
import com.closer.app.ui.components.CloserTextField
import com.closer.app.ui.components.GhostButton
import com.closer.app.ui.components.GlowButton
import com.closer.app.ui.components.Reveal
import com.closer.app.ui.components.SpectaclesVisual
import com.closer.app.ui.components.pressScale
import com.closer.app.ui.theme.CloserThemeDefaults
import com.closer.app.ui.theme.PlusJakarta

/**
 * Calm, adorable, low-friction welcome & sign-in screen:
 * - Zero technical jargon or broken buttons.
 * - Without Firebase configured: a single friendly "Get started" tap.
 * - With Firebase configured: one-tap Google Sign-In front and center, with
 *   a simple expandable "Use email instead" form tucked neatly below.
 */
@Composable
fun AuthScreen(vm: AppViewModel) {
    val c = CloserThemeDefaults.colors
    val context = LocalContext.current
    val activity = context as? Activity
    val keyboard = LocalSoftwareKeyboardController.current

    val authAction by vm.authAction.collectAsState()
    val busy = authAction != null
    val googleBusy = authAction == AuthAction.GOOGLE
    val emailBusy = authAction == AuthAction.EMAIL
    val error by vm.authError.collectAsState()
    val notice by vm.authNotice.collectAsState()
    val existingName by vm.myName.collectAsState()
    val pendingCode by vm.pendingDeepLinkCode.collectAsState()

    var guestName by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(existingName) {
        if (guestName.isEmpty() && existingName.isNotBlank()) guestName = existingName
    }
    var showEmailForm by rememberSaveable { mutableStateOf(false) }
    var isSignUp by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var showResetDialog by rememberSaveable { mutableStateOf(false) }
    var resetEmail by rememberSaveable { mutableStateOf("") }
    var resetError by rememberSaveable { mutableStateOf<String?>(null) }

    val submitEmail: () -> Unit = {
        keyboard?.hide()
        if (isSignUp) {
            vm.signUpWithEmail(name, email, password, confirmPassword)
        } else {
            vm.signInWithEmail(email, password)
        }
    }

    AmbientGlassBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Spacer(Modifier.height(16.dp))

            // Cute animated hero
            Reveal(delayMillis = 0) {
                SpectaclesVisual(
                    myInitial = "Y",
                    partnerInitial = "♥",
                    myColorIndex = 0,
                    partnerColorIndex = 5,
                    myAvatarId = "bunny",
                    partnerAvatarId = "bear",
                    distanceText = "closer",
                    nearby = true,
                    refreshing = false,
                    makingTracks = true,
                    modifier = Modifier.fillMaxWidth().height(128.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Reveal(delayMillis = 60) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Closer",
                        fontFamily = PlusJakarta,
                        fontSize = 42.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-1.3).sp,
                        color = c.textPrimary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Always know how close you two are.",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = c.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Spacer(Modifier.height(26.dp))

            AnimatedVisibility(visible = !pendingCode.isNullOrBlank()) {
                val code = pendingCode.orEmpty()
                if (code.isNotEmpty()) {
                    Column {
                        InviteReadyBanner(code = code)
                        Spacer(Modifier.height(14.dp))
                    }
                }
            }

            Reveal(delayMillis = 120) {
                if (!vm.firebaseAvailable) {
                    // Instant zero-friction start: enter name once and jump straight in.
                    val canStart = guestName.trim().isNotEmpty()
                    val submitGuest: () -> Unit = {
                        if (canStart) {
                            keyboard?.hide()
                            vm.startWithName(guestName)
                        }
                    }
                    CloserCard(modifier = Modifier.fillMaxWidth(), accent = true, contentPadding = 22.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(Icons.Rounded.Favorite, contentDescription = null, tint = c.roseSoft, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = "Just you and your partner",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = c.textPrimary,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        CloserTextField(
                            value = guestName,
                            onValueChange = { guestName = it.take(20) },
                            placeholder = "Your name",
                            accent = c.rose,
                            leadingIcon = { Icon(Icons.Rounded.Person, null, Modifier.size(19.dp)) },
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(onDone = { submitGuest() }),
                        )
                        Spacer(Modifier.height(16.dp))
                        GlowButton(
                            text = "Get started",
                            onClick = submitGuest,
                            enabled = canStart,
                            icon = Icons.AutoMirrored.Rounded.ArrowForward,
                            height = 56.dp,
                        )
                    }
                } else {
                    // One-tap Google front and center; email tucked cleanly underneath.
                    CloserCard(modifier = Modifier.fillMaxWidth(), accent = true, contentPadding = 20.dp) {
                        GoogleSignInButton(
                            loading = googleBusy,
                            enabled = !busy,
                            onClick = {
                                keyboard?.hide()
                                if (activity != null) vm.signInWithGoogle(activity)
                            },
                        )

                        Spacer(Modifier.height(8.dp))
                        GhostButton(
                            text = if (showEmailForm) "Hide email sign-in" else "Use email instead",
                            onClick = {
                                showEmailForm = !showEmailForm
                                vm.clearAuthFeedback()
                            },
                            contentColor = c.textSecondary,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        AnimatedVisibility(
                            visible = showEmailForm,
                            enter = fadeIn(tween(200)) + expandVertically(tween(240)),
                            exit = fadeOut(tween(140)) + shrinkVertically(tween(180)),
                        ) {
                            Column {
                                Spacer(Modifier.height(8.dp))
                                Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
                                Spacer(Modifier.height(16.dp))

                                AnimatedVisibility(visible = isSignUp) {
                                    Column {
                                        CloserTextField(
                                            value = name,
                                            onValueChange = { name = it.take(20); vm.clearAuthFeedback() },
                                            label = "Your name",
                                            placeholder = "What should they call you?",
                                            accent = c.rose,
                                            leadingIcon = { Icon(Icons.Rounded.Person, null, Modifier.size(19.dp)) },
                                            keyboardOptions = KeyboardOptions(
                                                capitalization = KeyboardCapitalization.Words,
                                                imeAction = ImeAction.Next,
                                            ),
                                        )
                                        Spacer(Modifier.height(12.dp))
                                    }
                                }

                                CloserTextField(
                                    value = email,
                                    onValueChange = { email = it; vm.clearAuthFeedback() },
                                    label = "Email",
                                    placeholder = "you@gmail.com",
                                    accent = c.rose,
                                    leadingIcon = { Icon(Icons.Rounded.AlternateEmail, null, Modifier.size(19.dp)) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                                )
                                Spacer(Modifier.height(12.dp))
                                CloserTextField(
                                    value = password,
                                    onValueChange = { password = it; vm.clearAuthFeedback() },
                                    label = "Password",
                                    placeholder = if (isSignUp) "At least 6 characters" else "Your password",
                                    accent = c.rose,
                                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    leadingIcon = { Icon(Icons.Rounded.Lock, null, Modifier.size(19.dp)) },
                                    trailingIcon = {
                                        IconButton(onClick = { showPassword = !showPassword }) {
                                            Icon(
                                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = if (showPassword) "Hide password" else "Show password",
                                                modifier = Modifier.size(19.dp),
                                            )
                                        }
                                    },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        imeAction = if (isSignUp) ImeAction.Next else ImeAction.Done,
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { if (!isSignUp) submitEmail() }),
                                )

                                AnimatedVisibility(visible = isSignUp) {
                                    Column {
                                        Spacer(Modifier.height(12.dp))
                                        CloserTextField(
                                            value = confirmPassword,
                                            onValueChange = { confirmPassword = it; vm.clearAuthFeedback() },
                                            label = "Repeat password",
                                            placeholder = "Type it again",
                                            accent = c.rose,
                                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                            leadingIcon = { Icon(Icons.Rounded.Lock, null, Modifier.size(19.dp)) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                                            keyboardActions = KeyboardActions(onDone = { submitEmail() }),
                                        )
                                    }
                                }

                                Spacer(Modifier.height(14.dp))
                                GlowButton(
                                    text = if (isSignUp) "Create account" else "Sign in",
                                    onClick = submitEmail,
                                    enabled = !busy,
                                    loading = emailBusy,
                                    height = 52.dp,
                                )

                                Spacer(Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    GhostButton(
                                        text = if (isSignUp) "I have an account" else "New here? Sign up",
                                        onClick = { isSignUp = !isSignUp; vm.clearAuthFeedback() },
                                        contentColor = c.roseSoft,
                                    )
                                    if (!isSignUp) {
                                        GhostButton(
                                            text = "Forgot?",
                                            onClick = { resetEmail = email; showResetDialog = true },
                                            contentColor = c.textTertiary,
                                        )
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = error != null) {
                            val msg = error.orEmpty()
                            if (msg.isNotEmpty()) {
                                Column {
                                    Spacer(Modifier.height(12.dp))
                                    FeedbackBanner(msg, isError = true)
                                }
                            }
                        }
                        AnimatedVisibility(visible = notice != null) {
                            val msg = notice.orEmpty()
                            if (msg.isNotEmpty()) {
                                Column {
                                    Spacer(Modifier.height(12.dp))
                                    FeedbackBanner(msg, isError = false)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            TrustFooter()
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false; resetError = null },
            containerColor = c.surface,
            titleContentColor = c.textPrimary,
            textContentColor = c.textSecondary,
            title = { Text("Reset password", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Enter your email and we'll send a reset link.", fontSize = 13.sp, lineHeight = 19.sp)
                    Spacer(Modifier.height(12.dp))
                    CloserTextField(
                        value = resetEmail,
                        onValueChange = { resetEmail = it; resetError = null },
                        placeholder = "you@gmail.com",
                        accent = c.rose,
                        isError = resetError != null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            val validationErr = AuthValidator.validateEmail(resetEmail)
                            if (validationErr != null) {
                                resetError = validationErr
                            } else {
                                vm.sendPasswordReset(resetEmail)
                                resetError = null
                                showResetDialog = false
                            }
                        }),
                    )
                    if (resetError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(resetError.orEmpty(), fontSize = 12.sp, color = c.dangerSoft)
                    }
                }
            },
            confirmButton = {
                GhostButton(
                    text = "Send link",
                    onClick = {
                        val validationErr = AuthValidator.validateEmail(resetEmail)
                        if (validationErr != null) {
                            resetError = validationErr
                        } else {
                            vm.sendPasswordReset(resetEmail)
                            resetError = null
                            showResetDialog = false
                        }
                    },
                    contentColor = c.roseDeep,
                )
            },
            dismissButton = {
                GhostButton(
                    text = "Cancel",
                    onClick = { showResetDialog = false; resetError = null },
                    contentColor = c.textSecondary,
                )
            },
        )
    }
}

@Composable
internal fun InviteReadyBanner(code: String, modifier: Modifier = Modifier) {
    val c = CloserThemeDefaults.colors
    val spaced = if (code.length == 8) "${code.substring(0, 4)} ${code.substring(4)}" else code
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(c.mint.copy(alpha = if (c.isDark) 0.16f else 0.12f))
            .border(1.dp, c.mint.copy(alpha = 0.36f), RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = c.mintSoft, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(7.dp))
        Text(
            text = "Partner invite ready · $spaced",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = c.mintSoft,
        )
    }
}

@Composable
private fun FeedbackBanner(message: String, isError: Boolean) {
    val c = CloserThemeDefaults.colors
    val tint = if (isError) c.danger else c.mint
    val textColor = if (isError) c.dangerSoft else c.mintSoft
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(tint.copy(alpha = 0.13f))
            .border(1.dp, tint.copy(alpha = 0.34f), RoundedCornerShape(14.dp))
            .padding(12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Icon(
            imageVector = if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = textColor,
            modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(message, fontSize = 12.sp, color = textColor, lineHeight = 17.sp)
    }
}

@Composable
private fun GoogleSignInButton(
    loading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val c = CloserThemeDefaults.colors
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .pressScale(interaction)
            .clip(shape)
            .background(Color.White)
            .border(1.dp, if (c.isDark) Color(0x33FFFFFF) else c.hairline, shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = "Continue with Google",
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = c.roseDeep, strokeWidth = 2.2.dp)
            } else {
                GoogleMark(modifier = Modifier.size(21.dp))
            }
            Spacer(Modifier.width(11.dp))
            Text(
                text = "Continue with Google",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF281920),
            )
        }
    }
}

@Composable
private fun GoogleMark(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val strokeW = size.minDimension * 0.18f
        val inset = strokeW / 2f
        val arcSize = Size(size.width - strokeW, size.height - strokeW)
        val topLeft = Offset(inset, inset)
        drawArc(Color(0xFF4285F4), -20f, 80f, false, topLeft, arcSize, style = Stroke(strokeW, cap = StrokeCap.Butt))
        drawArc(Color(0xFF34A853), 60f, 100f, false, topLeft, arcSize, style = Stroke(strokeW, cap = StrokeCap.Butt))
        drawArc(Color(0xFFFBBC05), 160f, 65f, false, topLeft, arcSize, style = Stroke(strokeW, cap = StrokeCap.Butt))
        drawArc(Color(0xFFEA4335), 225f, 95f, false, topLeft, arcSize, style = Stroke(strokeW, cap = StrokeCap.Butt))
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(size.width * 0.50f, size.height * 0.50f),
            end = Offset(size.width - inset * 0.4f, size.height * 0.50f),
            strokeWidth = strokeW * 0.92f,
            cap = StrokeCap.Butt,
        )
    }
}
