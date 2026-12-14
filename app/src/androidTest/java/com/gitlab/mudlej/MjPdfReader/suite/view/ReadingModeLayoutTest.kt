// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.suite.view

import android.content.res.Configuration
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.data.Preferences
import com.gitlab.mudlej.MjPdfReader.suite.core.Await
import com.gitlab.mudlej.MjPdfReader.suite.core.DurationCategory
import com.gitlab.mudlej.MjPdfReader.suite.core.Snackbars
import com.gitlab.mudlej.MjPdfReader.suite.core.TestDuration
import com.gitlab.mudlej.MjPdfReader.suite.core.TestEnvironment
import com.gitlab.mudlej.MjPdfReader.suite.core.TestId
import com.gitlab.mudlej.MjPdfReader.suite.seed.SettingsSeeder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@LargeTest
@RunWith(AndroidJUnit4::class)
@TestDuration(DurationCategory.NORMAL)
class ReadingModeLayoutTest : ViewTestCase() {

    @Test
    @TestId("VIEW-82")
    fun autoScrollInSinglePageModeTurnsPagesAndKeepsEachOneInPlace() {
        SettingsSeeder.seedReadingMode(singlePage = true, horizontalScroll = false, dualPage = false)
        SettingsSeeder.seed(Preferences.scrollSpeedKey, FAST_SPEED)
        seedLongOverlayDelay()
        openReader()
        openAutoScrollControls()
        val before = state()
        assertEquals("the reader must start on the first page", 0 as Int?, before.page)

        tapOverlayButton(R.id.toggleAutoScrollButton)

        reader.awaitState("auto scroll turns to the third page", PAGE_TURN_TIMEOUT_MS) { (it.page ?: 0) >= 2 }
        tapOverlayButton(R.id.toggleAutoScrollButton)
        Await.until("auto scroll is paused") { state().autoScrolling == false }
        val after = state()
        assertTrue(
            "a page that fits the screen must not move down, from ${before.offsetY} to ${after.offsetY}",
            abs(after.offsetY!! - before.offsetY!!) <= OFFSET_TOLERANCE_PX,
        )
        assertTrue(
            "the page must stay on its snap position, off by ${after.snapDelta}",
            abs(after.snapDelta ?: 0f) <= OFFSET_TOLERANCE_PX,
        )
    }

    @Test
    @TestId("VIEW-83")
    @TestDuration(DurationCategory.SHORT)
    fun theInfoCardStaysAboveTheScrollHandleInAHorizontalLayout() {
        SettingsSeeder.seedReadingMode(singlePage = false, horizontalScroll = true, dualPage = false)
        seedLongOverlayDelay()
        openReader()

        enterFullscreenWithOverlay()

        ViewUi.awaitVisibility(R.id.fullScreenInfoLayout, View.VISIBLE)
        Await.until("the info card ends above the scroll handle") {
            ViewUi.boundsOnScreen(R.id.fullScreenInfoLayout).bottom <= ViewUi.scrollHandleBoundsOnScreen().top
        }
    }

    @Test
    @TestId("VIEW-84")
    fun theRestorePromptLeavesTheAutoScrollControlsInView() {
        seedLongOverlayDelay()
        openReader()
        openAutoScrollControls()
        tapOverlayButton(R.id.exitFullScreenButton)
        ViewUi.awaitActionBar(showing = true)

        enterFullscreen()
        Snackbars.awaitText(ViewUi.string(R.string.fullscreen_memory_restore_prompt).format(ViewUi.string(R.string.auto_scroll)))
        revealOverlay()
        tapOverlayButton(R.id.autoScrollButton)
        ViewUi.awaitVisibility(R.id.autoScrollLayout, View.VISIBLE)

        Await.until("the auto scroll controls and the info card end above the restore prompt") {
            val promptTop = ViewUi.boundsOnScreen(R.id.fullscreen_memory_hide_for_session).top
            ViewUi.boundsOnScreen(R.id.autoScrollLayout).bottom <= promptTop &&
                ViewUi.boundsOnScreen(R.id.fullScreenInfoLayout).bottom <= promptTop &&
                ViewUi.boundsOnScreen(R.id.fullScreenButtonsLayout).bottom <= promptTop
        }
    }

    @Test
    @TestId("VIEW-85")
    fun aHorizontalLayoutTurnedToLandscapeShowsThePageTopAndZoomsOutToAWholePage() {
        SettingsSeeder.seedReadingMode(singlePage = false, horizontalScroll = true, dualPage = false)
        openReader()
        try {
            TestEnvironment.uiDevice.setOrientationLeft()
            Await.untilValue(
                condition = "the reader turns to landscape",
                timeoutMs = Await.LONG_TIMEOUT_MS,
                read = { ViewUi.configurationOrientation() },
            ) { it == Configuration.ORIENTATION_LANDSCAPE }
            val turned = settledFullQuality()

            assertTrue(
                "the page must be taller than the landscape screen for this check, " +
                    "${turned.maxPageHeight} in ${turned.viewHeight}",
                turned.maxPageHeight!! > turned.viewHeight!!,
            )
            assertEquals("the page must show its top after the turn", 0f, turned.offsetY!!, OFFSET_TOLERANCE_PX)
            assertTrue(
                "the smallest zoom ${turned.minZoom} must fit a whole page of ${turned.maxPageHeight} in ${turned.viewHeight}",
                turned.minZoom!! * turned.maxPageHeight!! <= turned.viewHeight!! + OFFSET_TOLERANCE_PX + turned.maxPageHeight!! * ZOOM_READOUT_STEP,
            )
        } finally {
            TestEnvironment.uiDevice.setOrientationNatural()
            TestEnvironment.uiDevice.unfreezeRotation()
        }
    }

    private fun openAutoScrollControls() {
        enterFullscreenWithOverlay()
        tapOverlayButton(R.id.autoScrollButton)
        ViewUi.awaitVisibility(R.id.autoScrollLayout, View.VISIBLE)
    }

    private companion object {
        const val FAST_SPEED = 120
        const val PAGE_TURN_TIMEOUT_MS = 30_000L
        const val OFFSET_TOLERANCE_PX = 1f
        const val ZOOM_READOUT_STEP = 0.001f
    }
}
