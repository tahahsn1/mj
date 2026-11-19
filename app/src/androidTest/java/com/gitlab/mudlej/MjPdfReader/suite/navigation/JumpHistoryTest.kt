// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.suite.navigation

import com.gitlab.mudlej.MjPdfReader.suite.core.DurationCategory
import com.gitlab.mudlej.MjPdfReader.suite.core.TestDuration
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.suite.core.TestEnvironment
import com.gitlab.mudlej.MjPdfReader.suite.core.TestId
import com.gitlab.mudlej.MjPdfReader.suite.robot.ReaderRobot
import com.gitlab.mudlej.MjPdfReader.suite.rules.SuiteRules
import com.gitlab.mudlej.MjPdfReader.ui.reader.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@LargeTest
@RunWith(AndroidJUnit4::class)
@TestDuration(DurationCategory.SHORT)
class JumpHistoryTest {

    @get:Rule
    val rules = SuiteRules.standard()

    private val reader = ReaderRobot()
    private val navigation = NavigationRobot(reader)

    @Test
    @TestId("NAV-43")
    fun theNavigationControlsReadAsDisabledWithNoHistory() {
        launchNormal().use {
            navigation.awaitReady()
            reader.awaitPageIndex(0)

            navigation.openActionsDialog()
            assertTrue(
                "the Navigation History tile must be shown",
                navigation.isTilePresent(navigationHistoryLabel()),
            )
            assertTrue(
                "the Navigation History tile must stay tappable with no history",
                navigation.tileIsClickable(navigationHistoryLabel()),
            )
            navigation.tapTile(navigationHistoryLabel())
            NavigationSnackbar.awaitShown()

            assertFalse("Jump Back must be disabled with no history", NavigationSnackbar.isBackEnabled())
            assertFalse("Jump Forward must be disabled with no history", NavigationSnackbar.isForwardEnabled())
            assertFalse("the history list must be disabled with no history", NavigationSnackbar.isListEnabled())

            NavigationSnackbar.tapBack()

            assertTrue("tapping a disabled button must leave the controls open", NavigationSnackbar.isShown())
            assertEquals("tapping a disabled button must not move the reader", 0 as Int?, reader.readState().page)
            NavigationSnackbar.close()
        }
    }

    private fun navigationHistoryLabel(): String = TestEnvironment.targetContext.getString(R.string.navigation_history)

    private fun launchNormal(): ActivityScenario<MainActivity> =
        ActivityScenario.launch(ReaderRobot.viewIntent(NavigationFixtures.uri(NavigationFixtures.NORMAL)))
}
