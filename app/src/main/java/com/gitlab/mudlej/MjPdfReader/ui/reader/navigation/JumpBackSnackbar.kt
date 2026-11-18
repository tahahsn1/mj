// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.navigation

import android.graphics.Paint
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
        snackbar.setAction(root.context.getString(R.string.done)) { done() }
        val textView = snackbar.view.findViewById<View>(com.google.android.material.R.id.snackbar_text) as TextView
        textView.paintFlags = textView.paintFlags or Paint.UNDERLINE_TEXT_FLAG
        textView.setOnClickListener { tap() }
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

        val messageView = TextView(context).apply {
            id = com.google.android.material.R.id.snackbar_text
            text = message
            setTextColor(stockMessage.currentTextColor)
            paintFlags = stockMessage.paintFlags
            setTextSize(TypedValue.COMPLEX_UNIT_PX, stockMessage.textSize)
            typeface = stockMessage.typeface
            letterSpacing = stockMessage.letterSpacing
            setLineSpacing(stockMessage.lineSpacingExtra, stockMessage.lineSpacingMultiplier)
            val stockMessageMargins = stockMessage.layoutParams as? ViewGroup.MarginLayoutParams
            setPaddingRelative(
                stockContent.paddingStart + (stockMessageMargins?.marginStart ?: 0) + stockMessage.paddingStart,
                stockMessage.paddingTop,
                stockContent.paddingEnd + (stockMessageMargins?.marginEnd ?: 0) + stockMessage.paddingEnd,
                0,
            )
            setOnClickListener { onTap() }
        }

        val stockActionMargins = stockAction.layoutParams as? ViewGroup.MarginLayoutParams
        fun actionButton(textRes: Int, buttonId: Int, onClick: () -> Unit): MaterialButton {
            return MaterialButton(context, null, com.google.android.material.R.attr.snackbarButtonStyle).apply {
                id = buttonId
                setText(textRes)
                isAllCaps = true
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

        val buttons = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPaddingRelative(0, 0, stockContent.paddingEnd + (stockActionMargins?.marginEnd ?: 0), 0)
            addView(actionButton(R.string.jump_back_hide_for_session, R.id.jump_back_hide_for_session, onHide))
            addView(actionButton(R.string.done, com.google.android.material.R.id.snackbar_action, onDone))
        }
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(messageView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(buttons, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        bar.addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    fun dismiss() {
        active?.dismiss()
        active = null
    }
}
