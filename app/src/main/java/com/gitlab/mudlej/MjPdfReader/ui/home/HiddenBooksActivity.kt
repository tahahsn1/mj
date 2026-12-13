// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.home

import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.core.ui.setupScreenChrome
import com.gitlab.mudlej.MjPdfReader.data.AppDatabase
import com.gitlab.mudlej.MjPdfReader.data.PdfRepository
import com.gitlab.mudlej.MjPdfReader.data.entity.PdfRecord
import com.gitlab.mudlej.MjPdfReader.databinding.ActivityHiddenBooksBinding
import com.gitlab.mudlej.MjPdfReader.ui.lists.ListStateView
import com.gitlab.mudlej.MjPdfReader.ui.reader.MainActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class HiddenBooksActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHiddenBooksBinding
    private val pdfRepository by lazy { PdfRepository(AppDatabase.getInstance(applicationContext)) }
    private val hiddenAdapter = HiddenBooksAdapter(::openInReader, ::showInLibrary)
    private var records: List<PdfRecord> = listOf()
    private lateinit var listState: ListStateView
    private var loadJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHiddenBooksBinding.inflate(layoutInflater)
        setContentView(binding.root)
        listState = ListStateView(binding.listState)
        listState.hide()
        setupScreenChrome()
        title = getString(R.string.home_hidden_title)

        binding.hiddenBooksRecyclerView.apply {
            adapter = hiddenAdapter
            layoutManager = LinearLayoutManager(this@HiddenBooksActivity)
        }
    }

    override fun onStart() {
        super.onStart()
        loadRecords()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun loadRecords() {
        loadJob?.cancel()
        loadJob = lifecycleScope.launch {
            val sorted = pdfRepository.findHiddenRecords().sortedBy { it.fileName.lowercase() }
            showRecords(sorted)
        }
    }

    private fun showRecords(loadedRecords: List<PdfRecord>) {
        records = loadedRecords
        hiddenAdapter.submitList(records)
        if (records.isEmpty()) listState.showEmpty(R.drawable.ic_hide, R.string.home_hidden_empty) else listState.hide()
    }

    private fun openInReader(record: PdfRecord) {
        Intent(this, MainActivity::class.java).also { intent ->
            intent.data = record.uri
            intent.putExtra(HomeActivity.EXTRA_FROM_HOME, true)
            intent.putExtra(HomeActivity.EXTRA_RECORD_HASH, record.hash)
            startActivity(intent)
        }
    }

    private fun showInLibrary(record: PdfRecord) {
        lifecycleScope.launch {
            pdfRepository.setHidden(record.hash, false)
            loadRecords()
        }
    }
}
