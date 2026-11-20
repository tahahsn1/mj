// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.tableofcontents

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import com.gitlab.mudlej.MjPdfReader.R
import com.google.android.material.color.MaterialColors

class TableOfContentsSectionDecoration(
    recyclerView: RecyclerView,
    var showBorders: Boolean,
    private val rows: () -> List<TableOfContentsRow>,
) : RecyclerView.ItemDecoration() {

    private val resources = recyclerView.resources
    private val radius = resources.getDimension(R.dimen.table_of_contents_section_corner_radius)
    private val inset = resources.getDimensionPixelSize(R.dimen.table_of_contents_section_inset)
    private val gap = resources.getDimensionPixelSize(R.dimen.table_of_contents_section_gap)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = resources.getDimension(R.dimen.table_of_contents_section_stroke)
        color = MaterialColors.getColor(recyclerView, com.google.android.material.R.attr.colorOutlineVariant)
    }
    private val bounds = RectF()
    private var sectionRows: List<TableOfContentsRow> = emptyList()
    private var sections = TableOfContentsSections(sectionRows)

    private fun currentSections(): TableOfContentsSections {
        val current = rows()
        if (current !== sectionRows) {
            sectionRows = current
            sections = TableOfContentsSections(current)
        }
        return sections
    }

    override fun getItemOffsets(outRect: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
        val position = parent.getChildAdapterPosition(view)
        if (position == RecyclerView.NO_POSITION) return

        val sections = currentSections()
        if (sections.starts(position)) outRect.top = inset + if (position > 0) gap else 0
        if (sections.ends(position)) outRect.bottom = inset
    }

    override fun onDraw(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        if (!showBorders) return

        val sections = currentSections()
        val half = paint.strokeWidth / 2
        val left = parent.paddingLeft + half
        val right = parent.width - parent.paddingRight - half
        val beyond = radius * 2

        val shown = (0 until parent.childCount)
            .map { parent.getChildAt(it) }
            .map { parent.getChildAdapterPosition(it) to it }
            .filter { it.first != RecyclerView.NO_POSITION }
            .sortedBy { it.first }

        var top = 0f
        shown.forEachIndexed { index, (position, child) ->
            val opensRun = index == 0 || sections.starts(position)
            if (opensRun) {
                top = if (sections.starts(position)) child.top + child.translationY - inset else -beyond
            }
            val closesRun = index == shown.lastIndex || sections.ends(position)
            if (closesRun) {
                val bottom = if (sections.ends(position)) {
                    child.bottom + child.translationY + inset
                } else {
                    parent.height + beyond
                }
                bounds.set(left, top + half, right, bottom - half)
                canvas.drawRoundRect(bounds, radius, radius, paint)
            }
        }
    }
}
