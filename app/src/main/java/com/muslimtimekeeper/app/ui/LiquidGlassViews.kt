package com.muslimtimekeeper.app.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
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
 * Full-screen non-intercepting Crystal-Clear 3D Water-Droplet Ripple Overlay.
 */
class WaterRippleOverlay(context: Context) : View(context) {

    private data class Droplet(val x: Float, val y: Float, var progress: Float = 0f, val maxRadius: Float)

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

            ringPaint.color = Color.argb((fade * 215).toInt(), 255, 255, 255)
            ringPaint.strokeWidth = (2.4f * fade + 0.7f) * density
            canvas.drawCircle(d.x, d.y, r, ringPaint)

            if (p > 0.14f) {
                ringPaint.color = Color.argb((fade * 120).toInt(), 186, 230, 253)
                ringPaint.strokeWidth = (1.3f * fade) * density
                canvas.drawCircle(d.x, d.y, r * 0.62f, ringPaint)
            }

            specPaint.color = Color.argb((fade * 235).toInt(), 255, 255, 255)
            specPaint.strokeWidth = (2.2f * fade) * density
            val arcRect = RectF(d.x - r * 0.76f, d.y - r * 0.76f, d.x + r * 0.76f, d.y + r * 0.76f)
            canvas.drawArc(arcRect, 205f, 52f, false, specPaint)
        }
    }
}

/**
 * Floating iOS 26 Liquid Glass Bottom Dock with:
 * 1. Exact RTL/LTR pixel alignment from real laid-out tabView bounds
 * 2. Magnifying Water-Droplet Lens that SWELLS UP on touch/drag and magnifies the icon underneath
 * 3. Live Gyroscope / Gravity Tilt Physics: tilting the phone shifts the water droplet smoothly downward/sideways and springs back when upright!
 */
class LiquidGlassNavBar(
    context: Context,
    private val isDarkMode: Boolean,
    private val isRtl: Boolean,
    labels: List<String>,
    private val onTabSelected: (Int) -> Unit
) : FrameLayout(context), SensorEventListener {

    private val density = context.resources.displayMetrics.density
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
    private var currentDropCenterX = -1f
    private var currentDropWidth = 0f
    private var stretchFactor = 0f
    private var magnifyFactor = 0f   // 0f at rest, 1f when finger presses/glides (swells lens!)
    private var slideAnimator: ValueAnimator? = null
    private var magAnimator: ValueAnimator? = null

    // Gyroscope / Gravity tilt offset (smoothed water inertia!)
    private var sensorManager: SensorManager? = null
    private var tiltOffsetX = 0f
    private var tiltOffsetY = 0f

    private val shellPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shellBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val neonBottomPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconCapsulePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconCapsuleRim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dropShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dropFillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dropRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dropEdgeRefractPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dropSpecPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dropCausticPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }

    init {
        setWillNotDraw(false)
        clipToPadding = false
        clipChildren = false
        val padH = dp(6f).toInt()
        val padV = dp(7f).toInt()
        setPadding(padH, padV, padH, padV)

        tabViews = labels.mapIndexed { idx, txt ->
            TextView(context).apply {
                text = txt
                gravity = Gravity.CENTER
                textSize = 9.8f
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(1f).toInt(), dp(8f).toInt(), dp(1f).toInt(), dp(8f).toInt())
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

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        try {
            sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            if (sensor != null) {
                sensorManager?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
            }
        } catch (_: Exception) { }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        try {
            sensorManager?.unregisterListener(this)
        } catch (_: Exception) { }
    }

    override fun onSensorChanged(event: SensorEvent) {
        // gx: tilt left/right (-9.8..+9.8), gy: upright ~+9.8, flat ~0, tilted upside-down < 0
        val gx = event.values[0]
        val gy = event.values[1]
        val gz = event.values[2]
        // Map gentle tilt to physical droplet drift (clamped cleanly so it stays graceful)
        val targetX = (-gx / 9.8f).coerceIn(-1f, 1f) * dp(11f)
        // When user tilts phone forward/downward, droplet glides slightly downward and returns when upright
        val tiltDown = ((9.8f - gy) / 9.8f).coerceIn(-0.4f, 1.0f) * dp(9f) + (gz / 9.8f).coerceIn(-0.5f, 0.5f) * dp(4f)
        val targetY = tiltDown.coerceIn(-dp(5f), dp(10f))

        // Smooth liquid low-pass filter
        tiltOffsetX += (targetX - tiltOffsetX) * 0.14f
        tiltOffsetY += (targetY - tiltOffsetY) * 0.14f
        if (abs(targetX - tiltOffsetX) > 0.15f || abs(targetY - tiltOffsetY) > 0.15f) {
            invalidate()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun centerForTab(index: Int): Float {
        val tv = tabViews.getOrNull(index) ?: return width / 2f
        if (tv.width > 0) return row.left + tv.left + tv.width / 2f
        val count = max(1, tabViews.size)
        return paddingLeft + (index + 0.5f) * ((width - paddingLeft - paddingRight).toFloat() / count)
    }

    private fun widthForTab(index: Int): Float {
        val tv = tabViews.getOrNull(index)
        if (tv != null && tv.width > 0) return tv.width.toFloat()
        return (width - paddingLeft - paddingRight).toFloat() / max(1, tabViews.size)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (width > 0 && slideAnimator?.isRunning != true) {
            currentDropCenterX = centerForTab(selectedIndex)
            currentDropWidth = widthForTab(selectedIndex)
        }
    }

    private fun animateMagnify(target: Float) {
        magAnimator?.cancel()
        magAnimator = ValueAnimator.ofFloat(magnifyFactor, target).apply {
            duration = if (target > 0.5f) 180L else 280L
            interpolator = OvershootInterpolator(1.4f)
            addUpdateListener {
                magnifyFactor = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    fun selectTab(index: Int, animate: Boolean = true) {
        val target = index.coerceIn(0, max(0, tabViews.size - 1))
        val prev = selectedIndex
        selectedIndex = target
        updateTabTextColors()

        // Magnifying water lens pop on the active icon!
        tabViews.forEachIndexed { i, tv ->
            tv.animate().cancel()
            if (i == target) {
                tv.animate().scaleX(1.16f).scaleY(1.16f).setDuration(240L).setInterpolator(OvershootInterpolator(2.2f)).start()
            } else {
                tv.animate().scaleX(1.0f).scaleY(1.0f).setDuration(160L).start()
            }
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
            duration = 420L
            interpolator = OvershootInterpolator(1.18f)
            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                currentDropCenterX = startX + (targetX - startX) * t
                currentDropWidth = targetW
                val rawT = anim.animatedFraction
                val arc = sin(rawT * Math.PI).toFloat().coerceIn(0f, 1f)
                stretchFactor = arc * min(1.0f, distSlots * 0.44f)
                magnifyFactor = max(magnifyFactor, arc * 0.85f)
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    animateMagnify(0f)
                }
            })
            start()
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            animateMagnify(1.0f)
        } else if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
            animateMagnify(0.0f)
        }
        return super.onInterceptTouchEvent(ev)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> animateMagnify(1.0f)
            MotionEvent.ACTION_MOVE -> {
                if (width > 0) {
                    val touchX = event.x
                    currentDropCenterX = touchX.coerceIn(paddingLeft + dp(24f), width - paddingRight - dp(24f))
                    invalidate()
                    for (i in tabViews.indices) {
                        val tv = tabViews[i]
                        if (touchX >= row.left + tv.left && touchX <= row.left + tv.right && i != selectedIndex) {
                            selectTab(i, animate = true)
                            onTabSelected(i)
                            break
                        }
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                animateMagnify(0.0f)
                currentDropCenterX = centerForTab(selectedIndex)
                invalidate()
            }
        }
        return super.onTouchEvent(event)
    }

    private fun updateTabTextColors() {
        val activeColor = if (isDarkMode) Color.parseColor("#FFFFFF") else Color.parseColor("#0284C7")
        val inactiveColor = if (isDarkMode) Color.parseColor("#CBD5E1") else Color.parseColor("#475569")
        tabViews.forEachIndexed { i, tv ->
            tv.setTextColor(if (i == selectedIndex) activeColor else inactiveColor)
            tv.setShadowLayer(
                if (i == selectedIndex) dp(4f) else 0f,
                0f, dp(1f),
                if (isDarkMode) Color.parseColor("#8838BDF8") else Color.parseColor("#66FFFFFF")
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val corner = h / 2f

        // 0. Subtle bottom neon under-glow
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

        // 2. Subtle 3D Glass Capsules behind all icons
        for (i in tabViews.indices) {
            val tv = tabViews[i]
            if (tv.width <= 0) continue
            val cx = row.left + tv.left + tv.width / 2f
            val cy = (h - dp(2f)) / 2f
            val cw = tv.width * 0.84f
            val ch = h - dp(18f)
            val capRect = RectF(cx - cw / 2f, cy - ch / 2f, cx + cw / 2f, cy + ch / 2f)
            iconCapsulePaint.shader = LinearGradient(
                capRect.left, capRect.top, capRect.left, capRect.bottom,
                if (isDarkMode) intArrayOf(Color.parseColor("#22FFFFFF"), Color.parseColor("#08FFFFFF"))
                else intArrayOf(Color.parseColor("#99FFFFFF"), Color.parseColor("#22BAE6FD")),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(capRect, ch / 2f, ch / 2f, iconCapsulePaint)
            iconCapsuleRim.strokeWidth = dp(0.8f)
            iconCapsuleRim.color = Color.parseColor(if (isDarkMode) "#26FFFFFF" else "#77FFFFFF")
            canvas.drawRoundRect(capRect, ch / 2f, ch / 2f, iconCapsuleRim)
        }

        // 3. iOS 26 Magnifying 3D Pure Water Droplet Lens (with Gyroscope Gravity Drift!)
        if (currentDropCenterX >= 0f && currentDropWidth > 0f) {
            val cx = (currentDropCenterX + tiltOffsetX).coerceIn(dp(20f), w - dp(20f))
            val cy = (h - dp(2f)) / 2f + tiltOffsetY

            // Swells up dynamically on press/glide like a real magnifying water bubble!
            val swell = 1.0f + magnifyFactor * 0.24f
            val dropW = currentDropWidth * (0.98f + stretchFactor * 0.26f) * swell
            val dropH = (h - dp(8f)) * (1.0f - stretchFactor * 0.06f) * swell
            val dropCorner = dropH / 2f

            val dropRect = RectF(cx - dropW / 2f, cy - dropH / 2f, cx + dropW / 2f, cy + dropH / 2f)

            // 3A. Soft 3D elevation shadow underneath
            dropShadowPaint.shader = RadialGradient(
                cx, cy + dp(5f), max(1f, dropW * 0.65f),
                intArrayOf(Color.parseColor(if (isDarkMode) "#6E000000" else "#380F172A"), Color.TRANSPARENT),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(
                RectF(dropRect.left - dp(2f), dropRect.top + dp(3f), dropRect.right + dp(2f), dropRect.bottom + dp(6f)),
                dropCorner, dropCorner, dropShadowPaint
            )

            // 3B. Pure Crystal-Clear Magnifying Water Body (transparent center + glossy curved edges)
            dropFillPaint.shader = RadialGradient(
                cx, cy - dropH * 0.12f, max(1f, dropW * 0.58f),
                if (isDarkMode) intArrayOf(
                    Color.parseColor("#18FFFFFF"),
                    Color.parseColor("#38E0F2FE"),
                    Color.parseColor("#78FFFFFF")
                ) else intArrayOf(
                    Color.parseColor("#24FFFFFF"),
                    Color.parseColor("#55E0F2FE"),
                    Color.parseColor("#CCFFFFFF")
                ),
                floatArrayOf(0f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(dropRect, dropCorner, dropCorner, dropFillPaint)

            // 3C. Curved Side Edge Refraction Chromatic Rim (signature iOS 26 curved-glass edge!)
            dropEdgeRefractPaint.strokeWidth = dp(2.4f)
            dropEdgeRefractPaint.shader = LinearGradient(
                dropRect.left, cy, dropRect.right, cy,
                intArrayOf(
                    Color.parseColor("#CC38BDF8"),
                    Color.parseColor("#44FFFFFF"),
                    Color.parseColor("#CC7DD3FC")
                ),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(dropRect, dropCorner, dropCorner, dropEdgeRefractPaint)

            // 3D. Crisp White Specular Outer Rim
            dropRimPaint.strokeWidth = dp(1.3f)
            dropRimPaint.shader = LinearGradient(
                dropRect.left, dropRect.top, dropRect.left, dropRect.bottom,
                intArrayOf(Color.parseColor("#F8FFFFFF"), Color.parseColor("#55FFFFFF"), Color.parseColor("#DDFFFFFF")),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(dropRect, dropCorner, dropCorner, dropRimPaint)

            // 3E. Top Glossy Water Dome Shine + Sparkle
            dropSpecPaint.shader = LinearGradient(
                cx, dropRect.top + dp(2f), cx, dropRect.top + dp(12f),
                intArrayOf(Color.argb(if (isDarkMode) 225 else 245, 255, 255, 255), Color.TRANSPARENT),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(
                RectF(dropRect.left + dp(8f), dropRect.top + dp(2.5f), dropRect.right - dp(8f), dropRect.top + dp(12f)),
                dp(6f), dp(6f), dropSpecPaint
            )
            dropSpecPaint.shader = null
            dropSpecPaint.color = Color.argb(245, 255, 255, 255)
            canvas.drawCircle(dropRect.left + dp(11f), dropRect.top + dp(7f), dp(2.2f), dropSpecPaint)

            // 3F. Bottom Caustic Light Bounce
            dropCausticPaint.strokeWidth = dp(1.9f)
            dropCausticPaint.color = Color.argb(if (isDarkMode) 185 else 220, 186, 230, 253)
            canvas.drawLine(cx - dropW * 0.25f, dropRect.bottom - dp(3.5f), cx + dropW * 0.25f, dropRect.bottom - dp(3.5f), dropCausticPaint)
        }

        super.onDraw(canvas)
    }
}
