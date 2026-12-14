// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.controls

import android.view.View
import android.view.ViewGroup
import androidx.core.view.children
import androidx.core.view.updatePadding
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.databinding.ActivityMainBinding

internal class OverlayBottomLayout(private val binding: ActivityMainBinding) {

    private var prompt: View? = null
    private var syncPosted = false
    private val location = IntArray(2)
    private val onLayout = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> postSync() }

    init {
        binding.fullScreenBottomControlsLayout.addOnLayoutChangeListener(onLayout)
        binding.fullScreenButtonsLayout.addOnLayoutChangeListener(onLayout)
        binding.pdfView.addOnLayoutChangeListener(onLayout)
    }

    fun promptShown(view: View) {
        prompt?.removeOnLayoutChangeListener(onLayout)
        prompt = view
        view.addOnLayoutChangeListener(onLayout)
        postSync()
    }

    fun promptGone() {
        prompt?.removeOnLayoutChangeListener(onLayout)
        prompt = null
        postSync()
    }

    fun postSync() {
        if (syncPosted) {
            return
        }
        syncPosted = true
        binding.root.post {
            syncPosted = false
            sync()
        }
    }

    private fun sync() {
        val column = binding.fullScreenBottomControlsLayout
        val parent = column.parent as? View ?: return
        if (parent.height <= 0) {
            return
        }
        val resources = parent.resources
        val parentBottom = topInWindow(parent) + parent.height
        val gap = resources.getDimensionPixelSize(R.dimen.spacing_small)
        val bottomPadding = OverlayPanelPlacement.bottomClearance(
            base = resources.getDimensionPixelSize(R.dimen.section_gap),
            gap = gap,
            obstacleTops = listOfNotNull(handleTopInWindow(), promptTopInWindow()),
            parentBottom = parentBottom,
        )
        val panel = binding.fullScreenButtonsLayout
        val side = OverlayPanelPlacement.sideClearance(
            parentWidth = parent.width,
            parentHeight = parent.height,
            panelLeft = panel.left,
            panelRight = panel.right,
            gap = gap,
            minControlsWidth = resources.getDimensionPixelSize(R.dimen.reader_overlay_controls_min_width),
        )
        if (column.paddingBottom != bottomPadding || column.paddingLeft != side.left || column.paddingRight != side.right) {
            column.updatePadding(left = side.left, right = side.right, bottom = bottomPadding)
        }
        prompt?.let { it.translationX = OverlayPanelPlacement.centerShift(side, parent.width, it.width, gap).toFloat() }
        syncPanel(parentBottom)
    }

    private fun syncPanel(parentBottom: Int) {
        val panel = binding.fullScreenButtonsLayout
        val params = panel.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        val base = panel.resources.getDimensionPixelSize(R.dimen.reader_overlay_margin)
        panel.getLocationInWindow(location)
        val panelStart = location[0]
        val panelEnd = panelStart + panel.width
        val obstacles = binding.fullScreenBottomControlsLayout.children.toList() + listOfNotNull(prompt)
        val tops = obstacles.filter { it.visibility == View.VISIBLE && it.width > 0 }.mapNotNull { view ->
            view.getLocationInWindow(location)
            val overlaps = location[0] < panelEnd && location[0] + view.width > panelStart
            location[1].takeIf { overlaps }
        }
        val margin = OverlayPanelPlacement.bottomClearance(base, base, tops + listOfNotNull(handleTopInWindow()), parentBottom)
        if (params.bottomMargin != margin) {
            params.bottomMargin = margin
            panel.layoutParams = params
        }
    }

    private fun handleTopInWindow(): Int? {
        val pdfView = binding.pdfView
        val handle = pdfView.scrollHandle as? View ?: return null
        if (pdfView.isSwipeVertical || handle.height <= 0 || handle.parent == null) {
            return null
        }
        val margin = (handle.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin ?: 0
        return topInWindow(pdfView) + pdfView.height - margin - handle.height
    }

    private fun promptTopInWindow(): Int? {
        val view = prompt ?: return null
        if (!view.isShown || view.height <= 0) {
            return null
        }
        return topInWindow(view)
    }

    private fun topInWindow(view: View): Int {
        view.getLocationInWindow(location)
        return location[1]
    }
}
