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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.closer.app.data.ShareMode
import com.closer.app.location.DistanceMath
import com.closer.app.location.DistanceMilestone
import com.closer.app.ui.components.PulseDot
import com.closer.app.ui.components.SpectaclesVisual
import com.closer.app.ui.components.rememberReducedMotion
import com.closer.app.ui.theme.CloserThemeDefaults
import com.closer.app.ui.theme.PlusJakarta
import kotlin.math.round

private data class HeroDistanceState(val label: String?, val nearby: Boolean)

/**
 * The paired hero stage: dual-theme aurora card housing the expressive Spectacles,
 * animated distance readout, milestone sweet caption, bearing, heart burst on
 * nudge, and heart-confetti celebration when crossing into a closer tier.
 */
@Composable
fun HeroStage(
    modifier: Modifier = Modifier,
    myInitial: String,
    myColorIndex: Int,
    myAvatarId: String? = null,
    partnerInitial: String,
    partnerColorIndex: Int,
    partnerAvatarId: String? = null,
    partnerName: String,
    partnerBatteryPct: Int? = null,
    partnerIsCharging: Boolean? = null,
    distanceM: Double?,
    nearby: Boolean,
    celebrating: Boolean,
    refreshing: Boolean,
    makingTracks: Boolean,
    milestone: DistanceMilestone,
    accuracyNote: String? = null,
    bearing: Float?,
    mode: ShareMode,
    mySharingOn: Boolean,
    partnerSharingOn: Boolean,
    partnerUpdatedAtMs: Long?,
    nowMs: Long,
    nudgeBeat: Int,
    celebrationToken: Int = 0,
) {
    val c = CloserThemeDefaults.colors
    val shape = RoundedCornerShape(32.dp)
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
            .background(Brush.verticalGradient(listOf(c.heroTop, c.heroBottom)))
            .border(
                width = 1.dp,
                brush = if (warm) c.roseStrokeBrush else c.cardStrokeBrush,
                shape = shape,
            ),
    ) {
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
                        c.auroraRose.copy(alpha = (if (c.isDark) 0.28f else 0.32f) * glowLevel),
                        c.auroraViolet.copy(alpha = (if (c.isDark) 0.12f else 0.18f) * glowLevel),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = w * 0.68f,
                ),
                radius = w * 0.68f,
                center = center,
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeroStatusBadge(refreshing = refreshing, mode = mode, mySharingOn = mySharingOn)
                Spacer(Modifier.weight(1f))
                val updatedText = when {
                    !partnerSharingOn -> "Partner paused"
                    partnerUpdatedAtMs == null -> "Waiting for their fix"
                    else -> "Updated ${DistanceMath.relativeTime(partnerUpdatedAtMs, nowMs)}"
                }
                Text(
                    text = updatedText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = c.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(6.dp))

            SpectaclesVisual(
                myInitial = myInitial,
                partnerInitial = partnerInitial,
                myColorIndex = myColorIndex,
                partnerColorIndex = partnerColorIndex,
                myAvatarId = myAvatarId,
                partnerAvatarId = partnerAvatarId,
                partnerBatteryPct = partnerBatteryPct,
                partnerIsCharging = partnerIsCharging,
                distanceText = distanceM?.let { DistanceMath.formatDistance(it) } ?: "no fix",
                nearby = nearby,
                refreshing = refreshing,
                makingTracks = makingTracks,
                celebrating = celebrating,
                myLabel = "You",
                partnerLabel = partnerName,
                partnerDimmed = !partnerSharingOn,
                modifier = Modifier.fillMaxWidth().height(142.dp),
            )

            Box(modifier = Modifier.height(74.dp), contentAlignment = Alignment.Center) {
                AnimatedHeroDistance(distanceM = distanceM, nearby = warm)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedVisibility(
                    visible = milestone != DistanceMilestone.FAR,
                    enter = fadeIn(tween(220)) + scaleIn(tween(260), initialScale = 0.86f),
                    exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.9f),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        MilestonePill(milestone = milestone, celebrating = celebrating)
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = milestone.sweetCaption,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = c.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                        if (!accuracyNote.isNullOrBlank()) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = accuracyNote,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = c.textTertiary,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                if (milestone == DistanceMilestone.FAR && distanceM != null) {
                    Text(
                        text = milestone.sweetCaption,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = c.textTertiary,
                    )
                }
                if (bearing != null && distanceM != null && distanceM > 50.0) {
                    Spacer(Modifier.height(9.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(c.chipSurface)
                            .border(1.dp, c.stroke, RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Navigation,
                            contentDescription = "Bearing",
                            tint = c.roseSoft,
                            modifier = Modifier.size(13.dp).rotate(bearing),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${compassLabel(bearing)} · toward $partnerName",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        HeartBurst(trigger = nudgeBeat, modifier = Modifier.matchParentSize())
        MilestoneConfetti(trigger = celebrationToken, modifier = Modifier.matchParentSize())
    }
}

@Composable
private fun HeroStatusBadge(
    refreshing: Boolean,
    mode: ShareMode,
    mySharingOn: Boolean,
) {
    val c = CloserThemeDefaults.colors
    val shape = RoundedCornerShape(50)
    val (label, color, pulsing) = when {
        refreshing -> Triple("Syncing", c.roseSoft, true)
        !mySharingOn -> Triple("Paused", c.amber, false)
        mode == ShareMode.LIVE -> Triple("Live", c.mint, true)
        else -> Triple("Eco", c.mintSoft, false)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(shape)
            .background(c.chipSurface)
            .border(1.dp, c.stroke, shape)
            .padding(start = 4.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
    ) {
        PulseDot(color = color, size = 6.dp, pulsing = pulsing)
        Spacer(Modifier.width(1.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary, maxLines = 1)
    }
}

@Composable
private fun AnimatedHeroDistance(distanceM: Double?, nearby: Boolean) {
    val c = CloserThemeDefaults.colors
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
                    brush = if (target.nearby) c.roseTextGradient else c.primaryTextGradient,
                ),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else {
            Text("No fix yet", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = c.textSecondary)
        }
    }
}

@Composable
private fun MilestonePill(milestone: DistanceMilestone, celebrating: Boolean) {
    val c = CloserThemeDefaults.colors
    val scale by animateFloatAsState(
        targetValue = if (celebrating) 1.09f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 320f),
        label = "milestone-scale",
    )
    val shape = RoundedCornerShape(50)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .scale(scale)
            .clip(shape)
            .background(c.rose.copy(alpha = if (c.isDark) 0.16f else 0.12f))
            .border(1.dp, c.rose.copy(alpha = 0.38f), shape)
            .padding(horizontal = 13.dp, vertical = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = c.roseSoft, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(milestone.label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.roseSoft)
    }
}

@Composable
private fun HeartBurst(trigger: Int, modifier: Modifier = Modifier) {
    val c = CloserThemeDefaults.colors
    val reduced = rememberReducedMotion()
    val progress = remember { Animatable(1f) }
    LaunchedEffect(trigger) {
        if (trigger > 0 && !reduced) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMillis = 1200, easing = FastOutSlowInEasing))
        }
    }
    Canvas(modifier = modifier) {
        val p = progress.value
        if (p >= 1f) return@Canvas
        val w = size.width
        val h = size.height
        val count = 10
        for (i in 0 until count) {
            val seed = ((i * 37) % 11) / 10f
            val delay = i * 0.045f
            val t = ((p - delay) / (1f - delay)).coerceIn(0f, 1f)
            if (t <= 0f) continue
            val eased = 1f - (1f - t) * (1f - t)
            val startX = w * (0.20f + 0.14f * seed)
            val startY = h * (0.30f + 0.04f * seed)
            val x = startX + (seed - 0.38f) * w * 0.42f * eased
            val y = startY - h * (0.22f + 0.18f * seed) * eased
            val alpha = (1f - t).coerceIn(0f, 1f)
            val heartSize = (w * 0.020f) * (0.7f + 0.7f * seed) * (0.6f + 0.4f * eased)
            val color = when (i % 3) {
                0 -> c.coral
                1 -> c.rose
                else -> c.roseSoft
            }
            drawHeart(center = Offset(x, y), size = heartSize, color = color, alpha = alpha)
        }
    }
}

/** Playful heart confetti shower celebrating closer distance milestones. */
@Composable
private fun MilestoneConfetti(trigger: Int, modifier: Modifier = Modifier) {
    val c = CloserThemeDefaults.colors
    val reduced = rememberReducedMotion()
    val progress = remember { Animatable(1f) }
    LaunchedEffect(trigger) {
        if (trigger > 0 && !reduced) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMillis = 1800, easing = FastOutSlowInEasing))
        }
    }
    Canvas(modifier = modifier) {
        val p = progress.value
        if (p >= 1f) return@Canvas
        val w = size.width
        val h = size.height
        val count = 16
        for (i in 0 until count) {
            val seed = ((i * 53 + 7) % 19) / 18f
            val x = w * (0.08f + 0.84f * seed) + (if (i % 2 == 0) 1f else -1f) * p * w * 0.06f
            val y = h * (0.02f + 0.82f * p) - (1f - p) * h * 0.08f * (i % 3)
            val alpha = (1f - p * p).coerceIn(0f, 1f)
            val color = when (i % 4) {
                0 -> c.rose
                1 -> c.coral
                2 -> c.violetSoft
                else -> c.roseSoft
            }
            drawHeart(Offset(x, y), size = w * (0.015f + 0.008f * seed), color = color, alpha = alpha)
        }
    }
}

private fun DrawScope.drawHeart(center: Offset, size: Float, color: Color, alpha: Float) {
    val s = size
    val path = Path().apply {
        moveTo(center.x, center.y + s * 0.95f)
        cubicTo(center.x - s * 1.5f, center.y + s * 0.05f, center.x - s * 0.95f, center.y - s * 1.0f, center.x, center.y - s * 0.3f)
        cubicTo(center.x + s * 0.95f, center.y - s * 1.0f, center.x + s * 1.5f, center.y + s * 0.05f, center.x, center.y + s * 0.95f)
        close()
    }
    drawPath(path = path, color = color.copy(alpha = alpha.coerceIn(0f, 1f)))
}

internal fun compassLabel(bearing: Float): String {
    val labels = arrayOf(
        "N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE",
        "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW",
    )
    val idx = ((bearing / 22.5f).let { round(it).toInt() } % 16 + 16) % 16
    return labels[idx]
}

@Composable
internal fun RowDivider(modifier: Modifier = Modifier) {
    val c = CloserThemeDefaults.colors
    Box(modifier = modifier.fillMaxWidth().height(1.dp).background(c.divider))
}

@Composable
internal fun IconTile(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    iconSize: Dp = 19.dp,
) {
    val shape = RoundedCornerShape(13.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(tint.copy(alpha = 0.16f))
            .border(1.dp, tint.copy(alpha = 0.28f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}
