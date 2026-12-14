// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.annotation

import androidx.annotation.StringRes
import com.gitlab.mudlej.MjPdfReader.R

enum class HighlightPalette(
    val colorValue: Int,
    @StringRes val labelRes: Int,
    @StringRes val nameRes: Int,
) {
    YELLOW(0xFFFFF176.toInt(), R.string.highlight_yellow, R.string.color_yellow),
    ORANGE(0xFFFFB74D.toInt(), R.string.highlight_orange, R.string.color_orange),
    PINK_RED(0xFFF06292.toInt(), R.string.highlight_pink_red, R.string.color_pink_red),
    BLUE(0xFF64B5F6.toInt(), R.string.highlight_blue, R.string.color_blue),
    GREEN(0xFF81C784.toInt(), R.string.highlight_green, R.string.color_green),
    PURPLE(0xFFB39DDB.toInt(), R.string.highlight_purple, R.string.color_purple),
    TEAL(0xFF4DB6AC.toInt(), R.string.highlight_teal, R.string.color_teal),
    BROWN(0xFFA1887F.toInt(), R.string.highlight_brown, R.string.color_brown),
    CYAN(0xFF4DD0E1.toInt(), R.string.highlight_cyan, R.string.color_cyan),
    RED(0xFFE57373.toInt(), R.string.highlight_red, R.string.color_red),
    GRAY(0xFFBDBDBD.toInt(), R.string.highlight_gray, R.string.color_gray);

    companion object {
        val defaultSelection = listOf(YELLOW, ORANGE, GREEN, BLUE, PINK_RED, PURPLE)

        val noteHighlight = GRAY

        val selectable = entries - GRAY

        fun fromName(value: String): HighlightPalette? = entries.firstOrNull { it.name == value }

        fun fromColor(colorValue: Int): HighlightPalette? = entries.firstOrNull { it.colorValue == colorValue }

        fun nearest(colorValue: Int): HighlightPalette {
            val target = toLab(colorValue)
            return entries.minBy { labDistance(toLab(it.colorValue), target) }
        }

        private fun labDistance(first: DoubleArray, second: DoubleArray): Double {
            val lightness = first[0] - second[0]
            val greenRed = first[1] - second[1]
            val blueYellow = first[2] - second[2]
            return lightness * lightness + greenRed * greenRed + blueYellow * blueYellow
        }

        private fun toLab(colorValue: Int): DoubleArray {
            val red = linear(colorValue shr 16 and 0xFF)
            val green = linear(colorValue shr 8 and 0xFF)
            val blue = linear(colorValue and 0xFF)
            val x = labCurve((0.4124 * red + 0.3576 * green + 0.1805 * blue) / 0.95047)
            val y = labCurve(0.2126 * red + 0.7152 * green + 0.0722 * blue)
            val z = labCurve((0.0193 * red + 0.1192 * green + 0.9505 * blue) / 1.08883)
            return doubleArrayOf(116 * y - 16, 500 * (x - y), 200 * (y - z))
        }

        private fun linear(channel: Int): Double {
            val value = channel / 255.0
            return if (value <= 0.04045) value / 12.92 else Math.pow((value + 0.055) / 1.055, 2.4)
        }

        private fun labCurve(value: Double): Double =
            if (value > 0.008856) Math.cbrt(value) else 7.787 * value + 16.0 / 116.0
    }
}
