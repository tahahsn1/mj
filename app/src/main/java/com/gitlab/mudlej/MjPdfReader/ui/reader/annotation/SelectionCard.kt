// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.annotation

import android.app.Activity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.constraintlayout.widget.ConstraintLayout
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.core.ui.showSwatchColor
import com.gitlab.mudlej.MjPdfReader.databinding.ActivityMainBinding
import com.gitlab.mudlej.MjPdfReader.databinding.ItemColorSwatchBinding
import com.gitlab.mudlej.MjPdfReader.ui.settings.formatHexColor

internal data class SelectionCardState(
    val visible: Boolean = false,
    val atTop: Boolean = false,
    val copy: Boolean = true,
    val share: Boolean = true,
    val searchWeb: Boolean = true,
    val note: Boolean = true,
    val translate: Boolean = true,
    val readAloud: Boolean = true,
    val delete: Boolean = false,
    val discard: Boolean = true,
    val style: Boolean = true,
    val swatches: Boolean = true,
    val underline: Boolean = false,
    val hasNote: Boolean = false,
    val hasLink: Boolean = false,
    val activeColor: Int? = null,
) {
    fun shape(): List<Boolean> =
        listOf(visible, copy, share, searchWeb, note, translate, readAloud, delete, discard, style, swatches)
}

internal class SelectionCard(
    private val activity: Activity,
    private val binding: ActivityMainBinding,
    private val onPlacementChanged: () -> Unit,
) {
    var state = SelectionCardState()
        private set
    private var rendered: SelectionCardState? = null
    private val swatchIds = mutableListOf<Int>()
    private val swatchColors = mutableMapOf<Int, Int>()

    fun rebuildSwatches(colors: List<Int>, onColorPicked: (Int) -> Unit) {
        val container = binding.textSelectionActionContent
        val inflater = LayoutInflater.from(container.context)
        swatchIds.forEach { id -> container.findViewById<View>(id)?.let(container::removeView) }
        swatchIds.clear()
        swatchColors.clear()
        colors.forEach { color ->
            val swatch = ItemColorSwatchBinding.inflate(inflater, container, false)
            swatch.root.id = View.generateViewId()
            swatch.swatchColor.showSwatchColor(color)
            swatch.root.setOnClickListener { onColorPicked(color) }
            container.addView(swatch.root)
            swatchIds.add(swatch.root.id)
            swatchColors[swatch.root.id] = color
        }
        binding.textSelectionSwatchFlow.referencedIds =
            (listOf(binding.textSelectionStyleButton.id) + swatchIds).toIntArray()
        rendered = null
        render(state)
    }

    fun render(next: SelectionCardState) {
        val previous = rendered
        state = next
        if (previous == next) {
            return
        }
        rendered = next
        fun <T> changed(read: (SelectionCardState) -> T): Boolean = previous == null || read(previous) != read(next)

        if (changed { it.copy }) binding.textSelectionCopyButton.visibility = visibilityOf(next.copy)
        if (changed { it.share }) binding.textSelectionShareButton.visibility = visibilityOf(next.share)
        if (changed { it.searchWeb }) binding.textSelectionSearchWebButton.visibility = visibilityOf(next.searchWeb)
        if (changed { it.note }) binding.textSelectionNoteButton.visibility = visibilityOf(next.note)
        if (changed { it.translate }) binding.textSelectionTranslateButton.visibility = visibilityOf(next.translate)
        if (changed { it.readAloud }) binding.textSelectionReadAloudButton.visibility = visibilityOf(next.readAloud)
        if (changed { it.delete }) binding.textSelectionDeleteHighlightButton.visibility = visibilityOf(next.delete)
        if (changed { it.discard }) binding.textSelectionDiscardButton.visibility = visibilityOf(next.discard)
        if (changed { it.style }) binding.textSelectionStyleButton.visibility = visibilityOf(next.style)
        if (changed { it.swatches }) {
            swatchIds.forEach { id -> swatch(id)?.visibility = visibilityOf(next.swatches) }
        }
        if (changed { it.underline }) showStyle(next.underline)
        if (changed { it.hasNote }) showNoteButton(next.hasNote)
        if (changed { it.hasLink }) showSearchWebButton(next.hasLink)
        if (changed { it.activeColor }) markActiveSwatch(next.activeColor)

        val card = binding.textSelectionActionCard
        if (changed { it.atTop } || (next.visible && changed { it.visible })) {
            val params = card.layoutParams as ConstraintLayout.LayoutParams
            params.width = ViewGroup.LayoutParams.WRAP_CONTENT
            params.verticalBias = if (next.atTop) 0f else 1f
            card.layoutParams = params
        }
        if (changed { it.visible }) card.visibility = visibilityOf(next.visible)

        if (previous == null) {
            if (next.visible) settle()
        } else if (previous.shape() != next.shape()) {
            if (next.visible) settle() else onPlacementChanged()
        } else if (previous.atTop != next.atTop) {
            onPlacementChanged()
        }
    }

    fun settle() {
        val card = binding.textSelectionActionCard
        card.requestLayout()
        card.invalidate()
        binding.root.invalidate()
        card.post {
            card.requestLayout()
            card.invalidate()
            binding.root.invalidate()
            onPlacementChanged()
        }
    }

    private fun visibilityOf(shown: Boolean): Int = if (shown) View.VISIBLE else View.GONE

    private fun swatch(id: Int): View? = binding.textSelectionActionContent.findViewById(id)

    private fun showStyle(underline: Boolean) {
        val button = binding.textSelectionStyleButton
        button.setIconResource(if (underline) R.drawable.ic_style_underline else R.drawable.ic_style_highlight)
        button.contentDescription = activity.getString(
            if (underline) R.string.annotation_style_underline else R.string.annotation_style_highlight
        )
        swatchIds.forEach { id ->
            val view = swatch(id) ?: return@forEach
            val color = swatchColors[id] ?: return@forEach
            val palette = HighlightPalette.fromColor(color)
            view.contentDescription = when {
                underline -> activity.getString(
                    R.string.underline_color,
                    palette?.let { activity.getString(it.nameRes) } ?: formatHexColor(color),
                )
                palette != null -> activity.getString(palette.labelRes)
                else -> activity.getString(R.string.highlight_custom, formatHexColor(color))
            }
        }
    }

    private fun showNoteButton(hasNote: Boolean) {
        val button = binding.textSelectionNoteButton
        button.setIconResource(if (hasNote) R.drawable.ic_comment else R.drawable.ic_comment_add)
        button.contentDescription = activity.getString(if (hasNote) R.string.view_note else R.string.add_note)
    }

    private fun showSearchWebButton(hasLink: Boolean) {
        val button = binding.textSelectionSearchWebButton
        button.setIconResource(if (hasLink) R.drawable.ic_link else R.drawable.ic_web)
        button.contentDescription = activity.getString(if (hasLink) R.string.open_link else R.string.search_web)
    }

    private fun markActiveSwatch(active: Int?) {
        swatchIds.forEach { id ->
            val color = swatchColors[id]
            swatch(id)?.isSelected = active != null && color != null && color and RGB_MASK == active and RGB_MASK
        }
    }
}

private const val RGB_MASK = 0xFFFFFF
