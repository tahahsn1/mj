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
import com.gitlab.mudlej.MjPdfReader.core.io.DurableCopyStore
import com.gitlab.mudlej.MjPdfReader.core.io.ensurePdfFileName
import com.gitlab.mudlej.MjPdfReader.core.io.getFileName
import com.gitlab.mudlej.MjPdfReader.core.ui.AppSnackbar
import com.gitlab.mudlej.MjPdfReader.data.OnlineDocumentStore
import com.gitlab.mudlej.MjPdfReader.databinding.ActivityMainBinding
import com.gitlab.mudlej.MjPdfReader.pdf.PDF
import com.gitlab.mudlej.MjPdfReader.ui.reader.DocumentState
import com.gitlab.mudlej.MjPdfReader.ui.reader.ReaderViewModel
import com.gitlab.mudlej.MjPdfReader.ui.reader.annotation.openForRewrite
import com.gitlab.mudlej.MjPdfReader.ui.reader.annotation.resolvesToSameDocument
import com.google.android.material.dialog.MaterialAlertDialogBuilder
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
    private val vm: ReaderViewModel,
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
        vm.saveCopyLoadToken = vm.currentLoadToken
        createDocumentLauncher.launch(intent)
    }

    fun handleDestination(destinationUri: Uri?) {
        val sourceUri = pdf.uri
        val loadToken = vm.saveCopyLoadToken ?: vm.currentLoadToken
        vm.saveCopyLoadToken = null
        if (destinationUri == null || sourceUri == null || saving) {
            return
        }
        if (loadToken != vm.currentLoadToken) {
            discardUnusedDestination(destinationUri)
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
            val result = try {
                withContext(Dispatchers.IO) { copyTo(destinationUri, sourceUri, includeChanges, loadToken) }
            } finally {
                saving = false
                binding.progressBar.visibility = View.GONE
            }
            showResult(result)
        }
    }

    private fun discardUnusedDestination(destinationUri: Uri) {
        scope.launch {
            withContext(Dispatchers.IO) {
                if (shouldRemoveFailedCopy(destinationSize(destinationUri))) {
                    runCatching { DocumentsContract.deleteDocument(activity.contentResolver, destinationUri) }
                }
            }
            showResult(CopyResult.Failed)
        }
    }

    private fun copyTo(destinationUri: Uri, sourceUri: Uri, includeChanges: Boolean, loadToken: Long): CopyResult {
        val sizeBefore = destinationSize(destinationUri)
        val destinationName = runCatching { getFileName(activity, destinationUri) }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: FALLBACK_FILE_NAME
        val result = runCatching {
            writeCopy(sourceUri, destinationUri, destinationName, includeChanges, sizeBefore, loadToken)
        }.getOrDefault(CopyResult.Failed)
        if (result == CopyResult.Failed && shouldRemoveFailedCopy(sizeBefore)) {
            runCatching { DocumentsContract.deleteDocument(activity.contentResolver, destinationUri) }
        }
        return result
    }

    private fun writeCopy(
        sourceUri: Uri,
        destinationUri: Uri,
        destinationName: String,
        includeChanges: Boolean,
        sizeBefore: Long?,
        loadToken: Long,
    ): CopyResult {
        val stamp = System.currentTimeMillis()
        val staged = File(activity.cacheDir, "save-copy-$stamp.pdf")
        val previous = File(activity.cacheDir, "save-copy-$stamp-previous.pdf")
        var keepPrevious = false
        try {
            val stagedFromFile = !includeChanges && stageOriginalFile(sourceUri, staged)
            if (!stagedFromFile && !stagesDocumentStillOpen(staged, loadToken)) {
                return CopyResult.Failed
            }
            val keepsPreviousContents = sizeBefore != 0L
            if (keepsPreviousContents && !backsUpCompletely(destinationUri, previous, sizeBefore)) {
                return CopyResult.Failed
            }
            val outcome = rewriteRestoringOnFailure(
                content = staged,
                previous = previous.takeIf { keepsPreviousContents },
                openOutput = {
                    openForRewrite { mode ->
                        activity.contentResolver.openFileDescriptor(destinationUri, mode)
                            ?.let { ParcelFileDescriptor.AutoCloseOutputStream(it) }
                    }
                },
                writtenSize = { destinationSize(destinationUri) },
            )
            return when (outcome) {
                RewriteOutcome.WRITTEN -> CopyResult.Saved(destinationName)
                RewriteOutcome.FAILED, RewriteOutcome.PREVIOUS_RESTORED -> CopyResult.Failed
                RewriteOutcome.PREVIOUS_NOT_RESTORED -> {
                    val kept = runCatching {
                        DurableCopyStore.saveCopy(activity, Uri.fromFile(previous), destinationName, null)
                    }.getOrNull()
                    keepPrevious = kept == null
                    CopyResult.PreviousNotRestored(
                        kept?.let { runCatching { getFileName(activity, it.uri) }.getOrNull() ?: destinationName },
                        kept?.isPublic == true,
                    )
                }
            }
        } finally {
            staged.delete()
            if (!keepPrevious) {
                previous.delete()
            }
        }
    }

    private fun showResult(result: CopyResult) {
        when (result) {
            is CopyResult.Saved -> AppSnackbar.make(
                binding.root,
                activity.getString(R.string.copy_saved_as, result.name),
                Snackbar.LENGTH_LONG,
            ).show()
            CopyResult.Failed -> AppSnackbar.make(binding.root, R.string.copy_save_failed, Snackbar.LENGTH_LONG).show()
            is CopyResult.PreviousNotRestored -> {
                val message = when {
                    result.keptName == null -> activity.getString(R.string.copy_save_failed_previous_not_kept)
                    result.keptPublicly -> activity.getString(R.string.copy_save_failed_previous_kept_public, result.keptName)
                    else -> activity.getString(R.string.copy_save_failed_previous_kept_private, result.keptName)
                }
                MaterialAlertDialogBuilder(activity)
                    .setTitle(R.string.copy_save_failed)
                    .setMessage(message)
                    .setPositiveButton(R.string.ok, null)
                    .show()
            }
        }
    }

    private fun backsUpCompletely(destinationUri: Uri, target: File, sizeBefore: Long?): Boolean {
        return runCatching {
            val input = activity.contentResolver.openInputStream(destinationUri) ?: return@runCatching false
            input.use { source ->
                FileOutputStream(target).use { output -> source.copyTo(output) }
            }
            sizeBefore != null && isCompleteCopy(sizeBefore, target.length())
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

    private fun stagesDocumentStillOpen(target: File, loadToken: Long): Boolean {
        val staged = runCatching { binding.pdfView.saveAsCopy(target) }.getOrDefault(false) && target.length() > 0
        return staged && vm.currentLoadToken == loadToken
    }

    private sealed interface CopyResult {
        class Saved(val name: String) : CopyResult
        object Failed : CopyResult
        class PreviousNotRestored(val keptName: String?, val keptPublicly: Boolean) : CopyResult
    }

    private companion object {
        const val FALLBACK_FILE_NAME = "document.pdf"
    }
}

internal enum class RewriteOutcome { WRITTEN, FAILED, PREVIOUS_RESTORED, PREVIOUS_NOT_RESTORED }

internal fun rewriteRestoringOnFailure(
    content: File,
    previous: File?,
    openOutput: () -> FileOutputStream?,
    writtenSize: () -> Long?,
): RewriteOutcome {
    if (rewritesCompletely(content, openOutput, writtenSize)) {
        return RewriteOutcome.WRITTEN
    }
    if (previous == null) {
        return RewriteOutcome.FAILED
    }
    return if (rewritesCompletely(previous, openOutput, writtenSize)) {
        RewriteOutcome.PREVIOUS_RESTORED
    } else {
        RewriteOutcome.PREVIOUS_NOT_RESTORED
    }
}

private fun rewritesCompletely(source: File, openOutput: () -> FileOutputStream?, writtenSize: () -> Long?): Boolean {
    val expectedSize = source.length()
    return runCatching { rewrite(source, openOutput) }.getOrDefault(false) && isCompleteCopy(expectedSize, writtenSize())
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
