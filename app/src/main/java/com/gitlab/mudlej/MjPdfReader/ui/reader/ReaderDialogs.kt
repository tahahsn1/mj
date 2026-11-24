// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader


import android.app.Activity
import android.content.Context
import android.content.DialogInterface
import android.net.Uri
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.widget.Toast
import androidx.preference.PreferenceManager
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.core.io.convertDateString
import com.gitlab.mudlej.MjPdfReader.core.ui.copyToClipboard
import com.gitlab.mudlej.MjPdfReader.core.ui.toast
import com.gitlab.mudlej.MjPdfReader.data.Preferences
import com.gitlab.mudlej.MjPdfReader.databinding.DialogFilePropertiesBinding
import com.gitlab.mudlej.MjPdfReader.databinding.DialogPageTextBinding
import com.gitlab.mudlej.MjPdfReader.databinding.DialogReaderSearchBinding
import com.gitlab.mudlej.MjPdfReader.databinding.ItemFilePropertyBinding
import com.gitlab.mudlej.MjPdfReader.databinding.PasswordDialogBinding
import com.gitlab.mudlej.MjPdfReader.pdf.PDF
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.shockwave.pdfium.PdfDocument
import java.util.Locale

private const val TAG = "ReaderDialogs"

fun showMetaDialog(
    context: Context,
    meta: PdfDocument.Meta?,
    fileName: String?,
    fileSizeBytes: Long?,
    pageSize: String? = null,
    fonts: String? = null,
    filePath: String? = null,
) {
    if (meta == null) {
        toast(context, "Cannot read PDF's meta data!", Toast.LENGTH_SHORT)
        return
    }
    try {
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.file_properties)
            .setView(createMetadataView(context, meta, fileName, fileSizeBytes, pageSize, fonts, filePath))
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }
    catch (throwable: Throwable) {
        Log.e(TAG, "showMetaDialog: Failed to show File Properties Dialog", throwable)
        toast(context, "Failed to show file properties", Toast.LENGTH_SHORT)
    }
}

private fun createMetadataView(
    context: Context,
    meta: PdfDocument.Meta,
    fileName: String?,
    fileSizeBytes: Long?,
    pageSize: String?,
    fonts: String?,
    filePath: String?,
): View {
    val inflater = LayoutInflater.from(context)
    val binding = DialogFilePropertiesBinding.inflate(inflater)
    val rows = listOf(
        R.string.pdf_file_name to fileName,
        R.string.pdf_file_path to filePath,
        R.string.pdf_title to meta.title,
        R.string.pdf_author to meta.author,
        R.string.pdf_pages to String.format(Locale.getDefault(), "%d", meta.totalPages),
        R.string.pdf_page_size to pageSize,
        R.string.pdf_subject to meta.subject,
        R.string.pdf_keywords to meta.keywords,
        R.string.pdf_created to (convertDateString(meta.creationDate) ?: meta.creationDate),
        R.string.pdf_modified to (convertDateString(meta.modDate) ?: meta.modDate),
        R.string.pdf_created_by to meta.creator,
        R.string.pdf_produced_by to meta.producer,
        R.string.pdf_fonts to fonts,
        R.string.pdf_file_size to (fileSizeBytes?.let { String.format(Locale.US, "%.2f MB", it / (1024.0 * 1024.0)) } ?: "--"),
    )
    rows.filterNot { (_, value) -> value.isNullOrBlank() }.forEach { (labelRes, value) ->
        val row = ItemFilePropertyBinding.inflate(inflater, binding.filePropertiesList, true)
        row.propertyLabel.setText(labelRes)
        row.propertyValue.text = value
    }
    return binding.root
}

fun showHowToExitFullscreenDialog(context: Context, pref: Preferences) {
    MaterialAlertDialogBuilder(context, R.style.ThemeOverlay_App_MaterialAlertDialog_NegativeMain)
        .setTitle(context.getString(R.string.exit_fullscreen_title))
        .setMessage(context.getString(R.string.exit_fullscreen_message))
        .setPositiveButton(context.getString(R.string.exit_fullscreen_positive)) { _, _ ->
            pref.setShowExitFullscreenTip(false)
        }
        .setNegativeButton(context.getString(R.string.ok)) { dialog: DialogInterface, _ -> dialog.dismiss() }
        .create()
        .show()
}

fun showAskForPasswordDialog(
    context: Context,
    pdf: DocumentState,
    dialogBinding: PasswordDialogBinding,
    displayFunc: (Uri?, Boolean) -> Unit
) {
    val alert = MaterialAlertDialogBuilder(context)
        .setTitle(R.string.protected_pdf)
        .setMessage(R.string.enter_password)
        .setView(dialogBinding.root)
        .setIcon(R.drawable.lock_icon)
        .setPositiveButton(R.string.ok) { _, _ ->
            pdf.password = dialogBinding.passwordInput.text.toString()
            displayFunc(pdf.uri, dialogBinding.savePassword.isChecked)
        }
        .create()

    alert.setCanceledOnTouchOutside(false)
    alert.show()
}

fun showCopyPageTextDialog(
    activity: MainActivity,
    pageNumber: Int,
    pageText: String,
) {
    val view = DialogPageTextBinding.inflate(activity.layoutInflater)
    view.pageText.text = pageText
    MaterialAlertDialogBuilder(activity)
        .setView(view.root)
        .setTitle("${activity.getString(R.string.selectable_text)} #${pageNumber + 1}")
        .setNegativeButton(activity.getString(R.string.close)) { dialog, _ -> dialog.dismiss() }
        .setPositiveButton(activity.getString(R.string.copy_all)) { dialog, _ ->
            val copyLabel = "${activity.getString(R.string.page)} #${pageNumber} Text"
            copyToClipboard(activity, copyLabel, pageText)
            dialog.dismiss()
        }
        .show()
}

fun showSearchDialog(activity: Activity, pdf: DocumentState, onQueryConfirmed: (query: String, ignoreAccents: Boolean) -> Unit) {
    val pref = Preferences(PreferenceManager.getDefaultSharedPreferences(activity))
    val content = DialogReaderSearchBinding.inflate(LayoutInflater.from(activity))
    val ignoreAccentsCheckBox = content.searchIgnoreAccents
    ignoreAccentsCheckBox.isChecked = pref.getSearchIgnoreAccents()
    ignoreAccentsCheckBox.setOnCheckedChangeListener { _, isChecked -> pref.setSearchIgnoreAccents(isChecked) }
    MaterialAlertDialogBuilder(activity)
        .setTitle(activity.getString(R.string.search))
        .setMessage(activity.getString(R.string.search_dialog_message))
        .setView(content.root)
        .setPositiveButton(activity.getText(R.string.search)) { searchDialog, _ ->
            val query = content.editText.text ?: return@setPositiveButton
            val queryText = query.toString().trim()
            fun confirmSearch() {
                pdf.lastQuery = queryText
                onQueryConfirmed(queryText, ignoreAccentsCheckBox.isChecked)
            }
            if (queryText.isBlank() || queryText.length < PDF.MIN_SEARCH_QUERY) {
                MaterialAlertDialogBuilder(activity)
                    .setTitle(activity.getString(R.string.too_short_query))
                    .setMessage(activity.getString(R.string.too_short_query_message).format(queryText))
                    .setNeutralButton(activity.getString(R.string.proceed_anyway)) { _, _ ->
                        confirmSearch()
                    }
                    .setPositiveButton(activity.getText(R.string.ok)) { badQueryDialog, _ ->
                        searchDialog.dismiss()
                        badQueryDialog.dismiss()
                        showSearchDialog(activity, pdf, onQueryConfirmed)
                    }
                    .show()
            }
            else {
                confirmSearch()
            }
        }
        .setNegativeButton(activity.getText(R.string.cancel)) { dialog, _ ->
            dialog.dismiss()
        }
        .show()
}
