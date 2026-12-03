package com.muslimtimekeeper.app.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Full-screen non-intercepting Water-Droplet Ripple Overlay.
 * Spawns a glossy liquid-glass expanding water ring at every tap coordinate (x, y).
 */
class WaterRippleOverlay(context: Context) : View(context) {

    private data class Droplet(
        val x: Float,
        val y: Float,
        var progress: Float = 0f,
        val maxRadius: Float
    )

    private val droplets = mutableListOf<Droplet>()
    private val density = context.resources.displayMetrics.density
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val specPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }

    init {
        isClickable = false
        isFocusable = false
    }

    fun spawnDroplet(rawX: Float, rawY: Float) {
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        val x = rawX - loc[0]
        val y = rawY - loc[1]
        val d = Droplet(x, y, 0f, 58f * density)
        droplets.add(d)
        if (droplets.size > 10) droplets.removeAt(0)

        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 520L
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { anim ->
                d.progress = anim.animatedValue as Float
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    droplets.remove(d)
                    invalidate()
                }
            })
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        for (d in droplets) {
            val p = d.progress
            val fade = (1f - p).coerceIn(0f, 1f)
            val r = (8f * density) + p * d.maxRadius

            // Translucent water lens fill
            innerPaint.shader = RadialGradient(
                d.x, d.y, max(1f, r),
                intArrayOf(
                    Color.argb((fade * 18).toInt(), 255, 255, 255),
                    Color.argb((fade * 58).toInt(), 125, 211, 252),
                    Color.argb(0, 16, 185, 129)
                ),
                floatArrayOf(0f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(d.x, d.y, r, innerPaint)

            // Outer water ripple rim
            ringPaint.color = Color.argb((fade * 185).toInt(), 224, 242, 254)
            ringPaint.strokeWidth = (2.6f * fade + 0.8f) * density
            canvas.drawCircle(d.x, d.y, r, ringPaint)

            // Secondary inner wave ring
            if (p > 0.14f) {
                val r2 = r * 0.62f
                ringPaint.color = Color.argb((fade * 110).toInt(), 167, 243, 208)
                ringPaint.strokeWidth = (1.5f * fade) * density
                canvas.drawCircle(d.x, d.y, r2, ringPaint)
            }

            // Glossy top-left specular droplet glint
            specPaint.color = Color.argb((fade * 210).toInt(), 255, 255, 255)
            specPaint.strokeWidth = (2.2f * fade) * density
            val arcRect = RectF(d.x - r * 0.78f, d.y - r * 0.78f, d.x + r * 0.78f, d.y + r * 0.78f)
            canvas.drawArc(arcRect, 205f, 52f, false, specPaint)
        }
    }
}

/**
 * Floating iOS 26 / macOS Liquid Glass Bottom Navigation Dock.
 * Features a sliding, stretching 3D Water-Droplet Lens that glides over the active tab
 * with specular highlights, caustic bottom reflection, and smooth spring bounce.
 */
class LiquidGlassNavBar(
    context: Context,
    private val isDarkMode: Boolean,
    private val isRtl: Boolean,
    labels: List<String>,
    private val onTabSelected: (Int) -> Unit
) : FrameLayout(context) {

    private val density = context.resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density

    private val row = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
    }

    val tabViews: List<TextView>
    private var selectedIndex = 0
    private var visualPos = 0f       // Animated visual slot index (0..count-1)
    private var stretchFactor = 0f   // Liquid stretch during glide
    private var pressScale = 1f
    private var slideAnimator: ValueAnimator? = null

    private val shellPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shellBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dropFillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dropRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dropSpecPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val dropGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        setWillNotDraw(false)
        clipToPadding = false
        clipChildren = false
        val padH = dp(8f).toInt()
        val padV = dp(7f).toInt()
        setPadding(padH, padV, padH, padV)

        tabViews = labels.mapIndexed { idx, txt ->
            TextView(context).apply {
                text = txt
                gravity = Gravity.CENTER
                textSize = 10.5f
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(2f).toInt(), dp(9f).toInt(), dp(2f).toInt(), dp(9f).toInt())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    selectTab(idx, animate = true)
                    onTabSelected(idx)
                }
            }.also { row.addView(it) }
        }
        addView(row)
        updateTabTextColors()
    }

    fun selectTab(index: Int, animate: Boolean = true) {
        val target = index.coerceIn(0, max(0, tabViews.size - 1))
        val prev = selectedIndex
        selectedIndex = target
        updateTabTextColors()

        // Smooth icon bounce on selected tab
        tabViews.getOrNull(target)?.let { tv ->
            tv.animate().cancel()
            tv.scaleX = 0.88f
            tv.scaleY = 0.88f
            tv.animate()
                .scaleX(1.07f)
                .scaleY(1.07f)
                .setDuration(260L)
                .setInterpolator(OvershootInterpolator(2.2f))
                .withEndAction {
                    tv.animate().scaleX(1.0f).scaleY(1.0f).setDuration(140L).start()
                }
                .start()
        }

        if (!animate || prev == target) {
            visualPos = target.toFloat()
            stretchFactor = 0f
            invalidate()
            return
        }

        val startPos = visualPos
        val endPos = target.toFloat()
        slideAnimator?.cancel()
        slideAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 420L
            interpolator = OvershootInterpolator(1.15f)
            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                visualPos = startPos + (endPos - startPos) * t
                // Liquid surface-tension stretch peaks mid-flight then settles into a plump droplet
                val rawT = anim.animatedFraction
                stretchFactor = (kotlin.math.sin(rawT * Math.PI).toFloat()).coerceIn(0f, 1f) *
                    min(1.0f, abs(endPos - startPos) * 0.45f)
                invalidate()
            }
            start()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val count = tabViews.size
                if (count > 0 && width > 0) {
                    val slotW = (width - paddingLeft - paddingRight).toFloat() / count
                    val relX = (event.x - paddingLeft).coerceIn(0f, (width - paddingLeft - paddingRight).toFloat())
                    var slot = (relX / slotW).toInt().coerceIn(0, count - 1)
                    if (isRtl) slot = (count - 1) - slot
                    if (event.actionMasked == MotionEvent.ACTION_MOVE && slot != selectedIndex) {
                        selectTab(slot, animate = true)
                        onTabSelected(slot)
                    }
                }
            }
        }
        return super.onTouchEvent(event)
    }

    private fun updateTabTextColors() {
        val activeColor = if (isDarkMode) Color.parseColor("#FFFFFF") else Color.parseColor("#064E3B")
        val inactiveColor = if (isDarkMode) Color.parseColor("#B0C4DE") else Color.parseColor("#475569")
        tabViews.forEachIndexed { i, tv ->
            tv.setTextColor(if (i == selectedIndex) activeColor else inactiveColor)
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val corner = h / 2f

        // 1. Floating Frosted Liquid-Glass Pill Dock Shell
        shellPaint.shader = LinearGradient(
            0f, 0f, 0f, h,
            if (isDarkMode) intArrayOf(Color.parseColor("#D813223A"), Color.parseColor("#E60A1526"))
            else intArrayOf(Color.parseColor("#E8FFFFFF"), Color.parseColor("#DCF0F7FF")),
            null,
            Shader.TileMode.CLAMP
        )
        val shellRect = RectF(dp(2f), dp(2f), w - dp(2f), h - dp(2f))
        canvas.drawRoundRect(shellRect, corner, corner, shellPaint)

        // Subtle luminous glass rim on the dock shell
        shellBorderPaint.strokeWidth = dp(1.2f)
        shellBorderPaint.shader = LinearGradient(
            0f, 0f, 0f, h,
            if (isDarkMode) intArrayOf(Color.parseColor("#55FFFFFF"), Color.parseColor("#1838BDF8"))
            else intArrayOf(Color.parseColor("#CCFFFFFF"), Color.parseColor("#440284C7")),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(shellRect, corner, corner, shellBorderPaint)

        // 2. Sliding 3D Water-Droplet Lens under/over the active tab
        val count = tabViews.size
        if (count > 0) {
            val innerW = w - paddingLeft - paddingRight
            val slotW = innerW / count
            val rtlPos = if (isRtl) (count - 1 - visualPos) else visualPos
            val centerX = paddingLeft + (rtlPos + 0.5f) * slotW
            val centerY = h / 2f

            // Stretch horizontally & slim vertically mid-glide like a real water drop
            val dropW = slotW * (0.94f + stretchFactor * 0.24f)
            val dropH = (h - dp(12f)) * (1.0f - stretchFactor * 0.10f)
            val dropCorner = dropH / 2f

            val dropRect = RectF(
                centerX - dropW / 2f,
                centerY - dropH / 2f,
                centerX + dropW / 2f,
                centerY + dropH / 2f
            )

            // Soft cyan/emerald caustic glow under the water droplet
            dropGlowPaint.shader = RadialGradient(
                centerX, centerY + dp(2f), max(1f, dropW * 0.65f),
                intArrayOf(
                    if (isDarkMode) Color.parseColor("#5510B981") else Color.parseColor("#440EA5E9"),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(
                RectF(dropRect.left - dp(4f), dropRect.top - dp(2f), dropRect.right + dp(4f), dropRect.bottom + dp(4f)),
                dropCorner + dp(4f), dropCorner + dp(4f),
                dropGlowPaint
            )

            // Main translucent refracting water-droplet body (iOS 26 Liquid Glass)
            dropFillPaint.shader = LinearGradient(
                dropRect.left, dropRect.top, dropRect.left, dropRect.bottom,
                if (isDarkMode) intArrayOf(
                    Color.parseColor("#66E0F2FE"),
                    Color.parseColor("#4038BDF8"),
                    Color.parseColor("#5510B981")
                ) else intArrayOf(
                    Color.parseColor("#BBFFFFFF"),
                    Color.parseColor("#6638BDF8"),
                    Color.parseColor("#5510B981")
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(dropRect, dropCorner, dropCorner, dropFillPaint)

            // Specular bright glass border around droplet
            dropRimPaint.strokeWidth = dp(1.35f)
            dropRimPaint.shader = LinearGradient(
                dropRect.left, dropRect.top, dropRect.left, dropRect.bottom,
                intArrayOf(
                    Color.parseColor("#DDFFFFFF"),
                    Color.parseColor("#44BAE6FD"),
                    Color.parseColor("#88A7F3D0")
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(dropRect, dropCorner, dropCorner, dropRimPaint)

            // Top-left bright water specular highlight curve (signature droplet shine!)
            dropSpecPaint.color = Color.argb(if (isDarkMode) 205 else 235, 255, 255, 255)
            dropSpecPaint.strokeWidth = dp(2.0f)
            val shineY = dropRect.top + dp(4.5f)
            val shineHalf = dropW * 0.28f
            canvas.drawLine(centerX - shineHalf, shineY, centerX + shineHalf * 0.65f, shineY, dropSpecPaint)
        }

        super.onDraw(canvas)
    }
}
