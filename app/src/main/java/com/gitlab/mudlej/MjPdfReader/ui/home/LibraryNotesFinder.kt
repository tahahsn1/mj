// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.home

import android.os.SystemClock
import android.util.Log
import com.gitlab.mudlej.MjPdfReader.BuildConfig
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

internal class LibraryNotesFinder(
    private val scope: CoroutineScope,
    private val probe: (HomeItem, String?) -> NotesProbe.Result?,
    private val passwordFor: suspend (String) -> String?,
    private val onProgress: () -> Unit,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val main: CoroutineDispatcher = Dispatchers.Main,
) {
    data class State(val withNotes: Set<String>, val checked: Int, val total: Int) {
        val finished: Boolean get() = checked >= total
    }

    private data class Key(val stableKey: String, val size: Long, val lastModified: Long)

    private val results = ConcurrentHashMap<Key, Boolean>()
    @Volatile private var pending: List<HomeItem> = emptyList()
    private var job: Job? = null
    private var running = false
    private var token: Any? = null

    fun state(candidates: List<HomeItem>): State {
        val withNotes = HashSet<String>()
        var checked = 0
        val unchecked = ArrayList<HomeItem>()
        for (item in candidates) {
            when (results[keyOf(item)]) {
                null -> unchecked += item
                true -> {
                    checked++
                    withNotes += item.stableKey
                }
                false -> checked++
            }
        }
        synchronized(this) {
            pending = unchecked
            if (unchecked.isNotEmpty() && !running) start()
        }
        return State(withNotes, checked, candidates.size)
    }

    fun stop() {
        synchronized(this) {
            pending = emptyList()
            job?.cancel()
            job = null
            running = false
        }
    }

    private fun start() {
        running = true
        val started = Any()
        token = started
        job = scope.launch(io) {
            val startedAt = SystemClock.elapsedRealtime()
            var files = 0
            var pages = 0L
            var lastNotified = startedAt
            var source = pending
            var index = 0
            while (true) {
                ensureActive()
                if (pending !== source) {
                    source = pending
                    index = 0
                }
                if (index >= source.size) break
                val next = source[index++]
                if (results[keyOf(next)] != null) continue
                val password = if (next.isScanOnly) null else passwordFor(next.hash)
                val result = probe(next, password)
                results[keyOf(next)] = result?.hasNotes == true
                files++
                pages += result?.pagesRead ?: 0
                val now = SystemClock.elapsedRealtime()
                if (result?.hasNotes == true || now - lastNotified >= NOTIFY_INTERVAL_MS) {
                    lastNotified = now
                    withContext(main) { onProgress() }
                }
            }
            if (BuildConfig.DEBUG) {
                Log.i(TAG, "probed files=$files pages=$pages ms=${SystemClock.elapsedRealtime() - startedAt}")
            }
            withContext(main) {
                synchronized(this@LibraryNotesFinder) {
                    if (token === started) {
                        running = false
                        job = null
                    }
                }
                onProgress()
            }
        }
    }

    private fun keyOf(item: HomeItem) = Key(item.stableKey, item.sizeBytes, item.lastModified)

    private companion object {
        const val TAG = "LibraryNotesFinder"
        const val NOTIFY_INTERVAL_MS = 300L
    }
}
