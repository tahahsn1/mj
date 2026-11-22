// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.load

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.gitlab.mudlej.MjPdfReader.core.io.DocumentIdentities
import com.gitlab.mudlej.MjPdfReader.core.io.DocumentIdentity
import com.gitlab.mudlej.MjPdfReader.core.io.DurableCopyStore
import com.gitlab.mudlej.MjPdfReader.pdf.PDF
import java.io.File

internal class DeviceOriginalFinder(
    private val pdfPathsOfSize: (Long) -> List<String>,
    private val isCopy: (File) -> Boolean,
    private val identityOf: (File) -> DocumentIdentities?,
) {
    fun find(hash: String, sizeBytes: Long?): File? {
        if (sizeBytes == null || sizeBytes <= 0L) return null
        return pdfPathsOfSize(sizeBytes).asSequence()
            .map(::File)
            .filter { it.canRead() && it.length() == sizeBytes && !isCopy(it) }
            .firstOrNull { identityOf(it)?.matches(hash) == true }
    }

    companion object {
        private const val EXTERNAL_VOLUME = "external"
        private const val PDF_SUFFIX = "%.pdf"

        fun onDevice(context: Context) = DeviceOriginalFinder(
            pdfPathsOfSize = { size -> indexedPdfPathsOfSize(context, size) },
            isCopy = { DurableCopyStore.isCopyLocation(context, Uri.fromFile(it)) },
            identityOf = DocumentIdentity::of,
        )

        private fun indexedPdfPathsOfSize(context: Context, sizeBytes: Long): List<String> = runCatching {
            context.contentResolver.query(
                MediaStore.Files.getContentUri(EXTERNAL_VOLUME),
                arrayOf(MediaStore.MediaColumns.DATA),
                "${MediaStore.MediaColumns.SIZE} = ? AND " +
                    "(${MediaStore.MediaColumns.MIME_TYPE} = ? OR ${MediaStore.MediaColumns.DATA} LIKE ?)",
                arrayOf(sizeBytes.toString(), PDF.FILE_TYPE, PDF_SUFFIX),
                null,
            )?.use { cursor ->
                val paths = mutableListOf<String>()
                while (cursor.moveToNext()) {
                    cursor.getString(0)?.let(paths::add)
                }
                paths
            }
        }.getOrNull().orEmpty()
    }
}
