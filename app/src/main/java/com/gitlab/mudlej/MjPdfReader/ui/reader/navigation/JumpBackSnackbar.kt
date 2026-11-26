// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.navigation

import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.core.ui.AppSnackbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.snackbar.Snackbar

class JumpBackSnackbar(private val root: View) {

    private var active: Snackbar? = null

    val isShowing: Boolean
        get() = active != null

    fun show(
        message: String,
        onDone: (() -> Unit)? = null,
        dismissOnTap: Boolean = true,
        onHideForSession: (() -> Unit)? = null,
        onTap: () -> Unit,
    ) {
        active?.dismiss()
        val snackbar = AppSnackbar.make(root, message, Snackbar.LENGTH_INDEFINITE)
        active = snackbar
        snackbar.addCallback(object : Snackbar.Callback() {
            override fun onDismissed(transientBottomBar: Snackbar?, event: Int) {
                if (active === transientBottomBar) {
                    active = null
                }
            }
        })
        val done = {
            onDone?.invoke()
            snackbar.dismiss()
        }
        val tap = {
            if (dismissOnTap) {
                snackbar.dismiss()
            }
            onTap()
        }
        snackbar.setAction(root.context.getString(R.string.cleared_done)) { done() }
        snackbar.actionMessage { tap() }
        if (onHideForSession != null) {
            showWithHideButton(snackbar, message, tap, done) {
                snackbar.dismiss()
                onHideForSession()
            }
        }
        snackbar.show()
    }

    private fun showWithHideButton(
        snackbar: Snackbar,
        message: String,
        onTap: () -> Unit,
        onDone: () -> Unit,
        onHide: () -> Unit,
    ) {
        val bar = snackbar.view as? ViewGroup ?: return
        val stockContent = bar.getChildAt(0) as? ViewGroup ?: return
        val stockMessage = stockContent.findViewById<TextView>(com.google.android.material.R.id.snackbar_text) ?: return
        val stockAction = stockContent.findViewById<TextView>(com.google.android.material.R.id.snackbar_action) ?: return
        val context = bar.context
        stockMessage.id = View.NO_ID
        stockAction.id = View.NO_ID
        stockContent.visibility = View.GONE

        val stockMessageMargins = stockMessage.layoutParams as? ViewGroup.MarginLayoutParams
        val messageView = TextView(context).apply {
            id = com.google.android.material.R.id.snackbar_text
            text = message
            setPaddingRelative(
                stockMessage.paddingStart,
                stockMessage.paddingTop,
                stockMessage.paddingEnd,
                stockMessage.paddingBottom,
            )
            styleAsSnackbarAction(onTap)
        }
        val messageParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply {
            marginStart = stockContent.paddingStart + (stockMessageMargins?.marginStart ?: 0)
            marginEnd = stockContent.paddingEnd + (stockMessageMargins?.marginEnd ?: 0)
        }

        val stockActionMargins = stockAction.layoutParams as? ViewGroup.MarginLayoutParams
        fun actionButton(textRes: Int, buttonId: Int, onClick: () -> Unit): MaterialButton {
            return MaterialButton(context, null, com.google.android.material.R.attr.snackbarButtonStyle).apply {
                id = buttonId
                setText(textRes)
                isAllCaps = stockAction.isAllCaps
                setTextColor(stockAction.textColors)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, stockAction.textSize)
                typeface = stockAction.typeface
                letterSpacing = stockAction.letterSpacing
                minWidth = stockAction.minWidth
                minimumWidth = stockAction.minimumWidth
                setPaddingRelative(
                    stockAction.paddingStart,
                    stockAction.paddingTop,
                    stockAction.paddingEnd,
                    stockAction.paddingBottom,
                )
                setOnClickListener { onClick() }
            }
        }

        val buttons = StackingButtonRow(context).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPaddingRelative(0, 0, stockContent.paddingEnd + (stockActionMargins?.marginEnd ?: 0), 0)
            addView(actionButton(R.string.jump_back_hide_for_session, R.id.jump_back_hide_for_session, onHide))
            addView(actionButton(R.string.cleared_done, com.google.android.material.R.id.snackbar_action, onDone))
        }
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(messageView, messageParams)
            addView(buttons, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        bar.addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    fun dismiss() {
        active?.dismiss()
        active = null
    }
}
