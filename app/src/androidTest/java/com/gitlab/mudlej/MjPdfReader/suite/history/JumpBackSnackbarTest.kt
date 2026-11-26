// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.suite.history

import com.gitlab.mudlej.MjPdfReader.suite.core.DurationCategory
import com.gitlab.mudlej.MjPdfReader.suite.core.TestDuration
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.gitlab.mudlej.MjPdfReader.data.Preferences
import com.gitlab.mudlej.MjPdfReader.suite.core.Screens
import com.gitlab.mudlej.MjPdfReader.suite.core.TestEnvironment
import com.gitlab.mudlej.MjPdfReader.suite.core.TestId
import com.gitlab.mudlej.MjPdfReader.suite.rules.SuiteRules
import com.gitlab.mudlej.MjPdfReader.ui.reader.MainActivity
import com.gitlab.mudlej.MjPdfReader.ui.reader.navigation.StackingButtonRow
import com.gitlab.mudlej.MjPdfReader.ui.tableofcontents.TableOfContentsActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@LargeTest
@RunWith(AndroidJUnit4::class)
@TestDuration(DurationCategory.SHORT)
class JumpBackSnackbarTest {

    @get:Rule
    val rules = SuiteRules.standard()

    private val hist = HistoryReader()

    @Test
    @TestId("HIST-30")
    fun aTableOfContentsJumpOffersAWayBackToTheContents() {
        open(HistoryFixtures.TOC) { _ ->
            TableOfContentsRoute.openFromReader(hist)
            TableOfContentsRoute.tapEntry(HistoryFixtures.TOC_RESULTS_TITLE)

            Screens.awaitGone(TableOfContentsActivity::class.java)
            hist.reader.awaitPageIndex(HistoryFixtures.TOC_RESULTS_PAGE)
            JumpBackSnackbars.awaitText(JumpBackSnackbars.backToTableOfContents())

            JumpBackSnackbars.tapMessage()

            TableOfContentsRoute.awaitResumed()
        }
    }

    @Test
    @TestId("HIST-31")
    fun aLinkJumpOffersAWayBackNamingTheOriginPage() {
        open(HistoryFixtures.LINKS) { _ ->
            hist.jumpToPage(HistoryFixtures.LINK_ORIGIN_PAGE + 1)
            hist.reader.awaitFullQualityRender()

            hist.tapAtPageFraction(HistoryFixtures.LINK_CENTRE_X_FRACTION, HistoryFixtures.LINK_CENTRE_Y_FRACTION)

            hist.reader.awaitPageIndex(HistoryFixtures.LINK_DESTINATION_PAGE)
            val expected = JumpBackSnackbars.backToPage(HistoryFixtures.LINK_ORIGIN_PAGE + 1)
            JumpBackSnackbars.awaitText(expected)
            assertEquals("the snackbar names the page the link was followed from", expected, JumpBackSnackbars.requireSingle())

            JumpBackSnackbars.tapMessage()

            hist.reader.awaitPageIndex(HistoryFixtures.LINK_ORIGIN_PAGE)
            JumpBackSnackbars.awaitGone()
        }
    }

    @Test
    @TestId("HIST-32")
    @TestDuration(DurationCategory.LONG)
    fun theJumpBackSnackbarDoesNotTimeOutAndDoneDismissesIt() {
        open(HistoryFixtures.LINKS) { _ ->
            hist.jumpToPage(HistoryFixtures.LINK_ORIGIN_PAGE + 1)
            hist.reader.awaitFullQualityRender()
            hist.tapAtPageFraction(HistoryFixtures.LINK_CENTRE_X_FRACTION, HistoryFixtures.LINK_CENTRE_Y_FRACTION)
            hist.reader.awaitPageIndex(HistoryFixtures.LINK_DESTINATION_PAGE)

            val expected = JumpBackSnackbars.backToPage(HistoryFixtures.LINK_ORIGIN_PAGE + 1)
            JumpBackSnackbars.awaitText(expected)

            repeat(PAGE_TURNS) { hist.turnPageForward() }
            JumpBackSnackbars.holdShown(expected, OBSERVATION_WINDOW_MS)

            val pageBeforeDone = hist.reader.readState().page
            JumpBackSnackbars.tapDone()

            JumpBackSnackbars.awaitGone()
            assertEquals(
                "dismissing the offer must not move the reader",
                pageBeforeDone,
                hist.reader.readState().page,
            )
        }
    }

    @Test
    @TestId("HIST-33")
    @TestDuration(DurationCategory.NORMAL)
    fun aSecondJumpReplacesTheFirstSnackbar() {
        open(HistoryFixtures.LINKS) { _ ->
            hist.jumpToPage(HistoryFixtures.LINK_ORIGIN_PAGE + 1)
            hist.reader.awaitFullQualityRender()
            hist.tapAtPageFraction(HistoryFixtures.LINK_CENTRE_X_FRACTION, HistoryFixtures.LINK_CENTRE_Y_FRACTION)
            hist.reader.awaitPageIndex(HistoryFixtures.LINK_DESTINATION_PAGE)
            JumpBackSnackbars.awaitText(JumpBackSnackbars.backToPage(HistoryFixtures.LINK_ORIGIN_PAGE + 1))

            hist.jumpToPage(HistoryFixtures.SECOND_LINK_ORIGIN_PAGE + 1)
            hist.reader.awaitFullQualityRender()
            hist.tapAtPageFraction(HistoryFixtures.LINK_CENTRE_X_FRACTION, HistoryFixtures.LINK_CENTRE_Y_FRACTION)
            hist.reader.awaitPageIndex(HistoryFixtures.SECOND_LINK_DESTINATION_PAGE)

            val expected = JumpBackSnackbars.backToPage(HistoryFixtures.SECOND_LINK_ORIGIN_PAGE + 1)
            JumpBackSnackbars.awaitText(expected)
            assertEquals(
                "two jumps must never leave two competing offers on screen",
                expected,
                JumpBackSnackbars.requireSingle(),
            )
        }
    }

    @Test
    @TestId("HIST-49")
    fun turningTheBackToPopupOffDismissesTheOneOnScreen() {
        open(HistoryFixtures.TOC) { scenario ->
            TableOfContentsRoute.openFromReader(hist)
            TableOfContentsRoute.tapEntry(HistoryFixtures.TOC_RESULTS_TITLE)
            Screens.awaitGone(TableOfContentsActivity::class.java)
            JumpBackSnackbars.awaitText(JumpBackSnackbars.backToTableOfContents())

            scenario.moveToState(Lifecycle.State.STARTED)
            TestEnvironment.defaultPreferences.edit()
                .putBoolean(Preferences.showJumpBackPopupKey, false)
                .commit()
            scenario.moveToState(Lifecycle.State.RESUMED)

            JumpBackSnackbars.awaitGone()
        }
    }

    @Test
    @TestId("HIST-50")
    fun thePopupButtonsStackWhenTheyDoNotFitSideBySide() {
        open(HistoryFixtures.TOC) {
            val unbounded = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            val measured = TestEnvironment.onMainThread {
                val activity = checkNotNull(TestEnvironment.resumedActivity())
                val row = StackingButtonRow(activity)
                val buttons = List(2) { TextView(activity).apply { text = BUTTON_LABEL } }
                buttons.forEach(row::addView)
                row.measure(unbounded, unbounded)
                val sideBySideWidth = row.measuredWidth
                row.measure(View.MeasureSpec.makeMeasureSpec(sideBySideWidth, View.MeasureSpec.AT_MOST), unbounded)
                val fitting = row.orientation
                val narrowWidth = sideBySideWidth - 1
                row.measure(View.MeasureSpec.makeMeasureSpec(narrowWidth, View.MeasureSpec.AT_MOST), unbounded)
                StackedRow(fitting, row.orientation, narrowWidth, buttons.maxOf { it.measuredWidth })
            }

            assertEquals("buttons that fit stay side by side", LinearLayout.HORIZONTAL, measured.fittingOrientation)
            assertEquals("buttons that do not fit stack", LinearLayout.VERTICAL, measured.narrowOrientation)
            assertTrue(
                "a stacked button keeps its whole label inside the row",
                measured.widestButton <= measured.narrowWidth,
            )
        }
    }

    private class StackedRow(
        val fittingOrientation: Int,
        val narrowOrientation: Int,
        val narrowWidth: Int,
        val widestButton: Int,
    )

    private fun open(name: String, block: (ActivityScenario<MainActivity>) -> Unit) {
        ActivityScenario.launch<MainActivity>(HistoryReader.viewIntent(name)).use { scenario ->
            hist.awaitReady()
            hist.reader.awaitPageIndex(0)
            block(scenario)
        }
    }

    private companion object {
        const val PAGE_TURNS = 3
        const val BUTTON_LABEL = "Hide for this session"
        const val OBSERVATION_WINDOW_MS = 10_000L
    }
}
