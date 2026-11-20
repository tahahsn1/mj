// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.tableofcontents

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.View
import android.view.ViewGroup
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.databinding.TableOfContentsRowItemBinding
import com.google.android.material.color.MaterialColors

class TableOfContentsViewHolder(
    private val binding: TableOfContentsRowItemBinding,
    private val tableOfContentsAdapter: TableOfContentsAdapter,
) : RecyclerView.ViewHolder(binding.root) {

    private val titleColor = color(com.google.android.material.R.attr.colorOnSurface)
    private val detailColor = color(com.google.android.material.R.attr.colorOnSurfaceVariant)
    private val chainColor = color(androidx.appcompat.R.attr.colorPrimary)
    private val currentFillColor = color(com.google.android.material.R.attr.colorSecondaryContainer)
    private val currentContentColor = color(com.google.android.material.R.attr.colorOnSecondaryContainer)
    private val matchFillColor = color(com.google.android.material.R.attr.colorTertiaryContainer)
    private val matchContentColor = color(com.google.android.material.R.attr.colorOnTertiaryContainer)

    fun bind(row: TableOfContentsRow) {
        val entry = row.entry

        indent(entry.level)

        val resolvable = entry.pageIdx >= 0
        val untitled = entry.title.isNullOrBlank() && resolvable
        val weight = if (entry.level == 0) TOP_LEVEL_TYPEFACE else Typeface.DEFAULT
        binding.bookmarkText.text = if (untitled) {
            itemView.context.getString(R.string.page) + " " + (entry.pageIdx + 1)
        } else {
            marked(entry.title, row.query)
        }
        binding.bookmarkText.setTypeface(weight, if (untitled) Typeface.ITALIC else Typeface.NORMAL)
        binding.bookmarkText.alpha = if (resolvable) 1f else UNRESOLVED_ENTRY_ALPHA
        binding.bookmarkPageNumber.text = if (resolvable) marked((entry.pageIdx + 1).toString(), row.query) else ""

        applyPlace(tableOfContentsAdapter.placeOf(row))

        val onClick = if (resolvable) {
            View.OnClickListener { tableOfContentsAdapter.bookmarkFunctions.onEntryClicked(entry) }
        } else {
            null
        }
        bindEntryClickTarget(binding.root, onClick)
        bindEntryClickTarget(binding.bookmarkText, onClick)
        bindEntryClickTarget(binding.bookmarkPageNumber, onClick)

        bindToggle(row)
    }

    private fun applyPlace(place: TableOfContentsPlace) {
        val fill = if (place == TableOfContentsPlace.CURRENT) currentFillColor else Color.TRANSPARENT
        val title = when (place) {
            TableOfContentsPlace.CURRENT -> currentContentColor
            TableOfContentsPlace.ANCESTOR -> chainColor
            TableOfContentsPlace.ELSEWHERE -> titleColor
        }
        val detail = when (place) {
            TableOfContentsPlace.CURRENT -> currentContentColor
            TableOfContentsPlace.ANCESTOR -> chainColor
            TableOfContentsPlace.ELSEWHERE -> detailColor
        }
        binding.root.setCardBackgroundColor(fill)
        binding.bookmarkText.setTextColor(title)
        binding.bookmarkPageNumber.setTextColor(detail)
        ImageViewCompat.setImageTintList(binding.toggleButton, ColorStateList.valueOf(detail))
    }

    private fun marked(text: String?, query: String?): CharSequence? {
        val range = matchRange(text, query) ?: return text
        return SpannableString(text).apply {
            setSpan(BackgroundColorSpan(matchFillColor), range.first, range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(ForegroundColorSpan(matchContentColor), range.first, range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(StyleSpan(Typeface.BOLD), range.first, range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun bindEntryClickTarget(target: View, listener: View.OnClickListener?) {
        target.setOnClickListener(listener)
        val actionable = listener != null
        target.isClickable = actionable
        target.isFocusable = actionable
    }

    private fun bindToggle(row: TableOfContentsRow) {
        val toggle = binding.toggleButton
        if (!row.expandable) {
            toggle.visibility = if (tableOfContentsAdapter.hasNestedEntries) View.VISIBLE else View.GONE
            toggle.setImageDrawable(null)
            toggle.setOnClickListener(null)
            toggle.isClickable = false
            return
        }

        toggle.visibility = View.VISIBLE
        toggle.setImageResource(
            if (row.expanded) R.drawable.ic_small_arrow_down else R.drawable.ic_small_arrow_right
        )

        if (tableOfContentsAdapter.isFiltering()) {
            toggle.setOnClickListener(null)
            toggle.isClickable = false
        } else {
            toggle.setOnClickListener { tableOfContentsAdapter.onToggleClicked(row.entry) }
        }
    }

    private fun indent(level: Int) {
        val step = itemView.resources.getDimensionPixelSize(R.dimen.bookmark_indent_step)
        val baseMargin = itemView.resources.getDimensionPixelSize(R.dimen.bookmark_card_horizontal_margin)
        val params = binding.root.layoutParams as ViewGroup.MarginLayoutParams
        params.marginStart = baseMargin + level * step
        params.marginEnd = baseMargin
        binding.root.layoutParams = params
    }

    private fun color(attr: Int): Int = MaterialColors.getColor(binding.root, attr)

    private companion object {
        const val UNRESOLVED_ENTRY_ALPHA = 0.5f
        val TOP_LEVEL_TYPEFACE: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
}
