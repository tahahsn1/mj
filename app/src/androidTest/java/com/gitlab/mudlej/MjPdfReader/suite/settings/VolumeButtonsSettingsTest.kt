// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.suite.settings

import android.animation.ValueAnimator
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.data.Preferences
import com.gitlab.mudlej.MjPdfReader.data.VolumeButtonsMode
import com.gitlab.mudlej.MjPdfReader.suite.core.DurationCategory
import com.gitlab.mudlej.MjPdfReader.suite.core.TestDuration
import com.gitlab.mudlej.MjPdfReader.suite.core.TestEnvironment
import com.gitlab.mudlej.MjPdfReader.suite.core.TestId
import com.gitlab.mudlej.MjPdfReader.suite.seed.SettingsSeeder
import com.gitlab.mudlej.MjPdfReader.ui.settings.SettingsPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@LargeTest
@RunWith(AndroidJUnit4::class)
@TestDuration(DurationCategory.SHORT)
class VolumeButtonsSettingsTest : SettingsTestCase() {

    private val title get() = SettingsStrings.of(R.string.volume_buttons_title)

    @Test
    @TestId("SET-102")
    fun theVolumeButtonsDialogShowsThreePreviewTilesInOneRowWithTheStoredChoiceSelected() {
        SettingsSeeder.seed(Preferences.turnPageByVolumeButtonsKey, true)
        launchSettingsOn(SettingsPage.CUSTOMIZE_CONTROLS).use {
            SettingsScreen.awaitRowSummaryIs(title, rowSummaryOf(VolumeButtonsMode.TURN_PAGES))

            VolumeButtonsDialogRobot.open(title)
            assertNull(
                "the picker commits on tap, so it offers no confirm button",
                SettingsDialog.buttonLabel(SettingsDialog.POSITIVE),
            )
            val tiles = VolumeButtonsDialogRobot.tiles()

            assertEquals("the tiles in order", VolumeButtonsMode.entries.map { it.name }, tiles.map { it.mode })
            assertEquals(
                "each tile is labelled with its choice",
                VolumeButtonsMode.entries.map { SettingsStrings.of(it.labelRes) },
                tiles.map { it.label },
            )
            assertEquals(
                "each tile carries its short summary",
                VolumeButtonsMode.entries.map { SettingsStrings.of(it.briefRes) },
                tiles.map { it.summary },
            )
            assertEquals(
                "a stored Turn Pages switch of an earlier version selects Turn Pages",
                listOf(VolumeButtonsMode.TURN_PAGES.name),
                VolumeButtonsDialogRobot.checkedModes(),
            )
            assertEquals("the tiles form one row", 1, tiles.map { it.bounds.top }.distinct().size)
            assertEquals("the tiles are equally tall", 1, tiles.map { it.bounds.height() }.distinct().size)
            tiles.forEach { assertFalse("the ${it.mode} texts are shown in full", it.textEllipsized) }

            val enabled = TestEnvironment.onMainThread { ValueAnimator.areAnimatorsEnabled() }
            assertEquals(
                "every preview animates only when animators are on",
                List(tiles.size) { enabled },
                tiles.map { it.animating },
            )
            val previews = VolumeButtonsDialogRobot.previews()

            SettingsDialog.cancel()
            VolumeButtonsDialogRobot.awaitGone()
            assertEquals(
                "no preview keeps animating after the dialog closes",
                List(previews.size) { false },
                TestEnvironment.onMainThread { previews.map { it.isAnimating } },
            )
            SettingsPrefs.awaitBoolean(Preferences.turnPageByVolumeButtonsKey, true)
        }
    }

    @Test
    @TestId("SET-103")
    @TestDuration(DurationCategory.NORMAL)
    fun pickingEachTileStoresBothSwitchesShowsItsSummaryAndResetTurnsTheButtonsOff() {
        launchSettingsOn(SettingsPage.CUSTOMIZE_CONTROLS).use {
            SettingsScreen.awaitRowSummaryIs(title, rowSummaryOf(VolumeButtonsMode.OFF))

            val stored = mapOf(
                VolumeButtonsMode.SCROLL_BY_SCREEN to (true to true),
                VolumeButtonsMode.TURN_PAGES to (true to false),
                VolumeButtonsMode.OFF to (false to false),
            )
            for ((mode, switches) in stored) {
                VolumeButtonsDialogRobot.open(title)
                VolumeButtonsDialogRobot.pick(mode)
                VolumeButtonsDialogRobot.awaitGone()

                SettingsPrefs.awaitBoolean(Preferences.turnPageByVolumeButtonsKey, switches.first)
                SettingsPrefs.awaitBoolean(Preferences.volumeButtonsScrollByScreenKey, switches.second)
                SettingsScreen.awaitRowSummaryIs(title, rowSummaryOf(mode))
            }

            VolumeButtonsDialogRobot.open(title)
            VolumeButtonsDialogRobot.pick(VolumeButtonsMode.SCROLL_BY_SCREEN)
            VolumeButtonsDialogRobot.awaitGone()
            VolumeButtonsDialogRobot.open(title)
            assertEquals(listOf(VolumeButtonsMode.SCROLL_BY_SCREEN.name), VolumeButtonsDialogRobot.checkedModes())
            SettingsDialog.reset()
            VolumeButtonsDialogRobot.awaitGone()

            SettingsPrefs.awaitBoolean(Preferences.turnPageByVolumeButtonsKey, false)
            SettingsPrefs.awaitBoolean(Preferences.volumeButtonsScrollByScreenKey, false)
            SettingsScreen.awaitRowSummaryIs(title, rowSummaryOf(VolumeButtonsMode.OFF))
        }
    }

    private fun rowSummaryOf(mode: VolumeButtonsMode): String =
        SettingsStrings.of(mode.labelRes) + "\n" + SettingsStrings.of(mode.briefRes)
}
