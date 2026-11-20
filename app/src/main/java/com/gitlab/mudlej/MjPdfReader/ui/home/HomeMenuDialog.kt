// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.home

import android.content.Intent
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.data.Preferences
import com.gitlab.mudlej.MjPdfReader.databinding.DialogHomeMenuBinding
import com.gitlab.mudlej.MjPdfReader.ui.about.AboutActivity
import com.gitlab.mudlej.MjPdfReader.ui.reader.MainActivity
import com.gitlab.mudlej.MjPdfReader.ui.settings.SettingsActivity
import com.gitlab.mudlej.MjPdfReader.core.ui.SegmentedButtonStyler
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class HomeMenuDialog(
    private val activity: AppCompatActivity,
    private val pref: Preferences,
    private val currentTab: () -> HomeTab,
    private val onViewModeChanged: () -> Unit,
    private val onGridSizeChanged: () -> Unit,
    private val onSortChanged: () -> Unit,
    private val onLibraryFilterChanged: () -> Unit,
    private val onFolderModeChanged: () -> Unit,
    private val onShowStats: () -> Unit,
    private val hasFullAccess: () -> Boolean,
    private val onScanLocations: () -> Unit,
    private val onFullRescan: () -> Unit,
) {

    fun show() {
        val binding = DialogHomeMenuBinding.inflate(activity.layoutInflater)
        val dialog = MaterialAlertDialogBuilder(activity)
            .setView(binding.root)
            .create()

        val tab = currentTab()
        binding.librarySection.visibility =
            if (tab == HomeTab.LIBRARY) View.VISIBLE else View.GONE
        binding.foldersSection.visibility =
            if (tab == HomeTab.FOLDERS) View.VISIBLE else View.GONE
        binding.sortSection.visibility =
            if (tab == HomeTab.RECENT) View.GONE else View.VISIBLE
        binding.libraryFilterSection.visibility =
            if (tab == HomeTab.LIBRARY) View.VISIBLE else View.GONE
        binding.menuDivider.visibility =
            if (tab == HomeTab.RECENT) View.GONE else View.VISIBLE

        bindViewMode(binding)
        bindGridSize(binding)
        bindSort(binding, tab)
        bindLibraryFilter(binding)
        bindFoldersMode(binding)
        updateGridSizeVisibility(binding)

        SegmentedButtonStyler.attach(binding.viewModeGroup)
        SegmentedButtonStyler.attach(binding.gridSizeGroup)
        SegmentedButtonStyler.attach(binding.foldersModeGroup)

        binding.settingsRow.setOnClickListener {
            dialog.dismiss()
            activity.startActivity(Intent(activity, SettingsActivity::class.java))
        }
        binding.aboutRow.setOnClickListener {
            dialog.dismiss()
            activity.startActivity(Intent(activity, AboutActivity::class.java))
        }
        binding.statsRow.setOnClickListener {
            dialog.dismiss()
            onShowStats()
        }
        binding.scanLocationsRow.visibility =
            if (hasFullAccess()) View.VISIBLE else View.GONE
        binding.scanLocationsRow.setOnClickListener {
            dialog.dismiss()
            onScanLocations()
        }
        binding.fullRescanRow.visibility =
            if (hasFullAccess() && pref.getScanMode() != ScanMode.NOT_CONFIGURED) View.VISIBLE else View.GONE
        binding.fullRescanRow.setOnClickListener {
            dialog.dismiss()
            onFullRescan()
        }
        binding.openOnlineRow.setOnClickListener {
            dialog.dismiss()
            val intent = Intent(activity, MainActivity::class.java)
            intent.putExtra(HomeActivity.EXTRA_OPEN_ONLINE_DIALOG, true)
            activity.startActivity(intent)
        }

        dialog.show()
    }

    private fun bindViewMode(binding: DialogHomeMenuBinding) {
        binding.viewModeGroup.check(
            when (pref.getHomeViewMode()) {
                HomeViewMode.GRID -> R.id.viewGridButton
                HomeViewMode.LIST -> R.id.viewListButton
            }
        )
        binding.viewModeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) {
                return@addOnButtonCheckedListener
            }
            val newMode = if (checkedId == R.id.viewListButton) HomeViewMode.LIST else HomeViewMode.GRID
            if (newMode != pref.getHomeViewMode()) {
                pref.setHomeViewMode(newMode)
                updateGridSizeVisibility(binding)
                onViewModeChanged()
            }
        }
    }

    private fun updateGridSizeVisibility(binding: DialogHomeMenuBinding) {
        binding.gridSizeSection.visibility =
            if (pref.getHomeViewMode() == HomeViewMode.GRID) View.VISIBLE else View.GONE
    }

    private fun bindGridSize(binding: DialogHomeMenuBinding) {
        binding.gridSizeGroup.check(
            when (pref.getHomeGridSize()) {
                HomeGridSize.SMALL -> R.id.gridSizeSmallButton
                HomeGridSize.MEDIUM -> R.id.gridSizeMediumButton
                HomeGridSize.LARGE -> R.id.gridSizeLargeButton
            }
        )
        binding.gridSizeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) {
                return@addOnButtonCheckedListener
            }
            val newSize = when (checkedId) {
                R.id.gridSizeSmallButton -> HomeGridSize.SMALL
                R.id.gridSizeLargeButton -> HomeGridSize.LARGE
                else -> HomeGridSize.MEDIUM
            }
            if (newSize != pref.getHomeGridSize()) {
                pref.setHomeGridSize(newSize)
                onGridSizeChanged()
            }
        }
    }

    private fun bindSort(binding: DialogHomeMenuBinding, tab: HomeTab) {
        if (tab == HomeTab.RECENT) return
        val folders = tab == HomeTab.FOLDERS
        val orders = listOf(
            HomeSortOrder.NAME, HomeSortOrder.LAST_OPENED, HomeSortOrder.DATE_MODIFIED,
            HomeSortOrder.SIZE, HomeSortOrder.PAGE_COUNT, HomeSortOrder.PROGRESS,
        )
        val labels = orders.map { activity.getString(sortLabel(it)) }
        fun current() = if (folders) pref.getHomeFolderSort() else pref.getHomeSort()
        fun reversed() = if (folders) pref.getHomeFolderSortReversed() else pref.getHomeSortReversed()
        fun store(order: HomeSortOrder, reversed: Boolean) {
            if (folders) {
                pref.setHomeFolderSort(order)
                pref.setHomeFolderSortReversed(reversed)
            } else {
                pref.setHomeSort(order)
                pref.setHomeSortReversed(reversed)
            }
        }
        fun show() {
            binding.sortDropdown.setText(labels[orders.indexOf(current())], false)
            val (natural, opposite) = directionLabels(current())
            binding.sortDirectionButton.setText(if (reversed()) opposite else natural)
        }

        binding.sortDropdown.setSimpleItems(labels.toTypedArray())
        show()
        binding.sortDropdown.setOnItemClickListener { _, _, position, _ ->
            val order = orders[position]
            if (order == current()) return@setOnItemClickListener
            store(order, reversed = false)
            show()
            onSortChanged()
        }
        binding.sortDirectionButton.setOnClickListener {
            store(current(), !reversed())
            show()
            onSortChanged()
        }
    }

    private fun sortLabel(order: HomeSortOrder): Int = when (order) {
        HomeSortOrder.NAME -> R.string.home_sort_name
        HomeSortOrder.LAST_OPENED -> R.string.home_sort_last_opened
        HomeSortOrder.DATE_MODIFIED -> R.string.home_sort_date_modified
        HomeSortOrder.SIZE -> R.string.home_sort_size
        HomeSortOrder.PAGE_COUNT -> R.string.home_sort_page_count
        HomeSortOrder.PROGRESS -> R.string.home_sort_progress
    }

    private fun bindLibraryFilter(binding: DialogHomeMenuBinding) {
        val filters = LibraryFilter.entries
        val labels = filters.map { activity.getString(it.labelRes) }
        binding.libraryFilterDropdown.setSimpleItems(labels.toTypedArray())
        binding.libraryFilterDropdown.setText(labels[filters.indexOf(pref.getLibraryFilter())], false)
        binding.libraryFilterDropdown.setOnItemClickListener { _, _, position, _ ->
            val filter = filters[position]
            if (filter == pref.getLibraryFilter()) return@setOnItemClickListener
            pref.setLibraryFilter(filter)
            onLibraryFilterChanged()
        }
    }

    private fun directionLabels(order: HomeSortOrder): Pair<Int, Int> = when (order) {
        HomeSortOrder.NAME -> R.string.home_sort_a_to_z to R.string.home_sort_z_to_a
        HomeSortOrder.LAST_OPENED, HomeSortOrder.DATE_MODIFIED ->
            R.string.home_sort_newest_first to R.string.home_sort_oldest_first
        HomeSortOrder.SIZE -> R.string.home_sort_largest_first to R.string.home_sort_smallest_first
        HomeSortOrder.PAGE_COUNT -> R.string.home_sort_most_pages to R.string.home_sort_fewest_pages
        HomeSortOrder.PROGRESS -> R.string.home_sort_most_read to R.string.home_sort_least_read
    }

    private fun bindFoldersMode(binding: DialogHomeMenuBinding) {
        binding.foldersModeGroup.check(
            if (pref.getHomeFolderFlat()) R.id.foldersFlatButton else R.id.foldersHierarchyButton
        )
        binding.foldersModeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) {
                return@addOnButtonCheckedListener
            }
            val flat = checkedId == R.id.foldersFlatButton
            if (flat != pref.getHomeFolderFlat()) {
                pref.setHomeFolderFlat(flat)
                onFolderModeChanged()
            }
        }
    }

}
