// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.annotation

import android.app.Activity
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.appcompat.content.res.AppCompatResources
import com.gitlab.mudlej.MjPdfReader.R
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder

private const val HORIZONTAL_PADDING_DP = 24
private const val TITLE_TOP_PADDING_DP = 20
private const val TITLE_END_PADDING_DP = 12
private const val BODY_TOP_PADDING_DP = 8
private const val DETAILS_TOP_PADDING_DP = 8
private const val DETAILS_BUTTON_SIZE_DP = 48
private const val DETAILS_BUTTON_PADDING_DP = 12
private const val EDITOR_MIN_LINES = 3

internal class NoteDialogRequest(
    @StringRes val titleRes: Int,
    val text: String,
    val details: String = "",
    val onSave: ((String) -> Unit)? = null,
    val onEdit: (() -> Unit)? = null,
    val onDelete: (() -> Unit)? = null,
)

internal fun showNoteDialog(activity: Activity, request: NoteDialogRequest) {
    val builder = MaterialAlertDialogBuilder(activity)
    val context = builder.context
    val density = context.resources.displayMetrics.density
    fun px(dp: Int) = (dp * density + 0.5f).toInt()

    val detailsView = TextView(context).apply {
        id = R.id.note_dialog_details
        text = request.details
        setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
        setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant))
        setPadding(0, px(DETAILS_TOP_PADDING_DP), 0, 0)
        setTextIsSelectable(true)
        visibility = View.GONE
    }
    val editor = request.onSave?.let {
        EditText(context).apply {
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = EDITOR_MIN_LINES
            gravity = Gravity.TOP or Gravity.START
            hint = context.getString(R.string.note_hint)
            setText(request.text)
            setSelection(text.length)
        }
    }
    val textView = editor ?: TextView(context).apply {
        id = R.id.note_dialog_text
        text = request.text
        setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge)
        setTextIsSelectable(true)
    }
    val body = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(px(HORIZONTAL_PADDING_DP), px(BODY_TOP_PADDING_DP), px(HORIZONTAL_PADDING_DP), 0)
        addView(textView, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        addView(detailsView, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    }

    builder
        .setCustomTitle(noteDialogTitle(context, request, detailsView, ::px))
        .setView(ScrollView(context).apply { addView(body) })
        .setNegativeButton(R.string.close, null)
    if (editor != null) {
        builder.setPositiveButton(R.string.save) { _, _ -> request.onSave?.invoke(editor.text.toString().trim()) }
    } else if (request.onEdit != null) {
        builder.setPositiveButton(R.string.edit) { _, _ -> request.onEdit.invoke() }
    }
    request.onDelete?.let { onDelete -> builder.setNeutralButton(R.string.delete) { _, _ -> onDelete() } }
    builder.show()
}

private fun noteDialogTitle(
    context: android.content.Context,
    request: NoteDialogRequest,
    detailsView: TextView,
    px: (Int) -> Int,
): View {
    val title = TextView(context).apply {
        setText(request.titleRes)
        setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_HeadlineSmall)
        setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface))
    }
    return LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPaddingRelative(px(HORIZONTAL_PADDING_DP), px(TITLE_TOP_PADDING_DP), px(TITLE_END_PADDING_DP), 0)
        addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if (request.details.isNotBlank()) {
            addView(noteDetailsButton(context, detailsView, px))
        }
    }
}

private fun noteDetailsButton(context: android.content.Context, detailsView: TextView, px: (Int) -> Int): View {
    val ripple = TypedValue().also {
        context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, it, true)
    }
    return ImageButton(context).apply {
        id = R.id.note_dialog_details_button
        layoutParams = LinearLayout.LayoutParams(px(DETAILS_BUTTON_SIZE_DP), px(DETAILS_BUTTON_SIZE_DP))
        val padding = px(DETAILS_BUTTON_PADDING_DP)
        setPadding(padding, padding, padding, padding)
        setImageDrawable(AppCompatResources.getDrawable(context, R.drawable.info_icon))
        setBackgroundResource(ripple.resourceId)
        contentDescription = context.getString(R.string.note_details)
        setOnClickListener {
            detailsView.visibility = if (detailsView.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
    }
}
