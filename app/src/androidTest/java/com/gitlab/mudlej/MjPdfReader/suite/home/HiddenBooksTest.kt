// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.suite.home

import android.app.Activity
import android.content.Intent
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.suite.core.Await
import com.gitlab.mudlej.MjPdfReader.suite.core.ConditionTimeoutException
import com.gitlab.mudlej.MjPdfReader.suite.core.DurationCategory
import com.gitlab.mudlej.MjPdfReader.suite.core.Screens
import com.gitlab.mudlej.MjPdfReader.suite.core.TestDuration
import com.gitlab.mudlej.MjPdfReader.suite.core.TestEnvironment
import com.gitlab.mudlej.MjPdfReader.suite.core.TestId
import com.gitlab.mudlej.MjPdfReader.suite.robot.HomeRobot
import com.gitlab.mudlej.MjPdfReader.suite.robot.ReaderRobot
import com.gitlab.mudlej.MjPdfReader.suite.rules.SuiteRules
import com.gitlab.mudlej.MjPdfReader.ui.home.HiddenBooksActivity
import com.gitlab.mudlej.MjPdfReader.ui.home.HomeActivity
import com.gitlab.mudlej.MjPdfReader.ui.reader.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@LargeTest
@RunWith(AndroidJUnit4::class)
@TestDuration(DurationCategory.SHORT)
class HiddenBooksTest {

    @get:Rule
    val rules = SuiteRules.standard()

    @get:Rule
    val homeCleanup = HomeCleanupRule()

    private val home = HomeRobot()
    private val reader = ReaderRobot()

    @Test
    @TestId("HOME-110")
    fun aHiddenBookIsListedUnderHiddenAndCanBeShownAgain() {
        val library = HomeBaselines.scopedLibrary(
            rules.testDirectory.directory(),
            BookSeed(HomeFixtures.ALPHA, pages = 1, hidden = true),
        )

        home.launchFromLauncher()

        home.library().awaitItemCount(0)

        home.openOverflowMenu()
        home.tapMenuRow(R.id.hiddenRow)
        Screens.awaitResumed(HiddenBooksActivity::class.java)
        awaitHiddenTitles(listOf("alpha"))

        tapHiddenRow("alpha", R.id.hiddenBookCard, "card")

        Screens.awaitResumed(MainActivity::class.java)
        reader.awaitShown()
        val intent = readerIntent()
        assertEquals("the Hidden row opens the book's file", library["alpha"].uri, intent.data)
        assertTrue(
            "the Hidden row marks the intent as coming from home",
            intent.getBooleanExtra(HomeActivity.EXTRA_FROM_HOME, false),
        )
        assertEquals(
            "the record hash travels with the intent",
            library.hashOf("alpha"),
            intent.getStringExtra(HomeActivity.EXTRA_RECORD_HASH),
        )

        home.pressBack()
        Screens.awaitResumed(HomeActivity::class.java)
        home.library().awaitItemCount(0)
        home.openOverflowMenu()
        home.tapMenuRow(R.id.hiddenRow)
        Screens.awaitResumed(HiddenBooksActivity::class.java)
        awaitHiddenTitles(listOf("alpha"))

        tapHiddenRow("alpha", R.id.hiddenBookShow, "show button")

        awaitHiddenEmptyState()
        assertEquals(
            "the book is marked visible again",
            false,
            HomeLibrary.requireRecord(library.hashOf("alpha")).hidden,
        )

        home.pressBack()
        Screens.awaitTopIs(HomeActivity::class.java)
        home.library().awaitItemCount(1)
    }

    private fun awaitHiddenTitles(expected: List<String>, timeoutMs: Long = Await.DEFAULT_TIMEOUT_MS): List<String> =
        Await.untilValue("the Hidden screen lists $expected", timeoutMs, read = { hiddenTitles() }) { it == expected }

    private fun hiddenRowsOf(activity: Activity): List<View> {
        val list = activity.findViewById<RecyclerView>(R.id.hiddenBooksRecyclerView) ?: return emptyList()
        return (0 until list.childCount).map { list.getChildAt(it) }
    }

    private fun hiddenTitles(): List<String> = TestEnvironment.onMainThread {
        val activity = TestEnvironment.resumedActivityOfType(HiddenBooksActivity::class.java)
            ?: return@onMainThread emptyList()
        hiddenRowsOf(activity).mapNotNull { it.findViewById<TextView>(R.id.hiddenBookTitle)?.text?.toString() }
    }

    private fun tapHiddenRow(title: String, viewId: Int, name: String) {
        val point = TestEnvironment.onMainThread {
            val activity = TestEnvironment.resumedActivityOfType(HiddenBooksActivity::class.java)
                ?: throw ConditionTimeoutException("The Hidden screen is not resumed")
            val row = hiddenRowsOf(activity).firstOrNull {
                it.findViewById<TextView>(R.id.hiddenBookTitle)?.text?.toString() == title
            } ?: throw ConditionTimeoutException("The Hidden screen has no row titled \"$title\"")
            val target = row.findViewById<View>(viewId)
                ?: throw ConditionTimeoutException("The row titled \"$title\" carries no $name")
            val location = IntArray(2)
            target.getLocationOnScreen(location)
            (location[0] + target.width / 2) to (location[1] + target.height / 2)
        }
        TestEnvironment.uiDevice.click(point.first, point.second)
        TestEnvironment.waitForIdleSync()
    }

    private fun awaitHiddenEmptyState(timeoutMs: Long = Await.DEFAULT_TIMEOUT_MS) {
        Await.untilNoThrow("the Hidden screen shows its empty text", timeoutMs) {
            onView(withId(R.id.message)).check(matches(isDisplayed()))
            onView(withId(R.id.message)).check(matches(withText(R.string.home_hidden_empty)))
        }
    }

    private fun readerIntent(): Intent = TestEnvironment.onMainThread {
        TestEnvironment.resumedActivityOfType(MainActivity::class.java)?.intent
            ?: throw AssertionError("MainActivity is not resumed, so it has no intent to read")
    }
}
