package com.closer.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.closer.app.data.firstInitial
import com.closer.app.ui.theme.CloserColors
import com.closer.app.ui.theme.Palette
import com.closer.app.ui.theme.PlusJakarta
import kotlin.math.min

/**
 * The hero of Closer: two glossy lenses (you and your partner) joined by a
 * bridge with the live distance resting on it like a bead.
 *
 * - Idle: crisp white distance bead on a quiet bridge.
 * - Nearby / celebrating: warm rose glow, expanding rings and a rose bead.
 * - Making tracks: a comet of light sweeps along the bridge while syncing.
 * - Partner waiting: the partner lens becomes a dashed ghost ring.
 */
@Composable
fun SpectaclesVisual(
    myInitial: String,
    partnerInitial: String,
    myColorIndex: Int,
    partnerColorIndex: Int,
    distanceText: String,
    nearby: Boolean,
    refreshing: Boolean,
    modifier: Modifier = Modifier,
    makingTracks: Boolean = false,
    celebrating: Boolean = false,
    partnerWaiting: Boolean = false,
    myLabel: String? = null,
    partnerLabel: String? = null,
    showBead: Boolean = true,
    partnerDimmed: Boolean = false,
) {
    val myLetter = myInitial.firstInitial()
    val partnerLetter = partnerInitial.firstInitial()
    val glowing = (nearby || celebrating) && !partnerWaiting
    val reduced = rememberReducedMotion()

    // Decorative motion is created only while it is actually visible, and each
    // animated value is read inside the Canvas draw lambda so frames redraw
    // the canvas without recomposing this composable.
    val pulseState = if (glowing && !reduced) {
        rememberInfiniteTransition(label = "nearby-pulse").animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "nearby-pulse-level",
        )
    } else null

    val ringState = if (glowing && !reduced) {
        rememberInfiniteTransition(label = "nearby-ring").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "nearby-ring-progress",
        )
    } else null

    val trackState = if (makingTracks && !partnerWaiting && !reduced) {
        rememberInfiniteTransition(label = "tracks-shimmer").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "tracks-progress",
        )
    } else null

    val measurer = rememberTextMeasurer()

    Canvas(modifier) {
        // Draw-phase reads: updating these invalidates only the draw pass.
        val pulseLevel = when {
            pulseState != null -> pulseState.value
            glowing -> 0.75f
            else -> 0f
        }
        val ringT = ringState?.value ?: 0f
        val trackProgress = trackState?.value ?: 0f

        val h = size.height
        val w = size.width
        val showLabels = myLabel != null || partnerLabel != null
        val labelReserve = if (showLabels) 22.dp.toPx() else 0f
        val stageH = (h - labelReserve).coerceAtLeast(1f)
        val cy = stageH * 0.5f
        val lensR = min(stageH * 0.335f, w * 0.175f)
        val edgePad = w * 0.075f
        val left = Offset(edgePad + lensR, cy)
        val right = Offset(w - edgePad - lensR, cy)

        // ---- bridge ----
        val bridgeStart = Offset(left.x + lensR * 0.82f, cy)
        val bridgeInset = if (partnerWaiting) lensR * 0.96f else lensR * 0.82f
        val bridgeEnd = Offset(right.x - bridgeInset, cy)
        val bridgeColor = if (glowing) {
            CloserColors.Rose.copy(alpha = 0.42f + 0.28f * pulseLevel)
        } else {
            Color.White.copy(alpha = 0.16f)
        }
        drawLine(
            color = bridgeColor,
            start = bridgeStart,
            end = bridgeEnd,
            strokeWidth = 2.2.dp.toPx(),
            cap = StrokeCap.Round,
        )

        if (trackProgress > 0f) {
            val span = (bridgeEnd.x - bridgeStart.x).coerceAtLeast(1f)
            val segLen = span * 0.30f
            val segStart = bridgeStart.x + (span - segLen).coerceAtLeast(0f) * trackProgress
            val energy = if (glowing) CloserColors.RoseSoft else Color.White
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, energy.copy(alpha = 0.95f), Color.Transparent),
                    startX = segStart,
                    endX = segStart + segLen,
                ),
                start = Offset(segStart, cy),
                end = Offset(segStart + segLen, cy),
                strokeWidth = 3.4.dp.toPx(),
                cap = StrokeCap.Round,
            )
            // Bright head of the comet
            drawCircle(
                color = energy.copy(alpha = 0.9f),
                radius = 2.6.dp.toPx(),
                center = Offset(segStart + segLen * 0.55f, cy),
            )
        }

        // ---- expanding rings while nearby ----
        if (glowing && ringT > 0f) {
            val ringRadius = lensR * (1.08f + 0.40f * ringT)
            val ringAlpha = (1f - ringT) * (if (celebrating) 0.55f else 0.34f)
            val ringStroke = (if (celebrating) 2.2f else 1.6f).dp.toPx()
            for (center in listOf(left, right)) {
                drawCircle(
                    color = CloserColors.Rose.copy(alpha = ringAlpha),
                    radius = ringRadius,
                    center = center,
                    style = Stroke(width = ringStroke),
                )
            }
        }

        // ---- lenses ----
        drawLens(
            center = left,
            radius = lensR,
            colorIndex = myColorIndex,
            initial = myLetter,
            measurer = measurer,
            glowColor = if (glowing) CloserColors.Rose else Palette.accent(myColorIndex).start,
            glowStrength = if (glowing) 0.55f + 0.45f * pulseLevel else 0.22f,
        )
        drawLens(
            center = right,
            radius = lensR,
            colorIndex = partnerColorIndex,
            initial = partnerLetter,
            measurer = measurer,
            dimmed = partnerDimmed,
            ghost = partnerWaiting,
            glowColor = if (glowing) CloserColors.Rose else Palette.accent(partnerColorIndex).start,
            glowStrength = when {
                partnerWaiting -> 0f
                glowing -> 0.55f + 0.45f * pulseLevel
                else -> 0.22f
            },
        )

        // ---- distance bead ----
        if (showBead) {
            val text = if (refreshing) "…" else distanceText
            if (text.isNotEmpty()) {
                val gap = ((right.x - lensR) - (left.x + lensR)).coerceAtLeast(1f)
                val beadH = (stageH * 0.30f).coerceAtMost(34.dp.toPx())
                val padX = beadH * 0.58f
                val maxBeadW = (gap - 8.dp.toPx()).coerceAtLeast(beadH * 1.3f)
                val style = TextStyle(
                    fontFamily = PlusJakarta,
                    fontWeight = FontWeight.Bold,
                    fontSize = (beadH * 0.48f).toSp(),
                    letterSpacing = (-0.1).sp,
                    fontFeatureSettings = "tnum",
                )
                var layout = measurer.measure(text, style, maxLines = 1, softWrap = false)
                val maxTextW = maxBeadW - padX * 2f
                if (layout.size.width > maxTextW && layout.size.width > 0) {
                    val scale = (maxTextW / layout.size.width).coerceAtLeast(0.4f)
                    layout = measurer.measure(
                        text,
                        style.copy(fontSize = style.fontSize * scale),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                val beadW = min(layout.size.width + padX * 2f, maxBeadW)
                val cx = (left.x + lensR + right.x - lensR) / 2f
                val top = cy - beadH / 2f
                val topLeft = Offset(cx - beadW / 2f, top)
                val beadSize = Size(beadW, beadH)
                val corner = CornerRadius(beadH / 2f)
                val warm = nearby && !partnerWaiting

                if (warm) {
                    // Soft rose halo so the bead feels lit
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(CloserColors.Rose.copy(alpha = 0.36f), Color.Transparent),
                            center = Offset(cx, cy),
                            radius = beadH * 2f,
                        ),
                        radius = beadH * 2f,
                        center = Offset(cx, cy),
                    )
                }

                // Soft drop shadow
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.42f),
                    topLeft = Offset(topLeft.x, topLeft.y + 2.5.dp.toPx()),
                    size = beadSize,
                    cornerRadius = corner,
                )

                drawRoundRect(
                    brush = if (warm) {
                        Brush.verticalGradient(listOf(CloserColors.RoseDeep, Color(0xFFC9365C)))
                    } else {
                        Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE4E8EF)))
                    },
                    topLeft = topLeft,
                    size = beadSize,
                    cornerRadius = corner,
                )
                drawRoundRect(
                    color = if (warm) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.85f),
                    topLeft = topLeft,
                    size = beadSize,
                    cornerRadius = corner,
                    style = Stroke(width = 1.dp.toPx()),
                )

                drawText(
                    textLayoutResult = layout,
                    color = if (warm) Color.White else CloserColors.InkOnLight,
                    topLeft = Offset(
                        cx - layout.size.width / 2f,
                        cy - layout.size.height / 2f,
                    ),
                )
            }
        }

        // ---- name labels under each lens ----
        val maxLabelW = (w * 0.40f).toInt().coerceAtLeast(1)
        val labelTop = cy + lensR + 12.dp.toPx()
        if (myLabel != null) {
            val layout = measurer.measure(
                myLabel,
                TextStyle(
                    fontFamily = PlusJakarta,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    letterSpacing = 0.1.sp,
                ),
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                constraints = Constraints(maxWidth = maxLabelW),
            )
            drawText(
                textLayoutResult = layout,
                color = CloserColors.TextSecondary,
                topLeft = Offset(left.x - layout.size.width / 2f, labelTop),
            )
        }
        if (partnerLabel != null) {
            val layout = measurer.measure(
                partnerLabel,
                TextStyle(
                    fontFamily = PlusJakarta,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    letterSpacing = 0.1.sp,
                ),
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                constraints = Constraints(maxWidth = maxLabelW),
            )
            drawText(
                textLayoutResult = layout,
                color = when {
                    partnerWaiting -> CloserColors.TextTertiary
                    glowing -> CloserColors.RoseSoft
                    else -> CloserColors.TextPrimary
                },
                topLeft = Offset(right.x - layout.size.width / 2f, labelTop),
            )
        }
    }
}
