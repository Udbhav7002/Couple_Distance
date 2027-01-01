package com.closer.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.closer.app.data.AvatarBadge
import com.closer.app.data.firstInitial
import com.closer.app.ui.theme.CloserThemeDefaults
import com.closer.app.ui.theme.Palette
import com.closer.app.ui.theme.PlusJakarta

/** Linear sRGB blend between two colors, used for lens highlights and shadows. */
internal fun blend(a: Color, b: Color, t: Float): Color = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = a.alpha + (b.alpha - a.alpha) * t,
)

/**
 * The signature Closer lens: glossy gradient disc lit from the top-left,
 * glassy crescent highlight, crisp rim, and either a bold monogram or a
 * cute vector avatar badge — or a dashed "ghost" ring when waiting.
 */
internal fun DrawScope.drawLens(
    center: Offset,
    radius: Float,
    colorIndex: Int,
    initial: String,
    measurer: TextMeasurer,
    avatarId: String? = null,
    isDark: Boolean = true,
    alpha: Float = 1f,
    dimmed: Boolean = false,
    ghost: Boolean = false,
    glowColor: Color? = null,
    glowStrength: Float = 0f,
) {
    if (ghost) {
        val fillColor = if (isDark) Color.White.copy(alpha = 0.055f * alpha) else Color(0xFFFFECEA).copy(alpha = alpha)
        val strokeColor = if (isDark) Color.White.copy(alpha = 0.30f * alpha) else Color(0xFFD69BA8).copy(alpha = alpha)
        val qColor = if (isDark) Color.White.copy(alpha = 0.44f * alpha) else Color(0xFFB37282).copy(alpha = alpha)
        drawCircle(color = fillColor, radius = radius, center = center)
        drawCircle(
            color = strokeColor,
            radius = radius,
            center = center,
            style = Stroke(
                width = 1.6.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 6.dp.toPx()), 0f),
            ),
        )
        val question = measurer.measure(
            "?",
            TextStyle(
                fontFamily = PlusJakarta,
                fontWeight = FontWeight.Bold,
                fontSize = (radius * 0.82f).toSp(),
                color = qColor,
            ),
        )
        drawText(
            question,
            topLeft = Offset(center.x - question.size.width / 2f, center.y - question.size.height / 2f),
        )
        return
    }

    val accent = Palette.accent(colorIndex)
    val start = accent.start
    val end = accent.end
    val contentAlpha = if (dimmed) 0.55f else 1f

    if (glowColor != null && glowStrength > 0f) {
        val haloRadius = radius * 1.85f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    glowColor.copy(alpha = (if (isDark) 0.42f else 0.30f) * glowStrength * alpha),
                    glowColor.copy(alpha = (if (isDark) 0.12f else 0.08f) * glowStrength * alpha),
                    Color.Transparent,
                ),
                center = center,
                radius = haloRadius,
            ),
            radius = haloRadius,
            center = center,
        )
    }

    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0f to blend(start, Color.White, 0.38f),
                0.42f to start,
                0.82f to end,
                1f to blend(end, Color.Black, if (isDark) 0.22f else 0.12f),
            ),
            center = Offset(center.x - radius * 0.34f, center.y - radius * 0.42f),
            radius = radius * 1.95f,
        ),
        radius = radius,
        center = center,
        alpha = contentAlpha * alpha,
    )

    // Glassy crescent highlight
    drawArc(
        color = Color.White.copy(alpha = 0.32f * contentAlpha * alpha),
        startAngle = 198f,
        sweepAngle = 72f,
        useCenter = false,
        topLeft = Offset(center.x - radius * 0.82f, center.y - radius * 0.82f),
        size = Size(radius * 1.64f, radius * 1.64f),
        style = Stroke(width = radius * 0.085f, cap = StrokeCap.Round),
    )

    // Soft rim light
    drawCircle(
        color = Color.White.copy(alpha = (if (isDark) 0.28f else 0.65f) * contentAlpha * alpha),
        radius = radius,
        center = center,
        style = Stroke(width = (radius * 0.048f).coerceAtLeast(1.2.dp.toPx())),
    )

    val badge = AvatarBadge.fromId(avatarId)
    if (badge != null) {
        drawIntoCanvas { canvas ->
            AvatarBadgeArt.draw(
                canvas = canvas.nativeCanvas,
                badge = badge,
                cx = center.x,
                cy = center.y + radius * 0.03f,
                radius = radius * 0.88f,
                alpha = (255 * contentAlpha * alpha).toInt().coerceIn(0, 255),
            )
        }
    } else {
        val letter = measurer.measure(
            initial.firstInitial(),
            TextStyle(
                fontFamily = PlusJakarta,
                fontWeight = FontWeight.ExtraBold,
                fontSize = (radius * 0.86f).toSp(),
                letterSpacing = (-0.5).sp,
            ),
        )
        val topLeft = Offset(
            center.x - letter.size.width / 2f,
            center.y - letter.size.height / 2f - radius * 0.01f,
        )
        drawText(
            textLayoutResult = letter,
            color = Color.Black.copy(alpha = 0.22f * contentAlpha * alpha),
            topLeft = topLeft + Offset(0f, radius * 0.04f),
        )
        drawText(
            textLayoutResult = letter,
            color = Color.White.copy(alpha = 0.98f * contentAlpha * alpha),
            topLeft = topLeft,
        )
    }
}

/** Avatar lens used in lists, headers, onboarding and settings. */
@Composable
fun LensAvatar(
    initial: String,
    colorIndex: Int,
    modifier: Modifier = Modifier,
    avatarId: String? = null,
    size: Dp = 46.dp,
    dimmed: Boolean = false,
    glow: Boolean = false,
) {
    val c = CloserThemeDefaults.colors
    val measurer = rememberTextMeasurer()
    Canvas(modifier.size(size)) {
        val radius = this.size.minDimension / 2f
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        drawLens(
            center = center,
            radius = radius - if (glow) 2.dp.toPx() else 0f,
            colorIndex = colorIndex,
            initial = initial,
            measurer = measurer,
            avatarId = avatarId,
            isDark = c.isDark,
            dimmed = dimmed,
            glowColor = if (glow) Palette.accent(colorIndex).start else null,
            glowStrength = if (glow) 0.85f else 0f,
        )
    }
}
