// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.suite.performance

import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.data.AppDatabase
import com.gitlab.mudlej.MjPdfReader.data.Preferences
import com.gitlab.mudlej.MjPdfReader.data.entity.ScannedPdfEntry
import com.gitlab.mudlej.MjPdfReader.data.entity.ScannedPdfMetadataState
import com.gitlab.mudlej.MjPdfReader.suite.core.AppLogcat
import com.gitlab.mudlej.MjPdfReader.suite.core.Await
import com.gitlab.mudlej.MjPdfReader.suite.core.DurationCategory
import com.gitlab.mudlej.MjPdfReader.suite.core.TestDuration
import com.gitlab.mudlej.MjPdfReader.suite.core.TestEnvironment
import com.gitlab.mudlej.MjPdfReader.suite.core.TestId
import com.gitlab.mudlej.MjPdfReader.suite.fixtures.Fixtures
import com.gitlab.mudlej.MjPdfReader.suite.home.BookSeed
import com.gitlab.mudlej.MjPdfReader.suite.home.HomeCleanupRule
import com.gitlab.mudlej.MjPdfReader.suite.home.HomeLibrary
import com.gitlab.mudlej.MjPdfReader.suite.home.SeededBook
import com.gitlab.mudlej.MjPdfReader.suite.home.daysAgo
import com.gitlab.mudlej.MjPdfReader.suite.intake.IntakeFixtures
import com.gitlab.mudlej.MjPdfReader.suite.robot.HomePage
import com.gitlab.mudlej.MjPdfReader.suite.robot.HomeRobot
import com.gitlab.mudlej.MjPdfReader.suite.rules.SuiteRules
import com.gitlab.mudlej.MjPdfReader.suite.seed.SettingsSeeder
import com.gitlab.mudlej.MjPdfReader.ui.home.HomeSort
import com.gitlab.mudlej.MjPdfReader.ui.home.HomeSortOrder
import com.gitlab.mudlej.MjPdfReader.ui.home.ScanMode
import com.gitlab.mudlej.MjPdfReader.ui.home.ScanProgress
import com.gitlab.mudlej.MjPdfReader.ui.home.scan.ScanPhase
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@LargeTest
@RunWith(AndroidJUnit4::class)
@TestDuration(DurationCategory.LONG)
class SortFilterMeasurementTest {

    @get:Rule
    val rules = SuiteRules.standard()

    @get:Rule
    val homeCleanup = HomeCleanupRule()

    private val home = HomeRobot()

    private data class Part(val fixture: String, val copies: Int, val notes: Boolean, val pages: Int)

    @Test
    @TestId("PERF-51")
    fun smallMixedLibrary() = measure(
        "PERF-51",
        listOf(
            Part("alpha.pdf", 4, false, 1), Part("beta.pdf", 4, false, 1), Part("gamma.pdf", 4, false, 1),
            Part("highlights-plain.pdf", 4, false, 3), Part("highlights-none.pdf", 4, false, 3),
            Part("highlights.pdf", 1, true, 6), Part("highlights_mj_authored.pdf", 1, true, 3),
            Part("highlights-scanned.pdf", 1, true, 1),
            Part("perf-500p.pdf", 1, false, 500), Part("TLCL-25.12A.pdf", 1, false, 597),
        ),
    )

    @Test
    @TestId("PERF-52")
    fun twoThousandSmallFiles() = measure(
        "PERF-52",
        listOf(
            Part("alpha.pdf", 400, false, 1), Part("beta.pdf", 400, false, 1), Part("gamma.pdf", 400, false, 1),
            Part("highlights-plain.pdf", 380, false, 3), Part("highlights-none.pdf", 380, false, 3),
            Part("highlights.pdf", 20, true, 6), Part("highlights_mj_authored.pdf", 20, true, 3),
        ),
    )

    @Test
    @TestId("PERF-53")
    fun fortyLargeBooks() = measure(
        "PERF-53",
        listOf(
            Part("perf-500p.pdf", 20, false, 500), Part("TLCL-25.12A.pdf", 20, false, 597),
            Part("highlights.pdf", 1, true, 6), Part("many-highlights.pdf", 1, true, 200),
        ),
    )

    @Test
    @TestId("PERF-54")
    fun fiftyThousandFiles() = measureWithoutGridWaits(
        "PERF-54",
        listOf(
            Part("alpha.pdf", 16_164, false, 1), Part("beta.pdf", 16_163, false, 1), Part("gamma.pdf", 16_163, false, 1),
            Part("highlights-none.pdf", 1_000, false, 3),
            Part("highlights-scanned.pdf", 250, true, 1), Part("highlights_mj_authored.pdf", 250, true, 3),
            Part("perf-500p.pdf", 5, false, 500), Part("TLCL-25.12A.pdf", 5, false, 597),
        ),
    )

    private fun measure(id: String, parts: List<Part>) {
        val directory = rules.testDirectory.directory()
        val books = seed(id, directory, parts)
        val total = books.size
        val withNotes = parts.filter { it.notes }.sumOf { it.copies }
        val notStarted = books.count { !it.seed.record }
        val bookmarked = books.count { it.seed.bookmarks.isNotEmpty() }
        PerfReport.record(id, "library files", total, RECORD_ONLY)
        PerfReport.record(id, "library pages", parts.sumOf { it.pages * it.copies }, RECORD_ONLY)

        val grid = home.library()
        timed(id, "launch to full library") {
            home.launchFromLauncher(LONG_WAIT_MS)
            grid.awaitItemCount(total, LONG_WAIT_MS)
        }
        timed(id, "scan settled") {
            home.awaitState("the scan is idle", LONG_WAIT_MS) {
                it.scanPhase == ScanPhase.IDLE.name && it.scanning == false && it.showProgress == false
            }
        }

        home.openOverflowMenu()
        for ((order, label) in SORT_LABELS) {
            timed(id, "sort ${order.name}") {
                home.pickMenuOption(R.id.sortDropdown, label)
                awaitSorted(grid, HomeSort(order, reversed = false))
            }
            timed(id, "sort ${order.name} reversed") {
                home.tapMenuRow(R.id.sortDirectionButton)
                awaitSorted(grid, HomeSort(order, reversed = true))
            }
        }
        home.tapMenuRow(R.id.sortDirectionButton)
        home.dismissOverflowMenu()
        awaitSorted(grid, HomeSort(HomeSortOrder.NAME))

        timed(id, "filter NOT_STARTED") {
            pickFilter(R.string.home_filter_not_started)
            grid.awaitItemCount(notStarted, LONG_WAIT_MS)
        }
        timed(id, "filter BOOKMARKED") {
            pickFilter(R.string.home_filter_bookmarked)
            grid.awaitItemCount(bookmarked, LONG_WAIT_MS)
        }
        timed(id, "filter HAS_NOTES cold") {
            pickFilter(R.string.home_filter_has_notes)
            awaitNotesDone(grid, withNotes)
        }
        timed(id, "filter ALL after notes") {
            pickFilter(R.string.home_filter_none)
            grid.awaitItemCount(total, LONG_WAIT_MS)
        }
        timed(id, "filter HAS_NOTES warm") {
            pickFilter(R.string.home_filter_has_notes)
            awaitNotesDone(grid, withNotes)
        }
        pickFilter(R.string.home_filter_none)
        grid.awaitItemCount(total, LONG_WAIT_MS)
    }

    private fun pickFilter(optionRes: Int) {
        home.openOverflowMenu()
        home.pickMenuOption(R.id.libraryFilterDropdown, optionRes)
        home.dismissOverflowMenu()
    }

    private fun measureWithoutGridWaits(id: String, parts: List<Part>) {
        val directory = rules.testDirectory.directory()
        val books = seed(id, directory, parts)
        val total = books.size
        val withNotes = parts.filter { it.notes }.sumOf { it.copies }
        PerfReport.record(id, "library files", total, RECORD_ONLY)
        PerfReport.record(id, "library pages", parts.sumOf { it.pages * it.copies }, RECORD_ONLY)

        val grid = home.library()
        timed(id, "launch to full library") {
            home.launchFromLauncher(LONG_WAIT_MS)
            grid.awaitItemCount(total, LONG_WAIT_MS)
        }
        timed(id, "scan settled") {
            home.awaitState("the scan is idle", LONG_WAIT_MS) {
                it.scanPhase == ScanPhase.IDLE.name && it.scanning == false && it.showProgress == false
            }
        }
        val items = grid.items()
        for (order in HomeSortOrder.entries) {
            for (reversed in listOf(false, true)) {
                val sort = HomeSort(order, reversed)
                val start = SystemClock.elapsedRealtime()
                sort.sort(items)
                PerfReport.record(id, "compute sort ${order.name}${if (reversed) " reversed" else ""} ms", SystemClock.elapsedRealtime() - start, RECORD_ONLY)
            }
        }
        var start = SystemClock.elapsedRealtime()
        val notStarted = items.count { !it.hasBeenOpened && it.pageNumber == 0 }
        PerfReport.record(id, "compute NOT_STARTED ms", SystemClock.elapsedRealtime() - start, RECORD_ONLY)
        PerfReport.record(id, "NOT_STARTED count", notStarted, RECORD_ONLY)
        start = SystemClock.elapsedRealtime()
        val bookmarkedHashes = AppDatabase.getInstance(TestEnvironment.targetContext).userBookmarkDao().findBookmarkedHashes().toSet()
        val bookmarked = items.count { it.hash in bookmarkedHashes }
        PerfReport.record(id, "compute BOOKMARKED with query ms", SystemClock.elapsedRealtime() - start, RECORD_ONLY)
        PerfReport.record(id, "BOOKMARKED count", bookmarked, RECORD_ONLY)

        val since = AppLogcat.since()
        start = SystemClock.elapsedRealtime()
        pickFilter(R.string.home_filter_has_notes)
        val finder = Await.untilValue("the notes finder reports", NOTES_WAIT_MS, read = {
            AppLogcat.appLinesSince(since, "LibraryNotesFinder:I *:S").firstNotNullOfOrNull { NOTES_LINE.find(it)?.value }
        }) { it != null }
        PerfReport.record(id, "filter HAS_NOTES cold until search done ms", SystemClock.elapsedRealtime() - start, RECORD_ONLY)
        PerfReport.record(id, "filter HAS_NOTES cold notes finder", finder!!, RECORD_ONLY)
        timed(id, "filter HAS_NOTES grid settles after search") { awaitNotesDone(grid, withNotes) }
        pickFilter(R.string.home_filter_not_started)
        val warmSince = AppLogcat.since()
        start = SystemClock.elapsedRealtime()
        pickFilter(R.string.home_filter_has_notes)
        Await.untilValue("the Has Notes plan lists $withNotes PDFs", LONG_WAIT_MS, read = {
            AppLogcat.appLinesSince(warmSince, "HomePerf:D *:S").any { "libraryFilter=HAS_NOTES items=$withNotes " in it }
        }) { it }
        PerfReport.record(id, "filter HAS_NOTES warm until plan ms", SystemClock.elapsedRealtime() - start, RECORD_ONLY)
    }

    private fun seed(id: String, directory: File, parts: List<Part>): List<SeededBook> {
        val seedingStarted = SystemClock.elapsedRealtime()
        Fixtures.ensureAllFilesAccess()
        val books = mutableListOf<SeededBook>()
        var index = 0
        for (part in parts) {
            val source = IntakeFixtures.seeded(part.fixture).readBytes()
            repeat(part.copies) { copy ->
                val stem = part.fixture.removeSuffix(BookSeed.PDF_SUFFIX)
                val file = File(directory, "$stem-${copy + 1}.pdf")
                file.outputStream().use {
                    it.write(source)
                    it.write("\n%unique ${index}\n".toByteArray())
                }
                val opened = index % 3 == 0
                val seed = BookSeed(
                    fixture = part.fixture,
                    name = file.name,
                    record = opened,
                    pages = part.pages,
                    lastOpened = if (opened) daysAgo((index % 90).toLong() + 1) else BookSeed(part.fixture).lastOpened,
                    pageNumber = if (opened && part.pages > 1) index % part.pages else 0,
                    bookmarks = if (opened && index % 20 == 0) listOf(0) else emptyList(),
                )
                books += SeededBook(seed, file, HomeLibrary.identityOf(file))
                index++
            }
        }
        val database = AppDatabase.getInstance(TestEnvironment.targetContext)
        database.runInTransaction {
            books.filter { it.seed.record }.forEach { HomeLibrary.insertRecord(it) }
            books.forEach { book -> book.seed.bookmarks.forEach { HomeLibrary.insertBookmark(book.hash, it) } }
        }
        database.scannedPdfEntryDao().upsertAll(
            books.map {
                ScannedPdfEntry(
                    path = it.path,
                    size = it.file.length(),
                    lastModified = it.file.lastModified() / 1_000L * 1_000L,
                    hash = it.hash,
                    pageCount = it.seed.pages,
                    metadataState = ScannedPdfMetadataState.COMPLETE,
                )
            }
        )
        PerfReport.record(id, "seeding ms", SystemClock.elapsedRealtime() - seedingStarted, RECORD_ONLY)
        SettingsSeeder.seedAll(
            mapOf(
                Preferences.scanModeKey to ScanMode.SELECTED_LOCATIONS.name,
                Preferences.scanLocationsKey to setOf(directory.absolutePath),
            )
        )
        return books
    }

    private fun awaitSorted(grid: HomePage, sort: HomeSort) {
        val comparator = sort.comparator
        Await.untilValue("the library is sorted by $sort", LONG_WAIT_MS, read = { grid.items() }) { items ->
            items.isNotEmpty() && items.zipWithNext().all { (a, b) -> comparator.compare(a, b) <= 0 }
        }
    }

    private fun awaitNotesDone(grid: HomePage, expected: Int) {
        Await.untilValue("the notes search finds $expected PDFs", NOTES_WAIT_MS, read = {
            grid.items().size to (grid.scanProgress()?.progress is ScanProgress.FindingNotes)
        }) { (count, searching) -> !searching && count == expected }
    }

    private fun timed(id: String, metric: String, block: () -> Unit) {
        val since = AppLogcat.since()
        val start = SystemClock.elapsedRealtime()
        block()
        PerfReport.record(id, "$metric ms", SystemClock.elapsedRealtime() - start, RECORD_ONLY)
        val plans = AppLogcat.appLinesSince(since, "HomePerf:D *:S")
            .mapNotNull { PLAN_MS.find(it)?.groupValues?.get(1)?.toLongOrNull() }
        if (plans.isNotEmpty()) {
            PerfReport.record(id, "$metric plan max ms", plans.max(), RECORD_ONLY)
            PerfReport.record(id, "$metric plans", plans.size, RECORD_ONLY)
        }
        AppLogcat.appLinesSince(since, "LibraryNotesFinder:I *:S")
            .mapNotNull { NOTES_LINE.find(it)?.value }
            .forEach { PerfReport.record(id, "$metric notes finder", it, RECORD_ONLY) }
    }

    private companion object {
        const val RECORD_ONLY = "record only"
        val PLAN_MS = Regex("plan filter=\\S+ libraryFilter=\\S+ items=\\d+ ms=(\\d+)")
        val NOTES_LINE = Regex("probed files=\\d+ pages=\\d+ ms=\\d+")
        const val LONG_WAIT_MS = 900_000L
        const val NOTES_WAIT_MS = 1_800_000L
        val SORT_LABELS = listOf(
            HomeSortOrder.LAST_OPENED to R.string.home_sort_last_opened,
            HomeSortOrder.DATE_MODIFIED to R.string.home_sort_date_modified,
            HomeSortOrder.SIZE to R.string.home_sort_size,
            HomeSortOrder.PAGE_COUNT to R.string.home_sort_page_count,
            HomeSortOrder.PROGRESS to R.string.home_sort_progress,
            HomeSortOrder.NAME to R.string.home_sort_name,
        )
    }
}
