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
    private val canGoBack: () -> Boolean,
    private val canGoForward: () -> Boolean,
    private val canShowList: () -> Boolean,
    private val goBack: () -> Unit,
    private val goForward: () -> Unit,
    private val showList: () -> Unit,
) {

    private var active: Snackbar? = null

    fun show() {
        active?.dismiss()
        val snackbar = AppSnackbar.make(root, "", Snackbar.LENGTH_INDEFINITE)
        active = snackbar
        val layout = snackbar.view as ViewGroup
        for (index in 0 until layout.childCount) {
            layout.getChildAt(index).visibility = View.GONE
        }
        val context = root.context
        val back = iconButton(R.drawable.ic_nav_back, R.string.nav_back)
        val forward = iconButton(R.drawable.ic_nav_forward, R.string.nav_forward)
        val close = iconButton(R.drawable.close_icon, R.string.close)
        val list = MaterialButton(context, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
            setText(R.string.navigation_history)
        }
        fun refresh() {
            back.isEnabled = canGoBack()
            forward.isEnabled = canGoForward()
            list.isEnabled = canShowList()
        }
        back.setOnClickListener {
            goBack()
            root.post { refresh() }
        }
        forward.setOnClickListener {
            goForward()
            root.post { refresh() }
        }
        list.setOnClickListener {
            snackbar.dismiss()
            showList()
        }
        close.setOnClickListener { snackbar.dismiss() }
        refresh()
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(back)
            addView(list, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(forward)
            addView(close)
        }
        layout.addView(row, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        snackbar.addCallback(object : Snackbar.Callback() {
            override fun onDismissed(transientBottomBar: Snackbar?, event: Int) {
                if (active === transientBottomBar) {
                    active = null
                }
            }
        })
        snackbar.show()
    }

    private fun iconButton(@DrawableRes iconRes: Int, @StringRes descriptionRes: Int): MaterialButton {
        return MaterialButton(root.context, null, com.google.android.material.R.attr.materialIconButtonStyle).apply {
            setIconResource(iconRes)
            contentDescription = root.context.getString(descriptionRes)
        }
    }
}
