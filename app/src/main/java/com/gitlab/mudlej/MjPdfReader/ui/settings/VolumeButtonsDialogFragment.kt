// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.settings

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.TextView
import androidx.fragment.app.DialogFragment
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.data.Preferences
import com.gitlab.mudlej.MjPdfReader.data.VolumeButtonsMode
import com.gitlab.mudlej.MjPdfReader.data.getVolumeButtonsMode
import com.gitlab.mudlej.MjPdfReader.data.setVolumeButtonsMode
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlin.math.min

class VolumeButtonsDialogFragment : DialogFragment() {

    private val preferences: Preferences
        get() = Preferences(PreferenceManager.getDefaultSharedPreferences(requireContext().applicationContext))

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val builder = MaterialAlertDialogBuilder(requireContext())
        val context = builder.context
        val grid = LayoutInflater.from(context).inflate(R.layout.dialog_volume_buttons, null) as RecyclerView
        grid.layoutManager = GridLayoutManager(context, VolumeButtonsMode.entries.size)
        grid.adapter = ModeAdapter(VolumeButtonsMode.entries, preferences.getVolumeButtonsMode(), ::choose)
        return builder
            .setTitle(R.string.volume_buttons_title)
            .setView(grid)
            .setNegativeButton(R.string.cancel, null)
            .setNeutralButton(R.string.reset) { _, _ -> apply(VolumeButtonsMode.OFF) }
            .create()
    }

    override fun onStart() {
        super.onStart()
        val window = dialog?.window ?: return
        val maxWidth = resources.getDimensionPixelSize(R.dimen.reading_mode_dialog_max_width)
        window.setLayout(min(maxWidth, resources.displayMetrics.widthPixels), WindowManager.LayoutParams.WRAP_CONTENT)
    }

    private fun choose(mode: VolumeButtonsMode) {
        apply(mode)
        dismiss()
    }

    private fun apply(mode: VolumeButtonsMode) {
        preferences.setVolumeButtonsMode(mode)
        (parentFragment as? SettingsFragment)?.refreshPreferences()
    }

    private class ModeAdapter(
        private val modes: List<VolumeButtonsMode>,
        private val selected: VolumeButtonsMode,
        private val onChosen: (VolumeButtonsMode) -> Unit,
    ) : RecyclerView.Adapter<ModeAdapter.ModeViewHolder>() {

        class ModeViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val card: MaterialCardView = view as MaterialCardView
            val preview: VolumeButtonsPreviewView = view.findViewById(R.id.volumeButtonsPreview)
            val label: TextView = view.findViewById(R.id.volumeButtonsLabel)
            val summary: TextView = view.findViewById(R.id.volumeButtonsSummary)
        }

        override fun getItemCount(): Int = modes.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ModeViewHolder =
            ModeViewHolder(LayoutInflater.from(parent.context).inflate(R.layout.item_volume_buttons_mode, parent, false))

        override fun onBindViewHolder(holder: ModeViewHolder, position: Int) {
            val mode = modes[position]
            holder.preview.mode = mode
            holder.label.setText(mode.labelRes)
            holder.summary.setText(mode.briefRes)
            holder.card.tag = mode.name
            holder.card.isChecked = mode == selected
            holder.card.setOnClickListener { onChosen(mode) }
        }
    }

    companion object {
        const val TAG = "volumeButtonsDialog"
    }
}
