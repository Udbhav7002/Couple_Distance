package com.closer.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.closer.app.data.ShareMode
import com.closer.app.location.DistanceMath
import com.closer.app.location.DistanceMilestone
import com.closer.app.ui.components.PulseDot
import com.closer.app.ui.components.SpectaclesVisual
import com.closer.app.ui.theme.CloserColors
import com.closer.app.ui.theme.PlusJakarta

private data class HeroDistanceState(val label: String?, val nearby: Boolean)

/**
 * The paired hero: an aurora-lit glass stage holding the spectacles, the
 * animated distance readout, milestone and bearing. When a nudge is sent,
 * a burst of small hearts drifts up from your lens.
 */
@Composable
fun HeroStage(
    modifier: Modifier = Modifier,
    myInitial: String,
    myColorIndex: Int,
    partnerInitial: String,
    partnerColorIndex: Int,
    partnerName: String,
    distanceM: Double?,
    nearby: Boolean,
    celebrating: Boolean,
    refreshing: Boolean,
    makingTracks: Boolean,
    milestone: DistanceMilestone,
    bearing: Float?,
    mode: ShareMode,
    mySharingOn: Boolean,
    partnerSharingOn: Boolean,
    partnerUpdatedAtMs: Long?,
    nowMs: Long,
    nudgeBeat: Int,
) {
    val shape = RoundedCornerShape(30.dp)
    val warm = nearby || celebrating
    val glowLevel by animateFloatAsState(
        targetValue = if (warm) 1f else 0.55f,
        animationSpec = tween(durationMillis = 500),
        label = "stage-glow",
    )
    val heroDescription = buildString {
        append("Distance to $partnerName: ")
        append(distanceM?.let { DistanceMath.formatDistance(it) } ?: "waiting for a location")
        if (warm && milestone != DistanceMilestone.FAR) append(", ${milestone.label}")
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xF2191C28), Color(0xFA0D0F16))))
            .border(
                width = 1.dp,
                brush = if (warm) CloserColors.RoseStrokeBrush else CloserColors.CardStrokeBrush,
                shape = shape,
            ),
    ) {
        // Inner aurora wash behind the spectacles
        Canvas(
            modifier = Modifier
                .matchParentSize()
                .semantics { contentDescription = heroDescription },
        ) {
            val w = size.width
            val h = size.height
            val center = Offset(w * 0.5f, h * 0.36f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        CloserColors.Rose.copy(alpha = 0.28f * glowLevel),
                        Color(0xFF7C6CFF).copy(alpha = 0.10f * glowLevel),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = w * 0.66f,
                ),
                radius = w * 0.66f,
                center = center,
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 15.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Status row
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeroStatusBadge(
                    refreshing = refreshing,
                    mode = mode,
                    mySharingOn = mySharingOn,
                )
                Spacer(Modifier.weight(1f))
                val updatedText = when {
                    !partnerSharingOn -> "Partner paused"
                    partnerUpdatedAtMs == null -> "Waiting for their location"
                    else -> "Updated ${DistanceMath.relativeTime(partnerUpdatedAtMs, nowMs)}"
                }
                Text(
                    text = updatedText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = CloserColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(4.dp))

            SpectaclesVisual(
                myInitial = myInitial,
                partnerInitial = partnerInitial,
                myColorIndex = myColorIndex,
                partnerColorIndex = partnerColorIndex,
                distanceText = distanceM?.let { DistanceMath.formatDistance(it) } ?: "no fix",
                nearby = nearby,
                refreshing = refreshing,
                makingTracks = makingTracks,
                celebrating = celebrating,
                myLabel = "You",
                partnerLabel = partnerName,
                partnerDimmed = !partnerSharingOn,
                modifier = Modifier.fillMaxWidth().height(140.dp),
            )

            Spacer(Modifier.height(2.dp))

            Box(modifier = Modifier.height(74.dp), contentAlignment = Alignment.Center) {
                AnimatedHeroDistance(distanceM = distanceM, nearby = warm)
            }

            // Milestone + bearing
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedVisibility(
                    visible = milestone != DistanceMilestone.FAR,
                    enter = fadeIn(tween(220)) + scaleIn(tween(260), initialScale = 0.86f),
                    exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.9f),
                ) {
                    MilestonePill(milestone = milestone, celebrating = celebrating)
                }
                if (bearing != null && distanceM != null && distanceM > 50.0) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.055f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Navigation,
                            contentDescription = "Bearing",
                            tint = CloserColors.RoseSoft,
                            modifier = Modifier.size(13.dp).rotate(bearing),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${compassLabel(bearing)} · toward $partnerName",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CloserColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Delight layer: hearts drifting up from your lens on nudge
        HeartBurst(
            trigger = nudgeBeat,
            modifier = Modifier.matchParentSize(),
        )
    }
}

@Composable
private fun HeroStatusBadge(
    refreshing: Boolean,
    mode: ShareMode,
    mySharingOn: Boolean,
) {
    val shape = RoundedCornerShape(50)
    val (label, color, pulsing) = when {
        refreshing -> Triple("Syncing", CloserColors.RoseSoft, true)
        !mySharingOn -> Triple("Paused", CloserColors.Amber, false)
        mode == ShareMode.LIVE -> Triple("Live", CloserColors.Mint, true)
        else -> Triple("Eco", CloserColors.MintSoft, false)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.055f))
            .border(1.dp, Color.White.copy(alpha = 0.09f), shape)
            .padding(start = 4.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
    ) {
        PulseDot(color = color, size = 6.dp, pulsing = pulsing)
        Spacer(Modifier.width(1.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = CloserColors.TextPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun AnimatedHeroDistance(
    distanceM: Double?,
    nearby: Boolean,
) {
    val state = HeroDistanceState(
        label = distanceM?.let { DistanceMath.formatDistance(it) },
        nearby = nearby,
    )
    AnimatedContent(
        targetState = state,
        transitionSpec = {
            (fadeIn(tween(240)) + slideInVertically(tween(300)) { it / 4 })
                .togetherWith(fadeOut(tween(140)) + slideOutVertically(tween(160)) { -it / 6 })
        },
        contentAlignment = Alignment.Center,
        label = "hero-distance",
    ) { target ->
        if (target.label != null) {
            Text(
                text = target.label,
                maxLines = 1,
                style = TextStyle(
                    fontFamily = PlusJakarta,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 62.sp,
                    letterSpacing = (-2.4).sp,
                    fontFeatureSettings = "tnum",
                    brush = if (target.nearby) CloserColors.RoseTextGradient else CloserColors.IvoryTextGradient,
                ),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else {
            Text(
                text = "No fix yet",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = CloserColors.TextSecondary,
            )
        }
    }
}

@Composable
private fun MilestonePill(
    milestone: DistanceMilestone,
    celebrating: Boolean,
) {
    val scale by animateFloatAsState(
        targetValue = if (celebrating) 1.07f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 300f),
        label = "milestone-scale",
    )
    val shape = RoundedCornerShape(50)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .scale(scale)
            .clip(shape)
            .background(CloserColors.Rose.copy(alpha = 0.14f))
            .border(1.dp, CloserColors.Rose.copy(alpha = 0.36f), shape)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = CloserColors.RoseSoft,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = milestone.label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = CloserColors.RoseSoft,
        )
    }
}

/**
 * Tiny heart burst: seven soft hearts rise and fade from your lens.
 * Draw-only (no recomposition per frame) and skipped under reduced motion.
 */
@Composable
private fun HeartBurst(
    trigger: Int,
    modifier: Modifier = Modifier,
) {
    val reduced = com.closer.app.ui.components.rememberReducedMotion()
    val progress = remember { Animatable(1f) }
    LaunchedEffect(trigger) {
        if (trigger > 0 && !reduced) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMillis = 1150, easing = FastOutSlowInEasing))
        }
    }
    Canvas(modifier = modifier) {
        val p = progress.value
        if (p >= 1f) return@Canvas
        val w = size.width
        val h = size.height
        val count = 8
        for (i in 0 until count) {
            val seed = ((i * 37) % 11) / 10f
            val delay = i * 0.055f
            val t = ((p - delay) / (1f - delay)).coerceIn(0f, 1f)
            if (t <= 0f) continue
            val eased = 1f - (1f - t) * (1f - t)
            // Hearts rise from your (left) lens near the top-left of the stage.
            val startX = w * (0.20f + 0.12f * seed)
            val startY = h * (0.27f + 0.05f * seed)
            val x = startX + (seed - 0.42f) * w * 0.36f * eased
            val y = startY - h * (0.20f + 0.16f * seed) * eased
            val alpha = (1f - t).coerceIn(0f, 1f)
            val heartSize = (w * 0.019f) * (0.7f + 0.7f * seed) * (0.6f + 0.4f * eased)
            val color = when (i % 3) {
                0 -> CloserColors.Coral
                1 -> CloserColors.Rose
                else -> CloserColors.RoseSoft
            }
            drawHeart(center = Offset(x, y), size = heartSize, color = color, alpha = alpha)
        }
    }
}

private fun DrawScope.drawHeart(center: Offset, size: Float, color: Color, alpha: Float) {
    val s = size
    val path = Path().apply {
        moveTo(center.x, center.y + s * 0.95f)
        cubicTo(
            center.x - s * 1.5f, center.y + s * 0.05f,
            center.x - s * 0.95f, center.y - s * 1.0f,
            center.x, center.y - s * 0.3f,
        )
        cubicTo(
            center.x + s * 0.95f, center.y - s * 1.0f,
            center.x + s * 1.5f, center.y + s * 0.05f,
            center.x, center.y + s * 0.95f,
        )
        close()
    }
    drawPath(path = path, color = color.copy(alpha = alpha.coerceIn(0f, 1f)))
}

/** 16-point compass label for a bearing in degrees (0 = north). */
internal fun compassLabel(bearing: Float): String {
    val labels = arrayOf(
        "N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE",
        "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW",
    )
    val idx = ((bearing / 22.5f).let { kotlin.math.round(it).toInt() } % 16 + 16) % 16
    return labels[idx]
}

/** Fixed-height helper so action rows line up across cards. */
@Composable
internal fun RowDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Color.White.copy(alpha = 0.06f)),
    )
}

/** Shared small icon-tile used in cards. */
@Composable
internal fun IconTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 38.dp,
    iconSize: androidx.compose.ui.unit.Dp = 19.dp,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(tint.copy(alpha = 0.16f))
            .border(1.dp, tint.copy(alpha = 0.28f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}
