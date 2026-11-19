// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.navigation

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.core.ui.AppSnackbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.snackbar.Snackbar

class NavigationHistorySnackbar(
    private val root: View,
    private val history: ReaderHistoryManager,
    private val showList: () -> Unit,
) {

    private class Shown(
        val snackbar: Snackbar,
        val back: MaterialButton,
        val forward: MaterialButton,
    )

    private var shown: Shown? = null
    private var displaced = false

    fun show() {
        dismissAndStopReturning()
        if (!history.hasTrail()) {
            return
        }
        val snackbar = AppSnackbar.make(root, "", Snackbar.LENGTH_INDEFINITE)
        val layout = snackbar.view as ViewGroup
        for (index in 0 until layout.childCount) {
            layout.getChildAt(index).visibility = View.GONE
        }
        val back = iconButton(R.drawable.ic_jump_back, R.string.jump_back)
        val forward = iconButton(R.drawable.ic_jump_forward, R.string.jump_forward)
        val closeButton = iconButton(R.drawable.close_icon, R.string.close)
        val list = MaterialButton(root.context, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
            setText(R.string.navigation_history)
        }
        back.setOnClickListener { history.goBack() }
        forward.setOnClickListener { history.goForward() }
        list.setOnClickListener {
            dismissAndStopReturning()
            showList()
        }
        closeButton.setOnClickListener { dismissAndStopReturning() }
        val row = LinearLayout(root.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(back)
            addView(list, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(forward)
            addView(closeButton)
        }
        layout.addView(row, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        snackbar.addCallback(object : Snackbar.Callback() {
            override fun onDismissed(transientBottomBar: Snackbar?, event: Int) {
                if (shown?.snackbar !== transientBottomBar) {
                    return
                }
                shown = null
                if (event == DISMISS_EVENT_CONSECUTIVE) {
                    displaced = true
                } else {
                    AppSnackbar.setReturningBar(root, null)
                }
            }
        })
        shown = Shown(snackbar, back, forward)
        AppSnackbar.setReturningBar(root, ::bringBack)
        refresh()
        snackbar.show()
    }

    fun refresh() {
        if (!history.hasTrail()) {
            dismissAndStopReturning()
            return
        }
        val current = shown ?: return
        current.back.isEnabled = history.canGoBack()
        current.forward.isEnabled = history.canGoForward()
    }

    private fun dismissAndStopReturning() {
        val current = shown
        shown = null
        displaced = false
        AppSnackbar.setReturningBar(root, null)
        current?.snackbar?.dismiss()
    }

    private fun bringBack() {
        if (displaced && root.isAttachedToWindow && history.hasTrail()) {
            show()
        }
    }

    private fun iconButton(@DrawableRes iconRes: Int, @StringRes descriptionRes: Int): MaterialButton {
        return MaterialButton(root.context, null, com.google.android.material.R.attr.materialIconButtonStyle).apply {
            setIconResource(iconRes)
            contentDescription = root.context.getString(descriptionRes)
        }
    }
}
