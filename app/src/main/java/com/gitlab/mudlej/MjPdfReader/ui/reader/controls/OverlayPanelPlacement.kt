// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.controls

internal object OverlayPanelPlacement {

    fun topMargin(baseTopMargin: Int, cutoutClearance: Int, searchBarBottomInParent: Int, gap: Int): Int {
        val belowSearchBar = if (searchBarBottomInParent > 0) searchBarBottomInParent + gap else 0
        return maxOf(baseTopMargin, cutoutClearance, belowSearchBar)
    }

    fun bottomClearance(base: Int, gap: Int, obstacleTops: List<Int>, parentBottom: Int): Int {
        val highest = obstacleTops.minOrNull() ?: return base
        return maxOf(base, parentBottom - highest + gap)
    }

    fun sideClearance(
        parentWidth: Int,
        parentHeight: Int,
        panelLeft: Int,
        panelRight: Int,
        gap: Int,
        minControlsWidth: Int,
    ): SideClearance {
        if (parentWidth <= parentHeight || panelRight <= panelLeft) {
            return SideClearance(0, 0)
        }
        val panelOnLeft = panelLeft + panelRight < parentWidth
        val clearance = if (panelOnLeft) panelRight + gap else parentWidth - panelLeft + gap
        return when {
            parentWidth - 2 * clearance >= minControlsWidth -> SideClearance(clearance, clearance)
            parentWidth - clearance < minControlsWidth -> SideClearance(0, 0)
            panelOnLeft -> SideClearance(clearance, 0)
            else -> SideClearance(0, clearance)
        }
    }

    fun centerShift(side: SideClearance, parentWidth: Int, width: Int, gap: Int): Int {
        val room = ((parentWidth - width) / 2 - gap).coerceAtLeast(0)
        return ((side.left - side.right) / 2).coerceIn(-room, room)
    }

    data class SideClearance(val left: Int, val right: Int)

    fun cutoutClearance(cutoutBottomInWindow: Int, parentTopInWindow: Int, gap: Int): Int {
        return (cutoutBottomInWindow - parentTopInWindow).coerceAtLeast(0) + gap
    }
}
