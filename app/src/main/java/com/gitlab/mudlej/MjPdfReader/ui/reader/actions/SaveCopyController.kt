// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.actions

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.view.View
import androidx.activity.result.ActivityResultLauncher
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.core.io.ensurePdfFileName
import com.gitlab.mudlej.MjPdfReader.core.io.getFileName
import com.gitlab.mudlej.MjPdfReader.core.ui.AppSnackbar
import com.gitlab.mudlej.MjPdfReader.data.OnlineDocumentStore
import com.gitlab.mudlej.MjPdfReader.databinding.ActivityMainBinding
import com.gitlab.mudlej.MjPdfReader.pdf.PDF
import com.gitlab.mudlej.MjPdfReader.ui.reader.DocumentState
import com.gitlab.mudlej.MjPdfReader.ui.reader.annotation.openForRewrite
import com.gitlab.mudlej.MjPdfReader.ui.reader.annotation.resolvesToSameDocument
import com.google.android.material.snackbar.Snackbar
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SaveCopyController(
    private val activity: Activity,
    private val binding: ActivityMainBinding,
    private val pdf: DocumentState,
    private val scope: CoroutineScope,
    private val createDocumentLauncher: ActivityResultLauncher<Intent>,
    private val hasUnsavedChanges: () -> Boolean,
    private val commitPendingSignature: () -> Boolean,
    private val clearSearchHighlight: () -> Unit,
) {

    private var saving = false

    fun pickDestination() {
        if (saving || pdf.uri == null) {
            return
        }
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(PDF.FILE_TYPE)
            .putExtra(Intent.EXTRA_TITLE, ensurePdfFileName(pdf.name))
        createDocumentLauncher.launch(intent)
    }

    fun handleDestination(destinationUri: Uri?) {
        val sourceUri = pdf.uri
        if (destinationUri == null || sourceUri == null || saving) {
            return
        }
        if (resolvesToSameDocument(activity, destinationUri, sourceUri)) {
            AppSnackbar.make(binding.root, R.string.annotation_save_same_file_message, Snackbar.LENGTH_LONG).show()
            return
        }
        if (!commitPendingSignature()) {
            return
        }
        clearSearchHighlight()
        val includeChanges = hasUnsavedChanges()
        saving = true
        binding.progressBar.isIndeterminate = true
        binding.progressBar.visibility = View.VISIBLE
        scope.launch {
            val savedName = withContext(Dispatchers.IO) {
                val sizeBefore = destinationSize(destinationUri)
                val saved = runCatching { writeCopy(sourceUri, destinationUri, includeChanges, sizeBefore) }
                    .getOrDefault(false)
                if (saved) {
                    runCatching { getFileName(activity, destinationUri) }.getOrNull().orEmpty()
                } else {
                    if (shouldRemoveFailedCopy(sizeBefore)) {
                        runCatching { DocumentsContract.deleteDocument(activity.contentResolver, destinationUri) }
                    }
                    null
                }
            }
            saving = false
            binding.progressBar.visibility = View.GONE
            if (savedName == null) {
                AppSnackbar.make(binding.root, R.string.copy_save_failed, Snackbar.LENGTH_LONG).show()
            } else {
                AppSnackbar.make(
                    binding.root,
                    activity.getString(R.string.copy_saved_as, savedName),
                    Snackbar.LENGTH_LONG,
                ).show()
            }
        }
    }

    private fun writeCopy(sourceUri: Uri, destinationUri: Uri, includeChanges: Boolean, sizeBefore: Long?): Boolean {
        val stamp = System.currentTimeMillis()
        val staged = File(activity.cacheDir, "save-copy-$stamp.pdf")
        val previous = File(activity.cacheDir, "save-copy-$stamp-previous.pdf")
        try {
            val stagedOk = if (includeChanges) {
                stageCurrentDocument(staged)
            } else {
                stageOriginalFile(sourceUri, staged) || stageCurrentDocument(staged)
            }
            if (!stagedOk) {
                return false
            }
            val expectedSize = staged.length()
            val keepsPreviousContents = sizeBefore != 0L
            if (keepsPreviousContents && !copyDestinationTo(destinationUri, previous)) {
                return false
            }
            return rewriteRestoringOnFailure(
                content = staged,
                previous = previous.takeIf { keepsPreviousContents },
                openOutput = {
                    openForRewrite { mode ->
                        activity.contentResolver.openFileDescriptor(destinationUri, mode)
                            ?.let { ParcelFileDescriptor.AutoCloseOutputStream(it) }
                    }
                },
                isComplete = { isCompleteCopy(expectedSize, destinationSize(destinationUri)) },
            )
        } finally {
            staged.delete()
            previous.delete()
        }
    }

    private fun copyDestinationTo(destinationUri: Uri, target: File): Boolean {
        return runCatching {
            val input = activity.contentResolver.openInputStream(destinationUri) ?: return@runCatching false
            input.use { source ->
                FileOutputStream(target).use { output -> source.copyTo(output) }
            }
            true
        }.getOrDefault(false)
    }

    private fun destinationSize(destinationUri: Uri): Long? {
        val reportedSize = runCatching {
            activity.contentResolver.openFileDescriptor(destinationUri, "r")?.use { it.statSize }
        }.getOrNull()
        if (reportedSize != null && reportedSize >= 0) {
            return reportedSize
        }
        return runCatching {
            activity.contentResolver.openInputStream(destinationUri)?.use(::countBytes)
        }.getOrNull()
    }

    private fun stageOriginalFile(sourceUri: Uri, target: File): Boolean {
        return runCatching {
            val heldFile = OnlineDocumentStore.fileFor(activity, sourceUri.toString())
            val input = heldFile?.inputStream()
                ?: activity.contentResolver.openInputStream(sourceUri)
                ?: return@runCatching false
            input.use { source ->
                FileOutputStream(target).use { output -> source.copyTo(output) }
            }
            target.length() > 0
        }.getOrDefault(false)
    }

    private fun stageCurrentDocument(target: File): Boolean {
        return runCatching { binding.pdfView.saveAsCopy(target) }.getOrDefault(false) && target.length() > 0
    }
}

internal fun rewriteRestoringOnFailure(
    content: File,
    previous: File?,
    openOutput: () -> FileOutputStream?,
    isComplete: () -> Boolean,
): Boolean {
    if (runCatching { rewrite(content, openOutput) }.getOrDefault(false) && isComplete()) {
        return true
    }
    if (previous != null) {
        runCatching { rewrite(previous, openOutput) }
    }
    return false
}

private fun rewrite(source: File, openOutput: () -> FileOutputStream?): Boolean {
    val output = openOutput() ?: return false
    output.use { stream ->
        source.inputStream().use { input -> input.copyTo(stream) }
        stream.fd.sync()
    }
    return true
}

internal fun shouldRemoveFailedCopy(sizeBefore: Long?): Boolean = sizeBefore == 0L

internal fun isCompleteCopy(expectedSize: Long, writtenSize: Long?): Boolean = writtenSize == expectedSize

internal fun countBytes(input: InputStream): Long {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var total = 0L
    while (true) {
        val read = input.read(buffer)
        if (read < 0) {
            return total
        }
        total += read
    }
}
