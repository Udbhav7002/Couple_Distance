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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.closer.app.data.firstInitial
import com.closer.app.ui.theme.CloserThemeDefaults
import com.closer.app.ui.theme.Palette
import com.closer.app.ui.theme.PlusJakarta
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The expressive heart of Closer: two glossy lenses joined by a softly breathing
 * bridge with the live distance bead, optional cute avatar badges, orbiting
 * sparkles/hearts when close, and a gentle low-battery/charging badge.
 *
 * All text layouts and scratch paths are cached outside the draw pass so 60 fps
 * animations run with near-zero allocations.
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
    myAvatarId: String? = null,
    partnerAvatarId: String? = null,
    partnerBatteryPct: Int? = null,
    partnerIsCharging: Boolean? = null,
    makingTracks: Boolean = false,
    celebrating: Boolean = false,
    partnerWaiting: Boolean = false,
    myLabel: String? = null,
    partnerLabel: String? = null,
    showBead: Boolean = true,
    partnerDimmed: Boolean = false,
) {
    val c = CloserThemeDefaults.colors
    val myLetter = myInitial.firstInitial()
    val partnerLetter = partnerInitial.firstInitial()
    val glowing = (nearby || celebrating) && !partnerWaiting
    val reduced = rememberReducedMotion()

    val pulseState = if (!partnerWaiting && !reduced) {
        rememberInfiniteTransition(label = "lens-pulse").animateFloat(
            initialValue = if (glowing) 0.35f else 0.12f,
            targetValue = if (glowing) 1f else 0.36f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (glowing) 1400 else 2800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "lens-pulse-level",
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

    val orbitState = if (glowing && !reduced) {
        rememberInfiniteTransition(label = "sparkle-orbit").animateFloat(
            initialValue = 0f,
            targetValue = (Math.PI * 2.0).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "sparkle-angle",
        )
    } else null

    val measurer = rememberTextMeasurer()
    val scratchPath = remember { Path() }

    val beadText = if (refreshing) "…" else distanceText
    val showBattery = !partnerWaiting && (partnerIsCharging == true || (partnerBatteryPct != null && partnerBatteryPct in 0..20))
    val batteryText = when {
        !showBattery -> ""
        partnerIsCharging == true && partnerBatteryPct != null -> "⚡$partnerBatteryPct%"
        partnerIsCharging == true -> "⚡"
        else -> "$partnerBatteryPct%"
    }

    // Hoist text layout measurements outside Canvas draw lambda (zero per-frame text layout).
    val myLabelLayout = remember(myLabel) {
        myLabel?.let {
            measurer.measure(
                it,
                TextStyle(fontFamily = PlusJakarta, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 0.1.sp),
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
            )
        }
    }
    val partnerLabelLayout = remember(partnerLabel) {
        partnerLabel?.let {
            measurer.measure(
                it,
                TextStyle(fontFamily = PlusJakarta, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 0.1.sp),
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
            )
        }
    }
    val batteryLayout = remember(batteryText) {
        if (batteryText.isNotEmpty()) {
            measurer.measure(
                batteryText,
                TextStyle(fontFamily = PlusJakarta, fontWeight = FontWeight.Bold, fontSize = 9.sp, color = Color.White),
                maxLines = 1,
            )
        } else null
    }
    val beadLayout = remember(beadText, showBead) {
        if (showBead && beadText.isNotEmpty()) {
            measurer.measure(
                beadText,
                TextStyle(
                    fontFamily = PlusJakarta,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    letterSpacing = (-0.1).sp,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
                softWrap = false,
            )
        } else null
    }

    Canvas(modifier) {
        val pulseLevel = pulseState?.value ?: if (glowing) 0.75f else 0.2f
        val ringT = ringState?.value ?: 0f
        val trackProgress = trackState?.value ?: 0f
        val orbitAngle = orbitState?.value ?: 0f

        val h = size.height
        val w = size.width
        val showLabels = myLabelLayout != null || partnerLabelLayout != null
        val labelReserve = if (showLabels) 24.dp.toPx() else 0f
        val stageH = (h - labelReserve).coerceAtLeast(1f)
        val cy = stageH * 0.5f
        val lensR = min(stageH * 0.34f, w * 0.175f)
        val edgePad = w * 0.075f
        val left = Offset(edgePad + lensR, cy)
        val right = Offset(w - edgePad - lensR, cy)

        val bridgeStart = Offset(left.x + lensR * 0.82f, cy)
        val bridgeInset = if (partnerWaiting) lensR * 0.96f else lensR * 0.82f
        val bridgeEnd = Offset(right.x - bridgeInset, cy)
        val bridgeColor = if (glowing) c.rose.copy(alpha = 0.45f + 0.30f * pulseLevel) else c.bridgeIdle
        drawLine(
            color = bridgeColor,
            start = bridgeStart,
            end = bridgeEnd,
            strokeWidth = (if (glowing) 2.6f else 2.2f).dp.toPx(),
            cap = StrokeCap.Round,
        )

        if (trackProgress > 0f) {
            val span = (bridgeEnd.x - bridgeStart.x).coerceAtLeast(1f)
            val segLen = span * 0.30f
            val segStart = bridgeStart.x + (span - segLen).coerceAtLeast(0f) * trackProgress
            val energy = if (glowing) c.roseSoft else if (c.isDark) Color.White else c.rose
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, energy.copy(alpha = 0.95f), Color.Transparent),
                    startX = segStart,
                    endX = segStart + segLen,
                ),
                start = Offset(segStart, cy),
                end = Offset(segStart + segLen, cy),
                strokeWidth = 3.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(color = energy.copy(alpha = 0.92f), radius = 2.8.dp.toPx(), center = Offset(segStart + segLen * 0.55f, cy))
        }

        if (glowing && ringT > 0f) {
            val ringRadius = lensR * (1.08f + 0.42f * ringT)
            val ringAlpha = (1f - ringT) * (if (celebrating) 0.56f else 0.34f)
            val ringStroke = (if (celebrating) 2.2f else 1.6f).dp.toPx()
            drawCircle(color = c.rose.copy(alpha = ringAlpha), radius = ringRadius, center = left, style = Stroke(ringStroke))
            drawCircle(color = c.rose.copy(alpha = ringAlpha), radius = ringRadius, center = right, style = Stroke(ringStroke))
        }
        if (glowing) {
            val midX = (left.x + right.x) / 2f
            for (i in 0 until 3) {
                val a = orbitAngle + i * (Math.PI * 2.0 / 3.0).toFloat()
                val ox = midX + cos(a) * (w * 0.16f)
                val oy = cy - lensR * 0.90f + sin(a * 1.5f) * (stageH * 0.11f)
                val sizePx = (if (i == 0) 5.8f else 4.2f).dp.toPx()
                if (i == 0) {
                    drawMiniHeart(scratchPath, Offset(ox, oy), sizePx, c.rose.copy(alpha = 0.85f))
                } else {
                    drawSparkle(scratchPath, Offset(ox, oy), sizePx * 1.05f, c.coral.copy(alpha = 0.82f))
                }
            }
        }

        drawLens(
            center = left,
            radius = lensR,
            colorIndex = myColorIndex,
            initial = myLetter,
            avatarId = myAvatarId,
            isDark = c.isDark,
            measurer = measurer,
            glowColor = if (glowing) c.rose else Palette.accent(myColorIndex).start,
            glowStrength = if (glowing) 0.55f + 0.45f * pulseLevel else pulseLevel,
        )
        drawLens(
            center = right,
            radius = lensR,
            colorIndex = partnerColorIndex,
            initial = partnerLetter,
            avatarId = partnerAvatarId,
            isDark = c.isDark,
            measurer = measurer,
            dimmed = partnerDimmed,
            ghost = partnerWaiting,
            glowColor = if (glowing) c.rose else Palette.accent(partnerColorIndex).start,
            glowStrength = when {
                partnerWaiting -> 0f
                glowing -> 0.55f + 0.45f * pulseLevel
                else -> pulseLevel
            },
        )

        if (batteryLayout != null) {
            val badgeColor = if (partnerIsCharging == true) c.mint else c.amber
            val bw = batteryLayout.size.width + 10.dp.toPx()
            val bh = 17.dp.toPx()
            val bx = right.x + lensR * 0.44f - bw / 2f
            val by = right.y - lensR * 0.88f - bh / 2f
            drawRoundRect(
                color = c.surface,
                topLeft = Offset(bx - 1.5.dp.toPx(), by - 1.5.dp.toPx()),
                size = Size(bw + 3.dp.toPx(), bh + 3.dp.toPx()),
                cornerRadius = CornerRadius(bh / 2f + 1.dp.toPx()),
            )
            drawRoundRect(color = badgeColor, topLeft = Offset(bx, by), size = Size(bw, bh), cornerRadius = CornerRadius(bh / 2f))
            drawText(batteryLayout, topLeft = Offset(bx + (bw - batteryLayout.size.width) / 2f, by + (bh - batteryLayout.size.height) / 2f))
        }

        if (beadLayout != null) {
            val gap = ((right.x - lensR) - (left.x + lensR)).coerceAtLeast(1f)
            val beadH = (stageH * 0.30f).coerceAtMost(34.dp.toPx())
            val padX = beadH * 0.50f
            val maxBeadW = (gap - 8.dp.toPx()).coerceAtLeast(beadH * 1.3f)
            val maxTextW = (maxBeadW - padX * 2f).coerceAtLeast(1f)
            val textScale = if (beadLayout.size.width > maxTextW) {
                (maxTextW / beadLayout.size.width).coerceAtLeast(0.55f)
            } else 1f
            val drawnTextW = beadLayout.size.width * textScale
            val beadW = min(drawnTextW + padX * 2f, maxBeadW)
            val cx = (left.x + lensR + right.x - lensR) / 2f
            val top = cy - beadH / 2f
            val topLeft = Offset(cx - beadW / 2f, top)
            val beadSize = Size(beadW, beadH)
            val corner = CornerRadius(beadH / 2f)
            val warm = nearby && !partnerWaiting

            if (warm) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(c.rose.copy(alpha = 0.34f), Color.Transparent),
                        center = Offset(cx, cy),
                        radius = beadH * 2f,
                    ),
                    radius = beadH * 2f,
                    center = Offset(cx, cy),
                )
            }
            drawRoundRect(
                color = if (c.isDark) Color.Black.copy(alpha = 0.38f) else c.rose.copy(alpha = 0.14f),
                topLeft = Offset(topLeft.x, topLeft.y + 2.5.dp.toPx()),
                size = beadSize,
                cornerRadius = corner,
            )
            drawRoundRect(
                brush = if (warm) Brush.verticalGradient(listOf(c.roseDeep, c.rose))
                else Brush.verticalGradient(listOf(c.beadTop, c.beadBottom)),
                topLeft = topLeft,
                size = beadSize,
                cornerRadius = corner,
            )
            drawRoundRect(
                color = if (warm) Color.White.copy(alpha = 0.30f) else c.strokeStrong,
                topLeft = topLeft,
                size = beadSize,
                cornerRadius = corner,
                style = Stroke(width = 1.dp.toPx()),
            )
            withTransform({
                if (textScale < 1f) {
                    scale(scaleX = textScale, scaleY = textScale, pivot = Offset(cx, cy))
                }
            }) {
                drawText(
                    textLayoutResult = beadLayout,
                    color = if (warm) Color.White else c.beadText,
                    topLeft = Offset(cx - beadLayout.size.width / 2f, cy - beadLayout.size.height / 2f),
                )
            }
        }

        val labelTop = cy + lensR + 12.dp.toPx()
        if (myLabelLayout != null) {
            drawText(
                textLayoutResult = myLabelLayout,
                color = c.textSecondary,
                topLeft = Offset(left.x - myLabelLayout.size.width / 2f, labelTop),
            )
        }
        if (partnerLabelLayout != null) {
            drawText(
                textLayoutResult = partnerLabelLayout,
                color = when {
                    partnerWaiting -> c.textTertiary
                    glowing -> c.roseSoft
                    else -> c.textPrimary
                },
                topLeft = Offset(right.x - partnerLabelLayout.size.width / 2f, labelTop),
            )
        }
    }
}

private fun DrawScope.drawMiniHeart(path: Path, center: Offset, size: Float, color: Color) {
    path.reset()
    path.moveTo(center.x, center.y + size * 0.9f)
    path.cubicTo(center.x - size * 1.4f, center.y + size * 0.1f, center.x - size * 0.9f, center.y - size * 0.9f, center.x, center.y - size * 0.28f)
    path.cubicTo(center.x + size * 0.9f, center.y - size * 0.9f, center.x + size * 1.4f, center.y + size * 0.1f, center.x, center.y + size * 0.9f)
    path.close()
    drawPath(path, color)
}

private fun DrawScope.drawSparkle(path: Path, center: Offset, size: Float, color: Color) {
    path.reset()
    path.moveTo(center.x, center.y - size)
    path.lineTo(center.x + size * 0.28f, center.y - size * 0.28f)
    path.lineTo(center.x + size, center.y)
    path.lineTo(center.x + size * 0.28f, center.y + size * 0.28f)
    path.lineTo(center.x, center.y + size)
    path.lineTo(center.x - size * 0.28f, center.y + size * 0.28f)
    path.lineTo(center.x - size, center.y)
    path.lineTo(center.x - size * 0.28f, center.y - size * 0.28f)
    path.close()
    drawPath(path, color)
}
