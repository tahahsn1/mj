// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.settings

import com.gitlab.mudlej.MjPdfReader.data.VolumeButtonsMode
import kotlin.math.floor

internal object VolumeButtonsMotion {

    enum class Button { NONE, UP, DOWN }

    const val PRESS_MILLIS = 1_500L

    private const val PRESS_START = 0.4f
    private const val PRESS_END = 0.7f
    private const val SCREEN_PRESSES = 3
    private const val SCREEN_PAGES = ReadingModeMotion.CYCLE_PAGES.toFloat() / SCREEN_PRESSES
    private val VOLUME_LEVELS = floatArrayOf(0.7f, 0.5f, 0.3f, 0.5f)

    fun presses(mode: VolumeButtonsMode): Int = when (mode) {
        VolumeButtonsMode.OFF -> VOLUME_LEVELS.size
        VolumeButtonsMode.TURN_PAGES -> ReadingModeMotion.CYCLE_PAGES
        VolumeButtonsMode.SCROLL_BY_SCREEN -> SCREEN_PRESSES
    }

    fun position(mode: VolumeButtonsMode, value: Float): Float = when (mode) {
        VolumeButtonsMode.OFF -> 0f
        VolumeButtonsMode.TURN_PAGES -> eased(value)
        VolumeButtonsMode.SCROLL_BY_SCREEN -> eased(value) * SCREEN_PAGES
    }

    fun pressed(mode: VolumeButtonsMode, value: Float): Button {
        val whole = floor(value)
        val loop = value - whole
        if (loop < PRESS_START || loop > PRESS_END) return Button.NONE
        val raising = mode == VolumeButtonsMode.OFF && Math.floorMod(whole.toInt(), VOLUME_LEVELS.size) >= VOLUME_LEVELS.size / 2
        return if (raising) Button.UP else Button.DOWN
    }

    fun volume(value: Float): Float {
        val whole = floor(value)
        val from = VOLUME_LEVELS[Math.floorMod(whole.toInt(), VOLUME_LEVELS.size)]
        val to = VOLUME_LEVELS[Math.floorMod(whole.toInt() + 1, VOLUME_LEVELS.size)]
        return from + (to - from) * ReadingModeMotion.step(value - whole, PRESS_START, ReadingModeMotion::easeOut)
    }

    private fun eased(value: Float): Float {
        val whole = floor(value)
        return whole + ReadingModeMotion.step(value - whole, PRESS_START, ReadingModeMotion::easeOut)
    }
}
