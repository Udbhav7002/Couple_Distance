package com.closer.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.closer.app.data.AvatarBadge
import com.closer.app.data.DeepLinkParser
import com.closer.app.data.firstInitial
import com.closer.app.ui.theme.CloserThemeDefaults
import com.closer.app.ui.theme.Palette
import com.closer.app.ui.theme.PlusJakarta
import kotlinx.coroutines.delay

/** Consistent themed text field supporting password transformation and leading icons. */
@Composable
fun CloserTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    accent: Color = CloserThemeDefaults.colors.rose,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    val c = CloserThemeDefaults.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = {
            Text(
                placeholder,
                color = c.textTertiary,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        label = label?.let { { Text(it, fontSize = 13.sp) } },
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        isError = isError,
        visualTransformation = visualTransformation,
        singleLine = true,
        modifier = modifier.fillMaxWidth(),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        shape = RoundedCornerShape(18.dp),
        textStyle = TextStyle(
            fontFamily = PlusJakarta,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
        ),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = c.textPrimary,
            unfocusedTextColor = c.textPrimary,
            focusedBorderColor = accent,
            unfocusedBorderColor = c.hairline,
            errorBorderColor = c.danger,
            disabledBorderColor = c.hairline,
            focusedContainerColor = c.field,
            unfocusedContainerColor = c.field,
            errorContainerColor = c.field,
            cursorColor = accent,
            focusedLabelColor = accent,
            unfocusedLabelColor = c.textSecondary,
            focusedLeadingIconColor = accent,
            unfocusedLeadingIconColor = c.textTertiary,
            focusedTrailingIconColor = accent,
            unfocusedTrailingIconColor = c.textTertiary,
        ),
    )
}

/** Single-choice segmented pill with a sliding thumb and radio semantics. */
@Composable
fun <T> SegmentedOptions(
    options: List<Pair<T, String>>,
    selected: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = CloserThemeDefaults.colors.roseDeep,
) {
    val c = CloserThemeDefaults.colors
    val haptic = LocalHapticFeedback.current
    val outerShape = RoundedCornerShape(18.dp)
    val thumbShape = RoundedCornerShape(14.dp)
    val pad = 5.dp
    val gap = 4.dp
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(outerShape)
            .background(c.field)
            .border(1.dp, c.stroke, outerShape)
            .padding(pad),
    ) {
        val count = options.size
        val thumbWidth = (maxWidth - gap * (count - 1)) / count
        val selectedIndex = options.indexOfFirst { it.first == selected }
        val offsetX by animateDpAsState(
            targetValue = if (selectedIndex < 0) 0.dp else (thumbWidth + gap) * selectedIndex,
            animationSpec = spring(dampingRatio = 0.8f, stiffness = 420f),
            label = "segment-thumb-offset",
        )
        if (selectedIndex >= 0) {
            Box(
                modifier = Modifier
                    .offset(x = offsetX)
                    .width(thumbWidth)
                    .height(44.dp)
                    .clip(thumbShape)
                    .background(accent)
                    .border(1.dp, Color.White.copy(alpha = 0.28f), thumbShape),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            options.forEach { (value, label) ->
                val isSelected = value == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(thumbShape)
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSelect(value)
                            },
                        )
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) Color.White else c.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Lens-color picker with crisp check ring. */
@Composable
fun ColorSwatchRow(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    maxSwatchSize: Dp = 46.dp,
) {
    val c = CloserThemeDefaults.colors
    val haptic = LocalHapticFeedback.current
    val accents = Palette.accents
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val gap = 6.dp
        val available = maxWidth - gap * (accents.size - 1)
        val swatchSize = minOf(maxSwatchSize, available / accents.size.toFloat())
        Row(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            accents.forEachIndexed { index, accent ->
                val selected = index == selectedIndex
                val ringColor by animateColorAsState(
                    targetValue = if (selected) c.textPrimary else c.strokeStrong,
                    label = "swatch-ring",
                )
                Box(
                    modifier = Modifier
                        .size(swatchSize)
                        .clip(CircleShape)
                        .border(if (selected) 2.dp else 1.dp, ringColor, CircleShape)
                        .padding(3.dp)
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSelect(index)
                            },
                        )
                        .semantics { contentDescription = accent.name },
                    contentAlignment = Alignment.BottomEnd,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(accent.start, accent.end))),
                    )
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(19.dp)
                                .clip(CircleShape)
                                .background(c.textPrimary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = if (c.isDark) c.inkOnLight else Color.White,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Cute avatar badge selector: initial monogram plus 8 pastel vector emblems. */
@Composable
fun AvatarBadgePicker(
    name: String,
    colorIndex: Int,
    selectedAvatarId: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = CloserThemeDefaults.colors
    val haptic = LocalHapticFeedback.current
    val accent = Palette.accent(colorIndex)
    val options: List<AvatarBadge?> = listOf(null) + AvatarBadge.entries

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.chunked(5).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowItems.forEach { badge ->
                    val selected = badge?.id == selectedAvatarId
                    val label = badge?.label ?: "Initial"
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (selected) accent.start.copy(alpha = if (c.isDark) 0.24f else 0.16f)
                                else c.field,
                            )
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) accent.start else c.stroke,
                                shape = RoundedCornerShape(16.dp),
                            )
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSelect(badge?.id)
                                },
                            )
                            .padding(vertical = 8.dp),
                    ) {
                        if (badge == null) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(accent.start, accent.end))),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = name.firstInitial(),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                )
                            }
                        } else {
                            Canvas(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(accent.start, accent.end))),
                            ) {
                                drawIntoCanvas { canvas ->
                                    AvatarBadgeArt.draw(
                                        canvas = canvas.nativeCanvas,
                                        badge = badge,
                                        cx = size.width / 2f,
                                        cy = size.height / 2f + 1f,
                                        radius = size.minDimension * 0.44f,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = label,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) c.textPrimary else c.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                repeat(5 - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** Read-only pairing code shown as two groups of themed glass tiles (XXXX XXXX). */
@Composable
fun StylizedCodeDisplay(
    code: String,
    modifier: Modifier = Modifier,
) {
    val c = CloserThemeDefaults.colors
    val cleanCode = code.trim().uppercase()
    val slots = if (cleanCode.isEmpty()) 8 else cleanCode.length
    val spoken = if (cleanCode.isEmpty()) "No pairing code" else
        "Pairing code: ${cleanCode.toCharArray().joinToString(" ")}"
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val compact = maxWidth < 280.dp
        val tileHeight = if (compact) 46.dp else 56.dp
        val slotGap = if (compact) 4.dp else 5.dp
        val groupGap = if (compact) 8.dp else 13.dp
        val hasGroups = slots > 4
        val tileShape = RoundedCornerShape(if (compact) 12.dp else 16.dp)
        val fontSize = if (compact) 18.sp else 23.sp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clearAndSetSemantics { contentDescription = spoken },
            horizontalArrangement = Arrangement.spacedBy(slotGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (i in 0 until slots) {
                val char = cleanCode.getOrNull(i)?.toString() ?: "•"
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(tileHeight)
                        .clip(tileShape)
                        .background(Brush.verticalGradient(listOf(c.tileTop, c.tileBottom)))
                        .border(1.dp, c.cardStrokeBrush, tileShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = char,
                        fontFamily = PlusJakarta,
                        fontSize = fontSize,
                        fontWeight = FontWeight.Bold,
                        color = if (cleanCode.isEmpty()) c.textTertiary else c.textPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
                if (hasGroups && i == 3) {
                    Spacer(Modifier.width((groupGap - slotGap).coerceAtLeast(0.dp)))
                }
            }
        }
    }
}

/** Typed entry for the 8-character pairing code. */
@Composable
fun CodeEntryField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = CloserThemeDefaults.colors.rose,
    onDone: () -> Unit = {},
) {
    val c = CloserThemeDefaults.colors
    val focusRequester = remember { FocusRequester() }
    val reduced = rememberReducedMotion()
    var focused by remember { mutableStateOf(false) }
    var caretOn by remember { mutableStateOf(true) }
    val clean = value.uppercase().filter { ch -> ch in 'A'..'Z' || ch in '0'..'9' }.take(8)
    val count = 8

    LaunchedEffect(focused, reduced) {
        if (!focused || reduced) {
            caretOn = true
            return@LaunchedEffect
        }
        while (true) {
            delay(520)
            caretOn = !caretOn
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp)),
    ) {
        val slotGap = 4.dp
        val groupGap = 14.dp
        val totalGaps = slotGap * (count - 1) + (groupGap - slotGap)
        val slotWidth = (maxWidth - totalGaps) / count
        val activeIndex = if (focused) clean.length.coerceAtMost(count - 1) else -1
        val slotShape = RoundedCornerShape(13.dp)

        Row(
            modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (i in 0 until count) {
                val char = clean.getOrNull(i)
                val isActive = i == activeIndex && char == null
                val filled = char != null
                Box(
                    modifier = Modifier
                        .width(slotWidth)
                        .height(56.dp)
                        .clip(slotShape)
                        .background(if (filled) c.tileTop else if (c.isDark) c.surfaceRaised else c.field)
                        .border(
                            width = if (isActive) 2.dp else 1.25.dp,
                            brush = if (isActive) {
                                Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.65f)))
                            } else {
                                SolidColor(if (c.isDark) Color(0x52FFFFFF) else c.strokeStrong)
                            },
                            shape = slotShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (char != null) {
                        Text(
                            text = char.toString(),
                            fontFamily = PlusJakarta,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.textPrimary,
                            maxLines = 1,
                        )
                    } else if (isActive && caretOn) {
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(22.dp)
                                .clip(RoundedCornerShape(1.dp))
                                .background(accent),
                        )
                    }
                }
                if (i < count - 1) {
                    Spacer(Modifier.width(if (i == 3) groupGap else slotGap))
                }
            }
        }

        BasicTextField(
            value = clean,
            onValueChange = { raw ->
                val next = (if (raw.length > count) DeepLinkParser.extractCodeFromText(raw) else null)
                    ?: raw.uppercase().filter { ch -> ch in 'A'..'Z' || ch in '0'..'9' }.take(count)
                if (next != clean) onValueChange(next)
            },
            modifier = Modifier
                .matchParentSize()
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused },
            textStyle = TextStyle(
                fontFamily = PlusJakarta,
                fontSize = 16.sp,
                color = Color.Transparent,
            ),
            cursorBrush = SolidColor(Color.Transparent),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Done,
                autoCorrectEnabled = false,
            ),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            singleLine = true,
            decorationBox = { },
        )
    }
}
