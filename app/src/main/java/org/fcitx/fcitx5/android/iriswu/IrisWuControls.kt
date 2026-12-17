/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2026 SiqYin
 */
package org.fcitx.fcitx5.android.iriswu

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import splitties.dimensions.dp
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

private fun lerpArgb(startColor: Int, endColor: Int, fraction: Float): Int {
    val f = fraction.coerceIn(0f, 1f)
    val sa = Color.alpha(startColor)
    val sr = Color.red(startColor)
    val sg = Color.green(startColor)
    val sb = Color.blue(startColor)
    val ea = Color.alpha(endColor)
    val er = Color.red(endColor)
    val eg = Color.green(endColor)
    val eb = Color.blue(endColor)
    return Color.argb(
        (sa + (ea - sa) * f).roundToInt(),
        (sr + (er - sr) * f).roundToInt(),
        (sg + (eg - sg) * f).roundToInt(),
        (sb + (eb - sb) * f).roundToInt()
    )
}

/**
 * 气泡状二选一分段开关。
 * 点击左/右侧或横向拖动时，内部气泡滑块平滑动画过渡到目标选项。
 */
class PillSegmentedToggle(context: Context) : View(context) {

    private var leftLabel: String = ""
    private var rightLabel: String = ""
    private var selectedIdx: Int = 0
    private var thumbFraction: Float = 0f

    private var pillColor: Int = Color.parseColor("#1A5276")
    private var activeTextColor: Int = Color.WHITE
    private var inactiveTextColor: Int = Color.parseColor("#5B7F9E")
    private var trackBgColor: Int = Color.argb(28, 41, 128, 185)
    private var trackStrokeColor: Int = Color.argb(55, 91, 127, 158)
    private var onSelectedListener: ((Int) -> Unit)? = null

    private var animator: ValueAnimator? = null
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var downX = 0f
    private var downY = 0f
    private var startFraction = 0f
    private var isDragging = false
    private var isVerticalScroll = false

    private val rect = RectF()
    private val pillRect = RectF()
    private val shadowRect = RectF()

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dp(1).toFloat()
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = context.dp(14).toFloat()
    }

    val selectedIndex: Int
        get() = selectedIdx

    fun configure(
        leftText: String,
        rightText: String,
        initialIndex: Int,
        pillColor: Int,
        activeTextColor: Int,
        inactiveTextColor: Int,
        trackBgColor: Int,
        trackStrokeColor: Int,
        onSelected: (Int) -> Unit
    ) {
        this.leftLabel = leftText
        this.rightLabel = rightText
        this.pillColor = pillColor
        this.activeTextColor = activeTextColor
        this.inactiveTextColor = inactiveTextColor
        this.trackBgColor = trackBgColor
        this.trackStrokeColor = trackStrokeColor
        this.onSelectedListener = onSelected
        setSelectedIndex(initialIndex, animate = false, notify = false)
    }

    fun setSelectedIndex(index: Int, animate: Boolean = true, notify: Boolean = false) {
        val target = index.coerceIn(0, 1)
        val changed = target != selectedIdx
        selectedIdx = target
        val targetFraction = target.toFloat()
        animator?.cancel()
        if (!animate || width == 0) {
            thumbFraction = targetFraction
            invalidate()
        } else {
            val from = thumbFraction
            animator = ValueAnimator.ofFloat(from, targetFraction).apply {
                duration = 240L
                interpolator = FastOutSlowInInterpolator()
                addUpdateListener {
                    thumbFraction = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }
        if (notify && changed) {
            onSelectedListener?.invoke(target)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredW = suggestedMinimumWidth + paddingLeft + paddingRight
        val desiredH = dp(46) + paddingTop + paddingBottom
        setMeasuredDimension(
            resolveSize(desiredW, widthMeasureSpec),
            resolveSize(desiredH, heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val outerRadius = h / 2f
        val halfStroke = strokePaint.strokeWidth / 2f
        rect.set(halfStroke, halfStroke, w - halfStroke, h - halfStroke)
        trackPaint.color = trackBgColor
        canvas.drawRoundRect(rect, outerRadius, outerRadius, trackPaint)
        strokePaint.color = trackStrokeColor
        canvas.drawRoundRect(rect, outerRadius, outerRadius, strokePaint)

        val inset = dp(3.5f).toFloat()
        val innerW = (w - 2f * inset).coerceAtLeast(1f)
        val pillW = innerW / 2f
        val pillH = (h - 2f * inset).coerceAtLeast(1f)
        val pillRadius = pillH / 2f
        val pillLeft = inset + thumbFraction.coerceIn(0f, 1f) * pillW

        shadowPaint.color = Color.argb(30, 15, 35, 55)
        shadowRect.set(pillLeft, inset + dp(1.5f), pillLeft + pillW, inset + pillH + dp(1.5f))
        canvas.drawRoundRect(shadowRect, pillRadius, pillRadius, shadowPaint)

        pillPaint.color = pillColor
        pillRect.set(pillLeft, inset, pillLeft + pillW, inset + pillH)
        canvas.drawRoundRect(pillRect, pillRadius, pillRadius, pillPaint)

        val leftCenterX = inset + pillW * 0.5f
        val rightCenterX = inset + pillW * 1.5f
        val baseTextSize = dp(14).toFloat()
        val maxTextW = (pillW - dp(14)).coerceAtLeast(1f)
        val minTextSize = dp(10.5f).toFloat()

        fun drawFittedLabel(text: String, cx: Float, activeWeight: Float) {
            textPaint.color = lerpArgb(inactiveTextColor, activeTextColor, activeWeight)
            textPaint.typeface = if (activeWeight >= 0.5f) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            var size = baseTextSize
            textPaint.textSize = size
            val measured = textPaint.measureText(text)
            if (measured > maxTextW) {
                size = (size * (maxTextW / measured)).coerceAtLeast(minTextSize)
                textPaint.textSize = size
            }
            val fm = textPaint.fontMetrics
            val baselineY = h / 2f - (fm.ascent + fm.descent) / 2f
            canvas.drawText(text, cx, baselineY, textPaint)
        }

        val rightActive = thumbFraction.coerceIn(0f, 1f)
        val leftActive = 1f - rightActive
        drawFittedLabel(leftLabel, leftCenterX, leftActive)
        drawFittedLabel(rightLabel, rightCenterX, rightActive)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val halfSpan = ((width - 2f * dp(3.5f)) / 2f).coerceAtLeast(1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                animator?.cancel()
                downX = event.x
                downY = event.y
                startFraction = thumbFraction
                isDragging = false
                isVerticalScroll = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (isVerticalScroll) return false
                val dx = event.x - downX
                val absDx = abs(dx)
                val absDy = abs(event.y - downY)
                if (!isDragging) {
                    if (absDy > touchSlop && absDy > absDx) {
                        isVerticalScroll = true
                        parent?.requestDisallowInterceptTouchEvent(false)
                        return false
                    }
                    if (absDx > touchSlop && absDx >= absDy) {
                        isDragging = true
                        parent?.requestDisallowInterceptTouchEvent(true)
                    }
                }
                if (isDragging) {
                    thumbFraction = (startFraction + dx / halfSpan).coerceIn(0f, 1f)
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                val wasDragging = isDragging
                val wasVerticalScroll = isVerticalScroll
                isDragging = false
                isVerticalScroll = false
                if (wasVerticalScroll) {
                    setSelectedIndex(selectedIdx, animate = true, notify = false)
                    return false
                }
                val isTap = !wasDragging && abs(event.x - downX) <= touchSlop && abs(event.y - downY) <= touchSlop
                if (!wasDragging && !isTap) {
                    setSelectedIndex(selectedIdx, animate = true, notify = false)
                    return true
                }
                val target = if (wasDragging) {
                    if (thumbFraction >= 0.5f) 1 else 0
                } else {
                    if (event.x < width / 2f) 0 else 1
                }
                val changed = target != selectedIdx
                setSelectedIndex(target, animate = true, notify = true)
                if (changed) {
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                setSelectedIndex(selectedIdx, animate = true, notify = false)
                isDragging = false
                isVerticalScroll = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }
}

/**
 * 连续无极滑轨（后台等分 N 段、界面不绘制分段刻度线）。
 * 用户拖动时滑块随手指自由无极滑动并实时切换对应分段；
 * 点击滑轨或外部选项标签时，滑块平滑动画过渡到目标段中心。
 */
class ContinuousSegmentSlider(context: Context) : View(context) {

    private var segmentCount: Int = 2
    private var currentIndex: Int = 0
    private var fraction: Float = 0.25f

    private var activeColor: Int = Color.parseColor("#2980B9")
    private var inactiveColor: Int = Color.argb(65, 91, 127, 158)
    private var thumbBorderColor: Int = Color.WHITE
    private var onSegmentChanged: ((Int) -> Unit)? = null

    private var animator: ValueAnimator? = null
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var downX = 0f
    private var downY = 0f
    private var isDragging = false
    private var isVerticalScroll = false
    private var isPressedState = false

    private val trackRect = RectF()
    private val activeRect = RectF()
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    val selectedIndex: Int
        get() = currentIndex

    fun configure(
        segmentCount: Int,
        initialIndex: Int,
        activeColor: Int,
        inactiveColor: Int,
        thumbBorderColor: Int,
        onSegmentChanged: (Int) -> Unit
    ) {
        this.segmentCount = segmentCount.coerceAtLeast(2)
        this.activeColor = activeColor
        this.inactiveColor = inactiveColor
        this.thumbBorderColor = thumbBorderColor
        this.onSegmentChanged = onSegmentChanged
        setSelectedIndex(initialIndex, animate = false, notify = false)
    }

    private fun centerOf(index: Int): Float =
        ((index.coerceIn(0, segmentCount - 1) + 0.5f) / segmentCount.toFloat()).coerceIn(0f, 1f)

    private fun segmentFor(f: Float): Int =
        floor(f.coerceIn(0f, 1f) * segmentCount).toInt().coerceIn(0, segmentCount - 1)

    fun setSelectedIndex(index: Int, animate: Boolean = true, notify: Boolean = false) {
        val targetIdx = index.coerceIn(0, segmentCount - 1)
        val changed = targetIdx != currentIndex
        currentIndex = targetIdx
        val targetFraction = centerOf(targetIdx)
        animator?.cancel()
        if (!animate || width == 0) {
            fraction = targetFraction
            invalidate()
        } else {
            val from = fraction
            animator = ValueAnimator.ofFloat(from, targetFraction).apply {
                duration = 250L
                interpolator = FastOutSlowInInterpolator()
                addUpdateListener {
                    fraction = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }
        if (notify && changed) {
            onSegmentChanged?.invoke(targetIdx)
        }
    }

    private fun trackLeft(): Float = dp(14).toFloat()
    private fun trackRight(): Float = (width - dp(14)).toFloat().coerceAtLeast(trackLeft() + 1f)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredW = suggestedMinimumWidth + paddingLeft + paddingRight
        val desiredH = dp(40) + paddingTop + paddingBottom
        setMeasuredDimension(
            resolveSize(desiredW, widthMeasureSpec),
            resolveSize(desiredH, heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val left = trackLeft()
        val right = trackRight()
        val cy = h / 2f
        val trackHalfH = dp(3).toFloat()
        val trackRadius = trackHalfH

        trackRect.set(left, cy - trackHalfH, right, cy + trackHalfH)
        trackPaint.color = inactiveColor
        canvas.drawRoundRect(trackRect, trackRadius, trackRadius, trackPaint)

        val thumbX = left + fraction.coerceIn(0f, 1f) * (right - left)
        activeRect.set(left, cy - trackHalfH, thumbX.coerceAtLeast(left), cy + trackHalfH)
        trackPaint.color = activeColor
        canvas.drawRoundRect(activeRect, trackRadius, trackRadius, trackPaint)

        if (isPressedState) {
            haloPaint.color = Color.argb(42, Color.red(activeColor), Color.green(activeColor), Color.blue(activeColor))
            canvas.drawCircle(thumbX, cy, dp(19).toFloat(), haloPaint)
        }

        val outerR = dp(if (isPressedState) 11.5f else 10f).toFloat()
        val innerR = dp(if (isPressedState) 9.5f else 8f).toFloat()

        shadowPaint.color = Color.argb(38, 15, 35, 55)
        canvas.drawCircle(thumbX, cy + dp(1.5f), outerR, shadowPaint)

        borderPaint.color = thumbBorderColor
        canvas.drawCircle(thumbX, cy, outerR, borderPaint)

        thumbPaint.color = activeColor
        canvas.drawCircle(thumbX, cy, innerR, thumbPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val left = trackLeft()
        val span = (trackRight() - left).coerceAtLeast(1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                animator?.cancel()
                downX = event.x
                downY = event.y
                isDragging = false
                isVerticalScroll = false
                isPressedState = true
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (isVerticalScroll) return false
                val absDx = abs(event.x - downX)
                val absDy = abs(event.y - downY)
                if (!isDragging) {
                    if (absDy > touchSlop && absDy > absDx) {
                        isVerticalScroll = true
                        isPressedState = false
                        parent?.requestDisallowInterceptTouchEvent(false)
                        invalidate()
                        return false
                    }
                    if (absDx > touchSlop && absDx >= absDy) {
                        isDragging = true
                        parent?.requestDisallowInterceptTouchEvent(true)
                    }
                }
                if (isDragging) {
                    fraction = ((event.x - left) / span).coerceIn(0f, 1f)
                    val seg = segmentFor(fraction)
                    if (seg != currentIndex) {
                        currentIndex = seg
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onSegmentChanged?.invoke(seg)
                    }
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                isPressedState = false
                val wasDragging = isDragging
                val wasVerticalScroll = isVerticalScroll
                isDragging = false
                isVerticalScroll = false
                if (wasVerticalScroll) {
                    invalidate()
                    return false
                }
                if (!wasDragging) {
                    val isTap = abs(event.x - downX) <= touchSlop && abs(event.y - downY) <= touchSlop
                    if (!isTap) {
                        invalidate()
                        return true
                    }
                    val tapFraction = ((event.x - left) / span).coerceIn(0f, 1f)
                    val seg = segmentFor(tapFraction)
                    val changed = seg != currentIndex
                    setSelectedIndex(seg, animate = true, notify = true)
                    if (changed) {
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                } else {
                    invalidate()
                }
                performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                isPressedState = false
                isDragging = false
                isVerticalScroll = false
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }
}
