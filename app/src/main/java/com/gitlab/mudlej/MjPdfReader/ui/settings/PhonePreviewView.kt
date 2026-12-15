// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.settings

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import android.provider.Settings
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import com.gitlab.mudlej.MjPdfReader.R
import com.google.android.material.color.MaterialColors
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min

abstract class PhonePreviewView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    val isAnimating: Boolean get() = animator.isStarted

    protected abstract val cycleLength: Float
    protected abstract val cycleMillis: Long
    protected abstract val stillProgress: Float

    private var progress = 0f

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        interpolator = LinearInterpolator()
        repeatCount = ValueAnimator.INFINITE
        addUpdateListener {
            progress = it.animatedValue as Float
            invalidate()
        }
    }

    protected val bodyPaint = fill(com.google.android.material.R.attr.colorSurfaceContainerHighest)
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = resources.getDimension(R.dimen.reading_mode_preview_frame_stroke)
        color = MaterialColors.getColor(this@PhonePreviewView, com.google.android.material.R.attr.colorOutline)
    }
    private val screenPaint = fill(com.google.android.material.R.attr.colorPrimaryContainer)
    private val pagePaint = fill(com.google.android.material.R.attr.colorSurface)
    protected val titlePaint = fill(androidx.appcompat.R.attr.colorPrimary)
    protected val linePaint = fill(com.google.android.material.R.attr.colorOutline)
    private val figurePaint = fill(com.google.android.material.R.attr.colorTertiaryContainer)

    private val phone = RectF()
    private val screen = RectF()
    protected val content = RectF()
    protected val page = RectF()
    protected val shape = RectF()
    private val screenClip = Path()

    private fun fill(attr: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MaterialColors.getColor(this@PhonePreviewView, attr)
    }

    protected abstract fun drawScreen(canvas: Canvas, progress: Float, moving: Boolean)

    protected open fun drawBehindPhone(canvas: Canvas, phone: RectF, progress: Float, moving: Boolean) = Unit

    protected fun restart() {
        animator.setFloatValues(0f, cycleLength)
        animator.duration = cycleMillis
        progress = stillProgress
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateAnimation()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        updateAnimation()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateAnimation()
    }

    private fun updateAnimation() {
        val shouldRun = isAttachedToWindow && windowVisibility == VISIBLE && isShown && animatorsEnabled()
        if (shouldRun && !animator.isStarted) {
            animator.start()
        } else if (!shouldRun && animator.isStarted) {
            animator.cancel()
            progress = stillProgress
            invalidate()
        }
    }

    private fun animatorsEnabled(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return ValueAnimator.areAnimatorsEnabled()
        }
        return Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val availableWidth = (width - paddingLeft - paddingRight).toFloat()
        val availableHeight = (height - paddingTop - paddingBottom).toFloat()
        if (availableWidth <= 0f || availableHeight <= 0f) return

        val phoneHeight = min(availableHeight, availableWidth / PHONE_ASPECT)
        val phoneWidth = phoneHeight * PHONE_ASPECT
        val left = paddingLeft + (availableWidth - phoneWidth) / 2
        val top = paddingTop + (availableHeight - phoneHeight) / 2
        phone.set(left, top, left + phoneWidth, top + phoneHeight)
        val corner = phoneWidth * PHONE_CORNER
        val bezel = phoneWidth * PHONE_BEZEL
        screen.set(phone.left + bezel, phone.top + bezel * 2, phone.right - bezel, phone.bottom - bezel * 2)
        val screenCorner = corner - bezel
        val moving = animator.isStarted

        val save = canvas.save()
        if (layoutDirection == LAYOUT_DIRECTION_RTL) {
            canvas.scale(-1f, 1f, phone.centerX(), phone.centerY())
        }
        drawBehindPhone(canvas, phone, progress, moving)
        canvas.drawRoundRect(phone, corner, corner, bodyPaint)
        canvas.drawRoundRect(screen, screenCorner, screenCorner, screenPaint)

        val inset = screen.width() * CONTENT_PADDING
        content.set(screen.left + inset, screen.top + inset, screen.right - inset, screen.bottom - inset)
        val contentCorner = (screenCorner - inset).coerceAtLeast(0f)
        screenClip.reset()
        screenClip.addRoundRect(content, contentCorner, contentCorner, Path.Direction.CW)
        val clip = canvas.save()
        canvas.clipPath(screenClip)
        drawScreen(canvas, progress, moving)
        canvas.restoreToCount(clip)
        canvas.drawRoundRect(phone, corner, corner, framePaint)
        canvas.restoreToCount(save)
    }

    protected fun drawColumn(canvas: Canvas, position: Float, perRow: Int) {
        val gap = content.width() * if (perRow == 1) PAGE_GAP else PAIR_GAP
        val pageWidth = (content.width() - gap * (perRow - 1)) / perRow
        val pageHeight = pageWidth * PAGE_RATIO
        val pitch = pageHeight + gap
        val left = content.left
        val first = floor(position).toInt() - 1
        val last = first + ceil(content.height() / pitch).toInt() + 2
        for (row in first..last) {
            val top = content.top + (row - position) * pitch
            for (column in 0 until perRow) {
                val start = left + column * (pageWidth + gap)
                page.set(start, top, start + pageWidth, top + pageHeight)
                drawPage(canvas, page, row * perRow + column)
            }
        }
    }

    protected fun drawPage(canvas: Canvas, bounds: RectF, index: Int) {
        val corner = bounds.width() * PAGE_CORNER
        canvas.drawRoundRect(bounds, corner, corner, pagePaint)
        val variant = ReadingModeMotion.variant(index)
        val margin = bounds.width() * PAGE_MARGIN
        val line = bounds.width() * LINE_HEIGHT
        val lineGap = line * LINE_GAP
        val textWidth = bounds.width() - margin * 2
        var y = bounds.top + margin
        shape.set(bounds.left + margin, y, bounds.left + margin + textWidth * TITLE_WIDTHS[variant], y + line * TITLE_HEIGHT)
        canvas.drawRoundRect(shape, line, line, titlePaint)
        y = shape.bottom + lineGap * 2
        var row = 0
        while (y + line <= bounds.bottom - margin) {
            if (row == FIGURE_ROWS[variant]) {
                val figureHeight = min(textWidth * FIGURE_RATIO, bounds.bottom - margin - y)
                shape.set(bounds.left + margin, y, bounds.right - margin, y + figureHeight)
                canvas.drawRoundRect(shape, line, line, figurePaint)
                y = shape.bottom + lineGap * 2
            } else {
                val short = (row + variant) % PARAGRAPH_LINES == PARAGRAPH_LINES - 1
                val width = if (short) textWidth * SHORT_LINE else textWidth
                shape.set(bounds.left + margin, y, bounds.left + margin + width, y + line)
                canvas.drawRoundRect(shape, line / 2, line / 2, linePaint)
                y += line + lineGap
            }
            row++
        }
    }

    protected companion object {
        const val PAGE_RATIO = 1.36f
        const val PAGE_GAP = 0.08f
        private const val PHONE_ASPECT = 0.52f
        private const val PHONE_CORNER = 0.16f
        private const val PHONE_BEZEL = 0.06f
        private const val PAGE_CORNER = 0.04f
        private const val CONTENT_PADDING = 0.1f
        private const val PAIR_GAP = 0.05f
        private const val PAGE_MARGIN = 0.12f
        private const val LINE_HEIGHT = 0.045f
        private const val LINE_GAP = 1.3f
        private const val TITLE_HEIGHT = 2f
        private const val SHORT_LINE = 0.55f
        private const val PARAGRAPH_LINES = 4
        private const val FIGURE_RATIO = 0.5f
        private val TITLE_WIDTHS = floatArrayOf(0.62f, 0.48f, 0.7f, 0.4f)
        private val FIGURE_ROWS = intArrayOf(-1, 3, -1, 6)
    }
}
