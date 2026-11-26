// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.text_mode

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.Selection
import android.util.AttributeSet
import android.view.ActionMode
import androidx.appcompat.widget.AppCompatTextView

class TextModePageTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = android.R.attr.textViewStyle,
) : AppCompatTextView(context, attrs, defStyleAttr) {

    var selectionMode: ActionMode? = null

    override fun performLongClick(): Boolean {
        return try {
            super.performLongClick()
        } catch (e: IllegalStateException) {
            true
        }
    }

    override fun onTextContextMenuItem(id: Int): Boolean {
        if (id == android.R.id.copy && copyWithoutFigures()) return true
        return super.onTextContextMenuItem(id)
    }

    private fun copyWithoutFigures(): Boolean {
        val raw = selectedRawText()
        if (!raw.contains(StructuredBlock.Figure.OBJECT_REPLACEMENT)) return false
        val stripped = TextModeFigureGeometry.stripFigures(raw)
        if (stripped.isNotBlank()) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
            clipboard.setPrimaryClip(ClipData.newPlainText(null, stripped))
        }
        selectionMode?.finish()
        return true
    }

    fun selectedRawText(): String {
        val current = text ?: return ""
        val start = Selection.getSelectionStart(current)
        val end = Selection.getSelectionEnd(current)
        if (start == -1 || end == -1 || start == end) return ""
        return current.substring(minOf(start, end), maxOf(start, end))
    }
}
