// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.tableofcontents

import org.junit.Assert.assertEquals
import org.junit.Test

class TableOfContentsRowTest {
    private fun rows(expand: Boolean, vararg roots: com.shockwave.pdfium.PdfDocument.Bookmark): List<TableOfContentsRow> =
        TableOfContentsTree().apply {
            this.roots = entries(*roots)
            if (expand) expandAll()
        }.buildRows()

    private val nested = arrayOf(
        bookmark("Part 1", 0, bookmark("Section 1.1", 1, bookmark("Note", 2)), bookmark("Section 1.2", 3)),
        bookmark("Part 2", 4),
    )

    @Test fun theCurrentEntryIsTheOnlyHighlightWhenItsAncestorsAreExpanded() {
        val places = rows(true, *nested).map { tableOfContentsPlace(it, "0.0.0") }
        assertEquals(
            listOf(
                TableOfContentsPlace.ANCESTOR,
                TableOfContentsPlace.ANCESTOR,
                TableOfContentsPlace.CURRENT,
                TableOfContentsPlace.ELSEWHERE,
                TableOfContentsPlace.ELSEWHERE,
            ),
            places,
        )
    }

    @Test fun aCollapsedAncestorStandsInForTheCurrentEntry() {
        val places = rows(false, *nested).map { tableOfContentsPlace(it, "0.0.0") }
        assertEquals(listOf(TableOfContentsPlace.CURRENT, TableOfContentsPlace.ELSEWHERE), places)
    }

    @Test fun noRowIsMarkedWithoutACurrentEntryOrForASiblingWithALongerIndex() {
        val all = rows(true, *nested)
        assertEquals(setOf(TableOfContentsPlace.ELSEWHERE), all.map { tableOfContentsPlace(it, null) }.toSet())
        assertEquals(TableOfContentsPlace.ELSEWHERE, tableOfContentsPlace(all.last(), "10"))
    }

    @Test fun anExpandedTopLevelEntryIsItsOwnSection() {
        val sections = TableOfContentsSections(rows(true, *nested))
        assertEquals(listOf(true, false, false, false, true), (0..4).map(sections::starts))
        assertEquals(listOf(false, false, false, true, true), (0..4).map(sections::ends))
    }

    @Test fun collapsedNeighboursShareOneSection() {
        val collapsed = TableOfContentsSections(rows(false, *nested, bookmark("Part 3", 5)))
        assertEquals(listOf(true, false, false), (0..2).map(collapsed::starts))
        assertEquals(listOf(false, false, true), (0..2).map(collapsed::ends))

        val tree = TableOfContentsTree().apply { roots = entries(bookmark("A", 0), *nested, bookmark("Z", 9)) }
        tree.toggleExpanded(tree.roots[1])
        val mixed = TableOfContentsSections(tree.buildRows())
        assertEquals(listOf(true, true, false, false, true, false), (0..5).map(mixed::starts))
    }

    @Test fun anEmptyListHasNoSectionBreaksToMisread() {
        val sections = TableOfContentsSections(emptyList())
        assertEquals(true, sections.starts(0))
        assertEquals(true, sections.ends(0))
    }
}
