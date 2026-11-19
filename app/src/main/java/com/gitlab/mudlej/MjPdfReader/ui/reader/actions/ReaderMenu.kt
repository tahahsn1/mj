// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.actions

import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.view.doOnPreDraw
import com.gitlab.mudlej.MjPdfReader.BuildConfig
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.ui.reader.MainActivity
import com.gitlab.mudlej.MjPdfReader.ui.reader.navigation.NavigationHistorySnackbar

private const val PREWARM_ICON_BATCH = 6

class ReaderMenu(
    private val activity: MainActivity,
    private val root: View,
    private val actionResolver: ConfigurableActionResolver,
    private val hasFile: () -> Boolean,
    private val openFullMenu: () -> Boolean,
    private val setOpenFullMenu: (Boolean) -> Unit,
    private val toggleSecondBar: () -> Unit,
) {

    private var iconsPrewarmed = false

    private val navigationHistorySnackbar by lazy {
        NavigationHistorySnackbar(
            root,
            canGoBack = { isAvailable(ConfigurableAction.NAV_BACK) },
            canGoForward = { isAvailable(ConfigurableAction.NAV_FORWARD) },
            canShowList = { isAvailable(ConfigurableAction.NAV_HISTORY) },
            goBack = { actionResolver.perform(ConfigurableAction.NAV_BACK.id) },
            goForward = { actionResolver.perform(ConfigurableAction.NAV_FORWARD.id) },
            showList = { actionResolver.perform(ConfigurableAction.NAV_HISTORY.id) },
        )
    }

    fun show() {
        val startMs = if (BuildConfig.DEBUG) SystemClock.uptimeMillis() else 0L
        val dialog = showReaderActionsDialog(activity, menuContent())
        if (BuildConfig.DEBUG) {
            dialog.window!!.decorView.doOnPreDraw {
                Log.d("MjPdfPerf", "menu open: ${SystemClock.uptimeMillis() - startMs}ms")
            }
        }
    }

    fun prewarmIcons() {
        if (iconsPrewarmed) {
            return
        }
        iconsPrewarmed = true
        val icons = menuContent().sections.flatMap { it.actions }.map { it.iconRes }.distinct()
        if (icons.isEmpty()) {
            return
        }
        var index = 0
        Looper.getMainLooper().queue.addIdleHandler {
            val end = minOf(index + PREWARM_ICON_BATCH, icons.size)
            while (index < end) {
                AppCompatResources.getDrawable(activity, icons[index])
                index++
            }
            index < icons.size
        }
    }

    private fun menuContent(): ReaderMenuContent {
        return ReaderMenuContent(
            sections = listOf(
                ReaderMenuSection(R.string.menu_section_read, readSection()),
                ReaderMenuSection(R.string.menu_section_view, viewSection()),
                ReaderMenuSection(R.string.menu_section_tools, toolsSection()),
                ReaderMenuSection(R.string.menu_section_file, fileSection()),
                ReaderMenuSection(R.string.menu_section_app, appSection()),
            ),
            quickActions = if (openFullMenu() || !hasFile()) emptyList() else quickSection(),
            onAlwaysOpenFull = { setOpenFullMenu(true) },
        )
    }

    private fun quickSection(): List<ReaderAction> {
        return listOfNotNull(
            action(ConfigurableAction.SEARCH),
            action(ConfigurableAction.GO_TO_PAGE),
            action(ConfigurableAction.TABLE_OF_CONTENTS),
            action(ConfigurableAction.SWITCH_THEME),
            action(ConfigurableAction.BOOKMARK_PAGE),
            action(ConfigurableAction.USER_BOOKMARKS),
            action(ConfigurableAction.USER_HIGHLIGHTS),
            action(ConfigurableAction.USER_NOTES),
            action(ConfigurableAction.ADD_SIGNATURE),
            action(ConfigurableAction.TEXT_MODE),
            action(ConfigurableAction.SHARE),
            action(ConfigurableAction.SETTINGS),
        )
    }

    private fun readSection(): List<ReaderAction> {
        return listOfNotNull(
            action(ConfigurableAction.SEARCH),
            action(ConfigurableAction.GO_TO_PAGE),
            action(ConfigurableAction.TABLE_OF_CONTENTS),
            historyAction(),
            action(ConfigurableAction.BOOKMARK_PAGE),
            action(ConfigurableAction.USER_BOOKMARKS),
            action(ConfigurableAction.USER_HIGHLIGHTS),
            action(ConfigurableAction.USER_NOTES),
        )
    }

    private fun viewSection(): List<ReaderAction> {
        return listOfNotNull(
            action(ConfigurableAction.SWITCH_THEME),
            action(ConfigurableAction.CROP_MARGINS),
            action(ConfigurableAction.TEXT_MODE),
            action(ConfigurableAction.FULLSCREEN),
            action(ConfigurableAction.READING_DIRECTION),
        )
    }

    private fun toolsSection(): List<ReaderAction> {
        return listOfNotNull(
            action(ConfigurableAction.SCREENSHOT),
            action(ConfigurableAction.EXTRACT_TEXT),
            action(ConfigurableAction.LINKS_IN_FILE),
            action(ConfigurableAction.ADD_SIGNATURE),
        )
    }

    private fun fileSection(): List<ReaderAction> {
        return listOfNotNull(
            action(ConfigurableAction.OPEN_LOCAL),
            action(ConfigurableAction.OPEN_ONLINE),
            action(ConfigurableAction.RELOAD),
            action(ConfigurableAction.FILE_METADATA),
            action(ConfigurableAction.SHARE),
            action(ConfigurableAction.SAVE_COPY),
            action(ConfigurableAction.PRINT),
            action(ConfigurableAction.ADD_TO_HOME_SCREEN),
        )
    }

    private fun appSection(): List<ReaderAction> {
        return listOfNotNull(
            action(ConfigurableAction.INCOGNITO),
            ReaderAction(R.string.toggle_shortcuts, R.drawable.ic_awesome, visible = hasFile()) {
                toggleSecondBar()
            },
            action(ConfigurableAction.SETTINGS),
            action(ConfigurableAction.ABOUT),
        )
    }

    private fun historyAction(): ReaderAction {
        return ReaderAction(R.string.navigation_history, R.drawable.ic_history, visible = hasFile()) {
            navigationHistorySnackbar.show()
        }
    }

    private fun isAvailable(action: ConfigurableAction): Boolean = actionResolver.action(action)?.visible == true

    private fun action(action: ConfigurableAction): ReaderAction? {
        val configuredAction = actionResolver.action(action) ?: return null
        return ReaderAction(
            configuredAction.titleRes,
            configuredAction.iconRes,
            visible = configuredAction.visible,
        ) {
            configuredAction.run()
        }
    }
}
