// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.settings

import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import android.util.AttributeSet
import com.gitlab.mudlej.MjPdfReader.data.VolumeButtonsMode

class VolumeButtonsPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : PhonePreviewView(context, attrs) {

    var mode: VolumeButtonsMode = VolumeButtonsMode.OFF
        set(value) {
            field = value
            restart()
        }

    override val cycleLength: Float get() = VolumeButtonsMotion.presses(mode).toFloat()
    override val cycleMillis: Long get() = VolumeButtonsMotion.PRESS_MILLIS * VolumeButtonsMotion.presses(mode)
    override val stillProgress: Float get() = 0f

    init {
        restart()
    }

    override fun drawBehindPhone(canvas: Canvas, phone: RectF, progress: Float, moving: Boolean) {
        val pressed = if (moving) VolumeButtonsMotion.pressed(mode, progress) else VolumeButtonsMotion.Button.NONE
        drawButton(canvas, phone, BUTTON_UP_TOP, pressed == VolumeButtonsMotion.Button.UP)
        drawButton(canvas, phone, BUTTON_DOWN_TOP, pressed == VolumeButtonsMotion.Button.DOWN)
    }

    private fun drawButton(canvas: Canvas, phone: RectF, top: Float, pressed: Boolean) {
        val thickness = phone.width() * BUTTON_THICKNESS
        val out = if (pressed) thickness * BUTTON_PRESSED_OUT else thickness
        val y = phone.top + phone.height() * top
        shape.set(phone.right - thickness, y, phone.right + out, y + phone.height() * BUTTON_LENGTH)
        canvas.drawRoundRect(shape, thickness / 2, thickness / 2, if (pressed) titlePaint else linePaint)
    }

    override fun drawScreen(canvas: Canvas, progress: Float, moving: Boolean) {
        drawColumn(canvas, VolumeButtonsMotion.position(mode, progress), 1)
        if (mode == VolumeButtonsMode.OFF) {
            drawVolumeBar(canvas, VolumeButtonsMotion.volume(progress))
        }
    }

    private fun drawVolumeBar(canvas: Canvas, level: Float) {
        val width = content.width() * BAR_WIDTH
        val height = content.height() * BAR_HEIGHT
        val right = content.right - content.width() * BAR_MARGIN
        val top = content.top + content.height() * BAR_TOP
        shape.set(right - width, top, right, top + height)
        canvas.drawRoundRect(shape, width / 2, width / 2, bodyPaint)
        shape.top = shape.bottom - height * level
        canvas.drawRoundRect(shape, width / 2, width / 2, titlePaint)
    }

    private companion object {
        const val BUTTON_THICKNESS = 0.1f
        const val BUTTON_PRESSED_OUT = 0.35f
        const val BUTTON_LENGTH = 0.12f
        const val BUTTON_UP_TOP = 0.2f
        const val BUTTON_DOWN_TOP = 0.35f
        const val BAR_WIDTH = 0.14f
        const val BAR_HEIGHT = 0.42f
        const val BAR_MARGIN = 0.08f
        const val BAR_TOP = 0.1f
    }
}
