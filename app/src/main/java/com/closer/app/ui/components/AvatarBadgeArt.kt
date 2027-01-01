package com.closer.app.ui.components

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.closer.app.data.AvatarBadge
import kotlin.math.cos
import kotlin.math.sin

/**
 * Single custom-vector emblem renderer shared by both Compose lenses and
 * Android RemoteViews widget bitmaps. Uses thread-local scratch Paint/Path/RectF
 * instances and pure path geometry (no Path.Op.DIFFERENCE) for zero GC churn at 60 fps.
 */
object AvatarBadgeArt {

    private class Scratch {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            style = Paint.Style.FILL
        }
        val blush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFF9DB6.toInt()
            style = Paint.Style.FILL
        }
        val leaf = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF7BE8B3.toInt()
            style = Paint.Style.FILL
        }
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF3E2730.toInt()
            style = Paint.Style.FILL
        }
        val inkStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF3E2730.toInt()
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        val rect = RectF()
        val path = Path()
    }

    private val scratchLocal = object : ThreadLocal<Scratch>() {
        override fun initialValue(): Scratch = Scratch()
    }

    fun draw(
        canvas: Canvas,
        badge: AvatarBadge,
        cx: Float,
        cy: Float,
        radius: Float,
        alpha: Int = 255,
    ) {
        val s = scratchLocal.get() ?: Scratch()
        val fill = s.fill.apply { this.alpha = alpha }
        val blush = s.blush.apply { this.alpha = (alpha * 0.78f).toInt() }
        val leaf = s.leaf.apply { this.alpha = alpha }
        val ink = s.ink.apply { this.alpha = alpha }
        val inkStroke = s.inkStroke.apply {
            strokeWidth = (radius * 0.08f).coerceAtLeast(1.2f)
            this.alpha = alpha
        }
        val r = s.rect
        val p = s.path

        when (badge) {
            AvatarBadge.BUNNY -> {
                r.set(cx - radius * 0.38f, cy - radius * 0.70f, cx - radius * 0.08f, cy - radius * 0.02f)
                canvas.drawOval(r, fill)
                r.set(cx + radius * 0.08f, cy - radius * 0.70f, cx + radius * 0.38f, cy - radius * 0.02f)
                canvas.drawOval(r, fill)
                r.set(cx - radius * 0.29f, cy - radius * 0.56f, cx - radius * 0.16f, cy - radius * 0.18f)
                canvas.drawOval(r, blush)
                r.set(cx + radius * 0.16f, cy - radius * 0.56f, cx + radius * 0.29f, cy - radius * 0.18f)
                canvas.drawOval(r, blush)
                r.set(cx - radius * 0.48f, cy - radius * 0.22f, cx + radius * 0.48f, cy + radius * 0.56f)
                canvas.drawOval(r, fill)
                drawCuteFace(canvas, cx, cy + radius * 0.17f, radius * 0.85f, ink, blush, inkStroke, r)
            }
            AvatarBadge.BEAR -> {
                canvas.drawCircle(cx - radius * 0.36f, cy - radius * 0.30f, radius * 0.20f, fill)
                canvas.drawCircle(cx + radius * 0.36f, cy - radius * 0.30f, radius * 0.20f, fill)
                canvas.drawCircle(cx - radius * 0.36f, cy - radius * 0.30f, radius * 0.10f, blush)
                canvas.drawCircle(cx + radius * 0.36f, cy - radius * 0.30f, radius * 0.10f, blush)
                r.set(cx - radius * 0.50f, cy - radius * 0.32f, cx + radius * 0.50f, cy + radius * 0.52f)
                canvas.drawOval(r, fill)
                drawCuteFace(canvas, cx, cy + radius * 0.10f, radius * 0.90f, ink, blush, inkStroke, r)
            }
            AvatarBadge.CAT -> {
                p.reset()
                p.moveTo(cx - radius * 0.44f, cy - radius * 0.06f)
                p.lineTo(cx - radius * 0.42f, cy - radius * 0.56f)
                p.lineTo(cx - radius * 0.08f, cy - radius * 0.26f)
                p.close()
                canvas.drawPath(p, fill)
                p.reset()
                p.moveTo(cx + radius * 0.44f, cy - radius * 0.06f)
                p.lineTo(cx + radius * 0.42f, cy - radius * 0.56f)
                p.lineTo(cx + radius * 0.08f, cy - radius * 0.26f)
                p.close()
                canvas.drawPath(p, fill)
                r.set(cx - radius * 0.49f, cy - radius * 0.26f, cx + radius * 0.49f, cy + radius * 0.52f)
                canvas.drawOval(r, fill)
                drawCuteFace(canvas, cx, cy + radius * 0.13f, radius * 0.88f, ink, blush, inkStroke, r)
                inkStroke.strokeWidth = (radius * 0.045f).coerceAtLeast(1f)
                canvas.drawLine(cx - radius * 0.56f, cy + radius * 0.15f, cx - radius * 0.33f, cy + radius * 0.18f, inkStroke)
                canvas.drawLine(cx + radius * 0.33f, cy + radius * 0.18f, cx + radius * 0.56f, cy + radius * 0.15f, inkStroke)
            }
            AvatarBadge.PEACH -> {
                p.reset()
                p.moveTo(cx + radius * 0.02f, cy - radius * 0.34f)
                p.quadTo(cx + radius * 0.26f, cy - radius * 0.66f, cx + radius * 0.44f, cy - radius * 0.42f)
                p.quadTo(cx + radius * 0.22f, cy - radius * 0.24f, cx + radius * 0.02f, cy - radius * 0.34f)
                p.close()
                canvas.drawPath(p, leaf)
                p.reset()
                p.moveTo(cx, cy + radius * 0.52f)
                p.cubicTo(cx - radius * 0.64f, cy + radius * 0.24f, cx - radius * 0.58f, cy - radius * 0.44f, cx, cy - radius * 0.28f)
                p.cubicTo(cx + radius * 0.58f, cy - radius * 0.44f, cx + radius * 0.64f, cy + radius * 0.24f, cx, cy + radius * 0.52f)
                p.close()
                canvas.drawPath(p, fill)
                drawCuteFace(canvas, cx, cy + radius * 0.08f, radius * 0.78f, ink, blush, inkStroke, r)
            }
            AvatarBadge.HEART -> {
                val hs = radius * 0.52f
                p.reset()
                p.moveTo(cx, cy + hs * 0.96f)
                p.cubicTo(cx - hs * 1.45f, cy + hs * 0.08f, cx - hs * 0.96f, cy - hs * 1.0f, cx, cy - hs * 0.28f)
                p.cubicTo(cx + hs * 0.96f, cy - hs * 1.0f, cx + hs * 1.45f, cy + hs * 0.08f, cx, cy + hs * 0.96f)
                p.close()
                canvas.drawPath(p, fill)
            }
            AvatarBadge.CLOUD -> {
                canvas.drawCircle(cx - radius * 0.28f, cy + radius * 0.04f, radius * 0.26f, fill)
                canvas.drawCircle(cx + radius * 0.26f, cy + radius * 0.06f, radius * 0.24f, fill)
                canvas.drawCircle(cx - radius * 0.02f, cy - radius * 0.14f, radius * 0.30f, fill)
                r.set(cx - radius * 0.44f, cy + radius * 0.02f, cx + radius * 0.44f, cy + radius * 0.30f)
                canvas.drawRoundRect(r, radius * 0.14f, radius * 0.14f, fill)
                drawCuteFace(canvas, cx, cy + radius * 0.08f, radius * 0.72f, ink, blush, inkStroke, r)
            }
            AvatarBadge.STAR -> {
                p.reset()
                val outer = radius * 0.54f
                val inner = radius * 0.26f
                for (i in 0 until 10) {
                    val angle = Math.toRadians((i * 36 - 90).toDouble())
                    val rad = if (i % 2 == 0) outer else inner
                    val x = cx + (cos(angle) * rad).toFloat()
                    val y = cy + (sin(angle) * rad).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
                canvas.drawPath(p, fill)
            }
            AvatarBadge.MOON -> {
                // Pure geometric bezier crescent (avoids expensive Path.Op.DIFFERENCE).
                val mr = radius * 0.46f
                p.reset()
                p.moveTo(cx + mr * 0.32f, cy - mr * 0.92f)
                p.cubicTo(cx - mr * 0.85f, cy - mr * 0.95f, cx - mr * 1.15f, cy + mr * 0.55f, cx + mr * 0.02f, cy + mr * 0.96f)
                p.cubicTo(cx + mr * 0.55f, cy + mr * 1.12f, cx + mr * 0.98f, cy + mr * 0.72f, cx + mr * 0.92f, cy + mr * 0.38f)
                p.cubicTo(cx + mr * 0.18f, cy + mr * 0.62f, cx - mr * 0.38f, cy - mr * 0.05f, cx + mr * 0.32f, cy - mr * 0.92f)
                p.close()
                canvas.drawPath(p, fill)

                val tx = cx + radius * 0.30f
                val ty = cy - radius * 0.18f
                val tr = radius * 0.13f
                p.reset()
                p.moveTo(tx, ty - tr)
                p.lineTo(tx + tr * 0.32f, ty - tr * 0.32f)
                p.lineTo(tx + tr, ty)
                p.lineTo(tx + tr * 0.32f, ty + tr * 0.32f)
                p.lineTo(tx, ty + tr)
                p.lineTo(tx - tr * 0.32f, ty + tr * 0.32f)
                p.lineTo(tx - tr, ty)
                p.lineTo(tx - tr * 0.32f, ty - tr * 0.32f)
                p.close()
                canvas.drawPath(p, fill)
            }
        }
    }

    private fun drawCuteFace(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        scale: Float,
        ink: Paint,
        blush: Paint,
        stroke: Paint,
        r: RectF,
    ) {
        val eyeR = (scale * 0.068f).coerceAtLeast(1.2f)
        val eyeX = scale * 0.20f
        canvas.drawCircle(cx - eyeX, cy - scale * 0.04f, eyeR, ink)
        canvas.drawCircle(cx + eyeX, cy - scale * 0.04f, eyeR, ink)
        r.set(cx - scale * 0.34f, cy + scale * 0.03f, cx - scale * 0.16f, cy + scale * 0.13f)
        canvas.drawOval(r, blush)
        r.set(cx + scale * 0.16f, cy + scale * 0.03f, cx + scale * 0.34f, cy + scale * 0.13f)
        canvas.drawOval(r, blush)
        r.set(cx - scale * 0.10f, cy - scale * 0.01f, cx + scale * 0.10f, cy + scale * 0.14f)
        canvas.drawArc(r, 15f, 150f, false, stroke)
    }
}
