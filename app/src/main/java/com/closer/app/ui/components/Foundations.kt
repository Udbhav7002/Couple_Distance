package com.closer.app.ui.components

import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.closer.app.data.DeepLinkParser
import com.closer.app.ui.theme.CloserThemeDefaults
import com.closer.app.ui.theme.PlusJakarta

/**
 * Dual-theme ambient canvas:
 * - Afterglow (dark): velvety ink lit by rose, lavender, and warm ember glows.
 * - Blush (light): creamy blush-ivory lit by pastel strawberry, lavender, and peach clouds.
 */
@Composable
fun AmbientGlassBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val c = CloserThemeDefaults.colors
    val roseAlpha = if (c.isDark) 0.24f else 0.42f
    val violetAlpha = if (c.isDark) 0.20f else 0.36f
    val warmAlpha = if (c.isDark) 0.09f else 0.34f
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(c.ink)
            .drawBehind {
                val w = size.width
                val h = size.height
                drawRect(
                    Brush.radialGradient(
                        colorStops = arrayOf(
                            0f to c.auroraRose.copy(alpha = roseAlpha),
                            0.44f to c.auroraWarm.copy(alpha = roseAlpha * 0.32f),
                            1f to Color.Transparent,
                        ),
                        center = Offset(w * 0.04f, h * 0.04f),
                        radius = w * 1.08f,
                    ),
                )
                drawRect(
                    Brush.radialGradient(
                        colorStops = arrayOf(
                            0f to c.auroraViolet.copy(alpha = violetAlpha),
                            0.48f to c.auroraViolet.copy(alpha = violetAlpha * 0.28f),
                            1f to Color.Transparent,
                        ),
                        center = Offset(w * 1.02f, h * 0.16f),
                        radius = w * 0.96f,
                    ),
                )
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(c.auroraWarm.copy(alpha = warmAlpha), Color.Transparent),
                        center = Offset(w * 0.5f, h * 1.02f),
                        radius = w * 0.98f,
                    ),
                )
            },
        content = content,
    )
}

/** Pillowy frosted card supporting both Blush Pastel and Afterglow themes. */
@Composable
fun CloserCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    accent: Boolean = false,
    contentPadding: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = CloserThemeDefaults.colors
    Column(
        modifier = modifier
            .clip(shape)
            .background(c.cardBrush)
            .border(
                width = 1.dp,
                brush = if (accent) c.roseStrokeBrush else c.cardStrokeBrush,
                shape = shape,
            )
            .padding(contentPadding),
        content = content,
    )
}

/** Tiny uppercase eyebrow label used above codes and grouped content. */
@Composable
fun Eyebrow(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = CloserThemeDefaults.colors.roseSoft,
) {
    Text(
        text = text.uppercase(),
        fontFamily = PlusJakarta,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.8.sp,
        color = color,
        modifier = modifier,
    )
}

/** The Closer brand mark: two lit lenses joined by a bridge with a glowing rose bead. */
@Composable
fun CloserMark(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
) {
    val c = CloserThemeDefaults.colors
    val ringStart = if (c.isDark) Color.White else c.textPrimary
    val ringEnd = if (c.isDark) c.roseSoft.copy(alpha = 0.85f) else c.roseDeep
    val bridge = if (c.isDark) Color.White.copy(alpha = 0.82f) else c.textPrimary.copy(alpha = 0.72f)
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cy = h / 2f
        val r = w * 0.165f
        val lx = w * 0.235f
        val rx = w * 0.765f
        val stroke = (w * 0.078f).coerceAtLeast(1.4.dp.toPx())
        val lensBrush = Brush.linearGradient(
            colors = listOf(ringStart, ringEnd),
            start = Offset(0f, 0f),
            end = Offset(w, h),
        )
        drawLine(
            color = bridge,
            start = Offset(lx + r * 0.5f, cy),
            end = Offset(rx - r * 0.5f, cy),
            strokeWidth = stroke * 0.8f,
            cap = StrokeCap.Round,
        )
        drawCircle(brush = lensBrush, radius = r, center = Offset(lx, cy), style = Stroke(stroke))
        drawCircle(brush = lensBrush, radius = r, center = Offset(rx, cy), style = Stroke(stroke))
        drawCircle(
            color = c.rose.copy(alpha = 0.24f),
            radius = r * 0.96f,
            center = Offset(w / 2f, cy),
        )
        drawCircle(color = c.rose, radius = r * 0.60f, center = Offset(w / 2f, cy))
    }
}

/** A softly pulsing status dot with a halo. */
@Composable
fun PulseDot(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 7.dp,
    pulsing: Boolean = true,
) {
    val reduced = rememberReducedMotion()
    val active = pulsing && !reduced
    val level = if (active) {
        rememberInfiniteTransition(label = "pulse-dot").animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1300, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pulse-dot-level",
        )
    } else null
    Canvas(modifier.size(size * 2.2f)) {
        val glow = if (active) (level?.value ?: 0.6f) else 0.6f
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        drawCircle(color.copy(alpha = 0.28f * glow), radius = this.size.minDimension * 0.46f, center = center)
        drawCircle(color, radius = this.size.minDimension * 0.23f, center = center)
    }
}

/** Status capsule used across headers and the hero stage. */
@Composable
fun StatusBadge(
    text: String,
    modifier: Modifier = Modifier,
    dotColor: Color? = null,
    pulsing: Boolean = true,
    contentColor: Color = CloserThemeDefaults.colors.textSecondary,
) {
    val c = CloserThemeDefaults.colors
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(c.chipSurface)
            .border(1.dp, c.stroke, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (dotColor != null) {
                PulseDot(color = dotColor, size = 6.dp, pulsing = pulsing)
                Spacer(Modifier.size(1.dp))
            }
            Text(
                text = text,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

/** Launches the Android share sheet with a clean, readable pairing code message. */
fun shareCoupleInvite(context: Context, code: String) {
    val cleanCode = DeepLinkParser.sanitizeCode(code)
    val spaced = if (cleanCode.length == 8) "${cleanCode.substring(0, 4)} ${cleanCode.substring(4)}" else cleanCode
    val text = """
        Come closer with me on Closer!
        Pair with me using code: $spaced
    """.trimIndent()

    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Share code with your partner"))
}
