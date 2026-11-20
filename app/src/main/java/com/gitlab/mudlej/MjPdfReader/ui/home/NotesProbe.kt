// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.home

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.shockwave.pdfium.PdfDocument
import com.shockwave.pdfium.PdfiumCore
import java.io.File

internal class NotesProbe(context: Context) {
    data class Result(val hasNotes: Boolean, val pagesRead: Int)

    private val context = context.applicationContext
    private val pdfium = PdfiumCore(context)

    fun probe(uri: Uri, password: String?): Result? {
        val descriptor = runCatching { open(uri) }.getOrNull() ?: return null
        var document: PdfDocument? = null
        return try {
            document = pdfium.newDocument(descriptor, password)
            val pageCount = pdfium.getPageCount(document)
            for (pageIndex in 0 until pageCount) {
                if (pageHasNote(document, pageIndex)) return Result(true, pageIndex + 1)
            }
            Result(false, pageCount)
        } catch (_: Throwable) {
            null
        } finally {
            if (document != null) {
                runCatching { pdfium.closeDocument(document) }
            } else {
                runCatching { descriptor.close() }
            }
        }
    }

    private fun open(uri: Uri): ParcelFileDescriptor? = if (uri.scheme == "file") {
        uri.path?.let { ParcelFileDescriptor.open(File(it), ParcelFileDescriptor.MODE_READ_ONLY) }
    } else {
        context.contentResolver.openFileDescriptor(uri, "r")
    }

    private fun pageHasNote(document: PdfDocument, pageIndex: Int): Boolean {
        val opened = runCatching { pdfium.openPage(document, pageIndex) }.isSuccess
        if (!opened) return false
        return try {
            pdfium.getHighlightAnnotations(document, pageIndex).any { it.note.isNotBlank() } ||
                pdfium.getPageNotes(document, pageIndex).any { it.text.isNotBlank() }
        } finally {
            runCatching { pdfium.closePage(document, pageIndex) }
        }
    }
}
