// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.actions

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.Toast
import com.gitlab.mudlej.MjPdfReader.core.ui.toast
import com.gitlab.mudlej.MjPdfReader.data.Preferences
import com.gitlab.mudlej.MjPdfReader.databinding.ActivityMainBinding
import com.gitlab.mudlej.MjPdfReader.databinding.ItemReaderShortcutButtonBinding

class ShortcutBarController(
    private val context: Context,
    private val binding: ActivityMainBinding,
    private val preferences: Preferences,
    private val actionResolver: ConfigurableActionResolver,
    private val isFullScreen: () -> Boolean,
) {

    fun configure() {
        binding.secondBarLayout.removeAllViews()
        orderedSelectedShortcutBarActions(
            selectedIds = preferences.getShortcutBarActions(),
            actionOrder = preferences.getShortcutBarActionOrder(),
        )
            .forEach { action ->
                val configuredAction = actionResolver.action(action) ?: return@forEach
                if (configuredAction.visible) {
                    addButton(action, configuredAction)
                }
            }
        updateVisibility()
    }

    fun updateVisibility() {
        binding.secondBarScrollView.visibility = if (
            preferences.getSecondBarEnabled() && !isFullScreen() && binding.secondBarLayout.childCount > 0
        ) {
            View.VISIBLE
        } else {
            View.GONE
        }
    }

    private fun addButton(action: ConfigurableAction, configuredAction: ConfiguredAction) {
        val button = ItemReaderShortcutButtonBinding.inflate(
            LayoutInflater.from(context), binding.secondBarLayout, true,
        ).root
        button.setIconResource(configuredAction.iconRes)
        button.contentDescription = context.getString(configuredAction.titleRes)
        button.setOnClickListener { actionResolver.perform(action.id) }
        button.setOnLongClickListener {
            toast(context, configuredAction.titleRes, Toast.LENGTH_SHORT)
            true
        }
    }
}
