// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.home

import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.data.Preferences
import com.gitlab.mudlej.MjPdfReader.data.entity.ScannedPdfMetadataFailure
import com.gitlab.mudlej.MjPdfReader.ui.home.scan.LibraryIndex
import com.gitlab.mudlej.MjPdfReader.ui.home.scan.ScanPhase

internal class LibraryPresentation(
    private val pref: Preferences,
    private val libraryController: HomeLibraryController,
    private val hasFullAccess: () -> Boolean,
    private val showScanSetup: () -> Boolean,
    private val notesFinder: LibraryNotesFinder? = null,
) {
    private var committed: Plan? = null
    private var interacting = false
    private var selecting = false

    internal data class Plan(
        val filter: ListFilter,
        val libraryFilter: LibraryFilter,
        val items: List<HomeItem>,
        val sections: List<HomeSection>,
        val canonical: Boolean,
        val generation: Long,
        val revision: Long,
    )

    fun currentFilter(): ListFilter {
        val stored = pref.getListFilter()
        return if (stored == ListFilter.RECENT || stored == ListFilter.FAVORITE) ListFilter.ALL else stored
    }

    internal data class Inputs(
        val filter: ListFilter,
        val libraryFilter: LibraryFilter,
        val sort: HomeSort,
        val blocked: Boolean,
        val hasFullAccess: Boolean,
        val showScanSetup: Boolean,
    )

    internal class Planned(
        val plan: Plan,
        val changed: Boolean,
        val keepsPresentedOrder: Boolean,
        val keys: List<String>?,
        val change: ListChange,
    )

    fun inputs(): Inputs {
        val libraryFilter = pref.getLibraryFilter()
        if (libraryFilter != LibraryFilter.HAS_NOTES) notesFinder?.stop()
        return Inputs(
            currentFilter(), libraryFilter, libraryController.librarySort(),
            interacting || selecting, hasFullAccess(), showScanSetup(),
        )
    }

    fun committed(): Plan? = committed

    fun plan(
        allItems: List<HomeItem>,
        index: LibraryIndex,
        presentedItems: List<HomeItem>,
        bookmarked: Set<String> = emptySet(),
    ): Plan = plan(inputs(), committed, allItems, index, presentedItems, bookmarked).plan

    fun plan(
        inputs: Inputs,
        previous: Plan?,
        allItems: List<HomeItem>,
        index: LibraryIndex,
        presentedItems: List<HomeItem>,
        bookmarked: Set<String>,
        withKeys: Boolean = false,
    ): Planned {
        val filter = inputs.filter
        val libraryFilter = inputs.libraryFilter
        val canonical = !inputs.blocked &&
            (index.phase == ScanPhase.IDLE || index.phase == ScanPhase.INCOMPLETE)
        var notesProgress: ScanProgress? = null
        val base = if (libraryFilter != LibraryFilter.NONE && filter == ListFilter.ALL) {
            knownItems(allItems, index, canonical)
        } else {
            selectCandidates(allItems, index, filter, canonical)
        }
        val candidates = when (libraryFilter) {
            LibraryFilter.NONE -> base
            LibraryFilter.NOT_STARTED -> base.filter { !it.hasBeenOpened && it.pageNumber == 0 }
            LibraryFilter.BOOKMARKED -> base.filter { it.hash in bookmarked }
            LibraryFilter.HAS_NOTES -> {
                val unsafe = index.entries.asSequence()
                    .filter { it.metadataFailure == ScannedPdfMetadataFailure.WORKER_CRASH }
                    .mapTo(HashSet()) { it.path }
                val state = notesFinder?.state(base, unsafe)
                if (state != null && !state.finished) {
                    notesProgress = ScanProgress.FindingNotes(state.checked, state.total)
                }
                base.filter { state != null && it.stableKey in state.withNotes }
            }
        }
        val reordered = previous != null && (previous.filter != filter || previous.libraryFilter != libraryFilter)
        val items = if (canonical || reordered) {
            libraryController.sorted(
                candidates, inputs.sort,
                remember = filter == ListFilter.ALL && libraryFilter == LibraryFilter.NONE,
            )
        } else {
            stableAppend(presentedItems, candidates, inputs.sort)
        }
        val plan = Plan(
            filter, libraryFilter, items,
            buildSections(
                filter, notesProgress ?: progressFor(index), items.isEmpty(),
                { inputs.hasFullAccess }, { inputs.showScanSetup }, libraryFilter,
            ),
            canonical, index.generation, index.revision,
        )
        return Planned(
            plan,
            changed = previous != plan,
            keepsPresentedOrder = LibraryViewport.keepsOrder(presentedItems, items),
            keys = if (withKeys) items.map { it.stableKey } else null,
            change = ListChange.between(presentedItems, items),
        )
    }

    fun commit(plan: Plan): Boolean {
        val changed = committed != plan
        committed = plan
        return changed
    }

    fun commit(planned: Planned): Boolean {
        committed = planned.plan
        return planned.changed
    }

    fun onViewportInteractionChanged(active: Boolean): Boolean {
        val wasBlocked = interacting || selecting
        interacting = active
        return wasBlocked && !interacting && !selecting
    }

    fun onSelectionChanged(active: Boolean): Boolean {
        val wasBlocked = interacting || selecting
        selecting = active
        return wasBlocked && !interacting && !selecting
    }

    private fun selectCandidates(
        allItems: List<HomeItem>,
        index: LibraryIndex,
        filter: ListFilter,
        canonical: Boolean,
    ): List<HomeItem> {
        if (filter != ListFilter.ALL) {
            return libraryController.filterByChip(allItems, filter).filter { !it.hidden }
        }
        val inScope = ScanScope.matcher(index.scopeRoots)
        val entries = index.entries.filter { inScope(it.path) }
        val candidates = if (canonical) {
            libraryController.reconcileWithScan(allItems, entries)
        } else {
            libraryController.mergeDuringDiscovery(allItems, entries)
        }
        return candidates.filter { !it.hidden }
    }

    private fun knownItems(
        allItems: List<HomeItem>,
        index: LibraryIndex,
        canonical: Boolean,
    ): List<HomeItem> {
        val scanned = selectCandidates(allItems, index, ListFilter.ALL, canonical)
        val hashes = scanned.mapTo(HashSet()) { it.hash }
        val keys = scanned.mapTo(HashSet()) { it.stableKey }
        val unscanned = allItems.filter { !it.hidden && it.hash !in hashes && it.stableKey !in keys }
        return scanned + unscanned
    }

    private fun stableAppend(
        presented: List<HomeItem>,
        candidates: List<HomeItem>,
        sort: HomeSort,
    ): List<HomeItem> {
        val fresh = candidates.associateBy { it.stableKey }
        val kept = presented.mapNotNull { fresh[it.stableKey] }
        val existing = kept.mapTo(HashSet()) { it.stableKey }
        return kept + libraryController.sorted(candidates.filter { it.stableKey !in existing }, sort)
    }

    companion object {
        fun progressFor(index: LibraryIndex): ScanProgress? =
            if (index.showProgress) {
                progressFor(index.phase, index.foundCount, index.detailsCompleted, index.detailsTotal)
            } else null

        fun progressFor(phase: ScanPhase, found: Int, completed: Int, total: Int): ScanProgress? =
            when (phase) {
                ScanPhase.FINDING -> ScanProgress.Finding(found)
                ScanPhase.READING_DETAILS -> ScanProgress.ReadingDetails(completed, total)
                ScanPhase.INCOMPLETE -> ScanProgress.Incomplete(found)
                else -> null
            }

        fun buildSections(
            filter: ListFilter,
            progress: ScanProgress?,
            itemsEmpty: Boolean,
            hasFullAccess: () -> Boolean,
            showScanSetup: () -> Boolean,
            libraryFilter: LibraryFilter = LibraryFilter.NONE,
        ): List<HomeSection> = buildList {
            if (!hasFullAccess()) add(HomeSection.PermissionCard())
            else if (showScanSetup()) add(HomeSection.ScanSetupCard)
            add(HomeSection.Chips)
            if (libraryFilter != LibraryFilter.NONE) add(HomeSection.ActiveFilter(libraryFilter))
            val shownProgress = progress?.takeIf { filter == ListFilter.ALL || it is ScanProgress.FindingNotes }
            shownProgress?.let { add(HomeSection.ScanProgressRow(it)) }
            if (itemsEmpty && shownProgress == null && !showScanSetup()) {
                add(
                    when {
                        libraryFilter == LibraryFilter.NOT_STARTED -> HomeSection.EmptyState(
                            R.string.home_empty_status_title, R.string.home_empty_not_started_message,
                        )
                        libraryFilter == LibraryFilter.BOOKMARKED -> HomeSection.EmptyState(
                            R.string.home_empty_status_title, R.string.home_empty_bookmarked_message,
                        )
                        libraryFilter == LibraryFilter.HAS_NOTES -> HomeSection.EmptyState(
                            R.string.home_empty_status_title, R.string.home_empty_notes_message,
                        )
                        filter == ListFilter.ALL -> HomeSection.EmptyState(
                            R.string.home_empty_all_title, R.string.home_empty_all_message,
                        )
                        else -> HomeSection.EmptyState(
                            R.string.home_empty_status_title, R.string.home_empty_status_message,
                        )
                    }
                )
            }
        }
    }
}
