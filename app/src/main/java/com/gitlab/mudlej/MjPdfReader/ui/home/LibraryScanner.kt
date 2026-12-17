// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.home

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.view.View
import androidx.activity.result.ActivityResultLauncher
import androidx.documentfile.provider.DocumentFile
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.core.io.DocumentIdentity
import com.gitlab.mudlej.MjPdfReader.core.io.DocumentRemover
import com.gitlab.mudlej.MjPdfReader.core.io.getFileName
import com.gitlab.mudlej.MjPdfReader.core.ui.AppSnackbar
import com.gitlab.mudlej.MjPdfReader.data.PdfRepository
import com.gitlab.mudlej.MjPdfReader.ui.home.scan.LibraryScanner
import com.gitlab.mudlej.MjPdfReader.ui.home.scan.ScanRefreshReason
import com.google.android.material.snackbar.Snackbar
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class FileTransferMode {
    COPY,
    MOVE,
}

private data class PendingTransfer(
    val mode: FileTransferMode,
    val items: List<HomeItem>,
)

class FileTransferController(
    private val activity: Activity,
    private val pdfRepository: PdfRepository,
    private val libraryScanner: LibraryScanner,
    private val scope: CoroutineScope,
    private val folderPickerLauncher: ActivityResultLauncher<Intent>,
    private val onCompleted: () -> Unit,
) {
    private var pending: PendingTransfer? = null

    fun start(mode: FileTransferMode, items: List<HomeItem>) {
        if (items.isEmpty() || pending != null) return
        pending = PendingTransfer(mode = mode, items = items)
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }
        runCatching { folderPickerLauncher.launch(intent) }.onFailure {
            pending = null
            AppSnackbar.make(
                activity.findViewById(android.R.id.content),
                R.string.toast_pick_file_error,
                Snackbar.LENGTH_LONG,
            ).show()
        }
    }

    fun handlePickedFolder(treeUri: Uri?) {
        val current = pending
        pending = null
        if (current == null || treeUri == null) return

        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            activity.contentResolver.takePersistableUriPermission(treeUri, flags)
        }

        val rootView = activity.findViewById<View>(android.R.id.content)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                executeTransfer(current.mode, current.items, treeUri)
            }
            onCompleted()
            val message = when (current.mode) {
                FileTransferMode.COPY -> activity.getString(
                    R.string.home_copy_result,
                    result.succeeded,
                    current.items.size,
                )
                FileTransferMode.MOVE -> activity.getString(
                    R.string.home_move_result,
                    result.succeeded,
                    current.items.size,
                )
            }
            AppSnackbar.make(rootView, message, Snackbar.LENGTH_LONG).show()
        }
    }

    private data class TransferSummary(val succeeded: Int)

    private suspend fun executeTransfer(
        mode: FileTransferMode,
        items: List<HomeItem>,
        treeUri: Uri,
    ): TransferSummary {
        val destDir = DocumentFile.fromTreeUri(activity, treeUri) ?: return TransferSummary(0)
        var succeeded = 0

        for (item in items) {
            val rawName = runCatching { getFileName(activity, item.uri) }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: "${item.title}.pdf"
            val fileName = if (rawName.endsWith(".pdf", ignoreCase = true)) rawName else "$rawName.pdf"

            val targetDoc = destDir.findFile(fileName)
                ?: destDir.createFile("application/pdf", fileName)
                ?: continue

            val copiedOk = runCatching {
                val input = activity.contentResolver.openInputStream(item.uri) ?: return@runCatching false
                val output = activity.contentResolver.openOutputStream(targetDoc.uri, "wt") ?: run {
                    input.close()
                    return@runCatching false
                }
                input.use { src ->
                    output.use { dst ->
                        val copied = src.copyTo(dst)
                        if (copied <= 0) throw IOException("Empty copy for $fileName")
                    }
                }
                true
            }.getOrDefault(false)

            if (!copiedOk) {
                runCatching { DocumentsContract.deleteDocument(activity.contentResolver, targetDoc.uri) }
                continue
            }

            if (mode == FileTransferMode.MOVE) {
                val removal = DocumentRemover.remove(activity, item.uri)
                if (!removal.deleted) {
                    continue
                }
                removal.path?.let { libraryScanner.onFileRemoved(it) }
                val newUri = targetDoc.uri
                val newPath = newUri.path
                if (!item.isScanOnly) {
                    val newHash = DocumentIdentity.of(activity, newUri)?.identity ?: item.hash
                    pdfRepository.copyOrUpdateRecordIdentity(
                        oldHash = item.hash,
                        newHash = newHash,
                        replacingSourceFile = true,
                        destinationUri = newUri,
                        fileName = fileName.removeSuffix(".pdf"),
                    )
                }
                newPath?.let { path ->
                    if (File(path).exists()) {
                        libraryScanner.onFileRemoved(path)
                    }
                }
            }
            succeeded++
        }

        if (mode == FileTransferMode.MOVE && succeeded > 0) {
            libraryScanner.refresh(ScanRefreshReason.MANUAL)
        }
        return TransferSummary(succeeded)
    }
}
