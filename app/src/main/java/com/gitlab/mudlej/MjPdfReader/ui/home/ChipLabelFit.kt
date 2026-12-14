// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.home

import android.text.TextPaint
import android.util.TypedValue
import com.google.android.material.chip.Chip

internal fun chipLabelAvailableWidth(chip: Chip): Float {
    var available = chip.width - chip.chipStartPadding - chip.chipEndPadding -
        chip.textStartPadding - chip.textEndPadding
    if (chip.isChipIconVisible) available -= chip.chipIconSize + chip.iconStartPadding + chip.iconEndPadding
    if (chip.isCloseIconVisible) available -= chip.closeIconSize + chip.closeIconStartPadding + chip.closeIconEndPadding
    return available
}

internal fun fitChipLabel(chip: Chip, baseTextSizePx: Float) {
    val available = chipLabelAvailableWidth(chip)
    if (available <= 0f) return
    val step = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP,
        CHIP_LABEL_SIZE_STEP_SP,
        chip.resources.displayMetrics,
    )
    val minSize = baseTextSizePx * CHIP_LABEL_MIN_SIZE_RATIO
    val paint = TextPaint(chip.paint)
    val label = chip.text.toString()
    var size = baseTextSizePx
    paint.textSize = size
    while (paint.measureText(label) > available && size > minSize) {
        size = maxOf(minSize, size - step)
        paint.textSize = size
    }
    if (size != chip.textSize) chip.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
}

internal const val CHIP_LABEL_MIN_SIZE_RATIO = 0.6f

internal const val CHIP_LABEL_SIZE_STEP_SP = 0.5f
