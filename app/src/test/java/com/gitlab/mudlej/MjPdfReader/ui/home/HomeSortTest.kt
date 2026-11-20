// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.home

import com.gitlab.mudlej.MjPdfReader.data.entity.PdfRecord
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HomeSortTest {
    @get:Rule val files = TemporaryFolder()

    private fun item(
        name: String,
        lastModified: Long = 0,
        size: Long = 0,
        pages: Int = 0,
        page: Int = 0,
        openedDay: Int? = null,
    ): HomeItem = homeRecordItem(files.newFile("$name.pdf"), name).copy(
        lastModified = lastModified,
        sizeBytes = size,
        length = pages,
        pageNumber = page,
        lastOpened = openedDay?.let { LocalDateTime.of(2026, 1, it, 0, 0) } ?: unopened,
    )

    private val unopened = LocalDateTime.parse(PdfRecord.UNSET_DATE)

    private fun titles(order: HomeSortOrder, reversed: Boolean, items: List<HomeItem>) =
        HomeSort(order, reversed).sort(items).map { it.title }

    @Test fun naturalOrderComparesDigitRunsAsNumbers() {
        val names = listOf("ch 10", "ch 2", "ch 1", "ch 02", "ch", "ch 2a", "ch 100")
        assertEquals(listOf("ch", "ch 1", "ch 2", "ch 02", "ch 2a", "ch 10", "ch 100"), names.sortedWith(NaturalOrder))
    }

    @Test fun naturalOrderReadsArabicIndicDigitsByValue() {
        val names = listOf("جزء ١٠", "جزء ٢", "جزء ١")
        assertEquals(listOf("جزء ١", "جزء ٢", "جزء ١٠"), names.sortedWith(NaturalOrder))
    }

    @Test fun naturalOrderHandlesNumbersLongerThanALong() {
        val big = "v" + "9".repeat(30)
        val bigger = "v1" + "0".repeat(30)
        assertTrue(NaturalOrder.compare(big, bigger) < 0)
        assertEquals(0, NaturalOrder.compare("v007", "v007"))
    }

    @Test fun nameSortUsesNaturalOrderAndReverses() {
        val items = listOf(item("Vol 10"), item("vol 2"), item("Vol 1"))
        assertEquals(listOf("Vol 1", "vol 2", "Vol 10"), titles(HomeSortOrder.NAME, false, items))
        assertEquals(listOf("Vol 10", "vol 2", "Vol 1"), titles(HomeSortOrder.NAME, true, items))
    }

    @Test fun valueSortsStartWithTheLargestOrNewestAndReverse() {
        val small = item("Small", lastModified = 1_000, size = 10, pages = 5, page = 0, openedDay = 1)
        val middle = item("Middle", lastModified = 2_000, size = 20, pages = 50, page = 9, openedDay = 2)
        val large = item("Large", lastModified = 3_000, size = 30, pages = 500, page = 499, openedDay = 3)
        val items = listOf(middle, small, large)
        for (order in listOf(
            HomeSortOrder.LAST_OPENED, HomeSortOrder.DATE_MODIFIED, HomeSortOrder.SIZE, HomeSortOrder.PAGE_COUNT,
        )) {
            assertEquals(order.name, listOf("Large", "Middle", "Small"), titles(order, false, items))
            assertEquals(order.name, listOf("Small", "Middle", "Large"), titles(order, true, items))
        }
    }

    @Test fun progressSortsByPercentRead() {
        val quarter = item("Quarter", pages = 100, page = 24, openedDay = 1)
        val done = item("Done", pages = 10, page = 9, openedDay = 1)
        val half = item("Half", pages = 4, page = 1, openedDay = 1)
        val items = listOf(half, quarter, done)
        assertEquals(listOf("Done", "Half", "Quarter"), titles(HomeSortOrder.PROGRESS, false, items))
        assertEquals(listOf("Quarter", "Half", "Done"), titles(HomeSortOrder.PROGRESS, true, items))
    }

    @Test fun unknownValuesSortLastInBothDirections() {
        val known = listOf(
            item("Known A", lastModified = 1_000, size = 10, pages = 10, page = 3, openedDay = 1),
            item("Known B", lastModified = 2_000, size = 20, pages = 20, page = 3, openedDay = 2),
        )
        val unknown = listOf(item("Unknown B"), item("Unknown A"))
        for (order in HomeSortOrder.entries.filter { it != HomeSortOrder.NAME }) {
            for (reversed in listOf(false, true)) {
                val sorted = titles(order, reversed, unknown + known)
                assertEquals("$order reversed=$reversed", listOf("Unknown A", "Unknown B"), sorted.takeLast(2))
            }
        }
    }

    @Test fun equalValuesFallBackToNaturalNameOrder() {
        val items = listOf(item("Part 10", size = 5), item("Part 9", size = 5), item("Part 1", size = 5))
        assertEquals(listOf("Part 1", "Part 9", "Part 10"), titles(HomeSortOrder.SIZE, false, items))
        assertEquals(listOf("Part 1", "Part 9", "Part 10"), titles(HomeSortOrder.SIZE, true, items))
    }

    @Test fun onlyNameSortsAscendingByDefault() {
        for (order in HomeSortOrder.entries) {
            assertEquals(order.name, order != HomeSortOrder.NAME, HomeSort.descendingByDefault(order))
        }
    }
}
