// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.settings

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import com.gitlab.mudlej.MjPdfReader.data.ReadingMode
import kotlin.math.floor
import kotlin.math.min

class ReadingModePreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : PhonePreviewView(context, attrs) {

    var mode: ReadingMode = ReadingMode.CONTINUOUS
        set(value) {
            field = value
            restart()
        }

    override val cycleLength: Float get() = ReadingModeMotion.CYCLE_PAGES.toFloat()
    override val cycleMillis: Long get() = ReadingModeMotion.loopMillis(mode) * ReadingModeMotion.CYCLE_PAGES
    override val stillProgress: Float get() = ReadingModeMotion.stillPosition(mode)

    init {
        restart()
    }

    override fun drawScreen(canvas: Canvas, progress: Float, moving: Boolean) {
        val position = if (moving) ReadingModeMotion.position(mode, progress) else progress
        when (mode) {
            ReadingMode.CONTINUOUS -> drawColumn(canvas, position, 1)
            ReadingMode.DUAL_PAGE -> drawColumn(canvas, position, 2)
            ReadingMode.HORIZONTAL, ReadingMode.SINGLE_PAGE -> drawRow(canvas, position)
        }
    }

    private fun drawRow(canvas: Canvas, position: Float) {
        val pageHeight = min(content.width() * PAGE_RATIO, content.height())
        val width = pageHeight / PAGE_RATIO
        val pitch = content.width() * (1f + PAGE_GAP)
        val top = content.centerY() - pageHeight / 2
        val first = floor(position).toInt() - 1
        for (index in first..first + 3) {
            val left = content.centerX() - width / 2 + (index - position) * pitch
            page.set(left, top, left + width, top + pageHeight)
            drawPage(canvas, page, index)
        }
    }
}
