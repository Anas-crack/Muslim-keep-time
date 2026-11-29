package com.muslimtimekeeper.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/**
 * Touch-transparent seasonal decoration overlay:
 * - "RAMADAN": Gently swaying golden Ramadan lanterns (Fanoos) on left & right sides,
 *   draped fairy lights along the top, glowing crescent & geometric stars.
 * - "EID": Festive Eid bunting, gently twinkling celebratory sparkles, crescent,
 *   Kahk & Eidiya coin accents along the top corners.
 */
class SeasonalOverlayView(context: Context) : View(context) {
    var seasonMode: String = "NORMAL" // "NORMAL", "RAMADAN", "EID"
        set(value) {
            field = value
            visibility = if (value == "NORMAL") GONE else VISIBLE
            invalidate()
        }

    private var animT = 0f
    private var lastMs = 0L

    private val wirePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.6f
        color = Color.parseColor("#D97706")
    }
    private val goldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#F59E0B")
    }
    private val lightPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val darkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#1E1B4B")
    }
    private val flagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val emojiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }

    init {
        isClickable = false
        isFocusable = false
        visibility = GONE
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (seasonMode == "NORMAL") return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val now = System.currentTimeMillis()
        if (lastMs == 0L) lastMs = now
        val dt = ((now - lastMs).coerceIn(0L, 60L)) / 1000f
        lastMs = now
        animT = (animT + dt) % 3600f

        if (seasonMode == "RAMADAN") {
            drawRamadanDecor(canvas, w)
        } else if (seasonMode == "EID") {
            drawEidDecor(canvas, w)
        }
        postInvalidateOnAnimation()
    }

    private fun drawRamadanDecor(canvas: Canvas, w: Float) {
        // 1. Draped golden fairy lights cord across top
        val cord = Path().apply {
            moveTo(0f, 18f)
            quadTo(w * 0.25f, 54f, w * 0.50f, 22f)
            quadTo(w * 0.75f, 54f, w, 18f)
        }
        canvas.drawPath(cord, wirePaint)

        // Twinkling warm bulbs along the top cord
        for (i in 1..11) {
            val t = i / 12f
            val bx = w * t
            val by = if (t <= 0.5f) {
                val u = t * 2f
                (1 - u) * (1 - u) * 18f + 2 * (1 - u) * u * 54f + u * u * 22f
            } else {
                val u = (t - 0.5f) * 2f
                (1 - u) * (1 - u) * 22f + 2 * (1 - u) * u * 54f + u * u * 18f
            }
            val tw = 0.55f + 0.45f * sin(animT * 3.2f + i * 1.1f)
            val bulbCol = if (i % 2 == 0) Color.parseColor("#FDE047") else Color.parseColor("#38BDF8")
            glowPaint.shader = RadialGradient(
                bx, by + 6f, 16f * tw,
                intArrayOf(Color.argb((140 * tw).toInt(), Color.red(bulbCol), Color.green(bulbCol), Color.blue(bulbCol)), Color.TRANSPARENT),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawCircle(bx, by + 6f, 16f * tw, glowPaint)
            lightPaint.color = bulbCol
            canvas.drawCircle(bx, by + 6f, 4.5f, lightPaint)
        }

        // 2. Gently swaying Ramadan Lanterns (Fanoos) hanging on left & right sides
        val swayL = sin(animT * 1.6f) * 5.5f
        val swayR = sin(animT * 1.6f + 1.4f) * 5.5f
        drawLantern(canvas, w * 0.065f, 10f, 78f, swayL, 1.0f)
        drawLantern(canvas, w * 0.935f, 10f, 92f, swayR, 1.0f)
        drawLantern(canvas, w * 0.16f, 18f, 46f, swayR * 0.8f, 0.72f)
        drawLantern(canvas, w * 0.84f, 18f, 46f, swayL * 0.8f, 0.72f)
    }

    private fun drawLantern(canvas: Canvas, anchorX: Float, anchorY: Float, chainLen: Float, angleDeg: Float, scale: Float) {
        canvas.save()
        canvas.translate(anchorX, anchorY)
        canvas.rotate(angleDeg)
        canvas.scale(scale, scale)

        // Golden chain
        canvas.drawLine(0f, 0f, 0f, chainLen, wirePaint)

        // Warm lantern glow
        val pulse = 0.75f + 0.25f * sin(animT * 2.5f + anchorX)
        glowPaint.shader = RadialGradient(
            0f, chainLen + 26f, 38f * pulse,
            intArrayOf(Color.argb((150 * pulse).toInt(), 251, 191, 36), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(0f, chainLen + 26f, 38f * pulse, glowPaint)

        // Lantern dome cap
        canvas.drawArc(RectF(-12f, chainLen, 12f, chainLen + 16f), 180f, 180f, true, goldPaint)
        // Lantern body (faceted diamond/hex shape)
        val body = Path().apply {
            moveTo(-12f, chainLen + 10f)
            lineTo(12f, chainLen + 10f)
            lineTo(16f, chainLen + 28f)
            lineTo(9f, chainLen + 44f)
            lineTo(-9f, chainLen + 44f)
            lineTo(-16f, chainLen + 28f)
            close()
        }
        canvas.drawPath(body, goldPaint)
        // Inner warm glowing glass pane
        lightPaint.color = Color.parseColor("#FEF08A")
        canvas.drawRoundRect(RectF(-8f, chainLen + 15f, 8f, chainLen + 38f), 6f, 6f, lightPaint)
        // Bottom finial
        canvas.drawCircle(0f, chainLen + 47f, 3.5f, goldPaint)

        canvas.restore()
    }

    private fun drawEidDecor(canvas: Canvas, w: Float) {
        // 1. Festive Colorful Eid Bunting Flags across top
        val cord = Path().apply {
            moveTo(0f, 14f)
            quadTo(w * 0.5f, 52f, w, 14f)
        }
        canvas.drawPath(cord, wirePaint)
        val flagCols = intArrayOf(
            Color.parseColor("#10B981"),
            Color.parseColor("#F59E0B"),
            Color.parseColor("#38BDF8"),
            Color.parseColor("#EC4899"),
            Color.parseColor("#A855F7")
        )
        for (i in 0..9) {
            val t1 = i / 10f
            val t2 = (i + 1) / 10f
            val x1 = w * t1
            val x2 = w * t2
            val xm = (x1 + x2) / 2f
            val y1 = (1 - t1) * (1 - t1) * 14f + 2 * (1 - t1) * t1 * 52f + t1 * t1 * 14f
            val y2 = (1 - t2) * (1 - t2) * 14f + 2 * (1 - t2) * t2 * 52f + t2 * t2 * 14f
            val sway = sin(animT * 2.2f + i) * 3f
            val tri = Path().apply {
                moveTo(x1 + 3f, y1)
                lineTo(x2 - 3f, y2)
                lineTo(xm + sway, (y1 + y2) / 2f + 22f)
                close()
            }
            flagPaint.color = flagCols[i % flagCols.size]
            canvas.drawPath(tri, flagPaint)
        }

        // 2. Gentle Festive Eid Icons hanging on corners (Kahk, Eidiya, Crescent, Sparkles)
        val bobL = sin(animT * 2.0f) * 5f
        val bobR = sin(animT * 2.0f + 1.6f) * 5f
        emojiPaint.textSize = 36f
        canvas.drawText("🍪", w * 0.08f, 96f + bobL, emojiPaint)
        canvas.drawText("💵", w * 0.92f, 96f + bobR, emojiPaint)
        emojiPaint.textSize = 26f
        canvas.drawText("✨", w * 0.16f, 66f - bobL, emojiPaint)
        canvas.drawText("🌙", w * 0.84f, 66f - bobR, emojiPaint)
    }
}
