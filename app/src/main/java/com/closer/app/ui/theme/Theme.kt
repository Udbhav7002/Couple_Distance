package com.closer.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Brand system tints shared with the launcher icon and the home-screen widget.
val AppleRose = Color(0xFFFF375F)
val AppleRoseSoft = Color(0xFFFF8599)
val AppleIndigo = Color(0xFF5E5CE6)
val AppleTeal = Color(0xFF30D158)
val AppleAmber = Color(0xFFFF9F0A)

/**
 * Semantic tokens for Closer's "Afterglow" design language: a velvety ink
 * canvas lit by a soft rose/violet aurora, layered glass surfaces, and one
 * warm ember accent reserved for the things that matter most.
 *
 * Everything on screen pulls from here so the palette can evolve in one place.
 */
object CloserColors {
    // Canvas & layered surfaces
    val Ink = Color(0xFF07080B)
    val Surface = Color(0xFF101218)
    val SurfaceRaised = Color(0xFF161922)
    val SurfaceHigh = Color(0xFF1C202B)
    val Field = Color(0xFF0C0E14)
    val Hairline = Color(0xFF242938)
    val Stroke = Color(0x14FFFFFF)
    val StrokeStrong = Color(0x2BFFFFFF)

    // Type
    val TextPrimary = Color(0xFFF7F8FB)
    val TextSecondary = Color(0xFFACB4C5)
    val TextTertiary = Color(0xFF828BA0)
    val TextOnAccent = Color(0xFFFFFFFF)
    val InkOnLight = Color(0xFF0D0F14)

    // Accents
    val Rose = Color(0xFFFF375F)
    val RoseSoft = Color(0xFFFF93A8)
    val RoseDeep = Color(0xFFE11D48)
    val Ember = Color(0xFFCF3A34)
    val Coral = Color(0xFFFF8A5C)
    val Violet = Color(0xFF7C6CFF)
    val VioletSoft = Color(0xFFA79CFF)
    val Blue = Color(0xFF56B8FF)
    val Mint = Color(0xFF34D399)
    val MintSoft = Color(0xFF7BE8C4)
    val Amber = Color(0xFFFFB454)
    val Danger = Color(0xFFFF5C55)
    val DangerSoft = Color(0xFFFFB4AE)

    // Gradients
    val RoseGradient = Brush.linearGradient(listOf(RoseDeep, Ember))
    val VioletGradient = Brush.linearGradient(listOf(Color(0xFF6C5CE7), Color(0xFF7B4FE0)))
    val RoseTextGradient = Brush.linearGradient(listOf(Color(0xFFFF7D96), Color(0xFFFFA27A)))
    val IvoryTextGradient = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFC9CFDD)))
    val CardBrush = Brush.verticalGradient(listOf(Color(0xF2171A24), Color(0xF5101218)))
    val CardStrokeBrush = Brush.verticalGradient(
        listOf(Color(0x2EFFFFFF), Color(0x0AFFFFFF), Color(0x05FFFFFF)),
    )
    val RoseStrokeBrush = Brush.verticalGradient(
        listOf(Rose.copy(alpha = 0.65f), Rose.copy(alpha = 0.18f), Color(0x08FFFFFF)),
    )
    val AccentStrokeBrush = Brush.verticalGradient(
        listOf(Color(0x52FFFFFF), Color(0x0DFFFFFF)),
    )
}

/**
 * Backwards-compatible alias for any code (or tests) that still refers to the
 * original matte design-system object. Values now point at CloserColors.
 */
object GlassTheme {
    val AppleRose = Color(0xFFFF375F)
    val AppleIndigo = Color(0xFF5E5CE6)
    val AppleTeal = Color(0xFF30D158)
    val AppleAmber = Color(0xFFFF9F0A)
    val RoseGlow = AppleRose
    val AmberGlow = AppleAmber
    val VioletGlow = AppleIndigo
    val MatteBackground = CloserColors.Ink
    val CardBackground = CloserColors.SurfaceRaised
    val CardBorder = CloserColors.Hairline
    val RoseGradient = CloserColors.RoseGradient
    val VioletGradient = CloserColors.VioletGradient
    val CardBrush = CloserColors.CardBrush
    val CardBorderBrush = CloserColors.CardStrokeBrush
    val CardBorderRoseBrush = CloserColors.RoseStrokeBrush
}

/**
 * Type ramp tuned for the Plus Jakarta Sans family.
 */
val CloserTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = PlusJakarta,
        fontSize = 58.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-2.2).sp,
        lineHeight = 62.sp,
        fontFeatureSettings = "tnum",
    ),
    headlineLarge = TextStyle(
        fontFamily = PlusJakarta,
        fontSize = 34.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-1).sp,
        lineHeight = 40.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = PlusJakarta,
        fontSize = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp,
        lineHeight = 34.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = PlusJakarta,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
        lineHeight = 28.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = PlusJakarta,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = PlusJakarta,
        fontSize = 17.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
        lineHeight = 23.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = PlusJakarta,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = PlusJakarta,
        fontSize = 16.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.1).sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = PlusJakarta,
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 21.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = PlusJakarta,
        fontSize = 13.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 19.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = PlusJakarta,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.1.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = PlusJakarta,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.2.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = PlusJakarta,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.5.sp,
        lineHeight = 14.sp,
    ),
)

private val CloserDark = darkColorScheme(
    primary = AppleRose,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3A1722),
    onPrimaryContainer = AppleRoseSoft,
    secondary = AppleIndigo,
    onSecondary = Color.White,
    background = CloserColors.Ink,
    onBackground = CloserColors.TextPrimary,
    surface = CloserColors.Surface,
    onSurface = CloserColors.TextPrimary,
    surfaceVariant = CloserColors.SurfaceHigh,
    onSurfaceVariant = CloserColors.TextSecondary,
    surfaceContainer = CloserColors.SurfaceRaised,
    surfaceContainerHigh = CloserColors.SurfaceHigh,
    outline = CloserColors.Hairline,
    outlineVariant = CloserColors.Hairline,
    error = CloserColors.Danger,
)

private val CloserShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun CloserTheme(content: @Composable () -> Unit) {
    // Closer is intentionally dark-only: the afterglow canvas is part of its identity.
    MaterialTheme(
        colorScheme = CloserDark,
        typography = CloserTypography,
        shapes = CloserShapes,
    ) {
        CompositionLocalProvider(LocalContentColor provides CloserColors.TextPrimary) {
            ProvideTextStyle(CloserTypography.bodyLarge) {
                content()
            }
        }
    }
}
