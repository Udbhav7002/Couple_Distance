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
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.closer.app.data.firstInitial
import com.closer.app.ui.theme.PlusJakarta
import com.closer.app.ui.theme.Palette

/** Linear sRGB blend between two colors, used for lens highlights and shadows. */
internal fun blend(a: Color, b: Color, t: Float): Color = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = a.alpha + (b.alpha - a.alpha) * t,
)

/**
 * The signature Closer lens: a glossy gradient disc lit from the top-left,
 * a glassy crescent highlight, a crisp rim, and a bold monogram — or a
 * dashed "ghost" ring when a partner hasn't joined yet.
 */
internal fun DrawScope.drawLens(
    center: Offset,
    radius: Float,
    colorIndex: Int,
    initial: String,
    measurer: TextMeasurer,
    alpha: Float = 1f,
    dimmed: Boolean = false,
    ghost: Boolean = false,
    glowColor: Color? = null,
    glowStrength: Float = 0f,
) {
    if (ghost) {
        drawCircle(color = Color.White.copy(alpha = 0.045f * alpha), radius = radius, center = center)
        drawCircle(
            color = Color.White.copy(alpha = 0.30f * alpha),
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
                color = Color.White.copy(alpha = 0.42f * alpha),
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

    // Soft halo behind the lens
    if (glowColor != null && glowStrength > 0f) {
        val haloRadius = radius * 1.85f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    glowColor.copy(alpha = 0.40f * glowStrength * alpha),
                    glowColor.copy(alpha = 0.10f * glowStrength * alpha),
                    Color.Transparent,
                ),
                center = center,
                radius = haloRadius,
            ),
            radius = haloRadius,
            center = center,
        )
    }

    // Gradient body: lit from the top-left, deepening toward the bottom-right
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0f to blend(start, Color.White, 0.34f),
                0.42f to start,
                0.82f to end,
                1f to blend(end, Color.Black, 0.24f),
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
        color = Color.White.copy(alpha = 0.26f * contentAlpha * alpha),
        startAngle = 198f,
        sweepAngle = 72f,
        useCenter = false,
        topLeft = Offset(center.x - radius * 0.82f, center.y - radius * 0.82f),
        size = Size(radius * 1.64f, radius * 1.64f),
        style = Stroke(width = radius * 0.085f, cap = StrokeCap.Round),
    )

    // Crisp rim light
    drawCircle(
        color = Color.White.copy(alpha = 0.26f * contentAlpha * alpha),
        radius = radius,
        center = center,
        style = Stroke(width = (radius * 0.045f).coerceAtLeast(1.2.dp.toPx())),
    )

    // Monogram with a soft drop shadow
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
        color = Color.Black.copy(alpha = 0.28f * contentAlpha * alpha),
        topLeft = topLeft + Offset(0f, radius * 0.045f),
    )
    drawText(
        textLayoutResult = letter,
        color = Color.White.copy(alpha = 0.97f * contentAlpha * alpha),
        topLeft = topLeft,
    )
}

/** Avatar lens used in lists, headers and the settings sheet. */
@Composable
fun LensAvatar(
    initial: String,
    colorIndex: Int,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    dimmed: Boolean = false,
    glow: Boolean = false,
) {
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
            dimmed = dimmed,
            glowColor = if (glow) Palette.accent(colorIndex).start else null,
            glowStrength = if (glow) 0.85f else 0f,
        )
    }
}
