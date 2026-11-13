// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.suite.about

import android.content.Intent
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.test.uiautomator.UiDevice
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.core.PermissionManager
import com.gitlab.mudlej.MjPdfReader.suite.core.Await
import com.gitlab.mudlej.MjPdfReader.suite.core.Dialogs
import com.gitlab.mudlej.MjPdfReader.suite.core.DurationCategory
import com.gitlab.mudlej.MjPdfReader.suite.core.Screens
import com.gitlab.mudlej.MjPdfReader.suite.core.TestDuration
import com.gitlab.mudlej.MjPdfReader.suite.core.TestEnvironment
import com.gitlab.mudlej.MjPdfReader.suite.core.TestId
import com.gitlab.mudlej.MjPdfReader.suite.fixtures.Fixtures
import com.gitlab.mudlej.MjPdfReader.suite.robot.HomeRobot
import com.gitlab.mudlej.MjPdfReader.suite.robot.IntroRobot
import com.gitlab.mudlej.MjPdfReader.suite.rules.RealOnboarding
import com.gitlab.mudlej.MjPdfReader.suite.rules.SuiteRules
import com.gitlab.mudlej.MjPdfReader.ui.intro.MainIntroActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@LargeTest
@RealOnboarding
@RunWith(AndroidJUnit4::class)
@TestDuration(DurationCategory.SHORT)
class IntroAccessPageTest {
    @get:Rule
    val rules = SuiteRules.standard()

    private val home = HomeRobot()
    private val intro = IntroRobot()

    @After
    fun restoreAccessSimulation() {
        Fixtures.stopSimulatingAccess()
    }

    @Test
    @TestId("ABOUT-55")
    fun theAccessPageShowsTheButtonWithoutAccess() {
        Fixtures.simulateNoAllFilesAccess()
        openAccessPage()

        val page = intro.awaitSnapshot(ACCESS_PAGE)
        assertEquals("The third page must explain file access", string(R.string.intro_access_title), page.title?.toString())
        assertEquals("The four access explanations must appear in their intended order", listOf(
            R.string.intro_access_find,
            R.string.intro_access_recent,
            R.string.intro_access_without,
            R.string.intro_access_privacy,
        ).map(::string), page.featureTexts.map { it.toString() })
        assertAccessButtonIsOffered()
    }

    @Test
    @TestId("ABOUT-56")
    fun decliningTheRationaleKeepsTheAccessPageOptional() {
        Fixtures.simulateNoAllFilesAccess()
        openAccessPage()
        assertAccessButtonIsOffered()

        intro.tapPageAction()
        Dialogs.awaitDialogTitled(R.string.storage_permission_rationale_title)
        onView(withId(android.R.id.button2)).inRoot(isDialog())
            .check(matches(withText(R.string.storage_permission_not_now)))
        Dialogs.tapNegative()
        Dialogs.awaitDialogTitleGone(R.string.storage_permission_rationale_title)

        Screens.assertTopIs(MainIntroActivity::class.java)
        intro.awaitPage(ACCESS_PAGE, string(R.string.intro_access_title))
        assertAccessButtonIsOffered()
        assertFalse("Not now must leave file access denied", PermissionManager.hasFullAccess(TestEnvironment.targetContext))
    }

    @Test
    @TestId("ABOUT-57")
    fun theAccessPageAcknowledgesGrantedAccessAndNextAdvances() {
        Fixtures.ensureAllFilesAccess()
        openAccessPage()

        assertFalse("Granted access must hide the unnecessary request button", intro.actionButtonVisible(ACCESS_PAGE))
        assertTrue("Granted access must show its confirmation", intro.actionStateVisible(ACCESS_PAGE))
        assertEquals("The confirmation must read Access allowed", string(R.string.intro_access_allowed),
            intro.actionStateText(ACCESS_PAGE))

        intro.tapNext()
        intro.awaitPage(ACCESS_PAGE + 1, string(R.string.intro_reading_title))
        assertFalse("The next page must not inherit the recycled access button", intro.actionButtonVisible(ACCESS_PAGE + 1))
        assertFalse("The next page must not inherit the recycled access confirmation", intro.actionStateVisible(ACCESS_PAGE + 1))
    }

    @Test
    @TestId("ABOUT-58")
    fun grantingAccessWhileTheIntroIsOpenRefreshesTheSamePage() {
        Fixtures.simulateNoAllFilesAccess()
        openAccessPage()
        assertAccessButtonIsOffered()

        val opened = Screens.awaitResumed(MainIntroActivity::class.java)
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        assertTrue("The system must accept the Home key", device.pressHome())
        Screens.awaitStage(opened, Stage.STOPPED)
        Fixtures.stopSimulatingAccess()
        TestEnvironment.onMainThread {
            opened.startActivity(
                Intent(opened, MainIntroActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
            )
        }

        assertSame(
            "Returning must resume the intro that was left, not a new one",
            opened, Screens.awaitResumed(MainIntroActivity::class.java),
        )
        Await.until("the access page hides its request button after access is granted") {
            !intro.actionButtonVisible(ACCESS_PAGE)
        }
        assertTrue("Granted access must show its confirmation", intro.actionStateVisible(ACCESS_PAGE))
        assertEquals("The confirmation must read Access allowed", string(R.string.intro_access_allowed),
            intro.actionStateText(ACCESS_PAGE))
        assertEquals("The intro must stay on the access page", ACCESS_PAGE, intro.currentItem())
        intro.awaitPage(ACCESS_PAGE, string(R.string.intro_access_title))
    }

    private fun openAccessPage() {
        home.startFromLauncher()
        intro.awaitShown()
        intro.awaitPage(0, IntroRobot.pageTitle(0))
        intro.advanceTo(ACCESS_PAGE)
        intro.awaitPage(ACCESS_PAGE, string(R.string.intro_access_title))
    }

    private fun assertAccessButtonIsOffered() {
        assertTrue("Without access the page must offer the access button", intro.actionButtonVisible(ACCESS_PAGE))
        assertEquals("The request button must read Allow access", string(R.string.intro_access_allow),
            intro.actionButtonText(ACCESS_PAGE))
        assertFalse("Without access the page must hide the granted confirmation", intro.actionStateVisible(ACCESS_PAGE))
    }

    private fun string(resId: Int): String = TestEnvironment.targetContext.getString(resId)

    private companion object {
        const val ACCESS_PAGE = 2
    }
}
