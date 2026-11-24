// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.controls

import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.data.Preferences
import com.gitlab.mudlej.MjPdfReader.databinding.ActivityMainBinding
import com.gitlab.mudlej.MjPdfReader.ui.reader.ReaderViewModel
import com.gitlab.mudlej.MjPdfReader.ui.reader.showHowToExitFullscreenDialog
import com.gitlab.mudlej.MjPdfReader.core.ui.WindowChrome

class FullscreenController(
    private val activity: AppCompatActivity,
    private val binding: ActivityMainBinding,
    private val vm: ReaderViewModel,
    private val pref: Preferences,
    private val fullScreenOptionsManager: FullScreenOptionsManager,
    private val autoScrollManager: AutoScrollManager,
    private val zoomSwipeLockController: ZoomSwipeLockController,
    private val brightnessController: BrightnessController,
    private val updateShortcutBarVisibility: () -> Unit,
) {

    private var searchBarTopBottomInWindow = 0

    init {
        ViewCompat.setOnApplyWindowInsetsListener(binding.fullScreenButtonsLayout) { view, insets ->
            applyOverlayColumnInsets()
            if (vm.isFullScreenToggled && insets.isVisible(WindowInsetsCompat.Type.statusBars())) {
                view.post(::rehideSystemBars)
            }
            insets
        }
    }

    fun toggleFullscreen() {
        if (!vm.isFullScreenToggled) {
            vm.isFullScreenToggled = true
            hideSystemUi()
            fullScreenOptionsManager.hideAll()

            if (pref.getShowExitFullscreenTip()) {
                showHowToExitFullscreenDialog(activity, pref)
            }
        }
        else {
            vm.isFullScreenToggled = false
            showSystemUi()
            fullScreenOptionsManager.showAllTemporarilyOrHide()
        }
    }

    fun exitFullscreen() {
        toggleFullscreen()
        autoScrollManager.stop()
        zoomSwipeLockController.enableZooming()
        brightnessController.hideControl()
        autoScrollManager.hideControls()
        zoomSwipeLockController.enableHorizontalSwiping()
    }

    fun onSearchBarTopBottomChanged(bottomInWindow: Int) {
        if (bottomInWindow == searchBarTopBottomInWindow) {
            return
        }
        searchBarTopBottomInWindow = bottomInWindow
        applyOverlayColumnInsets()
    }

    fun reapplyStateAfterLoad() {
        if (vm.isFullScreenToggled) {
            hideSystemUi()
        }
    }

    fun checkAutoFullScreen() {
        if (pref.getAutoFullScreen() && !vm.isFullScreenToggled) {
            toggleFullscreen()
        }
    }

    fun restoreFullScreenIfNeeded() {
        if (vm.isFullScreenToggled) {
            vm.isFullScreenToggled = false
            toggleFullscreen()
        }
    }

    fun refreshOnWindowFocus(hasFocus: Boolean) {
        if (hasFocus && vm.isFullScreenToggled) {
            WindowChrome.enterFullscreen(activity.window, drawUnderCutout = true)
        }
    }

    private fun rehideSystemBars() {
        if (vm.isFullScreenToggled && activity.hasWindowFocus()) {
            WindowInsetsControllerCompat(activity.window, activity.window.decorView)
                .hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun showSystemUi() {
        WindowChrome.show(
            activity, activity.window, activity.supportActionBar, PdfThemeController.pageBackgroundColor(activity, pref),
        )
        activity.supportActionBar?.show()
        binding.appBarBottomShadow.visibility = View.VISIBLE
        if (pref.getSecondBarEnabled()) {
            updateShortcutBarVisibility()
        }
        binding.pdfView.scrollHandle?.setTopReachLimit(0)
        applyDeskMargin(activity.resources.getDimensionPixelSize(R.dimen.reader_desk_margin))
        applyOverlayColumnInsets()
    }

    private fun hideSystemUi() {
        activity.supportActionBar?.hide()
        binding.appBarBottomShadow.visibility = View.GONE
        binding.secondBarScrollView.visibility = View.GONE
        WindowChrome.enterFullscreen(activity.window, drawUnderCutout = true)
        binding.pdfView.scrollHandle?.setTopReachLimit(statusBarInset())
        applyDeskMargin(0)
        applyOverlayColumnInsets()
    }

    private fun applyDeskMargin(margin: Int) {
        val params = binding.pdfView.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        if (params.leftMargin == margin && params.rightMargin == margin) {
            return
        }
        params.leftMargin = margin
        params.rightMargin = margin
        binding.pdfView.layoutParams = params
    }

    private fun statusBarInset(): Int {
        val insets = ViewCompat.getRootWindowInsets(binding.root) ?: return 0
        return insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars()).top
    }

    private fun overlayCutoutInsets(): Insets {
        val insets = ViewCompat.getRootWindowInsets(binding.root) ?: return Insets.NONE
        return insets.getInsets(WindowInsetsCompat.Type.displayCutout())
    }

    private fun applyOverlayColumnInsets() {
        val base = activity.resources.getDimensionPixelSize(R.dimen.reader_overlay_margin)
        val topBase = activity.resources.getDimensionPixelSize(R.dimen.reader_overlay_panel_margin_top)
        val cutout = if (vm.isFullScreenToggled) overlayCutoutInsets() else Insets.NONE
        val isRtl = binding.root.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val startInset = if (isRtl) cutout.right else cutout.left
        val topInset = if (topCutoutOverlapsPanel(cutout.top, base + startInset)) {
            OverlayPanelPlacement.cutoutClearance(cutout.top, panelParentTopInWindow(), base)
        } else {
            0
        }
        val topMargin = OverlayPanelPlacement.topMargin(topBase, topInset, searchBarBottomInPanelParent(), base)
        val params = binding.fullScreenButtonsLayout.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        if (params.marginStart == base + startInset && params.topMargin == topMargin) {
            return
        }
        params.marginStart = base + startInset
        params.topMargin = topMargin
        binding.fullScreenButtonsLayout.layoutParams = params
    }

    private fun searchBarBottomInPanelParent(): Int {
        if (!vm.isFullScreenToggled || searchBarTopBottomInWindow <= 0) {
            return 0
        }
        return (searchBarTopBottomInWindow - panelParentTopInWindow()).coerceAtLeast(0)
    }

    private fun panelParentTopInWindow(): Int {
        val parent = binding.fullScreenButtonsLayout.parent as? View ?: return 0
        val location = IntArray(2)
        parent.getLocationInWindow(location)
        return location[1]
    }

    private fun topCutoutOverlapsPanel(cutoutTop: Int, panelStart: Int): Boolean {
        if (cutoutTop <= 0) {
            return false
        }
        val insets = ViewCompat.getRootWindowInsets(binding.root) ?: return true
        val rects = insets.displayCutout?.boundingRects ?: return true
        val panelWidth = panelWidth()
        if (panelWidth <= 0) {
            return true
        }
        val isRtl = binding.root.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val rootWidth = binding.root.width
        if (isRtl && rootWidth <= 0) {
            return true
        }
        val left = if (isRtl) rootWidth - panelStart - panelWidth else panelStart
        val right = left + panelWidth
        return rects.any { it.top < cutoutTop && it.right > left && it.left < right }
    }

    private fun panelWidth(): Int {
        val panel = binding.fullScreenButtonsLayout
        if (panel.width > 0) {
            return panel.width
        }
        panel.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        return panel.measuredWidth
    }
}
