// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.home

import android.util.TypedValue
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.gitlab.mudlej.MjPdfReader.databinding.ItemHomeChipRowBinding
import com.google.android.material.chip.Chip

class LibraryChipRow(
    initial: ListFilter,
    private val onSelected: (ListFilter) -> Unit,
) : RecyclerView.Adapter<LibraryChipRow.ChipRowViewHolder>() {

    private var selected = initial

    fun show(filter: ListFilter) {
        if (selected == filter) return
        selected = filter
        notifyItemChanged(0, filter)
    }

    override fun getItemCount() = 1

    override fun getItemViewType(position: Int) = VIEW_TYPE

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChipRowViewHolder =
        ChipRowViewHolder(ItemHomeChipRowBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ChipRowViewHolder, position: Int) = holder.bind()

    override fun onBindViewHolder(holder: ChipRowViewHolder, position: Int, payloads: List<Any>) = holder.bind()

    inner class ChipRowViewHolder(binding: ItemHomeChipRowBinding) : RecyclerView.ViewHolder(binding.root) {
        private val chips = listOf(
            binding.chipAllFiles to ListFilter.ALL,
            binding.chipToRead to ListFilter.TO_READ,
            binding.chipReading to ListFilter.READING,
            binding.chipOnHold to ListFilter.ON_HOLD,
            binding.chipCompleted to ListFilter.COMPLETED,
            binding.chipAbandoned to ListFilter.ABANDONED,
        )

        private val baseTextSizes = chips.associate { (chip, _) -> chip to chip.textSize }
        private val lastWidths = mutableMapOf<Chip, Int>()

        init {
            chips.forEach { (chip, filter) ->
                chip.setOnClickListener {
                    selected = filter
                    bind()
                    onSelected(filter)
                }
            }
            itemView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                chips.forEach { (chip, _) -> fitLabel(chip) }
            }
        }

        private fun fitLabel(chip: Chip) {
            val baseTextSize = baseTextSizes[chip] ?: return
            if (lastWidths[chip] == chip.width) return
            lastWidths[chip] = chip.width
            if (chip.textSize != baseTextSize) chip.setTextSize(TypedValue.COMPLEX_UNIT_PX, baseTextSize)
            fitChipLabel(chip, baseTextSize)
        }

        fun bind() {
            chips.forEach { (chip, filter) -> chip.isChecked = filter == selected }
        }
    }

    companion object {
        private const val VIEW_TYPE = 9001
    }
}
