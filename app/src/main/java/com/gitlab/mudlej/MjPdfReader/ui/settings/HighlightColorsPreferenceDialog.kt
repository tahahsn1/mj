// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.settings

import android.content.Context
import android.content.DialogInterface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.core.ui.toast
import com.gitlab.mudlej.MjPdfReader.data.Preferences
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

internal val customHighlightSwatches = listOf(
    0xFFFF0000.toInt(),
    0xFFFF8000.toInt(),
    0xFFFFFF00.toInt(),
    0xFF00FF00.toInt(),
    0xFF00FFFF.toInt(),
    0xFFFF00FF.toInt(),
    0xFFFF8A80.toInt(),
    0xFFFFD180.toInt(),
    0xFFFFFF8D.toInt(),
    0xFFB9F6CA.toInt(),
    0xFF84FFFF.toInt(),
    0xFFEA80FC.toInt(),
)

fun showHighlightColorsPreferenceDialog(
    context: Context,
    preferences: Preferences,
    onSaved: () -> Unit,
) {
    val selection = HighlightColorSelection(preferences.getHighlightColors(), preferences.getCustomHighlightColors())
    var onSelectionChanged: () -> Unit = {}
    val recyclerView = RecyclerView(context).apply {
        layoutManager = LinearLayoutManager(context)
        overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
    }
    lateinit var adapter: HighlightColorAdapter
    adapter = HighlightColorAdapter(
        selection = selection,
        onSelectionChanged = { onSelectionChanged() },
        onAddCustom = {
            showCustomHighlightColorDialog(context, selection::contains) { color ->
                val result = selection.addCustom(color)
                adapter.notifyItemInserted(selection.rows.lastIndex)
                recyclerView.scrollToPosition(selection.rows.size)
                if (result == CustomColorAddResult.ADDED_UNSELECTED) {
                    toast(context, context.getString(R.string.highlight_custom_color_added_unselected), Toast.LENGTH_SHORT)
                }
                onSelectionChanged()
            }
        },
    )
    recyclerView.adapter = adapter

    val dialog = MaterialAlertDialogBuilder(context)
        .setTitle(R.string.highlight_colors)
        .setView(recyclerView)
        .setPositiveButton(R.string.apply) { _, _ ->
            preferences.setHighlightColors(selection.appliedColors, selection.customColors)
            onSaved()
        }
        .setNegativeButton(R.string.cancel, null)
        .setNeutralButton(R.string.reset, null)
        .create()

    dialog.setOnShowListener {
        val applyButton = dialog.getButton(DialogInterface.BUTTON_POSITIVE)
        fun refreshApplyEnabled() {
            applyButton.isEnabled = selection.canApply
        }
        onSelectionChanged = ::refreshApplyEnabled
        refreshApplyEnabled()
        dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener {
            selection.reset()
            adapter.notifyDataSetChanged()
            refreshApplyEnabled()
        }
    }
    dialog.show()
}

private fun showCustomHighlightColorDialog(
    context: Context,
    isInList: (Int) -> Boolean,
    onAdd: (Int) -> Unit,
) {
    val view = LayoutInflater.from(context).inflate(R.layout.dialog_custom_highlight_color, null)
    val swatchGrid = view.findViewById<LinearLayout>(R.id.custom_highlight_swatches)
    val preview = view.findViewById<View>(R.id.custom_highlight_preview)
    val hexLayout = view.findViewById<TextInputLayout>(R.id.custom_highlight_hex_layout)
    val hexInput = view.findViewById<TextInputEditText>(R.id.custom_highlight_hex)

    val outlineColor = MaterialColors.getColor(view, com.google.android.material.R.attr.colorOutline)
    val selectedColor = MaterialColors.getColor(view, androidx.appcompat.R.attr.colorPrimary)
    val previewDrawable = GradientDrawable().apply {
        cornerRadius = context.dp(8).toFloat()
        setStroke(context.dp(1), outlineColor)
        setColor(0)
    }
    preview.background = previewDrawable

    val swatchViews = customHighlightSwatches.map { color ->
        View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color)
                setStroke(context.dp(1), outlineColor)
            }
            layoutParams = FrameLayout.LayoutParams(context.dp(32), context.dp(32), Gravity.CENTER)
        }
    }
    swatchViews.chunked(SWATCH_COLUMNS).forEachIndexed { rowIndex, rowViews ->
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        rowViews.forEachIndexed { columnIndex, swatch ->
            val color = customHighlightSwatches[rowIndex * SWATCH_COLUMNS + columnIndex]
            row.addView(FrameLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, context.dp(48), 1f)
                contentDescription = formatHexColor(color)
                addView(swatch)
                setOnClickListener {
                    hexInput.setText(formatHexColor(color))
                    hexInput.setSelection(hexInput.text?.length ?: 0)
                }
            })
        }
        swatchGrid.addView(row)
    }

    val dialog = MaterialAlertDialogBuilder(context)
        .setTitle(R.string.highlight_custom_color_title)
        .setView(view)
        .setPositiveButton(R.string.highlight_custom_color_add, null)
        .setNegativeButton(R.string.cancel, null)
        .create()

    fun enteredColor(): Int? = parseHexColor(hexInput.text?.toString().orEmpty())

    fun refresh() {
        val text = hexInput.text?.toString().orEmpty().trim()
        val color = enteredColor()
        previewDrawable.setColor(color ?: 0)
        swatchViews.forEachIndexed { index, swatch ->
            val selected = customHighlightSwatches[index] == color
            (swatch.background as GradientDrawable).setStroke(
                context.dp(if (selected) 3 else 1),
                if (selected) selectedColor else outlineColor,
            )
        }
        hexLayout.error = when {
            color != null && isInList(color) -> context.getString(R.string.highlight_custom_color_duplicate)
            color == null && text.removePrefix("#").length >= HEX_DIGITS -> context.getString(R.string.highlight_custom_color_invalid)
            else -> null
        }
        dialog.getButton(DialogInterface.BUTTON_POSITIVE)?.isEnabled = color != null && !isInList(color)
    }

    fun submit() {
        val color = enteredColor() ?: return
        if (isInList(color)) return
        onAdd(color)
        dialog.dismiss()
    }

    hexInput.doAfterTextChanged { refresh() }
    hexInput.setOnEditorActionListener { _, actionId, _ ->
        if (actionId != EditorInfo.IME_ACTION_DONE) return@setOnEditorActionListener false
        submit()
        true
    }
    dialog.setOnShowListener {
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener { submit() }
        refresh()
    }
    dialog.show()
}

private class HighlightColorAdapter(
    private val selection: HighlightColorSelection,
    private val onSelectionChanged: () -> Unit,
    private val onAddCustom: () -> Unit,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    override fun getItemViewType(position: Int): Int {
        return if (position < selection.rows.size) VIEW_TYPE_COLOR else VIEW_TYPE_ADD
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return if (viewType == VIEW_TYPE_COLOR) {
            HighlightColorViewHolder(parent.createColorRowView())
        } else {
            object : RecyclerView.ViewHolder(parent.createAddRowView()) {}
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is HighlightColorViewHolder) {
            holder.bind(selection.rows[position], ::requestToggle, ::removeCustom)
        } else {
            holder.itemView.setOnClickListener { onAddCustom() }
        }
    }

    override fun getItemCount() = selection.rows.size + 1

    private fun requestToggle(row: HighlightColorRow): Boolean {
        if (!selection.toggle(row)) return false
        onSelectionChanged()
        return true
    }

    private fun removeCustom(row: HighlightColorRow) {
        val position = selection.rows.indexOf(row)
        if (position < 0 || !selection.removeCustom(row)) return
        notifyItemRemoved(position)
        onSelectionChanged()
    }
}

private class HighlightColorViewHolder(
    view: View,
) : RecyclerView.ViewHolder(view) {

    private val checkbox = view.findViewWithTag<MaterialCheckBox>(CHECKBOX_TAG)
    private val swatch = view.findViewWithTag<View>(SWATCH_TAG)
    private val title = view.findViewWithTag<TextView>(TITLE_TAG)
    private val removeButton = view.findViewWithTag<ImageButton>(REMOVE_TAG)

    fun bind(
        row: HighlightColorRow,
        requestToggle: (HighlightColorRow) -> Boolean,
        removeCustom: (HighlightColorRow) -> Unit,
    ) {
        val context = itemView.context
        checkbox.isChecked = row.enabled
        (swatch.background as GradientDrawable).setColor(row.color)
        val name = row.preset?.let { context.getString(it.nameRes) } ?: formatHexColor(row.color)
        title.text = name
        removeButton.visibility = if (row.isCustom) View.VISIBLE else View.GONE
        removeButton.contentDescription = context.getString(R.string.highlight_colors_remove_custom, name)
        removeButton.setOnClickListener { removeCustom(row) }
        itemView.setOnClickListener {
            if (requestToggle(row)) {
                checkbox.isChecked = row.enabled
            } else {
                val message = context.getString(R.string.highlight_colors_max_toast, Preferences.highlightColorsCount)
                toast(context, message, Toast.LENGTH_SHORT)
            }
        }
    }
}

private fun ViewGroup.createColorRowView(): View {
    val context = context
    return selectionDialogRow(
        listOf(
            MaterialCheckBox(context).apply {
                tag = CHECKBOX_TAG
                isClickable = false
                isFocusable = false
            },
            View(context).apply {
                tag = SWATCH_TAG
                val outlineColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutline)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setStroke(context.dp(1), outlineColor)
                }
                layoutParams = LinearLayout.LayoutParams(context.dp(24), context.dp(24)).apply {
                    marginStart = context.dp(8)
                    marginEnd = context.dp(16)
                }
            },
            TextView(context).apply {
                tag = TITLE_TAG
                setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface))
                textSize = 16f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            },
            ImageButton(context).apply {
                tag = REMOVE_TAG
                setImageResource(R.drawable.ic_delete)
                val rippleValue = TypedValue()
                context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, rippleValue, true)
                setBackgroundResource(rippleValue.resourceId)
                layoutParams = LinearLayout.LayoutParams(context.dp(48), context.dp(48))
                visibility = View.GONE
            },
        )
    )
}

private fun ViewGroup.createAddRowView(): View {
    val context = context
    val accent = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary)
    return selectionDialogRow(
        listOf(
            MaterialCheckBox(context).apply {
                visibility = View.INVISIBLE
                isClickable = false
                isFocusable = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            },
            ImageView(context).apply {
                setImageResource(R.drawable.ic_add)
                setColorFilter(accent)
                layoutParams = LinearLayout.LayoutParams(context.dp(24), context.dp(24)).apply {
                    marginStart = context.dp(8)
                    marginEnd = context.dp(16)
                }
            },
            TextView(context).apply {
                tag = TITLE_TAG
                text = context.getString(R.string.highlight_colors_add_custom)
                setTextColor(accent)
                textSize = 16f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            },
        )
    )
}

private fun Context.dp(value: Int): Int {
    return (value * resources.displayMetrics.density).toInt()
}

private const val CHECKBOX_TAG = "checkbox"
private const val SWATCH_TAG = "swatch"
private const val TITLE_TAG = "title"
private const val REMOVE_TAG = "remove"
private const val VIEW_TYPE_COLOR = 0
private const val VIEW_TYPE_ADD = 1
private const val SWATCH_COLUMNS = 6
private const val HEX_DIGITS = 6
