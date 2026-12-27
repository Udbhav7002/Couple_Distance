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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.closer.app.ui.theme.CloserColors

/**
 * The "afterglow" canvas: deep ink lit by three soft radial washes of rose,
 * violet and warm ember. Static by design — depth without burning battery.
 */
@Composable
fun AmbientGlassBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CloserColors.Ink)
            .drawBehind {
                val w = size.width
                val h = size.height
                // Rose dawn — top-left
                drawRect(
                    Brush.radialGradient(
                        colorStops = arrayOf(
                            0f to CloserColors.Rose.copy(alpha = 0.24f),
                            0.42f to Color(0xFFFF6B5E).copy(alpha = 0.07f),
                            1f to Color.Transparent,
                        ),
                        center = Offset(w * 0.02f, h * 0.03f),
                        radius = w * 1.05f,
                    ),
                )
                // Violet dusk — top-right
                drawRect(
                    Brush.radialGradient(
                        colorStops = arrayOf(
                            0f to Color(0xFF6C63FF).copy(alpha = 0.20f),
                            0.48f to Color(0xFF6C63FF).copy(alpha = 0.05f),
                            1f to Color.Transparent,
                        ),
                        center = Offset(w * 1.04f, h * 0.17f),
                        radius = w * 0.95f,
                    ),
                )
                // Warm ember — bottom bloom
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFFFF8A5C).copy(alpha = 0.08f), Color.Transparent),
                        center = Offset(w * 0.5f, h * 1.04f),
                        radius = w * 0.95f,
                    ),
                )
            },
        content = content,
    )
}

/**
 * A translucent glass card with a top-lit hairline border.
 * `accent = true` switches the rim to a warm rose highlight.
 */
@Composable
fun CloserCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(26.dp),
    accent: Boolean = false,
    contentPadding: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .clip(shape)
            .background(CloserColors.CardBrush)
            .border(
                width = 1.dp,
                brush = if (accent) CloserColors.RoseStrokeBrush else CloserColors.CardStrokeBrush,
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
    color: Color = CloserColors.RoseSoft,
) {
    Text(
        text = text.uppercase(),
        fontFamily = com.closer.app.ui.theme.PlusJakarta,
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
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cy = h / 2f
        val r = w * 0.165f
        val lx = w * 0.235f
        val rx = w * 0.765f
        val stroke = (w * 0.075f).coerceAtLeast(1.4.dp.toPx())
        val lensBrush = Brush.linearGradient(
            colors = listOf(Color.White, Color(0xFFFFE3EA)),
            start = Offset(0f, 0f),
            end = Offset(w, h),
        )
        drawLine(
            color = Color.White.copy(alpha = 0.82f),
            start = Offset(lx + r * 0.5f, cy),
            end = Offset(rx - r * 0.5f, cy),
            strokeWidth = stroke * 0.8f,
            cap = StrokeCap.Round,
        )
        drawCircle(brush = lensBrush, radius = r, center = Offset(lx, cy), style = Stroke(stroke))
        drawCircle(brush = lensBrush, radius = r, center = Offset(rx, cy), style = Stroke(stroke))
        drawCircle(
            color = CloserColors.Rose.copy(alpha = 0.22f),
            radius = r * 0.95f,
            center = Offset(w / 2f, cy),
        )
        drawCircle(color = CloserColors.Rose, radius = r * 0.58f, center = Offset(w / 2f, cy))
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
    // Only animate while pulsing; the value is read in the draw phase.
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
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        drawCircle(color.copy(alpha = 0.26f * glow), radius = this.size.minDimension * 0.46f, center = c)
        drawCircle(color, radius = this.size.minDimension * 0.23f, center = c)
    }
}

/** Empty-state / status capsule used on the hero stage. */
@Composable
fun StatusBadge(
    text: String,
    modifier: Modifier = Modifier,
    dotColor: Color? = null,
    pulsing: Boolean = true,
    contentColor: Color = CloserColors.TextSecondary,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.055f))
            .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.layout.Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (dotColor != null) {
                PulseDot(color = dotColor, size = 6.dp, pulsing = pulsing)
                androidx.compose.foundation.layout.Spacer(Modifier.size(1.dp))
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

/** Launches the Android share sheet with a warm invite for the partner. */
fun shareCoupleInvite(context: Context, code: String) {
    val cleanCode = code.trim().uppercase()
    val text = """
        Join me on Closer so we can see our live distance in real time.

        1. Download the app: https://github.com/Udbhav7002/Couple_Distance/releases/latest
        2. Open Closer and enter our pairing code: $cleanCode

        Can't wait to see how close we get!
    """.trimIndent()

    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Share invite with your partner"))
}
