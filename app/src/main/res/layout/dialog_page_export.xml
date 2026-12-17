// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.actions

import android.app.Activity
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.EditText
import android.widget.RadioGroup
import android.widget.Toast
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.core.ui.AppSnackbar
import com.gitlab.mudlej.MjPdfReader.data.OnlineDocumentStore
import com.gitlab.mudlej.MjPdfReader.databinding.ActivityMainBinding
import com.gitlab.mudlej.MjPdfReader.ui.reader.DocumentState
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class PageExportFormat(val label: String, val extension: String, val mimeType: String) {
    PNG("PNG (Image)", "png", "image/png"),
    JPEG("JPEG (Image)", "jpg", "image/jpeg"),
    PDF("PDF (Document)", "pdf", "application/pdf"),
}

data class PageExportRequest(
    val format: PageExportFormat,
    val startPage1Based: Int,
    val endPage1Based: Int,
    val quality: Int,
    val shareAfterExport: Boolean,
)

class PageExportController(
    private val activity: Activity,
    private val binding: ActivityMainBinding,
    private val pdf: DocumentState,
    private val scope: CoroutineScope,
    private val shareFile: (Uri?, String) -> Unit,
) {
    private var exporting = false

    fun showExportDialog() {
        if (exporting) return
        val totalPages = binding.pdfView.pageCount.coerceAtLeast(if (pdf.length > 0) pdf.length else 1)
        val currentPage1Based = (binding.pdfView.currentPage.coerceAtLeast(0) + 1).coerceAtMost(totalPages)

        val dialogView = LayoutInflater.from(activity).inflate(R.layout.dialog_page_export, null, false)
        val modeGroup = dialogView.findViewById<RadioGroup>(R.id.exportModeGroup)
        val rangeContainer = dialogView.findViewById<View>(R.id.exportRangeContainer)
        val startInput = dialogView.findViewById<EditText>(R.id.exportStartPageInput)
        val endInput = dialogView.findViewById<EditText>(R.id.exportEndPageInput)
        val formatDropdown = dialogView.findViewById<AutoCompleteTextView>(R.id.exportFormatDropdown)

        startInput.setText(currentPage1Based.toString())
        endInput.setText(currentPage1Based.toString())

        val formats = PageExportFormat.entries.map { it.label }
        formatDropdown.setAdapter(ArrayAdapter(activity, android.R.layout.simple_list_item_1, formats))
        formatDropdown.setText(PageExportFormat.PNG.label, false)

        modeGroup.setOnCheckedChangeListener { _, checkedId ->
            val isRange = checkedId == R.id.exportRangeRadio
            rangeContainer.visibility = if (isRange) View.VISIBLE else View.GONE
            if (!isRange) {
                startInput.setText(currentPage1Based.toString())
                endInput.setText(currentPage1Based.toString())
            }
        }

        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.export_pages_title)
            .setView(dialogView)
            .setPositiveButton(R.string.export_pages_action) { _, _ ->
                val selectedLabel = formatDropdown.text?.toString().orEmpty()
                val format = PageExportFormat.entries.firstOrNull { it.label == selectedLabel } ?: PageExportFormat.PNG
                val isRange = modeGroup.checkedRadioButtonId == R.id.exportRangeRadio
                val start = if (isRange) startInput.text.toString().toIntOrNull() ?: currentPage1Based else currentPage1Based
                val end = if (isRange) endInput.text.toString().toIntOrNull() ?: start else start

                if (start !in 1..totalPages || end !in 1..totalPages || start > end) {
                    Toast.makeText(activity, activity.getString(R.string.invalid_page_range, totalPages), Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                startExport(
                    PageExportRequest(
                        format = format,
                        startPage1Based = start,
                        endPage1Based = end,
                        quality = 92,
                        shareAfterExport = false,
                    )
                )
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun startExport(request: PageExportRequest) {
        val docUri = pdf.uri ?: return
        exporting = true
        binding.progressBar.isIndeterminate = true
        binding.progressBar.visibility = View.VISIBLE

        scope.launch {
            val resultUri = withContext(Dispatchers.IO) {
                runCatching { exportPages(docUri, request) }.getOrNull()
            }
            exporting = false
            binding.progressBar.visibility = View.GONE

            if (resultUri == null) {
                AppSnackbar.make(binding.root, R.string.page_export_failed, Snackbar.LENGTH_LONG).show()
                return@launch
            }

            val baseName = pdf.name.removeSuffix(".pdf")
            val rangePart = if (request.startPage1Based == request.endPage1Based) {
                "p${request.startPage1Based}"
            } else {
                "p${request.startPage1Based}-${request.endPage1Based}"
            }
            val displayName = "${baseName}_${rangePart}.${request.format.extension}"

            AppSnackbar.make(binding.root, R.string.export_succeeded, Snackbar.LENGTH_LONG)
                .setAction(R.string.share) { shareFile(resultUri, displayName) }
                .show()
        }
    }

    private fun exportPages(sourceUri: Uri, request: PageExportRequest): Uri {
        val stagedPdf = stagePdfFile(sourceUri) ?: throw IOException("Unable to stage PDF for export")
        try {
            ParcelFileDescriptor.open(stagedPdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val pageIndices = ((request.startPage1Based - 1) until request.endPage1Based).toList()
                    return when (request.format) {
                        PageExportFormat.PDF -> renderPdfSubset(renderer, pageIndices, request)
                        PageExportFormat.PNG, PageExportFormat.JPEG -> renderPageImage(renderer, pageIndices.first(), request)
                    }
                }
            }
        } finally {
            stagedPdf.delete()
        }
    }

    private fun renderPageImage(renderer: PdfRenderer, pageIndex: Int, request: PageExportRequest): Uri {
        renderer.openPage(pageIndex).use { page ->
            val scale = 2f
            val width = (page.width * scale).toInt().coerceAtLeast(1)
            val height = (page.height * scale).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

            val fileName = "${pdf.name.removeSuffix(".pdf")}_p${pageIndex + 1}.${request.format.extension}"
            return saveToMediaStoreOrCache(fileName, request.format.mimeType) { out ->
                val compressFormat = if (request.format == PageExportFormat.PNG) {
                    Bitmap.CompressFormat.PNG
                } else {
                    Bitmap.CompressFormat.JPEG
                }
                val buffer = ByteArrayOutputStream()
                if (!bitmap.compress(compressFormat, request.quality, buffer)) {
                    throw IOException("Failed to compress exported page bitmap")
                }
                ByteArrayInputStream(buffer.toByteArray()).use { input -> input.copyTo(out) }
            }
        }
    }

    private fun renderPdfSubset(renderer: PdfRenderer, pageIndices: List<Int>, request: PageExportRequest): Uri {
        val outPdf = PdfDocument()
        try {
            pageIndices.forEachIndexed { index, pageIndex ->
                renderer.openPage(pageIndex).use { page ->
                    val pageInfo = PdfDocument.PageInfo.Builder(page.width, page.height, index + 1).create()
                    val docPage = outPdf.startPage(pageInfo)
                    val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                    docPage.canvas.drawBitmap(bitmap, 0f, 0f, null)
                    bitmap.recycle()
                    outPdf.finishPage(docPage)
                }
            }
            val rangeSuffix = if (request.startPage1Based == request.endPage1Based) {
                "p${request.startPage1Based}"
            } else {
                "p${request.startPage1Based}-${request.endPage1Based}"
            }
            val fileName = "${pdf.name.removeSuffix(".pdf")}_${rangeSuffix}.pdf"
            return saveToMediaStoreOrCache(fileName, request.format.mimeType) { out ->
                val buffer = ByteArrayOutputStream()
                outPdf.writeTo(buffer)
                ByteArrayInputStream(buffer.toByteArray()).use { input -> input.copyTo(out) }
            }
        } finally {
            outPdf.close()
        }
    }

    private fun saveToMediaStoreOrCache(
        fileName: String,
        mimeType: String,
        write: (OutputStream) -> Unit,
    ): Uri {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/MJ_PDF_Export/")
            }
            val resolver = activity.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Failed to create MediaStore entry for $fileName")
            try {
                resolver.openOutputStream(uri)?.use { stream ->
                    write(stream)
                } ?: throw IOException("Failed to open output stream for $uri")
                return uri
            } catch (e: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        }

        val exportDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MJ_PDF_Export")
        if (!exportDir.exists() && !exportDir.mkdirs()) {
            throw IOException("Cannot create export directory $exportDir")
        }
        val outFile = File(exportDir, fileName)
        FileOutputStream(outFile).use { stream -> write(stream) }
        return Uri.fromFile(outFile)
    }

    private fun stagePdfFile(sourceUri: Uri): File? {
        val target = File(activity.cacheDir, "export-stage-${System.currentTimeMillis()}.pdf")
        return runCatching {
            val heldFile = OnlineDocumentStore.fileFor(activity, sourceUri.toString())
            val input = heldFile?.inputStream()
                ?: activity.contentResolver.openInputStream(sourceUri)
                ?: return@runCatching null
            input.use { src ->
                FileOutputStream(target).use { dst -> src.copyTo(dst) }
            }
            if (target.length() > 0) target else null
        }.getOrElse {
            target.delete()
            null
        }
    }
}
