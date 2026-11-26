// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.suite.view

import android.content.pm.ActivityInfo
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
import com.gitlab.mudlej.MjPdfReader.ui.reader.controls.FullscreenMemorySession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@LargeTest
@RunWith(AndroidJUnit4::class)
@TestDuration(DurationCategory.NORMAL)
class FullscreenMemoryTest : ViewTestCase() {

    @Test
    @TestId("VIEW-65")
    fun restoreBringsBackTheLocksSavedOnTheLastExit() {
        seedLongOverlayDelay()
        openReader()
        lockZoomAndHorizontalThenExit()
        assertEquals(true, SettingsSeeder.preferences.all[Preferences.savedFullscreenZoomLockKey])
        assertEquals(true, SettingsSeeder.preferences.all[Preferences.savedFullscreenHorizontalLockKey])

        enterFullscreen()
        Snackbars.awaitText(locksPrompt())
        tapFullscreenMemoryButton(R.id.fullscreen_memory_restore)

        Snackbars.awaitGone()
        reader.awaitState("the zoom lock and the horizontal lock are back") {
            it.zoomLocked == true && it.horizontalSwipeLocked == true
        }
        revealOverlay()
        assertTrue("the zoom lock button reports checked", ViewUi.isChecked(R.id.toggleZoomLockButton))
        assertTrue("the horizontal lock button reports checked", ViewUi.isChecked(R.id.toggleHorizontalSwipeButton))
    }

    @Test
    @TestId("VIEW-66")
    @TestDuration(DurationCategory.SHORT)
    fun startFreshClearsTheSavedConfigurationAndKeepsTheDefaults() {
        seedLongOverlayDelay()
        openReader()
        lockZoomAndHorizontalThenExit()

        enterFullscreen()
        Snackbars.awaitText(locksPrompt())
        tapFullscreenMemoryButton(R.id.fullscreen_memory_start_fresh)

        Snackbars.awaitGone()
        val state = state()
        assertEquals(false as Boolean?, state.zoomLocked)
        assertEquals(false as Boolean?, state.horizontalSwipeLocked)
        assertNoSavedConfiguration()

        exitFullscreenFromOverlay()
        enterFullscreen()
        Snackbars.assertNoneWithin()
    }

    @Test
    @TestId("VIEW-67")
    fun hideForThisSessionSuppressesTheBarUntilANewSessionWithoutClearing() {
        seedLongOverlayDelay()
        openReader()
        lockZoomAndHorizontalThenExit()

        enterFullscreen()
        Snackbars.awaitText(locksPrompt())
        tapFullscreenMemoryButton(R.id.fullscreen_memory_hide_for_session)
        Snackbars.awaitGone()

        exitFullscreenFromOverlay()
        assertEquals(true, SettingsSeeder.preferences.all[Preferences.savedFullscreenZoomLockKey])
        assertEquals(true, SettingsSeeder.preferences.all[Preferences.savedFullscreenHorizontalLockKey])
        enterFullscreen()
        Snackbars.assertNoneWithin()

        exitFullscreenFromOverlay()
        TestEnvironment.onMainThread { FullscreenMemorySession.current = FullscreenMemorySession() }
        enterFullscreen()
        Snackbars.awaitText(locksPrompt())
    }

    @Test
    @TestId("VIEW-68")
    fun withTheSettingOffNothingIsSavedAndNoBarIsShown() {
        SettingsSeeder.seedAll(
            mapOf(
                Preferences.rememberFullscreenSettingsKey to false,
                Preferences.savedFullscreenZoomLockKey to true,
            )
        )
        seedLongOverlayDelay()
        openReader()

        enterFullscreen()
        Snackbars.assertNoneWithin()
        assertNoSavedConfiguration()

        revealOverlay()
        tapOverlayButton(R.id.toggleZoomLockButton)
        reader.awaitState("the viewer reports the zoom lock") { it.zoomLocked == true }
        tapOverlayButton(R.id.exitFullScreenButton)
        ViewUi.awaitActionBar(showing = true)
        assertNoSavedConfiguration()

        enterFullscreen()
        Snackbars.assertNoneWithin()
    }

    @Test
    @TestId("VIEW-69")
    @TestDuration(DurationCategory.SHORT)
    fun noBarIsShownWithoutASavedConfiguration() {
        seedLongOverlayDelay()
        openReader()

        enterFullscreen()
        Snackbars.assertNoneWithin()

        exitFullscreenFromOverlay()
        assertNoSavedConfiguration()
        enterFullscreen()
        Snackbars.assertNoneWithin()
    }

    @Test
    @TestId("VIEW-70")
    fun leavingTheReaderInFullscreenSavesAndTheNextEntryOffersIt() {
        seedLongOverlayDelay()
        val file = openReader()
        enterFullscreenWithOverlay()
        tapOverlayButton(R.id.toggleZoomLockButton)
        reader.awaitState("the viewer reports the zoom lock") { it.zoomLocked == true }

        finishReader()
        Await.untilPreference(Preferences.savedFullscreenZoomLockKey) { it == true }
        launchAt(file)
        assertFalse("a relaunch must not apply the saved lock by itself", state().zoomLocked == true)

        enterFullscreen()
        Snackbars.awaitText(prompt(R.string.zoom_lock))
    }

    @Test
    @TestId("VIEW-71")
    fun theExitTipComesFirstAndTheBarFollowsWhenItCloses() {
        SettingsSeeder.remove(Preferences.showExitFullscreenTipKey)
        SettingsSeeder.seed(Preferences.savedFullscreenZoomLockKey, true)
        seedLongOverlayDelay()
        openReader()

        enterFullscreen()
        awaitDialogWithTitle(R.string.exit_fullscreen_title)
        assertEquals("no bar may show under the exit tip", null, Snackbars.currentText())

        tapDialogNegative()
        awaitDialogWithTitleGone(R.string.exit_fullscreen_title)
        Snackbars.awaitText(prompt(R.string.zoom_lock))
    }

    @Test
    @TestId("VIEW-72")
    fun restoreBringsBackTheRotationLockAndTheBrightness() {
        SettingsSeeder.seedAll(
            mapOf(
                Preferences.savedFullscreenRotationLockKey to "LANDSCAPE",
                Preferences.savedFullscreenBrightnessKey to SAVED_BRIGHTNESS,
            )
        )
        seedLongOverlayDelay()
        openReader()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, ViewUi.requestedOrientation())

        enterFullscreen()
        Snackbars.awaitText(prompt(R.string.fullscreen_memory_rotation_lock, R.string.brightness))
        tapFullscreenMemoryButton(R.id.fullscreen_memory_restore)

        Await.untilValue("the reader requests landscape", read = { ViewUi.requestedOrientation() }) {
            it == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        Await.untilValue("the window carries the saved brightness", read = { ViewUi.screenBrightness() }) {
            it == SAVED_BRIGHTNESS
        }
    }

    private fun lockZoomAndHorizontalThenExit() {
        enterFullscreenWithOverlay()
        tapOverlayButton(R.id.toggleZoomLockButton)
        reader.awaitState("the viewer reports the zoom lock") { it.zoomLocked == true }
        tapOverlayButton(R.id.toggleHorizontalSwipeButton)
        reader.awaitState("the viewer reports the horizontal swipe lock") { it.horizontalSwipeLocked == true }
        tapOverlayButton(R.id.exitFullScreenButton)
        ViewUi.awaitActionBar(showing = true)
        val released = state()
        assertEquals("exit still releases the zoom lock", false as Boolean?, released.zoomLocked)
        assertEquals("exit still releases the horizontal lock", false as Boolean?, released.horizontalSwipeLocked)
    }

    private fun assertNoSavedConfiguration() {
        val held = SettingsSeeder.preferences.all.keys.filter { it in SAVED_KEYS }
        assertTrue("no saved fullscreen configuration may remain, but the store holds $held", held.isEmpty())
    }

    private fun locksPrompt(): String = prompt(R.string.zoom_lock, R.string.horizontal_lock_action)

    private fun prompt(vararg names: Int): String = ViewUi.string(
        R.string.fullscreen_memory_restore_prompt,
        names.joinToString(ViewUi.string(R.string.fullscreen_memory_item_separator)) { ViewUi.string(it) },
    )

    private companion object {
        const val SAVED_BRIGHTNESS = 0.2f
        val SAVED_KEYS = setOf(
            Preferences.savedFullscreenZoomLockKey,
            Preferences.savedFullscreenHorizontalLockKey,
            Preferences.savedFullscreenRotationLockKey,
            Preferences.savedFullscreenBrightnessKey,
        )
    }
}
