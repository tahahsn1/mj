// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.home

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.recyclerview.widget.RecyclerView
import com.gitlab.mudlej.MjPdfReader.BuildConfig
import com.gitlab.mudlej.MjPdfReader.core.debug.HomeDebugState
import com.gitlab.mudlej.MjPdfReader.core.debug.ScanDebugSignals
import com.gitlab.mudlej.MjPdfReader.data.Preferences
import com.gitlab.mudlej.MjPdfReader.ui.home.scan.LibraryIndex
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class LibraryTabController(
    context: Context,
    private val pref: Preferences,
    coverCache: CoverCache,
    scope: CoroutineScope,
    functions: HomeItemFunctions,
    private val selection: () -> Set<String>,
    private val libraryController: HomeLibraryController,
    hasFullAccess: () -> Boolean,
    onGrantAccessClicked: () -> Unit,
    showScanSetup: () -> Boolean,
    onScanSetupClicked: () -> Unit,
    onFilterChanged: () -> Unit,
    onActiveFilterClicked: () -> Unit = {},
    private val compute: CoroutineDispatcher = Dispatchers.Default,
    private val onPresentationInvalidated: () -> Unit,
) {
    val libraryAdapter = LibraryAdapter(
        coverCache = coverCache,
        scope = scope,
        functions = functions,
        pref = pref,
        selection = selection,
    )
    private val sectionsAdapter = HomeSectionsAdapter(
        coverCache = coverCache,
        scope = scope,
        functions = functions,
        onGrantAccessClicked = onGrantAccessClicked,
        onScanSetupClicked = onScanSetupClicked,
        selectedFilter = ::currentFilter,
        onChipSelected = { filter ->
            pref.setListFilter(filter)
            onFilterChanged()
        },
        onActiveFilterClicked = onActiveFilterClicked,
        onActiveFilterCleared = {
            pref.setLibraryFilter(LibraryFilter.NONE)
            onFilterChanged()
        },
    )

    private val notesProbe by lazy { NotesProbe(context) }
    private val notesFinder = LibraryNotesFinder(
        scope = scope,
        probe = { notesProbe.probe(it) },
        passwordFor = libraryController::passwordFor,
        onProgress = { if (!hostStopped) onPresentationInvalidated() },
        store = libraryController.notesResults,
        mayForget = hasFullAccess,
        stampOf = { notesProbe.stampOf(it) },
        workers = Runtime.getRuntime().availableProcessors().coerceIn(1, NOTES_WORKERS),
        guard = NotesProbeMarkers(File(context.noBackupFilesDir, "notes-probe")),
    )
    private val presentation = LibraryPresentation(
        pref, libraryController, hasFullAccess, showScanSetup, notesFinder,
    )
    private val renderMutex = Mutex()
    private var presentedOrder: Triple<ListFilter, LibraryFilter, HomeSort>? = null
    private var hostStopped = false
    private val viewport = LibraryViewport(
        context, pref, libraryAdapter, sectionsAdapter,
        onInteractionChanged = ::onViewportInteractionChanged,
        onPresentationInvalidated = { if (!hostStopped) onPresentationInvalidated() },
    )

    fun attach(recyclerView: RecyclerView) = viewport.attach(recyclerView)

    fun onHostStopped() {
        hostStopped = true
        notesFinder.pause()
        presentation.onSelectionChanged(selection().isNotEmpty())
        viewport.onHostStopped()
    }

    fun onHostStarted() {
        hostStopped = false
        notesFinder.resume()
        presentation.onSelectionChanged(selection().isNotEmpty())
        viewport.onHostStarted()
        onPresentationInvalidated()
    }

    fun currentFilter(): ListFilter = presentation.currentFilter()

    suspend fun render(allItems: List<HomeItem>, index: LibraryIndex) {
        renderMutex.withLock {
            withContext(NonCancellable) {
                presentation.onSelectionChanged(selection().isNotEmpty())
                val startedAt = SystemClock.elapsedRealtime()
                val withKeys = BuildConfig.DEBUG
                var inputs: LibraryPresentation.Inputs
                var presented: List<HomeItem>
                var planned: LibraryPresentation.Planned
                do {
                    val current = presentation.inputs()
                    val bookmarked = if (current.libraryFilter == LibraryFilter.BOOKMARKED) {
                        libraryController.bookmarkedHashes()
                    } else emptySet()
                    if (current.libraryFilter == LibraryFilter.HAS_NOTES) notesFinder.restore()
                    val previous = presentation.committed()
                    val shown = libraryAdapter.currentList
                    planned = withContext(compute) {
                        presentation.plan(current, previous, allItems, index, shown, bookmarked, withKeys)
                    }
                    inputs = current
                    presented = shown
                } while (presentation.inputs() != inputs)
                val plan = planned.plan
                if (BuildConfig.DEBUG) {
                    Log.d(PERF_TAG, "plan filter=${plan.filter} libraryFilter=${plan.libraryFilter} items=${plan.items.size} ms=${SystemClock.elapsedRealtime() - startedAt}")
                }
                val order = Triple(plan.filter, plan.libraryFilter, inputs.sort)
                val fromTop = presentedOrder != null && presentedOrder != order
                val keepsOrder = planned.keepsPresentedOrder.takeIf { libraryAdapter.currentList === presented }
                if (!viewport.submit(plan.items, plan.sections, plan.canonical, fromTop, keepsOrder, planned.change)) return@withContext
                presentedOrder = order
                val changed = presentation.commit(planned)
                if (BuildConfig.DEBUG) {
                    HomeDebugState.noteRendered(HomeTab.LIBRARY, plan.items.size)
                    val token = HomeDebugState.notePresentationCommitted()
                    val keys = planned.keys
                    if (keys != null && plan.filter == ListFilter.ALL && plan.libraryFilter == LibraryFilter.NONE) {
                        if (!plan.canonical) {
                            ScanDebugSignals.noteAppend(keys)
                        } else if (changed) {
                            ScanDebugSignals.noteSettlement(plan.generation, token, keys)
                        }
                    }
                }
            }
        }
    }

    fun applyViewMode() {
        libraryAdapter.viewMode = pref.getHomeViewMode()
        libraryAdapter.notifyDataSetChanged()
    }

    fun applyProgressStyle() {
        val style = pref.getHomeProgressStyle()
        if (libraryAdapter.progressStyle != style) {
            libraryAdapter.progressStyle = style
            libraryAdapter.notifyDataSetChanged()
        }
    }

    fun applyTitleStyle() = libraryAdapter.applyTitleStyle()

    fun applyGridSize() = viewport.applyGridSize()

    fun currentGridItems(): List<HomeItem> = libraryAdapter.currentList

    private fun onViewportInteractionChanged(active: Boolean) {
        val released = presentation.onViewportInteractionChanged(active)
        val invalidated = active && viewport.onInteractionBlocked()
        if ((released || invalidated) && !hostStopped) onPresentationInvalidated()
    }

    fun notifySelectionChanged() {
        libraryAdapter.notifySelectionChanged()
        val active = selection().isNotEmpty()
        val released = presentation.onSelectionChanged(active)
        val invalidated = active && viewport.onInteractionBlocked()
        if ((released || invalidated) && !hostStopped) onPresentationInvalidated()
    }

    fun onCoversChanged() {
        sectionsAdapter.rebindCovers()
        libraryAdapter.notifyDataSetChanged()
    }

    private companion object {
        const val PERF_TAG = "HomePerf"
        const val NOTES_WORKERS = 4
    }
}
