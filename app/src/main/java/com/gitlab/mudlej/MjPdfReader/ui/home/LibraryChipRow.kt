// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.home

import com.gitlab.mudlej.MjPdfReader.databinding.ItemHomeChipRowBinding

class LibraryChipRow(
    binding: ItemHomeChipRowBinding,
    onSelected: (ListFilter) -> Unit,
) {
    private val chips = listOf(
        binding.chipAllFiles to ListFilter.ALL,
        binding.chipToRead to ListFilter.TO_READ,
        binding.chipReading to ListFilter.READING,
        binding.chipOnHold to ListFilter.ON_HOLD,
        binding.chipCompleted to ListFilter.COMPLETED,
        binding.chipAbandoned to ListFilter.ABANDONED,
    )

    init {
        chips.forEach { (chip, filter) ->
            chip.setOnClickListener {
                show(filter)
                onSelected(filter)
            }
        }
    }

    fun show(selected: ListFilter) {
        chips.forEach { (chip, filter) -> chip.isChecked = filter == selected }
    }
}
