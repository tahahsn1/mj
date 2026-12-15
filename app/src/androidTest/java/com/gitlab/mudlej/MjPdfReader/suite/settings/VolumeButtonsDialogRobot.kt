// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.suite.settings

import android.graphics.Rect
import android.widget.TextView
import androidx.fragment.app.DialogFragment
import androidx.recyclerview.widget.RecyclerView
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.data.VolumeButtonsMode
import com.gitlab.mudlej.MjPdfReader.suite.core.Await
import com.gitlab.mudlej.MjPdfReader.suite.core.ConditionTimeoutException
import com.gitlab.mudlej.MjPdfReader.suite.core.TestEnvironment
import com.gitlab.mudlej.MjPdfReader.ui.settings.VolumeButtonsDialogFragment
import com.gitlab.mudlej.MjPdfReader.ui.settings.VolumeButtonsPreviewView
import com.google.android.material.card.MaterialCardView

data class VolumeButtonsTile(
    val mode: String,
    val label: String,
    val summary: String,
    val checked: Boolean,
    val bounds: Rect,
    val textEllipsized: Boolean,
    val animating: Boolean,
)

object VolumeButtonsDialogRobot {

    fun open(rowTitle: String, timeoutMs: Long = Await.DEFAULT_TIMEOUT_MS) {
        SettingsScreen.tapRow(rowTitle)
        Await.until("the Volume Buttons dialog shows its three tiles", timeoutMs) {
            TestEnvironment.onMainThread { gridOrNull()?.takeIf { it.childCount == VolumeButtonsMode.entries.size } != null }
        }
    }

    fun awaitGone(timeoutMs: Long = Await.DEFAULT_TIMEOUT_MS) {
        Await.until("the Volume Buttons dialog is gone", timeoutMs) {
            TestEnvironment.onMainThread { gridOrNull() == null }
        }
    }

    fun tiles(): List<VolumeButtonsTile> = TestEnvironment.onMainThread {
        val grid = gridOrNull() ?: throw ConditionTimeoutException("The Volume Buttons dialog is not showing")
        (0 until grid.childCount)
            .map { grid.getChildAt(it) as MaterialCardView }
            .sortedBy { grid.getChildAdapterPosition(it) }
            .map { card ->
                val label = card.findViewById<TextView>(R.id.volumeButtonsLabel)
                val summary = card.findViewById<TextView>(R.id.volumeButtonsSummary)
                VolumeButtonsTile(
                    mode = card.tag as String,
                    label = label.text.toString(),
                    summary = summary.text.toString(),
                    checked = card.isChecked,
                    bounds = boundsOf(card),
                    textEllipsized = listOf(label, summary).any { text ->
                        text.layout?.let { it.getEllipsisCount(it.lineCount - 1) > 0 } ?: false
                    },
                    animating = card.findViewById<VolumeButtonsPreviewView>(R.id.volumeButtonsPreview).isAnimating,
                )
            }
    }

    fun previews(): List<VolumeButtonsPreviewView> = TestEnvironment.onMainThread {
        val grid = gridOrNull() ?: throw ConditionTimeoutException("The Volume Buttons dialog is not showing")
        (0 until grid.childCount).map { grid.getChildAt(it).findViewById(R.id.volumeButtonsPreview) }
    }

    fun checkedModes(): List<String> = tiles().filter { it.checked }.map { it.mode }

    fun pick(mode: VolumeButtonsMode) {
        val tile = tiles().firstOrNull { it.mode == mode.name }
            ?: throw ConditionTimeoutException("The Volume Buttons dialog shows no ${mode.name} tile")
        TestEnvironment.uiDevice.click(tile.bounds.centerX(), tile.bounds.centerY())
        TestEnvironment.waitForIdleSync()
    }

    private fun gridOrNull(): RecyclerView? {
        val fragment = SettingsScreen.fragmentOrNull() ?: return null
        val dialog = fragment.childFragmentManager.findFragmentByTag(VolumeButtonsDialogFragment.TAG) as? DialogFragment
        return dialog?.dialog?.takeIf { it.isShowing }?.findViewById(R.id.volumeButtonsGrid)
    }

    private fun boundsOf(view: android.view.View): Rect {
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        return Rect(location[0], location[1], location[0] + view.width, location[1] + view.height)
    }
}
