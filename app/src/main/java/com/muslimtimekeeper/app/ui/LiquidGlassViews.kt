package com.muslimtimekeeper.app.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.os.Build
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
 * Floating iOS 26 "Liquid Glass" Bottom Navigation Bar:
 * - Translucent frosted glass pill capsule with thin luminous rim, soft shadow, and liquid specular sheen
 * - Organic Liquid Droplet / Gooey Morph: leading edge shoots ahead while trailing edge follows elastically,
 *   stretching like real liquid and settling with Bouncy Spring Physics (OvershootInterpolator)
 * - Soft radial finger-tracking light glow while touching or dragging across tabs
 * - Press & Hold / Drag to scrub smoothly across all tabs, releasing opens the chosen tab!
 */
class LiquidGlassNavBar(
    context: Context,
    private val isDarkMode: Boolean,
    private val isRtl: Boolean,
    labels: List<String>,
    private val seasonTheme: String = "NORMAL",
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

    // Organic Gooey Liquid Droplet state: independent leading & trailing edges!
    private var leadCenterX = -1f
    private var trailCenterX = -1f
    private var currentDropWidth = 0f
    private var magnifyFactor = 0f

    // Finger-tracking soft light glow
    private var fingerDown = false
    private var fingerX = 0f
    private var fingerY = 0f

    private var isScrubbing = false
    private var downX = 0f
    private var leadAnimator: ValueAnimator? = null
    private var trailAnimator: ValueAnimator? = null
    private var magAnimator: ValueAnimator? = null

    // Cached static paints & reusable rects (zero idle CPU / zero lag!)
    private val shellShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shellPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shellSheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shellBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fingerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconCapsulePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconCapsuleRim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dropFillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val agslDropletShader: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) LiquidGlassShader.createDropletShader() else null
    private val agslPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dropRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dropEdgeRefractPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dropSpecPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dropCausticPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }

    private val shellRect = RectF()
    private val shadowRect = RectF()
    private val sheenRect = RectF()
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

        // Soft ambient drop shadow beneath the floating pill
        shadowRect.set(dp(6f), dp(5f), wf - dp(6f), hf + dp(1f))
        shellShadowPaint.shader = LinearGradient(
            0f, hf * 0.4f, 0f, hf + dp(2f),
            intArrayOf(Color.TRANSPARENT, if (isDarkMode) Color.parseColor("#66000000") else Color.parseColor("#2A0F172A")),
            null, Shader.TileMode.CLAMP
        )

        // Frosted transparent glass pill shell (adapts across ENTIRE app for Ramadan & Eid!)
        shellRect.set(dp(2f), dp(1.5f), wf - dp(2f), hf - dp(3f))
        val shellColors = when (seasonTheme) {
            "RAMADAN" -> intArrayOf(Color.parseColor("#DC2E1065"), Color.parseColor("#EC451A03"))
            "EID" -> intArrayOf(Color.parseColor("#DC064E3B"), Color.parseColor("#EC78350F"))
            else -> if (isDarkMode) intArrayOf(Color.parseColor("#C8142540"), Color.parseColor("#DC0A1526"))
                    else intArrayOf(Color.parseColor("#DEFFFFFF"), Color.parseColor("#CCEDF5FF"))
        }
        shellPaint.shader = LinearGradient(0f, 0f, 0f, hf - dp(2f), shellColors, null, Shader.TileMode.CLAMP)

        // Subtle liquid surface sheen across top half of capsule
        sheenRect.set(dp(12f), dp(2.5f), wf - dp(12f), hf * 0.46f)
        shellSheenPaint.shader = LinearGradient(
            0f, dp(2f), 0f, hf * 0.46f,
            intArrayOf(Color.argb(if (isDarkMode) 48 else 120, 255, 255, 255), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP
        )

        // Thin luminous glowing glass border
        shellBorderPaint.strokeWidth = dp(1.35f)
        val borderCols = when (seasonTheme) {
            "RAMADAN" -> intArrayOf(Color.parseColor("#CCFDE047"), Color.parseColor("#88F59E0B"), Color.parseColor("#A8A855F7"))
            "EID" -> intArrayOf(Color.parseColor("#CCFDE047"), Color.parseColor("#8810B981"), Color.parseColor("#AAF59E0B"))
            else -> if (isDarkMode) intArrayOf(Color.parseColor("#88FFFFFF"), Color.parseColor("#2E7DD3FC"), Color.parseColor("#44FFFFFF"))
                    else intArrayOf(Color.parseColor("#F5FFFFFF"), Color.parseColor("#4438BDF8"), Color.parseColor("#BBFFFFFF"))
        }
        shellBorderPaint.shader = LinearGradient(0f, 0f, 0f, hf, borderCols, null, Shader.TileMode.CLAMP)

        iconCapsulePaint.shader = LinearGradient(
            0f, dp(8f), 0f, hf - dp(8f),
            if (isDarkMode) intArrayOf(Color.parseColor("#18FFFFFF"), Color.parseColor("#04FFFFFF"))
            else intArrayOf(Color.parseColor("#77FFFFFF"), Color.parseColor("#18BAE6FD")),
            null, Shader.TileMode.CLAMP
        )
        iconCapsuleRim.strokeWidth = dp(0.75f)
        iconCapsuleRim.color = Color.parseColor(if (isDarkMode) "#1EFFFFFF" else "#55FFFFFF")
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
            if (x >= row.left + tv.left && x <= row.left + tv.right) return i
        }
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
        if (width > 0 && leadAnimator?.isRunning != true && trailAnimator?.isRunning != true && !isScrubbing) {
            val cx = centerForTab(selectedIndex)
            leadCenterX = cx
            trailCenterX = cx
            currentDropWidth = widthForTab(selectedIndex)
        }
    }

    private fun animateMagnify(target: Float) {
        magAnimator?.cancel()
        magAnimator = ValueAnimator.ofFloat(magnifyFactor, target).apply {
            duration = if (target > 0.5f) 180L else 260L
            interpolator = OvershootInterpolator(1.5f)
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
            val targetScale = if (active) (if (isScrubbing) 1.22f else 1.13f) else 1.0f
            tv.animate().cancel()
            tv.animate().scaleX(targetScale).scaleY(targetScale).setDuration(170L).setInterpolator(OvershootInterpolator(1.6f)).start()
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
        if (!animate || leadCenterX < 0f || prev == target) {
            leadCenterX = targetX
            trailCenterX = targetX
            currentDropWidth = targetW
            invalidate()
            return
        }

        // Organic Gooey Liquid Droplet Physics:
        // Leading edge shoots ahead fast, trailing edge stretches & catches up with bouncy spring!
        val startLead = leadCenterX
        val startTrail = trailCenterX
        currentDropWidth = targetW

        leadAnimator?.cancel()
        trailAnimator?.cancel()

        leadAnimator = ValueAnimator.ofFloat(startLead, targetX).apply {
            duration = 280L
            interpolator = OvershootInterpolator(1.35f)
            addUpdateListener {
                leadCenterX = it.animatedValue as Float
                invalidate()
            }
            start()
        }

        trailAnimator = ValueAnimator.ofFloat(startTrail, targetX).apply {
            startDelay = 55L
            duration = 390L
            interpolator = OvershootInterpolator(1.65f)
            addUpdateListener {
                trailCenterX = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        fingerX = event.x
        fingerY = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                fingerDown = true
                downX = event.x
                isScrubbing = false
                hoverIndex = tabIndexAtX(event.x)
                removeCallbacks(longPressTrigger)
                postDelayed(longPressTrigger, 170L)
                animateMagnify(0.65f)
                invalidate()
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
                    leadAnimator?.cancel()
                    trailAnimator?.cancel()
                    val lo = min(centerForTab(0), centerForTab(tabViews.size - 1))
                    val hi = max(centerForTab(0), centerForTab(tabViews.size - 1))
                    val clampedX = event.x.coerceIn(lo, hi)
                    // Organic gooey drag: leading edge tracks finger instantly, trailing edge follows elastically!
                    leadCenterX = clampedX
                    trailCenterX += (clampedX - trailCenterX) * 0.38f
                    val newHover = tabIndexAtX(clampedX)
                    if (newHover != hoverIndex) {
                        hoverIndex = newHover
                        currentDropWidth = widthForTab(newHover)
                        updateTabVisuals(newHover)
                        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    }
                    invalidate()
                } else {
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                fingerDown = false
                removeCallbacks(longPressTrigger)
                val finalIdx = tabIndexAtX(event.x)
                val wasScrub = isScrubbing
                isScrubbing = false
                animateMagnify(0.0f)
                if (finalIdx != selectedIndex || wasScrub) {
                    selectTab(finalIdx, animate = true)
                    onTabSelected(finalIdx)
                } else {
                    selectTab(selectedIndex, animate = true)
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                fingerDown = false
                removeCallbacks(longPressTrigger)
                isScrubbing = false
                animateMagnify(0.0f)
                selectTab(selectedIndex, animate = true)
                invalidate()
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

        // 0. Soft ambient drop shadow
        canvas.drawRoundRect(shadowRect, corner, corner, shellShadowPaint)

        // 1. Floating Frosted Liquid-Glass Pill Capsule + Liquid Sheen + Luminous Rim
        canvas.drawRoundRect(shellRect, corner, corner, shellPaint)
        canvas.drawRoundRect(sheenRect, corner * 0.7f, corner * 0.7f, shellSheenPaint)
        canvas.drawRoundRect(shellRect, corner, corner, shellBorderPaint)

        // 1B. Soft Finger-Tracking Light Glow inside the frosted glass
        if (fingerDown) {
            fingerGlowPaint.shader = RadialGradient(
                fingerX, fingerY, dp(52f),
                intArrayOf(
                    Color.argb(if (isDarkMode) 70 else 110, 186, 230, 253),
                    Color.TRANSPARENT
                ),
                null, Shader.TileMode.CLAMP
            )
            canvas.save()
            val clipPath = Path().apply { addRoundRect(shellRect, corner, corner, Path.Direction.CW) }
            canvas.clipPath(clipPath)
            canvas.drawCircle(fingerX, fingerY, dp(52f), fingerGlowPaint)
            canvas.restore()
        }

        // 2. Subtle 3D Glass Capsules behind all icons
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

        // 3. Organic Gooey Liquid Droplet Indicator (leadCenterX..trailCenterX elastic stretch!)
        if (leadCenterX >= 0f && trailCenterX >= 0f && currentDropWidth > 0f) {
            val leftCenter = min(leadCenterX, trailCenterX)
            val rightCenter = max(leadCenterX, trailCenterX)
            val stretchDist = rightCenter - leftCenter
            val midX = (leftCenter + rightCenter) / 2f
            val cy = centerYForTab(hoverIndex)

            val swell = 1.0f + magnifyFactor * 0.24f
            val halfW = (currentDropWidth * 0.49f) * swell
            // Organic volume conservation: as droplet stretches horizontally, it slims slightly vertically!
            val squish = (stretchDist / dp(140f)).coerceIn(0f, 0.22f)
            val dropH = (h - dp(10f)) * (1.0f - squish) * swell
            val dropCorner = dropH / 2f

            dropRect.set(
                (leftCenter - halfW).coerceAtLeast(dp(3f)),
                cy - dropH / 2f,
                (rightCenter + halfW).coerceAtMost(w - dp(3f)),
                cy + dropH / 2f
            )
            val dropW = dropRect.width()

            // 3A. Real GPU AGSL Liquid-Glass Water-Droplet Shader (Android 13+ API 33+), with Crystal Canvas fallback!
            val usedAgsl = LiquidGlassShader.applyDropletShader(
                paint = agslPaint,
                shaderObj = agslDropletShader,
                cx = midX,
                cy = cy,
                halfW = dropW / 2f,
                halfH = dropH / 2f,
                corner = dropCorner,
                isDarkMode = isDarkMode,
                fingerX = fingerX,
                fingerY = fingerY,
                fingerDown = fingerDown
            )
            if (usedAgsl) {
                glossRect.set(dropRect.left - dp(2f), dropRect.top - dp(2f), dropRect.right + dp(2f), dropRect.bottom + dp(2f))
                canvas.drawRoundRect(glossRect, dropCorner + dp(2f), dropCorner + dp(2f), agslPaint)
            } else {
            // Fallback Ultra-Pure 95% Crystal-Clear Water Body (Android 8-12)
            dropFillPaint.shader = RadialGradient(
                midX, cy, max(1f, dropW * 0.56f),
                if (isDarkMode) intArrayOf(
                    Color.parseColor("#04FFFFFF"),
                    Color.parseColor("#0CFFFFFF"),
                    Color.parseColor("#30E0F2FE"),
                    Color.parseColor("#66FFFFFF")
                ) else intArrayOf(
                    Color.parseColor("#08FFFFFF"),
                    Color.parseColor("#14FFFFFF"),
                    Color.parseColor("#38BAE6FD"),
                    Color.parseColor("#99FFFFFF")
                ),
                floatArrayOf(0f, 0.58f, 0.86f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(dropRect, dropCorner, dropCorner, dropFillPaint)

            // 3B. Thin Fresnel Prism Refraction Edge (crystal ice-cyan sheen on curved sides)
            dropEdgeRefractPaint.strokeWidth = dp(2.0f)
            dropEdgeRefractPaint.shader = LinearGradient(
                dropRect.left, cy, dropRect.right, cy,
                intArrayOf(Color.parseColor("#997DD3FC"), Color.parseColor("#18FFFFFF"), Color.parseColor("#99A5F3FC")),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(dropRect, dropCorner, dropCorner, dropEdgeRefractPaint)

            // 3C. Razor-Sharp Glistening Pure White Outer Rim
            dropRimPaint.strokeWidth = dp(1.35f)
            dropRimPaint.shader = LinearGradient(
                midX, dropRect.top, midX, dropRect.bottom,
                intArrayOf(Color.parseColor("#FFFFFFFF"), Color.parseColor("#55FFFFFF"), Color.parseColor("#D8E0F2FE")),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(dropRect, dropCorner, dropCorner, dropRimPaint)

            // 3D. Crisp Curved Morning-Dew Specular Glint + 4-Point Diamond Sparkle!
            glossRect.set(dropRect.left + dp(8f), dropRect.top + dp(2.5f), dropRect.left + dropW * 0.55f, dropRect.top + dp(7.8f))
            dropSpecPaint.shader = LinearGradient(
                glossRect.left, glossRect.top, glossRect.left, glossRect.bottom,
                intArrayOf(Color.argb(245, 255, 255, 255), Color.TRANSPARENT),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(glossRect, dp(4f), dp(4f), dropSpecPaint)

            // Diamond sparkle star at top-left highlight
            dropSpecPaint.shader = null
            dropSpecPaint.color = Color.argb(255, 255, 255, 255)
            val spX = dropRect.left + dp(11f)
            val spY = dropRect.top + dp(6.2f)
            val spR = dp(3.6f)
            dropCausticPaint.strokeWidth = dp(1.2f)
            dropCausticPaint.color = Color.argb(250, 255, 255, 255)
            canvas.drawLine(spX - spR, spY, spX + spR, spY, dropCausticPaint)
            canvas.drawLine(spX, spY - spR, spX, spY + spR, dropCausticPaint)
            canvas.drawCircle(spX, spY, dp(1.4f), dropSpecPaint)

            // Subtle secondary droplet sparkle near bottom-right caustic focus
            val sp2X = dropRect.right - dp(11f)
            val sp2Y = dropRect.bottom - dp(5.5f)
            canvas.drawCircle(sp2X, sp2Y, dp(1.2f), dropSpecPaint)

            // 3E. Clear Bottom Caustic Refraction Arc
            dropCausticPaint.strokeWidth = dp(1.6f)
            dropCausticPaint.color = Color.argb(if (isDarkMode) 210 else 235, 224, 242, 254)
            canvas.drawLine(midX - dropW * 0.22f, dropRect.bottom - dp(2.8f), midX + dropW * 0.22f, dropRect.bottom - dp(2.8f), dropCausticPaint)
            }
        }

        super.onDraw(canvas)
    }
}
