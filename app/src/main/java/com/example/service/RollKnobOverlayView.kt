package com.example.service

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import com.example.data.KnobSettings
import com.example.data.ScrollDirection
import kotlin.math.min

/**
 * Minimal matte floating disc inspired by AssistiveTouch and precision Swiss dials.
 * Zero outer glow or gradients — just a clean solid disc, crisp hairline rim,
 * thin direction chevron, and a subtle perimeter arc while auto-scrolling.
 */
class KnobFloatingView(context: Context) : View(context) {

    private var settings: KnobSettings = KnobSettings()
    private var isScrolling: Boolean = false
    private var isDragging: Boolean = false
    private var isMenuOpen: Boolean = false
    private var arcAngleDeg: Float = 0f

    private val density = resources.displayMetrics.density
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val arcRect = RectF()
    private val chevronPath = Path()

    private val spinAnimator = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 1800L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            arcAngleDeg = it.animatedValue as Float
            invalidate()
        }
    }

    fun updateState(
        newSettings: KnobSettings,
        scrolling: Boolean,
        dragging: Boolean = isDragging,
        menuOpen: Boolean = isMenuOpen
    ) {
        settings = newSettings
        isScrolling = scrolling
        isDragging = dragging
        isMenuOpen = menuOpen

        alpha = if (scrolling || dragging || menuOpen) 0.96f else settings.idleOpacity

        if (scrolling) {
            if (!spinAnimator.isStarted) spinAnimator.start()
        } else {
            if (spinAnimator.isStarted) spinAnimator.cancel()
        }
        invalidate()
    }

    override fun onDetachedFromWindow() {
        spinAnimator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(cx, cy) - 3f * density
        if (radius <= 0f) return

        val fill = settings.colorArgb.toInt()
        val ink = if (isColorLight(fill)) Color.rgb(20, 20, 22) else Color.WHITE
        val subtleInk = Color.argb(
            if (isScrolling) 255 else 215,
            Color.red(ink),
            Color.green(ink),
            Color.blue(ink)
        )

        // Flat matte disc body
        bodyPaint.color = fill
        canvas.drawCircle(cx, cy, radius, bodyPaint)

        // Subtle crisp hairline border
        rimPaint.color = if (isColorLight(fill)) {
            Color.argb(46, 0, 0, 0)
        } else {
            Color.argb(if (isMenuOpen || isDragging) 140 else 58, 255, 255, 255)
        }
        rimPaint.strokeWidth = (if (isMenuOpen) 1.5f else 1f) * density
        canvas.drawCircle(cx, cy, radius, rimPaint)

        // Razor-thin sweeping arc only while scrolling
        if (isScrolling) {
            val inset = radius - 3.5f * density
            arcRect.set(cx - inset, cy - inset, cx + inset, cy + inset)
            arcPaint.color = subtleInk
            arcPaint.strokeWidth = 1.6f * density
            canvas.drawArc(arcRect, arcAngleDeg, 80f, false, arcPaint)
        }

        // Minimal center glyph
        glyphPaint.color = subtleInk
        glyphPaint.strokeWidth = 1.8f * density
        val g = radius * 0.25f

        if (settings.showSpeedBadge && !isScrolling) {
            // Ultra-clean centered speed character when badge toggle is on
            labelPaint.color = subtleInk
            labelPaint.textSize = radius * 0.62f
            val fm = labelPaint.fontMetrics
            val baseline = cy - (fm.ascent + fm.descent) / 2f
            canvas.drawText(settings.speedPreset.badge, cx, baseline, labelPaint)
        } else if (isScrolling) {
            // Minimal pause bars
            val halfH = g * 0.9f
            val dx = g * 0.55f
            canvas.drawLine(cx - dx, cy - halfH, cx - dx, cy + halfH, glyphPaint)
            canvas.drawLine(cx + dx, cy - halfH, cx + dx, cy + halfH, glyphPaint)
        } else {
            chevronPath.reset()
            if (settings.direction == ScrollDirection.DOWN) {
                chevronPath.moveTo(cx - g, cy - g * 0.35f)
                chevronPath.lineTo(cx, cy + g * 0.5f)
                chevronPath.lineTo(cx + g, cy - g * 0.35f)
            } else {
                chevronPath.moveTo(cx - g, cy + g * 0.35f)
                chevronPath.lineTo(cx, cy - g * 0.5f)
                chevronPath.lineTo(cx + g, cy + g * 0.35f)
            }
            canvas.drawPath(chevronPath, glyphPaint)
        }
    }

    private fun isColorLight(color: Int): Boolean {
        val lum = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255.0
        return lum > 0.62
    }
}

/**
 * Clean minimal floating capsule menu opened on double-tap.
 * Uses hairline vertical separators and crisp typography — no clunky nested bubbles.
 */
class KnobMenuView(
    context: Context,
    private val onScrollDown: () -> Unit,
    private val onScrollUp: () -> Unit,
    private val onCycleSpeed: () -> Unit,
    private val onOpenSettings: () -> Unit
) : LinearLayout(context) {

    private val density = resources.displayMetrics.density
    private val downBtn: TextView
    private val upBtn: TextView
    private val speedBtn: TextView
    private val settingsBtn: TextView

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        val padV = (6 * density).toInt()
        setPadding(0, padV, 0, padV)

        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 26 * density
            setColor(Color.argb(244, 24, 24, 27))
            setStroke((0.8f * density).toInt(), Color.argb(56, 255, 255, 255))
        }
        elevation = 8 * density

        downBtn = createActionButton("↓", "Scroll down", onScrollDown)
        upBtn = createActionButton("↑", "Scroll up", onScrollUp)
        speedBtn = createActionButton("2", "Cycle scroll speed", onCycleSpeed, isMono = true)
        settingsBtn = createActionButton("•••", "Open settings", onOpenSettings)

        addView(downBtn)
        addView(createDivider())
        addView(upBtn)
        addView(createDivider())
        addView(speedBtn)
        addView(createDivider())
        addView(settingsBtn)
    }

    private fun createDivider(): View {
        return View(context).apply {
            layoutParams = LayoutParams(
                (20 * density).toInt(),
                (0.75f * density).toInt().coerceAtLeast(1)
            )
            setBackgroundColor(Color.argb(46, 255, 255, 255))
        }
    }

    private fun createActionButton(
        symbol: String,
        desc: String,
        action: () -> Unit,
        isMono: Boolean = false
    ): TextView {
        val sizePx = (48 * density).toInt()
        return TextView(context).apply {
            text = symbol
            contentDescription = desc
            gravity = Gravity.CENTER
            textSize = if (isMono) 15f else 17f
            typeface = if (isMono) {
                Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            } else {
                Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }
            layoutParams = LayoutParams(sizePx, sizePx)
            setOnClickListener { action() }
        }
    }

    fun updateState(settings: KnobSettings, isScrolling: Boolean) {
        val darkMenu = settings.darkTheme
        val bgColor = if (darkMenu) Color.argb(244, 24, 24, 27) else Color.argb(248, 255, 255, 255)
        val strokeColor = if (darkMenu) Color.argb(56, 255, 255, 255) else Color.argb(36, 0, 0, 0)
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 26 * density
            setColor(bgColor)
            setStroke((0.8f * density).toInt().coerceAtLeast(1), strokeColor)
        }

        val activeInk = if (darkMenu) Color.WHITE else Color.rgb(17, 17, 19)
        val mutedInk = if (darkMenu) Color.argb(115, 255, 255, 255) else Color.argb(105, 17, 17, 19)
        val dividerColor = if (darkMenu) Color.argb(46, 255, 255, 255) else Color.argb(26, 0, 0, 0)

        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child !is TextView) {
                child.setBackgroundColor(dividerColor)
            }
        }

        val accent = settings.colorArgb.toInt()
        val usableAccent = if (isColorCloseToBg(accent, bgColor)) activeInk else accent

        downBtn.setTextColor(if (settings.direction == ScrollDirection.DOWN) usableAccent else mutedInk)
        upBtn.setTextColor(if (settings.direction == ScrollDirection.UP) usableAccent else mutedInk)
        speedBtn.text = settings.speedPreset.badge
        speedBtn.setTextColor(activeInk)
        settingsBtn.setTextColor(if (isScrolling) activeInk else mutedInk)
    }

    private fun isColorCloseToBg(c1: Int, c2: Int): Boolean {
        val dr = kotlin.math.abs(Color.red(c1) - Color.red(c2))
        val dg = kotlin.math.abs(Color.green(c1) - Color.green(c2))
        val db = kotlin.math.abs(Color.blue(c1) - Color.blue(c2))
        return (dr + dg + db) < 110
    }
}

/**
 * Minimal bottom-center circular close target shown while dragging the floating knob.
 * Highlights gently when the knob hovers inside the dismiss threshold.
 */
class KnobDismissTargetView(context: Context) : View(context) {

    private val density = resources.displayMetrics.density
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val xPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private var hovered: Boolean = false
    private var darkMode: Boolean = false

    fun updateState(isHovered: Boolean, isDarkMode: Boolean) {
        if (hovered == isHovered && darkMode == isDarkMode) return
        hovered = isHovered
        darkMode = isDarkMode
        animate()
            .scaleX(if (isHovered) 1.18f else 1f)
            .scaleY(if (isHovered) 1.18f else 1f)
            .setDuration(130L)
            .start()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(cx, cy) - 6f * density
        if (radius <= 0f) return

        if (hovered) {
            bgPaint.color = Color.rgb(220, 38, 38)
            rimPaint.color = Color.argb(60, 255, 255, 255)
            xPaint.color = Color.WHITE
        } else if (darkMode) {
            bgPaint.color = Color.argb(235, 32, 32, 36)
            rimPaint.color = Color.argb(90, 255, 255, 255)
            xPaint.color = Color.rgb(244, 244, 245)
        } else {
            bgPaint.color = Color.argb(240, 255, 255, 255)
            rimPaint.color = Color.argb(46, 0, 0, 0)
            xPaint.color = Color.rgb(24, 24, 27)
        }

        canvas.drawCircle(cx, cy, radius, bgPaint)
        rimPaint.strokeWidth = 1f * density
        canvas.drawCircle(cx, cy, radius, rimPaint)

        val d = radius * 0.30f
        xPaint.strokeWidth = 2f * density
        canvas.drawLine(cx - d, cy - d, cx + d, cy + d, xPaint)
        canvas.drawLine(cx + d, cy - d, cx - d, cy + d, xPaint)
    }
}
