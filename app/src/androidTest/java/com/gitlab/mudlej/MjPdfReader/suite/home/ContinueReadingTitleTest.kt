// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.suite.home

import com.gitlab.mudlej.MjPdfReader.suite.core.DurationCategory
import com.gitlab.mudlej.MjPdfReader.suite.core.TestDuration
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.suite.core.TestEnvironment
import com.gitlab.mudlej.MjPdfReader.suite.core.TestId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@LargeTest
@RunWith(AndroidJUnit4::class)
@TestDuration(DurationCategory.SHORT)
class ContinueReadingTitleTest {

    @Test
    @TestId("HOME-109")
    fun heroTitleMatchesListRowTitle() = TestEnvironment.onMainThread {
        val context = ContextThemeWrapper(TestEnvironment.targetContext, R.style.Theme_App_Home)

        val heroTitle = LayoutInflater.from(context)
            .inflate(R.layout.item_home_hero_book, null)
            .findViewById<TextView>(R.id.title)
        val rowTitle = LayoutInflater.from(context)
            .inflate(R.layout.item_home_list_row, null)
            .findViewById<TextView>(R.id.title)

        assertEquals(
            "the Continue Reading title must use the same text size as a list row title",
            rowTitle.textSize,
            heroTitle.textSize,
            0f,
        )
        assertEquals(
            "the Continue Reading title must use the same typeface as a list row title",
            rowTitle.typeface,
            heroTitle.typeface,
        )
        assertEquals(
            "the Continue Reading title must use the same typeface style as a list row title",
            rowTitle.typeface.style,
            heroTitle.typeface.style,
        )

        val hero = LayoutInflater.from(context).inflate(R.layout.item_home_hero_book, null)
        val pageCount = hero.findViewById<View>(R.id.pageCountLabel)
        val progress = hero.findViewById<View>(R.id.progressLabel)
        val parent = pageCount.parent as ViewGroup
        assertTrue(
            "the page count badge must come before the progress badge",
            parent.indexOfChild(pageCount) < parent.indexOfChild(progress),
        )
        assertEquals("both badges share the same parent", parent, progress.parent)
    }
}
