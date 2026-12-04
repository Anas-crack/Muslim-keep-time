package com.muslimtimekeeper.app.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Curved iOS/macOS Glass Cards & Circular Avatar Helper.
 */
object NeonGlassStyle {
    fun curvedNeonCard(context: Context, isDark: Boolean, neonHex: String = "#38BDF8", radiusDp: Int = 22): LayerDrawable {
        val d = context.resources.displayMetrics.density
        val r = radiusDp * d

        val neonGlow = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                Color.TRANSPARENT,
                Color.TRANSPARENT,
                Color.parseColor(if (isDark) "#60" + neonHex.removePrefix("#") else "#3C" + neonHex.removePrefix("#"))
            )
        ).apply { cornerRadius = r }

        val glassBody = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            if (isDark) intArrayOf(Color.parseColor("#D4101C32"), Color.parseColor("#E6081120"))
            else intArrayOf(Color.parseColor("#F4FFFFFF"), Color.parseColor("#E8F1F7FC"))
        ).apply {
            cornerRadius = r
            setStroke((1.15f * d).toInt().coerceAtLeast(1), Color.parseColor(if (isDark) "#3EFFFFFF" else "#B5FFFFFF"))
        }

        val ld = LayerDrawable(arrayOf(neonGlow, glassBody))
        ld.setLayerInset(1, 0, 0, 0, (3.4f * d).toInt())
        return ld
    }

    fun makeCircularBitmap(src: Bitmap): Bitmap {
        val size = min(src.width, src.height)
        val xOff = (src.width - size) / 2
        val yOff = (src.height - size) / 2
        val sq = Bitmap.createBitmap(src, xOff, yOff, size, size)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = size / 2f
        canvas.drawCircle(r, r, r, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(sq, 0f, 0f, paint)
        return out
    }
}

/**
 * Lightweight, zero-lag Water-Droplet Tap Ripple Overlay.
 */
class WaterRippleOverlay(context: Context) : View(context) {

    private data class Droplet(val x: Float, val y: Float, var progress: Float = 0f, val maxRadius: Float)

    private val droplets = mutableListOf<Droplet>()
    private val density = context.resources.displayMetrics.density
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val specPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val arcRect = RectF()

    init {
        isClickable = false
        isFocusable = false
    }

    fun spawnDroplet(rawX: Float, rawY: Float) {
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        val d = Droplet(rawX - loc[0], rawY - loc[1], 0f, 44f * density)
        if (droplets.size >= 4) droplets.removeAt(0)
        droplets.add(d)

        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 380L
            interpolator = DecelerateInterpolator(1.5f)
            addUpdateListener { anim ->
                d.progress = anim.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    droplets.remove(d)
                    invalidate()
                }
            })
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (droplets.isEmpty()) return
        for (d in droplets) {
            val p = d.progress
            val fade = (1f - p).coerceIn(0f, 1f)
            val r = (6f * density) + p * d.maxRadius

            ringPaint.color = Color.argb((fade * 185).toInt(), 224, 242, 254)
            ringPaint.strokeWidth = (2.1f * fade + 0.6f) * density
            canvas.drawCircle(d.x, d.y, r, ringPaint)

            specPaint.color = Color.argb((fade * 225).toInt(), 255, 255, 255)
            specPaint.strokeWidth = (1.8f * fade) * density
            arcRect.set(d.x - r * 0.76f, d.y - r * 0.76f, d.x + r * 0.76f, d.y + r * 0.76f)
            canvas.drawArc(arcRect, 205f, 52f, false, specPaint)
        }
    }
}

/**
 * Ultra-Smooth, Zero-Lag iOS 26 Liquid Glass Bottom Dock:
 * - ZERO Gyroscope/Sensor background redraws (instant 60fps performance!)
 * - Droplet sits DEAD-CENTER over the active icon (exact tv bounds)
 * - Press & Hold or Drag smoothly swells the 3D crystal water lens and lets you scrub across ALL tabs;
 *   lifting your finger (ACTION_UP) snaps cleanly and opens the chosen tab!
 */
class LiquidGlassNavBar(
    context: Context,
    private val isDarkMode: Boolean,
    private val isRtl: Boolean,
    labels: List<String>,
    private val onTabSelected: (Int) -> Unit
) : FrameLayout(context) {

    private val density = context.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private fun dp(v: Float): Float = v * density

    private val row = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        clipChildren = false
        clipToPadding = false
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
    }

    val tabViews: List<TextView>
    private var selectedIndex = 0
    private var hoverIndex = 0
    private var currentDropCenterX = -1f
    private var currentDropWidth = 0f
    private var stretchFactor = 0f
    private var magnifyFactor = 0f
    private var isScrubbing = false
    private var downX = 0f
    private var slideAnimator: ValueAnimator? = null
    private var magAnimator: ValueAnimator? = null

    // Cached static paints & reusable rects (zero per-frame GC allocation!)
    private val shellPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shellBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val neonBottomPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconCapsulePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconCapsuleRim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dropFillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dropRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dropEdgeRefractPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dropSpecPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dropCausticPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }

    private val shellRect = RectF()
    private val neonRect = RectF()
    private val capRect = RectF()
    private val dropRect = RectF()
    private val glossRect = RectF()

    private val longPressTrigger = Runnable {
        if (!isScrubbing) {
            isScrubbing = true
            parent?.requestDisallowInterceptTouchEvent(true)
            animateMagnify(1.0f)
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        }
    }

    init {
        setWillNotDraw(false)
        clipToPadding = false
        clipChildren = false
        val padH = dp(6f).toInt()
        val padV = dp(6f).toInt()
        setPadding(padH, padV, padH, padV)

        tabViews = labels.mapIndexed { idx, txt ->
            TextView(context).apply {
                text = txt
                gravity = Gravity.CENTER
                textSize = 9.8f
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(1f).toInt(), dp(8f).toInt(), dp(1f).toInt(), dp(8f).toInt())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                isClickable = false
            }.also { row.addView(it) }
        }
        addView(row)
        updateTabVisuals(0)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val wf = w.toFloat()
        val hf = h.toFloat()

        neonRect.set(dp(8f), dp(4f), wf - dp(8f), hf)
        neonBottomPaint.shader = LinearGradient(
            0f, hf * 0.45f, 0f, hf,
            intArrayOf(Color.TRANSPARENT, if (isDarkMode) Color.parseColor("#5538BDF8") else Color.parseColor("#350EA5E9")),
            null, Shader.TileMode.CLAMP
        )

        shellRect.set(dp(2f), dp(1.5f), wf - dp(2f), hf - dp(3f))
        shellPaint.shader = LinearGradient(
            0f, 0f, 0f, hf - dp(2f),
            if (isDarkMode) intArrayOf(Color.parseColor("#DC13223A"), Color.parseColor("#EC0A1424"))
            else intArrayOf(Color.parseColor("#EEFFFFFF"), Color.parseColor("#E2EEF6FF")),
            null, Shader.TileMode.CLAMP
        )
        shellBorderPaint.strokeWidth = dp(1.2f)
        shellBorderPaint.shader = LinearGradient(
            0f, 0f, 0f, hf,
            if (isDarkMode) intArrayOf(Color.parseColor("#66FFFFFF"), Color.parseColor("#2238BDF8"))
            else intArrayOf(Color.parseColor("#EEFFFFFF"), Color.parseColor("#440284C7")),
            null, Shader.TileMode.CLAMP
        )

        iconCapsulePaint.shader = LinearGradient(
            0f, dp(8f), 0f, hf - dp(8f),
            if (isDarkMode) intArrayOf(Color.parseColor("#1EFFFFFF"), Color.parseColor("#06FFFFFF"))
            else intArrayOf(Color.parseColor("#88FFFFFF"), Color.parseColor("#1EBAE6FD")),
            null, Shader.TileMode.CLAMP
        )
        iconCapsuleRim.strokeWidth = dp(0.8f)
        iconCapsuleRim.color = Color.parseColor(if (isDarkMode) "#22FFFFFF" else "#66FFFFFF")
    }

    private fun centerForTab(index: Int): Float {
        val tv = tabViews.getOrNull(index) ?: return width / 2f
        if (tv.width > 0) return row.left + tv.left + tv.width / 2f
        val count = max(1, tabViews.size)
        return paddingLeft + (index + 0.5f) * ((width - paddingLeft - paddingRight).toFloat() / count)
    }

    private fun centerYForTab(index: Int): Float {
        val tv = tabViews.getOrNull(index)
        if (tv != null && tv.height > 0) return row.top + tv.top + tv.height / 2f
        return height / 2f
    }

    private fun widthForTab(index: Int): Float {
        val tv = tabViews.getOrNull(index)
        if (tv != null && tv.width > 0) return tv.width.toFloat()
        return (width - paddingLeft - paddingRight).toFloat() / max(1, tabViews.size)
    }

    private fun tabIndexAtX(x: Float): Int {
        for (i in tabViews.indices) {
            val tv = tabViews[i]
            val l = row.left + tv.left
            val r = row.left + tv.right
            if (x >= l && x <= r) return i
        }
        // Clamp to nearest edge
        var best = 0
        var bestDist = Float.MAX_VALUE
        for (i in tabViews.indices) {
            val d = abs(x - centerForTab(i))
            if (d < bestDist) { bestDist = d; best = i }
        }
        return best
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (width > 0 && slideAnimator?.isRunning != true && !isScrubbing) {
            currentDropCenterX = centerForTab(selectedIndex)
            currentDropWidth = widthForTab(selectedIndex)
        }
    }

    private fun animateMagnify(target: Float) {
        magAnimator?.cancel()
        magAnimator = ValueAnimator.ofFloat(magnifyFactor, target).apply {
            duration = if (target > 0.5f) 170L else 240L
            interpolator = OvershootInterpolator(1.3f)
            addUpdateListener {
                magnifyFactor = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun updateTabVisuals(highlightIdx: Int) {
        val activeColor = if (isDarkMode) Color.parseColor("#FFFFFF") else Color.parseColor("#0284C7")
        val inactiveColor = if (isDarkMode) Color.parseColor("#CBD5E1") else Color.parseColor("#475569")
        tabViews.forEachIndexed { i, tv ->
            val active = (i == highlightIdx)
            tv.setTextColor(if (active) activeColor else inactiveColor)
            val targetScale = if (active) (if (isScrubbing) 1.22f else 1.12f) else 1.0f
            tv.animate().cancel()
            tv.animate().scaleX(targetScale).scaleY(targetScale).setDuration(150L).start()
        }
    }

    fun selectTab(index: Int, animate: Boolean = true) {
        val target = index.coerceIn(0, max(0, tabViews.size - 1))
        val prev = selectedIndex
        selectedIndex = target
        hoverIndex = target
        updateTabVisuals(target)

        val targetX = centerForTab(target)
        val targetW = widthForTab(target)
        if (!animate || currentDropCenterX < 0f || prev == target) {
            currentDropCenterX = targetX
            currentDropWidth = targetW
            stretchFactor = 0f
            invalidate()
            return
        }

        val startX = currentDropCenterX
        val distSlots = abs(target - prev).coerceAtLeast(1)
        slideAnimator?.cancel()
        slideAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 320L
            interpolator = OvershootInterpolator(1.1f)
            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                currentDropCenterX = startX + (targetX - startX) * t
                currentDropWidth = targetW
                val arc = sin(anim.animatedFraction * Math.PI).toFloat().coerceIn(0f, 1f)
                stretchFactor = arc * min(0.85f, distSlots * 0.35f)
                invalidate()
            }
            start()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                isScrubbing = false
                hoverIndex = tabIndexAtX(event.x)
                removeCallbacks(longPressTrigger)
                postDelayed(longPressTrigger, 180L)
                animateMagnify(0.65f)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isScrubbing && abs(event.x - downX) > touchSlop) {
                    removeCallbacks(longPressTrigger)
                    isScrubbing = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                    animateMagnify(1.0f)
                }
                if (isScrubbing && width > 0) {
                    slideAnimator?.cancel()
                    val minX = centerForTab(if (isRtl) tabViews.size - 1 else 0)
                    val maxX = centerForTab(if (isRtl) 0 else tabViews.size - 1)
                    val lo = min(minX, maxX)
                    val hi = max(minX, maxX)
                    val clampedX = event.x.coerceIn(lo, hi)
                    stretchFactor = min(0.45f, abs(clampedX - currentDropCenterX) / dp(40f))
                    currentDropCenterX = clampedX
                    val newHover = tabIndexAtX(clampedX)
                    if (newHover != hoverIndex) {
                        hoverIndex = newHover
                        currentDropWidth = widthForTab(newHover)
                        updateTabVisuals(newHover)
                        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    }
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPressTrigger)
                val finalIdx = tabIndexAtX(event.x)
                val wasScrub = isScrubbing
                isScrubbing = false
                animateMagnify(0.0f)
                stretchFactor = 0f
                if (finalIdx != selectedIndex || wasScrub) {
                    selectTab(finalIdx, animate = true)
                    onTabSelected(finalIdx)
                } else {
                    selectTab(selectedIndex, animate = true)
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPressTrigger)
                isScrubbing = false
                animateMagnify(0.0f)
                stretchFactor = 0f
                selectTab(selectedIndex, animate = true)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val corner = h / 2f

        // 0. Subtle bottom neon under-glow
        canvas.drawRoundRect(neonRect, corner, corner, neonBottomPaint)

        // 1. Floating Frosted Liquid-Glass Pill Shell
        canvas.drawRoundRect(shellRect, corner, corner, shellPaint)
        canvas.drawRoundRect(shellRect, corner, corner, shellBorderPaint)

        // 2. Subtle 3D Glass Capsules behind all icons (dead-centered on each TextView)
        for (i in tabViews.indices) {
            val tv = tabViews[i]
            if (tv.width <= 0) continue
            val cx = row.left + tv.left + tv.width / 2f
            val cy = centerYForTab(i)
            val cw = tv.width * 0.84f
            val ch = min(h - dp(16f), tv.height.toFloat() + dp(4f))
            capRect.set(cx - cw / 2f, cy - ch / 2f, cx + cw / 2f, cy + ch / 2f)
            canvas.drawRoundRect(capRect, ch / 2f, ch / 2f, iconCapsulePaint)
            canvas.drawRoundRect(capRect, ch / 2f, ch / 2f, iconCapsuleRim)
        }

        // 3. Crystal-Clear 3D Pure Water Droplet Lens — DEAD-CENTER over the icon!
        if (currentDropCenterX >= 0f && currentDropWidth > 0f) {
            val cx = currentDropCenterX
            val cy = centerYForTab(hoverIndex)
            val swell = 1.0f + magnifyFactor * 0.25f
            val dropW = currentDropWidth * (0.98f + stretchFactor * 0.22f) * swell
            val dropH = (h - dp(10f)) * (1.0f - stretchFactor * 0.05f) * swell
            val dropCorner = dropH / 2f

            dropRect.set(cx - dropW / 2f, cy - dropH / 2f, cx + dropW / 2f, cy + dropH / 2f)

            // 3A. Pure Crystal-Clear Magnifying Water Lens Body
            dropFillPaint.shader = LinearGradient(
                dropRect.left, dropRect.top, dropRect.left, dropRect.bottom,
                if (isDarkMode) intArrayOf(
                    Color.parseColor("#78FFFFFF"),
                    Color.parseColor("#24E0F2FE"),
                    Color.parseColor("#44FFFFFF")
                ) else intArrayOf(
                    Color.parseColor("#DDFFFFFF"),
                    Color.parseColor("#4AE0F2FE"),
                    Color.parseColor("#AAFFFFFF")
                ),
                floatArrayOf(0f, 0.50f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(dropRect, dropCorner, dropCorner, dropFillPaint)

            // 3B. Curved Side Refraction Edge (iOS 26 curved-glass rim)
            dropEdgeRefractPaint.strokeWidth = dp(2.2f)
            dropEdgeRefractPaint.shader = LinearGradient(
                dropRect.left, cy, dropRect.right, cy,
                intArrayOf(Color.parseColor("#CC38BDF8"), Color.parseColor("#33FFFFFF"), Color.parseColor("#CC7DD3FC")),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(dropRect, dropCorner, dropCorner, dropEdgeRefractPaint)

            // 3C. Crisp White Outer Specular Rim
            dropRimPaint.strokeWidth = dp(1.3f)
            dropRimPaint.color = Color.argb(if (isDarkMode) 230 else 250, 255, 255, 255)
            canvas.drawRoundRect(dropRect, dropCorner, dropCorner, dropRimPaint)

            // 3D. Top Glossy Water Dome Shine + Sparkle
            glossRect.set(dropRect.left + dp(7f), dropRect.top + dp(2.2f), dropRect.right - dp(7f), dropRect.top + dp(11f))
            dropSpecPaint.shader = LinearGradient(
                cx, glossRect.top, cx, glossRect.bottom,
                intArrayOf(Color.argb(if (isDarkMode) 225 else 245, 255, 255, 255), Color.TRANSPARENT),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(glossRect, dp(5.5f), dp(5.5f), dropSpecPaint)
            dropSpecPaint.shader = null
            dropSpecPaint.color = Color.argb(245, 255, 255, 255)
            canvas.drawCircle(dropRect.left + dp(10.5f), dropRect.top + dp(6.5f), dp(2.0f), dropSpecPaint)

            // 3E. Bottom Caustic Light Bounce
            dropCausticPaint.strokeWidth = dp(1.7f)
            dropCausticPaint.color = Color.argb(if (isDarkMode) 185 else 220, 186, 230, 253)
            canvas.drawLine(cx - dropW * 0.24f, dropRect.bottom - dp(3.2f), cx + dropW * 0.24f, dropRect.bottom - dp(3.2f), dropCausticPaint)
        }

        super.onDraw(canvas)
    }
}
