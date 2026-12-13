// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.home

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.core.io.appDateFormatter
import com.gitlab.mudlej.MjPdfReader.core.ui.ListGroupAdapter
import com.gitlab.mudlej.MjPdfReader.data.entity.PdfRecord
import com.gitlab.mudlej.MjPdfReader.databinding.RowHiddenBookBinding
import com.gitlab.mudlej.MjPdfReader.ui.history.ReadingHistoryAdapter
import com.google.android.material.listitem.ListItemViewHolder
import java.time.LocalDateTime

class HiddenBooksAdapter(
    private val onOpenClicked: (PdfRecord) -> Unit,
    private val onShowClicked: (PdfRecord) -> Unit,
) : ListGroupAdapter<PdfRecord, HiddenBooksAdapter.ViewHolder>(RecordDiff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = RowHiddenBookBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun bindRow(holder: ViewHolder, item: PdfRecord) {
        holder.bind(item)
    }

    inner class ViewHolder(
        private val binding: RowHiddenBookBinding,
    ) : ListItemViewHolder(binding.root) {

        fun bind(record: PdfRecord) {
            val context = binding.root.context
            binding.hiddenBookTitle.text = ReadingHistoryAdapter.displayNameOf(record)

            val lastOpenedText = if (record.lastOpened == unsetDate) {
                context.getString(R.string.reading_history_never_opened)
            } else {
                context.getString(R.string.home_last_opened, record.lastOpened.format(appDateFormatter))
            }
            binding.hiddenBookSubtitle.text = if (record.length > 0) {
                val pageText = context.getString(R.string.page_x_of_y, record.pageNumber + 1, record.length)
                "$lastOpenedText · $pageText"
            } else {
                lastOpenedText
            }

            binding.hiddenBookCard.setOnClickListener { onOpenClicked(record) }
            binding.hiddenBookShow.setOnClickListener { onShowClicked(record) }
        }
    }

    companion object {
        private val unsetDate = LocalDateTime.parse(PdfRecord.UNSET_DATE)

        private object RecordDiff : DiffUtil.ItemCallback<PdfRecord>() {
            override fun areItemsTheSame(oldItem: PdfRecord, newItem: PdfRecord): Boolean {
                return oldItem.hash == newItem.hash
            }

            override fun areContentsTheSame(oldItem: PdfRecord, newItem: PdfRecord): Boolean {
                return oldItem == newItem
            }
        }
    }
}
