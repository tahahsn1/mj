// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.settings

import android.content.Context
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.TextView
import com.gitlab.mudlej.MjPdfReader.ui.reader.actions.ConfigurableAction
import com.google.android.material.color.MaterialColors

internal class ActionPickerAdapter(
    context: Context,
    private val actions: List<ConfigurableAction>,
    titles: Array<String>,
) : ArrayAdapter<String>(context, context.singleChoiceItemLayout(), android.R.id.text1, titles) {

    private val noteColor = MaterialColors.getColor(
        context,
        com.google.android.material.R.attr.colorOnSurfaceVariant,
        0,
    )

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = super.getView(position, convertView, parent)
        val note = context.actionAvailabilityNote(actions[position]) ?: return view
        val label = SpannableStringBuilder(getItem(position).orEmpty()).append('\n')
        val noteStart = label.length
        label.append(note)
        label.setSpan(RelativeSizeSpan(NOTE_SIZE), noteStart, label.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        label.setSpan(ForegroundColorSpan(noteColor), noteStart, label.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        view.findViewById<TextView>(android.R.id.text1)?.text = label
        return view
    }
}

private fun Context.singleChoiceItemLayout(): Int {
    val attributes = obtainStyledAttributes(
        null,
        androidx.appcompat.R.styleable.AlertDialog,
        androidx.appcompat.R.attr.alertDialogStyle,
        0,
    )
    try {
        val layout = attributes.getResourceId(androidx.appcompat.R.styleable.AlertDialog_singleChoiceItemLayout, 0)
        return if (layout != 0) layout else android.R.layout.simple_list_item_single_choice
    }
    finally {
        attributes.recycle()
    }
}

private const val NOTE_SIZE = 0.82f
