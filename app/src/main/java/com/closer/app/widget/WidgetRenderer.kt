package com.closer.app.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.widget.RemoteViews
import com.closer.app.R
import com.closer.app.data.AppThemeMode
import com.closer.app.data.AvatarBadge
import com.closer.app.data.ConnectionStatus
import com.closer.app.data.SnapshotStore
import com.closer.app.data.WidgetSnapshot
import com.closer.app.data.firstInitial
import com.closer.app.location.DistanceMath
import com.closer.app.ui.components.AvatarBadgeArt
import com.closer.app.ui.theme.Palette
import kotlin.math.roundToInt

/** Supported selectable widget dimensions. */
enum class WidgetSize {
    SIZE_1x2,
    SIZE_1x3,
    SIZE_2x3,
    SIZE_4x2,
    SIZE_4x3;

    val isSingleColumn: Boolean
        get() = this == SIZE_1x2 || this == SIZE_1x3

    val isHeroWide: Boolean
        get() = this == SIZE_4x2 || this == SIZE_4x3
}

/**
 * Renders RemoteViews for all multi-size spectacles widgets (1x2, 1x3, 2x3, 4x3)
 * with Blush Pastel light / Afterglow dark theme sync, cute vector avatar badges,
 * sweet nudge reaction copy, and gentle partner battery/charging dots.
 */
object WidgetRenderer {

    private const val NUDGE_FRESH_MS = 10 * 60 * 1000L

    fun resolveDarkTheme(context: Context, mode: AppThemeMode = SnapshotStore(context).loadThemeMode()): Boolean =
        when (mode) {
            AppThemeMode.BLUSH_LIGHT -> false
            AppThemeMode.AFTERGLOW_DARK -> true
            AppThemeMode.SYSTEM -> {
                val uiMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                uiMode != Configuration.UI_MODE_NIGHT_NO
            }
        }

    fun remoteViews(
        context: Context,
        s: WidgetSnapshot,
        size: WidgetSize = WidgetSize.SIZE_4x3,
        themeMode: AppThemeMode = SnapshotStore(context).loadThemeMode(),
    ): RemoteViews {
        val layoutRes = when (size) {
            WidgetSize.SIZE_1x2 -> R.layout.widget_spectacles_1x2
            WidgetSize.SIZE_1x3 -> R.layout.widget_spectacles_1x3
            WidgetSize.SIZE_2x3 -> R.layout.widget_spectacles_2x3
            WidgetSize.SIZE_4x2 -> R.layout.widget_spectacles_4x2
            WidgetSize.SIZE_4x3 -> R.layout.widget_spectacles_4x3
        }

        val dark = resolveDarkTheme(context, themeMode)
        val rv = RemoteViews(context.packageName, layoutRes)

        val d = context.resources.displayMetrics.density
        val now = System.currentTimeMillis()

        val lensDp = when (size) {
            WidgetSize.SIZE_1x2 -> 28f
            WidgetSize.SIZE_1x3 -> 30f
            WidgetSize.SIZE_2x3 -> 34f
            WidgetSize.SIZE_4x2 -> 54f
            WidgetSize.SIZE_4x3 -> 78f
        }
        val beadHdp = when (size) {
            WidgetSize.SIZE_1x2 -> 22f
            WidgetSize.SIZE_1x3 -> 24f
            WidgetSize.SIZE_2x3 -> 24f
            WidgetSize.SIZE_4x2 -> 28f
            WidgetSize.SIZE_4x3 -> 38f
        }

        val lensPx = (lensDp * d).roundToInt()
        val beadH = beadHdp * d

        val near = s.nearby && !s.paused
        val dimAll = s.partnerUpdatedAtMs?.let { now - it > 30 * 60_000 } == true
        val status = s.connectionStatus(now)
        val nudgeAge = s.partnerNudgeAtMs?.let { now - it }
        val nudgeFresh = s.paired && nudgeAge != null && nudgeAge >= -60_000L && nudgeAge <= NUDGE_FRESH_MS
        val partnerLabel = s.partnerName.ifBlank { "your partner" }
        val warmCard = near || nudgeFresh

        rv.setInt(
            R.id.widget_root,
            "setBackgroundResource",
            when {
                dark && warmCard -> R.drawable.widget_bg_nearby
                dark -> R.drawable.widget_bg
                warmCard -> R.drawable.widget_bg_light_nearby
                else -> R.drawable.widget_bg_light
            },
        )

        val showPartnerBattery = s.paired && (
            s.partnerIsCharging == true ||
                (s.partnerBatteryPct != null && s.partnerBatteryPct in 0..20)
            )

        // 1. Render lens bitmaps with optional cute badge & battery dot
        val meLens = lens(
            sizePx = lensPx.toFloat(),
            initial = s.myInitial,
            colorIndex = s.myColorIndex,
            avatarId = s.myAvatarId,
            glowing = near,
            dimmed = dimAll || s.paused,
            dark = dark,
            batteryDotColor = null,
        )
        val partnerBatteryDot = when {
            !showPartnerBattery -> null
            s.partnerIsCharging == true -> if (dark) 0xFF3FD9A3.toInt() else 0xFF1EB07B.toInt()
            else -> if (dark) 0xFFFFBF6B.toInt() else 0xFFD9821E.toInt()
        }
        val partnerLens = lens(
            sizePx = lensPx.toFloat(),
            initial = s.partnerInitial,
            colorIndex = s.partnerColorIndex,
            avatarId = s.partnerAvatarId,
            glowing = near,
            dimmed = dimAll || s.paused,
            dark = dark,
            batteryDotColor = partnerBatteryDot,
        )
        rv.setImageViewBitmap(R.id.lens_me, meLens)
        rv.setImageViewBitmap(R.id.lens_partner, partnerLens)

        // 2. Render distance bead bitmap (avoid repeating distance twice on wide hero sizes)
        val beadText = when {
            s.refreshing -> "…"
            s.paused -> "paused"
            !s.paired -> if (size.isSingleColumn) "pair up" else "add partner"
            s.distanceM == null -> if (size.isSingleColumn) "no fix" else "no fix yet"
            size.isHeroWide -> if (near) "♥" else "·"
            else -> DistanceMath.formatDistance(s.distanceM)
        }
        rv.setImageViewBitmap(R.id.bead, bead(context, beadText, near, dark, beadH))

        // 3. Bridge line styling
        val bridgeColor = when {
            near && dark -> 0xB3FF6E94.toInt()
            near -> 0xCCF24B74.toInt()
            dark -> 0x70FFFFFF
            else -> 0x66B87A8C
        }
        rv.setInt(R.id.bridge_line, "setBackgroundColor", bridgeColor)

        // 4. Status chip (1x3, 2x3, 4x3)
        if (size != WidgetSize.SIZE_1x2) {
            val statusDisplay = when {
                !s.paired -> "Pair up"
                nudgeFresh -> s.partnerNudgeType?.label ?: "Nudge"
                else -> status.displayLabel
            }
            val statusColor = when {
                !s.paired -> if (dark) 0xB3FFFFFF.toInt() else 0xFF8C6B75.toInt()
                nudgeFresh -> if (dark) 0xFFFF93AD.toInt() else 0xFFD93C64.toInt()
                status == ConnectionStatus.Live -> if (dark) 0xFF4ADE80.toInt() else 0xFF178F64.toInt()
                status == ConnectionStatus.Nearby -> if (dark) 0xFFFF86A6.toInt() else 0xFFD93C64.toInt()
                status == ConnectionStatus.Connected -> if (dark) 0xE6FFFFFF.toInt() else 0xFF331F27.toInt()
                status == ConnectionStatus.Paused -> if (dark) 0xB3FFFFFF.toInt() else 0xFF8C6B75.toInt()
                else -> if (dark) 0x80FFFFFF.toInt() else 0xFF9C818A.toInt()
            }
            rv.setTextViewText(R.id.status_chip, statusDisplay)
            rv.setTextColor(R.id.status_chip, statusColor)
            if (size == WidgetSize.SIZE_2x3 || size.isHeroWide) {
                rv.setInt(
                    R.id.status_chip,
                    "setBackgroundResource",
                    if (dark) R.drawable.widget_chip_dark else R.drawable.widget_chip_light,
                )
            }
        }

        // 5. Names + hero distance readout (4x2 banner & 4x3 hero)
        if (size.isHeroWide) {
            rv.setTextViewText(R.id.label_me, "You")
            rv.setTextColor(R.id.label_me, if (dark) 0xB8FFFFFF.toInt() else 0xFF6B505A.toInt())
            val partnerShort = s.partnerName.trim().takeUnless { it.isEmpty() || it == "?" } ?: "Partner"
            rv.setTextViewText(R.id.label_partner, partnerShort)
            rv.setTextColor(R.id.label_partner, if (dark) 0xFFFFA3B8.toInt() else 0xFFD93C64.toInt())

            val distanceReadoutText = when {
                s.refreshing -> "Updating…"
                s.paused -> "Sharing paused"
                !s.paired -> "Ready to pair"
                s.distanceM != null -> DistanceMath.formatDistance(s.distanceM)
                else -> "Finding location…"
            }
            rv.setTextViewText(R.id.distance_readout, distanceReadoutText)
            rv.setTextColor(
                R.id.distance_readout,
                when {
                    near && dark -> 0xFFFFD6E0.toInt()
                    near -> 0xFFE63662.toInt()
                    dark -> 0xFFFFFFFF.toInt()
                    else -> 0xFF331F27.toInt()
                },
            )
        }

        // 6. Footer text and color
        val footer = footerText(s, size, dimAll, now, nudgeFresh, partnerLabel)
        rv.setTextViewText(R.id.footer, footer)
        val footerColor = when {
            s.paused -> if (dark) 0xB3FFFFFF.toInt() else 0xFF8C6B75.toInt()
            nudgeFresh || near -> if (dark) 0xFFFFB8CB.toInt() else 0xFFD93C64.toInt()
            else -> if (dark) 0xD9FFFFFF.toInt() else 0xFF6B505A.toInt()
        }
        rv.setTextColor(R.id.footer, footerColor)

        // 7. Interactive PendingIntents
        val openApp = BaseSpectaclesWidgetProvider.openAppPendingIntent(context)
        rv.setOnClickPendingIntent(
            R.id.widget_root,
            if (s.paired) BaseSpectaclesWidgetProvider.refreshPendingIntent(context) else openApp,
        )
        rv.setOnClickPendingIntent(R.id.footer, openApp)
        rv.setOnClickPendingIntent(
            R.id.lens_partner,
            if (s.paired) BaseSpectaclesWidgetProvider.nudgePendingIntent(context) else openApp,
        )
        rv.setContentDescription(
            R.id.lens_partner,
            if (s.paired) "Tap to send $partnerLabel a sweet nudge" else "Open Closer to pair up",
        )
        rv.setContentDescription(
            R.id.widget_root,
            if (s.paired) "Refresh distance" else "Open Closer to pair up",
        )

        return rv
    }

    /** Compatibility helper for binary compact flag. */
    fun remoteViews(context: Context, s: WidgetSnapshot, compact: Boolean): RemoteViews =
        remoteViews(context, s, if (compact) WidgetSize.SIZE_2x3 else WidgetSize.SIZE_4x3)

    private fun footerText(
        s: WidgetSnapshot,
        size: WidgetSize,
        stale: Boolean,
        now: Long,
        nudgeFresh: Boolean,
        partnerLabel: String,
    ): String {
        val nudgeVerb = s.partnerNudgeType?.shortVerb ?: "nudged you"
        return when {
            s.refreshing -> "making tracks…"
            s.paused -> if (size == WidgetSize.SIZE_1x2) "paused" else "sharing paused"
            !s.paired -> if (size == WidgetSize.SIZE_1x2) "tap to pair up" else "open Closer to pair up"
            nudgeFresh -> "$partnerLabel $nudgeVerb"
            s.distanceM == null -> if (size == WidgetSize.SIZE_1x2) "waiting…" else "waiting for a location…"
            size == WidgetSize.SIZE_1x2 -> s.resolveStatus(now)
            stale || s.connectionStatus(now) == ConnectionStatus.LastSeen ->
                "them: last seen " + relative(s.partnerUpdatedAtMs, now)
            s.nearby -> "Nearby · within ${s.radiusM} m"
            else -> "updated " + relative(s.myUpdatedAtMs, now)
        }
    }

    private fun relative(ts: Long?, now: Long): String =
        if (ts == null) "—" else DistanceMath.relativeTime(ts, now)

    private fun lens(
        sizePx: Float,
        initial: String,
        colorIndex: Int,
        avatarId: String?,
        glowing: Boolean,
        dimmed: Boolean,
        dark: Boolean,
        batteryDotColor: Int?,
    ): Bitmap {
        val size = sizePx.roundToInt().coerceAtLeast(8)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f
        val pad = size * 0.14f
        val r = (size - pad * 2) / 2f
        val alphaInt = if (dimmed) 150 else 255
        val startColor = Palette.startArgb(colorIndex)
        val endColor = Palette.endArgb(colorIndex)

        // Soft outer glowing halo behind the lens
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, size * 0.5f,
                intArrayOf(
                    withAlpha(if (glowing) 0xFFFF4D73.toInt() else startColor, if (glowing) 120 else 65),
                    withAlpha(startColor, 0),
                ),
                floatArrayOf(0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        c.drawCircle(cx, cy, size * 0.5f, haloPaint)

        // Subtle outer glass orbit ring
        val orbitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (size * 0.022f).coerceAtLeast(1f)
            color = when {
                glowing -> 0x70FF85A2
                dark -> 0x26FFFFFF
                else -> 0x33D93C64
            }
        }
        c.drawCircle(cx, cy, r + pad * 0.42f, orbitPaint)

        // Pillowy gradient lens body
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                pad, pad, size - pad, size - pad,
                startColor, endColor,
                Shader.TileMode.CLAMP,
            )
            alpha = alphaInt
        }
        c.drawCircle(cx, cy, r, fill)

        // Soft glossy glass highlight arc on top-left
        val shine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx, cy - r, cx, cy,
                intArrayOf(0x66FFFFFF, 0x00FFFFFF),
                null,
                Shader.TileMode.CLAMP,
            )
            alpha = if (dimmed) 80 else 185
        }
        val shineRect = RectF(cx - r * 0.72f, cy - r * 0.90f, cx + r * 0.72f, cy - r * 0.05f)
        c.drawOval(shineRect, shine)

        // Crisp glass rim
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (size * 0.032f).coerceAtLeast(1.5f)
            color = when {
                glowing -> 0xCCFFFFFF.toInt()
                dark -> 0x66FFFFFF
                else -> 0xCCFFFFFF.toInt()
            }
            alpha = if (dimmed) 100 else 220
        }
        c.drawCircle(cx, cy, r - ring.strokeWidth / 2f, ring)

        val badge = AvatarBadge.fromId(avatarId)
        if (badge != null) {
            AvatarBadgeArt.draw(
                canvas = c,
                badge = badge,
                cx = cx,
                cy = cy + r * 0.04f,
                radius = r * 0.84f,
                alpha = alphaInt,
            )
        } else {
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textSize = r * 0.86f
                textAlign = Paint.Align.CENTER
                alpha = if (dimmed) 170 else 255
            }
            val baseline = cy - (text.ascent() + text.descent()) / 2f
            c.drawText(initial.firstInitial(), cx, baseline, text)
        }

        if (batteryDotColor != null) {
            val dotR = (r * 0.25f).coerceAtLeast(4f)
            val dx = cx + r * 0.72f
            val dy = cy - r * 0.72f
            val bgCut = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (dark) 0xFF1A1424.toInt() else 0xFFFFF4F2.toInt()
            }
            val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = batteryDotColor }
            c.drawCircle(dx, dy, dotR + (size * 0.035f).coerceAtLeast(1.5f), bgCut)
            c.drawCircle(dx, dy, dotR, dot)
        }
        return bmp
    }

    private fun bead(
        context: Context,
        text: String,
        nearby: Boolean,
        dark: Boolean,
        heightPx: Float,
    ): Bitmap {
        val d = context.resources.displayMetrics.density
        val isHeart = text == "♥"
        val textColor = if (nearby) 0xFFFFFFFF.toInt() else 0xFF331F27.toInt()
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = heightPx * 0.42f
            textAlign = Paint.Align.CENTER
            color = textColor
        }
        val glowPad = (heightPx * 0.14f).roundToInt()
        val pillH = heightPx - glowPad * 2
        val pillW = if (isHeart) {
            (pillH * 1.48f).roundToInt()
        } else {
            (textPaint.measureText(text) + pillH * 0.92f).roundToInt().coerceAtLeast((pillH * 1.25f).roundToInt())
        }
        val bmp = Bitmap.createBitmap(pillW + glowPad * 2, heightPx.roundToInt().coerceAtLeast(10), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val rect = RectF(
            glowPad.toFloat(),
            glowPad.toFloat(),
            (glowPad + pillW).toFloat(),
            glowPad + pillH,
        )

        // Soft glowing drop aura when nearby
        if (nearby) {
            val aura = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x55FF4D73
            }
            val auraRect = RectF(rect.left - glowPad * 0.7f, rect.top - glowPad * 0.7f, rect.right + glowPad * 0.7f, rect.bottom + glowPad * 0.7f)
            c.drawRoundRect(auraRect, auraRect.height() / 2f, auraRect.height() / 2f, aura)
        }

        val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            if (nearby) {
                shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    0xFFFF3E6C.toInt(), 0xFFFF8268.toInt(),
                    Shader.TileMode.CLAMP,
                )
            } else {
                color = if (dark) 0xFFF7EEF2.toInt() else 0xFFFFFFFF.toInt()
            }
        }
        c.drawRoundRect(rect, pillH / 2f, pillH / 2f, pill)

        // Subtle glossy top highlight
        if (nearby) {
            val gloss = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    rect.centerX(), rect.top, rect.centerX(), rect.centerY(),
                    intArrayOf(0x55FFFFFF, 0x00FFFFFF),
                    null,
                    Shader.TileMode.CLAMP,
                )
            }
            val glossRect = RectF(rect.left + pillH * 0.2f, rect.top + 1.5f, rect.right - pillH * 0.2f, rect.centerY())
            c.drawRoundRect(glossRect, glossRect.height() / 2f, glossRect.height() / 2f, gloss)
        }

        val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = d
            color = when {
                nearby -> 0x66FFFFFF
                dark -> 0x26000000
                else -> 0x38D4879B
            }
        }
        c.drawRoundRect(rect.inset(edge.strokeWidth / 2f), pillH / 2f, pillH / 2f, edge)

        if (isHeart) {
            val hcx = rect.centerX()
            val hcy = rect.centerY()
            val hr = pillH * 0.28f
            val path = Path().apply {
                moveTo(hcx, hcy + hr * 1.05f)
                cubicTo(hcx - hr * 1.35f, hcy + hr * 0.15f, hcx - hr * 1.25f, hcy - hr * 0.95f, hcx, hcy - hr * 0.30f)
                cubicTo(hcx + hr * 1.25f, hcy - hr * 0.95f, hcx + hr * 1.35f, hcy + hr * 0.15f, hcx, hcy + hr * 1.05f)
                close()
            }
            val heartPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                style = Paint.Style.FILL
            }
            c.drawPath(path, heartPaint)
        } else {
            val baseline = rect.centerY() - (textPaint.ascent() + textPaint.descent()) / 2f
            c.drawText(text, rect.centerX(), baseline, textPaint)
        }
        return bmp
    }

    private fun withAlpha(argb: Int, alpha: Int): Int =
        (argb and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)

    private fun RectF.inset(v: Float): RectF = RectF(left + v, top + v, right - v, bottom - v)
}
