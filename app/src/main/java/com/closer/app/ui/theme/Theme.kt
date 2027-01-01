package com.closer.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Brand system tints shared with the launcher icon and the home-screen widget.
val AppleRose = Color(0xFFFF4D73)
val AppleRoseSoft = Color(0xFFFF96AC)
val AppleIndigo = Color(0xFF7B70FF)
val AppleTeal = Color(0xFF34D399)
val AppleAmber = Color(0xFFFFB454)

/** Semantic design palette supporting both cozy Blush Pastel (light) and warm Afterglow (dark). */
@Immutable
data class CloserPalette(
    val isDark: Boolean,
    val ink: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val surfaceHigh: Color,
    val field: Color,
    val sheet: Color,
    val chipSurface: Color,
    val divider: Color,
    val hairline: Color,
    val stroke: Color,
    val strokeStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val textOnAccent: Color,
    val inkOnLight: Color,
    val rose: Color,
    val roseSoft: Color,
    val roseDeep: Color,
    val ember: Color,
    val coral: Color,
    val violet: Color,
    val violetSoft: Color,
    val blue: Color,
    val mint: Color,
    val mintSoft: Color,
    val amber: Color,
    val danger: Color,
    val dangerSoft: Color,
    val dangerSurfaceTop: Color,
    val dangerSurfaceBottom: Color,
    val heroTop: Color,
    val heroBottom: Color,
    val buttonSecondary: Color,
    val buttonSecondaryDisabled: Color,
    val switchUncheckedThumb: Color,
    val snackbarBg: Color,
    val tileTop: Color,
    val tileBottom: Color,
    val beadTop: Color,
    val beadBottom: Color,
    val beadText: Color,
    val bridgeIdle: Color,
    val auroraRose: Color,
    val auroraViolet: Color,
    val auroraWarm: Color,
    val roseGradient: Brush,
    val violetGradient: Brush,
    val roseTextGradient: Brush,
    val primaryTextGradient: Brush,
    val cardBrush: Brush,
    val cardStrokeBrush: Brush,
    val roseStrokeBrush: Brush,
    val accentStrokeBrush: Brush,
)

/** Warm, velvety nocturnal palette — softer and sweeter than v1. */
val AfterglowDarkPalette = CloserPalette(
    isDark = true,
    ink = Color(0xFF0B0A10),
    surface = Color(0xFF13111B),
    surfaceRaised = Color(0xFF1B1826),
    surfaceHigh = Color(0xFF231F30),
    field = Color(0xFF100E17),
    sheet = Color(0xFF100E16),
    chipSurface = Color(0xCC1C1827),
    divider = Color(0x14FFFFFF),
    hairline = Color(0xFF2D273C),
    stroke = Color(0x18FFFFFF),
    strokeStrong = Color(0x30FFFFFF),
    textPrimary = Color(0xFFFBF6F8),
    textSecondary = Color(0xFFC2B7C8),
    textTertiary = Color(0xFF94889D),
    textOnAccent = Color(0xFFFFFFFF),
    inkOnLight = Color(0xFF281920),
    rose = Color(0xFFFF4D73),
    roseSoft = Color(0xFFFFA3B8),
    roseDeep = Color(0xFFE6335E),
    ember = Color(0xFFFF7A66),
    coral = Color(0xFFFF9671),
    violet = Color(0xFF8B7CFF),
    violetSoft = Color(0xFFB8ADFF),
    blue = Color(0xFF66C2FF),
    mint = Color(0xFF3FD9A3),
    mintSoft = Color(0xFF8CEFD0),
    amber = Color(0xFFFFBF6B),
    danger = Color(0xFFFF6660),
    dangerSoft = Color(0xFFFFBAB5),
    dangerSurfaceTop = Color(0xFF2A141B),
    dangerSurfaceBottom = Color(0xFF160D12),
    heroTop = Color(0xF5201B2D),
    heroBottom = Color(0xFA110F18),
    buttonSecondary = Color(0xFF201C2C),
    buttonSecondaryDisabled = Color(0xFF171420),
    switchUncheckedThumb = Color(0xFFDED7E5),
    snackbarBg = Color(0xF5221D2F),
    tileTop = Color(0xFF272136),
    tileBottom = Color(0xFF14111D),
    beadTop = Color(0xFFFFFFFF),
    beadBottom = Color(0xFFF3EAF0),
    beadText = Color(0xFF2B1A22),
    bridgeIdle = Color(0x33FFFFFF),
    auroraRose = Color(0xFFFF527A),
    auroraViolet = Color(0xFF8A7AFF),
    auroraWarm = Color(0xFFFF9A73),
    roseGradient = Brush.linearGradient(listOf(Color(0xFFEA3662), Color(0xFFFF7A66))),
    violetGradient = Brush.linearGradient(listOf(Color(0xFF7766F0), Color(0xFF9C72F5))),
    roseTextGradient = Brush.linearGradient(listOf(Color(0xFFFF8AA4), Color(0xFFFFB28A))),
    primaryTextGradient = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE7DCE5))),
    cardBrush = Brush.verticalGradient(listOf(Color(0xF01C1827), Color(0xF514121C))),
    cardStrokeBrush = Brush.verticalGradient(listOf(Color(0x32FFFFFF), Color(0x0DFFFFFF), Color(0x06FFFFFF))),
    roseStrokeBrush = Brush.verticalGradient(listOf(Color(0xB3FF527A), Color(0x33FF527A), Color(0x0DFFFFFF))),
    accentStrokeBrush = Brush.verticalGradient(listOf(Color(0x5AFFFFFF), Color(0x14FFFFFF))),
)

/** Cozy, pillowy Blush Pastel light palette — adorable yet crisp and readable. */
val BlushLightPalette = CloserPalette(
    isDark = false,
    ink = Color(0xFFFFF6F4),
    surface = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFFFECEA),
    surfaceHigh = Color(0xFFFBE1DF),
    field = Color(0xFFFFF0EE),
    sheet = Color(0xFFFFF8F6),
    chipSurface = Color(0xEBFFFFFF),
    divider = Color(0x1A6B3F4C),
    hairline = Color(0xFFEED3D1),
    stroke = Color(0x1A6B3F4C),
    strokeStrong = Color(0x336B3F4C),
    textPrimary = Color(0xFF331F27),
    textSecondary = Color(0xFF6B505A),
    textTertiary = Color(0xFF917882),
    textOnAccent = Color(0xFFFFFFFF),
    inkOnLight = Color(0xFF331F27),
    rose = Color(0xFFF24B74),
    roseSoft = Color(0xFFD93C64),
    roseDeep = Color(0xFFE63E68),
    ember = Color(0xFFFF8268),
    coral = Color(0xFFFF8F70),
    violet = Color(0xFF7B68EE),
    violetSoft = Color(0xFF6855D8),
    blue = Color(0xFF3A9BDC),
    mint = Color(0xFF1EB07B),
    mintSoft = Color(0xFF178F64),
    amber = Color(0xFFD9821E),
    danger = Color(0xFFD93D49),
    dangerSoft = Color(0xFFB52834),
    dangerSurfaceTop = Color(0xFFFFEDEE),
    dangerSurfaceBottom = Color(0xFFFFE2E4),
    heroTop = Color(0xFFFFFFFF),
    heroBottom = Color(0xFFFFF1EF),
    buttonSecondary = Color(0xFFFFFFFF),
    buttonSecondaryDisabled = Color(0xFFF6ECEA),
    switchUncheckedThumb = Color(0xFFFFFFFF),
    snackbarBg = Color(0xF5331F27),
    tileTop = Color(0xFFFFFFFF),
    tileBottom = Color(0xFFFFF0EE),
    beadTop = Color(0xFFFFFFFF),
    beadBottom = Color(0xFFFFEFEA),
    beadText = Color(0xFF331F27),
    bridgeIdle = Color(0x3D9E5B6B),
    auroraRose = Color(0xFFFFB2C2),
    auroraViolet = Color(0xFFCFC7FF),
    auroraWarm = Color(0xFFFFCEB3),
    roseGradient = Brush.linearGradient(listOf(Color(0xFFF04770), Color(0xFFFF826B))),
    violetGradient = Brush.linearGradient(listOf(Color(0xFF7E6BF2), Color(0xFFAA7CF7))),
    roseTextGradient = Brush.linearGradient(listOf(Color(0xFFE63662), Color(0xFFF27358))),
    primaryTextGradient = Brush.verticalGradient(listOf(Color(0xFF331F27), Color(0xFF5D3A46))),
    cardBrush = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFFFF9F8))),
    cardStrokeBrush = Brush.verticalGradient(listOf(Color(0x28D49AA5), Color(0x14B87E8C))),
    roseStrokeBrush = Brush.verticalGradient(listOf(Color(0x99F24B74), Color(0x33F24B74), Color(0x14F24B74))),
    accentStrokeBrush = Brush.verticalGradient(listOf(Color(0x66FFFFFF), Color(0x22FFFFFF))),
)

val LocalCloserPalette = staticCompositionLocalOf { AfterglowDarkPalette }

/** Static dark defaults kept for legacy compatibility; prefer [CloserTheme.colors] in Composables. */
object CloserColors {
    val current: CloserPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalCloserPalette.current

    val Ink = AfterglowDarkPalette.ink
    val Surface = AfterglowDarkPalette.surface
    val SurfaceRaised = AfterglowDarkPalette.surfaceRaised
    val SurfaceHigh = AfterglowDarkPalette.surfaceHigh
    val Field = AfterglowDarkPalette.field
    val Hairline = AfterglowDarkPalette.hairline
    val Stroke = AfterglowDarkPalette.stroke
    val StrokeStrong = AfterglowDarkPalette.strokeStrong
    val TextPrimary = AfterglowDarkPalette.textPrimary
    val TextSecondary = AfterglowDarkPalette.textSecondary
    val TextTertiary = AfterglowDarkPalette.textTertiary
    val TextOnAccent = AfterglowDarkPalette.textOnAccent
    val InkOnLight = AfterglowDarkPalette.inkOnLight
    val Rose = AfterglowDarkPalette.rose
    val RoseSoft = AfterglowDarkPalette.roseSoft
    val RoseDeep = AfterglowDarkPalette.roseDeep
    val Ember = AfterglowDarkPalette.ember
    val Coral = AfterglowDarkPalette.coral
    val Violet = AfterglowDarkPalette.violet
    val VioletSoft = AfterglowDarkPalette.violetSoft
    val Blue = AfterglowDarkPalette.blue
    val Mint = AfterglowDarkPalette.mint
    val MintSoft = AfterglowDarkPalette.mintSoft
    val Amber = AfterglowDarkPalette.amber
    val Danger = AfterglowDarkPalette.danger
    val DangerSoft = AfterglowDarkPalette.dangerSoft
    val RoseGradient = AfterglowDarkPalette.roseGradient
    val VioletGradient = AfterglowDarkPalette.violetGradient
    val RoseTextGradient = AfterglowDarkPalette.roseTextGradient
    val IvoryTextGradient = AfterglowDarkPalette.primaryTextGradient
    val CardBrush = AfterglowDarkPalette.cardBrush
    val CardStrokeBrush = AfterglowDarkPalette.cardStrokeBrush
    val RoseStrokeBrush = AfterglowDarkPalette.roseStrokeBrush
    val AccentStrokeBrush = AfterglowDarkPalette.accentStrokeBrush
}

object GlassTheme {
    val AppleRose = com.closer.app.ui.theme.AppleRose
    val AppleIndigo = com.closer.app.ui.theme.AppleIndigo
    val AppleTeal = com.closer.app.ui.theme.AppleTeal
    val AppleAmber = com.closer.app.ui.theme.AppleAmber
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

private val CloserDarkScheme = darkColorScheme(
    primary = AfterglowDarkPalette.rose,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3E1826),
    onPrimaryContainer = AfterglowDarkPalette.roseSoft,
    secondary = AfterglowDarkPalette.violet,
    onSecondary = Color.White,
    background = AfterglowDarkPalette.ink,
    onBackground = AfterglowDarkPalette.textPrimary,
    surface = AfterglowDarkPalette.surface,
    onSurface = AfterglowDarkPalette.textPrimary,
    surfaceVariant = AfterglowDarkPalette.surfaceHigh,
    onSurfaceVariant = AfterglowDarkPalette.textSecondary,
    surfaceContainer = AfterglowDarkPalette.surfaceRaised,
    surfaceContainerHigh = AfterglowDarkPalette.surfaceHigh,
    outline = AfterglowDarkPalette.hairline,
    outlineVariant = AfterglowDarkPalette.hairline,
    error = AfterglowDarkPalette.danger,
)

private val CloserLightScheme = lightColorScheme(
    primary = BlushLightPalette.rose,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE3E8),
    onPrimaryContainer = BlushLightPalette.textPrimary,
    secondary = BlushLightPalette.violet,
    onSecondary = Color.White,
    background = BlushLightPalette.ink,
    onBackground = BlushLightPalette.textPrimary,
    surface = BlushLightPalette.surface,
    onSurface = BlushLightPalette.textPrimary,
    surfaceVariant = BlushLightPalette.surfaceHigh,
    onSurfaceVariant = BlushLightPalette.textSecondary,
    surfaceContainer = BlushLightPalette.surfaceRaised,
    surfaceContainerHigh = BlushLightPalette.surfaceHigh,
    outline = BlushLightPalette.hairline,
    outlineVariant = BlushLightPalette.hairline,
    error = BlushLightPalette.danger,
)

private val CloserShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(30.dp),
    extraLarge = RoundedCornerShape(34.dp),
)

object CloserThemeDefaults {
    val colors: CloserPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalCloserPalette.current
}

@Composable
fun CloserTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) AfterglowDarkPalette else BlushLightPalette
    val scheme = if (darkTheme) CloserDarkScheme else CloserLightScheme
    MaterialTheme(
        colorScheme = scheme,
        typography = CloserTypography,
        shapes = CloserShapes,
    ) {
        CompositionLocalProvider(
            LocalCloserPalette provides palette,
            LocalContentColor provides palette.textPrimary,
        ) {
            ProvideTextStyle(CloserTypography.bodyLarge) {
                content()
            }
        }
    }
}
