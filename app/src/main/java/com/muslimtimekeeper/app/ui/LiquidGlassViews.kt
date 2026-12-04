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
 * Helper to create curved iOS/macOS glass cards & dialogs with a subtle bottom neon glow rim.
 */
object NeonGlassStyle {
    fun curvedNeonCard(context: Context, isDark: Boolean, neonHex: String = "#38BDF8", radiusDp: Int = 22): LayerDrawable {
        val d = context.resources.displayMetrics.density
        val r = radiusDp * d

        // Layer 0: Subtle neon glow peeking from underneath the bottom rim
        val neonGlow = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                Color.TRANSPARENT,
                Color.TRANSPARENT,
                Color.parseColor(if (isDark) "#55" + neonHex.removePrefix("#") else "#38" + neonHex.removePrefix("#"))
            )
        ).apply { cornerRadius = r }

        // Layer 1: Main curved frosted glass body
        val glassBody = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            if (isDark) intArrayOf(Color.parseColor("#CC111F36"), Color.parseColor("#DD0B1526"))
            else intArrayOf(Color.parseColor("#F0FFFFFF"), Color.parseColor("#E6F1F7FC"))
        ).apply {
            cornerRadius = r
            setStroke((1.1f * d).toInt().coerceAtLeast(1), Color.parseColor(if (isDark) "#3AFFFFFF" else "#B0FFFFFF"))
        }

        val ld = LayerDrawable(arrayOf(neonGlow, glassBody))
        // Inset glassBody 3dp from bottom so the neon glow shines softly from underneath!
        ld.setLayerInset(1, 0, 0, 0, (3.2f * d).toInt())
        return ld
    }
}

/**
 * Full-screen non-intercepting Crystal-Clear 3D Water-Droplet Ripple Overlay.
 * Pure crystal ice-white/sky refraction — zero muddy green!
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
        val d = Droplet(x, y, 0f, 54f * density)
        droplets.add(d)
        if (droplets.size > 10) droplets.removeAt(0)

        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 500L
            interpolator = DecelerateInterpolator(1.6f)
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
        super.onDraw(canvas)
        for (d in droplets) {
            val p = d.progress
            val fade = (1f - p).coerceIn(0f, 1f)
            val r = (7f * density) + p * d.maxRadius

            // Pure crystal-clear translucent water body
            innerPaint.shader = RadialGradient(
                d.x, d.y, max(1f, r),
                intArrayOf(
                    Color.argb((fade * 22).toInt(), 255, 255, 255),
                    Color.argb((fade * 52).toInt(), 224, 242, 254),
                    Color.argb(0, 186, 230, 253)
                ),
                floatArrayOf(0f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(d.x, d.y, r, innerPaint)

            // Crisp pure-water outer rim
            ringPaint.color = Color.argb((fade * 210).toInt(), 255, 255, 255)
            ringPaint.strokeWidth = (2.4f * fade + 0.7f) * density
            canvas.drawCircle(d.x, d.y, r, ringPaint)

            // Subtle inner ripple ring
            if (p > 0.14f) {
                val r2 = r * 0.62f
                ringPaint.color = Color.argb((fade * 120).toInt(), 186, 230, 253)
                ringPaint.strokeWidth = (1.3f * fade) * density
                canvas.drawCircle(d.x, d.y, r2, ringPaint)
            }

            // Bright specular water glint arc
            specPaint.color = Color.argb((fade * 235).toInt(), 255, 255, 255)
            specPaint.strokeWidth = (2.2f * fade) * density
            val arcRect = RectF(d.x - r * 0.76f, d.y - r * 0.76f, d.x + r * 0.76f, d.y + r * 0.76f)
            canvas.drawArc(arcRect, 205f, 52f, false, specPaint)
        }
    }
}

/**
 * Floating iOS 26 / macOS Liquid Glass Bottom Dock.
 * Uses ACTUAL laid-out tabView coordinates (tv.left..tv.right) so RTL & LTR alignment is 100% EXACT!
 * Renders a crystal-clear 3D pure water droplet with convex highlight, caustic reflection, and 3D raised glass icon pills.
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
    private var currentDropCenterX = -1f
    private var currentDropWidth = 0f
    private var stretchFactor = 0f
    private var slideAnimator: ValueAnimator? = null

    private val shellPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shellBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val neonBottomPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconCapsulePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconCapsuleRim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dropShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dropFillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dropRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dropSpecPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dropCausticPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }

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

    private fun centerForTab(index: Int): Float {
        val tv = tabViews.getOrNull(index) ?: return width / 2f
        if (tv.width > 0) {
            return row.left + tv.left + tv.width / 2f
        }
        val count = max(1, tabViews.size)
        val slotW = (width - paddingLeft - paddingRight).toFloat() / count
        return paddingLeft + (index + 0.5f) * slotW
    }

    private fun widthForTab(index: Int): Float {
        val tv = tabViews.getOrNull(index)
        if (tv != null && tv.width > 0) return tv.width.toFloat()
        val count = max(1, tabViews.size)
        return (width - paddingLeft - paddingRight).toFloat() / count
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (currentDropCenterX < 0f && width > 0) {
            currentDropCenterX = centerForTab(selectedIndex)
            currentDropWidth = widthForTab(selectedIndex)
        } else if (slideAnimator?.isRunning != true && width > 0) {
            currentDropCenterX = centerForTab(selectedIndex)
            currentDropWidth = widthForTab(selectedIndex)
        }
    }

    fun selectTab(index: Int, animate: Boolean = true) {
        val target = index.coerceIn(0, max(0, tabViews.size - 1))
        val prev = selectedIndex
        selectedIndex = target
        updateTabTextColors()

        // Smooth 3D pop bounce on the tapped icon
        tabViews.getOrNull(target)?.let { tv ->
            tv.animate().cancel()
            tv.scaleX = 0.88f
            tv.scaleY = 0.88f
            tv.animate()
                .scaleX(1.09f)
                .scaleY(1.09f)
                .setDuration(250L)
                .setInterpolator(OvershootInterpolator(2.4f))
                .withEndAction {
                    tv.animate().scaleX(1.0f).scaleY(1.0f).setDuration(140L).start()
                }
                .start()
        }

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
            duration = 410L
            interpolator = OvershootInterpolator(1.12f)
            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                currentDropCenterX = startX + (targetX - startX) * t
                currentDropWidth = targetW
                val rawT = anim.animatedFraction
                stretchFactor = sin(rawT * Math.PI).toFloat().coerceIn(0f, 1f) * min(1.0f, distSlots * 0.42f)
                invalidate()
            }
            start()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_MOVE && width > 0) {
            val touchX = event.x
            var hitIdx = -1
            for (i in tabViews.indices) {
                val tv = tabViews[i]
                val l = row.left + tv.left
                val r = row.left + tv.right
                if (touchX >= l && touchX <= r) {
                    hitIdx = i
                    break
                }
            }
            if (hitIdx >= 0 && hitIdx != selectedIndex) {
                selectTab(hitIdx, animate = true)
                onTabSelected(hitIdx)
            }
        }
        return super.onTouchEvent(event)
    }

    private fun updateTabTextColors() {
        val activeColor = if (isDarkMode) Color.parseColor("#FFFFFF") else Color.parseColor("#0F172A")
        val inactiveColor = if (isDarkMode) Color.parseColor("#CBD5E1") else Color.parseColor("#475569")
        tabViews.forEachIndexed { i, tv ->
            tv.setTextColor(if (i == selectedIndex) activeColor else inactiveColor)
            tv.setShadowLayer(
                if (i == selectedIndex) dp(4f) else 0f,
                0f, dp(1f),
                if (isDarkMode) Color.parseColor("#8838BDF8") else Color.parseColor("#55FFFFFF")
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val corner = h / 2f

        // 0. Subtle bottom neon under-glow beneath the floating dock
        neonBottomPaint.shader = LinearGradient(
            0f, h * 0.45f, 0f, h,
            intArrayOf(Color.TRANSPARENT, if (isDarkMode) Color.parseColor("#5538BDF8") else Color.parseColor("#350EA5E9")),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(RectF(dp(8f), dp(4f), w - dp(8f), h), corner, corner, neonBottomPaint)

        // 1. Floating Frosted Liquid-Glass Pill Dock Shell
        shellPaint.shader = LinearGradient(
            0f, 0f, 0f, h - dp(2f),
            if (isDarkMode) intArrayOf(Color.parseColor("#D813223A"), Color.parseColor("#E80A1424"))
            else intArrayOf(Color.parseColor("#ECFFFFFF"), Color.parseColor("#E0EEF6FF")),
            null, Shader.TileMode.CLAMP
        )
        val shellRect = RectF(dp(2f), dp(1.5f), w - dp(2f), h - dp(3f))
        canvas.drawRoundRect(shellRect, corner, corner, shellPaint)

        shellBorderPaint.strokeWidth = dp(1.2f)
        shellBorderPaint.shader = LinearGradient(
            0f, 0f, 0f, h,
            if (isDarkMode) intArrayOf(Color.parseColor("#66FFFFFF"), Color.parseColor("#2238BDF8"))
            else intArrayOf(Color.parseColor("#EEFFFFFF"), Color.parseColor("#440284C7")),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(shellRect, corner, corner, shellBorderPaint)

        // 2. Raised 3D Glass Water-Drop Capsules behind EVERY icon
        for (i in tabViews.indices) {
            val tv = tabViews[i]
            if (tv.width <= 0) continue
            val cx = row.left + tv.left + tv.width / 2f
            val cy = (h - dp(2f)) / 2f
            val cw = tv.width * 0.84f
            val ch = h - dp(18f)
            val cr = ch / 2f
            val capRect = RectF(cx - cw / 2f, cy - ch / 2f, cx + cw / 2f, cy + ch / 2f)

            iconCapsulePaint.shader = LinearGradient(
                capRect.left, capRect.top, capRect.left, capRect.bottom,
                if (isDarkMode) intArrayOf(Color.parseColor("#24FFFFFF"), Color.parseColor("#0AFFFFFF"))
                else intArrayOf(Color.parseColor("#99FFFFFF"), Color.parseColor("#22BAE6FD")),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(capRect, cr, cr, iconCapsulePaint)

            iconCapsuleRim.strokeWidth = dp(0.8f)
            iconCapsuleRim.color = Color.parseColor(if (isDarkMode) "#2AFFFFFF" else "#77FFFFFF")
            canvas.drawRoundRect(capRect, cr, cr, iconCapsuleRim)
        }

        // 3. Crystal-Clear 3D Pure Water Droplet Lens on the EXACT selected tab!
        if (currentDropCenterX >= 0f && currentDropWidth > 0f) {
            val cx = currentDropCenterX
            val cy = (h - dp(2f)) / 2f
            val dropW = currentDropWidth * (0.96f + stretchFactor * 0.24f)
            val dropH = (h - dp(10f)) * (1.0f - stretchFactor * 0.08f)
            val dropCorner = dropH / 2f

            val dropRect = RectF(cx - dropW / 2f, cy - dropH / 2f, cx + dropW / 2f, cy + dropH / 2f)

            // 3A. Soft 3D elevation shadow beneath the water droplet
            dropShadowPaint.shader = RadialGradient(
                cx, cy + dp(4f), max(1f, dropW * 0.62f),
                intArrayOf(Color.parseColor(if (isDarkMode) "#66000000" else "#330F172A"), Color.TRANSPARENT),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(
                RectF(dropRect.left - dp(2f), dropRect.top + dp(2f), dropRect.right + dp(2f), dropRect.bottom + dp(5f)),
                dropCorner, dropCorner, dropShadowPaint
            )

            // 3B. Pure Crystal-Clear Water Body (ice-white + sky-glass refraction, ZERO green!)
            dropFillPaint.shader = LinearGradient(
                dropRect.left, dropRect.top, dropRect.left, dropRect.bottom,
                if (isDarkMode) intArrayOf(
                    Color.parseColor("#88FFFFFF"),
                    Color.parseColor("#33E0F2FE"),
                    Color.parseColor("#18BAE6FD"),
                    Color.parseColor("#4DFFFFFF")
                ) else intArrayOf(
                    Color.parseColor("#E6FFFFFF"),
                    Color.parseColor("#66E0F2FE"),
                    Color.parseColor("#33BAE6FD"),
                    Color.parseColor("#B3FFFFFF")
                ),
                floatArrayOf(0f, 0.35f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(dropRect, dropCorner, dropCorner, dropFillPaint)

            // 3C. Crisp 3D Glass Rim (bright white top + sky caustic bottom)
            dropRimPaint.strokeWidth = dp(1.5f)
            dropRimPaint.shader = LinearGradient(
                dropRect.left, dropRect.top, dropRect.left, dropRect.bottom,
                intArrayOf(
                    Color.parseColor("#F5FFFFFF"),
                    Color.parseColor("#55FFFFFF"),
                    Color.parseColor("#CCBAE6FD")
                ),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(dropRect, dropCorner, dropCorner, dropRimPaint)

            // 3D. Glossy Top-Left Specular Water Dome Reflection (gives the unmistakable 3D pure water drop look!)
            dropSpecPaint.shader = LinearGradient(
                cx - dropW * 0.32f, dropRect.top + dp(2f), cx - dropW * 0.32f, dropRect.top + dp(11f),
                intArrayOf(Color.argb(if (isDarkMode) 220 else 245, 255, 255, 255), Color.TRANSPARENT),
                null, Shader.TileMode.CLAMP
            )
            val glossRect = RectF(
                dropRect.left + dp(7f),
                dropRect.top + dp(2.5f),
                dropRect.right - dp(7f),
                dropRect.top + dp(12.5f)
            )
            canvas.drawRoundRect(glossRect, dp(6f), dp(6f), dropSpecPaint)

            // Tiny bright sparkle dot on top-left curve
            dropSpecPaint.shader = null
            dropSpecPaint.color = Color.argb(240, 255, 255, 255)
            canvas.drawCircle(dropRect.left + dp(11f), dropRect.top + dp(7f), dp(2.1f), dropSpecPaint)

            // 3E. Bottom Inner Caustic Light Bounce (water refraction at bottom edge)
            dropCausticPaint.strokeWidth = dp(1.8f)
            dropCausticPaint.color = Color.argb(if (isDarkMode) 175 else 210, 186, 230, 253)
            val causticY = dropRect.bottom - dp(3.5f)
            canvas.drawLine(cx - dropW * 0.24f, causticY, cx + dropW * 0.24f, causticY, dropCausticPaint)
        }

        super.onDraw(canvas)
    }
}
